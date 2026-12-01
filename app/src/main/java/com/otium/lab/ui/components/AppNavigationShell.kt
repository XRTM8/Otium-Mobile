package com.otium.lab.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.R

enum class AppDestination(@StringRes val labelResId: Int, val icon: ImageVector) {
    LIBRARY(R.string.library, Icons.Rounded.FolderOpen),
    SETTINGS(R.string.settings, Icons.Rounded.Settings)
}

@Composable
fun AppNavigationShell(
    currentDestination: AppDestination,
    isLandscape: Boolean,
    onSelectDestination: (AppDestination) -> Unit,
    content: @Composable () -> Unit
) {
    if (isLandscape) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                header = { Spacer(modifier = Modifier.height(8.dp)) }
            ) {
                AppDestination.entries.forEach { destination ->
                    val isSelected = currentDestination == destination
                    val labelText = stringResource(destination.labelResId)
                    NavigationRailItem(
                        selected = isSelected,
                        onClick = { onSelectDestination(destination) },
                        icon = {
                            Icon(
                                imageVector = destination.icon,
                                contentDescription = labelText,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(
                                text = labelText,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = NavigationRailItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
            VerticalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { content() }
        }
    } else {
        // Portrait uses top-bar navigation instead of a wasteful 2-tab bottom bar
        Box(modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}
