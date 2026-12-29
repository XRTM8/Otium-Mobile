package com.otium.lab.library.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.library.LibrarySortMode
import com.otium.lab.library.LibraryUiState
import com.otium.lab.library.StoredDocument

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryPortraitContent(
    uiState: LibraryUiState,
    heroDoc: StoredDocument?,
    filtered: List<StoredDocument>,
    listDocuments: List<StoredDocument>,
    paddingValues: PaddingValues,
    onToggleSearch: () -> Unit,
    onToggleGridView: () -> Unit = {},
    onQueryChange: (String) -> Unit,
    onOpenPdfPicker: () -> Unit,
    onOpenSettings: () -> Unit,
    onSelectFilter: (Int) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onManageFolder: (String) -> Unit = {},
    onSelectSortMode: (LibrarySortMode) -> Unit,
    onClearFilters: () -> Unit = {},
    onRefresh: () -> Unit = {},
    onCleanupDeadLinks: () -> Unit = {},
    onOpenPdf: (StoredDocument) -> Unit,
    renderCard: @Composable (StoredDocument, Modifier) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
        Surface(color = MaterialTheme.colorScheme.background) {
            Column {
                LibraryHeader(
                    documentCount = uiState.documents.size, isLandscape = false, showSearchButton = uiState.documents.isNotEmpty(),
                    isSearchExpanded = uiState.isSearchExpanded, isGridView = uiState.isGridView,
                    onToggleSearch = onToggleSearch, onToggleGridView = onToggleGridView, onOpenPdfPicker = onOpenPdfPicker, onOpenSettings = onOpenSettings,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                )
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
            }
        }
        PullToRefreshBox(
            isRefreshing = uiState.isRefreshing,
            onRefresh = onRefresh,
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
            contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        if (uiState.documents.isNotEmpty()) {
            item {
                androidx.compose.animation.AnimatedVisibility(visible = uiState.isSearchExpanded) {
                    DocumentSearchBar(query = uiState.searchQuery, onQueryChange = onQueryChange)
                }
            }
        }
        if (heroDoc != null) {
            item { ContinueReadingHero(mostRecent = heroDoc, onOpenPdf = onOpenPdf) }
        }
        if (uiState.documents.isNotEmpty()) {
            item {
                DocumentFilterChips(
                    selectedFilterIndex = uiState.selectedFilterIndex, totalCount = uiState.documents.size,
                    deadUriCount = uiState.deadUriCount,
                    folders = uiState.existingFolders, selectedFolder = uiState.selectedFolder,
                    sortMode = uiState.sortMode, showSortChip = uiState.documents.size > 1,
                    onSelectFilter = onSelectFilter, onSelectFolder = onSelectFolder, onManageFolder = onManageFolder, onSelectSortMode = onSelectSortMode
                )
            }
        }
        if (uiState.deadUriCount > 0) {
            item {
                DeadLinksBanner(count = uiState.deadUriCount, onCleanup = onCleanupDeadLinks)
            }
        }
        if (uiState.isInitialLoading) {
            item { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() } }
        } else if (uiState.documents.isEmpty()) {
            item { EmptyLibraryState(isFilteredEmpty = false, onOpenPdfPicker = onOpenPdfPicker) }
        } else if (filtered.isEmpty()) {
            item { EmptyLibraryState(isFilteredEmpty = true, onClearFilters = onClearFilters) }
        } else if (listDocuments.isNotEmpty()) {
            if (heroDoc != null) {
                item {
                    Text(text = stringResource(R.string.other_documents_count, listDocuments.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (uiState.isGridView) {
                items(
                    items = listDocuments.chunked(2),
                    key = { row -> row.joinToString("_") { it.uriString } },
                    contentType = { "doc_grid_row" }
                ) { rowDocs ->
                    Row(
                        modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max).animateItem(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowDocs.forEach { doc ->
                            Box(modifier = Modifier.weight(1f).fillMaxHeight()) { renderCard(doc, Modifier) }
                        }
                        if (rowDocs.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            } else {
                items(
                    items = listDocuments,
                    key = { it.uriString },
                    contentType = { "doc_list_item" }
                ) { doc -> renderCard(doc, Modifier.animateItem()) }
            }
        }
        }
        }
    }
}
