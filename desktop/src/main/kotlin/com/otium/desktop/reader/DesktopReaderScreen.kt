package com.otium.desktop.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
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
import com.otium.desktop.reader.components.ReaderTabsBar
import com.otium.desktop.reader.components.ReaderTopBar
import com.otium.shared.protocol.BeamPoint

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopReaderScreen(
    document: DesktopDocument?,
    openDocuments: List<DesktopDocument>,
    pageColorMode: PageColorMode,
    zoomScale: Float,
    isFocusMode: Boolean,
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
    onToggleFocusMode: () -> Unit,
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
    var hoverTopEdge by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        if (!isFocusMode) {
            if (openDocuments.size > 1) {
                ReaderTabsBar(
                    openDocuments = openDocuments,
                    activeDocId = document.id,
                    strings = strings,
                    onSelectDoc = onSelectTab,
                    onCloseDoc = onCloseTab,
                    onOpenNewPdf = onOpenNewPdf
                )
            }

            ReaderTopBar(
                document = document,
                currentPage = document.lastPage,
                pageColorMode = pageColorMode,
                zoomScale = zoomScale,
                showInspector = showInspector,
                showSearchBar = showSearchBar,
                isBookmarked = document.lastPage in document.bookmarks,
                viewLayout = viewLayout,
                beamRunning = beamRunning,
                strings = strings,
                onBack = onBackToLibrary,
                onPrevPage = { if (document.lastPage > 1) onPageChange(document.lastPage - 1) },
                onNextPage = { if (document.lastPage < document.totalPages) onPageChange(document.lastPage + 1) },
                onToggleInspector = { showInspector = !showInspector },
                onToggleSearch = { onShowSearchBar(!showSearchBar) },
                onToggleBookmark = { onToggleBookmark(document.lastPage) },
                onCycleViewLayout = onCycleViewLayout,
                onOpenBeamDialog = onOpenBeamDialog,
                onOpenJumpDialog = { onShowJumpDialog(true) },
                onOpenPageText = { showPageTextDialog = true },
                onOpenNoteDialog = { showNoteDialog = true },
                onCyclePageColor = onCyclePageColor,
                onZoomIn = { onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) },
                onZoomOut = { onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.6f)) },
                onResetZoom = { onZoomChange(1.0f) },
                onEnterFocusMode = onToggleFocusMode
            )
        }

        AnimatedVisibility(visible = showSearchBar && !isFocusMode) {
            PdfSearchBar(
                filePath = document.filePath,
                strings = strings,
                onJumpToPage = onPageChange,
                onClose = { onShowSearchBar(false) }
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .onPointerEvent(PointerEventType.Move) { event ->
                    if (isFocusMode) {
                        val y = event.changes.firstOrNull()?.position?.y ?: 999f
                        hoverTopEdge = y < 80f
                    }
                }
        ) {
            Row(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(visible = showInspector && !isFocusMode) {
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

            // Subtle auto-hiding exit pill in Focus/Zen Mode
            androidx.compose.animation.AnimatedVisibility(
                visible = isFocusMode && hoverTopEdge,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shadowElevation = 6.dp
                ) {
                    TextButton(
                        onClick = onToggleFocusMode,
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exitFocusMode, style = MaterialTheme.typography.labelLarge)
                    }
                }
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
