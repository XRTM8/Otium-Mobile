package com.otium.lab.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.otium.lab.R
import com.otium.lab.library.components.*
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    isLandscape: Boolean,
    onOpenSettings: () -> Unit,
    onOpenPdf: (Uri, String) -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var documentToRename by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToDelete by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToBeam by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToFolder by remember { mutableStateOf<StoredDocument?>(null) }
    var documentToRelink by remember { mutableStateOf<StoredDocument?>(null) }
    var showBatchFolderDialog by remember { mutableStateOf(false) }
    var showBatchDeleteConfirm by remember { mutableStateOf(false) }
    var showBatchBeamDialog by remember { mutableStateOf(false) }
    var showMergeOrderDialog by remember { mutableStateOf(false) }
    var folderToManage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = uiState.selectedUris.isNotEmpty()) { viewModel.clearSelection() }
    BackHandler(enabled = uiState.selectedUris.isEmpty() && (uiState.isSearchExpanded || uiState.searchQuery.isNotEmpty())) {
        if (uiState.searchQuery.isNotEmpty()) viewModel.setSearchQuery("")
        if (uiState.isSearchExpanded) viewModel.toggleSearchExpanded()
    }

    val openPdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importMultipleDocuments(
                context = context,
                uris = uris,
                onSingleReady = onOpenPdf,
                onBatchDone = { count ->
                    scope.launch {
                        snackbarHostState.showSnackbar(
                            context.resources.getQuantityString(R.plurals.backup_import_plural, count, count)
                        )
                    }
                },
                onError = {
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.import_failed_toast)) }
                }
            )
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
        uiState.documents.firstOrNull()?.takeIf {
            (it.totalPages == 0 || it.lastPage < it.totalPages) && (it.lastPage > 1 || it.totalPages > 0)
        }
    } else null

    val filtered = remember(
        uiState.documents, uiState.selectedFilterIndex, uiState.selectedFolder,
        uiState.searchQuery, uiState.sortMode, uiState.inaccessibleUris
    ) {
        val q = uiState.searchQuery.trim()
        uiState.documents.filter { doc ->
            val matchesCategory = when (uiState.selectedFilterIndex) {
                1 -> doc.isFavorite
                2 -> doc.totalPages > 0 && doc.lastPage in 2 until doc.totalPages
                3 -> doc.lastPage <= 1 && (doc.totalPages == 0 || doc.lastPage < doc.totalPages)
                4 -> doc.totalPages > 0 && doc.lastPage >= doc.totalPages
                5 -> doc.highlightCount > 0
                6 -> doc.isScanned
                7 -> doc.uriString in uiState.inaccessibleUris
                else -> true
            }
            val matchesFolder = uiState.selectedFolder == null || doc.folder == uiState.selectedFolder
            val matchesSearch = q.isBlank() ||
                doc.title.contains(q, ignoreCase = true) ||
                doc.folder.contains(q, ignoreCase = true)
            matchesCategory && matchesFolder && matchesSearch
        }.let { list ->
            when (uiState.sortMode) {
                LibrarySortMode.RECENT_DESC -> list
                LibrarySortMode.RECENT_ASC -> list.sortedBy { it.timestamp }
                LibrarySortMode.NAME_ASC -> list.sortedBy { it.title.lowercase() }
                LibrarySortMode.NAME_DESC -> list.sortedByDescending { it.title.lowercase() }
                LibrarySortMode.PROGRESS_DESC -> list.sortedByDescending {
                    if (it.totalPages > 0) it.lastPage.toFloat() / it.totalPages.toFloat() else 0f
                }
                LibrarySortMode.PAGES_DESC -> list.sortedByDescending { it.totalPages }
            }
        }
    }
    val listDocuments = if (heroDoc != null) filtered.filterNot { it.uriString == heroDoc.uriString } else filtered

    @Composable
    fun renderCard(doc: StoredDocument, modifier: Modifier) {
        val isSelected = doc.uriString in uiState.selectedUris
        val onDocClick = { if (uiState.selectedUris.isNotEmpty()) viewModel.toggleSelection(doc.uriString) else onOpenPdf(doc.uri, doc.title) }
        val onDocLongClick = { viewModel.toggleSelection(doc.uriString) }
        val onDocShare = {
            viewModel.shareDocument(context, doc, context.getString(R.string.share_document_chooser)) {
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.share_failed)) }
            }
        }
        val onDocExport = {
            viewModel.exportToDownloads(doc) { ok ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(if (ok) R.string.export_success else R.string.export_failed))
                }
            }
        }
        if (uiState.isGridView) {
            DocumentGridCard(
                doc = doc, isSelected = isSelected, modifier = modifier,
                onClick = onDocClick, onLongClick = onDocLongClick, onShare = onDocShare,
                onFolder = { documentToFolder = doc }, onRename = { documentToRename = doc },
                onExport = onDocExport,
                onSendToPc = { documentToBeam = doc },
                onRelink = { documentToRelink = doc; relinkPdfLauncher.launch(arrayOf("application/pdf")) },
                onDelete = { documentToDelete = doc },
                onToggleFavorite = { viewModel.toggleFavorite(doc) },
                onThumbFailed = { viewModel.markUriInaccessible(doc.uriString) }
            )
        } else {
            DocumentCard(
                doc = doc, isSelected = isSelected, modifier = modifier,
                onClick = onDocClick, onLongClick = onDocLongClick, onShare = onDocShare,
                onFolder = { documentToFolder = doc }, onRename = { documentToRename = doc },
                onExport = onDocExport,
                onSendToPc = { documentToBeam = doc },
                onRelink = { documentToRelink = doc; relinkPdfLauncher.launch(arrayOf("application/pdf")) },
                onDelete = { documentToDelete = doc },
                onToggleFavorite = { viewModel.toggleFavorite(doc) },
                onThumbFailed = { viewModel.markUriInaccessible(doc.uriString) }
            )
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = if (isLandscape) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing,
        topBar = {
            if (uiState.selectedUris.isNotEmpty()) {
                LibrarySelectionTopBar(
                    selectedCount = uiState.selectedUris.size,
                    isMerging = uiState.isMerging,
                    onClearSelection = viewModel::clearSelection,
                    onSelectAll = { viewModel.selectAll(filtered.map { it.uriString }) },
                    onBatchFolder = { showBatchFolderDialog = true },
                    onBatchSendToPc = { showBatchBeamDialog = true },
                    onMergeSelected = { showMergeOrderDialog = true },
                    onDeleteSelected = { showBatchDeleteConfirm = true }
                )
            }
        }
    ) { paddingValues ->
        val onCleanup: () -> Unit = {
            viewModel.cleanupDeadLinks(context) { removed ->
                scope.launch {
                    snackbarHostState.showSnackbar(
                        context.resources.getQuantityString(R.plurals.cleanup_imported_plural, removed, removed)
                    )
                }
            }
        }
        if (isLandscape) {
            LibraryLandscapeContent(
                uiState = uiState, heroDoc = heroDoc, filtered = filtered, listDocuments = listDocuments, paddingValues = paddingValues,
                onToggleSearch = viewModel::toggleSearchExpanded, onToggleGridView = viewModel::toggleGridView, onQueryChange = viewModel::setSearchQuery,
                onOpenPdfPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) }, onOpenSettings = onOpenSettings,
                onSelectFilter = viewModel::selectFilter, onSelectFolder = viewModel::selectFolder,
                onManageFolder = { folderToManage = it },
                onSelectSortMode = viewModel::selectSortMode, onClearFilters = viewModel::clearFilters,
                onRefresh = { viewModel.refreshLibrary(context) },
                onCleanupDeadLinks = onCleanup, onOpenPdf = { onOpenPdf(it.uri, it.title) }, renderCard = { d, m -> renderCard(d, m) }
            )
        } else {
            LibraryPortraitContent(
                uiState = uiState, heroDoc = heroDoc, filtered = filtered, listDocuments = listDocuments, paddingValues = paddingValues,
                onToggleSearch = viewModel::toggleSearchExpanded, onToggleGridView = viewModel::toggleGridView, onQueryChange = viewModel::setSearchQuery,
                onOpenPdfPicker = { openPdfLauncher.launch(arrayOf("application/pdf")) }, onOpenSettings = onOpenSettings,
                onSelectFilter = viewModel::selectFilter, onSelectFolder = viewModel::selectFolder,
                onManageFolder = { folderToManage = it },
                onSelectSortMode = viewModel::selectSortMode, onClearFilters = viewModel::clearFilters,
                onRefresh = { viewModel.refreshLibrary(context) },
                onCleanupDeadLinks = onCleanup, onOpenPdf = { onOpenPdf(it.uri, it.title) }, renderCard = { d, m -> renderCard(d, m) }
            )
        }

        documentToRename?.let { doc ->
            DocumentRenameDialog(
                initialTitle = doc.title,
                onConfirm = {
                    viewModel.renameDocument(doc, it)
                    documentToRename = null
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.document_renamed_toast)) }
                },
                onDismiss = { documentToRename = null }
            )
        }
        documentToDelete?.let { doc ->
            DocumentDeleteDialog(
                documentTitle = doc.title,
                onConfirm = {
                    viewModel.deleteDocument(doc)
                    documentToDelete = null
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.document_deleted_toast)) }
                },
                onDismiss = { documentToDelete = null }
            )
        }
        documentToBeam?.let { doc ->
            com.otium.lab.beam.BeamSendDialog(
                uri = doc.uri,
                title = doc.title,
                lastPage = doc.lastPage,
                onDismiss = { documentToBeam = null }
            )
        }
        if (showBatchBeamDialog) {
            val selectedDocs = filtered.filter { it.uriString in uiState.selectedUris }
            val first = selectedDocs.firstOrNull()
            if (first != null) {
                com.otium.lab.beam.BeamSendDialog(
                    uri = first.uri,
                    title = first.title,
                    lastPage = first.lastPage,
                    extraDocs = selectedDocs.map { Triple(it.uri, it.title, it.lastPage) },
                    onDismiss = { showBatchBeamDialog = false; viewModel.clearSelection() }
                )
            } else {
                showBatchBeamDialog = false
            }
        }
        documentToFolder?.let { doc ->
            DocumentFolderDialog(
                initialFolder = doc.folder,
                existingFolders = uiState.existingFolders,
                onConfirm = {
                    viewModel.updateFolder(doc, it)
                    documentToFolder = null
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
                },
                onDismiss = { documentToFolder = null }
            )
        }
        if (showBatchFolderDialog) {
            DocumentFolderDialog(
                initialFolder = "",
                existingFolders = uiState.existingFolders,
                onConfirm = {
                    viewModel.updateSelectedFolders(it)
                    showBatchFolderDialog = false
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
                },
                onDismiss = { showBatchFolderDialog = false }
            )
        }
        if (showBatchDeleteConfirm) {
            val count = uiState.selectedUris.size
            AlertDialog(
                onDismissRequest = { showBatchDeleteConfirm = false },
                title = { Text(pluralStringResource(R.plurals.delete_selected_plural, count, count)) },
                text = { Text(stringResource(R.string.delete_selected_confirm)) },
                confirmButton = {
                    TextButton(onClick = {
                        showBatchDeleteConfirm = false
                        viewModel.deleteSelected()
                    }) {
                        Text(stringResource(R.string.delete_action), color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showBatchDeleteConfirm = false }) { Text(stringResource(R.string.cancel)) }
                }
            )
        }
        if (showMergeOrderDialog) {
            val selectedDocs = uiState.documents.filter { it.uriString in uiState.selectedUris }
            MergeOrderDialog(
                initialDocs = selectedDocs,
                onConfirm = { ordered, name ->
                    showMergeOrderDialog = false
                    viewModel.mergeOrdered(context, ordered, name) { res ->
                        val msg = if (res.isSuccess) context.getString(R.string.merge_success)
                        else context.getString(R.string.merge_failed, res.exceptionOrNull()?.localizedMessage ?: "")
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                },
                onDismiss = { showMergeOrderDialog = false }
            )
        }
        folderToManage?.let { folder ->
            FolderManageDialog(
                folderName = folder,
                onRename = { newName ->
                    folderToManage = null
                    viewModel.renameFolder(folder, newName)
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
                },
                onRemoveFolder = {
                    folderToManage = null
                    viewModel.renameFolder(folder, "")
                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.folder_updated_toast)) }
                },
                onDismiss = { folderToManage = null }
            )
        }
    }
}
