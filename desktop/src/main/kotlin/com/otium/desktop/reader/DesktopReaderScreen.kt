package com.otium.desktop.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.model.ZoomFitMode
import com.otium.desktop.reader.components.*
import com.otium.desktop.store.DesktopBackupManager
import com.otium.shared.core.PageJumpHistory
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.launch
import java.awt.Cursor
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun DesktopReaderScreen(
    document: DesktopDocument?,
    openDocuments: List<DesktopDocument>,
    pageColorMode: PageColorMode,
    zoomScale: Float,
    zoomFitMode: ZoomFitMode,
    inspectorWidthDp: Float,
    isFocusMode: Boolean,
    viewLayout: DesktopViewLayout,
    beamRunning: Boolean,
    laserPoint: BeamPoint?,
    showJumpDialog: Boolean,
    showSearchBar: Boolean,
    strings: DesktopStrings,
    onBackToLibrary: () -> Unit,
    onOpenNewPdf: () -> Unit,
    onPageChange: (Int) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onAddNote: (Int, String) -> Unit,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    onPrintDocument: () -> Unit,
    onSelectViewLayout: (DesktopViewLayout) -> Unit,
    onSelectPageColor: (PageColorMode) -> Unit,
    onOpenBeamDialog: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onFitModeChange: (ZoomFitMode) -> Unit,
    onInspectorWidthChange: (Float) -> Unit,
    onToggleFocusMode: () -> Unit,
    onShowJumpDialog: (Boolean) -> Unit,
    onShowSearchBar: (Boolean) -> Unit,
    onSecondaryPageChange: (String, Int) -> Unit = { _, _ -> },
    onSecondaryToggleBookmark: (String, Int) -> Unit = { _, _ -> },
    onSecondaryAddNote: (String, Int, String) -> Unit = { _, _, _ -> },
    onSecondaryAddHighlights: (String, List<DesktopHighlight>) -> Unit = { _, _ -> },
    autoCropMargins: Boolean = false,
    onToggleAutoCrop: () -> Unit = {},
    onToggleReadingDirection: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (document == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
                Text(strings.noDocOpen, style = MaterialTheme.typography.titleLarge)
                Text(strings.selectDocFromLibrary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = onOpenNewPdf) { Text(strings.openPdf) }
                    OutlinedButton(onClick = onBackToLibrary) { Text(strings.navLibrary) }
                }
            }
        }
        return
    }

    var showInspector by remember { mutableStateOf(false) }
    var isSelectionModeActive by remember { mutableStateOf(false) }
    var showPageTextDialog by remember { mutableStateOf(false) }
    var pageTextTargetDoc by remember(document.id) { mutableStateOf(document) }
    var pageTextTargetPage by remember(document.id) { mutableStateOf(document.lastPage) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var noteTargetDocId by remember(document.id) { mutableStateOf(document.id) }
    var noteTargetPage by remember(document.id) { mutableStateOf(document.lastPage) }
    var hoverTopEdge by remember { mutableStateOf(false) }
    var isSplitView by remember { mutableStateOf(false) }
    var peekPage by remember(document.id) { mutableStateOf<Int?>(null) }
    val secondaryDoc = remember(openDocuments, document.id) { openDocuments.firstOrNull { it.id != document.id } }
    var splitPage by remember(secondaryDoc?.id) { mutableStateOf(secondaryDoc?.lastPage ?: 1) }
    LaunchedEffect(secondaryDoc) {
        if (secondaryDoc == null && isSplitView) isSplitView = false
    }

    val scope = rememberCoroutineScope()
    val jumpHistory = remember(document.id) { PageJumpHistory() }
    val sessionTracker = remember(document.id) {
        com.otium.shared.core.ReadingSessionTracker(document.totalPages, document.lastPage)
    }
    var readingMinutesLeft by remember(document.id) { mutableStateOf<Int?>(null) }
    var jumpHistoryVersion by remember(document.id) { mutableIntStateOf(0) }

    LaunchedEffect(document.id, document.lastPage) {
        sessionTracker.onPageVisited(document.lastPage, System.currentTimeMillis())
        readingMinutesLeft = sessionTracker.snapshot(document.lastPage).estimatedMinutesLeft
    }

    fun jumpToPage(target: Int) {
        val clamped = target.coerceIn(1, document.totalPages.coerceAtLeast(1))
        if (clamped != document.lastPage) {
            jumpHistory.recordJump(document.lastPage, clamped)
            jumpHistoryVersion++
            onPageChange(clamped)
        }
    }

    fun jumpBack() {
        jumpHistory.goBack(document.lastPage)?.let { target ->
            jumpHistoryVersion++
            onPageChange(target)
        }
    }

    fun jumpForward() {
        jumpHistory.goForward(document.lastPage)?.let { target ->
            jumpHistoryVersion++
            onPageChange(target)
        }
    }

    fun exportMarkdownDialog() {
        val dialog = FileDialog(null as Frame?, if (strings.isArabic) "تصدير الملاحظات Markdown" else "Export Markdown", FileDialog.SAVE)
        dialog.file = "${document.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")}_notes.md"
        dialog.isVisible = true
        val dir = dialog.directory ?: return
        val fileName = dialog.file ?: return
        val target = File(dir, if (fileName.endsWith(".md", ignoreCase = true)) fileName else "$fileName.md")
        scope.launch {
            DesktopBackupManager.exportDocumentMarkdown(target, document)
        }
    }

    fun exportAnnotatedPdfDialog() {
        val dialog = FileDialog(null as Frame?, if (strings.isArabic) "تصدير PDF بالهايلايت المدمج" else "Export Annotated PDF", FileDialog.SAVE)
        dialog.file = "${document.title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")}_annotated.pdf"
        dialog.isVisible = true
        val dir = dialog.directory ?: return
        val fileName = dialog.file ?: return
        val target = File(dir, if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf")
        scope.launch {
            com.otium.desktop.pdf.DesktopPdfAnnotationExporter.exportAnnotatedCopy(
                sourceFile = File(document.filePath),
                targetFile = target,
                highlights = document.highlights,
                password = com.otium.desktop.pdf.DesktopPdfRenderer.getPassword(document.filePath)
            )
        }
    }

    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val currentInspectorWidth by rememberUpdatedState(inspectorWidthDp)

    Column(modifier = modifier.fillMaxSize()) {
        if (!isFocusMode) {
            ReaderTopBar(
                document = document,
                currentPage = document.lastPage,
                pageColorMode = pageColorMode,
                showInspector = showInspector,
                showSearchBar = showSearchBar,
                isBookmarked = document.lastPage in document.bookmarks,
                viewLayout = viewLayout,
                isSplitView = isSplitView,
                canSplitView = secondaryDoc != null,
                beamRunning = beamRunning,
                strings = strings,
                onBack = onBackToLibrary,
                onPrevPage = { if (document.lastPage > 1) onPageChange(document.lastPage - 1) },
                onNextPage = { if (document.lastPage < document.totalPages) onPageChange(document.lastPage + 1) },
                onToggleInspector = { showInspector = !showInspector },
                onToggleSearch = { onShowSearchBar(!showSearchBar) },
                onToggleBookmark = { onToggleBookmark(document.lastPage) },
                onSelectViewLayout = onSelectViewLayout,
                onSelectPageColor = onSelectPageColor,
                onToggleSplitView = { isSplitView = !isSplitView },
                onOpenBeamDialog = onOpenBeamDialog,
                onOpenJumpDialog = { onShowJumpDialog(true) },
                onOpenPageText = {
                    pageTextTargetDoc = document
                    pageTextTargetPage = document.lastPage
                    showPageTextDialog = true
                },
                onOpenNoteDialog = {
                    noteTargetDocId = document.id
                    noteTargetPage = document.lastPage
                    showNoteDialog = true
                },
                onPrintDocument = onPrintDocument,
                onEnterFocusMode = onToggleFocusMode,
                canJumpBack = jumpHistoryVersion >= 0 && jumpHistory.canGoBack,
                canJumpForward = jumpHistoryVersion >= 0 && jumpHistory.canGoForward,
                onJumpBack = ::jumpBack,
                onJumpForward = ::jumpForward,
                autoCropMargins = autoCropMargins,
                onToggleAutoCrop = onToggleAutoCrop,
                isRtlReading = document.isRtlReading,
                onToggleReadingDirection = onToggleReadingDirection,
                isSelectionModeActive = isSelectionModeActive,
                onToggleSelectionMode = { isSelectionModeActive = !isSelectionModeActive },
                onExportAnnotatedPdf = ::exportAnnotatedPdfDialog,
                hasHighlights = document.highlights.isNotEmpty()
            )
        }

        AnimatedVisibility(visible = showSearchBar && !isFocusMode) {
            PdfSearchBar(filePath = document.filePath, strings = strings, onJumpToPage = ::jumpToPage, onClose = { onShowSearchBar(false) })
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
                    Row(modifier = Modifier.fillMaxHeight()) {
                        PdfInspectorSidebar(
                            filePath = document.filePath,
                            totalPages = document.totalPages,
                            currentPage = document.lastPage,
                            bookmarks = document.bookmarks,
                            notes = document.notes,
                            highlights = document.highlights,
                            sidebarWidth = inspectorWidthDp.dp,
                            strings = strings,
                            onSelectPage = ::jumpToPage,
                            onDeleteNote = onDeleteNote,
                            onDeleteHighlight = onDeleteHighlight,
                            onExportMarkdown = ::exportMarkdownDialog,
                            onPeekPage = { p -> peekPage = p }
                        )
                        Box(
                            modifier = Modifier
                                .width(5.dp)
                                .fillMaxHeight()
                                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                                .pointerInput(layoutDir) {
                                    val sign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f
                                    detectHorizontalDragGestures { change, dragAmount ->
                                        change.consume()
                                        val deltaDp = with(density) { dragAmount.toDp().value }
                                        onInspectorWidthChange((currentInspectorWidth + deltaDp * sign).coerceIn(200f, 440f))
                                    }
                                }
                        )
                    }
                }

                PdfPageCanvas(
                    filePath = document.filePath,
                    totalPages = document.totalPages,
                    currentPage = document.lastPage,
                    zoomScale = zoomScale,
                    zoomFitMode = zoomFitMode,
                    pageColorMode = pageColorMode,
                    viewLayout = viewLayout,
                    highlights = document.highlights,
                    laserPoint = laserPoint,
                    strings = strings,
                    autoCropMargins = autoCropMargins,
                    isRtlReading = document.isRtlReading,
                    isSelectionModeActive = isSelectionModeActive,
                    onVisiblePageChange = onPageChange,
                    onZoomChange = onZoomChange,
                    onFitModeChange = onFitModeChange,
                    onOpenPageText = {
                        pageTextTargetDoc = document
                        pageTextTargetPage = document.lastPage
                        showPageTextDialog = true
                    },
                    onToggleBookmark = { onToggleBookmark(document.lastPage) },
                    onOpenNoteDialog = {
                        noteTargetDocId = document.id
                        noteTargetPage = document.lastPage
                        showNoteDialog = true
                    },
                    onAddHighlights = onAddHighlights,
                    onAddNoteWithText = onAddNote,
                    onPrintDocument = onPrintDocument,
                    onToggleFocusMode = onToggleFocusMode,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )

                if (isSplitView && secondaryDoc != null) {
                    VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    PdfPageCanvas(
                        filePath = secondaryDoc.filePath,
                        totalPages = secondaryDoc.totalPages,
                        currentPage = splitPage,
                        zoomScale = zoomScale,
                        zoomFitMode = ZoomFitMode.FIT_WIDTH,
                        pageColorMode = pageColorMode,
                        viewLayout = DesktopViewLayout.CONTINUOUS,
                        highlights = secondaryDoc.highlights,
                        laserPoint = null,
                        strings = strings,
                        onVisiblePageChange = { page ->
                            splitPage = page
                            onSecondaryPageChange(secondaryDoc.id, page)
                        },
                        onZoomChange = onZoomChange,
                        onFitModeChange = onFitModeChange,
                        onOpenPageText = {
                            pageTextTargetDoc = secondaryDoc
                            pageTextTargetPage = splitPage
                            showPageTextDialog = true
                        },
                        onToggleBookmark = { onSecondaryToggleBookmark(secondaryDoc.id, splitPage) },
                        onOpenNoteDialog = {
                            noteTargetDocId = secondaryDoc.id
                            noteTargetPage = splitPage
                            showNoteDialog = true
                        },
                        onAddHighlights = { hls -> onSecondaryAddHighlights(secondaryDoc.id, hls) },
                        onAddNoteWithText = { page, txt -> onSecondaryAddNote(secondaryDoc.id, page, txt) },
                        onPrintDocument = onPrintDocument,
                        onToggleFocusMode = onToggleFocusMode,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }

            val activePeek = peekPage
            if (activePeek != null && !isFocusMode) {
                PdfPagePeekCard(
                    filePath = document.filePath,
                    peekPage = activePeek,
                    totalPages = document.totalPages,
                    colorFilter = remember(pageColorMode) { pageColorFilterFor(pageColorMode) },
                    strings = strings,
                    onStepPage = { peekPage = it.coerceIn(1, document.totalPages.coerceAtLeast(1)) },
                    onJumpToPeekPage = { target ->
                        peekPage = null
                        jumpToPage(target)
                    },
                    onDismiss = { peekPage = null },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                )
            }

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
                    TextButton(onClick = onToggleFocusMode, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.exitFocusMode, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        if (!isFocusMode) {
            ReaderStatusBar(
                document = document,
                zoomScale = zoomScale,
                zoomFitMode = zoomFitMode,
                strings = strings,
                onJumpDialog = { onShowJumpDialog(true) },
                onZoomIn = { onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) },
                onZoomOut = { onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.5f)) },
                onResetZoom = { onFitModeChange(ZoomFitMode.FIT_WIDTH) },
                onSelectFitMode = onFitModeChange,
                estimatedMinutesLeft = readingMinutesLeft
            )
        }
    }

    if (showJumpDialog) {
        PdfJumpDialog(currentPage = document.lastPage, totalPages = document.totalPages, strings = strings, onDismiss = { onShowJumpDialog(false) }, onJump = { page -> jumpToPage(page); onShowJumpDialog(false) })
    }
    if (showPageTextDialog) {
        PdfPageTextDialog(filePath = pageTextTargetDoc.filePath, pageNumber = pageTextTargetPage, strings = strings, onDismiss = { showPageTextDialog = false })
    }
    if (showNoteDialog) {
        PdfNoteDialog(
            pageNumber = noteTargetPage,
            strings = strings,
            onDismiss = { showNoteDialog = false },
            onSave = { noteText ->
                if (noteTargetDocId == document.id) {
                    onAddNote(noteTargetPage, noteText)
                } else {
                    onSecondaryAddNote(noteTargetDocId, noteTargetPage, noteText)
                }
                showNoteDialog = false
            }
        )
    }
}
