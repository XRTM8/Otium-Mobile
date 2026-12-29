package com.otium.lab.pdf

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.otium.lab.beam.BeamSendDialog
import com.otium.lab.pdf.components.BindPdfViewerSideEffects
import com.otium.lab.pdf.components.PdfContentCanvas
import com.otium.lab.pdf.components.PdfViewerOverlaysHost
import com.otium.lab.pdf.components.PdfZoomIndicatorPill
import com.otium.lab.pdf.model.ReadingLayout
import com.otium.lab.pdf.model.rememberPdfViewerState
import com.otium.lab.pdf.store.PdfPasswordStore
import com.otium.lab.pdf.util.BindReaderVolumeKeys
import com.otium.lab.pdf.util.PdfTtsController
import com.otium.lab.pdf.util.ZoomPanMath
import com.otium.lab.pdf.util.ZoomPanState
import com.otium.lab.ui.theme.ThemePreferences
import com.otium.shared.theme.OtiumMotion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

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
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    val scale = state.targetScale

    fun animateZoomTo(target: ZoomPanState) {
        zoomAnimJob?.cancel()
        val start = ZoomPanState(state.targetScale, state.offsetX, state.offsetY)
        zoomAnimJob = scope.launch {
            val anim = Animatable(0f)
            anim.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing)) {
                val cur = ZoomPanMath.lerp(start, target, value)
                state.targetScale = cur.scale
                state.offsetX = cur.offsetX
                state.offsetY = cur.offsetY
            }
        }
    }
    var showBeamSendDialog by remember { mutableStateOf(false) }
    var spreadFocusOffset by remember { mutableIntStateOf(0) }
    var pendingLayoutRestorePage by remember { mutableStateOf<Int?>(null) }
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
        if (recordJumpHistory && abs((target + 1) - currentPage) >= 3) {
            state.recordJump(currentPage, target + 1)
        }
        spreadFocusOffset = if (state.isTwoPageSpread) target % 2 else 0
        scope.launch {
            if (state.readingLayout == ReadingLayout.VERTICAL) state.listState.animateScrollToItem(target)
            else state.pagerState.animateScrollToPage(if (state.isTwoPageSpread) target / 2 else target)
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
                    if (nextText.isNotBlank()) ttsRef[0]?.speak(nextText)
                }
            }
        }.also { ttsRef[0] = it }
    }
    DisposableEffect(ttsController) { onDispose { ttsController.close() } }

    BindPdfViewerSideEffects(
        state = state,
        currentPage = currentPage,
        pendingLayoutRestorePage = pendingLayoutRestorePage,
        onPendingLayoutRestoreCleared = { pendingLayoutRestorePage = null },
        onSpreadFocusOffsetChanged = { spreadFocusOffset = it },
        onScrollTo = { idx, record -> scrollTo(idx, record) }
    )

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
    Box(modifier = Modifier.fillMaxSize().background(mode.containerBg)) {
        PdfContentCanvas(
            renderer = state.renderer, uri = state.effectiveUri, isLoaded = state.isLoaded, openError = state.openError, errorMessage = state.errorMessage,
            readingLayout = state.readingLayout, isHorizontalRtl = state.isHorizontalRtl, pageColorMode = state.pageColorMode, cardBg = mode.cardBg,
            scale = scale, offsetX = state.offsetX, offsetY = state.offsetY, listState = state.listState, pagerState = state.pagerState,
            textExtractor = state.textExtractor, allHighlights = state.allHighlights, allInkStrokes = state.allInkStrokes,
            searchQuery = state.searchQuery, searchMatches = state.searchMatches,
            activeSearchMatch = state.searchMatches.getOrNull(state.currentMatchIndex),
            isSelectionModeActive = state.isSelectionModeActive, isInkModeActive = state.isInkModeActive,
            inkColorArgb = state.inkColorArgb, inkWidthNorm = state.inkWidthNorm, isInkEraserActive = state.isInkEraserActive,
            isTwoPageSpread = state.isTwoPageSpread, cropMargins = state.cropMargins, contrastLevel = state.contrastLevel,
            pageRotations = state.pageRotations, selectedSpans = state.selectedSpans, selectedHighlight = state.selectedHighlight, selectedPage = state.selectedPage,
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
                    if (nextShow) state.lastOverlayInteractionMs = System.currentTimeMillis()
                }
            },
            onTapNextPage = { if (currentPage < state.renderer.pageCount) scrollTo(currentPage) },
            onTapPrevPage = { if (currentPage > 1) scrollTo(currentPage - 2) },
            onDoubleTap = { tapOffset ->
                val target = ZoomPanMath.computeDoubleTapTarget(
                    current = ZoomPanState(state.targetScale, state.offsetX, state.offsetY),
                    tapX = tapOffset.x,
                    tapY = tapOffset.y,
                    viewportWidth = state.viewportSize.width.toFloat(),
                    viewportHeight = state.viewportSize.height.toFloat(),
                    lockHorizontalPan = state.lockHorizontalPan
                )
                animateZoomTo(target)
            },
            onTransform = { zoom, pan, centroid ->
                zoomAnimJob?.cancel()
                val res = ZoomPanMath.applyTransform(
                    current = ZoomPanState(state.targetScale, state.offsetX, state.offsetY),
                    zoomChange = zoom,
                    panX = pan.x,
                    panY = pan.y,
                    centroidX = centroid.x,
                    centroidY = centroid.y,
                    viewportWidth = state.viewportSize.width.toFloat(),
                    viewportHeight = state.viewportSize.height.toFloat(),
                    lockHorizontalPan = state.lockHorizontalPan
                )
                state.targetScale = res.state.scale
                state.offsetX = res.state.offsetX
                state.offsetY = res.state.offsetY
                if (state.readingLayout == ReadingLayout.VERTICAL && zoom == 1f && abs(res.unconsumedPanY) > 0.5f) {
                    state.listState.dispatchRawDelta(-res.unconsumedPanY)
                }
                Offset(res.consumedPanX, res.consumedPanY)
            },
            onSubmitPassword = { password, remember ->
                if (remember) PdfPasswordStore(context).savePassword(state.activeUri, password)
                state.pdfPassword = password
            },
            onRelinkFile = { relinkLauncher.launch(arrayOf("application/pdf")) },
            onClose = onClose
        )

        Spacer(modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(mode.containerBg.copy(alpha = 0.90f)))

        if (!state.showControls && state.renderer.pageCount > 1) {
            val readingFraction by animateFloatAsState(
                targetValue = (currentPage.toFloat() / state.renderer.pageCount.toFloat()).coerceIn(0f, 1f),
                animationSpec = OtiumMotion.progressTween(),
                label = "reading_hairline"
            )
            Box(modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().navigationBarsPadding().height(2.dp).background(mode.textColor.copy(alpha = 0.10f))) {
                Box(modifier = Modifier.fillMaxWidth(readingFraction).height(2.dp).background(mode.textColor.copy(alpha = 0.55f)))
            }
        }

        PdfViewerOverlaysHost(
            state = state, scope = scope, title = title, currentPage = currentPage, isBookmarked = isCurrentBookmarked,
            effectiveKeepScreenOn = effectiveKeepScreenOn, ttsController = ttsController,
            onPendingLayoutRestore = { pendingLayoutRestorePage = it }, onScrollTo = { idx, record -> scrollTo(idx, record) },
            onMarkSavedToLibrary = onMarkSavedToLibrary, onShowBeamSendDialog = { showBeamSendDialog = true },
            onOpenInLibrary = onOpenInLibrary, onClose = onClose
        )

        PdfZoomIndicatorPill(
            visible = state.targetScale > 1.05f && !state.showSearch, scale = state.targetScale,
            showControls = state.showControls, barBg = mode.barBg, textColor = mode.textColor,
            onResetZoom = { animateZoomTo(ZoomPanState(1f, 0f, 0f)) }, modifier = Modifier.align(Alignment.TopEnd)
        )

        if (showBeamSendDialog) {
            BeamSendDialog(uri = state.effectiveUri, title = title, lastPage = currentPage, onDismiss = { showBeamSendDialog = false })
        }
    }
}
