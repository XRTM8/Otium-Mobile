package com.otium.desktop.reader.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.DesktopPdfRenderer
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
@Composable
fun PdfPageCanvas(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    zoomScale: Float,
    pageColorMode: PageColorMode,
    viewLayout: DesktopViewLayout,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    onVisiblePageChange: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val colorFilter = remember(pageColorMode) {
        when (pageColorMode) {
            PageColorMode.NORMAL -> null
            PageColorMode.CREAM -> ColorFilter.colorMatrix(CreamTintMatrix)
            PageColorMode.DARK -> ColorFilter.colorMatrix(DarkInversionMatrix)
        }
    }

    val zoomModifier = Modifier.onPointerEvent(PointerEventType.Scroll) { event ->
        if (event.keyboardModifiers.isCtrlPressed) {
            val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
            if (delta < 0f) onZoomChange((zoomScale + 0.1f).coerceAtMost(2.5f))
            else if (delta > 0f) onZoomChange((zoomScale - 0.1f).coerceAtLeast(0.6f))
        }
    }

    when {
        viewLayout == DesktopViewLayout.CONTINUOUS && totalPages > 0 -> ContinuousPdfList(
            filePath = filePath,
            totalPages = totalPages,
            currentPage = currentPage,
            zoomScale = zoomScale,
            colorFilter = colorFilter,
            highlights = highlights,
            laserPoint = laserPoint,
            onVisiblePageChange = onVisiblePageChange,
            modifier = modifier.then(zoomModifier)
        )

        viewLayout == DesktopViewLayout.SPREAD && totalPages > 0 -> SpreadPdfView(
            filePath = filePath,
            totalPages = totalPages,
            currentPage = currentPage,
            zoomScale = zoomScale,
            colorFilter = colorFilter,
            highlights = highlights,
            laserPoint = laserPoint,
            modifier = modifier.then(zoomModifier)
        )

        else -> SinglePdfPageView(
            filePath = filePath,
            currentPage = currentPage,
            zoomScale = zoomScale,
            colorFilter = colorFilter,
            highlights = highlights.filter { it.page == currentPage },
            laserPoint = laserPoint,
            modifier = modifier.then(zoomModifier)
        )
    }
}

@Composable
private fun ContinuousPdfList(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    zoomScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    onVisiblePageChange: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
    var lastReported by remember(filePath) { mutableStateOf(currentPage) }

    LaunchedEffect(currentPage, filePath) {
        val targetIdx = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (targetIdx != lastReported - 1) {
            lastReported = currentPage
            listState.scrollToItem(targetIdx)
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex + 1 }
            .collect { visiblePage ->
                val clamped = visiblePage.coerceIn(1, totalPages)
                if (clamped != lastReported) {
                    lastReported = clamped
                    onVisiblePageChange(clamped)
                }
            }
    }

    val hScroll = rememberScrollState()
    val pageWidth = (700 * zoomScale).dp

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .horizontalScroll(hScroll),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(top = 20.dp, bottom = 92.dp, start = 24.dp, end = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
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
                    zoomScale = zoomScale,
                    colorFilter = colorFilter,
                    highlights = highlights.filter { it.page == pageNum },
                    laserPoint = if (pageNum == currentPage) laserPoint else null
                )
            }
        }
    }
}

@Composable
private fun SpreadPdfView(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    zoomScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    modifier: Modifier = Modifier
) {
    val leftPage = if (currentPage % 2 == 1) currentPage else (currentPage - 1).coerceAtLeast(1)
    val rightPage = if (leftPage + 1 <= totalPages) leftPage + 1 else null
    val pageWidth = (540 * zoomScale).dp
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(vScroll)
            .horizontalScroll(hScroll)
            .padding(top = 20.dp, bottom = 92.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
            ProgressivePdfPageCard(
                filePath = filePath,
                pageIndex = leftPage - 1,
                pageNumber = leftPage,
                totalPages = totalPages,
                pageWidth = pageWidth,
                zoomScale = zoomScale,
                colorFilter = colorFilter,
                highlights = highlights.filter { it.page == leftPage },
                laserPoint = if (currentPage == leftPage) laserPoint else null
            )
            if (rightPage != null) {
                ProgressivePdfPageCard(
                    filePath = filePath,
                    pageIndex = rightPage - 1,
                    pageNumber = rightPage,
                    totalPages = totalPages,
                    pageWidth = pageWidth,
                    zoomScale = zoomScale,
                    colorFilter = colorFilter,
                    highlights = highlights.filter { it.page == rightPage },
                    laserPoint = if (currentPage == rightPage) laserPoint else null
                )
            }
        }
    }
}

@Composable
private fun ProgressivePdfPageCard(
    filePath: String,
    pageIndex: Int,
    pageNumber: Int,
    totalPages: Int,
    pageWidth: Dp,
    zoomScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?
) {
    var bitmap by remember(filePath, pageNumber) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(filePath, pageNumber, zoomScale) {
        if (bitmap == null) {
            bitmap = DesktopPdfRenderer.renderPage(filePath, pageIndex, dpi = 72f)
        } else {
            delay(160)
        }
        val crispDpi = (145f * zoomScale.coerceIn(0.8f, 2.2f))
        DesktopPdfRenderer.renderPage(filePath, pageIndex, dpi = crispDpi)?.let { bitmap = it }
        if (pageIndex + 1 < totalPages) {
            DesktopPdfRenderer.renderPage(filePath, pageIndex + 1, dpi = crispDpi)
        }
    }

    Box(
        modifier = Modifier
            .width(pageWidth)
            .heightIn(min = (pageWidth.value * 1.35f).dp)
            .shadow(10.dp, RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = "Page $pageNumber",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxWidth()
            )
            PageAnnotationsOverlay(
                highlights = highlights,
                laserPoint = laserPoint,
                modifier = Modifier.matchParentSize()
            )
        } else {
            Text(
                text = "$pageNumber",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SinglePdfPageView(
    filePath: String,
    currentPage: Int,
    zoomScale: Float,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    modifier: Modifier = Modifier
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, zoomScale) {
        if (pageBitmap == null) {
            isLoading = true
            pageBitmap = DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = 72f)
        } else {
            delay(160)
        }
        val renderDpi = (150f * zoomScale.coerceIn(0.8f, 2.2f))
        DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = renderDpi)?.let { pageBitmap = it }
        isLoading = false
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(vScroll)
            .horizontalScroll(hScroll)
            .padding(top = 20.dp, bottom = 92.dp, start = 24.dp, end = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        val img = pageBitmap
        if (img != null) {
            Box(
                modifier = Modifier
                    .width((700 * zoomScale).dp)
                    .shadow(10.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
            ) {
                Image(
                    bitmap = img,
                    contentDescription = "Page $currentPage",
                    contentScale = ContentScale.FillWidth,
                    colorFilter = colorFilter,
                    modifier = Modifier.fillMaxWidth()
                )
                PageAnnotationsOverlay(
                    highlights = highlights,
                    laserPoint = laserPoint,
                    modifier = Modifier.matchParentSize()
                )
            }
        } else if (isLoading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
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
                color = Color(0x55FFD54F),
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
