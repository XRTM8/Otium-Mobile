package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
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
    isInkModeActive: Boolean = false,
    inkColorArgb: Long = 0xFFEF4444L,
    inkWidthNorm: Float = 0.004f,
    isInkEraserActive: Boolean = false,
    isTwoPageSpread: Boolean = false,
    cropMargins: Boolean = false,
    contrastLevel: Float = 1.0f,
    isTtsSpeaking: Boolean = false,
    lockHorizontalPan: Boolean,
    isBookmarked: Boolean,
    isSavedToLibrary: Boolean = true,
    onSaveToLibrary: () -> Unit = {},
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    showResumePill: Boolean,
    resumedPage: Int,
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
    onToggleHorizontalDirection: () -> Unit = {},
    onToggleTwoPageSpread: () -> Unit = {},
    onToggleCropMargins: () -> Unit = {},
    onToggleInkMode: () -> Unit = {},
    onSelectInkColor: (Long) -> Unit = {},
    onToggleInkWidth: () -> Unit = {},
    onToggleInkEraser: () -> Unit = {},
    onUndoInkStroke: () -> Unit = {},
    onToggleTts: () -> Unit = {},
    onToggleLockHorizontalPan: () -> Unit = {},
    onToggleBookmark: () -> Unit = {}, onDeleteBookmark: (PdfBookmark) -> Unit = {},
    onShareDocument: () -> Unit = {},
    onExportToDownloads: () -> Unit = {},
    onPrintDocument: () -> Unit = {},
    onShareSelectedText: () -> Unit = {},
    onToggleSelectionMode: () -> Unit, onClose: () -> Unit,
    onCopyText: () -> Unit, onApplyHighlight: (Long) -> Unit, onDeleteHighlight: () -> Unit,
    onOpenNoteDialog: () -> Unit = {}, onDismissNoteDialog: () -> Unit = {}, onSaveHighlightNote: (String) -> Unit = {},
    onDeleteHighlightItem: (PdfHighlight) -> Unit = {}, onClearSelection: () -> Unit,
    onJumpToBeginning: () -> Unit, onDismissResumePill: () -> Unit,
    onSliderValueChange: (Float) -> Unit, onSliderValueChangeFinished: () -> Unit,
    onOpenJumpDialog: () -> Unit, onDismissJumpDialog: () -> Unit, onConfirmJump: (Int) -> Unit
) {
    val hasSelection = selectedSpans.isNotEmpty() || selectedHighlight != null
    val topSafeInsets = WindowInsets.statusBarsIgnoringVisibility
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top))

    Box(modifier = Modifier.fillMaxSize()) {
        PdfTopOverlay(
            visible = showControls,
            title = title,
            currentPage = currentPage,
            pageCount = pageCount,
            barBg = barBg,
            textColor = textColor,
            isBookmarked = isBookmarked,
            isSavedToLibrary = isSavedToLibrary,
            onSaveToLibrary = onSaveToLibrary,
            onToggleBookmark = onToggleBookmark,
            onShareDocument = onShareDocument,
            onOpenToc = onOpenToc,
            onOpenDisplayOptions = onOpenDisplayOptions,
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
            modifier = Modifier.align(Alignment.TopCenter).windowInsetsPadding(topSafeInsets).padding(top = 72.dp)
        )

        PdfSelectionActionBar(
            visible = hasSelection,
            selectedText = selectedHighlight?.text ?: selectedSpans.joinToString(" ") { it.text },
            selectedHighlight = selectedHighlight,
            onCopy = onCopyText,
            onShareText = onShareSelectedText,
            onHighlight = onApplyHighlight,
            onOpenNoteDialog = onOpenNoteDialog,
            onDeleteHighlight = onDeleteHighlight,
            onClear = onClearSelection,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 84.dp)
        )

        PdfResumePill(
            visible = showResumePill && !hasSelection,
            resumedPage = resumedPage,
            totalPages = pageCount,
            onJumpToBeginning = onJumpToBeginning,
            onDismiss = onDismissResumePill,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp)
        )

        PdfInkToolbar(
            visible = isInkModeActive,
            activeColorArgb = inkColorArgb,
            activeWidthNorm = inkWidthNorm,
            isEraserActive = isInkEraserActive,
            onSelectColor = onSelectInkColor,
            onToggleStrokeWidth = onToggleInkWidth,
            onToggleEraser = onToggleInkEraser,
            onUndo = onUndoInkStroke,
            onDone = onToggleInkMode,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 80.dp)
        )

        PdfBottomScrubber(
            visible = showControls && pageCount > 0 && !hasSelection && !isInkModeActive,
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
            onSliderValueChange = onSliderValueChange,
            onSliderValueChangeFinished = onSliderValueChangeFinished,
            onOpenJumpDialog = onOpenJumpDialog,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showJumpDialog) {
            PdfJumpDialog(pageCount = pageCount, initialPage = currentPage, onDismiss = onDismissJumpDialog, onConfirmJump = onConfirmJump)
        }
        if (showNoteDialog) {
            PdfHighlightNoteDialog(initialNote = selectedHighlight?.note ?: "", onDismiss = onDismissNoteDialog, onSave = onSaveHighlightNote)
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
                isTtsSpeaking = isTtsSpeaking,
                lockHorizontalPan = lockHorizontalPan,
                onSelectColorMode = onSelectColorMode,
                onContrastChange = onContrastChange,
                onSelectReadingLayout = onSelectReadingLayout,
                onToggleHorizontalDirection = onToggleHorizontalDirection,
                onToggleTwoPageSpread = onToggleTwoPageSpread,
                onToggleCropMargins = onToggleCropMargins,
                onToggleSelectionMode = onToggleSelectionMode,
                onToggleInkMode = onToggleInkMode,
                onUndoInkStroke = onUndoInkStroke,
                onToggleTts = onToggleTts,
                onToggleLockHorizontalPan = onToggleLockHorizontalPan,
                onOpenSearch = onOpenSearch,
                onOpenThumbnailsGrid = onOpenThumbnailsGrid,
                onOpenReflowMode = onOpenReflowMode,
                onExportToDownloads = onExportToDownloads,
                onPrintDocument = onPrintDocument,
                onShareDocument = onShareDocument,
                onDismiss = onDismissDisplayOptions
            )
        }
    }
}
