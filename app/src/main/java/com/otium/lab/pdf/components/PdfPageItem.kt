package com.otium.lab.pdf.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.otium.lab.R
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.text.PdfTextExtractor
import com.otium.lab.pdf.util.PdfCropCoordinateMapper
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun PdfPageItem(
    renderer: NativePdfRenderer,
    pageIndex: Int,
    pageColorMode: PageColorMode,
    cardBg: Color,
    readingLayout: ReadingLayout = ReadingLayout.VERTICAL,
    uri: Uri? = null,
    textExtractor: PdfTextExtractor? = null,
    highlights: List<PdfHighlight> = emptyList(),
    inkStrokes: List<PdfInkStroke> = emptyList(),
    selectedSpans: List<PdfTextSpan> = emptyList(),
    selectedHighlight: PdfHighlight? = null,
    searchQuery: String = "",
    pageSearchMatches: List<PdfSearchMatch> = emptyList(),
    activeSearchMatch: PdfSearchMatch? = null,
    renderTargetWidth: Int = 1080,
    zoomScale: Float = 1f,
    zoomOffsetX: Float = 0f,
    zoomOffsetY: Float = 0f,
    viewportSize: IntSize = IntSize.Zero,
    isSelectionModeActive: Boolean = false,
    isInkModeActive: Boolean = false,
    inkColorArgb: Long = 0xFFEF4444L,
    inkWidthNorm: Float = 0.004f,
    isInkEraserActive: Boolean = false,
    cropMargins: Boolean = false,
    contrastLevel: Float = 1.0f,
    rotationDegrees: Int = 0,
    onSelectSpans: (List<PdfTextSpan>) -> Unit = {},
    onTapHighlight: (PdfHighlight) -> Unit = {},
    onClearSelection: () -> Unit = {},
    onStrokeCompleted: (PdfInkStroke) -> Unit = {},
    onReplaceErasedStroke: (String, List<PdfInkStroke>) -> Unit = { _, _ -> }
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pageBitmap by remember(uri, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var activeCropBounds by remember(uri, pageIndex) { mutableStateOf<NormalizedRect?>(null) }
    var zoomTileBitmap by remember(uri, pageIndex) { mutableStateOf<Bitmap?>(null) }
    var zoomTileRegion by remember(uri, pageIndex) { mutableStateOf<NormalizedRect?>(null) }
    var isLoading by remember(uri, pageIndex) { mutableStateOf(true) }
    var pageSpans by remember(uri, pageIndex) { mutableStateOf<List<PdfTextSpan>>(emptyList()) }
    var pageBoundsInRoot by remember(uri, pageIndex) { mutableStateOf<Rect?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    DisposableEffect(uri, pageIndex) {
        onDispose { zoomTileBitmap = null; zoomTileRegion = null }
    }

    LaunchedEffect(uri, pageIndex, renderTargetWidth, cropMargins, retryTick) {
        if (pageBitmap == null) isLoading = true
        runCatching { renderPageWithOptionalCrop(renderer, pageIndex, renderTargetWidth, cropMargins) }
            .onSuccess { activeCropBounds = it.cropBounds; pageBitmap = it.bitmap }
        isLoading = false
    }

    LaunchedEffect(uri, pageIndex, zoomScale, zoomOffsetX, zoomOffsetY, viewportSize, cropMargins, activeCropBounds, pageBoundsInRoot) {
        if (zoomScale <= 1.25f) { zoomTileBitmap = null; zoomTileRegion = null; return@LaunchedEffect }
        delay(100)
        val region = computeZoomDisplayRegion(pageBoundsInRoot, zoomScale, zoomOffsetX, zoomOffsetY, viewportSize) ?: return@LaunchedEffect
        val crop = activeCropBounds
        val tile = renderer.renderRegion(
            pageIndex,
            PdfCropCoordinateMapper.toFullX(region.left, crop),
            PdfCropCoordinateMapper.toFullY(region.top, crop),
            PdfCropCoordinateMapper.toFullX(region.right, crop),
            PdfCropCoordinateMapper.toFullY(region.bottom, crop),
            viewportSize.width.coerceIn(1080, 1800)
        )
        if (tile != null) { zoomTileRegion = region; zoomTileBitmap = tile }
    }

    val needsSpans = isSelectionModeActive || pageSearchMatches.isNotEmpty()
    LaunchedEffect(uri, pageIndex, needsSpans) {
        val targetUri = uri ?: renderer.documentUri
        if (needsSpans && pageSpans.isEmpty() && targetUri != null && textExtractor != null) {
            pageSpans = textExtractor.extractPageSpans(targetUri, pageIndex)
        }
    }

    val searchMatchedSpans = remember(pageSpans, searchQuery, pageSearchMatches) {
        filterSearchMatchedSpans(pageSpans, searchQuery, pageSearchMatches)
    }
    val activeSearchMatchedSpans = remember(pageSpans, searchQuery, activeSearchMatch) {
        filterSearchMatchedSpans(pageSpans, searchQuery, listOfNotNull(activeSearchMatch))
    }
    val colorFilter = remember(pageColorMode, contrastLevel) {
        buildPageColorMatrix(pageColorMode, contrastLevel)?.let { ColorFilter.colorMatrix(it) }
    }
    val isHorizontal = readingLayout == ReadingLayout.HORIZONTAL

    Box(
        modifier = (if (isHorizontal) Modifier.fillMaxSize() else Modifier.fillMaxWidth()).background(cardBg),
        contentAlignment = Alignment.Center
    ) {
        val bmp = pageBitmap
        if (bmp != null && !bmp.isRecycled) {
            val normRot = ((rotationDegrees % 360) + 360) % 360
            val isQuarterTurn = normRot == 90 || normRot == 270
            val rawAspect = (bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)).coerceIn(0.2f, 5f)
            val layoutAspect = if (isQuarterTurn) (1f / rawAspect).coerceIn(0.2f, 5f) else rawAspect
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                BoxWithConstraints(
                    modifier = if (isHorizontal) Modifier.fillMaxHeight().aspectRatio(layoutAspect) else Modifier.fillMaxWidth().aspectRatio(layoutAspect),
                    contentAlignment = Alignment.Center
                ) {
                    val innerW = if (isQuarterTurn) maxHeight else maxWidth
                    val innerH = if (isQuarterTurn) maxWidth else maxHeight
                    Box(
                        modifier = Modifier
                            .requiredSize(innerW, innerH)
                            .graphicsLayer { rotationZ = rotationDegrees.toFloat() }
                            .onGloballyPositioned { coords -> pageBoundsInRoot = coords.boundsInRoot() },
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            bitmap = remember(bmp) { bmp.asImageBitmap() },
                            contentDescription = stringResource(R.string.page_label, pageIndex + 1),
                            colorFilter = colorFilter,
                            contentScale = ContentScale.FillBounds,
                            filterQuality = FilterQuality.High,
                            modifier = Modifier.fillMaxSize()
                        )
                        PdfPageZoomTileLayer(zoomTileBitmap, zoomTileRegion, zoomScale, colorFilter)
                        PdfPageAnnotationOverlays(
                            pageIndex, pageSpans, highlights, inkStrokes, selectedSpans, selectedHighlight,
                            searchMatchedSpans, activeSearchMatchedSpans, activeCropBounds, isSelectionModeActive,
                            pageColorMode == PageColorMode.AMOLED_BLACK, isInkModeActive, inkColorArgb, inkWidthNorm,
                            isInkEraserActive, onSelectSpans, onTapHighlight, onClearSelection,
                            onNoSelectableText = if (isSelectionModeActive) {
                                { Toast.makeText(context, context.getString(R.string.no_text_layer_toast), Toast.LENGTH_SHORT).show() }
                            } else null,
                            onRequestSpansForLongPress = { normX, normY ->
                                val targetUri = uri ?: renderer.effectiveUri ?: renderer.documentUri
                                if (targetUri != null && textExtractor != null) {
                                    val fullX = PdfCropCoordinateMapper.toFullX(normX, activeCropBounds)
                                    val fullY = PdfCropCoordinateMapper.toFullY(normY, activeCropBounds)
                                    scope.launch {
                                        val loaded = textExtractor.extractPageSpans(targetUri, pageIndex)
                                        pageSpans = loaded
                                        val hitSpan = loaded.firstOrNull { it.contains(fullX, fullY) }
                                        if (hitSpan != null) onSelectSpans(listOf(hitSpan))
                                        else if (loaded.isEmpty() && isSelectionModeActive) {
                                            Toast.makeText(context, context.getString(R.string.scanned_pdf_no_text), Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            },
                            onStrokeCompleted, onReplaceErasedStroke
                        )
                    }
                }
            }
        } else {
            PdfPageLoadPlaceholder(renderer.getAspectRatio(pageIndex), cardBg, isLoading) { retryTick++ }
        }
    }
}
