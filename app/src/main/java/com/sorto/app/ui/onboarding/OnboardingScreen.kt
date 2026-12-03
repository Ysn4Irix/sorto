package com.sorto.app.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.sorto.app.R
import com.sorto.app.core.model.StorageAccessMode
import com.sorto.app.core.model.WhatsAppAccount
import com.sorto.app.ui.theme.MonoStatTextStyle
import com.sorto.app.ui.theme.SortoRadii

@Composable
fun OnboardingScreen(
    accessMode: StorageAccessMode,
    installedAccounts: Set<WhatsAppAccount>,
    onPickSafFolder: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onContinueToApp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ),
                shape = RoundedCornerShape(SortoRadii.Lg),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_folder),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier
                        .padding(14.dp)
                        .size(28.dp),
                )
            }
            Column {
                Text(
                    text = "sorto",
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(
                    text = "Offline WhatsApp directory organizer",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            shape = RoundedCornerShape(SortoRadii.Hero),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "How sorto keeps files safe",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "100% offline on-device scanning with zero network access. Every organized batch records original paths locally so you can undo moves in one tap.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (installedAccounts.isNotEmpty()) {
                    val labels = installedAccounts.joinToString(" & ") { it.displayName }
                    Text(
                        text = "Detected installed: $labels",
                        style = MonoStatTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Card(
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
            shape = RoundedCornerShape(SortoRadii.Xl),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Choose storage access",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Use Android's folder picker (SAF) to grant access strictly to Android/media/com.whatsapp, or allow All Files Access for faster bulk organization across WhatsApp and WA Business.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = onPickSafFolder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Lg),
                ) {
                    Text("Select WhatsApp Folder (SAF)")
                }
                FilledTonalButton(
                    onClick = onRequestAllFilesAccess,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                    shape = RoundedCornerShape(SortoRadii.Lg),
                ) {
                    Text("Allow All Files Access (Fast Mode)")
                }
            }
        }

        if (accessMode != StorageAccessMode.UNAVAILABLE) {
            Button(
                onClick = onContinueToApp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(SortoRadii.Lg),
            ) {
                Text("Continue to Overview")
            }
        } else {
            TextButton(
                onClick = onContinueToApp,
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .height(48.dp),
            ) {
                Text("Skip for now")
            }
        }
    }
}
