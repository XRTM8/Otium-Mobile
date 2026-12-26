package com.otium.desktop.reader.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.model.ZoomFitMode
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.delay

private val DarkInversionMatrix = ColorMatrix(
    floatArrayOf(
        -0.88f, 0f, 0f, 0f, 235f,
        0f, -0.88f, 0f, 0f, 235f,
        0f, 0f, -0.88f, 0f, 235f,
        0f, 0f, 0f, 1f, 0f
    )
)

private val CreamTintMatrix = ColorMatrix(
    floatArrayOf(
        0.98f, 0f, 0f, 0f, 0f,
        0f, 0.94f, 0f, 0f, 0f,
        0f, 0f, 0.85f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
)

@OptIn(ExperimentalComposeUiApi::class)
internal fun pageColorFilterFor(pageColorMode: PageColorMode): ColorFilter? = when (pageColorMode) {
    PageColorMode.NORMAL -> null
    PageColorMode.CREAM -> ColorFilter.colorMatrix(CreamTintMatrix)
    PageColorMode.DARK -> ColorFilter.colorMatrix(DarkInversionMatrix)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PdfPageCanvas(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    zoomScale: Float,
    zoomFitMode: ZoomFitMode,
    pageColorMode: PageColorMode,
    viewLayout: DesktopViewLayout,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    onVisiblePageChange: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onFitModeChange: (ZoomFitMode) -> Unit,
    onOpenPageText: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onPrintDocument: () -> Unit,
    onToggleFocusMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colorFilter = remember(pageColorMode) { pageColorFilterFor(pageColorMode) }

    var aspectRatio by remember(filePath, currentPage) { mutableStateOf(1.414f) }
    LaunchedEffect(filePath, currentPage) {
        aspectRatio = DesktopPdfRenderer.getPageAspectRatio(filePath, (currentPage - 1).coerceAtLeast(0))
    }

    var contextMenuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary) contextMenuOpen = true
            }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                if (event.keyboardModifiers.isCtrlPressed) {
                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (delta < 0f) onZoomChange((zoomScale + 0.1f).coerceAtMost(2.5f))
                    else if (delta > 0f) onZoomChange((zoomScale - 0.1f).coerceAtLeast(0.5f))
                }
            }
    ) {
        val availableWidth = (maxWidth - 64.dp).coerceAtLeast(320.dp)
        val availableHeight = (maxHeight - 48.dp).coerceAtLeast(320.dp)

        val singlePageWidth: Dp = when (zoomFitMode) {
            ZoomFitMode.FIT_WIDTH -> availableWidth.coerceAtMost(1120.dp)
            ZoomFitMode.FIT_PAGE -> (availableHeight / aspectRatio).coerceIn(280.dp, availableWidth)
            ZoomFitMode.CUSTOM -> (720f * zoomScale).dp
        }
        val spreadPageWidth: Dp = when (zoomFitMode) {
            ZoomFitMode.FIT_WIDTH -> ((availableWidth - 16.dp) / 2f).coerceIn(260.dp, 680.dp)
            ZoomFitMode.FIT_PAGE -> (availableHeight / aspectRatio).coerceIn(240.dp, (availableWidth - 16.dp) / 2f)
            ZoomFitMode.CUSTOM -> (540f * zoomScale).dp
        }

        val effectiveScale = (singlePageWidth.value / 720f).coerceIn(0.6f, 2.4f)

        when {
            viewLayout == DesktopViewLayout.CONTINUOUS && totalPages > 0 -> ContinuousPdfList(
                filePath = filePath,
                totalPages = totalPages,
                currentPage = currentPage,
                pageWidth = singlePageWidth,
                effectiveScale = effectiveScale,
                colorFilter = colorFilter,
                highlights = highlights,
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                onVisiblePageChange = onVisiblePageChange
            )

            viewLayout == DesktopViewLayout.SPREAD && totalPages > 0 -> SpreadPdfView(
                filePath = filePath,
                totalPages = totalPages,
                currentPage = currentPage,
                pageWidth = spreadPageWidth,
                effectiveScale = (spreadPageWidth.value / 540f).coerceIn(0.6f, 2.2f),
                colorFilter = colorFilter,
                highlights = highlights,
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText
            )

            else -> SinglePdfPageView(
                filePath = filePath,
                currentPage = currentPage,
                pageWidth = singlePageWidth,
                effectiveScale = effectiveScale,
                colorFilter = colorFilter,
                highlights = highlights.filter { it.page == currentPage },
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText
            )
        }

        DropdownMenu(expanded = contextMenuOpen, onDismissRequest = { contextMenuOpen = false }) {
            DropdownMenuItem(text = { Text(strings.fitWidth) }, onClick = { contextMenuOpen = false; onFitModeChange(ZoomFitMode.FIT_WIDTH) })
            DropdownMenuItem(text = { Text(strings.fitPage) }, onClick = { contextMenuOpen = false; onFitModeChange(ZoomFitMode.FIT_PAGE) })
            DropdownMenuItem(text = { Text(strings.zoomIn) }, onClick = { contextMenuOpen = false; onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) })
            DropdownMenuItem(text = { Text(strings.zoomOut) }, onClick = { contextMenuOpen = false; onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.5f)) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(strings.copyPageText) }, onClick = { contextMenuOpen = false; onOpenPageText() })
            DropdownMenuItem(text = { Text(strings.addBookmark) }, onClick = { contextMenuOpen = false; onToggleBookmark() })
            DropdownMenuItem(text = { Text(strings.addNote) }, onClick = { contextMenuOpen = false; onOpenNoteDialog() })
            DropdownMenuItem(text = { Text(strings.printDocument) }, onClick = { contextMenuOpen = false; onPrintDocument() })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(strings.focusMode) }, onClick = { contextMenuOpen = false; onToggleFocusMode() })
        }
    }
}

@Composable
private fun ContinuousPdfList(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onVisiblePageChange: (Int) -> Unit
) {
    val listState = key(filePath) {
        rememberLazyListState(initialFirstVisibleItemIndex = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
    }
    var lastReported by remember(filePath) { mutableStateOf(currentPage) }
    val currentTotalPages by rememberUpdatedState(totalPages)
    val currentOnVisiblePageChange by rememberUpdatedState(onVisiblePageChange)

    LaunchedEffect(currentPage, filePath) {
        val targetIdx = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (targetIdx != lastReported - 1) {
            lastReported = currentPage
            listState.scrollToItem(targetIdx)
        }
    }

    LaunchedEffect(listState, filePath) {
        snapshotFlow { listState.firstVisibleItemIndex + 1 }
            .collect { visiblePage ->
                val clamped = visiblePage.coerceIn(1, currentTotalPages.coerceAtLeast(1))
                if (clamped != lastReported) {
                    lastReported = clamped
                    currentOnVisiblePageChange(clamped)
                }
            }
    }

    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().horizontalScroll(hScroll),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 18.dp, bottom = 48.dp, start = 24.dp, end = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxHeight().widthIn(min = pageWidth + 48.dp)
            ) {
                items(totalPages, key = { it }) { index ->
                    val pageNum = index + 1
                    ProgressivePdfPageCard(
                        filePath = filePath,
                        pageIndex = index,
                        pageNumber = pageNum,
                        totalPages = totalPages,
                        pageWidth = pageWidth,
                        effectiveScale = effectiveScale,
                        colorFilter = colorFilter,
                        highlights = highlights.filter { it.page == pageNum },
                        laserPoint = if (pageNum == currentPage) laserPoint else null,
                        strings = strings,
                        autoCropMargins = autoCropMargins,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText
                    )
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp, top = 4.dp, bottom = 4.dp)
        )
        HorizontalScrollbar(
            adapter = rememberScrollbarAdapter(hScroll),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun SpreadPdfView(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit
) {
    val firstPage = if (currentPage % 2 == 1) currentPage else (currentPage - 1).coerceAtLeast(1)
    val secondPage = if (firstPage + 1 <= totalPages) firstPage + 1 else null
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(vScroll).horizontalScroll(hScroll).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                ProgressivePdfPageCard(
                    filePath = filePath,
                    pageIndex = firstPage - 1,
                    pageNumber = firstPage,
                    totalPages = totalPages,
                    pageWidth = pageWidth,
                    effectiveScale = effectiveScale,
                    colorFilter = colorFilter,
                    highlights = highlights.filter { it.page == firstPage },
                    laserPoint = if (currentPage == firstPage) laserPoint else null,
                    strings = strings,
                    autoCropMargins = autoCropMargins,
                    onAddHighlights = onAddHighlights,
                    onAddNoteWithText = onAddNoteWithText
                )
                if (secondPage != null) {
                    ProgressivePdfPageCard(
                        filePath = filePath,
                        pageIndex = secondPage - 1,
                        pageNumber = secondPage,
                        totalPages = totalPages,
                        pageWidth = pageWidth,
                        effectiveScale = effectiveScale,
                        colorFilter = colorFilter,
                        highlights = highlights.filter { it.page == secondPage },
                        laserPoint = if (currentPage == secondPage) laserPoint else null,
                        strings = strings,
                        autoCropMargins = autoCropMargins,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText
                    )
                }
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(vScroll), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        HorizontalScrollbar(adapter = rememberScrollbarAdapter(hScroll), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp))
    }
}

@Composable
private fun ProgressivePdfPageCard(
    filePath: String,
    pageIndex: Int,
    pageNumber: Int,
    totalPages: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit
) {
    var bitmap by remember(filePath, pageNumber) { mutableStateOf<ImageBitmap?>(null) }
    var aspectRatio by remember(filePath, pageNumber) { mutableStateOf(1.414f) }

    LaunchedEffect(filePath, pageNumber) {
        aspectRatio = DesktopPdfRenderer.getPageAspectRatio(filePath, pageIndex)
    }

    LaunchedEffect(filePath, pageNumber, effectiveScale, autoCropMargins) {
        if (autoCropMargins) {
            val crop = DesktopPdfRenderer.detectPageCrop(filePath, pageIndex)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfRenderer.renderRegion(filePath, pageIndex, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    bitmap = it
                    return@LaunchedEffect
                }
            }
        }
        if (bitmap == null) {
            bitmap = DesktopPdfRenderer.renderPage(filePath, pageIndex, dpi = 72f)
        } else {
            delay(140)
        }
        val crispDpi = (145f * effectiveScale.coerceIn(0.8f, 2.2f))
        DesktopPdfRenderer.renderPage(filePath, pageIndex, dpi = crispDpi)?.let { bitmap = it }
        if (pageIndex + 1 < totalPages) {
            DesktopPdfRenderer.renderPage(filePath, pageIndex + 1, dpi = crispDpi)
        }
    }

    Box(
        modifier = Modifier
            .width(pageWidth)
            .heightIn(min = (pageWidth.value * aspectRatio).dp)
            .shadow(8.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
    val img = bitmap
    if (img != null) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    bitmap = img,
                    contentDescription = strings.pageShort(pageNumber),
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxWidth()
                )
                if (effectiveScale > 1.75f) {
                    HighZoomTileOverlay(
                        filePath = filePath,
                        pageIndex = pageIndex,
                        effectiveScale = effectiveScale,
                        colorFilter = colorFilter,
                        modifier = Modifier.matchParentSize()
                    )
                }
                PageAnnotationsOverlay(highlights = highlights, laserPoint = laserPoint, modifier = Modifier.matchParentSize())
                PdfPageSelectionOverlay(
                    filePath = filePath,
                    pageNumber = pageNumber,
                    strings = strings,
                    onAddHighlights = onAddHighlights,
                    onAddNoteWithText = onAddNoteWithText,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    } else {
        Text("$pageNumber", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    }
}

@Composable
private fun SinglePdfPageView(
    filePath: String,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, effectiveScale, autoCropMargins) {
        isLoading = true
        if (autoCropMargins) {
            val crop = DesktopPdfRenderer.detectPageCrop(filePath, currentPage - 1)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfRenderer.renderRegion(filePath, currentPage - 1, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    pageBitmap = it
                    isLoading = false
                    return@LaunchedEffect
                }
            }
        }
        val quick = DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = 72f)
        if (quick != null) pageBitmap = quick
        val renderDpi = (150f * effectiveScale.coerceIn(0.8f, 2.2f))
        DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = renderDpi)?.let { pageBitmap = it }
        isLoading = false
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(vScroll).horizontalScroll(hScroll).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            val img = pageBitmap
            if (img != null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(modifier = Modifier.width(pageWidth).shadow(8.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
                        Image(bitmap = img, contentDescription = strings.pageShort(currentPage), contentScale = ContentScale.FillWidth, colorFilter = colorFilter, modifier = Modifier.fillMaxWidth())
                        if (effectiveScale > 1.75f) {
                            HighZoomTileOverlay(
                                filePath = filePath,
                                pageIndex = currentPage - 1,
                                effectiveScale = effectiveScale,
                                colorFilter = colorFilter,
                                modifier = Modifier.matchParentSize()
                            )
                        }
                        PageAnnotationsOverlay(highlights = highlights, laserPoint = laserPoint, modifier = Modifier.matchParentSize())
                        PdfPageSelectionOverlay(
                            filePath = filePath,
                            pageNumber = currentPage,
                            strings = strings,
                            onAddHighlights = onAddHighlights,
                            onAddNoteWithText = onAddNoteWithText,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            } else if (isLoading) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(vScroll), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        HorizontalScrollbar(adapter = rememberScrollbarAdapter(hScroll), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp))
    }
}

@Composable
private fun HighZoomTileOverlay(
    filePath: String,
    pageIndex: Int,
    effectiveScale: Float,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    val tileWidthPx = (800f * effectiveScale.coerceIn(1.75f, 3.0f) * 0.65f).toInt().coerceIn(768, 1536)
    var tl by remember(filePath, pageIndex, tileWidthPx) { mutableStateOf<ImageBitmap?>(null) }
    var tr by remember(filePath, pageIndex, tileWidthPx) { mutableStateOf<ImageBitmap?>(null) }
    var bl by remember(filePath, pageIndex, tileWidthPx) { mutableStateOf<ImageBitmap?>(null) }
    var br by remember(filePath, pageIndex, tileWidthPx) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(filePath, pageIndex, tileWidthPx) {
        delay(180)
        tl = DesktopPdfRenderer.renderRegion(filePath, pageIndex, 0f, 0f, 0.5f, 0.5f, tileWidthPx)
        tr = DesktopPdfRenderer.renderRegion(filePath, pageIndex, 0.5f, 0f, 1f, 0.5f, tileWidthPx)
        bl = DesktopPdfRenderer.renderRegion(filePath, pageIndex, 0f, 0.5f, 0.5f, 1f, tileWidthPx)
        br = DesktopPdfRenderer.renderRegion(filePath, pageIndex, 0.5f, 0.5f, 1f, 1f, tileWidthPx)
    }

    if (tl != null || tr != null || bl != null || br != null) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Column(modifier = modifier) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        tl?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = colorFilter, modifier = Modifier.fillMaxSize()) }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        tr?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = colorFilter, modifier = Modifier.fillMaxSize()) }
                    }
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        bl?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = colorFilter, modifier = Modifier.fillMaxSize()) }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        br?.let { Image(bitmap = it, contentDescription = null, contentScale = ContentScale.FillBounds, colorFilter = colorFilter, modifier = Modifier.fillMaxSize()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageAnnotationsOverlay(
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty() && laserPoint == null) return
    Canvas(modifier = modifier) {
        highlights.forEach { hl ->
            drawRect(
                color = Color(OtiumHighlightColor.fromHex(hl.colorHex).fillArgb),
                topLeft = Offset(hl.xFraction * size.width, hl.yFraction * size.height),
                size = Size(hl.wFraction * size.width, hl.hFraction * size.height)
            )
        }
        laserPoint?.let { pt ->
            val center = Offset(pt.x.coerceIn(0f, 1f) * size.width, pt.y.coerceIn(0f, 1f) * size.height)
            drawCircle(color = Color(0x44FF1744), radius = 18f, center = center)
            drawCircle(color = Color(0xFFFF1744), radius = 7f, center = center)
        }
    }
}
