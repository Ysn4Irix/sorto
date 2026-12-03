package com.sorto.app.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.sorto.app.R
import com.sorto.app.ui.SortoUiState
import com.sorto.app.ui.components.formatBytes
import com.sorto.app.ui.components.formatShortDate
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii

@Composable
fun JournalScreen(
    uiState: SortoUiState,
    onUndoBatch: (String) -> Unit,
    onEmptyTrash: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showEmptyConfirm by remember { mutableStateOf(false) }

    if (showEmptyConfirm) {
        val totalTrashBytes = uiState.trashItems.sumOf { it.sizeBytes }
        AlertDialog(
            onDismissRequest = { showEmptyConfirm = false },
            title = {
                Text(
                    pluralStringResource(
                        R.plurals.journal_empty_dialog_title,
                        uiState.trashItems.size,
                        uiState.trashItems.size,
                    )
                )
            },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.journal_empty_dialog_body,
                        uiState.trashItems.size,
                        uiState.trashItems.size,
                        formatBytes(totalTrashBytes),
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyConfirm = false
                        onEmptyTrash()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.journal_delete_forever))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showEmptyConfirm = false },
                    modifier = Modifier.height(48.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = stringResource(R.string.journal_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = stringResource(R.string.journal_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "trash_staging") {
            val trashBytes = uiState.trashItems.sumOf { it.sizeBytes }
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.journal_trash_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                        Text(
                            text = pluralStringResource(
                                R.plurals.journal_trash_stats,
                                uiState.trashItems.size,
                                uiState.trashItems.size,
                                formatBytes(trashBytes),
                            ),
                            style = MonoStatTextStyle,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                        )
                    }
                    Text(
                        text = stringResource(R.string.journal_trash_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    if (uiState.trashItems.isNotEmpty()) {
                        Button(
                            onClick = { showEmptyConfirm = true },
                            enabled = !uiState.isExecutingOperation,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(SortoRadii.Lg),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_trash),
                                contentDescription = null,
                            )
                            Spacer(Modifier.padding(4.dp))
                            Text(stringResource(R.string.journal_empty_trash_cta))
                        }
                    }
                }
            }
        }

        if (uiState.batches.isEmpty()) {
            item(key = "empty_journal") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = RoundedCornerShape(SortoRadii.Xl),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.journal_empty_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(R.string.journal_empty_body),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(items = uiState.batches, key = { it.batchId }) { batch ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    shape = RoundedCornerShape(SortoRadii.Xl),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = batch.title,
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = stringResource(
                                    if (batch.isUndone) R.string.journal_status_restored else R.string.journal_status_reversible
                                ),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (batch.isUndone) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        Text(
                            text = pluralStringResource(
                                R.plurals.journal_batch_stats,
                                batch.itemCount,
                                batch.itemCount,
                                formatBytes(batch.totalBytes),
                                formatShortDate(batch.timestampMillis),
                            ),
                            style = MonoStatTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!batch.isUndone) {
                            FilledTonalButton(
                                onClick = { onUndoBatch(batch.batchId) },
                                enabled = !uiState.isExecutingOperation,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(SortoRadii.Lg),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_undo),
                                    contentDescription = null,
                                )
                                Spacer(Modifier.padding(4.dp))
                                Text(stringResource(R.string.journal_undo_batch))
                            }
                        }
                    }
                }
            }
        }
    }
}
