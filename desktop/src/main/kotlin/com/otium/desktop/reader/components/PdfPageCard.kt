package com.otium.desktop.reader.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.shared.core.NormalizedCropRect
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.delay

@Composable
internal fun ProgressivePdfPageCard(
    filePath: String,
    pageIndex: Int,
    pageNumber: Int,
    totalPages: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    pageColorMode: PageColorMode,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean,
    isSelectionModeActive: Boolean,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
) {
    var bitmap by remember(filePath, pageNumber) { mutableStateOf<ImageBitmap?>(null) }
    var activeCrop by remember(filePath, pageNumber) { mutableStateOf<NormalizedCropRect?>(null) }
    var aspectRatio by remember(filePath, pageNumber) { mutableStateOf(1.414f) }

    LaunchedEffect(filePath, pageNumber) {
        aspectRatio = DesktopPdfBackendRegistry.activeBackend.getPageAspectRatio(filePath, pageIndex)
    }

    LaunchedEffect(filePath, pageNumber, effectiveScale, autoCropMargins) {
        if (autoCropMargins) {
            val crop = DesktopPdfBackendRegistry.activeBackend.detectPageCrop(filePath, pageIndex)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfBackendRegistry.activeBackend.renderRegion(filePath, pageIndex, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    activeCrop = crop
                    bitmap = it
                    return@LaunchedEffect
                }
            }
        }
        activeCrop = null
        if (bitmap == null) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex, dpi = 72f)?.let { bitmap = it }
        } else {
            delay(120)
        }
        val crispDpi = (150f * effectiveScale.coerceIn(0.8f, 2.4f)).coerceAtMost(360f)
        DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex, dpi = crispDpi)?.let { bitmap = it }
        if (pageIndex + 1 < totalPages) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex + 1, dpi = crispDpi)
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
            RenderedPageContent(
                bitmap = img,
                filePath = filePath,
                pageNumber = pageNumber,
                colorFilter = colorFilter,
                pageColorMode = pageColorMode,
                highlights = highlights,
                activeCrop = activeCrop,
                laserPoint = laserPoint,
                strings = strings,
                isSelectionModeActive = isSelectionModeActive,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                onDeleteHighlight = onDeleteHighlight,
                onUpdateHighlightColor = onUpdateHighlightColor,
                onEditHighlightNote = onEditHighlightNote
            )
        } else {
            Text("$pageNumber", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SinglePdfPageView(
    filePath: String,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    pageColorMode: PageColorMode,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean,
    isSelectionModeActive: Boolean,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var activeCrop by remember(filePath, currentPage) { mutableStateOf<NormalizedCropRect?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, effectiveScale, autoCropMargins) {
        isLoading = true
        if (autoCropMargins) {
            val crop = DesktopPdfBackendRegistry.activeBackend.detectPageCrop(filePath, currentPage - 1)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfBackendRegistry.activeBackend.renderRegion(filePath, currentPage - 1, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    activeCrop = crop
                    pageBitmap = it
                    isLoading = false
                    return@LaunchedEffect
                }
            }
        }
        activeCrop = null
        if (pageBitmap == null) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, currentPage - 1, dpi = 72f)?.let { pageBitmap = it }
        } else {
            delay(120)
        }
        val renderDpi = (150f * effectiveScale.coerceIn(0.8f, 2.4f)).coerceAtMost(360f)
        DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, currentPage - 1, dpi = renderDpi)?.let { pageBitmap = it }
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
                Box(modifier = Modifier.width(pageWidth).shadow(8.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
                    RenderedPageContent(
                        bitmap = img,
                        filePath = filePath,
                        pageNumber = currentPage,
                        colorFilter = colorFilter,
                        pageColorMode = pageColorMode,
                        highlights = highlights,
                        activeCrop = activeCrop,
                        laserPoint = laserPoint,
                        strings = strings,
                        isSelectionModeActive = isSelectionModeActive,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText,
                        onDeleteHighlight = onDeleteHighlight,
                        onUpdateHighlightColor = onUpdateHighlightColor,
                        onEditHighlightNote = onEditHighlightNote
                    )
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
private fun RenderedPageContent(
    bitmap: ImageBitmap,
    filePath: String,
    pageNumber: Int,
    colorFilter: ColorFilter?,
    pageColorMode: PageColorMode,
    highlights: List<DesktopHighlight>,
    activeCrop: NormalizedCropRect?,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    isSelectionModeActive: Boolean,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Image(
                bitmap = bitmap,
                contentDescription = strings.pageShort(pageNumber),
                contentScale = ContentScale.FillWidth,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxWidth()
            )
            val displayHighlights = remember(highlights, activeCrop) {
                if (activeCrop == null) highlights else highlights.map { PdfHighlightGeometry.mapHighlightToCrop(it, activeCrop) }
            }
            PageAnnotationsOverlay(
                highlights = displayHighlights,
                pageColorMode = pageColorMode,
                laserPoint = laserPoint,
                strings = strings,
                interactive = !isSelectionModeActive,
                onAddNoteWithText = onAddNoteWithText,
                onDeleteHighlight = onDeleteHighlight,
                onUpdateHighlightColor = onUpdateHighlightColor,
                onEditHighlightNote = onEditHighlightNote,
                modifier = Modifier.matchParentSize()
            )
            PdfPageSelectionOverlay(
                filePath = filePath,
                pageNumber = pageNumber,
                strings = strings,
                isSelectionModeActive = isSelectionModeActive,
                cropRect = activeCrop,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
