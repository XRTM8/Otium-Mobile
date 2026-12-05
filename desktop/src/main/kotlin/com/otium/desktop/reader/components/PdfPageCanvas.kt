package com.otium.desktop.reader.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Alignment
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
    currentPage: Int,
    zoomScale: Float,
    pageColorMode: PageColorMode,
    onZoomChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, zoomScale) {
        if (pageBitmap != null) {
            delay(180)
        } else {
            isLoading = true
        }
        val renderDpi = (145f * zoomScale.coerceIn(0.8f, 2.2f))
        pageBitmap = DesktopPdfRenderer.renderPage(filePath, currentPage - 1, dpi = renderDpi)
        isLoading = false
    }

    val colorFilter = remember(pageColorMode) {
        when (pageColorMode) {
            PageColorMode.NORMAL -> null
            PageColorMode.CREAM -> ColorFilter.colorMatrix(CreamTintMatrix)
            PageColorMode.DARK -> ColorFilter.colorMatrix(DarkInversionMatrix)
        }
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPointerEvent(PointerEventType.Scroll) { event ->
                if (event.keyboardModifiers.isCtrlPressed) {
                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (delta < 0f) {
                        onZoomChange((zoomScale + 0.1f).coerceAtMost(2.5f))
                    } else if (delta > 0f) {
                        onZoomChange((zoomScale - 0.1f).coerceAtLeast(0.6f))
                    }
                }
            }
            .verticalScroll(vScroll)
            .horizontalScroll(hScroll)
            .padding(vertical = 20.dp, horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        val img = pageBitmap
        if (img != null) {
            val baseWidth = (680 * zoomScale).dp
            Image(
                bitmap = img,
                contentDescription = "Page $currentPage",
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier
                    .width(baseWidth)
                    .shadow(10.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
            )
        } else if (isLoading) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
    }
}
