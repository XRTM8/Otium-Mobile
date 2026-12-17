package com.otium.desktop.library

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.library.components.*
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.LibraryFilter
import com.otium.desktop.model.LibrarySortMode
import com.otium.desktop.model.LibraryViewMode

@Composable
fun DesktopLibraryScreen(
    documents: List<DesktopDocument>,
    viewMode: LibraryViewMode,
    sortMode: LibrarySortMode,
    strings: DesktopStrings,
    onViewModeChange: (LibraryViewMode) -> Unit,
    onSortModeChange: (LibrarySortMode) -> Unit,
    onOpenDocument: (DesktopDocument) -> Unit,
    onOpenPdfPicker: () -> Unit,
    onRenameDocument: (DesktopDocument, String) -> Unit,
    onDeleteDocument: (DesktopDocument) -> Unit,
    onRelinkDocument: (DesktopDocument) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var renamingDoc by remember { mutableStateOf<DesktopDocument?>(null) }

    val filtered = remember(documents, query, filter, sortMode) {
        val base = documents.filter { doc ->
            val matchesQuery = query.isBlank() || doc.title.contains(query, ignoreCase = true)
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.IN_PROGRESS -> !doc.isCompleted
                LibraryFilter.COMPLETED -> doc.isCompleted
            }
            matchesQuery && matchesFilter
        }
        when (sortMode) {
            LibrarySortMode.RECENT -> base.sortedByDescending { it.lastOpenedEpochMs }
            LibrarySortMode.TITLE -> base.sortedBy { it.title.lowercase() }
            LibrarySortMode.PROGRESS -> base.sortedByDescending { it.progressFraction }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 1360.dp).fillMaxSize().padding(horizontal = 32.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            LibraryToolbar(
                strings = strings,
                query = query,
                onQueryChange = { query = it },
                activeFilter = filter,
                onFilterChange = { filter = it },
                viewMode = viewMode,
                onViewModeChange = onViewModeChange,
                sortMode = sortMode,
                onSortModeChange = onSortModeChange,
                onOpenPdfPicker = onOpenPdfPicker
            )

            if (documents.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                        Text(strings.emptyLibraryTitle, style = MaterialTheme.typography.titleLarge)
                        Text(strings.emptyLibrarySubtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                val mostRecent = documents.maxByOrNull { it.lastOpenedEpochMs }
                val showHero = mostRecent != null && query.isBlank() && filter == LibraryFilter.ALL
                if (showHero) {
                    ContinueReadingHero(document = mostRecent!!, strings = strings, onOpen = onOpenDocument)
                }

                val listDocs = if (showHero && filtered.size > 1) {
                    filtered.filterNot { it.id == mostRecent!!.id }
                } else if (showHero && filtered.size == 1 && filtered.first().id == mostRecent!!.id) {
                    emptyList()
                } else {
                    filtered
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(strings.noSearchResults, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (listDocs.isNotEmpty()) {
                    Text("${strings.recentDocuments} (${listDocs.size})", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)

                    if (viewMode == LibraryViewMode.GRID) {
                        val gridState = rememberLazyGridState()
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyVerticalGrid(
                                state = gridState,
                                columns = GridCells.Adaptive(minSize = 290.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                                modifier = Modifier.fillMaxSize().padding(end = 10.dp)
                            ) {
                                items(listDocs, key = { it.id }) { doc ->
                                    DocumentGridCard(document = doc, strings = strings, onOpen = onOpenDocument, onRename = { renamingDoc = it }, onDelete = onDeleteDocument, onRelink = onRelinkDocument)
                                }
                            }
                            VerticalScrollbar(adapter = rememberScrollbarAdapter(gridState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                        }
                    } else {
                        val listState = rememberLazyListState()
                        Box(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize().padding(end = 10.dp)
                            ) {
                                items(listDocs, key = { it.id }) { doc ->
                                    DocumentListRow(document = doc, strings = strings, onOpen = onOpenDocument, onRename = { renamingDoc = it }, onDelete = onDeleteDocument, onRelink = onRelinkDocument)
                                }
                            }
                            VerticalScrollbar(adapter = rememberScrollbarAdapter(listState), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight())
                        }
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OutlinedButton(onClick = onOpenPdfPicker) {
                            Text("${strings.openPdf} • ${strings.dropHint}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }

    renamingDoc?.let { target ->
        DocumentRenameDialog(
            document = target,
            strings = strings,
            onDismiss = { renamingDoc = null },
            onConfirm = { newTitle -> onRenameDocument(target, newTitle); renamingDoc = null }
        )
    }
}
