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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.otium.lab.R
import com.otium.lab.core.extensions.appContainer
import com.otium.lab.core.extensions.findActivity
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.components.HighlightPalette
import com.otium.lab.pdf.components.PdfContentCanvas
import com.otium.lab.pdf.components.PdfViewerOverlays
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.util.BindReaderVolumeKeys
import com.otium.lab.pdf.util.DocumentPrintHelper
import com.otium.lab.pdf.util.PdfTtsController
import com.otium.lab.ui.theme.ThemePreferences
import com.otium.shared.protocol.BeamMessage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(FlowPreview::class)
@Composable
fun PdfViewerScreen(
    uri: Uri,
    title: String,
    themePreferences: ThemePreferences,
    isSavedToLibrary: Boolean = true,
    onMarkSavedToLibrary: (Uri, String) -> Unit = { _, _ -> },
    onClose: () -> Unit,
    onOpenInLibrary: (() -> Unit)? = null
) {
    val state = rememberPdfViewerState(uri, title, themePreferences, isSavedToLibrary, onMarkSavedToLibrary)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    var lastOrientation by remember { mutableIntStateOf(configuration.orientation) }
    var lastScrollAnchor by remember { mutableStateOf<Pair<Int, Float>?>(null) }

    LaunchedEffect(state.listState) {
        snapshotFlow {
            val idx = state.listState.firstVisibleItemIndex
            val offset = state.listState.firstVisibleItemScrollOffset
            val itemHeight = state.listState.layoutInfo.visibleItemsInfo
                .firstOrNull { it.index == idx }?.size ?: 0
            Triple(idx, offset, itemHeight)
        }.collect { (idx, offset, itemHeight) ->
            if (configuration.orientation == lastOrientation && itemHeight > 0) {
                val frac = (offset.toFloat() / itemHeight.toFloat()).coerceIn(0f, 0.99f)
                lastScrollAnchor = idx to frac
            }
        }
    }

    LaunchedEffect(configuration.orientation) {
        if (state.targetScale > 1.05f) {
            state.targetScale = 1f
            state.offsetX = 0f
            state.offsetY = 0f
        }
        if (configuration.orientation != lastOrientation) {
            val anchor = lastScrollAnchor
            lastOrientation = configuration.orientation
            if (anchor != null && state.readingLayout == ReadingLayout.VERTICAL) {
                state.listState.scrollToItem(anchor.first, 0)
                val newHeight = snapshotFlow {
                    state.listState.layoutInfo.visibleItemsInfo
                        .firstOrNull { it.index == anchor.first }?.size?.takeIf { it > 0 }
                }.filterNotNull().first()
                state.listState.scrollToItem(anchor.first, (anchor.second * newHeight).toInt())
            }
        }
    }

    val scale by animateFloatAsState(targetValue = state.targetScale, animationSpec = tween(220, easing = FastOutSlowInEasing), label = "scale")
    var showBeamSendDialog by remember { mutableStateOf(false) }
    val globalKeepScreenOn by themePreferences.keepScreenOn
    val effectiveKeepScreenOn = state.keepScreenOnOverride ?: globalKeepScreenOn

    val relinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { newUri ->
        if (newUri != null) {
            scope.launch(Dispatchers.IO) {
                val (finalUri, resolvedTitle) = state.documentStore.relinkDocument(state.activeUri, newUri, title)
                withContext(Dispatchers.Main) {
                    state.activeUri = finalUri
                    state.isSavedToLibrary = true
                    onMarkSavedToLibrary(finalUri, resolvedTitle)
                }
            }
        }
    }

    var spreadFocusOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.pagerState.currentPage) {
        if (state.pagerState.isScrollInProgress) {
            spreadFocusOffset = 0
        }
    }

    val currentPage by remember {
        derivedStateOf {
            if (state.renderer.pageCount <= 0) 1
            else if (state.readingLayout == ReadingLayout.VERTICAL) (state.listState.firstVisibleItemIndex + 1).coerceAtMost(state.renderer.pageCount)
            else {
                val pageNum = if (state.isTwoPageSpread) (state.pagerState.currentPage * 2) + 1 + spreadFocusOffset else state.pagerState.currentPage + 1
                pageNum.coerceAtMost(state.renderer.pageCount)
            }
        }
    }
    val isCurrentBookmarked by remember { derivedStateOf { state.allBookmarks.any { it.pageIndex == (currentPage - 1) } } }

    fun scrollTo(idx: Int, recordJumpHistory: Boolean = false) {
        val target = idx.coerceIn(0, (state.renderer.pageCount - 1).coerceAtLeast(0))
        if (recordJumpHistory && kotlin.math.abs((target + 1) - currentPage) >= 3) {
            state.recordJump(currentPage, target + 1)
        }
        spreadFocusOffset = if (state.isTwoPageSpread) target % 2 else 0
        scope.launch {
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.animateScrollToItem(target)
            else {
                val pagerTarget = if (state.isTwoPageSpread) target / 2 else target
                state.pagerState.animateScrollToPage(pagerTarget)
            }
        }
    }

    val ttsRef = remember { arrayOfNulls<PdfTtsController>(1) }
    val ttsController = remember(context) {
        PdfTtsController(context) {
            scope.launch {
                val nextIdx = currentPage
                if (nextIdx < state.renderer.pageCount) {
                    scrollTo(nextIdx)
                    val nextText = state.textExtractor.extractPageText(state.effectiveUri, nextIdx)
                    if (nextText.isNotBlank()) {
                        ttsRef[0]?.speak(nextText)
                    }
                }
            }
        }.also { ttsRef[0] = it }
    }
    DisposableEffect(ttsController) {
        onDispose { ttsController.close() }
    }

    var pendingLayoutRestorePage by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.readingLayout, state.isTwoPageSpread, state.isLoaded) {
        val restorePage = pendingLayoutRestorePage
        if (state.isLoaded && restorePage != null && state.renderer.pageCount > 0) {
            val idx = (restorePage - 1).coerceIn(0, state.renderer.pageCount - 1)
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.scrollToItem(idx)
            else {
                spreadFocusOffset = if (state.isTwoPageSpread) idx % 2 else 0
                state.pagerState.scrollToPage(if (state.isTwoPageSpread) idx / 2 else idx)
            }
            pendingLayoutRestorePage = null
        }
    }
    LaunchedEffect(state.listState.isScrollInProgress, state.pagerState.isScrollInProgress) {
        val scrolling = state.listState.isScrollInProgress || state.pagerState.isScrollInProgress
        if (scrolling && state.hasRestoredPosition && !state.isDraggingSlider && state.showControls &&
            !state.showSearch && !state.showDisplaySheet && !state.showTocDialog &&
            !state.showThumbnailsGrid && !state.showReflowDialog && !state.showJumpDialog &&
            !state.showNoteDialog && !state.isInkModeActive &&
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
                spreadFocusOffset = if (state.isTwoPageSpread) idx % 2 else 0
                val pagerTarget = if (state.isTwoPageSpread) idx / 2 else idx
                state.pagerState.scrollToPage(pagerTarget)
            }
            state.hasRestoredPosition = true
        }
    }
    LaunchedEffect(currentPage, state.isLoaded, state.renderer.pageCount) {
        if (state.isLoaded && state.renderer.pageCount > 0) {
            delay(180)
            val prefetchWidth = (state.viewportSize.width.takeIf { it > 0 } ?: 1080).coerceIn(720, 2048)
            state.renderer.prefetchPage(currentPage, prefetchWidth)
            state.renderer.prefetchPage(currentPage - 2, prefetchWidth)
        }
    }
    val progressMutex = remember(state.activeUri) { Mutex() }
    LaunchedEffect(state.activeUri, state.isLoaded, state.hasRestoredPosition, state.isSavedToLibrary) {
        if (!state.isLoaded || !state.hasRestoredPosition || state.renderer.pageCount <= 0 || !state.isSavedToLibrary) return@LaunchedEffect
        snapshotFlow {
            val offset = if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.firstVisibleItemScrollOffset else 0
            currentPage to offset
        }.distinctUntilChanged().debounce(350).collect { (page, offset) ->
            val total = state.renderer.pageCount
            withContext(Dispatchers.IO) {
                progressMutex.withLock {
                    state.documentStore.updateProgress(state.activeUri, page, total, offset)
                }
            }
        }
    }

    val beamClient = remember(context) { context.appContainer().beamClient }
    val beamConnected by beamClient.connected.collectAsState()
    var lastRemoteSyncedPage by remember { mutableIntStateOf(-1) }
    LaunchedEffect(beamConnected, currentPage, state.isLoaded) {
        if (beamConnected && state.isLoaded && state.renderer.pageCount > 0) {
            if (currentPage == lastRemoteSyncedPage) return@LaunchedEffect
            lastRemoteSyncedPage = -1
            kotlinx.coroutines.delay(150)
            beamClient.send(BeamMessage.PageSync(currentPage))
            beamClient.send(
                BeamMessage.DocumentProgressSync(
                    title = state.title,
                    lastPage = currentPage,
                    bookmarks = state.allBookmarks.map { it.pageIndex + 1 },
                    updatedAtEpochMs = System.currentTimeMillis()
                )
            )
        }
    }
    LaunchedEffect(beamClient, state.isLoaded) {
        if (!state.isLoaded) return@LaunchedEffect
        beamClient.incoming.collect { msg ->
            if (msg is BeamMessage.PageSync && msg.page != currentPage) {
                lastRemoteSyncedPage = msg.page
                scrollTo(msg.page - 1)
            }
        }
    }

    val latestPage by rememberUpdatedState(currentPage)
    val latestPageCount by rememberUpdatedState(state.renderer.pageCount)
    val latestIsLoaded by rememberUpdatedState(state.isLoaded)
    val latestHasRestored by rememberUpdatedState(state.hasRestoredPosition)
    val latestIsSaved by rememberUpdatedState(state.isSavedToLibrary)
    DisposableEffect(state.activeUri) {
        onDispose {
            if (latestIsLoaded && latestHasRestored && latestPageCount > 0 && latestIsSaved) {
                val offset = if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.firstVisibleItemScrollOffset else 0
                val targetUri = state.activeUri
                val pageToSave = latestPage
                val totalToSave = latestPageCount
                CoroutineScope(Dispatchers.IO + NonCancellable).launch {
                    progressMutex.withLock {
                        state.documentStore.updateProgress(targetUri, pageToSave, totalToSave, offset)
                    }
                }
            }
        }
    }

    BackHandler {
        when {
            showBeamSendDialog -> showBeamSendDialog = false
            state.showJumpDialog -> state.showJumpDialog = false
            else -> state.handleBack(onClose)
        }
    }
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
            renderer = state.renderer, uri = state.effectiveUri, isLoaded = state.isLoaded, openError = state.openError, errorMessage = state.errorMessage,
            readingLayout = state.readingLayout, isHorizontalRtl = state.isHorizontalRtl, pageColorMode = state.pageColorMode, cardBg = mode.cardBg,
            scale = scale, offsetX = state.offsetX, offsetY = state.offsetY, listState = state.listState, pagerState = state.pagerState,
            textExtractor = state.textExtractor, allHighlights = state.allHighlights,
            allInkStrokes = state.allInkStrokes,
            searchQuery = state.searchQuery, searchMatches = state.searchMatches,
            activeSearchMatch = state.searchMatches.getOrNull(state.currentMatchIndex),
            isSelectionModeActive = state.isSelectionModeActive,
            isInkModeActive = state.isInkModeActive,
            inkColorArgb = state.inkColorArgb,
            inkWidthNorm = state.inkWidthNorm,
            isInkEraserActive = state.isInkEraserActive,
            isTwoPageSpread = state.isTwoPageSpread,
            cropMargins = state.cropMargins,
            contrastLevel = state.contrastLevel,
            pageRotations = state.pageRotations,
            selectedSpans = state.selectedSpans, selectedHighlight = state.selectedHighlight, selectedPage = state.selectedPage,
            onViewportSizeChanged = { state.viewportSize = it },
            onSelectSpans = { p, spans -> state.lastOverlayInteractionMs = System.currentTimeMillis(); state.selectedPage = p; state.selectedHighlight = null; state.selectedSpans = spans },
            onTapHighlight = { h -> state.lastOverlayInteractionMs = System.currentTimeMillis(); state.selectedPage = h.pageIndex; state.selectedSpans = emptyList(); state.selectedHighlight = h },
            onClearSelection = { state.clearSelection() },
            onStrokeCompleted = { stroke -> state.saveInkStroke(scope, stroke) },
            onReplaceErasedStroke = { oldId, replacements -> state.replaceErasedInkStroke(scope, oldId, replacements) },
            onTap = {
                if (System.currentTimeMillis() - state.lastOverlayInteractionMs > 150L) {
                    val nextShow = !state.showControls
                    state.showControls = nextShow
                    if (nextShow) {
                        state.lastOverlayInteractionMs = System.currentTimeMillis()
                    }
                }
            },
            onTapNextPage = { if (currentPage < state.renderer.pageCount) scrollTo(currentPage) },
            onTapPrevPage = { if (currentPage > 1) scrollTo(currentPage - 2) },
            onDoubleTap = { tapOffset ->
                if (state.targetScale > 1.2f) {
                    state.targetScale = 1f
                    state.offsetX = 0f
                    state.offsetY = 0f
                } else {
                    val newScale = 2.2f
                    state.targetScale = newScale
                    if (state.viewportSize.width > 0 && state.viewportSize.height > 0) {
                        val maxX = ((state.viewportSize.width * (newScale - 1f)) / 2f).coerceAtLeast(100f)
                        val maxY = ((state.viewportSize.height * (newScale - 1f)) / 2f).coerceAtLeast(100f)
                        val centerX = state.viewportSize.width / 2f
                        val centerY = state.viewportSize.height / 2f
                        state.offsetX = if (state.lockHorizontalPan) 0f else ((centerX - tapOffset.x) * (newScale - 1f)).coerceIn(-maxX, maxX)
                        state.offsetY = ((centerY - tapOffset.y) * (newScale - 1f)).coerceIn(-maxY, maxY)
                    }
                }
            },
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
            onSubmitPassword = { password, remember ->
                if (remember) {
                    com.otium.lab.pdf.store.PdfPasswordStore(context).savePassword(state.activeUri, password)
                }
                state.pdfPassword = password
            },
            onRelinkFile = { relinkLauncher.launch(arrayOf("application/pdf")) },
            onClose = onClose
        )

        Spacer(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(mode.containerBg.copy(alpha = 0.90f))
        )

        if (!state.showControls && state.renderer.pageCount > 1) {
            val readingFraction by animateFloatAsState(
                targetValue = (currentPage.toFloat() / state.renderer.pageCount.toFloat()).coerceIn(0f, 1f),
                animationSpec = com.otium.shared.theme.OtiumMotion.progressTween(),
                label = "reading_hairline"
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(2.dp)
                    .background(mode.textColor.copy(alpha = 0.10f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(readingFraction)
                        .height(2.dp)
                        .background(mode.textColor.copy(alpha = 0.55f))
                )
            }
        }

        PdfViewerOverlays(
            showControls = state.showControls, title = title, currentPage = currentPage, pageCount = state.renderer.pageCount,
            barBg = mode.barBg, textColor = mode.textColor, readingLayout = state.readingLayout, isHorizontalRtl = state.isHorizontalRtl, pageColorMode = state.pageColorMode,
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
            lockHorizontalPan = state.lockHorizontalPan, isBookmarked = isCurrentBookmarked,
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
            selectedSpans = state.selectedSpans, selectedHighlight = state.selectedHighlight, showResumePill = state.showResumePill, resumedPage = state.savedPage,
            previousJumpPage = state.previousJumpPage,
            sliderValue = state.sliderValue, isDraggingSlider = state.isDraggingSlider, showJumpDialog = state.showJumpDialog, showNoteDialog = state.showNoteDialog,
            showDisplaySheet = state.showDisplaySheet,
            showThumbnailsGrid = state.showThumbnailsGrid,
            showReflowDialog = state.showReflowDialog,
            effectiveUri = state.effectiveUri,
            textExtractor = state.textExtractor,
            renderer = state.renderer,
            showSearch = state.showSearch, searchQuery = state.searchQuery, searchMatchCount = state.searchMatches.size,
            searchReachedCap = state.searchReachedCap, currentSearchMatchIndex = state.currentMatchIndex, isSearching = state.isSearching, showTocDialog = state.showTocDialog,
            outline = state.outline, allHighlights = state.allHighlights, allBookmarks = state.allBookmarks,
            onOpenSearch = { state.showSearch = true }, onCloseSearch = { state.closeSearch() }, onQueryChange = { q -> state.updateSearchQuery(scope, q) { scrollTo(it) } },
            onNextSearchMatch = { if (state.searchMatches.isNotEmpty()) { state.currentMatchIndex = (state.currentMatchIndex + 1) % state.searchMatches.size; scrollTo(state.searchMatches[state.currentMatchIndex].pageIndex) } },
            onPrevSearchMatch = { if (state.searchMatches.isNotEmpty()) { state.currentMatchIndex = if (state.currentMatchIndex > 0) state.currentMatchIndex - 1 else state.searchMatches.size - 1; scrollTo(state.searchMatches[state.currentMatchIndex].pageIndex) } },
            onOpenToc = { state.showTocDialog = true }, onDismissToc = { state.showTocDialog = false }, onSelectTocPage = { p -> scrollTo(p, recordJumpHistory = true) },
            onOpenThumbnailsGrid = { state.showThumbnailsGrid = true }, onDismissThumbnailsGrid = { state.showThumbnailsGrid = false },
            onOpenReflowMode = { state.showReflowDialog = true }, onDismissReflowMode = { state.showReflowDialog = false },
            onOpenDisplayOptions = { state.showDisplaySheet = true }, onDismissDisplayOptions = { state.showDisplaySheet = false },
            onSelectReadingLayout = { newLayout ->
                if (state.readingLayout != newLayout) {
                    pendingLayoutRestorePage = currentPage
                    state.readingLayout = newLayout
                    state.targetScale = 1f
                    state.offsetX = 0f
                    state.offsetY = 0f
                    if (state.isSavedToLibrary) {
                        scope.launch(Dispatchers.IO) {
                            state.documentStore.updateDocumentPreferences(state.activeUri, readingLayout = newLayout.name)
                        }
                    }
                }
            },
            onSelectColorMode = { modeChoice ->
                state.pageColorMode = modeChoice
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, colorMode = modeChoice.name)
                    }
                }
            },
            onContrastChange = { newContrast ->
                state.contrastLevel = newContrast.coerceIn(1.0f, 1.8f)
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, contrastLevel = state.contrastLevel)
                    }
                }
            },
            onBrightnessChange = { state.brightnessOverride = it },
            onToggleKeepScreenOn = { state.keepScreenOnOverride = !effectiveKeepScreenOn },
            onToggleOrientationLock = { state.isManualLandscape = !state.isManualLandscape },
            onToggleHorizontalDirection = {
                val nextRtl = !state.isHorizontalRtl
                state.isHorizontalRtl = nextRtl
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, horizontalRtl = nextRtl)
                    }
                }
            },
            onToggleTwoPageSpread = {
                pendingLayoutRestorePage = currentPage
                val nextSpread = !state.isTwoPageSpread
                state.isTwoPageSpread = nextSpread
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, twoPageSpread = nextSpread)
                    }
                }
            },
            onToggleCropMargins = {
                val next = !state.cropMargins
                state.cropMargins = next
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, cropMargins = next)
                    }
                }
            },
            onRotateCurrentPage = { state.rotatePage90(currentPage - 1) },
            onToggleInkMode = {
                state.isInkModeActive = !state.isInkModeActive
                if (state.isInkModeActive) {
                    state.isSelectionModeActive = false
                    state.clearSelection()
                }
            },
            onSelectInkColor = { state.inkColorArgb = it; state.isInkEraserActive = false },
            onToggleInkWidth = { state.inkWidthNorm = if (state.inkWidthNorm >= 0.006f) 0.003f else 0.007f },
            onToggleInkEraser = { state.isInkEraserActive = !state.isInkEraserActive },
            onUndoInkStroke = { state.undoLastInkStroke(scope, currentPage - 1) },
            onRedoInkStroke = { state.redoLastInkStroke(scope) },
            onClearPageInk = { state.clearPageInk(scope, currentPage - 1) },
            onToggleTts = {
                if (ttsController.isActive) {
                    ttsController.stop()
                } else {
                    scope.launch {
                        val pageText = state.textExtractor.extractPageText(state.effectiveUri, currentPage - 1)
                        if (pageText.isBlank()) {
                            Toast.makeText(context, context.getString(R.string.tts_no_text), Toast.LENGTH_SHORT).show()
                        } else {
                            ttsController.speak(pageText)
                        }
                    }
                }
            },
            onToggleTtsPlayPause = {
                if (ttsController.isSpeaking) ttsController.pause() else ttsController.resume()
            },
            onCycleTtsSpeed = { ttsController.cycleSpeed() },
            onStopTts = { ttsController.stop() },
            onToggleLockHorizontalPan = {
                val next = !state.lockHorizontalPan
                state.lockHorizontalPan = next
                if (next) state.offsetX = 0f
                if (state.isSavedToLibrary) {
                    scope.launch(Dispatchers.IO) {
                        state.documentStore.updateDocumentPreferences(state.activeUri, lockHorizontalPan = next)
                    }
                }
            },
            onToggleBookmark = { state.toggleBookmark(scope, currentPage - 1) }, onDeleteBookmark = { state.deleteBookmark(scope, it) },
            onShareDocument = { state.shareDocument(scope) },
            onExportToDownloads = {
                scope.launch {
                    val ok = withContext(Dispatchers.IO) {
                        DocumentExporter.exportToDownloads(context, state.effectiveUri, title)
                    }
                    Toast.makeText(
                        context,
                        context.getString(if (ok) R.string.export_success else R.string.export_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onSendToPc = { showBeamSendDialog = true },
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
            onOpenNoteDialog = { state.showNoteDialog = true }, onDismissNoteDialog = { state.showNoteDialog = false },
            onSaveHighlightNote = { note -> state.showNoteDialog = false; state.applyHighlight(scope, state.selectedHighlight?.colorArgb ?: HighlightPalette.first(), note) },
            onDeleteHighlight = { state.deleteHighlight(scope, state.selectedHighlight) }, onDeleteHighlightItem = { state.deleteHighlight(scope, it) },
            onClearSelection = { state.clearSelection(); state.isSelectionModeActive = false },
            onJumpToBeginning = { scrollTo(0); state.showResumePill = false }, onDismissResumePill = { state.showResumePill = false },
            onJumpBackToPrevious = {
                val prev = state.popJumpBack(currentPage)
                if (prev != null) scrollTo(prev - 1)
            },
            onDismissJumpBack = {
                state.jumpHistory.clear()
                state.previousJumpPage = null
            },
            onSliderValueChange = { state.isDraggingSlider = true; state.sliderValue = it },
            onSliderValueChangeFinished = { state.isDraggingSlider = false; scrollTo(state.sliderValue.toInt() - 1, recordJumpHistory = true) },
            onOpenJumpDialog = { state.showJumpDialog = true }, onDismissJumpDialog = { state.showJumpDialog = false },
            onConfirmJump = { target -> scrollTo(target - 1, recordJumpHistory = true); state.showJumpDialog = false }
        )

        if (showBeamSendDialog) {
            com.otium.lab.beam.BeamSendDialog(
                uri = state.effectiveUri,
                title = title,
                lastPage = currentPage,
                onDismiss = { showBeamSendDialog = false }
            )
        }
    }
}
