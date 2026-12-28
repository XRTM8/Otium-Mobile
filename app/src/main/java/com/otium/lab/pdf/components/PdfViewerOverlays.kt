package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.text.PdfTextExtractor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PdfViewerOverlays(
    showControls: Boolean,
    title: String,
    currentPage: Int,
    pageCount: Int,
    barBg: Color,
    textColor: Color,
    readingLayout: ReadingLayout,
    isHorizontalRtl: Boolean,
    pageColorMode: PageColorMode,
    isSelectionModeActive: Boolean,
    activeHighlightStyle: HighlightStyle = HighlightStyle.HIGHLIGHT,
    isInkModeActive: Boolean = false,
    inkColorArgb: Long = 0xFFEF4444L,
    inkWidthNorm: Float = 0.003f,
    isInkEraserActive: Boolean = false,
    canUndoInk: Boolean = false,
    canRedoInk: Boolean = false,
    isTwoPageSpread: Boolean = false,
    cropMargins: Boolean = false,
    contrastLevel: Float = 1.0f,
    brightnessOverride: Float? = null,
    keepScreenOn: Boolean = false,
    isOrientationLocked: Boolean = false,
    ttsActive: Boolean = false,
    isTtsSpeaking: Boolean = false,
    ttsSpeechRate: Float = 1.0f,
    lockHorizontalPan: Boolean,
    isBookmarked: Boolean,
    isSavedToLibrary: Boolean = true,
    onSaveToLibrary: () -> Unit = {},
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    showResumePill: Boolean,
    resumedPage: Int,
    previousJumpPage: Int? = null,
    sliderValue: Float,
    isDraggingSlider: Boolean,
    showJumpDialog: Boolean,
    showNoteDialog: Boolean,
    showDisplaySheet: Boolean = false,
    showThumbnailsGrid: Boolean = false,
    showReflowDialog: Boolean = false,
    effectiveUri: Uri? = null,
    textExtractor: PdfTextExtractor? = null,
    renderer: NativePdfRenderer? = null,
    showSearch: Boolean = false,
    searchQuery: String = "",
    searchMatchCount: Int = 0,
    searchReachedCap: Boolean = false,
    currentSearchMatchIndex: Int = 0,
    isSearching: Boolean = false,
    showTocDialog: Boolean = false,
    outline: List<PdfOutlineItem> = emptyList(),
    allHighlights: List<PdfHighlight> = emptyList(),
    allBookmarks: List<PdfBookmark> = emptyList(),
    onOpenSearch: () -> Unit = {}, onCloseSearch: () -> Unit = {}, onQueryChange: (String) -> Unit = {},
    onNextSearchMatch: () -> Unit = {}, onPrevSearchMatch: () -> Unit = {},
    onOpenToc: () -> Unit = {}, onDismissToc: () -> Unit = {}, onSelectTocPage: (Int) -> Unit = {},
    onOpenThumbnailsGrid: () -> Unit = {}, onDismissThumbnailsGrid: () -> Unit = {},
    onOpenReflowMode: () -> Unit = {}, onDismissReflowMode: () -> Unit = {},
    onOpenDisplayOptions: () -> Unit = {}, onDismissDisplayOptions: () -> Unit = {},
    onSelectReadingLayout: (ReadingLayout) -> Unit = {}, onSelectColorMode: (PageColorMode) -> Unit = {},
    onContrastChange: (Float) -> Unit = {},
    onBrightnessChange: (Float?) -> Unit = {},
    onToggleKeepScreenOn: () -> Unit = {},
    onToggleOrientationLock: () -> Unit = {},
    onToggleHorizontalDirection: () -> Unit = {},
    onToggleTwoPageSpread: () -> Unit = {},
    onToggleCropMargins: () -> Unit = {},
    onRotateCurrentPage: () -> Unit = {},
    onToggleInkMode: () -> Unit = {},
    onSelectInkColor: (Long) -> Unit = {},
    onToggleInkWidth: () -> Unit = {},
    onToggleInkEraser: () -> Unit = {},
    onUndoInkStroke: () -> Unit = {},
    onRedoInkStroke: () -> Unit = {},
    onClearPageInk: () -> Unit = {},
    onToggleTts: () -> Unit = {},
    onToggleTtsPlayPause: () -> Unit = {},
    onCycleTtsSpeed: () -> Unit = {},
    onStopTts: () -> Unit = {},
    onToggleLockHorizontalPan: () -> Unit = {},
    onToggleBookmark: () -> Unit = {}, onDeleteBookmark: (PdfBookmark) -> Unit = {},
    onShareDocument: () -> Unit = {},
    onExportToDownloads: () -> Unit = {},
    onSendToPc: () -> Unit = {},
    onPrintDocument: () -> Unit = {},
    onOpenInLibrary: (() -> Unit)? = null,
    onOverlayInteraction: () -> Unit = {},
    onShareSelectedText: () -> Unit = {},
    onToggleSelectionMode: () -> Unit, onClose: () -> Unit,
    onCycleHighlightStyle: () -> Unit = {},
    onCopyText: () -> Unit, onApplyHighlight: (Long) -> Unit, onDeleteHighlight: () -> Unit,
    onOpenNoteDialog: () -> Unit = {}, onDismissNoteDialog: () -> Unit = {}, onSaveHighlightNote: (String) -> Unit = {},
    onDeleteHighlightItem: (PdfHighlight) -> Unit = {}, onClearSelection: () -> Unit,
    onJumpToBeginning: () -> Unit, onDismissResumePill: () -> Unit,
    onJumpBackToPrevious: () -> Unit = {}, onDismissJumpBack: () -> Unit = {},
    onSliderValueChange: (Float) -> Unit, onSliderValueChangeFinished: () -> Unit,
    onOpenJumpDialog: () -> Unit, onDismissJumpDialog: () -> Unit, onConfirmJump: (Int) -> Unit
) {
    val hasSelection = selectedSpans.isNotEmpty() || selectedHighlight != null
    val scrubberVisible = showControls && pageCount > 0 && !hasSelection && !isInkModeActive
    val floatingBottomPadding by animateDpAsState(
        targetValue = if (scrubberVisible) 82.dp else 16.dp,
        animationSpec = tween(180),
        label = "floating_bottom_padding"
    )
    val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))

    Box(modifier = Modifier.fillMaxSize()) {
        PdfTopOverlay(
            visible = showControls && !showSearch,
            title = title,
            currentPage = currentPage,
            pageCount = pageCount,
            barBg = barBg,
            textColor = textColor,
            isBookmarked = isBookmarked,
            isSavedToLibrary = isSavedToLibrary,
            isOrientationLocked = isOrientationLocked,
            onSaveToLibrary = onSaveToLibrary,
            onOpenSearch = onOpenSearch,
            onToggleBookmark = onToggleBookmark,
            onOpenToc = onOpenToc,
            onOpenDisplayOptions = onOpenDisplayOptions,
            onToggleScreenOrientation = onToggleOrientationLock,
            onInteraction = onOverlayInteraction,
            onClose = onClose,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        PdfSearchBar(
            visible = showSearch,
            query = searchQuery,
            matchCount = searchMatchCount,
            currentMatchIndex = currentSearchMatchIndex,
            isSearching = isSearching,
            reachedCap = searchReachedCap,
            barBg = barBg,
            textColor = textColor,
            onQueryChange = onQueryChange,
            onNextMatch = onNextSearchMatch,
            onPrevMatch = onPrevSearchMatch,
            onClose = onCloseSearch,
            modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(topSafeInsets)
        )

        PdfHighlightBanner(
            visible = isSelectionModeActive && !hasSelection,
            onCancel = onToggleSelectionMode,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(topSafeInsets)
                .padding(top = if (showControls || showSearch) 72.dp else 12.dp)
        )

        PdfSelectionActionBar(
            visible = hasSelection,
            selectedText = selectedHighlight?.text ?: selectedSpans.joinToString(" ") { it.text },
            selectedHighlight = selectedHighlight,
            activeStyle = activeHighlightStyle,
            onCycleStyle = onCycleHighlightStyle,
            onCopy = onCopyText,
            onShareText = onShareSelectedText,
            onHighlight = onApplyHighlight,
            onOpenNoteDialog = onOpenNoteDialog,
            onDeleteHighlight = onDeleteHighlight,
            onClear = onClearSelection,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = floatingBottomPadding)
        )

        PdfResumePill(
            visible = showResumePill && !hasSelection && !isInkModeActive && !ttsActive,
            resumedPage = resumedPage,
            totalPages = pageCount,
            onJumpToBeginning = onJumpToBeginning,
            onDismiss = onDismissResumePill,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = floatingBottomPadding)
        )

        PdfJumpBackPill(
            visible = previousJumpPage != null && !showResumePill && !hasSelection && !isInkModeActive && !ttsActive,
            previousPage = previousJumpPage ?: 1,
            onJumpBack = onJumpBackToPrevious,
            onDismiss = onDismissJumpBack,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = floatingBottomPadding)
        )

        PdfInkToolbar(
            visible = isInkModeActive,
            activeColorArgb = inkColorArgb,
            activeWidthNorm = inkWidthNorm,
            isEraserActive = isInkEraserActive,
            canUndo = canUndoInk,
            canRedo = canRedoInk,
            onSelectColor = onSelectInkColor,
            onToggleStrokeWidth = onToggleInkWidth,
            onToggleEraser = onToggleInkEraser,
            onUndo = onUndoInkStroke,
            onRedo = onRedoInkStroke,
            onClearPage = onClearPageInk,
            onDone = onToggleInkMode,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = floatingBottomPadding)
        )

        PdfTtsMiniPlayer(
            visible = ttsActive && !hasSelection && !isInkModeActive,
            isSpeaking = isTtsSpeaking,
            speechRate = ttsSpeechRate,
            currentPage = currentPage,
            pageCount = pageCount,
            onTogglePlayPause = onToggleTtsPlayPause,
            onCycleSpeed = onCycleTtsSpeed,
            onStop = onStopTts,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = floatingBottomPadding)
        )

        PdfBottomScrubber(
            visible = scrubberVisible,
            currentPage = currentPage,
            pageCount = pageCount,
            sliderValue = sliderValue,
            isDraggingSlider = isDraggingSlider,
            barBg = barBg,
            textColor = textColor,
            outline = outline,
            renderer = renderer,
            isSelectionModeActive = isSelectionModeActive,
            onToggleSelectionMode = onToggleSelectionMode,
            onSliderValueChange = { onOverlayInteraction(); onSliderValueChange(it) },
            onSliderValueChangeFinished = { onOverlayInteraction(); onSliderValueChangeFinished() },
            onOpenJumpDialog = { onOverlayInteraction(); onOpenJumpDialog() },
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showJumpDialog) {
            PdfJumpDialog(pageCount = pageCount, initialPage = currentPage, onDismiss = onDismissJumpDialog, onConfirmJump = onConfirmJump)
        }
        if (showNoteDialog) {
            PdfHighlightNoteDialog(
                initialNote = selectedHighlight?.note ?: "",
                quotedText = selectedHighlight?.text ?: selectedSpans.joinToString(" ") { it.text },
                onDismiss = onDismissNoteDialog,
                onSave = onSaveHighlightNote
            )
        }
        if (showTocDialog) {
            PdfTableOfContentsDialog(
                outline = outline, currentPage = currentPage, highlights = allHighlights, bookmarks = allBookmarks,
                documentTitle = title, onDeleteHighlight = onDeleteHighlightItem, onDeleteBookmark = onDeleteBookmark,
                onOpenSearch = onOpenSearch, onSelectPage = onSelectTocPage, onDismiss = onDismissToc
            )
        }
        if (showThumbnailsGrid && renderer != null) {
            PdfThumbnailsGridDialog(
                renderer = renderer,
                currentPage = currentPage,
                onSelectPage = onSelectTocPage,
                onDismiss = onDismissThumbnailsGrid
            )
        }
        if (showReflowDialog && effectiveUri != null && textExtractor != null) {
            PdfReflowReaderDialog(
                uri = effectiveUri,
                currentPage = currentPage,
                pageCount = pageCount,
                pageColorMode = pageColorMode,
                textExtractor = textExtractor,
                onSelectPage = onSelectTocPage,
                onDismiss = onDismissReflowMode
            )
        }
        if (showDisplaySheet) {
            PdfDisplayOptionsSheet(
                pageColorMode = pageColorMode, readingLayout = readingLayout, isHorizontalRtl = isHorizontalRtl,
                isSelectionModeActive = isSelectionModeActive,
                isInkModeActive = isInkModeActive,
                isTwoPageSpread = isTwoPageSpread,
                cropMargins = cropMargins,
                contrastLevel = contrastLevel,
                brightnessOverride = brightnessOverride,
                keepScreenOn = keepScreenOn,
                isOrientationLocked = isOrientationLocked,
                isTtsSpeaking = ttsActive,
                lockHorizontalPan = lockHorizontalPan,
                onSelectColorMode = onSelectColorMode,
                onContrastChange = onContrastChange,
                onBrightnessChange = onBrightnessChange,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onToggleOrientationLock = onToggleOrientationLock,
                onSelectReadingLayout = onSelectReadingLayout,
                onToggleHorizontalDirection = onToggleHorizontalDirection,
                onToggleTwoPageSpread = onToggleTwoPageSpread,
                onToggleCropMargins = onToggleCropMargins,
                onRotateCurrentPage = onRotateCurrentPage,
                onToggleSelectionMode = onToggleSelectionMode,
                onToggleInkMode = onToggleInkMode,
                onToggleTts = onToggleTts,
                onToggleLockHorizontalPan = onToggleLockHorizontalPan,
                onOpenSearch = onOpenSearch,
                onOpenThumbnailsGrid = onOpenThumbnailsGrid,
                onOpenReflowMode = onOpenReflowMode,
                onExportToDownloads = onExportToDownloads,
                onSendToPc = onSendToPc,
                onPrintDocument = onPrintDocument,
                onShareDocument = onShareDocument,
                onOpenInLibrary = onOpenInLibrary,
                onDismiss = onDismissDisplayOptions
            )
        }
    }
}
