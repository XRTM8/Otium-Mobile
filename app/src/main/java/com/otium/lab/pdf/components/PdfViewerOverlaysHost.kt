package com.otium.lab.pdf.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import com.otium.lab.R
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.model.PdfViewerState
import com.otium.lab.pdf.util.DocumentPrintHelper
import com.otium.lab.pdf.util.PdfTtsController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun PdfViewerOverlaysHost(
    state: PdfViewerState,
    scope: CoroutineScope,
    title: String,
    currentPage: Int,
    isBookmarked: Boolean,
    effectiveKeepScreenOn: Boolean,
    ttsController: PdfTtsController,
    onPendingLayoutRestore: (Int) -> Unit,
    onScrollTo: (Int, Boolean) -> Unit,
    onMarkSavedToLibrary: (Uri, String) -> Unit,
    onShowBeamSendDialog: () -> Unit,
    onOpenInLibrary: (() -> Unit)?,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val mode = state.pageColorMode
    PdfViewerOverlays(
        showControls = state.showControls,
        title = title,
        currentPage = currentPage,
        pageCount = state.renderer.pageCount,
        barBg = mode.barBg,
        textColor = mode.textColor,
        readingLayout = state.readingLayout,
        isHorizontalRtl = state.isHorizontalRtl,
        pageColorMode = state.pageColorMode,
        isSelectionModeActive = state.isSelectionModeActive,
        activeHighlightStyle = state.activeHighlightStyle,
        isInkModeActive = state.isInkModeActive,
        inkColorArgb = state.inkColorArgb,
        inkWidthNorm = state.inkWidthNorm,
        isInkEraserActive = state.isInkEraserActive,
        canUndoInk = state.canUndoInk,
        canRedoInk = state.canRedoInk,
        isTwoPageSpread = state.isTwoPageSpread,
        cropMargins = state.cropMargins,
        contrastLevel = state.contrastLevel,
        brightnessOverride = state.brightnessOverride,
        keepScreenOn = effectiveKeepScreenOn,
        isOrientationLocked = state.isManualLandscape,
        ttsActive = ttsController.isActive,
        isTtsSpeaking = ttsController.isSpeaking,
        ttsSpeechRate = ttsController.speechRate,
        lockHorizontalPan = state.lockHorizontalPan,
        isBookmarked = isBookmarked,
        isSavedToLibrary = state.isSavedToLibrary,
        onSaveToLibrary = {
            scope.launch {
                val (finalUri, resolvedTitle) = withContext(Dispatchers.IO) {
                    state.documentStore.importExternalAndSave(state.activeUri, title)
                }
                state.activeUri = finalUri
                state.isSavedToLibrary = true
                onMarkSavedToLibrary(finalUri, resolvedTitle)
                Toast.makeText(context, context.getString(R.string.saved_to_library_toast), Toast.LENGTH_SHORT).show()
            }
        },
        selectedSpans = state.selectedSpans,
        selectedHighlight = state.selectedHighlight,
        showResumePill = state.showResumePill,
        resumedPage = state.savedPage,
        previousJumpPage = state.previousJumpPage,
        sliderValue = state.sliderValue,
        isDraggingSlider = state.isDraggingSlider,
        showJumpDialog = state.showJumpDialog,
        showNoteDialog = state.showNoteDialog,
        showDisplaySheet = state.showDisplaySheet,
        showThumbnailsGrid = state.showThumbnailsGrid,
        showReflowDialog = state.showReflowDialog,
        effectiveUri = state.effectiveUri,
        textExtractor = state.textExtractor,
        renderer = state.renderer,
        showSearch = state.showSearch,
        searchQuery = state.searchQuery,
        searchMatchCount = state.searchMatches.size,
        searchReachedCap = state.searchReachedCap,
        currentSearchMatchIndex = state.currentMatchIndex,
        isSearching = state.isSearching,
        showTocDialog = state.showTocDialog,
        outline = state.outline,
        allHighlights = state.allHighlights,
        allBookmarks = state.allBookmarks,
        onOpenSearch = { state.showSearch = true },
        onCloseSearch = { state.closeSearch() },
        onQueryChange = { q -> state.updateSearchQuery(scope, q) { onScrollTo(it, false) } },
        onNextSearchMatch = {
            if (state.searchMatches.isNotEmpty()) {
                state.currentMatchIndex = (state.currentMatchIndex + 1) % state.searchMatches.size
                onScrollTo(state.searchMatches[state.currentMatchIndex].pageIndex, false)
            }
        },
        onPrevSearchMatch = {
            if (state.searchMatches.isNotEmpty()) {
                state.currentMatchIndex = if (state.currentMatchIndex > 0) state.currentMatchIndex - 1 else state.searchMatches.size - 1
                onScrollTo(state.searchMatches[state.currentMatchIndex].pageIndex, false)
            }
        },
        onOpenToc = { state.showTocDialog = true },
        onDismissToc = { state.showTocDialog = false },
        onSelectTocPage = { p -> onScrollTo(p, true) },
        onOpenThumbnailsGrid = { state.showThumbnailsGrid = true },
        onDismissThumbnailsGrid = { state.showThumbnailsGrid = false },
        onOpenReflowMode = { state.showReflowDialog = true },
        onDismissReflowMode = { state.showReflowDialog = false },
        onOpenDisplayOptions = { state.showDisplaySheet = true },
        onDismissDisplayOptions = { state.showDisplaySheet = false },
        onSelectReadingLayout = { newLayout ->
            if (state.readingLayout != newLayout) {
                onPendingLayoutRestore(currentPage)
                state.readingLayout = newLayout
                state.targetScale = 1f; state.offsetX = 0f; state.offsetY = 0f
                if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                    state.documentStore.updateDocumentPreferences(state.activeUri, readingLayout = newLayout.name)
                }
            }
        },
        onSelectColorMode = { modeChoice ->
            state.pageColorMode = modeChoice
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, colorMode = modeChoice.name)
            }
        },
        onContrastChange = { newContrast ->
            state.contrastLevel = newContrast.coerceIn(1.0f, 1.8f)
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, contrastLevel = state.contrastLevel)
            }
        },
        onBrightnessChange = { state.brightnessOverride = it },
        onToggleKeepScreenOn = { state.keepScreenOnOverride = !effectiveKeepScreenOn },
        onToggleOrientationLock = { state.isManualLandscape = !state.isManualLandscape },
        onToggleHorizontalDirection = {
            val nextRtl = !state.isHorizontalRtl
            state.isHorizontalRtl = nextRtl
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, horizontalRtl = nextRtl)
            }
        },
        onToggleTwoPageSpread = {
            onPendingLayoutRestore(currentPage)
            val nextSpread = !state.isTwoPageSpread
            state.isTwoPageSpread = nextSpread
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, twoPageSpread = nextSpread)
            }
        },
        onToggleCropMargins = {
            val next = !state.cropMargins
            state.cropMargins = next
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, cropMargins = next)
            }
        },
        onRotateCurrentPage = { state.rotatePage90(currentPage - 1) },
        onToggleInkMode = {
            state.isInkModeActive = !state.isInkModeActive
            if (state.isInkModeActive) { state.isSelectionModeActive = false; state.clearSelection() }
        },
        onSelectInkColor = { state.inkColorArgb = it; state.isInkEraserActive = false },
        onToggleInkWidth = { state.inkWidthNorm = if (state.inkWidthNorm >= 0.006f) 0.003f else 0.007f },
        onToggleInkEraser = { state.isInkEraserActive = !state.isInkEraserActive },
        onUndoInkStroke = { state.undoLastInkStroke(scope, currentPage - 1) },
        onRedoInkStroke = { state.redoLastInkStroke(scope) },
        onClearPageInk = { state.clearPageInk(scope, currentPage - 1) },
        onToggleTts = {
            if (ttsController.isActive) ttsController.stop() else scope.launch {
                val pageText = state.textExtractor.extractPageText(state.effectiveUri, currentPage - 1)
                if (pageText.isBlank()) Toast.makeText(context, context.getString(R.string.tts_no_text), Toast.LENGTH_SHORT).show()
                else ttsController.speak(pageText)
            }
        },
        onToggleTtsPlayPause = { if (ttsController.isSpeaking) ttsController.pause() else ttsController.resume() },
        onCycleTtsSpeed = { ttsController.cycleSpeed() },
        onStopTts = { ttsController.stop() },
        onToggleLockHorizontalPan = {
            val next = !state.lockHorizontalPan
            state.lockHorizontalPan = next
            if (next) state.offsetX = 0f
            if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) {
                state.documentStore.updateDocumentPreferences(state.activeUri, lockHorizontalPan = next)
            }
        },
        onToggleBookmark = { state.toggleBookmark(scope, currentPage - 1) },
        onDeleteBookmark = { state.deleteBookmark(scope, it) },
        onShareDocument = { state.shareDocument(scope) },
        onExportToDownloads = {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { DocumentExporter.exportToDownloads(context, state.effectiveUri, title) }
                Toast.makeText(context, context.getString(if (ok) R.string.export_success else R.string.export_failed), Toast.LENGTH_SHORT).show()
            }
        },
        onSendToPc = onShowBeamSendDialog,
        onPrintDocument = {
            if (!DocumentPrintHelper.printPdf(context, state.effectiveUri, title, state.activeUri)) {
                Toast.makeText(context, context.getString(R.string.print_failed), Toast.LENGTH_SHORT).show()
            }
        },
        onOpenInLibrary = onOpenInLibrary,
        onOverlayInteraction = { state.lastOverlayInteractionMs = System.currentTimeMillis() },
        onShareSelectedText = {
            val text = state.selectedHighlight?.text ?: state.selectedSpans.joinToString(" ") { it.text }
            if (text.isNotBlank()) DocumentExporter.shareText(context, title, text)
        },
        onToggleSelectionMode = {
            state.isSelectionModeActive = !state.isSelectionModeActive
            if (!state.isSelectionModeActive) state.clearSelection()
            else Toast.makeText(context, context.getString(R.string.highlight_mode_enabled_toast), Toast.LENGTH_SHORT).show()
        },
        onClose = onClose,
        onCycleHighlightStyle = { state.cycleHighlightStyle(scope) },
        onCopyText = {
            val text = state.selectedHighlight?.text ?: state.selectedSpans.joinToString(" ") { it.text }
            (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Otium PDF", text))
            Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
            state.clearSelection(); state.isSelectionModeActive = false
        },
        onApplyHighlight = { state.applyHighlight(scope, it) },
        onOpenNoteDialog = { state.showNoteDialog = true },
        onDismissNoteDialog = { state.showNoteDialog = false },
        onSaveHighlightNote = { note -> state.showNoteDialog = false; state.applyHighlight(scope, state.selectedHighlight?.colorArgb ?: HighlightPalette.first(), note) },
        onDeleteHighlight = { state.deleteHighlight(scope, state.selectedHighlight) },
        onDeleteHighlightItem = { state.deleteHighlight(scope, it) },
        onClearSelection = { state.clearSelection(); state.isSelectionModeActive = false },
        onJumpToBeginning = { onScrollTo(0, false); state.showResumePill = false },
        onDismissResumePill = { state.showResumePill = false },
        onJumpBackToPrevious = { state.popJumpBack(currentPage)?.let { onScrollTo(it - 1, false) } },
        onDismissJumpBack = { state.jumpHistory.clear(); state.previousJumpPage = null },
        onSliderValueChange = { state.isDraggingSlider = true; state.sliderValue = it },
        onSliderValueChangeFinished = { state.isDraggingSlider = false; onScrollTo(state.sliderValue.toInt() - 1, true) },
        onOpenJumpDialog = { state.showJumpDialog = true },
        onDismissJumpDialog = { state.showJumpDialog = false },
        onConfirmJump = { target -> onScrollTo(target - 1, true); state.showJumpDialog = false }
    )
}
