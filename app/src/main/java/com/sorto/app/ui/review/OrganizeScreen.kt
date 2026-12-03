package com.sorto.app.ui.review

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.sorto.app.R
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.PlannedMove
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.ui.AccountFilter
import com.sorto.app.ui.CategoryFilter
import com.sorto.app.ui.SortoUiState
import com.sorto.app.ui.components.EmptyScanResultView
import com.sorto.app.ui.components.categoryIconRes
import com.sorto.app.ui.components.formatBytes
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii
import java.io.File

@Composable
fun OrganizeScreen(
    uiState: SortoUiState,
    onSelectCategory: (CategoryFilter) -> Unit,
    onSelectAccount: (AccountFilter) -> Unit,
    onToggleDiffView: (Boolean) -> Unit,
    onToggleSelection: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
    onInspectEntry: (ScanEntry) -> Unit,
    onExecutePlan: (Boolean) -> Unit,
    onStageSelectedToTrash: () -> Unit,
    onRescan: () -> Unit,
    onPickSafFolder: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showTrashConfirm by remember { mutableStateOf(false) }

    if (showTrashConfirm) {
        AlertDialog(
            onDismissRequest = { showTrashConfirm = false },
            title = { Text(stringResource(R.string.organize_trash_dialog_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.organize_trash_dialog_body,
                        uiState.selectedIds.size,
                        uiState.selectedIds.size,
                        uiState.rules.destinationFolderName,
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTrashConfirm = false
                        onStageSelectedToTrash()
                    },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.organize_stage_to_trash))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showTrashConfirm = false },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    val filtered = remember(uiState.entries, uiState.activeAccountFilter, uiState.activeCategoryFilter) {
        uiState.filteredEntries
    }
    val filteredPlanItems = remember(uiState.movePlan.items, filtered) {
        if (filtered.isEmpty() || uiState.movePlan.items.isEmpty()) {
            emptyList()
        } else {
            val allowedIds = filtered.mapTo(HashSet(filtered.size)) { it.id }
            uiState.movePlan.items.filter { it.entry.id in allowedIds }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(top = 12.dp),
    ) {
        // Header + Grid/Diff Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.organize_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.organize_subtitle,
                        filtered.size,
                        filtered.size,
                        uiState.movePlan.items.size,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(
                    selected = !uiState.showDiffView,
                    onClick = { onToggleDiffView(false) },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text(stringResource(R.string.organize_mode_grid))
                }
                SegmentedButton(
                    selected = uiState.showDiffView,
                    onClick = { onToggleDiffView(true) },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text(stringResource(R.string.organize_mode_diff))
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Account Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AccountFilter.entries.forEach { acc ->
                FilterChip(
                    selected = uiState.activeAccountFilter == acc,
                    onClick = { onSelectAccount(acc) },
                    label = { Text(stringResource(acc.labelRes)) },
                )
            }
        }

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CategoryFilter.entries.forEach { cat ->
                FilterChip(
                    selected = uiState.activeCategoryFilter == cat,
                    onClick = { onSelectCategory(cat) },
                    label = { Text(stringResource(cat.labelRes)) },
                )
            }
        }

        // Batch Selection & Action Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (uiState.selectedIds.isNotEmpty()) {
                FilledTonalButton(
                    onClick = onClearSelection,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Md),
                ) {
                    Text(stringResource(R.string.organize_clear_count, uiState.selectedIds.size))
                }
                FilledTonalButton(
                    onClick = { showTrashConfirm = true },
                    enabled = !uiState.isExecutingOperation,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Md),
                ) {
                    Text(stringResource(R.string.organize_trash))
                }
                Button(
                    onClick = { onExecutePlan(true) },
                    enabled = !uiState.isExecutingOperation,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Md),
                ) {
                    Text(stringResource(R.string.organize_move_selected))
                }
            } else {
                FilledTonalButton(
                    onClick = onSelectAll,
                    enabled = filtered.isNotEmpty(),
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Md),
                ) {
                    Text(stringResource(R.string.organize_select_all))
                }
                Button(
                    onClick = { onExecutePlan(false) },
                    enabled = !uiState.isExecutingOperation && uiState.movePlan.items.isNotEmpty(),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Md),
                ) {
                    Text(stringResource(R.string.organize_all_count, uiState.movePlan.items.size))
                }
            }
        }

        if (filtered.isEmpty() && !uiState.showDiffView) {
            EmptyScanResultView(
                onRescan = onRescan,
                onChangeFolder = onPickSafFolder,
                modifier = Modifier.weight(1f),
            )
        } else if (uiState.showDiffView) {
            DiffPreviewList(
                items = filteredPlanItems,
                selectedIds = uiState.selectedIds,
                destinationRoot = uiState.rules.destinationFolderName,
                onToggleSelection = onToggleSelection,
                onInspectEntry = onInspectEntry,
                modifier = Modifier.weight(1f),
            )
        } else {
            MediaThumbnailGrid(
                entries = filtered,
                selectedIds = uiState.selectedIds,
                onToggleSelection = onToggleSelection,
                onInspectEntry = onInspectEntry,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun MediaThumbnailGrid(
    entries: List<ScanEntry>,
    selectedIds: Set<String>,
    onToggleSelection: (String) -> Unit,
    onInspectEntry: (ScanEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(items = entries, key = { it.id }) { entry ->
            val isSelected = entry.id in selectedIds
            val isVisual = entry.category in setOf(
                MediaCategory.IMAGES,
                MediaCategory.VIDEO,
                MediaCategory.ANIMATED_GIFS,
                MediaCategory.STICKERS,
                MediaCategory.STATUSES,
            )
            Box(
                modifier = Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(SortoRadii.Md))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(role = Role.Button) { onInspectEntry(entry) },
            ) {
                if (isVisual) {
                    val data: Any = if (entry.isSafUri) entry.sourceRef.toUri() else File(entry.sourceRef)
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(data).build(),
                        contentDescription = entry.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            painter = painterResource(categoryIconRes(entry.category)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = entry.name,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 48dp accessible touch box for selection toggle
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .size(48.dp)
                        .clickable(role = Role.Checkbox) { onToggleSelection(entry.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        },
                        modifier = Modifier.size(26.dp),
                    ) {
                        if (isSelected) {
                            Icon(
                                painter = painterResource(R.drawable.ic_check),
                                contentDescription = stringResource(R.string.label_selected),
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.padding(4.dp),
                            )
                        }
                    }
                }

                if (entry.duplicateGroupId != null && !entry.isPrimaryCopy) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(SortoRadii.Sm),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.organize_duplicate_badge),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DiffPreviewList(
    items: List<PlannedMove>,
    selectedIds: Set<String>,
    destinationRoot: String,
    onToggleSelection: (String) -> Unit,
    onInspectEntry: (ScanEntry) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(items = items, key = { it.id }) { planned ->
            val isSelected = planned.entry.id in selectedIds
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(SortoRadii.Xl))
                    .clickable(role = Role.Button) { onInspectEntry(planned.entry) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelection(planned.entry.id) },
                        modifier = Modifier.size(48.dp),
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = planned.entry.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(R.string.organize_diff_from, planned.entry.relativePath),
                            style = MonoStatTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = stringResource(
                                R.string.organize_diff_to,
                                destinationRoot,
                                planned.targetRelativeDir,
                                planned.targetFileName,
                            ),
                            style = MonoStatTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = formatBytes(planned.entry.sizeBytes),
                        style = MonoStatTextStyle,
                    )
                }
            }
        }
    }
}
