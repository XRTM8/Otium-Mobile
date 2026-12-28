package com.otium.desktop.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.focusable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.*
import com.otium.desktop.reader.components.*
import com.otium.shared.core.PageJumpHistory
import com.otium.shared.core.ReadingSessionTracker
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
        ReaderEmptyState(strings, onOpenNewPdf, onBackToLibrary, modifier)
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
    var noteQuoteSnippet by remember(document.id) { mutableStateOf("") }
    var statusNotice by remember(document.id) { mutableStateOf<String?>(null) }
    var hoverTopEdge by remember { mutableStateOf(false) }
    var isSplitView by remember { mutableStateOf(false) }
    var peekPage by remember(document.id) { mutableStateOf<Int?>(null) }
    val secondaryDoc = remember(openDocuments, document.id) { openDocuments.firstOrNull { it.id != document.id } }
    var splitPage by remember(secondaryDoc?.id) { mutableStateOf(secondaryDoc?.lastPage ?: 1) }

    LaunchedEffect(secondaryDoc) { if (secondaryDoc == null && isSplitView) isSplitView = false }
    LaunchedEffect(statusNotice) { if (statusNotice != null) { delay(2400); statusNotice = null } }

    val scope = rememberCoroutineScope()
    val jumpHistory = remember(document.id) { PageJumpHistory() }
    val sessionTracker = remember(document.id) { ReadingSessionTracker(document.totalPages, document.lastPage) }
    var readingMinutesLeft by remember(document.id) { mutableStateOf<Int?>(null) }
    var jumpHistoryVersion by remember(document.id) { mutableIntStateOf(0) }

    LaunchedEffect(document.id, document.lastPage) {
        sessionTracker.onPageVisited(document.lastPage, System.currentTimeMillis())
        readingMinutesLeft = sessionTracker.snapshot(document.lastPage).estimatedMinutesLeft
    }

    fun jumpToPage(target: Int) {
        val clamped = target.coerceIn(1, document.totalPages.coerceAtLeast(1))
        if (clamped != document.lastPage) { jumpHistory.recordJump(document.lastPage, clamped); jumpHistoryVersion++; onPageChange(clamped) }
    }
    fun jumpBack() { jumpHistory.goBack(document.lastPage)?.let { jumpHistoryVersion++; onPageChange(it) } }
    fun jumpForward() { jumpHistory.goForward(document.lastPage)?.let { jumpHistoryVersion++; onPageChange(it) } }
    fun openNote(docId: String, page: Int, quote: String) {
        noteTargetDocId = docId; noteTargetPage = page; noteQuoteSnippet = quote; showNoteDialog = true
    }
    fun deleteHighlightWithNotice(id: String) {
        onDeleteHighlight(id); statusNotice = if (strings.isArabic) "تم حذف التظليل" else "Highlight deleted"
    }
    fun recolorHighlight(id: String, colorHex: String) {
        val recolored = buildRecoloredHighlights(document.highlights, id, colorHex) ?: return
        onDeleteHighlight(id); onAddHighlights(recolored)
        statusNotice = if (strings.isArabic) "تم تحديث لون التظليل" else "Highlight color updated"
    }
    fun exportMarkdown() = scope.launch {
        val ok = exportMarkdownFile(document, strings) ?: return@launch
        statusNotice = if (ok) (if (strings.isArabic) "تم تصدير الملاحظات بصيغة Markdown" else "Notes exported to Markdown")
        else (if (strings.isArabic) "فشل تصدير الملاحظات" else "Failed to export Markdown")
    }
    fun exportAnnotatedPdf() = scope.launch {
        val ok = exportAnnotatedPdfFile(document, strings) ?: return@launch
        statusNotice = if (ok) (if (strings.isArabic) "تم تصدير نسخة PDF مع التظليلات" else "Annotated PDF exported")
        else (if (strings.isArabic) "تعذر تصدير ملف PDF بالتظليلات" else "Failed to export annotated PDF")
    }

    val readerFocusRequester = remember { FocusRequester() }
    LaunchedEffect(showSearchBar, showJumpDialog, showPageTextDialog, showNoteDialog) {
        if (!showSearchBar && !showJumpDialog && !showPageTextDialog && !showNoteDialog) {
            runCatching { readerFocusRequester.requestFocus() }
        }
    }

    Column(
        modifier = modifier.fillMaxSize().focusRequester(readerFocusRequester).focusable().onPreviewKeyEvent { event ->
            if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            when {
                event.isCtrlPressed && (event.key == Key.Zero || event.key == Key.NumPad0) -> {
                    onFitModeChange(ZoomFitMode.FIT_WIDTH); true
                }
                event.key == Key.Escape -> when {
                    showJumpDialog || showPageTextDialog || showNoteDialog -> false
                    showSearchBar -> { onShowSearchBar(false); true }
                    peekPage != null -> { peekPage = null; true }
                    isSelectionModeActive -> { isSelectionModeActive = false; true }
                    else -> false
                }
                else -> false
            }
        }
    ) {
        if (!isFocusMode) {
            ReaderTopBar(
                document = document, currentPage = document.lastPage, pageColorMode = pageColorMode,
                showInspector = showInspector, showSearchBar = showSearchBar,
                isBookmarked = document.lastPage in document.bookmarks, viewLayout = viewLayout,
                isSplitView = isSplitView, canSplitView = secondaryDoc != null, beamRunning = beamRunning,
                strings = strings, onBack = onBackToLibrary,
                onPrevPage = { if (document.lastPage > 1) onPageChange(document.lastPage - 1) },
                onNextPage = { if (document.lastPage < document.totalPages) onPageChange(document.lastPage + 1) },
                onToggleInspector = { showInspector = !showInspector },
                onToggleSearch = { onShowSearchBar(!showSearchBar) },
                onToggleBookmark = { onToggleBookmark(document.lastPage) },
                onSelectViewLayout = onSelectViewLayout, onSelectPageColor = onSelectPageColor,
                onToggleSplitView = { isSplitView = !isSplitView }, onOpenBeamDialog = onOpenBeamDialog,
                onOpenJumpDialog = { onShowJumpDialog(true) },
                onOpenPageText = { pageTextTargetDoc = document; pageTextTargetPage = document.lastPage; showPageTextDialog = true },
                onOpenNoteDialog = { openNote(document.id, document.lastPage, "") },
                onPrintDocument = onPrintDocument, onEnterFocusMode = onToggleFocusMode,
                canJumpBack = jumpHistoryVersion >= 0 && jumpHistory.canGoBack,
                canJumpForward = jumpHistoryVersion >= 0 && jumpHistory.canGoForward,
                onJumpBack = ::jumpBack, onJumpForward = ::jumpForward, autoCropMargins = autoCropMargins,
                onToggleAutoCrop = {
                    onToggleAutoCrop()
                    statusNotice = if (!autoCropMargins) (if (strings.isArabic) "تم تفعيل قص الهوامش" else "Auto-crop enabled")
                    else (if (strings.isArabic) "تم إيقاف قص الهوامش" else "Auto-crop disabled")
                },
                isRtlReading = document.isRtlReading,
                onToggleReadingDirection = {
                    onToggleReadingDirection()
                    statusNotice = if (!document.isRtlReading) (if (strings.isArabic) "اتجاه القراءة: يمين إلى يسار" else "Reading direction: RTL")
                    else (if (strings.isArabic) "اتجاه القراءة: يسار إلى يمين" else "Reading direction: LTR")
                },
                isSelectionModeActive = isSelectionModeActive,
                onToggleSelectionMode = { isSelectionModeActive = !isSelectionModeActive },
                onExportAnnotatedPdf = { exportAnnotatedPdf() }, hasHighlights = document.highlights.isNotEmpty()
            )
        }
        AnimatedVisibility(visible = showSearchBar && !isFocusMode) {
            PdfSearchBar(filePath = document.filePath, strings = strings, onJumpToPage = ::jumpToPage, onClose = { onShowSearchBar(false) })
        }
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().onPointerEvent(PointerEventType.Move) { event ->
                if (isFocusMode) hoverTopEdge = (event.changes.firstOrNull()?.position?.y ?: 999f) < 80f
            }
        ) {
            ReaderContentRow(
                document = document, secondaryDoc = secondaryDoc, splitPage = splitPage,
                isSplitView = isSplitView, showInspector = showInspector, isFocusMode = isFocusMode,
                inspectorWidthDp = inspectorWidthDp, zoomScale = zoomScale, zoomFitMode = zoomFitMode,
                pageColorMode = pageColorMode, viewLayout = viewLayout, laserPoint = laserPoint,
                autoCropMargins = autoCropMargins, isSelectionModeActive = isSelectionModeActive, strings = strings,
                onInspectorWidthChange = onInspectorWidthChange, onJumpToPage = ::jumpToPage,
                onVisiblePageChange = onPageChange, onZoomChange = onZoomChange, onFitModeChange = onFitModeChange,
                onToggleBookmark = onToggleBookmark,
                onOpenPageText = { doc, page -> pageTextTargetDoc = doc; pageTextTargetPage = page; showPageTextDialog = true },
                onOpenNoteDialog = ::openNote,
                onAddHighlights = { hls -> onAddHighlights(hls); if (hls.isNotEmpty()) statusNotice = if (strings.isArabic) "تم حفظ التظليل" else "Highlight saved" },
                onAddNote = onAddNote, onDeleteNote = onDeleteNote, onDeleteHighlight = ::deleteHighlightWithNotice,
                onUpdateHighlightColor = ::recolorHighlight, onExportMarkdown = { exportMarkdown() },
                onPeekPage = { peekPage = it }, onPrintDocument = onPrintDocument, onToggleFocusMode = onToggleFocusMode,
                onSecondaryPageChange = { id, page -> splitPage = page; onSecondaryPageChange(id, page) },
                onSecondaryToggleBookmark = onSecondaryToggleBookmark, onSecondaryAddNote = onSecondaryAddNote,
                onSecondaryAddHighlights = onSecondaryAddHighlights
            )
            peekPage?.takeIf { !isFocusMode }?.let { activePeek ->
                PdfPagePeekCard(
                    filePath = document.filePath, peekPage = activePeek, totalPages = document.totalPages,
                    colorFilter = remember(pageColorMode) { pageColorFilterFor(pageColorMode) }, strings = strings,
                    onStepPage = { peekPage = it.coerceIn(1, document.totalPages.coerceAtLeast(1)) },
                    onJumpToPeekPage = { target -> peekPage = null; jumpToPage(target) }, onDismiss = { peekPage = null },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                )
            }
            ReaderFocusExitPill(visible = isFocusMode && hoverTopEdge, strings = strings, onExitFocusMode = onToggleFocusMode)
            ReaderStatusToastPill(notice = statusNotice)
        }
        if (!isFocusMode) {
            ReaderStatusBar(
                document = document, zoomScale = zoomScale, zoomFitMode = zoomFitMode, strings = strings,
                onJumpDialog = { onShowJumpDialog(true) },
                onZoomIn = { onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) },
                onZoomOut = { onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.5f)) },
                onResetZoom = { onFitModeChange(ZoomFitMode.FIT_WIDTH) },
                onSelectFitMode = onFitModeChange, estimatedMinutesLeft = readingMinutesLeft
            )
        }
    }
    ReaderDialogsHost(
        document = document, showJumpDialog = showJumpDialog, showPageTextDialog = showPageTextDialog,
        pageTextTargetDoc = pageTextTargetDoc, pageTextTargetPage = pageTextTargetPage,
        showNoteDialog = showNoteDialog, noteTargetPage = noteTargetPage, noteQuoteSnippet = noteQuoteSnippet,
        strings = strings, onDismissJump = { onShowJumpDialog(false) },
        onJump = { page -> jumpToPage(page); onShowJumpDialog(false) },
        onDismissPageText = { showPageTextDialog = false },
        onDismissNote = { showNoteDialog = false; noteQuoteSnippet = "" },
        onSaveNote = { noteText ->
            if (noteTargetDocId == document.id) onAddNote(noteTargetPage, noteText) else onSecondaryAddNote(noteTargetDocId, noteTargetPage, noteText)
            statusNotice = if (strings.isArabic) "تم حفظ الملاحظة" else "Note saved"
            showNoteDialog = false; noteQuoteSnippet = ""
        }
    )
}
