package com.otium.lab.pdf.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.otium.lab.R
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.util.PdfCropCoordinateMapper

@Composable
internal fun PdfPageZoomTileLayer(
    tileBmp: Bitmap?,
    tileReg: NormalizedRect?,
    zoomScale: Float,
    colorFilter: ColorFilter?
) {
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
}

@Composable
internal fun PdfPageLoadPlaceholder(
    aspectRatio: Float,
    cardBg: Color,
    isLoading: Boolean,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio)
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
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    text = stringResource(R.string.page_load_failed),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp
                )
                TextButton(onClick = onRetry) {
                    Text(text = stringResource(R.string.retry))
                }
            }
        }
    }
}

@Composable
internal fun PdfPageAnnotationOverlays(
    pageIndex: Int,
    pageSpans: List<PdfTextSpan>,
    highlights: List<PdfHighlight>,
    inkStrokes: List<PdfInkStroke>,
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    searchMatchedSpans: List<PdfTextSpan>,
    activeSearchMatchedSpans: List<PdfTextSpan>,
    activeCropBounds: NormalizedRect?,
    isSelectionModeActive: Boolean,
    isDarkPage: Boolean,
    isInkModeActive: Boolean,
    inkColorArgb: Long,
    inkWidthNorm: Float,
    isInkEraserActive: Boolean,
    onSelectSpans: (List<PdfTextSpan>) -> Unit,
    onTapHighlight: (PdfHighlight) -> Unit,
    onClearSelection: () -> Unit,
    onNoSelectableText: (() -> Unit)?,
    onRequestSpansForLongPress: (Float, Float) -> Unit,
    onStrokeCompleted: (PdfInkStroke) -> Unit,
    onReplaceErasedStroke: (String, List<PdfInkStroke>) -> Unit
) {
    val crop = activeCropBounds
    val displaySpans = remember(pageSpans, crop) {
        if (crop == null) pageSpans else pageSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
    }
    val displayHighlights = remember(highlights, crop) {
        if (crop == null) highlights else highlights.map { PdfCropCoordinateMapper.mapHighlightToDisplay(it, crop) }
    }
    val displaySearchMatches = remember(searchMatchedSpans, crop) {
        if (crop == null) searchMatchedSpans else searchMatchedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
    }
    val displayActiveSearchMatches = remember(activeSearchMatchedSpans, crop) {
        if (crop == null) activeSearchMatchedSpans else activeSearchMatchedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
    }
    val displaySelectedSpans = remember(selectedSpans, crop) {
        if (crop == null) selectedSpans else selectedSpans.map { PdfCropCoordinateMapper.mapSpanToDisplay(it, crop) }
    }
    val displaySelectedHighlight = remember(selectedHighlight, crop) {
        if (crop == null || selectedHighlight == null) selectedHighlight
        else PdfCropCoordinateMapper.mapHighlightToDisplay(selectedHighlight, crop)
    }
    val displayStrokes = remember(inkStrokes, crop) {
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
            isDarkPage = isDarkPage,
            onSelectSpans = { mappedSpans ->
                if (crop == null) {
                    onSelectSpans(mappedSpans)
                } else {
                    val originals = mappedSpans.mapNotNull { ms ->
                        pageSpans.firstOrNull { it.charStart == ms.charStart && it.lineIndex == ms.lineIndex && it.text == ms.text }
                    }
                    onSelectSpans(if (originals.isNotEmpty()) originals else mappedSpans)
                }
            },
            onTapHighlight = { tappedDisplayHl ->
                onTapHighlight(highlights.firstOrNull { it.id == tappedDisplayHl.id } ?: tappedDisplayHl)
            },
            onClearSelection = onClearSelection,
            onNoSelectableText = onNoSelectableText,
            onRequestSpansForLongPress = onRequestSpansForLongPress,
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
            onStrokeCompleted(PdfCropCoordinateMapper.mapStrokeToFull(displayStroke, crop))
        },
        onReplaceErasedStroke = { oldId, displayReplacements ->
            onReplaceErasedStroke(oldId, displayReplacements.map { PdfCropCoordinateMapper.mapStrokeToFull(it, crop) })
        },
        modifier = Modifier.fillMaxSize()
    )
}
