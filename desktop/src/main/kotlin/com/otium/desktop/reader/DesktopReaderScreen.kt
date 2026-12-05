package com.otium.desktop.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.reader.components.PdfInspectorSidebar
import com.otium.desktop.reader.components.PdfJumpDialog
import com.otium.desktop.reader.components.PdfNoteDialog
import com.otium.desktop.reader.components.PdfPageCanvas
import com.otium.desktop.reader.components.PdfPageTextDialog
import com.otium.desktop.reader.components.PdfSearchBar
import com.otium.desktop.reader.components.ReaderBottomBar
import com.otium.desktop.reader.components.ReaderTabsBar
import com.otium.desktop.reader.components.ReaderTopBar
import com.otium.shared.protocol.BeamPoint

@Composable
fun DesktopReaderScreen(
    document: DesktopDocument?,
    openDocuments: List<DesktopDocument>,
    pageColorMode: PageColorMode,
    zoomScale: Float,
    isFullscreen: Boolean,
    viewLayout: DesktopViewLayout,
    beamRunning: Boolean,
    laserPoint: BeamPoint?,
    showJumpDialog: Boolean,
    showSearchBar: Boolean,
    strings: DesktopStrings,
    onBackToLibrary: () -> Unit,
    onSelectTab: (DesktopDocument) -> Unit,
    onCloseTab: (DesktopDocument) -> Unit,
    onOpenNewPdf: () -> Unit,
    onPageChange: (Int) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onAddNote: (Int, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onCycleViewLayout: () -> Unit,
    onOpenBeamDialog: () -> Unit,
    onCyclePageColor: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleFullscreen: () -> Unit,
    onShowJumpDialog: (Boolean) -> Unit,
    onShowSearchBar: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (document == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                )
                Text(strings.noDocOpen, style = MaterialTheme.typography.titleLarge)
                Text(
                    strings.selectDocFromLibrary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onOpenNewPdf) {
                        Text(strings.openPdf)
                    }
                    OutlinedButton(onClick = onBackToLibrary) {
                        Text(strings.navLibrary)
                    }
                }
            }
        }
        return
    }

    var showInspector by remember { mutableStateOf(false) }
    var showPageTextDialog by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        if (!isFullscreen) {
            ReaderTabsBar(
                openDocuments = openDocuments,
                activeDocId = document.id,
                strings = strings,
                onSelectDoc = onSelectTab,
                onCloseDoc = onCloseTab,
                onOpenNewPdf = onOpenNewPdf
            )

            ReaderTopBar(
                document = document,
                currentPage = document.lastPage,
                pageColorMode = pageColorMode,
                zoomScale = zoomScale,
                isFullscreen = isFullscreen,
                showThumbnails = showInspector,
                showSearchBar = showSearchBar,
                viewLayout = viewLayout,
                beamRunning = beamRunning,
                strings = strings,
                onBack = onBackToLibrary,
                onToggleThumbnails = { showInspector = !showInspector },
                onToggleSearch = { onShowSearchBar(!showSearchBar) },
                onCycleViewLayout = onCycleViewLayout,
                onOpenBeamDialog = onOpenBeamDialog,
                onOpenJumpDialog = { onShowJumpDialog(true) },
                onOpenPageText = { showPageTextDialog = true },
                onOpenNoteDialog = { showNoteDialog = true },
                onCyclePageColor = onCyclePageColor,
                onZoomIn = { onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) },
                onZoomOut = { onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.6f)) },
                onResetZoom = { onZoomChange(1.0f) },
                onToggleFullscreen = onToggleFullscreen
            )
        }

        AnimatedVisibility(visible = showSearchBar) {
            PdfSearchBar(
                filePath = document.filePath,
                strings = strings,
                onJumpToPage = onPageChange,
                onClose = { onShowSearchBar(false) }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = showInspector && !isFullscreen) {
                    PdfInspectorSidebar(
                        filePath = document.filePath,
                        totalPages = document.totalPages,
                        currentPage = document.lastPage,
                        bookmarks = document.bookmarks,
                        notes = document.notes,
                        strings = strings,
                        onSelectPage = onPageChange,
                        onDeleteNote = onDeleteNote
                    )
                }

                PdfPageCanvas(
                    filePath = document.filePath,
                    totalPages = document.totalPages,
                    currentPage = document.lastPage,
                    zoomScale = zoomScale,
                    pageColorMode = pageColorMode,
                    viewLayout = viewLayout,
                    highlights = document.highlights,
                    laserPoint = laserPoint,
                    onVisiblePageChange = onPageChange,
                    onZoomChange = onZoomChange,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }

            if (!isFullscreen) {
                ReaderBottomBar(
                    currentPage = document.lastPage,
                    totalPages = document.totalPages,
                    isBookmarked = document.lastPage in document.bookmarks,
                    strings = strings,
                    onPageSelected = onPageChange,
                    onOpenJumpDialog = { onShowJumpDialog(true) },
                    onToggleBookmark = { onToggleBookmark(document.lastPage) },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }

    if (showJumpDialog) {
        PdfJumpDialog(
            currentPage = document.lastPage,
            totalPages = document.totalPages,
            strings = strings,
            onDismiss = { onShowJumpDialog(false) },
            onJump = { page ->
                onPageChange(page)
                onShowJumpDialog(false)
            }
        )
    }

    if (showPageTextDialog) {
        PdfPageTextDialog(
            filePath = document.filePath,
            pageNumber = document.lastPage,
            strings = strings,
            onDismiss = { showPageTextDialog = false }
        )
    }

    if (showNoteDialog) {
        PdfNoteDialog(
            pageNumber = document.lastPage,
            strings = strings,
            onDismiss = { showNoteDialog = false },
            onSave = { noteText ->
                onAddNote(document.lastPage, noteText)
                showNoteDialog = false
            }
        )
    }
}
