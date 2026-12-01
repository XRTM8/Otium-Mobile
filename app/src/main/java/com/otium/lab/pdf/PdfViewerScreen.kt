package com.otium.lab.pdf

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.otium.lab.R
import com.otium.lab.core.extensions.findActivity
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.components.HighlightPalette
import com.otium.lab.pdf.components.PdfContentCanvas
import com.otium.lab.pdf.components.PdfViewerOverlays
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.util.BindReaderVolumeKeys
import com.otium.lab.ui.theme.ThemePreferences
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(FlowPreview::class)
@Composable
fun PdfViewerScreen(
    uri: Uri,
    title: String,
    themePreferences: ThemePreferences,
    onClose: () -> Unit
) {
    val state = rememberPdfViewerState(uri, title, themePreferences)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val scale by animateFloatAsState(targetValue = state.targetScale, animationSpec = tween(220, easing = FastOutSlowInEasing), label = "scale")

    val relinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { newUri ->
        if (newUri != null) {
            scope.launch(Dispatchers.IO) {
                val (finalUri, _) = state.documentStore.importExternalAndSave(newUri, title)
                withContext(Dispatchers.Main) { state.activeUri = finalUri }
            }
        }
    }

    val currentPage by remember {
        derivedStateOf {
            if (state.renderer.pageCount <= 0) 1
            else if (state.readingLayout == ReadingLayout.VERTICAL) (state.listState.firstVisibleItemIndex + 1).coerceAtMost(state.renderer.pageCount)
            else (state.pagerState.currentPage + 1).coerceAtMost(state.renderer.pageCount)
        }
    }
    val isCurrentBookmarked by remember { derivedStateOf { state.allBookmarks.any { it.pageIndex == (currentPage - 1) } } }

    fun scrollTo(idx: Int) {
        val target = idx.coerceIn(0, (state.renderer.pageCount - 1).coerceAtLeast(0))
        scope.launch {
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.animateScrollToItem(target)
            else state.pagerState.animateScrollToPage(target)
        }
    }

    var pendingLayoutRestorePage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.readingLayout, state.isLoaded) {
        val restorePage = pendingLayoutRestorePage
        if (state.isLoaded && restorePage != null && state.renderer.pageCount > 0) {
            val idx = (restorePage - 1).coerceIn(0, state.renderer.pageCount - 1)
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.scrollToItem(idx)
            else state.pagerState.scrollToPage(idx)
            pendingLayoutRestorePage = null
        }
    }
    LaunchedEffect(state.listState.isScrollInProgress, state.pagerState.isScrollInProgress) {
        val scrolling = state.listState.isScrollInProgress || state.pagerState.isScrollInProgress
        if (scrolling && state.hasRestoredPosition && !state.isDraggingSlider && state.showControls &&
            !state.showSearch && !state.showDisplaySheet && !state.showTocDialog &&
            !state.isSelectionModeActive && state.selectedSpans.isEmpty() && state.selectedHighlight == null
        ) {
            state.showControls = false
        }
    }
    LaunchedEffect(currentPage, state.isDraggingSlider) { if (!state.isDraggingSlider) state.sliderValue = currentPage.toFloat() }
    LaunchedEffect(state.isLoaded, state.renderer.pageCount) {
        if (state.isLoaded && state.renderer.pageCount > 0 && !state.hasRestoredPosition) {
            val idx = (state.savedPage - 1).coerceAtLeast(0)
            if (state.savedPage in 2..state.renderer.pageCount) {
                state.listState.scrollToItem(idx, state.savedOffset)
                state.pagerState.scrollToPage(idx)
            }
            state.hasRestoredPosition = true
        }
    }
    LaunchedEffect(currentPage, state.isLoaded, state.renderer.pageCount) {
        if (state.isLoaded && state.renderer.pageCount > 0) {
            state.renderer.prefetchPage(currentPage)
            state.renderer.prefetchPage(currentPage - 2)
        }
    }
    LaunchedEffect(state.activeUri, state.isLoaded, state.hasRestoredPosition) {
        if (!state.isLoaded || !state.hasRestoredPosition || state.renderer.pageCount <= 0) return@LaunchedEffect
        snapshotFlow {
            val offset = if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.firstVisibleItemScrollOffset else 0
            currentPage to offset
        }.distinctUntilChanged().debounce(350).collect { (page, offset) ->
            val total = state.renderer.pageCount
            withContext(Dispatchers.IO) { state.documentStore.updateProgress(state.activeUri, page, total, offset) }
        }
    }

    val latestPage by rememberUpdatedState(currentPage)
    val latestPageCount by rememberUpdatedState(state.renderer.pageCount)
    val latestIsLoaded by rememberUpdatedState(state.isLoaded)
    val latestHasRestored by rememberUpdatedState(state.hasRestoredPosition)
    DisposableEffect(state.activeUri) {
        onDispose {
            if (latestIsLoaded && latestHasRestored && latestPageCount > 0) {
                val offset = if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.firstVisibleItemScrollOffset else 0
                CoroutineScope(Dispatchers.IO + NonCancellable).launch {
                    state.documentStore.updateProgress(state.activeUri, latestPage, latestPageCount, offset)
                }
            }
        }
    }

    BackHandler { state.handleBack(onClose) }
    val volumeKeysPageTurn by themePreferences.volumeKeysPageTurn
    BindReaderVolumeKeys(volumeKeysPageTurn, currentPage, state.renderer.pageCount, { scrollTo(currentPage) }, { scrollTo(currentPage - 2) })

    val mode = state.pageColorMode
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = context.findActivity()?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            val isLightPage = mode != PageColorMode.AMOLED_BLACK
            insetsController.isAppearanceLightStatusBars = isLightPage
            insetsController.isAppearanceLightNavigationBars = isLightPage
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(mode.containerBg)) {
        PdfContentCanvas(
            renderer = state.renderer, uri = state.activeUri, isLoaded = state.isLoaded, openError = state.openError, errorMessage = state.errorMessage,
            readingLayout = state.readingLayout, isHorizontalRtl = state.isHorizontalRtl, pageColorMode = state.pageColorMode, cardBg = mode.cardBg,
            scale = scale, offsetX = state.offsetX, offsetY = state.offsetY, listState = state.listState, pagerState = state.pagerState,
            textExtractor = state.textExtractor, allHighlights = state.allHighlights, searchQuery = state.searchQuery, searchMatches = state.searchMatches,
            isSelectionModeActive = state.isSelectionModeActive, selectedSpans = state.selectedSpans, selectedHighlight = state.selectedHighlight, selectedPage = state.selectedPage,
            onViewportSizeChanged = { state.viewportSize = it },
            onSelectSpans = { p, spans -> state.lastOverlayInteractionMs = System.currentTimeMillis(); state.selectedPage = p; state.selectedHighlight = null; state.selectedSpans = spans },
            onTapHighlight = { h -> state.lastOverlayInteractionMs = System.currentTimeMillis(); state.selectedPage = h.pageIndex; state.selectedSpans = emptyList(); state.selectedHighlight = h },
            onClearSelection = { state.clearSelection() },
            onTap = { if (System.currentTimeMillis() - state.lastOverlayInteractionMs > 180L) state.showControls = !state.showControls },
            onTapNextPage = { if (currentPage < state.renderer.pageCount) scrollTo(currentPage) },
            onTapPrevPage = { if (currentPage > 1) scrollTo(currentPage - 2) },
            onDoubleTap = { if (state.targetScale > 1.2f) { state.targetScale = 1f; state.offsetX = 0f; state.offsetY = 0f } else state.targetScale = 2.2f },
            onTransform = { zoom, pan ->
                val prevX = state.offsetX; val prevY = state.offsetY
                val newScale = (state.targetScale * zoom).coerceIn(1f, 4.5f)
                state.targetScale = newScale
                if (newScale > 1.05f) {
                    val maxX = ((state.viewportSize.width * (newScale - 1f)) / 2f).coerceAtLeast(100f)
                    val maxY = ((state.viewportSize.height * (newScale - 1f)) / 2f).coerceAtLeast(100f)
                    state.offsetX = if (state.lockHorizontalPan) 0f else (prevX + pan.x).coerceIn(-maxX, maxX)
                    state.offsetY = (prevY + pan.y).coerceIn(-maxY, maxY)
                    Offset(state.offsetX - prevX, state.offsetY - prevY)
                } else {
                    state.targetScale = 1f; state.offsetX = 0f; state.offsetY = 0f; Offset.Zero
                }
            },
            onRelinkFile = { relinkLauncher.launch(arrayOf("application/pdf")) },
            onClose = onClose
        )

        PdfViewerOverlays(
            showControls = state.showControls, title = title, currentPage = currentPage, pageCount = state.renderer.pageCount,
            barBg = mode.barBg, textColor = mode.textColor, readingLayout = state.readingLayout, isHorizontalRtl = state.isHorizontalRtl, pageColorMode = state.pageColorMode,
            isSelectionModeActive = state.isSelectionModeActive, lockHorizontalPan = state.lockHorizontalPan, isBookmarked = isCurrentBookmarked,
            selectedSpans = state.selectedSpans, selectedHighlight = state.selectedHighlight, showResumePill = state.showResumePill, resumedPage = state.savedPage,
            sliderValue = state.sliderValue, isDraggingSlider = state.isDraggingSlider, showJumpDialog = state.showJumpDialog, showNoteDialog = state.showNoteDialog,
            showDisplaySheet = state.showDisplaySheet, showSearch = state.showSearch, searchQuery = state.searchQuery, searchMatchCount = state.searchMatches.size,
            searchReachedCap = state.searchReachedCap, currentSearchMatchIndex = state.currentMatchIndex, isSearching = state.isSearching, showTocDialog = state.showTocDialog,
            outline = state.outline, allHighlights = state.allHighlights, allBookmarks = state.allBookmarks,
            onOpenSearch = { state.showSearch = true }, onCloseSearch = { state.closeSearch() }, onQueryChange = { q -> state.updateSearchQuery(scope, q) { scrollTo(it) } },
            onNextSearchMatch = { if (state.searchMatches.isNotEmpty()) { state.currentMatchIndex = (state.currentMatchIndex + 1) % state.searchMatches.size; scrollTo(state.searchMatches[state.currentMatchIndex].pageIndex) } },
            onPrevSearchMatch = { if (state.searchMatches.isNotEmpty()) { state.currentMatchIndex = if (state.currentMatchIndex > 0) state.currentMatchIndex - 1 else state.searchMatches.size - 1; scrollTo(state.searchMatches[state.currentMatchIndex].pageIndex) } },
            onOpenToc = { state.showTocDialog = true }, onDismissToc = { state.showTocDialog = false }, onSelectTocPage = { p -> scrollTo(p) },
            onOpenDisplayOptions = { state.showDisplaySheet = true }, onDismissDisplayOptions = { state.showDisplaySheet = false },
            onSelectReadingLayout = { newLayout -> if (state.readingLayout != newLayout) { pendingLayoutRestorePage = currentPage; state.readingLayout = newLayout; state.targetScale = 1f; state.offsetX = 0f; state.offsetY = 0f } },
            onSelectColorMode = { state.pageColorMode = it },
            onToggleHorizontalDirection = { state.isHorizontalRtl = !state.isHorizontalRtl },
            onToggleLockHorizontalPan = { state.lockHorizontalPan = !state.lockHorizontalPan; if (state.lockHorizontalPan) state.offsetX = 0f },
            onToggleBookmark = { state.toggleBookmark(scope, currentPage - 1) }, onDeleteBookmark = { state.deleteBookmark(scope, it) },
            onShareDocument = { state.shareDocument(scope) },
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
            onCopyText = {
                val text = state.selectedHighlight?.text ?: state.selectedSpans.joinToString(" ") { it.text }
                (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("Otium PDF", text))
                Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
                state.clearSelection(); state.isSelectionModeActive = false
            },
            onApplyHighlight = { state.applyHighlight(scope, it) },
            onOpenNoteDialog = { state.showNoteDialog = true }, onDismissNoteDialog = { state.showNoteDialog = false },
            onSaveHighlightNote = { note -> state.showNoteDialog = false; state.applyHighlight(scope, state.selectedHighlight?.colorArgb ?: HighlightPalette.first(), note) },
            onDeleteHighlight = { state.deleteHighlight(scope, state.selectedHighlight) }, onDeleteHighlightItem = { state.deleteHighlight(scope, it) },
            onClearSelection = { state.clearSelection(); state.isSelectionModeActive = false },
            onJumpToBeginning = { scrollTo(0); state.showResumePill = false }, onDismissResumePill = { state.showResumePill = false },
            onSliderValueChange = { state.isDraggingSlider = true; state.sliderValue = it },
            onSliderValueChangeFinished = { state.isDraggingSlider = false; scrollTo(state.sliderValue.toInt() - 1) },
            onOpenJumpDialog = { state.showJumpDialog = true }, onDismissJumpDialog = { state.showJumpDialog = false },
            onConfirmJump = { target -> scrollTo(target - 1); state.showJumpDialog = false }
        )
    }
}
