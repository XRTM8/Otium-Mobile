package com.otium.desktop.reader.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.WidthNormal
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.ZoomFitMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderStatusBar(
    document: DesktopDocument,
    zoomScale: Float,
    zoomFitMode: ZoomFitMode,
    strings: DesktopStrings,
    onJumpDialog: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onSelectFitMode: (ZoomFitMode) -> Unit,
    estimatedMinutesLeft: Int? = null,
    modifier: Modifier = Modifier
) {
    val pct = (document.progressFraction * 100).toInt()
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text("${strings.jumpToPage} (\u2066Ctrl+G\u2069)", style = MaterialTheme.typography.labelSmall) } },
                        state = rememberTooltipState()
                    ) {
                        Text(
                            text = "${strings.pageOf(document.lastPage, document.totalPages)}  •  \u2066$pct%\u2069",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onJumpDialog)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    LinearProgressIndicator(
                        progress = { document.progressFraction },
                        modifier = Modifier.width(120.dp).height(4.dp).clip(RoundedCornerShape(2.dp)),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    if (estimatedMinutesLeft != null) {
                        Text(
                            text = if (strings.isArabic) "≈ $estimatedMinutesLeft د متبقية" else "≈ ${estimatedMinutesLeft}m left",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StatusFitPill(
                        label = strings.fitWidth,
                        icon = Icons.Rounded.WidthNormal,
                        selected = zoomFitMode == ZoomFitMode.FIT_WIDTH,
                        onClick = { onSelectFitMode(ZoomFitMode.FIT_WIDTH) }
                    )
                    StatusFitPill(
                        label = strings.fitPage,
                        icon = Icons.Rounded.FitScreen,
                        selected = zoomFitMode == ZoomFitMode.FIT_PAGE,
                        onClick = { onSelectFitMode(ZoomFitMode.FIT_PAGE) }
                    )

                    VerticalDivider(modifier = Modifier.height(16.dp).padding(horizontal = 4.dp))

                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text("${strings.zoomOut} (\u2066Ctrl+-\u2069)", style = MaterialTheme.typography.labelSmall) } },
                        state = rememberTooltipState()
                    ) {
                        IconButton(
                            onClick = onZoomOut,
                            enabled = zoomScale > 0.5f,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Rounded.ZoomOut, contentDescription = strings.zoomOut, modifier = Modifier.size(15.dp))
                        }
                    }
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text("${strings.resetZoom} (\u2066Ctrl+0\u2069)", style = MaterialTheme.typography.labelSmall) } },
                        state = rememberTooltipState()
                    ) {
                        Text(
                            text = when (zoomFitMode) {
                                ZoomFitMode.CUSTOM -> "\u2066${(zoomScale * 100).toInt()}%\u2069"
                                ZoomFitMode.FIT_WIDTH -> strings.fitWidth
                                ZoomFitMode.FIT_PAGE -> strings.fitPage
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onResetZoom)
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = { PlainTooltip { Text("${strings.zoomIn} (\u2066Ctrl++\u2069)", style = MaterialTheme.typography.labelSmall) } },
                        state = rememberTooltipState()
                    ) {
                        IconButton(
                            onClick = onZoomIn,
                            enabled = zoomScale < 2.5f,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(Icons.Rounded.ZoomIn, contentDescription = strings.zoomIn, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusFitPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.height(22.dp).clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
