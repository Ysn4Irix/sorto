package com.sorto.app

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import com.sorto.app.core.model.DuplicateGroup
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.MovePlan
import com.sorto.app.core.model.OperationBatchSummary
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.PlannedAction
import com.sorto.app.core.model.PlannedMove
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.core.model.StagedTrashItem
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.ui.CategoryFilter
import com.sorto.app.ui.ScanScreenState
import com.sorto.app.ui.SortoUiState
import com.sorto.app.ui.components.EmptyPermissionView
import com.sorto.app.ui.components.ErrorStateView
import com.sorto.app.ui.components.ScanningStateView
import com.sorto.app.ui.dashboard.OverviewScreen
import com.sorto.app.ui.history.JournalScreen
import com.sorto.app.ui.review.OrganizeScreen
import com.sorto.app.ui.rules.RulesScreen
import com.sorto.app.ui.theme.SortoTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w412dp-h915dp-xhdpi")
class SortoScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `empty permission view displays actions and handles SAF click`() {
        var safClicked = false

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                EmptyPermissionView(
                    onSelectSafFolder = { safClicked = true },
                    onRequestAllFiles = {},
                )
            }
        }
        composeRule.onNodeWithText("No WhatsApp folder granted").assertIsDisplayed()
        composeRule.onNodeWithText("Select WhatsApp Folder").performClick()
        assertTrue(safClicked)
    }

    @Test
    fun `scanning state view renders wavy progress counter and cancels scan`() {
        var cancelClicked = false

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                ScanningStateView(
                    visitedCount = 42,
                    currentFolder = "WhatsApp Images",
                    onCancel = { cancelClicked = true },
                )
            }
        }
        composeRule.onNodeWithText("42 files inspected").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel Scan").performClick()
        assertTrue(cancelClicked)
    }

    @Test
    fun `error state view shows re-grant CTA when SAF permission is revoked`() {
        var retryClicked = false

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                ErrorStateView(
                    message = "Permission lost",
                    isPermissionRevoked = true,
                    onRetrySaf = { retryClicked = true },
                    onEnableDirectAccess = {},
                    onRetryScan = {},
                )
            }
        }
        composeRule.onNodeWithText("Re-grant SAF Folder").performClick()
        assertTrue(retryClicked)
    }

    @Test
    fun `overview screen renders bento mosaic in 200 percent font scale and routes category tap`() {
        var openedCategory: CategoryFilter? = null
        val state = sampleReadyUiState()

        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2.0f)) {
                SortoTheme(themePreference = ThemePreference.DARK, useDynamicColor = false) {
                    OverviewScreen(
                        uiState = state,
                        onStartScan = {},
                        onCancelScan = {},
                        onSelectSafFolder = {},
                        onEnableDirectAccess = {},
                        onOpenCategory = { openedCategory = it },
                    )
                }
            }
        }

        composeRule.onNodeWithText("Detected WhatsApp storage").assertIsDisplayed()
        composeRule.onNodeWithText("Duplicates").performScrollTo().assertIsDisplayed().performClick()
        assertEquals(CategoryFilter.DUPLICATES, openedCategory)
    }

    @Test
    fun `organize screen switches filters and grid-diff modes cleanly`() {
        var toggledDiff: Boolean? = null
        var selectedFilter: CategoryFilter? = null
        val state = sampleReadyUiState()

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                OrganizeScreen(
                    uiState = state,
                    onSelectCategory = { selectedFilter = it },
                    onSelectAccount = {},
                    onToggleDiffView = { toggledDiff = it },
                    onToggleSelection = {},
                    onSelectAll = {},
                    onClearSelection = {},
                    onInspectEntry = {},
                    onExecutePlan = {},
                    onStageSelectedToTrash = {},
                    onRescan = {},
                    onPickSafFolder = {},
                )
            }
        }

        composeRule.onNodeWithText("Diff").performClick()
        assertEquals(true, toggledDiff)

        composeRule.onNodeWithText("Voice").performClick()
        assertEquals(CategoryFilter.VOICE, selectedFilter)
    }

    @Test
    fun `organize diff view toggles row selection via checkbox`() {
        var toggledId: String? = null
        val state = sampleReadyUiState().copy(
            showDiffView = true,
            selectedIds = setOf("img-1"),
        )

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                OrganizeScreen(
                    uiState = state,
                    onSelectCategory = {},
                    onSelectAccount = {},
                    onToggleDiffView = {},
                    onToggleSelection = { toggledId = it },
                    onSelectAll = {},
                    onClearSelection = {},
                    onInspectEntry = {},
                    onExecutePlan = {},
                    onStageSelectedToTrash = {},
                    onRescan = {},
                    onPickSafFolder = {},
                )
            }
        }

        composeRule.onNodeWithText("Move Selected").assertIsDisplayed()
        composeRule.onAllNodes(isToggleable()).onFirst().performClick()
        assertEquals("img-1", toggledId)
    }

    @Test
    fun `rules screen updates preset toggles`() {
        var updatedRule = false
        val state = sampleReadyUiState()

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                RulesScreen(
                    uiState = state,
                    onUpdateRules = { transform ->
                        transform(state.rules)
                        updatedRule = true
                    },
                    onPickSafSource = {},
                    onPickSafDestination = {},
                    onRequestAllFilesAccess = {},
                    onToggleSchedule = {},
                    onSetTheme = {},
                    onSetDynamicColor = {},
                )
            }
        }
        composeRule.onNodeWithText("Rules & Settings").assertIsDisplayed()
        composeRule.onNodeWithText("Isolate Sent/ media").performClick()
        assertTrue(updatedRule)
    }

    @Test
    fun `journal triggers batch undo and confirms permanent trash deletion`() {
        var undoneBatchId: String? = null
        var trashEmptied = false
        val state = sampleReadyUiState()

        composeRule.setContent {
            SortoTheme(useDynamicColor = false) {
                JournalScreen(
                    uiState = state,
                    onUndoBatch = { undoneBatchId = it },
                    onEmptyTrash = { trashEmptied = true },
                )
            }
        }
        composeRule.onNodeWithText("Undo Batch").performClick()
        assertEquals("batch-1", undoneBatchId)

        composeRule.onNodeWithText("Empty Staged Trash").performClick()
        composeRule.onNodeWithText("Delete Forever").performClick()
        assertTrue(trashEmptied)
    }

    private fun sampleReadyUiState(): SortoUiState {
        val img = ScanEntry(
            id = "img-1",
            account = WhatsAppAccount.STANDARD,
            category = MediaCategory.IMAGES,
            name = "IMG_001.jpg",
            relativePath = "Media/WhatsApp Images/IMG_001.jpg",
            sourceRef = "/storage/emulated/0/WhatsApp/Media/WhatsApp Images/IMG_001.jpg",
            isSafUri = false,
            sizeBytes = 250_000L,
            lastModifiedMillis = 1_760_000_000_000L,
            isSent = false,
            mimeType = "image/jpeg",
            duplicateGroupId = "grp1",
            isPrimaryCopy = true,
        )
        val dup = img.copy(
            id = "img-2",
            name = "IMG_001_copy.jpg",
            isSent = true,
            isPrimaryCopy = false,
        )
        val voice = ScanEntry(
            id = "voc-1",
            account = WhatsAppAccount.BUSINESS,
            category = MediaCategory.VOICE_NOTES,
            name = "PTT-01.opus",
            relativePath = "Media/WhatsApp Business Voice Notes/PTT-01.opus",
            sourceRef = "/storage/emulated/0/WhatsApp Business/Media/PTT-01.opus",
            isSafUri = false,
            sizeBytes = 64_000L,
            lastModifiedMillis = 1_760_000_100_000L,
            isSent = false,
            mimeType = "audio/ogg",
        )
        val entries = listOf(img, dup, voice)
        return SortoUiState(
            onboardingCompleted = true,
            accessMode = StorageAccessMode.DIRECT_ALL_FILES,
            installedAccounts = setOf(WhatsAppAccount.STANDARD, WhatsAppAccount.BUSINESS),
            scanState = ScanScreenState.Ready(entries),
            entries = entries,
            duplicateGroups = listOf(
                DuplicateGroup("grp1", "sha256", 250_000L, img, listOf(dup))
            ),
            movePlan = MovePlan(
                listOf(
                    PlannedMove("p1", img, "Images/2025-10", "IMG_001.jpg", PlannedAction.MOVE),
                    PlannedMove("p2", dup, ".trash", "IMG_001_copy.jpg", PlannedAction.STAGE_TRASH),
                )
            ),
            batches = listOf(
                OperationBatchSummary("batch-1", "Sorted 2 files", 1_760_000_200_000L, 2, 500_000L, false)
            ),
            trashItems = listOf(
                StagedTrashItem("t1", dup.sourceRef, false, "/tmp/trash/IMG_001_copy.jpg", "IMG_001_copy.jpg", 250_000L, 1_760_000_200_000L)
            ),
            rules = OrganizationRuleConfig(),
        )
    }
}
