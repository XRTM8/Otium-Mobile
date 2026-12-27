package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.StickyNote2
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BorderColor
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.PdfTocItem
import com.otium.shared.core.OtiumHighlightColor

private enum class InspectorTab { PAGES, TOC, BOOKMARKS, NOTES }

@Composable
fun PdfInspectorSidebar(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    bookmarks: List<Int>,
    notes: List<DesktopPageNote>,
    highlights: List<DesktopHighlight>,
    sidebarWidth: Dp,
    strings: DesktopStrings,
    onSelectPage: (Int) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    onExportMarkdown: (() -> Unit)? = null,
    onPeekPage: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(InspectorTab.PAGES) }
    var tocItems by remember(filePath) { mutableStateOf<List<PdfTocItem>>(emptyList()) }
    var tocQuery by remember(filePath) { mutableStateOf("") }

    LaunchedEffect(filePath) {
        tocItems = DesktopPdfRenderer.extractOutline(filePath)
    }

    val filteredToc = remember(tocItems, tocQuery) {
        if (tocQuery.isBlank()) tocItems else tocItems.filter { it.title.contains(tocQuery, ignoreCase = true) }
    }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.width(sidebarWidth).fillMaxHeight()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TabRow(
                selectedTabIndex = activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Tab(selected = activeTab == InspectorTab.PAGES, onClick = { activeTab = InspectorTab.PAGES }, text = { Text(strings.tabThumbnails, style = MaterialTheme.typography.labelSmall, maxLines = 1) })
                Tab(selected = activeTab == InspectorTab.TOC, onClick = { activeTab = InspectorTab.TOC }, text = { Text(strings.tabToc, style = MaterialTheme.typography.labelSmall, maxLines = 1) })
                Tab(selected = activeTab == InspectorTab.BOOKMARKS, onClick = { activeTab = InspectorTab.BOOKMARKS }, text = { Text(strings.tabBookmarks, style = MaterialTheme.typography.labelSmall, maxLines = 1) })
                Tab(selected = activeTab == InspectorTab.NOTES, onClick = { activeTab = InspectorTab.NOTES }, text = { Text(strings.tabNotes, style = MaterialTheme.typography.labelSmall, maxLines = 1) })
            }

            when (activeTab) {
                InspectorTab.PAGES -> LazyColumn(
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(totalPages, key = { it }) { index ->
                        val pageNum = index + 1
                        val selected = pageNum == currentPage
                        var thumb by remember(filePath, index) { mutableStateOf<ImageBitmap?>(null) }
                        LaunchedEffect(filePath, index) { thumb = DesktopPdfBackendRegistry.activeBackend.renderThumbnailForPage(filePath, index, 40f) }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPage(pageNum) }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.surfaceContainer)) {
                                    thumb?.let { Image(bitmap = it, contentDescription = strings.pageShort(pageNum), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text("$pageNum", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }

                InspectorTab.TOC -> Column(modifier = Modifier.fillMaxSize()) {
                    if (tocItems.isNotEmpty()) {
                        OutlinedTextField(
                            value = tocQuery,
                            onValueChange = { tocQuery = it },
                            placeholder = { Text(strings.searchTocPlaceholder, style = MaterialTheme.typography.bodySmall) },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        )
                    }
                    if (filteredToc.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                            Text(strings.noTocAvailable, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            items(filteredToc) { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onSelectPage(item.pageNumber) }
                                        .padding(start = (8 + item.level * 12).dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(item.title, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    Spacer(Modifier.width(6.dp))
                                    if (onPeekPage != null) {
                                        TextButton(
                                            onClick = { onPeekPage(item.pageNumber) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                            modifier = Modifier.height(22.dp)
                                        ) {
                                            Text(if (strings.isArabic) "معاينة" else "Peek", style = MaterialTheme.typography.labelSmall)
                                        }
                                    }
                                    Text("${item.pageNumber}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }

                InspectorTab.BOOKMARKS -> if (bookmarks.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(strings.noBookmarksYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(bookmarks.sorted()) { pageNum ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPage(pageNum) }
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Rounded.Bookmark, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Text(strings.pageOf(pageNum, totalPages), style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                InspectorTab.NOTES -> if (notes.isEmpty() && highlights.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
                        Text(strings.noNotesYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(contentPadding = PaddingValues(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (onExportMarkdown != null) {
                            item {
                                OutlinedButton(
                                    onClick = onExportMarkdown,
                                    modifier = Modifier.fillMaxWidth().height(34.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (strings.isArabic) "تصدير Markdown" else "Export Markdown", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        items(notes, key = { it.id }) { note ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPage(note.page) }
                            ) {
                                Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.AutoMirrored.Rounded.StickyNote2, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(strings.pageShort(note.page), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        Text(note.text, style = MaterialTheme.typography.bodySmall, maxLines = 5, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(onClick = { onDeleteNote(note.id) }, modifier = Modifier.size(22.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                        if (highlights.isNotEmpty()) {
                            item {
                                Text(strings.highlightsTitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp, start = 4.dp))
                            }
                            val displayHighlights = highlights.distinctBy { if (it.textSnippet.isNotBlank()) "${it.page}#${it.textSnippet}" else it.id }
                            items(displayHighlights, key = { it.id }) { hl ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onSelectPage(hl.page) }
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Icon(
                                            Icons.Rounded.BorderColor,
                                            contentDescription = null,
                                            tint = androidx.compose.ui.graphics.Color(OtiumHighlightColor.fromHex(hl.colorHex).badgeArgb),
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(strings.pageShort(hl.page), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            Text(
                                                text = hl.textSnippet.ifBlank { strings.pageOf(hl.page, totalPages) },
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        IconButton(onClick = { onDeleteHighlight(hl.id) }, modifier = Modifier.size(22.dp)) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
