package com.otium.desktop.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WindowScope.DesktopTitleBar(
    title: String,
    appIcon: Painter?,
    isMaximized: Boolean,
    openDocuments: List<DesktopDocument>,
    activeDocId: String?,
    inReaderTab: Boolean,
    strings: DesktopStrings,
    onSelectDoc: (DesktopDocument) -> Unit,
    onCloseDoc: (DesktopDocument) -> Unit,
    onCloseOtherDocs: (DesktopDocument) -> Unit,
    onCloseAllDocs: () -> Unit,
    onOpenNewPdf: () -> Unit,
    onOpenCommandPalette: () -> Unit,
    onMinimize: () -> Unit,
    onToggleMaximize: () -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerLowest)) {
        WindowDraggableArea {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onToggleMaximize() }) }
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    if (appIcon != null) {
                        Image(painter = appIcon, contentDescription = title, modifier = Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)))
                    }
                    if (openDocuments.isEmpty()) {
                        Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                    }
                }

                if (openDocuments.isNotEmpty()) {
                    Row(
                        modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        openDocuments.forEach { doc ->
                            TitleBarDocTab(
                                doc = doc,
                                selected = inReaderTab && doc.id == activeDocId,
                                strings = strings,
                                onSelect = { onSelectDoc(doc) },
                                onClose = { onCloseDoc(doc) },
                                onCloseOthers = { onCloseOtherDocs(doc) },
                                onCloseAll = onCloseAllDocs
                            )
                        }
                        IconButton(onClick = onOpenNewPdf, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Add, contentDescription = strings.openPdf, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    Spacer(Modifier.weight(1f))
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .height(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onOpenCommandPalette)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = strings.commandPaletteTitle, modifier = Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("\u2066Ctrl+K\u2069", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    TitleBarButton(Icons.Rounded.Remove, strings.minimizeLabel, isClose = false, onClick = onMinimize)
                    TitleBarButton(if (isMaximized) Icons.Rounded.FilterNone else Icons.Rounded.CropSquare, strings.maximizeLabel, isClose = false, onClick = onToggleMaximize)
                    TitleBarButton(Icons.Rounded.Close, strings.closeLabel, isClose = true, onClick = onClose)
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun TitleBarDocTab(
    doc: DesktopDocument,
    selected: Boolean,
    strings: DesktopStrings,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onCloseOthers: () -> Unit,
    onCloseAll: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val bg by animateColorAsState(
        when {
            selected -> MaterialTheme.colorScheme.primaryContainer
            hovered -> MaterialTheme.colorScheme.surfaceContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        }
    )

    Box {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = bg,
            border = BorderStroke(1.dp, if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .widthIn(min = 110.dp, max = 210.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .hoverable(hoverSource)
                .onPointerEvent(PointerEventType.Press) { event ->
                    if (event.button == PointerButton.Tertiary) onClose()
                    else if (event.button == PointerButton.Secondary) menuOpen = true
                }
                .clickable(onClick = onSelect)
        ) {
            Row(
                modifier = Modifier.padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(13.dp), tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.labelSmall.copy(textDirection = TextDirection.ContentOrRtl),
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onClose, modifier = Modifier.size(20.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = strings.closeTab,
                        tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(text = { Text(strings.closeTab) }, onClick = { menuOpen = false; onClose() })
            DropdownMenuItem(text = { Text(strings.closeOtherTabs) }, onClick = { menuOpen = false; onCloseOthers() })
            DropdownMenuItem(text = { Text(strings.closeAllTabs) }, onClick = { menuOpen = false; onCloseAll() })
        }
    }
}

@Composable
private fun TitleBarButton(icon: ImageVector, contentDescription: String, isClose: Boolean, onClick: () -> Unit) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    val bg by animateColorAsState(
        when {
            hovered && isClose -> Color(0xFFC42B1C)
            hovered -> MaterialTheme.colorScheme.surfaceContainerHigh
            else -> Color.Transparent
        }
    )
    val fg = if (hovered && isClose) Color.White else MaterialTheme.colorScheme.onSurfaceVariant

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 36.dp, height = 28.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(bg)
            .hoverable(hoverSource)
            .clickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = contentDescription, tint = fg, modifier = Modifier.size(15.dp))
    }
}
