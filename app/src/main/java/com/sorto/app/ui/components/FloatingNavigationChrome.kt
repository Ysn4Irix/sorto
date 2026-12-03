package com.sorto.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.sorto.app.R
import com.sorto.app.ui.SortoDestination
import com.sorto.app.ui.theme.SortoRadii

@Composable
fun FloatingPillNavigationDock(
    currentDestination: SortoDestination,
    onNavigate: (SortoDestination) -> Unit,
    onPrimaryFabClick: () -> Unit,
    fabContentDescription: String,
    modifier: Modifier = Modifier,
    fabIconRes: Int = R.drawable.ic_search,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(60.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.secondaryContainer,
            tonalElevation = 4.dp,
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SortoDestination.entries.forEach { dest ->
                    val isSelected = dest == currentDestination
                    val containerColor = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    }
                    val contentColor = if (isSelected) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(CircleShape)
                            .background(containerColor)
                            .clickable(role = Role.Tab) { onNavigate(dest) }
                            .semantics { selected = isSelected }
                            .padding(horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            painter = painterResource(destinationIconRes(dest)),
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(dest.labelRes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = onPrimaryFabClick,
            shape = RoundedCornerShape(SortoRadii.Lg),
            containerColor = MaterialTheme.colorScheme.tertiary,
            contentColor = MaterialTheme.colorScheme.onTertiary,
            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 4.dp),
            modifier = Modifier.size(56.dp),
        ) {
            Icon(
                painter = painterResource(fabIconRes),
                contentDescription = fabContentDescription,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

@Composable
fun SortoNavigationRail(
    currentDestination: SortoDestination,
    onNavigate: (SortoDestination) -> Unit,
    onPrimaryFabClick: () -> Unit,
    fabContentDescription: String,
    modifier: Modifier = Modifier,
    fabIconRes: Int = R.drawable.ic_search,
) {
    NavigationRail(
        modifier = modifier.fillMaxHeight(),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        header = {
            Spacer(Modifier.height(12.dp))
            FloatingActionButton(
                onClick = onPrimaryFabClick,
                shape = RoundedCornerShape(SortoRadii.Lg),
                containerColor = MaterialTheme.colorScheme.tertiary,
                contentColor = MaterialTheme.colorScheme.onTertiary,
                modifier = Modifier.size(56.dp),
            ) {
                Icon(
                    painter = painterResource(fabIconRes),
                    contentDescription = fabContentDescription,
                )
            }
            Spacer(Modifier.height(8.dp))
        },
    ) {
        SortoDestination.entries.forEach { dest ->
            val selected = dest == currentDestination
            NavigationRailItem(
                selected = selected,
                onClick = { onNavigate(dest) },
                icon = {
                    Icon(
                        painter = painterResource(destinationIconRes(dest)),
                        contentDescription = null,
                    )
                },
                label = { Text(stringResource(dest.labelRes)) },
                alwaysShowLabel = true,
            )
        }
    }
}
