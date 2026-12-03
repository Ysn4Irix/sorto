package com.sorto.app.ui

import androidx.annotation.StringRes
import com.sorto.app.R
import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OperationBatchSummary
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StagedTrashItem
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.core.model.WhatsAppAccount

enum class SortoDestination(val route: String, @StringRes val labelRes: Int) {
    HOME("home", R.string.nav_home),
    GRID("grid", R.string.nav_grid),
    RULES("rules", R.string.nav_rules),
    JOURNAL("log", R.string.nav_log),
}

enum class CategoryFilter(@StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    IMAGES(R.string.filter_images),
    VIDEO(R.string.filter_video),
    DOCUMENTS(R.string.filter_docs),
    VOICE(R.string.filter_voice),
    DUPLICATES(R.string.filter_duplicates),
}

enum class AccountFilter(@StringRes val labelRes: Int) {
    ALL(R.string.account_all),
    STANDARD(R.string.account_whatsapp),
    BUSINESS(R.string.account_business),
}

sealed interface ScanScreenState {
    data object NeedsPermission : ScanScreenState
    data class Scanning(val visitedCount: Int, val currentFolder: String) : ScanScreenState
    data class Ready(val entries: List<ScanEntry>) : ScanScreenState
    data class Error(val message: String, val isPermissionRevoked: Boolean) : ScanScreenState
}

data class SortoUiState(
    val onboardingCompleted: Boolean = false,
    val accessMode: StorageAccessMode = StorageAccessMode.UNAVAILABLE,
    val installedAccounts: Set<WhatsAppAccount> = emptySet(),
    val scanState: ScanScreenState = ScanScreenState.NeedsPermission,
    val entries: List<ScanEntry> = emptyList(),
    val duplicateGroups: List<DuplicateGroup> = emptyList(),
    val movePlan: MovePlan = MovePlan(emptyList()),
    val batches: List<OperationBatchSummary> = emptyList(),
    val trashItems: List<StagedTrashItem> = emptyList(),
    val rules: OrganizationRuleConfig = OrganizationRuleConfig(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val useDynamicColor: Boolean = true,
    val activeCategoryFilter: CategoryFilter = CategoryFilter.ALL,
    val activeAccountFilter: AccountFilter = AccountFilter.ALL,
    val selectedIds: Set<String> = emptySet(),
    val showDiffView: Boolean = false,
    val inspectedEntry: ScanEntry? = null,
    val isExecutingOperation: Boolean = false,
    val snackbarMessage: String? = null,
    val lastUndoableBatchId: String? = null,
) {
    val totalSizeBytes: Long
        get() = entries.sumOf { it.sizeBytes }

    val duplicateReclaimableBytes: Long
        get() = duplicateGroups.sumOf { it.reclaimableBytes }

    val filteredEntries: List<ScanEntry>
        get() = entries.filter { entry ->
            val accountMatch = when (activeAccountFilter) {
                AccountFilter.ALL -> true
                AccountFilter.STANDARD -> entry.account == WhatsAppAccount.STANDARD
                AccountFilter.BUSINESS -> entry.account == WhatsAppAccount.BUSINESS
            }
            val categoryMatch = when (activeCategoryFilter) {
                CategoryFilter.ALL -> true
                CategoryFilter.IMAGES -> entry.category == MediaCategory.IMAGES || entry.category == MediaCategory.ANIMATED_GIFS
                CategoryFilter.VIDEO -> entry.category == MediaCategory.VIDEO
                CategoryFilter.DOCUMENTS -> entry.category == MediaCategory.DOCUMENTS
                CategoryFilter.VOICE -> entry.category == MediaCategory.VOICE_NOTES || entry.category == MediaCategory.AUDIO
                CategoryFilter.DUPLICATES -> entry.duplicateGroupId != null && !entry.isPrimaryCopy
            }
            accountMatch && categoryMatch
        }
}
