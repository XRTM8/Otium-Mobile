package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.PdfTocItem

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

    LaunchedEffect(filePath) {
        tocItems = DesktopPdfRenderer.extractOutline(filePath)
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
                Tab(
                    selected = activeTab == InspectorTab.PAGES,
                    onClick = { activeTab = InspectorTab.PAGES },
                    text = { Text(strings.tabThumbnails, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
                Tab(
                    selected = activeTab == InspectorTab.TOC,
                    onClick = { activeTab = InspectorTab.TOC },
                    text = { Text(strings.tabToc, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
                Tab(
                    selected = activeTab == InspectorTab.BOOKMARKS,
                    onClick = { activeTab = InspectorTab.BOOKMARKS },
                    text = { Text(strings.tabBookmarks, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
                Tab(
                    selected = activeTab == InspectorTab.NOTES,
                    onClick = { activeTab = InspectorTab.NOTES },
                    text = { Text(strings.tabNotes, style = MaterialTheme.typography.labelSmall, maxLines = 1) }
                )
            }

            when (activeTab) {
                InspectorTab.PAGES -> InspectorThumbnailsTab(
                    filePath = filePath,
                    totalPages = totalPages,
                    currentPage = currentPage,
                    bookmarks = bookmarks,
                    strings = strings,
                    onSelectPage = onSelectPage
                )

                InspectorTab.TOC -> InspectorTocTab(
                    filePath = filePath,
                    tocItems = tocItems,
                    currentPage = currentPage,
                    strings = strings,
                    onSelectPage = onSelectPage,
                    onPeekPage = onPeekPage
                )

                InspectorTab.BOOKMARKS -> if (bookmarks.isEmpty()) {
                    InspectorEmptyState(
                        icon = Icons.Rounded.BookmarkBorder,
                        message = strings.noBookmarksYet
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(bookmarks.sorted()) { pageNum ->
                            val isCurrent = pageNum == currentPage
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = BorderStroke(
                                    1.dp,
                                    if (isCurrent) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectPage(pageNum) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Bookmark,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        strings.pageOf(pageNum, totalPages),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    PageBadge(strings.pageShort(pageNum))
                                }
                            }
                        }
                    }
                }

                InspectorTab.NOTES -> InspectorAnnotationsTab(
                    filePath = filePath,
                    totalPages = totalPages,
                    notes = notes,
                    highlights = highlights,
                    strings = strings,
                    onSelectPage = onSelectPage,
                    onDeleteNote = onDeleteNote,
                    onDeleteHighlight = onDeleteHighlight,
                    onExportMarkdown = onExportMarkdown
                )
            }
        }
    }
}

@Composable
internal fun PageBadge(label: String) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun InspectorEmptyState(
    icon: ImageVector,
    message: String
) {
    Box(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(32.dp)
            )
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
