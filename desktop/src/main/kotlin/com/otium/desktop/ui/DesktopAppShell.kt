package com.otium.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopNavTab

@Composable
fun DesktopAppShell(
    activeTab: DesktopNavTab,
    isFullscreen: Boolean,
    hasActiveDoc: Boolean,
    appIcon: Painter?,
    strings: DesktopStrings,
    onTabSelected: (DesktopNavTab) -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!isFullscreen) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                header = {
                    if (appIcon != null) {
                        Box(modifier = Modifier.padding(top = 12.dp, bottom = 8.dp)) {
                            Image(
                                painter = appIcon,
                                contentDescription = strings.appTitle,
                                modifier = Modifier.size(34.dp).clip(RoundedCornerShape(9.dp))
                            )
                        }
                    }
                }
            ) {
                Spacer(Modifier.height(8.dp))
                NavigationRailItem(
                    selected = activeTab == DesktopNavTab.LIBRARY,
                    onClick = { onTabSelected(DesktopNavTab.LIBRARY) },
                    icon = { Icon(Icons.Rounded.LocalLibrary, contentDescription = strings.navLibrary) },
                    label = { Text(strings.navLibrary) }
                )
                NavigationRailItem(
                    selected = activeTab == DesktopNavTab.READER,
                    onClick = { onTabSelected(DesktopNavTab.READER) },
                    icon = {
                        BadgedBox(badge = {
                            if (hasActiveDoc && activeTab != DesktopNavTab.READER) {
                                Badge(containerColor = MaterialTheme.colorScheme.primary)
                            }
                        }) {
                            Icon(Icons.Rounded.AutoStories, contentDescription = strings.navReader)
                        }
                    },
                    label = { Text(strings.navReader) }
                )
                Spacer(Modifier.weight(1f))
                NavigationRailItem(
                    selected = activeTab == DesktopNavTab.SETTINGS,
                    onClick = { onTabSelected(DesktopNavTab.SETTINGS) },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.navSettings) },
                    label = { Text(strings.navSettings) }
                )
                Spacer(Modifier.height(12.dp))
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}
