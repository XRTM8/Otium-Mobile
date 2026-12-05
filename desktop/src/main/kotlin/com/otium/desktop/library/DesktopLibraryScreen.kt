package com.otium.desktop.library

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.library.components.ContinueReadingHero
import com.otium.desktop.library.components.DocumentGridCard
import com.otium.desktop.library.components.DocumentRenameDialog
import com.otium.desktop.library.components.LibraryToolbar
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.LibraryFilter

@Composable
fun DesktopLibraryScreen(
    documents: List<DesktopDocument>,
    strings: DesktopStrings,
    onOpenDocument: (DesktopDocument) -> Unit,
    onOpenPdfPicker: () -> Unit,
    onRenameDocument: (DesktopDocument, String) -> Unit,
    onDeleteDocument: (DesktopDocument) -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(LibraryFilter.ALL) }
    var renamingDoc by remember { mutableStateOf<DesktopDocument?>(null) }

    val filtered = remember(documents, query, filter) {
        documents.filter { doc ->
            val matchesQuery = query.isBlank() || doc.title.contains(query, ignoreCase = true)
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.IN_PROGRESS -> !doc.isCompleted
                LibraryFilter.COMPLETED -> doc.isCompleted
            }
            matchesQuery && matchesFilter
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = 1040.dp).fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LibraryToolbar(
                strings = strings,
                query = query,
                onQueryChange = { query = it },
                activeFilter = filter,
                onFilterChange = { filter = it },
                onOpenPdfPicker = onOpenPdfPicker
            )

            if (documents.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text(strings.emptyLibraryTitle, style = MaterialTheme.typography.titleLarge)
                        Text(
                            strings.emptyLibrarySubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                val mostRecent = documents.firstOrNull()
                if (mostRecent != null && query.isBlank() && filter == LibraryFilter.ALL) {
                    ContinueReadingHero(
                        document = mostRecent,
                        strings = strings,
                        onOpen = onOpenDocument
                    )
                }

                Text(
                    text = "${strings.recentDocuments} (${filtered.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 300.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filtered, key = { it.id }) { doc ->
                        DocumentGridCard(
                            document = doc,
                            strings = strings,
                            onOpen = onOpenDocument,
                            onRename = { renamingDoc = it },
                            onDelete = onDeleteDocument
                        )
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
            onConfirm = { newTitle ->
                onRenameDocument(target, newTitle)
                renamingDoc = null
            }
        )
    }
}
