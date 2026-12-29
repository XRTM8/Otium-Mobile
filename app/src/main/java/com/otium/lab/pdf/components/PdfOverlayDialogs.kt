package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.runtime.Composable
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.text.PdfTextExtractor

@Composable
internal fun PdfOverlayDialogs(
    title: String,
    currentPage: Int,
    pageCount: Int,
    readingLayout: ReadingLayout,
    isHorizontalRtl: Boolean,
    pageColorMode: PageColorMode,
    isSelectionModeActive: Boolean,
    isInkModeActive: Boolean,
    isTwoPageSpread: Boolean,
    cropMargins: Boolean,
    contrastLevel: Float,
    brightnessOverride: Float?,
    keepScreenOn: Boolean,
    isOrientationLocked: Boolean,
    ttsActive: Boolean,
    lockHorizontalPan: Boolean,
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    showJumpDialog: Boolean,
    showNoteDialog: Boolean,
    showDisplaySheet: Boolean,
    showThumbnailsGrid: Boolean,
    showReflowDialog: Boolean,
    showTocDialog: Boolean,
    effectiveUri: Uri?,
    textExtractor: PdfTextExtractor?,
    renderer: NativePdfRenderer?,
    outline: List<PdfOutlineItem>,
    allHighlights: List<PdfHighlight>,
    allBookmarks: List<PdfBookmark>,
    onOpenSearch: () -> Unit,
    onDismissToc: () -> Unit,
    onSelectTocPage: (Int) -> Unit,
    onOpenThumbnailsGrid: () -> Unit,
    onDismissThumbnailsGrid: () -> Unit,
    onOpenReflowMode: () -> Unit,
    onDismissReflowMode: () -> Unit,
    onDismissDisplayOptions: () -> Unit,
    onSelectReadingLayout: (ReadingLayout) -> Unit,
    onSelectColorMode: (PageColorMode) -> Unit,
    onContrastChange: (Float) -> Unit,
    onBrightnessChange: (Float?) -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onToggleHorizontalDirection: () -> Unit,
    onToggleTwoPageSpread: () -> Unit,
    onToggleCropMargins: () -> Unit,
    onRotateCurrentPage: () -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleInkMode: () -> Unit,
    onToggleTts: () -> Unit,
    onToggleLockHorizontalPan: () -> Unit,
    onDeleteBookmark: (PdfBookmark) -> Unit,
    onDeleteHighlightItem: (PdfHighlight) -> Unit,
    onExportToDownloads: () -> Unit,
    onSendToPc: () -> Unit,
    onPrintDocument: () -> Unit,
    onShareDocument: () -> Unit,
    onOpenInLibrary: (() -> Unit)?,
    onDismissNoteDialog: () -> Unit,
    onSaveHighlightNote: (String) -> Unit,
    onDismissJumpDialog: () -> Unit,
    onConfirmJump: (Int) -> Unit
) {
    if (showJumpDialog) {
        PdfJumpDialog(pageCount = pageCount, initialPage = currentPage, onDismiss = onDismissJumpDialog, onConfirmJump = onConfirmJump)
    }
    if (showNoteDialog) {
        PdfHighlightNoteDialog(
            initialNote = selectedHighlight?.note ?: "",
            quotedText = selectedHighlight?.text ?: selectedSpans.joinToString(" ") { it.text },
            accentColorArgb = selectedHighlight?.colorArgb ?: HighlightPalette.first(),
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
        PdfThumbnailsGridDialog(renderer = renderer, currentPage = currentPage, onSelectPage = onSelectTocPage, onDismiss = onDismissThumbnailsGrid)
    }
    if (showReflowDialog && effectiveUri != null && textExtractor != null) {
        PdfReflowReaderDialog(
            uri = effectiveUri, currentPage = currentPage, pageCount = pageCount, pageColorMode = pageColorMode,
            textExtractor = textExtractor, onSelectPage = onSelectTocPage, onDismiss = onDismissReflowMode
        )
    }
    if (showDisplaySheet) {
        PdfDisplayOptionsSheet(
            pageColorMode = pageColorMode, readingLayout = readingLayout, isHorizontalRtl = isHorizontalRtl,
            isSelectionModeActive = isSelectionModeActive, isInkModeActive = isInkModeActive, isTwoPageSpread = isTwoPageSpread,
            cropMargins = cropMargins, contrastLevel = contrastLevel, brightnessOverride = brightnessOverride,
            keepScreenOn = keepScreenOn, isOrientationLocked = isOrientationLocked, isTtsSpeaking = ttsActive,
            lockHorizontalPan = lockHorizontalPan, onSelectColorMode = onSelectColorMode, onContrastChange = onContrastChange,
            onBrightnessChange = onBrightnessChange, onToggleKeepScreenOn = onToggleKeepScreenOn,
            onToggleOrientationLock = onToggleOrientationLock, onSelectReadingLayout = onSelectReadingLayout,
            onToggleHorizontalDirection = onToggleHorizontalDirection, onToggleTwoPageSpread = onToggleTwoPageSpread,
            onToggleCropMargins = onToggleCropMargins, onRotateCurrentPage = onRotateCurrentPage,
            onToggleSelectionMode = onToggleSelectionMode, onToggleInkMode = onToggleInkMode, onToggleTts = onToggleTts,
            onToggleLockHorizontalPan = onToggleLockHorizontalPan, onOpenSearch = onOpenSearch,
            onOpenThumbnailsGrid = onOpenThumbnailsGrid, onOpenReflowMode = onOpenReflowMode,
            onExportToDownloads = onExportToDownloads, onSendToPc = onSendToPc, onPrintDocument = onPrintDocument,
            onShareDocument = onShareDocument, onOpenInLibrary = onOpenInLibrary, onDismiss = onDismissDisplayOptions
        )
    }
}
