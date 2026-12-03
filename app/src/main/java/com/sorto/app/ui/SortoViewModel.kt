package com.sorto.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sorto.app.SortoApplication
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.core.scanner.DuplicateHasher
import com.sorto.app.core.scanner.RuleEngine
import com.sorto.app.core.storage.StorageAccessException
import com.sorto.app.core.storage.WhatsAppDirectoryLocator
import com.sorto.app.worker.ScheduledRuleWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SortoViewModel(application: Application) : AndroidViewModel(application) {

    private val app: SortoApplication = application as SortoApplication
    private val container = app.container

    private val _uiState = MutableStateFlow(SortoUiState())
    val uiState: StateFlow<SortoUiState> = _uiState.asStateFlow()

    private var activeScanJob: Job? = null

    init {
        refreshPermissionState()
        observeRepositories()
    }

    private fun observeRepositories() {
        viewModelScope.launch {
            combine(
                container.settingsRepository.settingsFlow,
                container.scanner.observeCachedEntries(),
                container.executor.observeBatches(),
                container.executor.observeTrash(),
            ) { settings, cachedEntries, batches, trash ->
                val mode = container.storageCoordinator.availableMode()
                val installed = WhatsAppDirectoryLocator.detectInstalledAccounts(app)
                val plan = RuleEngine.buildPlan(cachedEntries, settings.rules)
                val currentScan = _uiState.value.scanState
                val nextScanState = when {
                    currentScan is ScanScreenState.Scanning -> currentScan
                    currentScan is ScanScreenState.Error -> currentScan
                    mode == StorageAccessMode.UNAVAILABLE && cachedEntries.isEmpty() ->
                        ScanScreenState.NeedsPermission
                    else -> ScanScreenState.Ready(cachedEntries)
                }
                val dupGroups = buildDuplicateGroupsFromCached(cachedEntries)

                _uiState.value.copy(
                    onboardingCompleted = settings.onboardingCompleted || mode != StorageAccessMode.UNAVAILABLE,
                    accessMode = mode,
                    installedAccounts = installed,
                    scanState = nextScanState,
                    entries = cachedEntries,
                    duplicateGroups = dupGroups,
                    movePlan = plan,
                    batches = batches,
                    trashItems = trash,
                    rules = settings.rules,
                    themePreference = settings.themePreference,
                    useDynamicColor = settings.useDynamicColor,
                )
            }.collect { next ->
                _uiState.value = next
            }
        }
    }

    private fun buildDuplicateGroupsFromCached(entries: List<ScanEntry>): List<com.sorto.app.core.model.DuplicateGroup> {
        return entries
            .filter { it.duplicateGroupId != null && it.sha256 != null }
            .groupBy { it.duplicateGroupId!! }
            .values
            .mapNotNull { group ->
                if (group.size < 2) return@mapNotNull null
                val primary = group.firstOrNull { it.isPrimaryCopy } ?: group.first()
                val duplicates = group.filter { it.id != primary.id }
                com.sorto.app.core.model.DuplicateGroup(
                    groupId = primary.duplicateGroupId!!,
                    sha256 = primary.sha256!!,
                    sizeBytes = primary.sizeBytes,
                    primary = primary,
                    duplicates = duplicates,
                )
            }
            .sortedByDescending { it.reclaimableBytes }
    }

    fun refreshPermissionState() {
        val mode = container.storageCoordinator.availableMode()
        val installed = WhatsAppDirectoryLocator.detectInstalledAccounts(app)
        _uiState.update { current ->
            val updatedScanState = if (mode != StorageAccessMode.UNAVAILABLE && current.scanState is ScanScreenState.Error) {
                ScanScreenState.Ready(current.entries)
            } else if (mode == StorageAccessMode.UNAVAILABLE && current.entries.isEmpty()) {
                ScanScreenState.NeedsPermission
            } else {
                current.scanState
            }
            current.copy(
                accessMode = mode,
                installedAccounts = installed,
                onboardingCompleted = current.onboardingCompleted || mode != StorageAccessMode.UNAVAILABLE,
                scanState = updatedScanState,
            )
        }
    }

    fun onSafSourceTreeSelected(uri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                app.contentResolver.takePersistableUriPermission(uri, flags)
            }.onFailure {
                runCatching {
                    app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            }
            container.settingsRepository.addSafTreeUri(uri.toString())
            refreshPermissionState()
            startScan()
        }
    }

    fun onSafDestinationTreeSelected(uri: Uri) {
        viewModelScope.launch {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching {
                app.contentResolver.takePersistableUriPermission(uri, flags)
            }
            container.settingsRepository.setSafDestinationTreeUri(uri.toString())
            showSnackbar("Saved SAF destination folder")
        }
    }

    fun completeOnboardingWithoutPermission() {
        viewModelScope.launch {
            container.settingsRepository.setOnboardingCompleted(true)
        }
    }

    fun startScan() {
        activeScanJob?.cancel()
        activeScanJob = viewModelScope.launch {
            val rules = _uiState.value.rules
            _uiState.update { it.copy(scanState = ScanScreenState.Scanning(0, "Starting scan")) }
            try {
                val snapshot = container.scanner.runScan(
                    detectDuplicates = rules.flagDuplicates,
                    onProgress = { progress ->
                        _uiState.update {
                            it.copy(
                                scanState = ScanScreenState.Scanning(
                                    visitedCount = progress.visitedCount,
                                    currentFolder = progress.currentFolder,
                                )
                            )
                        }
                    },
                )
                val mode = container.storageCoordinator.availableMode()
                _uiState.update {
                    it.copy(
                        accessMode = mode,
                        scanState = ScanScreenState.Ready(snapshot.entries),
                        selectedIds = emptySet(),
                    )
                }
            } catch (_: CancellationException) {
                _uiState.update { current ->
                    current.copy(scanState = ScanScreenState.Ready(current.entries))
                }
            } catch (ex: StorageAccessException.PermissionRevoked) {
                _uiState.update {
                    it.copy(
                        scanState = ScanScreenState.Error(
                            message = ex.message ?: "Storage access was revoked.",
                            isPermissionRevoked = true,
                        )
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        scanState = ScanScreenState.Error(
                            message = ex.message ?: "Scan failed.",
                            isPermissionRevoked = false,
                        )
                    )
                }
            }
        }
    }

    fun cancelScan() {
        activeScanJob?.cancel()
        activeScanJob = null
    }

    fun setCategoryFilter(filter: CategoryFilter) {
        _uiState.update { it.copy(activeCategoryFilter = filter) }
    }

    fun setAccountFilter(filter: AccountFilter) {
        _uiState.update { it.copy(activeAccountFilter = filter) }
    }

    fun toggleDiffView(showDiff: Boolean) {
        _uiState.update { it.copy(showDiffView = showDiff) }
    }

    fun toggleSelection(entryId: String) {
        _uiState.update { state ->
            val next = if (entryId in state.selectedIds) {
                state.selectedIds - entryId
            } else {
                state.selectedIds + entryId
            }
            state.copy(selectedIds = next)
        }
    }

    fun clearSelection() {
        _uiState.update { it.copy(selectedIds = emptySet()) }
    }

    fun selectAllFiltered() {
        _uiState.update { state ->
            state.copy(selectedIds = state.filteredEntries.map { it.id }.toSet())
        }
    }

    fun inspectEntry(entry: ScanEntry?) {
        _uiState.update { it.copy(inspectedEntry = entry) }
    }

    fun executeActivePlan(onlySelected: Boolean) {
        val state = _uiState.value
        val targetItems = if (onlySelected && state.selectedIds.isNotEmpty()) {
            state.movePlan.items.filter { it.entry.id in state.selectedIds }
        } else {
            state.movePlan.items
        }
        if (targetItems.isEmpty()) {
            showSnackbar("No matching files queued for organization")
            return
        }
        runPlanExecution(
            plan = MovePlan(targetItems),
            title = if (onlySelected) "Organized ${targetItems.size} selected files" else "Organized ${targetItems.size} WhatsApp files",
        )
    }

    fun moveSingleEntry(entry: ScanEntry) {
        val singlePlan = RuleEngine.buildPlan(listOf(entry), _uiState.value.rules)
        if (singlePlan.items.isEmpty()) {
            showSnackbar("No active rule applies to ${entry.name}")
            return
        }
        inspectEntry(null)
        runPlanExecution(singlePlan, title = "Organized ${entry.name}")
    }

    fun stageSelectedToTrash() {
        val state = _uiState.value
        val selected = state.entries.filter { it.id in state.selectedIds }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val summary = container.executor.stageToTrash(selected, state.rules)
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        selectedIds = emptySet(),
                        lastUndoableBatchId = summary.batchId,
                        snackbarMessage = "Staged ${summary.succeededCount} files to Trash",
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: "Failed to stage files",
                    )
                }
            }
        }
    }

    fun stageSingleToTrash(entry: ScanEntry) {
        inspectEntry(null)
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val summary = container.executor.stageToTrash(listOf(entry), _uiState.value.rules)
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        lastUndoableBatchId = if (summary.succeededCount > 0) summary.batchId else null,
                        snackbarMessage = if (summary.succeededCount > 0) {
                            "Staged ${entry.name} to Trash"
                        } else {
                            "Could not stage ${entry.name}"
                        },
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: "Failed to stage file to Trash",
                    )
                }
            }
        }
    }

    private fun runPlanExecution(plan: MovePlan, title: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val summary = container.executor.executePlan(plan, _uiState.value.rules, title)
                val msg = if (summary.failedCount > 0) {
                    "Moved ${summary.succeededCount} files (${summary.failedCount} skipped)"
                } else {
                    "Moved ${summary.succeededCount} files"
                }
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        selectedIds = emptySet(),
                        lastUndoableBatchId = if (summary.succeededCount > 0) summary.batchId else null,
                        snackbarMessage = msg,
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: "Organization failed",
                    )
                }
            }
        }
    }

    fun undoBatch(batchId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val restored = container.executor.undoBatch(batchId)
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        lastUndoableBatchId = null,
                        snackbarMessage = if (restored > 0) "Restored $restored files" else "Nothing restored (check folder permission)",
                    )
                }
                if (restored > 0) {
                    startScan()
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: "Undo failed",
                    )
                }
            }
        }
    }

    fun emptyTrash() {
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val deleted = container.executor.emptyTrash()
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = "Permanently deleted $deleted staged files",
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: "Failed to empty Trash",
                    )
                }
            }
        }
    }

    fun updateRules(transform: (OrganizationRuleConfig) -> OrganizationRuleConfig) {
        viewModelScope.launch {
            container.settingsRepository.updateRules(transform)
            val updated = container.settingsRepository.currentRules()
            ScheduledRuleWorker.syncSchedule(app, updated.enableBackgroundSchedule)
        }
    }

    fun setThemePreference(preference: ThemePreference) {
        viewModelScope.launch {
            container.settingsRepository.setThemePreference(preference)
        }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch {
            container.settingsRepository.setUseDynamicColor(enabled)
        }
    }

    fun showSnackbar(message: String) {
        _uiState.update { it.copy(snackbarMessage = message) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null, lastUndoableBatchId = null) }
    }
}
