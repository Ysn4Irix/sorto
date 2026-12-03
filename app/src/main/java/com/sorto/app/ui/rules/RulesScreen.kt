package com.sorto.app.ui.rules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.ThemePreference
import com.sorto.app.ui.SortoUiState
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii

@Composable
fun RulesScreen(
    uiState: SortoUiState,
    onUpdateRules: ((OrganizationRuleConfig) -> OrganizationRuleConfig) -> Unit,
    onPickSafSource: () -> Unit,
    onPickSafDestination: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onToggleSchedule: (Boolean) -> Unit,
    onSetTheme: (ThemePreference) -> Unit,
    onSetDynamicColor: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val rules = uiState.rules

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "header") {
            Column {
                Text(
                    text = "Rules & Settings",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "Configure how sorto categorizes WhatsApp files and stores output",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "organization_rules") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Organization presets",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    RuleSwitchRow(
                        title = "Group by Category / YYYY-MM",
                        subtitle = "Sort images, video, docs, and voice notes into monthly subfolders",
                        checked = rules.groupByMonth,
                        onCheckedChange = { checked ->
                            onUpdateRules { it.copy(groupByMonth = checked) }
                        },
                    )
                    RuleSwitchRow(
                        title = "Isolate Sent/ media",
                        subtitle = "Place outgoing Sent/ attachments in a separate subfolder",
                        checked = rules.isolateSent,
                        onCheckedChange = { checked ->
                            onUpdateRules { it.copy(isolateSent = checked) }
                        },
                    )
                    RuleSwitchRow(
                        title = "Archive .Statuses (Copy only)",
                        subtitle = "Copy active status images and videos without deleting originals",
                        checked = rules.archiveStatuses,
                        onCheckedChange = { checked ->
                            onUpdateRules { it.copy(archiveStatuses = checked) }
                        },
                    )
                    RuleSwitchRow(
                        title = "Detect SHA-256 duplicates",
                        subtitle = "Stage binary-identical duplicate copies to Trash during plan runs",
                        checked = rules.flagDuplicates,
                        onCheckedChange = { checked ->
                            onUpdateRules { it.copy(flagDuplicates = checked) }
                        },
                    )
                    RuleSwitchRow(
                        title = "Weekly background organization",
                        subtitle = "Run automatically while battery is not low",
                        checked = rules.enableBackgroundSchedule,
                        onCheckedChange = onToggleSchedule,
                    )
                }
            }
        }

        item(key = "storage_paths") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Hybrid storage & destination",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Current mode: ${uiState.accessMode.name}",
                        style = MonoStatTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    OutlinedTextField(
                        value = rules.destinationFolderName,
                        onValueChange = { next ->
                            val clean = next.replace('/', '_').replace('\\', '_').ifBlank { "Sorto" }
                            onUpdateRules { it.copy(destinationFolderName = clean) }
                        },
                        label = { Text("Direct destination folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onPickSafSource,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(SortoRadii.Lg),
                        ) {
                            Text("Add SAF Source")
                        }
                        FilledTonalButton(
                            onClick = onPickSafDestination,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = RoundedCornerShape(SortoRadii.Lg),
                        ) {
                            Text("SAF Target")
                        }
                    }
                    OutlinedButton(
                        onClick = onRequestAllFilesAccess,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(SortoRadii.Lg),
                    ) {
                        Text("Manage All Files Access")
                    }
                }
            }
        }

        item(key = "appearance") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Xl),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Appearance",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        ThemePreference.entries.forEachIndexed { idx, pref ->
                            SegmentedButton(
                                selected = uiState.themePreference == pref,
                                onClick = { onSetTheme(pref) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = idx,
                                    count = ThemePreference.entries.size,
                                ),
                            ) {
                                Text(
                                    when (pref) {
                                        ThemePreference.SYSTEM -> "System"
                                        ThemePreference.LIGHT -> "Light"
                                        ThemePreference.DARK -> "Dark"
                                    }
                                )
                            }
                        }
                    }
                    RuleSwitchRow(
                        title = "Wallpaper dynamic color",
                        subtitle = "Adapt colors to Android 12+ wallpaper (Teal fallback on older devices)",
                        checked = uiState.useDynamicColor,
                        onCheckedChange = onSetDynamicColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun RuleSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(SortoRadii.Md))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}
