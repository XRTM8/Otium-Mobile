package com.otium.desktop.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument

data class PaletteAction(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val shortcut: String? = null,
    val icon: ImageVector,
    val onExecute: () -> Unit
)

@Composable
fun CommandPaletteDialog(
    documents: List<DesktopDocument>,
    strings: DesktopStrings,
    onOpenDocument: (DesktopDocument) -> Unit,
    onOpenPdfPicker: () -> Unit,
    onGoLibrary: () -> Unit,
    onGoSettings: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleLanguage: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selectedIdx by remember { mutableStateOf(0) }
    val focusRequester = remember { FocusRequester() }

    val allActions = remember(documents, strings) {
        val base = listOf(
            PaletteAction("open_pdf", strings.openPdf, shortcut = "Ctrl+O", icon = Icons.Rounded.Add, onExecute = onOpenPdfPicker),
            PaletteAction("nav_lib", strings.navLibrary, icon = Icons.Rounded.LocalLibrary, onExecute = onGoLibrary),
            PaletteAction("nav_set", strings.navSettings, icon = Icons.Rounded.Settings, onExecute = onGoSettings),
            PaletteAction("theme", strings.themeSection, icon = Icons.Rounded.Palette, onExecute = onToggleTheme),
            PaletteAction("lang", strings.languageSection, icon = Icons.Rounded.Translate, onExecute = onToggleLanguage),
            PaletteAction("fs", strings.fullscreen, shortcut = "F11", icon = Icons.Rounded.Fullscreen, onExecute = onToggleFullscreen)
        )
        val docActions = documents.map { doc ->
            PaletteAction(
                id = "doc_${doc.id}",
                title = doc.title,
                subtitle = strings.pageOf(doc.lastPage, doc.totalPages),
                icon = Icons.Rounded.PictureAsPdf,
                onExecute = { onOpenDocument(doc) }
            )
        }
        base + docActions
    }

    val filtered = remember(allActions, query) {
        if (query.isBlank()) allActions
        else allActions.filter { it.title.contains(query, ignoreCase = true) || (it.subtitle?.contains(query, ignoreCase = true) == true) }
    }

    LaunchedEffect(filtered.size) {
        selectedIdx = 0
    }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 16.dp,
            modifier = Modifier.width(560.dp).heightIn(max = 460.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text(strings.commandPalettePlaceholder) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            when (event.key) {
                                Key.Escape -> { onDismiss(); true }
                                Key.DirectionDown -> {
                                    if (filtered.isNotEmpty()) selectedIdx = (selectedIdx + 1) % filtered.size
                                    true
                                }
                                Key.DirectionUp -> {
                                    if (filtered.isNotEmpty()) selectedIdx = (selectedIdx - 1 + filtered.size) % filtered.size
                                    true
                                }
                                Key.Enter, Key.NumPadEnter -> {
                                    filtered.getOrNull(selectedIdx)?.let {
                                        onDismiss()
                                        it.onExecute()
                                    }
                                    true
                                }
                                else -> false
                            }
                        }
                )

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) {
                        Text(strings.noCommandsFound, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    val listState = rememberLazyListState()
                    LaunchedEffect(selectedIdx, filtered.size) {
                        if (selectedIdx in filtered.indices) {
                            listState.animateScrollToItem(selectedIdx)
                        }
                    }
                    LazyColumn(state = listState, modifier = Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(filtered, key = { _, item -> item.id }) { idx, action ->
                            val selected = idx == selectedIdx
                            val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            val subFg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f) else MaterialTheme.colorScheme.onSurfaceVariant
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)) else null,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                                    onDismiss()
                                    action.onExecute()
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(action.icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(action.title, style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.ContentOrRtl), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        action.subtitle?.let {
                                            Text(it, style = MaterialTheme.typography.labelSmall, color = subFg)
                                        }
                                    }
                                    action.shortcut?.let {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = if (selected) MaterialTheme.colorScheme.surface.copy(alpha = 0.6f) else MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            Text("\u2066$it\u2069", style = MaterialTheme.typography.labelSmall, color = fg, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (strings.isArabic) "\u2066↑↓\u2069 تنقل  •  \u2066Enter\u2069 تنفيذ  •  \u2066Esc\u2069 إغلاق" else "↑↓ Navigate  •  Enter Run  •  Esc Close",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (strings.isArabic) "${filtered.size} عنصر" else "${filtered.size} items",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
