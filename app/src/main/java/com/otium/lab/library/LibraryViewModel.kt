package com.otium.lab.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.library.util.PdfMerger
import com.otium.lab.library.util.StorageCleanupHelper
import com.otium.lab.ui.theme.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LibrarySortMode(val labelResId: Int) {
    RECENT_DESC(com.otium.lab.R.string.sort_recent_desc),
    RECENT_ASC(com.otium.lab.R.string.sort_recent_asc),
    NAME_ASC(com.otium.lab.R.string.sort_name_asc),
    NAME_DESC(com.otium.lab.R.string.sort_name_desc),
    PROGRESS_DESC(com.otium.lab.R.string.sort_progress_desc),
    PAGES_DESC(com.otium.lab.R.string.sort_pages_desc)
}

@Immutable
data class LibraryUiState(
    val documents: List<StoredDocument> = emptyList(),
    val isInitialLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isImporting: Boolean = false,
    val searchQuery: String = "",
    val isSearchExpanded: Boolean = false,
    val selectedFilterIndex: Int = 0,
    val selectedFolder: String? = null,
    val sortMode: LibrarySortMode = LibrarySortMode.RECENT_DESC,
    val isGridView: Boolean = false,
    val deadUriCount: Int = 0,
    val inaccessibleUris: Set<String> = emptySet(),
    val selectedUris: Set<String> = emptySet(),
    val isMerging: Boolean = false
) {
    val existingFolders: List<String>
        get() = documents.map { it.folder }.filter { it.isNotBlank() }.distinct().sorted()
}

class LibraryViewModel(
    private val documentStore: DocumentStore,
    private val themePreferences: ThemePreferences? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        LibraryUiState(isGridView = themePreferences?.libraryGridView?.value ?: false)
    )
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()
    private val inaccessibleUris = mutableSetOf<String>()

    init {
        viewModelScope.launch {
            documentStore.changesTick.collect {
                reloadDocuments()
            }
        }
    }

    fun reloadDocuments() {
        viewModelScope.launch {
            val docs = withContext(Dispatchers.IO) { documentStore.getDocuments() }
            _uiState.update { state ->
                val activeFolder = state.selectedFolder?.takeIf { folder -> docs.any { it.folder == folder } }
                val activeUriSet = docs.map { it.uriString }.toSet()
                inaccessibleUris.retainAll(activeUriSet)
                state.copy(
                    documents = docs,
                    isInitialLoading = false,
                    selectedFolder = activeFolder,
                    deadUriCount = inaccessibleUris.size,
                    inaccessibleUris = inaccessibleUris.toSet()
                )
            }
        }
    }

    fun setSearchQuery(query: String) = _uiState.update { it.copy(searchQuery = query) }

    fun toggleSearchExpanded() = _uiState.update {
        val next = !it.isSearchExpanded
        it.copy(isSearchExpanded = next, searchQuery = if (!next) "" else it.searchQuery)
    }

    fun selectFilter(index: Int) = _uiState.update { it.copy(selectedFilterIndex = index) }

    fun selectFolder(folder: String?) = _uiState.update {
        it.copy(selectedFolder = if (it.selectedFolder == folder) null else folder)
    }

    fun selectSortMode(mode: LibrarySortMode) = _uiState.update { it.copy(sortMode = mode) }

    fun clearFilters() = _uiState.update {
        it.copy(selectedFilterIndex = 0, selectedFolder = null, searchQuery = "")
    }

    fun refreshLibrary(context: Context) {
        _uiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val docs = withContext(Dispatchers.IO) { documentStore.getDocuments() }
            val broken = withContext(Dispatchers.IO) {
                docs.filter { it.uri.scheme == "content" }.mapNotNull { doc ->
                    val ok = runCatching {
                        context.contentResolver.openAssetFileDescriptor(doc.uri, "r")?.use { true } ?: false
                    }.getOrDefault(false)
                    if (!ok) doc.uriString else null
                }
            }
            inaccessibleUris.clear()
            inaccessibleUris.addAll(broken)
            _uiState.update { state ->
                val activeFolder = state.selectedFolder?.takeIf { f -> docs.any { it.folder == f } }
                state.copy(
                    documents = docs,
                    isRefreshing = false,
                    isInitialLoading = false,
                    selectedFolder = activeFolder,
                    deadUriCount = inaccessibleUris.size,
                    inaccessibleUris = inaccessibleUris.toSet()
                )
            }
        }
    }

    fun renameFolder(oldFolder: String, newFolder: String) {
        viewModelScope.launch(Dispatchers.IO) {
            documentStore.renameFolder(oldFolder, newFolder)
        }
    }

    fun toggleFavorite(doc: StoredDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            documentStore.toggleFavorite(doc.uri)
        }
    }

    fun selectAll(visibleUris: List<String>) = _uiState.update {
        it.copy(selectedUris = visibleUris.toSet())
    }

    fun toggleGridView() = _uiState.update {
        val next = !it.isGridView
        themePreferences?.setLibraryGridView(next)
        it.copy(isGridView = next)
    }

    fun markUriInaccessible(uriString: String) {
        if (inaccessibleUris.add(uriString)) {
            _uiState.update {
                it.copy(deadUriCount = inaccessibleUris.size, inaccessibleUris = inaccessibleUris.toSet())
            }
        }
    }

    fun cleanupDeadLinks(context: Context, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val snapshot = inaccessibleUris.toSet()
            val pruned = withContext(Dispatchers.IO) {
                StorageCleanupHelper.pruneDeadContentUris(context, documentStore, snapshot)
            }
            inaccessibleUris.clear()
            _uiState.update { it.copy(deadUriCount = 0, inaccessibleUris = emptySet()) }
            onDone(pruned)
        }
    }

    fun toggleSelection(uriString: String) = _uiState.update { state ->
        val next = if (uriString in state.selectedUris) state.selectedUris - uriString else state.selectedUris + uriString
        state.copy(selectedUris = next)
    }

    fun clearSelection() = _uiState.update { it.copy(selectedUris = emptySet()) }

    fun importMultipleDocuments(
        context: Context,
        uris: List<Uri>,
        onSingleReady: (Uri, String) -> Unit,
        onBatchDone: (Int) -> Unit,
        onError: () -> Unit
    ) {
        if (uris.isEmpty()) return
        _uiState.update { it.copy(isImporting = true) }
        viewModelScope.launch {
            try {
                if (uris.size == 1) {
                    val (finalUri, title) = withContext(Dispatchers.IO) {
                        documentStore.importExternalAndSave(uris.first())
                    }
                    _uiState.update { it.copy(isImporting = false) }
                    onSingleReady(finalUri, title)
                } else {
                    var imported = 0
                    withContext(Dispatchers.IO) {
                        uris.forEach { uri ->
                            runCatching {
                                documentStore.importExternalAndSave(uri)
                                imported++
                            }
                        }
                    }
                    _uiState.update { it.copy(isImporting = false) }
                    onBatchDone(imported)
                }
            } catch (_: Exception) {
                _uiState.update { it.copy(isImporting = false) }
                onError()
            }
        }
    }

    fun renameDocument(doc: StoredDocument, newTitle: String) {
        viewModelScope.launch(Dispatchers.IO) {
            documentStore.renameDocument(doc, newTitle)
        }
    }

    fun updateFolder(doc: StoredDocument, folder: String) {
        viewModelScope.launch(Dispatchers.IO) {
            documentStore.updateFolder(doc.uri, folder)
        }
    }

    fun updateSelectedFolders(folder: String) {
        val selected = _uiState.value.selectedUris
        val targets = _uiState.value.documents.filter { it.uriString in selected }
        _uiState.update { it.copy(selectedUris = emptySet()) }
        viewModelScope.launch(Dispatchers.IO) {
            targets.forEach { documentStore.updateFolder(it.uri, folder) }
        }
    }

    fun deleteDocument(doc: StoredDocument) {
        viewModelScope.launch(Dispatchers.IO) {
            documentStore.deleteDocument(doc)
        }
    }

    fun relinkDocument(context: Context, oldDoc: StoredDocument, newUri: Uri, onDone: (Uri, String) -> Unit) {
        viewModelScope.launch {
            val (finalUri, resolvedTitle) = withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.takePersistableUriPermission(newUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: Exception) {}
                documentStore.relinkDocument(oldDoc.uri, newUri, oldDoc.title)
            }
            _uiState.update { state ->
                state.copy(deadUriCount = (state.deadUriCount - 1).coerceAtLeast(0))
            }
            onDone(finalUri, resolvedTitle)
        }
    }

    fun deleteSelected() {
        val selected = _uiState.value.selectedUris
        val targets = _uiState.value.documents.filter { it.uriString in selected }
        _uiState.update { it.copy(selectedUris = emptySet()) }
        viewModelScope.launch(Dispatchers.IO) {
            targets.forEach { documentStore.deleteDocument(it) }
        }
    }

    fun mergeOrdered(context: Context, orderedDocs: List<StoredDocument>, customTitle: String?, onResult: (Result<Unit>) -> Unit) {
        if (orderedDocs.size < 2) return
        _uiState.update { it.copy(isMerging = true) }
        viewModelScope.launch {
            val outcome = runCatching {
                val merged = PdfMerger.mergePdfUris(context, orderedDocs.map { it.uri }, customTitle = customTitle)
                val mergedUri = Uri.fromFile(merged)
                withContext(Dispatchers.IO) {
                    documentStore.addOrUpdateDocument(mergedUri, merged.nameWithoutExtension, isScanned = true)
                }
            }
            _uiState.update { it.copy(isMerging = false, selectedUris = if (outcome.isSuccess) emptySet() else it.selectedUris) }
            onResult(outcome)
        }
    }

    fun exportToDownloads(doc: StoredDocument, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { documentStore.exportToDownloads(doc) }
            onResult(ok)
        }
    }

    fun shareDocument(context: Context, doc: StoredDocument, chooserTitle: String, onError: () -> Unit) {
        viewModelScope.launch {
            val intent = withContext(Dispatchers.IO) {
                DocumentExporter.prepareShareIntent(context, doc.uri, doc.title)
            }
            if (intent != null) {
                context.startActivity(Intent.createChooser(intent, chooserTitle))
            } else {
                onError()
            }
        }
    }

    class Factory(
        private val documentStore: DocumentStore,
        private val themePreferences: ThemePreferences? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            LibraryViewModel(documentStore, themePreferences) as T
    }
}
