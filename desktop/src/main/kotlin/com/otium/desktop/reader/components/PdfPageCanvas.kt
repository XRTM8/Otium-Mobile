package com.otium.desktop.reader.components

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
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.DesktopPdfRenderer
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
    continuousScroll: Boolean,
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

    if (continuousScroll && totalPages > 0) {
        ContinuousPdfList(
            filePath = filePath,
            totalPages = totalPages,
            currentPage = currentPage,
            zoomScale = zoomScale,
            colorFilter = colorFilter,
            onVisiblePageChange = onVisiblePageChange,
            modifier = modifier.then(zoomModifier)
        )
    } else {
        SinglePdfPageView(
            filePath = filePath,
            currentPage = currentPage,
            zoomScale = zoomScale,
            colorFilter = colorFilter,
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
                var bitmap by remember(filePath, pageNum) { mutableStateOf<ImageBitmap?>(null) }

                LaunchedEffect(filePath, pageNum, zoomScale) {
                    if (bitmap != null) delay(180)
                    val renderDpi = (140f * zoomScale.coerceIn(0.8f, 2.2f))
                    bitmap = DesktopPdfRenderer.renderPage(filePath, index, dpi = renderDpi)
                    if (index + 1 < totalPages) {
                        DesktopPdfRenderer.renderPage(filePath, index + 1, dpi = renderDpi)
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
                            contentDescription = "Page $pageNum",
                            contentScale = ContentScale.FillWidth,
                            colorFilter = colorFilter,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "$pageNum",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SinglePdfPageView(
    filePath: String,
    currentPage: Int,
    zoomScale: Float,
    colorFilter: ColorFilter?,
    modifier: Modifier = Modifier
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, zoomScale) {
        if (pageBitmap != null) delay(180) else isLoading = true
        val renderDpi = (145f * zoomScale.coerceIn(0.8f, 2.2f))
        pageBitmap = DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = renderDpi)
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
            Image(
                bitmap = img,
                contentDescription = "Page $currentPage",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier
                    .width((700 * zoomScale).dp)
                    .shadow(10.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
            )
        } else if (isLoading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}
