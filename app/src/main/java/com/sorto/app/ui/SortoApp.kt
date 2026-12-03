package com.sorto.app.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.core.net.toUri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sorto.app.R
import com.sorto.app.ui.components.FloatingPillNavigationDock
import com.sorto.app.ui.components.MediaInspectSheet
import com.sorto.app.ui.components.SortoNavigationRail
import com.sorto.app.ui.dashboard.OverviewScreen
import com.sorto.app.ui.history.JournalScreen
import com.sorto.app.ui.onboarding.OnboardingScreen
import com.sorto.app.ui.review.OrganizeScreen
import com.sorto.app.ui.rules.RulesScreen
import com.sorto.app.ui.theme.SortoTheme

@Composable
fun SortoApp(
    viewModel: SortoViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    val safSourceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onSafSourceTreeSelected(uri)
        }
    }

    val safDestinationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree(),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onSafDestinationTreeSelected(uri)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { _ ->
        viewModel.updateRules { it.copy(enableBackgroundSchedule = true) }
    }

    val launchSafSourcePicker: () -> Unit = {
        val initialUri = runCatching {
            DocumentsContract.buildDocumentUri(
                "com.android.externalstorage.documents",
                "primary:Android/media/com.whatsapp/WhatsApp",
            )
        }.getOrNull()
        safSourceLauncher.launch(initialUri)
    }

    val launchAllFilesSettings: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appIntent = Intent(
                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                "package:${context.packageName}".toUri(),
            )
            runCatching { context.startActivity(appIntent) }.onFailure {
                context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            }
        } else {
            val detailsIntent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:${context.packageName}".toUri(),
            )
            context.startActivity(detailsIntent)
        }
    }

    LifecycleResumeEffect(Unit) {
        viewModel.refreshPermissionState()
        onPauseOrDispose {}
    }

    val undoActionLabel = stringResource(R.string.action_undo)
    LaunchedEffect(uiState.snackbarMessage, uiState.lastUndoableBatchId, undoActionLabel) {
        val message = uiState.snackbarMessage ?: return@LaunchedEffect
        val undoBatchId = uiState.lastUndoableBatchId
        val result = snackbarHostState.showSnackbar(
            message = message,
            actionLabel = if (undoBatchId != null) undoActionLabel else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed && undoBatchId != null) {
            viewModel.undoBatch(undoBatchId)
        }
        viewModel.clearSnackbar()
    }

    SortoTheme(
        themePreference = uiState.themePreference,
        useDynamicColor = uiState.useDynamicColor,
    ) {
        var skippedOnboarding by rememberSaveable { mutableStateOf(false) }

        if (!uiState.onboardingCompleted && !skippedOnboarding) {
            OnboardingScreen(
                accessMode = uiState.accessMode,
                installedAccounts = uiState.installedAccounts,
                onPickSafFolder = launchSafSourcePicker,
                onRequestAllFilesAccess = launchAllFilesSettings,
                onContinueToApp = {
                    skippedOnboarding = true
                    viewModel.completeOnboardingWithoutPermission()
                },
            )
            return@SortoTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: SortoDestination.HOME.route
        val currentDestination = SortoDestination.entries.firstOrNull { it.route == currentRoute }
            ?: SortoDestination.HOME

        val navigateTo: (SortoDestination) -> Unit = { dest ->
            navController.navigate(dest.route) {
                popUpTo(SortoDestination.HOME.route) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        val fabIcon = if (currentDestination == SortoDestination.GRID) {
            R.drawable.ic_check
        } else {
            R.drawable.ic_search
        }
        val fabDescription = stringResource(
            if (currentDestination == SortoDestination.GRID) {
                R.string.fab_desc_organize
            } else {
                R.string.fab_desc_scan
            }
        )
        val onFabClick: () -> Unit = {
            if (currentDestination == SortoDestination.GRID) {
                viewModel.executeActivePlan(onlySelected = uiState.selectedIds.isNotEmpty())
            } else {
                viewModel.startScan()
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                snackbarHost = {
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.padding(bottom = if (useRail) 16.dp else 80.dp),
                    )
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        SortoNavigationRail(
                            currentDestination = currentDestination,
                            onNavigate = navigateTo,
                            onPrimaryFabClick = onFabClick,
                            fabContentDescription = fabDescription,
                            fabIconRes = fabIcon,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .statusBarsPadding(),
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = SortoDestination.HOME.route,
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable(SortoDestination.HOME.route) {
                                OverviewScreen(
                                    uiState = uiState,
                                    onStartScan = { viewModel.startScan() },
                                    onCancelScan = { viewModel.cancelScan() },
                                    onSelectSafFolder = launchSafSourcePicker,
                                    onEnableDirectAccess = launchAllFilesSettings,
                                    onOpenCategory = { filter ->
                                        viewModel.setCategoryFilter(filter)
                                        navigateTo(SortoDestination.GRID)
                                    },
                                )
                            }
                            composable(SortoDestination.GRID.route) {
                                OrganizeScreen(
                                    uiState = uiState,
                                    onSelectCategory = { viewModel.setCategoryFilter(it) },
                                    onSelectAccount = { viewModel.setAccountFilter(it) },
                                    onToggleDiffView = { viewModel.toggleDiffView(it) },
                                    onToggleSelection = { viewModel.toggleSelection(it) },
                                    onSelectAll = { viewModel.selectAllFiltered() },
                                    onClearSelection = { viewModel.clearSelection() },
                                    onInspectEntry = { viewModel.inspectEntry(it) },
                                    onExecutePlan = { onlySelected -> viewModel.executeActivePlan(onlySelected) },
                                    onStageSelectedToTrash = { viewModel.stageSelectedToTrash() },
                                    onRescan = { viewModel.startScan() },
                                    onPickSafFolder = launchSafSourcePicker,
                                )
                            }
                            composable(SortoDestination.RULES.route) {
                                RulesScreen(
                                    uiState = uiState,
                                    onUpdateRules = { viewModel.updateRules(it) },
                                    onPickSafSource = launchSafSourcePicker,
                                    onPickSafDestination = { safDestinationLauncher.launch(null) },
                                    onRequestAllFilesAccess = launchAllFilesSettings,
                                    onToggleSchedule = { enabled ->
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            viewModel.updateRules { it.copy(enableBackgroundSchedule = enabled) }
                                        }
                                    },
                                    onSetTheme = { viewModel.setThemePreference(it) },
                                    onSetDynamicColor = { viewModel.setUseDynamicColor(it) },
                                )
                            }
                            composable(SortoDestination.JOURNAL.route) {
                                JournalScreen(
                                    uiState = uiState,
                                    onUndoBatch = { viewModel.undoBatch(it) },
                                    onEmptyTrash = { viewModel.emptyTrash() },
                                )
                            }
                        }

                        if (!useRail) {
                            FloatingPillNavigationDock(
                                currentDestination = currentDestination,
                                onNavigate = navigateTo,
                                onPrimaryFabClick = onFabClick,
                                fabContentDescription = fabDescription,
                                fabIconRes = fabIcon,
                                modifier = Modifier.align(Alignment.BottomCenter),
                            )
                        }
                    }
                }
            }
        }

        val inspected = uiState.inspectedEntry
        if (inspected != null) {
            MediaInspectSheet(
                entry = inspected,
                onDismiss = { viewModel.inspectEntry(null) },
                onMoveNow = { viewModel.moveSingleEntry(it) },
                onStageTrash = { viewModel.stageSingleToTrash(it) },
            )
        }
    }
}
