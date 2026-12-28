package com.otium.lab.pdf.components

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.otium.lab.core.extensions.appContainer
import com.otium.lab.core.extensions.findActivity
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.model.PdfViewerState
import com.otium.lab.pdf.model.ReadingLayout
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
internal fun BindPdfViewerSideEffects(
    state: PdfViewerState,
    currentPage: Int,
    pendingLayoutRestorePage: Int?,
    onPendingLayoutRestoreCleared: () -> Unit,
    onSpreadFocusOffsetChanged: (Int) -> Unit,
    onScrollTo: (Int, Boolean) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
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

    LaunchedEffect(state.pagerState.currentPage) {
        if (state.pagerState.isScrollInProgress) {
            onSpreadFocusOffsetChanged(0)
        }
    }

    LaunchedEffect(state.readingLayout, state.isTwoPageSpread, state.isLoaded) {
        if (state.isLoaded && pendingLayoutRestorePage != null && state.renderer.pageCount > 0) {
            val idx = (pendingLayoutRestorePage - 1).coerceIn(0, state.renderer.pageCount - 1)
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.scrollToItem(idx)
            else {
                onSpreadFocusOffsetChanged(if (state.isTwoPageSpread) idx % 2 else 0)
                state.pagerState.scrollToPage(if (state.isTwoPageSpread) idx / 2 else idx)
            }
            onPendingLayoutRestoreCleared()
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

    LaunchedEffect(currentPage, state.isDraggingSlider) {
        if (!state.isDraggingSlider) state.sliderValue = currentPage.toFloat()
    }

    LaunchedEffect(state.isLoaded, state.renderer.pageCount) {
        if (state.isLoaded && state.renderer.pageCount > 0 && !state.hasRestoredPosition) {
            val idx = (state.savedPage - 1).coerceAtLeast(0)
            if (state.savedPage in 2..state.renderer.pageCount) {
                state.listState.scrollToItem(idx, state.savedOffset)
                onSpreadFocusOffsetChanged(if (state.isTwoPageSpread) idx % 2 else 0)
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
            delay(150)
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
                onScrollTo(msg.page - 1, false)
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
}
