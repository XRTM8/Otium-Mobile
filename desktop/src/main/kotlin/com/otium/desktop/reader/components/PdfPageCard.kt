package com.otium.desktop.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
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
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?,
    annotatedHighlightIds: Set<String> = emptySet()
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
                onEditHighlightNote = onEditHighlightNote,
                annotatedHighlightIds = annotatedHighlightIds
            )
        } else {
            Text("$pageNumber", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
