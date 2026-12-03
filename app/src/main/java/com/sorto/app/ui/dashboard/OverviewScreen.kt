package com.sorto.app.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.ui.CategoryFilter
import com.sorto.app.ui.ScanScreenState
import com.sorto.app.ui.SortoUiState
import com.sorto.app.ui.components.EmptyPermissionView
import com.sorto.app.ui.components.EmptyScanResultView
import com.sorto.app.ui.components.ErrorStateView
import com.sorto.app.ui.components.ScanningStateView
import com.sorto.app.ui.components.SortoWavyProgressIndicator
import com.sorto.app.ui.components.accessModeLabelRes
import com.sorto.app.ui.components.categoryIconRes
import com.sorto.app.ui.components.categoryLabelRes
import com.sorto.app.ui.components.formatBytes
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii
import java.io.File

@Composable
fun OverviewScreen(
    uiState: SortoUiState,
    onStartScan: () -> Unit,
    onCancelScan: () -> Unit,
    onSelectSafFolder: () -> Unit,
    onEnableDirectAccess: () -> Unit,
    onOpenCategory: (CategoryFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val scan = uiState.scanState) {
        is ScanScreenState.NeedsPermission -> {
            EmptyPermissionView(
                onSelectSafFolder = onSelectSafFolder,
                onRequestAllFiles = onEnableDirectAccess,
                modifier = modifier,
            )
            return
        }
        is ScanScreenState.Scanning -> {
            ScanningStateView(
                visitedCount = scan.visitedCount,
                currentFolder = scan.currentFolder,
                onCancel = onCancelScan,
                modifier = modifier,
            )
            return
        }
        is ScanScreenState.Error -> {
            ErrorStateView(
                message = scan.message,
                isPermissionRevoked = scan.isPermissionRevoked,
                onRetrySaf = onSelectSafFolder,
                onEnableDirectAccess = onEnableDirectAccess,
                onRetryScan = onStartScan,
                modifier = modifier,
            )
            return
        }
        is ScanScreenState.Ready -> {
            if (uiState.entries.isEmpty()) {
                EmptyScanResultView(
                    onRescan = onStartScan,
                    onChangeFolder = onSelectSafFolder,
                    modifier = modifier,
                )
                return
            }
        }
    }

    val entries = uiState.entries
    val summary = remember(entries) {
        val previewImages = ArrayList<ScanEntry>(4)
        var imageCount = 0
        var imageBytes = 0L
        var voiceCount = 0
        var voiceBytes = 0L
        var videoCount = 0
        var videoBytes = 0L
        var docCount = 0
        var docBytes = 0L
        var stickerCount = 0
        var stickerBytes = 0L
        var statusCount = 0
        var statusBytes = 0L

        for (entry in entries) {
            when (entry.category) {
                MediaCategory.IMAGES, MediaCategory.ANIMATED_GIFS -> {
                    imageCount++
                    imageBytes += entry.sizeBytes
                    if (previewImages.size < 4) previewImages += entry
                }
                MediaCategory.VOICE_NOTES, MediaCategory.AUDIO -> {
                    voiceCount++
                    voiceBytes += entry.sizeBytes
                }
                MediaCategory.VIDEO -> {
                    videoCount++
                    videoBytes += entry.sizeBytes
                }
                MediaCategory.DOCUMENTS -> {
                    docCount++
                    docBytes += entry.sizeBytes
                }
                MediaCategory.STICKERS -> {
                    stickerCount++
                    stickerBytes += entry.sizeBytes
                }
                MediaCategory.STATUSES -> {
                    statusCount++
                    statusBytes += entry.sizeBytes
                }
                MediaCategory.OTHER -> Unit
            }
        }

        val remaining = buildList {
            if (videoCount > 0) add(OverviewCategoryStat(MediaCategory.VIDEO, videoCount, videoBytes))
            if (docCount > 0) add(OverviewCategoryStat(MediaCategory.DOCUMENTS, docCount, docBytes))
            if (stickerCount > 0) add(OverviewCategoryStat(MediaCategory.STICKERS, stickerCount, stickerBytes))
            if (statusCount > 0) add(OverviewCategoryStat(MediaCategory.STATUSES, statusCount, statusBytes))
        }
        OverviewSummary(
            imagePreview = previewImages,
            imageCount = imageCount,
            imageBytes = imageBytes,
            voiceCount = voiceCount,
            voiceBytes = voiceBytes,
            remainingCategories = remaining,
        )
    }

    val queuedRatio = if (entries.isEmpty()) {
        0f
    } else {
        (uiState.movePlan.items.size.toFloat() / entries.size.toFloat()).coerceIn(0f, 1f)
    }

    val accessLabel = stringResource(accessModeLabelRes(uiState.accessMode))

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = pluralStringResource(R.plurals.overview_header_meta, entries.size, accessLabel, entries.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilledTonalButton(
                    onClick = onStartScan,
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Lg),
                ) {
                    Text(stringResource(R.string.overview_rescan))
                }
            }
        }

        // Concept 2 Hero Storage Card (28dp radius + SortoWavyProgressIndicator)
        item(key = "hero_card") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Hero),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Column {
                            Text(
                                text = stringResource(R.string.overview_storage_title),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = formatBytes(uiState.totalSizeBytes),
                                style = MaterialTheme.typography.displaySmall,
                            )
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.overview_queued_count,
                                uiState.movePlan.items.size,
                                uiState.movePlan.items.size,
                            ),
                            style = MonoStatTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }

                    SortoWavyProgressIndicator(
                        progress = { if (queuedRatio > 0f) queuedRatio else 0.05f },
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.secondaryContainer,
                    )

                    Text(
                        text = pluralStringResource(
                            R.plurals.overview_queued_summary,
                            uiState.movePlan.items.size,
                            formatBytes(uiState.movePlan.totalBytes),
                            uiState.movePlan.items.size,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Concept 2 Asymmetric 2-Column Bento Mosaic
        item(key = "bento_mosaic") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Left tall tile: Images 2x2 real thumbnail collage
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = RoundedCornerShape(SortoRadii.BentoTile),
                    modifier = Modifier
                        .weight(1f)
                        .height(216.dp)
                        .clip(RoundedCornerShape(SortoRadii.BentoTile))
                        .clickable(role = Role.Button) { onOpenCategory(CategoryFilter.IMAGES) },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        PhotoCollage2x2(
                            entries = summary.imagePreview,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(126.dp),
                        )
                        Column {
                            Text(
                                text = stringResource(R.string.category_images),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = stringResource(
                                    R.string.overview_images_meta,
                                    formatBytes(summary.imageBytes),
                                    summary.imageCount,
                                ),
                                style = MonoStatTextStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Right stacked pair: Duplicates (Tertiary Ochre) + Voice Notes (Secondary)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(216.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val dupCopyCount = uiState.duplicateGroups.sumOf { it.duplicates.size }
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        ),
                        shape = RoundedCornerShape(SortoRadii.BentoTile),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(SortoRadii.BentoTile))
                            .clickable(role = Role.Button) { onOpenCategory(CategoryFilter.DUPLICATES) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_duplicate),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "$dupCopyCount",
                                    style = MonoStatTextStyle,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.filter_duplicates),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                Text(
                                    text = formatBytes(uiState.duplicateReclaimableBytes),
                                    style = MonoStatTextStyle,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                            }
                        }
                    }

                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        ),
                        shape = RoundedCornerShape(SortoRadii.Xl),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(SortoRadii.Xl))
                            .clickable(role = Role.Button) { onOpenCategory(CategoryFilter.VOICE) },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_voice),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Text(
                                    text = "${summary.voiceCount}",
                                    style = MonoStatTextStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.overview_voice_audio_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = formatBytes(summary.voiceBytes),
                                    style = MonoStatTextStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }
            }
        }

        items(
            items = summary.remainingCategories,
            key = { stat -> stat.category.name },
        ) { stat ->
            val targetFilter = when (stat.category) {
                MediaCategory.VIDEO -> CategoryFilter.VIDEO
                MediaCategory.DOCUMENTS -> CategoryFilter.DOCUMENTS
                else -> CategoryFilter.ALL
            }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(SortoRadii.Xl))
                    .clickable(role = Role.Button) { onOpenCategory(targetFilter) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(SortoRadii.Md),
                        ) {
                            Icon(
                                painter = painterResource(categoryIconRes(stat.category)),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier
                                    .padding(10.dp)
                                    .size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(categoryLabelRes(stat.category)),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = pluralStringResource(R.plurals.overview_category_items, stat.count, stat.count),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = formatBytes(stat.totalBytes),
                        style = MonoStatTextStyle,
                    )
                }
            }
        }
    }
}

@Composable
private fun PhotoCollage2x2(
    entries: List<ScanEntry>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        for (rowIdx in 0..1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                for (colIdx in 0..1) {
                    val idx = rowIdx * 2 + colIdx
                    val item = entries.getOrNull(idx)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(SortoRadii.Sm))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item != null) {
                            val data: Any = if (item.isSafUri) item.sourceRef.toUri() else File(item.sourceRef)
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(data).build(),
                                contentDescription = item.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_image),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class OverviewCategoryStat(
    val category: MediaCategory,
    val count: Int,
    val totalBytes: Long,
)

private data class OverviewSummary(
    val imagePreview: List<ScanEntry>,
    val imageCount: Int,
    val imageBytes: Long,
    val voiceCount: Int,
    val voiceBytes: Long,
    val remainingCategories: List<OverviewCategoryStat>,
)
