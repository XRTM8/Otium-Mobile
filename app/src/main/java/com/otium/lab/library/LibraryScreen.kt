package com.otium.lab.library

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.otium.lab.R
import com.otium.lab.library.components.*

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    isLandscape: Boolean,
    onOpenSettings: () -> Unit,
    onOpenPdf: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var documentToRename by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToDelete by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToFolder by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToRelink by remember { mutableStateOf<StoredDocument?>(null) }
    var showBatchFolderDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = uiState.selectedUris.isNotEmpty()) { viewModel.clearSelection() }

    val openPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.importAndOpenDocument(context, uri, onOpenPdf)
        }
    }
    val relinkPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = documentToRelink
        documentToRelink = null
        if (uri != null && target != null) {
            viewModel.relinkDocument(context, target, uri) { finalUri, resolvedTitle ->
                onOpenPdf(finalUri, resolvedTitle)
            }
        }
    }

    val heroDoc = if (uiState.selectedFilterIndex == 0 && uiState.selectedFolder == null && uiState.searchQuery.isBlank()) {
        uiState.documents.firstOrNull()?.takeIf { it.lastPage > 1 || it.totalPages > 0 }
    } else null

    val filtered = remember(uiState.documents, uiState.selectedFilterIndex, uiState.selectedFolder, uiState.searchQuery, uiState.sortByName) {
        uiState.documents.filter { doc ->
            val matchesCategory = when (uiState.selectedFilterIndex) {
                1 -> doc.totalPages > 0 && doc.lastPage in 2 until doc.totalPages
                2 -> doc.totalPages > 0 && doc.lastPage >= doc.totalPages
                3 -> doc.isScanned
                else -> true
            }
            val matchesFolder = uiState.selectedFolder == null || doc.folder == uiState.selectedFolder
            val matchesSearch = uiState.searchQuery.isBlank() || doc.title.contains(uiState.searchQuery.trim(), ignoreCase = true)
            matchesCategory && matchesFolder && matchesSearch
        }.let { list -> if (uiState.sortByName) list.sortedBy { it.title.lowercase() } else list }
    }
    val listDocuments = if (heroDoc != null) filtered.filterNot { it.uriString == heroDoc.uriString } else filtered

    @Composable
    fun renderCard(doc: StoredDocument, modifier: Modifier) {
        val isSelected = doc.uriString in uiState.selectedUris
        val onDocClick = { if (uiState.selectedUris.isNotEmpty()) viewModel.toggleSelection(doc.uriString) else onOpenPdf(doc.uri, doc.title) }
        val onDocLongClick = { viewModel.toggleSelection(doc.uriString) }
        val onDocShare = {
            viewModel.shareDocument(context, doc, context.getString(R.string.share_document_chooser)) {
                Toast.makeText(context, context.getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
            }
        }
        val onDocExport = {
            viewModel.exportToDownloads(doc) { ok ->
                Toast.makeText(context, context.getString(if (ok) R.string.export_success else R.string.export_failed), Toast.LENGTH_SHORT).show()
            }
        }
        if (uiState.isGridView) {
            DocumentGridCard(
                doc = doc, isSelected = isSelected, modifier = modifier,
                onClick = onDocClick, onLongClick = onDocLongClick, onShare = onDocShare,
                onFolder = { documentToFolder = doc }, onRename = { documentToRename = doc },
                onExport = onDocExport,
                onRelink = { documentToRelink = doc; relinkPdfLauncher.launch(arrayOf("application/pdf")) },
                onDelete = { documentToDelete = doc },
                onThumbFailed = { viewModel.markUriInaccessible(doc.uriString) }
            )
        } else {
            DocumentCard(
                doc = doc, isSelected = isSelected, modifier = modifier,
                onClick = onDocClick, onLongClick = onDocLongClick, onShare = onDocShare,
                onFolder = { documentToFolder = doc }, onRename = { documentToRename = doc },
                onExport = onDocExport,
                onRelink = { documentToRelink = doc; relinkPdfLauncher.launch(arrayOf("application/pdf")) },
                onDelete = { documentToDelete = doc },
                onThumbFailed = { viewModel.markUriInaccessible(doc.uriString) }
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (isLandscape) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing,
        topBar = {
            if (uiState.selectedUris.isNotEmpty()) {
                LibrarySelectionTopBar(
                    selectedCount = uiState.selectedUris.size,
                    isMerging = uiState.isMerging,
                    onClearSelection = viewModel::clearSelection,
                    onBatchFolder = { showBatchFolderDialog = true },
                    onMergeSelected = {
                        viewModel.mergeSelected(context) { res ->
                            val msg = if (res.isSuccess) context.getString(R.string.merge_success)
                            else context.getString(R.string.merge_failed, res.exceptionOrNull()?.localizedMessage ?: "")
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDeleteSelected = viewModel::deleteSelected
                )
            }
        }
    ) { paddingValues ->
        if (isLandscape) {
            LibraryLandscapeContent(
                uiState = uiState, heroDoc = heroDoc, filtered = filtered, listDocuments = listDocuments, paddingValues = paddingValues,
                onToggleSearch = viewModel::toggleSearchExpanded, onToggleGridView = viewModel::toggleGridView, onQueryChange = viewModel::setSearchQuery,
                onOpenPdfPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) }, onOpenSettings = onOpenSettings,
                onSelectFilter = viewModel::selectFilter, onSelectFolder = viewModel::selectFolder, onToggleSort = viewModel::toggleSort,
                onCleanupDeadLinks = {
                    viewModel.cleanupDeadLinks(context) { removed ->
                        Toast.makeText(context, context.getString(R.string.cleanup_imported_done, removed), Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenPdf = { onOpenPdf(it.uri, it.title) }, renderCard = { d, m -> renderCard(d, m) }
            )
        } else {
            LibraryPortraitContent(
                uiState = uiState, heroDoc = heroDoc, filtered = filtered, listDocuments = listDocuments, paddingValues = paddingValues,
                onToggleSearch = viewModel::toggleSearchExpanded, onToggleGridView = viewModel::toggleGridView, onQueryChange = viewModel::setSearchQuery,
                onOpenPdfPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) }, onOpenSettings = onOpenSettings,
                onSelectFilter = viewModel::selectFilter, onSelectFolder = viewModel::selectFolder, onToggleSort = viewModel::toggleSort,
                onCleanupDeadLinks = {
                    viewModel.cleanupDeadLinks(context) { removed ->
                        Toast.makeText(context, context.getString(R.string.cleanup_imported_done, removed), Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenPdf = { onOpenPdf(it.uri, it.title) }, renderCard = { d, m -> renderCard(d, m) }
            )
        }

        documentToRename?.let { doc ->
            DocumentRenameDialog(initialTitle = doc.title, onConfirm = { viewModel.renameDocument(doc, it); documentToRename = null }, onDismiss = { documentToRename = null })
        }
        documentToDelete?.let { doc ->
            DocumentDeleteDialog(documentTitle = doc.title, onConfirm = { viewModel.deleteDocument(doc); documentToDelete = null }, onDismiss = { documentToDelete = null })
        }
        documentToFolder?.let { doc ->
            DocumentFolderDialog(initialFolder = doc.folder, existingFolders = uiState.existingFolders, onConfirm = { viewModel.updateFolder(doc, it); documentToFolder = null }, onDismiss = { documentToFolder = null })
        }
        if (showBatchFolderDialog) {
            DocumentFolderDialog(initialFolder = "", existingFolders = uiState.existingFolders, onConfirm = { viewModel.updateSelectedFolders(it); showBatchFolderDialog = false }, onDismiss = { showBatchFolderDialog = false })
        }
    }
}
