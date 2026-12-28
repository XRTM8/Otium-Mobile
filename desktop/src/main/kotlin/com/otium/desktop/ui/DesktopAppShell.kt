package com.otium.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuOpen
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.LocalLibrary
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopNavTab

@Composable
fun DesktopAppShell(
    activeTab: DesktopNavTab,
    isFullscreen: Boolean,
    hasActiveDoc: Boolean,
    railCollapsed: Boolean,
    strings: DesktopStrings,
    onToggleRail: () -> Unit,
    onTabSelected: (DesktopNavTab) -> Unit,
    content: @Composable () -> Unit
) {
    val railWidth by animateDpAsState(if (railCollapsed) 64.dp else 196.dp, label = "rail_width")

    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        if (!isFullscreen) {
            Column(
                modifier = Modifier
                    .width(railWidth)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleRail,
                    modifier = Modifier.size(40.dp).align(if (railCollapsed) Alignment.CenterHorizontally else Alignment.End)
                ) {
                    Icon(
                        imageVector = if (railCollapsed) Icons.Rounded.Menu else Icons.AutoMirrored.Rounded.MenuOpen,
                        contentDescription = if (railCollapsed) strings.expandSidebar else strings.collapseSidebar,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }

                SidebarNavItem(
                    label = strings.navLibrary,
                    icon = Icons.Rounded.LocalLibrary,
                    selected = activeTab == DesktopNavTab.LIBRARY,
                    collapsed = railCollapsed,
                    onClick = { onTabSelected(DesktopNavTab.LIBRARY) }
                )
                SidebarNavItem(
                    label = strings.navReader,
                    icon = Icons.Rounded.AutoStories,
                    selected = activeTab == DesktopNavTab.READER,
                    collapsed = railCollapsed,
                    showDot = hasActiveDoc && activeTab != DesktopNavTab.READER,
                    onClick = { onTabSelected(DesktopNavTab.READER) }
                )

                Spacer(Modifier.weight(1f))

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 4.dp))

                SidebarNavItem(
                    label = strings.navSettings,
                    icon = Icons.Rounded.Settings,
                    selected = activeTab == DesktopNavTab.SETTINGS,
                    collapsed = railCollapsed,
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    collapsed: Boolean,
    showDot: Boolean = false,
    onClick: () -> Unit
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val bgColor by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.primaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceContainerLow
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
        label = "nav_item_bg"
    )
    val contentColor = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    val itemContent: @Composable () -> Unit = {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = bgColor,
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .hoverable(hoverSource)
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = if (collapsed) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (collapsed) Arrangement.Center else Arrangement.spacedBy(10.dp)
            ) {
                Box {
                    Icon(icon, contentDescription = label, tint = contentColor, modifier = Modifier.size(19.dp))
                    if (collapsed && showDot) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .align(Alignment.TopEnd)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                if (!collapsed) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (showDot) {
                        Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                    }
                }
            }
        }
    }

    if (collapsed) {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
            tooltip = { PlainTooltip { Text(label, style = MaterialTheme.typography.labelSmall) } },
            state = rememberTooltipState()
        ) {
            itemContent()
        }
    } else {
        itemContent()
    }
}
