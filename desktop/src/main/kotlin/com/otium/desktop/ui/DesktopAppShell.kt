package com.otium.desktop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopNavTab

@Composable
fun DesktopAppShell(
    activeTab: DesktopNavTab,
    isFullscreen: Boolean,
    hasActiveDoc: Boolean,
    strings: DesktopStrings,
    onTabSelected: (DesktopNavTab) -> Unit,
    content: @Composable () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!isFullscreen && activeTab != DesktopNavTab.READER) {
            Column(
                modifier = Modifier
                    .width(196.dp)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(horizontal = 12.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SidebarNavItem(
                    label = strings.navLibrary,
                    icon = Icons.Rounded.LocalLibrary,
                    selected = activeTab == DesktopNavTab.LIBRARY,
                    onClick = { onTabSelected(DesktopNavTab.LIBRARY) }
                )
                SidebarNavItem(
                    label = strings.navReader,
                    icon = Icons.Rounded.AutoStories,
                    selected = activeTab == DesktopNavTab.READER,
                    showDot = hasActiveDoc && activeTab != DesktopNavTab.READER,
                    onClick = { onTabSelected(DesktopNavTab.READER) }
                )

                Spacer(Modifier.weight(1f))

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 6.dp))

                SidebarNavItem(
                    label = strings.navSettings,
                    icon = Icons.Rounded.Settings,
                    selected = activeTab == DesktopNavTab.SETTINGS,
                    onClick = { onTabSelected(DesktopNavTab.SETTINGS) }
                )
            }

            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val bgColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLowest
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(19.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                modifier = Modifier.weight(1f)
            )
            if (showDot) {
                Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}
