package com.sorto.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import coil3.request.ImageRequest
import com.sorto.app.R
import com.sorto.app.core.model.MediaCategory
import com.sorto.app.core.model.ScanEntry
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii
import me.saket.telephoto.zoomable.coil3.ZoomableAsyncImage
import me.saket.telephoto.zoomable.rememberZoomableImageState
import me.saket.telephoto.zoomable.rememberZoomableState
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MediaInspectSheet(
    entry: ScanEntry,
    onDismiss: () -> Unit,
    onMoveNow: (ScanEntry) -> Unit,
    onStageTrash: (ScanEntry) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val model: Any = if (entry.isSafUri) entry.sourceRef.toUri() else File(entry.sourceRef)
    val isZoomableImage = entry.category in setOf(
        MediaCategory.IMAGES,
        MediaCategory.ANIMATED_GIFS,
        MediaCategory.STICKERS,
        MediaCategory.STATUSES,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = SortoRadii.Hero, topEnd = SortoRadii.Hero),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = entry.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            if (isZoomableImage) {
                val zoomState = rememberZoomableState()
                val imageState = rememberZoomableImageState(zoomState)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(SortoRadii.Xl))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                ) {
                    ZoomableAsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(model)
                            .build(),
                        contentDescription = entry.name,
                        state = imageState,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(RoundedCornerShape(SortoRadii.Xl))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            painter = painterResource(categoryIconRes(entry.category)),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(
                                R.string.sheet_account_category,
                                stringResource(accountLabelRes(entry.account)),
                                stringResource(categoryLabelRes(entry.category)),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(
                        R.string.sheet_size_date,
                        formatBytes(entry.sizeBytes),
                        formatShortDate(entry.lastModifiedMillis),
                    ),
                    style = MonoStatTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = entry.relativePath,
                    style = MonoStatTextStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.duplicateGroupId != null && !entry.isPrimaryCopy) {
                    Text(
                        text = stringResource(R.string.sheet_duplicate_notice),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                FilledTonalButton(
                    onClick = { onStageTrash(entry) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Lg),
                ) {
                    Text(stringResource(R.string.sheet_stage_trash))
                }
                Button(
                    onClick = { onMoveNow(entry) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Lg),
                ) {
                    Text(stringResource(R.string.sheet_organize_now))
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(SortoRadii.Lg),
            ) {
                Text(stringResource(R.string.action_close))
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}
