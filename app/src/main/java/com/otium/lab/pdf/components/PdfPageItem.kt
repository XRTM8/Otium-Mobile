package com.otium.lab.pdf.components

import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.lab.R
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.InvertColorMatrix
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfInkStroke
import com.otium.lab.pdf.model.PdfSearchMatch
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.model.ReadingLayout
import com.otium.lab.pdf.model.SepiaColorMatrix
import com.otium.lab.pdf.model.buildPageColorMatrix
import com.otium.lab.pdf.text.PdfSearchEngine
import com.otium.lab.pdf.text.PdfTextExtractor
import com.otium.lab.pdf.util.PdfCropCoordinateMapper
import com.otium.lab.pdf.util.PdfMarginCropper
import com.otium.lab.pdf.util.PdfViewportTileMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

    DisposableEffect(uri, pageIndex) {
        onDispose {
            zoomTileBitmap = null
            zoomTileRegion = null
        }
    }

    var retryTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(uri, pageIndex, renderTargetWidth, cropMargins, retryTick) {
        if (pageBitmap == null) isLoading = true
        try {
            val baseBmp = renderer.renderPage(pageIndex, targetWidth = renderTargetWidth)
            if (cropMargins) {
                val bounds = withContext(Dispatchers.Default) { PdfMarginCropper.computeContentBounds(baseBmp) }
                if (bounds.left > 0.02f || bounds.top > 0.02f || bounds.right < 0.98f || bounds.bottom < 0.98f) {
                    val cropped = renderer.renderRegion(
                        pageIndex = pageIndex,
                        normLeft = bounds.left,
                        normTop = bounds.top,
                        normRight = bounds.right,
                        normBottom = bounds.bottom,
                        targetWidth = renderTargetWidth
                    )
                    if (cropped != null) {
                        activeCropBounds = bounds
                        pageBitmap = cropped
                    } else {
                        activeCropBounds = null
                        pageBitmap = baseBmp
                    }
                } else {
                    activeCropBounds = null
                    pageBitmap = baseBmp
                }
            } else {
                activeCropBounds = null
                pageBitmap = baseBmp
            }
        } catch (_: Exception) {}
        isLoading = false
    }

    LaunchedEffect(uri, pageIndex, zoomScale, zoomOffsetX, zoomOffsetY, viewportSize, cropMargins, activeCropBounds, pageBoundsInRoot) {
        if (zoomScale <= 1.25f) {
            zoomTileBitmap = null
            zoomTileRegion = null
            return@LaunchedEffect
        }
        delay(100)
        val bounds = pageBoundsInRoot
        val displayRegion = if (bounds != null && bounds.width > 1f && bounds.height > 1f && viewportSize.width > 0 && viewportSize.height > 0) {
            val rawL = ((0f - bounds.left) / bounds.width).coerceIn(0f, 1f)
            val rawR = ((viewportSize.width.toFloat() - bounds.left) / bounds.width).coerceIn(0f, 1f)
            val rawT = ((0f - bounds.top) / bounds.height).coerceIn(0f, 1f)
            val rawB = ((viewportSize.height.toFloat() - bounds.top) / bounds.height).coerceIn(0f, 1f)
            if (rawR - rawL > 0.04f && rawB - rawT > 0.04f) {
                val padX = (rawR - rawL) * 0.06f
                val padY = (rawB - rawT) * 0.06f
                val l = (rawL - padX).coerceIn(0f, 0.92f)
                val r = (rawR + padX).coerceIn(l + 0.08f, 1f)
                val t = (rawT - padY).coerceIn(0f, 0.92f)
                val b = (rawB + padY).coerceIn(t + 0.08f, 1f)
                NormalizedRect(l, t, r, b)
            } else null
        } else {
            PdfViewportTileMath.computeVisiblePageRegion(zoomScale, zoomOffsetX, zoomOffsetY, viewportSize)
        }
        if (displayRegion != null) {
            val crop = activeCropBounds
            val renderL = PdfCropCoordinateMapper.toFullX(displayRegion.left, crop)
            val renderT = PdfCropCoordinateMapper.toFullY(displayRegion.top, crop)
            val renderR = PdfCropCoordinateMapper.toFullX(displayRegion.right, crop)
            val renderB = PdfCropCoordinateMapper.toFullY(displayRegion.bottom, crop)
            val tileW = viewportSize.width.coerceIn(1080, 1800)
            val tile = renderer.renderRegion(
                pageIndex = pageIndex,
                normLeft = renderL,
                normTop = renderT,
                normRight = renderR,
                normBottom = renderB,
                targetWidth = tileW
            )
            if (tile != null) {
                zoomTileRegion = displayRegion
                zoomTileBitmap = tile
            }
        }
    }

    val needsSpans = isSelectionModeActive || pageSearchMatches.isNotEmpty()
    LaunchedEffect(uri, pageIndex, needsSpans) {
        val targetUri = uri ?: renderer.documentUri
        if (needsSpans && pageSpans.isEmpty() && targetUri != null && textExtractor != null) {
            pageSpans = textExtractor.extractPageSpans(targetUri, pageIndex)
        }
    }

    val searchMatchedSpans = remember(pageSpans, searchQuery, pageSearchMatches) {
        if (pageSearchMatches.isEmpty() || pageSpans.isEmpty() || searchQuery.isBlank()) emptyList()
        else {
            val hasExactOffsets = pageSpans.any { it.charEnd > 0 }
            if (hasExactOffsets) {
                pageSpans.filter { span ->
                    span.charStart >= 0 && pageSearchMatches.any { m ->
                        span.charEnd > m.startOffset && span.charStart < m.endOffset
                    }
                }
            } else {
                val snippets = pageSearchMatches.map { it.matchText }
                pageSpans.filter { span ->
                    snippets.any { snippet -> PdfSearchEngine.matchesToken(span.text, searchQuery, snippet) }
                }
            }
        }
    }

    val activeSearchMatchedSpans = remember(pageSpans, searchQuery, activeSearchMatch) {
        if (activeSearchMatch == null || pageSpans.isEmpty() || searchQuery.isBlank()) emptyList()
        else {
            val hasExactOffsets = pageSpans.any { it.charEnd > 0 }
            if (hasExactOffsets) {
                pageSpans.filter { span ->
                    span.charStart >= 0 && span.charEnd > activeSearchMatch.startOffset && span.charStart < activeSearchMatch.endOffset
                }
            } else {
                pageSpans.filter { span ->
                    PdfSearchEngine.matchesToken(span.text, searchQuery, activeSearchMatch.matchText)
                }
            }
        }
    }

    val colorFilter = remember(pageColorMode, contrastLevel) {
        buildPageColorMatrix(pageColorMode, contrastLevel)?.let { ColorFilter.colorMatrix(it) }
    }

    val isHorizontal = readingLayout == ReadingLayout.HORIZONTAL

    Box(
        modifier = if (isHorizontal) Modifier.fillMaxSize().background(cardBg) else Modifier.fillMaxWidth().background(cardBg),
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
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = androidx.compose.ui.res.stringResource(com.otium.lab.R.string.page_label, pageIndex + 1),
                    colorFilter = colorFilter,
                    contentScale = ContentScale.FillBounds,
                    filterQuality = FilterQuality.High,
                    modifier = Modifier.fillMaxSize()
                )
                val tileBmp = zoomTileBitmap
                val tileReg = zoomTileRegion
                if (tileBmp != null && !tileBmp.isRecycled && tileReg != null && zoomScale > 1.25f) {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val xOff = maxWidth * tileReg.left
                        val yOff = maxHeight * tileReg.top
                        val wFrac = (tileReg.right - tileReg.left).coerceIn(0.05f, 1f)
                        val hFrac = (tileReg.bottom - tileReg.top).coerceIn(0.05f, 1f)
                        Image(
                            bitmap = remember(tileBmp) { tileBmp.asImageBitmap() },
                            contentDescription = null,
                            colorFilter = colorFilter,
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .offset(x = xOff, y = yOff)
                                .width(maxWidth * wFrac)
                                .height(maxHeight * hFrac)
                        )
                    }
                }

                val displaySpans = remember(pageSpans, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) pageSpans else pageSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
                }
                val displayHighlights = remember(highlights, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) highlights else highlights.map { PdfCropCoordinateMapper.mapHighlightToDisplay(it, crop) }
                }
                val displaySearchMatches = remember(searchMatchedSpans, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) searchMatchedSpans else searchMatchedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
                }
                val displayActiveSearchMatches = remember(activeSearchMatchedSpans, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) activeSearchMatchedSpans else activeSearchMatchedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
                }
                val displaySelectedSpans = remember(selectedSpans, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) selectedSpans else selectedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
                }
                val displaySelectedHighlight = remember(selectedHighlight, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null || selectedHighlight == null) selectedHighlight
                    else PdfCropCoordinateMapper.mapHighlightToDisplay(selectedHighlight, crop)
                }
                val displayStrokes = remember(inkStrokes, activeCropBounds) {
                    val crop = activeCropBounds
                    if (crop == null) inkStrokes else inkStrokes.map { PdfCropCoordinateMapper.mapStrokeToDisplay(it, crop) }
                }

                if (!isInkModeActive) {
                    PdfTextSelectionOverlay(
                        pageIndex = pageIndex,
                        spans = displaySpans,
                        highlights = displayHighlights,
                        selectedSpans = displaySelectedSpans,
                        selectedHighlight = displaySelectedHighlight,
                        searchMatchedSpans = displaySearchMatches,
                        activeSearchMatchedSpans = displayActiveSearchMatches,
                        isSelectionModeActive = isSelectionModeActive,
                        isDarkPage = pageColorMode == PageColorMode.AMOLED_BLACK,
                        onSelectSpans = { mappedSpans ->
                            val crop = activeCropBounds
                            if (crop == null) {
                                onSelectSpans(mappedSpans)
                            } else {
                                // Map selected display spans back to full-page spans by matching text & order
                                val originals = mappedSpans.mapNotNull { ms ->
                                    pageSpans.firstOrNull { it.charStart == ms.charStart && it.lineIndex == ms.lineIndex && it.text == ms.text }
                                }
                                onSelectSpans(if (originals.isNotEmpty()) originals else mappedSpans)
                            }
                        },
                        onTapHighlight = { tappedDisplayHl ->
                            val originalHl = highlights.firstOrNull { it.id == tappedDisplayHl.id } ?: tappedDisplayHl
                            onTapHighlight(originalHl)
                        },
                        onClearSelection = onClearSelection,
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
                                    if (hitSpan != null) {
                                        onSelectSpans(listOf(hitSpan))
                                    } else if (loaded.isEmpty() && isSelectionModeActive) {
                                        Toast.makeText(context, context.getString(R.string.scanned_pdf_no_text), Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                PdfInkOverlay(
                    pageIndex = pageIndex,
                    strokes = displayStrokes,
                    isInkModeActive = isInkModeActive,
                    activeColorArgb = inkColorArgb,
                    activeWidthNorm = inkWidthNorm,
                    isEraserActive = isInkEraserActive,
                    onStrokeCompleted = { displayStroke ->
                        onStrokeCompleted(PdfCropCoordinateMapper.mapStrokeToFull(displayStroke, activeCropBounds))
                    },
                    onReplaceErasedStroke = { oldId, displayReplacements ->
                        val mappedBack = displayReplacements.map {
                            PdfCropCoordinateMapper.mapStrokeToFull(it, activeCropBounds)
                        }
                        onReplaceErasedStroke(oldId, mappedBack)
                    },
                    modifier = Modifier.fillMaxSize()
                )
                    }
                }
            }
        } else {
            val fallbackAspect = renderer.getAspectRatio(pageIndex)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(fallbackAspect)
                    .background(cardBg),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = androidx.compose.ui.res.stringResource(com.otium.lab.R.string.page_load_failed),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                        androidx.compose.material3.TextButton(onClick = { retryTick++ }) {
                            Text(text = androidx.compose.ui.res.stringResource(com.otium.lab.R.string.retry))
                        }
                    }
                }
            }
        }
    }
}
