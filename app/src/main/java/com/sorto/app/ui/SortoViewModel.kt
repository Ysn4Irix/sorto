package com.sorto.app.ui

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.sorto.app.R
import com.sorto.app.SortoApplication
import com.sorto.app.core.data.AppSettings
import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OperationBatchSummary
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StagedTrashItem
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.core.scanner.RuleEngine
import com.sorto.app.core.scanner.ScanStage
import com.sorto.app.core.storage.StorageAccessException
import com.sorto.app.core.storage.WhatsAppDirectoryLocator
import com.sorto.app.worker.ScheduledRuleWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SortoViewModel(application: Application) : AndroidViewModel(application) {

    private data class RepositoryInputs(
        val settings: AppSettings,
        val cachedEntries: List<ScanEntry>,
        val batches: List<OperationBatchSummary>,
        val trashItems: List<StagedTrashItem>,
    )

    private data class RepositoryUpdate(
        val accessMode: StorageAccessMode,
        val settings: AppSettings,
        val entries: List<ScanEntry>,
        val duplicateGroups: List<DuplicateGroup>,
        val movePlan: MovePlan,
        val batches: List<OperationBatchSummary>,
        val trashItems: List<StagedTrashItem>,
    )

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
            var prevEntries: List<ScanEntry>? = null
            var prevRules: OrganizationRuleConfig? = null
            var prevPlan = MovePlan(emptyList())
            var prevDupGroups: List<DuplicateGroup> = emptyList()

            combine(
                container.settingsRepository.settingsFlow,
                container.scanner.observeCachedEntries(),
                container.executor.observeBatches(),
                container.executor.observeTrash(),
            ) { settings, cachedEntries, batches, trash ->
                RepositoryInputs(settings, cachedEntries, batches, trash)
            }
                .map { (settings, cachedEntries, batches, trash) ->
                    val entriesChanged = cachedEntries !== prevEntries && cachedEntries != prevEntries
                    val rulesChanged = settings.rules != prevRules
                    if (entriesChanged) {
                        prevDupGroups = buildDuplicateGroupsFromCached(cachedEntries)
                    }
                    if (entriesChanged || rulesChanged) {
                        prevPlan = RuleEngine.buildPlan(cachedEntries, settings.rules)
                    }
                    prevEntries = cachedEntries
                    prevRules = settings.rules

                    val mode = withContext(Dispatchers.IO) {
                        container.storageCoordinator.availableMode()
                    }
                    RepositoryUpdate(
                        accessMode = mode,
                        settings = settings,
                        entries = cachedEntries,
                        duplicateGroups = prevDupGroups,
                        movePlan = prevPlan,
                        batches = batches,
                        trashItems = trash,
                    )
                }
                .flowOn(Dispatchers.Default)
                .collect { repo ->
                    _uiState.update { current ->
                        val nextScanState = when (val currentScan = current.scanState) {
                            is ScanScreenState.Scanning -> currentScan
                            is ScanScreenState.Error -> currentScan
                            else -> if (repo.accessMode == StorageAccessMode.UNAVAILABLE && repo.entries.isEmpty()) {
                                ScanScreenState.NeedsPermission
                            } else {
                                ScanScreenState.Ready(repo.entries)
                            }
                        }
                        current.copy(
                            onboardingCompleted = repo.settings.onboardingCompleted || repo.accessMode != StorageAccessMode.UNAVAILABLE,
                            accessMode = repo.accessMode,
                            scanState = nextScanState,
                            entries = repo.entries,
                            duplicateGroups = repo.duplicateGroups,
                            movePlan = repo.movePlan,
                            batches = repo.batches,
                            trashItems = repo.trashItems,
                            rules = repo.settings.rules,
                            themePreference = repo.settings.themePreference,
                            useDynamicColor = repo.settings.useDynamicColor,
                        )
                    }
                }
        }
    }

    private fun buildDuplicateGroupsFromCached(entries: List<ScanEntry>): List<DuplicateGroup> {
        return entries
            .filter { it.duplicateGroupId != null && it.sha256 != null }
            .groupBy { it.duplicateGroupId!! }
            .values
            .mapNotNull { group ->
                if (group.size < 2) return@mapNotNull null
                val primary = group.firstOrNull { it.isPrimaryCopy } ?: group.first()
                val duplicates = group.filter { it.id != primary.id }
                DuplicateGroup(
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
        viewModelScope.launch {
            val (mode, installed) = withContext(Dispatchers.IO) {
                container.storageCoordinator.availableMode() to
                    WhatsAppDirectoryLocator.detectInstalledAccounts(app)
            }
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
            showSnackbar(app.getString(R.string.msg_saved_saf_destination))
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
            _uiState.update {
                it.copy(scanState = ScanScreenState.Scanning(0, app.getString(R.string.state_scanning_starting)))
            }
            try {
                val snapshot = container.scanner.runScan(
                    detectDuplicates = rules.flagDuplicates,
                    onProgress = { progress ->
                        val folderLabel = when (progress.stage) {
                            ScanStage.SCANNING_FILES -> progress.currentFolder
                            ScanStage.CHECKING_DUPLICATES -> app.getString(
                                R.string.state_scanning_duplicates,
                                progress.visitedCount,
                                progress.totalCount.coerceAtLeast(progress.visitedCount),
                            )
                            ScanStage.SAVING_INDEX -> app.getString(R.string.state_scanning_indexing)
                        }
                        _uiState.update {
                            it.copy(
                                scanState = ScanScreenState.Scanning(
                                    visitedCount = progress.visitedCount,
                                    currentFolder = folderLabel,
                                )
                            )
                        }
                    },
                )
                val mode = withContext(Dispatchers.IO) {
                    container.storageCoordinator.availableMode()
                }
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
                            message = ex.message ?: app.getString(R.string.msg_permission_revoked),
                            isPermissionRevoked = true,
                        )
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        scanState = ScanScreenState.Error(
                            message = ex.message ?: app.getString(R.string.msg_scan_failed),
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
            showSnackbar(app.getString(R.string.msg_no_queued_files))
            return
        }
        runPlanExecution(
            plan = MovePlan(targetItems),
            title = if (onlySelected) {
                app.resources.getQuantityString(R.plurals.batch_title_organized_selected, targetItems.size, targetItems.size)
            } else {
                app.resources.getQuantityString(R.plurals.batch_title_organized_all, targetItems.size, targetItems.size)
            },
        )
    }

    fun moveSingleEntry(entry: ScanEntry) {
        val singlePlan = RuleEngine.buildPlan(listOf(entry), _uiState.value.rules)
        if (singlePlan.items.isEmpty()) {
            showSnackbar(app.getString(R.string.msg_no_rule_for_file, entry.name))
            return
        }
        inspectEntry(null)
        runPlanExecution(singlePlan, title = app.getString(R.string.batch_title_organized_single, entry.name))
    }

    fun stageSelectedToTrash() {
        val state = _uiState.value
        val selected = state.entries.filter { it.id in state.selectedIds }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExecutingOperation = true) }
            try {
                val batchTitle = app.resources.getQuantityString(
                    R.plurals.batch_title_staged_trash,
                    selected.size,
                    selected.size,
                )
                val summary = container.executor.stageToTrash(selected, state.rules, batchTitle)
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        selectedIds = emptySet(),
                        lastUndoableBatchId = summary.batchId,
                        snackbarMessage = app.resources.getQuantityString(
                            R.plurals.msg_staged_many_trash,
                            summary.succeededCount,
                            summary.succeededCount,
                        ),
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: app.getString(R.string.msg_stage_many_failed),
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
                val batchTitle = app.resources.getQuantityString(R.plurals.batch_title_staged_trash, 1, 1)
                val summary = container.executor.stageToTrash(listOf(entry), _uiState.value.rules, batchTitle)
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        lastUndoableBatchId = if (summary.succeededCount > 0) summary.batchId else null,
                        snackbarMessage = if (summary.succeededCount > 0) {
                            app.getString(R.string.msg_staged_single_trash, entry.name)
                        } else {
                            app.getString(R.string.msg_stage_single_failed_item, entry.name)
                        },
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: app.getString(R.string.msg_stage_single_failed),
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
                    app.resources.getQuantityString(
                        R.plurals.msg_moved_partial,
                        summary.succeededCount,
                        summary.succeededCount,
                        summary.failedCount,
                    )
                } else {
                    app.resources.getQuantityString(
                        R.plurals.msg_moved_success,
                        summary.succeededCount,
                        summary.succeededCount,
                    )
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
                        snackbarMessage = ex.message ?: app.getString(R.string.msg_organization_failed),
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
                        snackbarMessage = if (restored > 0) {
                            app.resources.getQuantityString(R.plurals.msg_restored_files, restored, restored)
                        } else {
                            app.getString(R.string.msg_nothing_restored)
                        },
                    )
                }
                if (restored > 0) {
                    startScan()
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: app.getString(R.string.msg_undo_failed),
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
                        snackbarMessage = app.resources.getQuantityString(R.plurals.msg_trash_emptied, deleted, deleted),
                    )
                }
            } catch (ex: Exception) {
                _uiState.update {
                    it.copy(
                        isExecutingOperation = false,
                        snackbarMessage = ex.message ?: app.getString(R.string.msg_trash_empty_failed),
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
