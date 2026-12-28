package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.text.PdfTextExtractor

/**
 * Displays two PDF pages side-by-side for landscape / tablet Two-Page Spread mode.
 */
@Composable
fun PdfTwoPageSpreadItem(
    renderer: NativePdfRenderer,
    spreadIndex: Int,
    pageColorMode: PageColorMode,
    cardBg: Color,
    isHorizontalRtl: Boolean,
    uri: Uri,
    textExtractor: PdfTextExtractor,
    highlightsByPage: Map<Int, List<PdfHighlight>>,
    strokesByPage: Map<Int, List<PdfInkStroke>>,
    matchesByPage: Map<Int, List<PdfSearchMatch>>,
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    selectedPage: Int,
    searchQuery: String,
    activeSearchMatch: PdfSearchMatch? = null,
    renderTargetWidth: Int,
    zoomScale: Float = 1f,
    zoomOffsetX: Float = 0f,
    zoomOffsetY: Float = 0f,
    viewportSize: IntSize = IntSize.Zero,
    isSelectionModeActive: Boolean,
    isInkModeActive: Boolean,
    inkColorArgb: Long,
    inkWidthNorm: Float = 0.004f,
    isInkEraserActive: Boolean = false,
    cropMargins: Boolean,
    contrastLevel: Float = 1.0f,
    pageRotations: Map<Int, Int> = emptyMap(),
    onSelectSpans: (Int, List<PdfTextSpan>) -> Unit,
    onTapHighlight: (PdfHighlight) -> Unit,
    onClearSelection: () -> Unit,
    onStrokeCompleted: (PdfInkStroke) -> Unit,
    onReplaceErasedStroke: (String, List<PdfInkStroke>) -> Unit = { _, _ -> }
) {
    val firstPage = spreadIndex * 2
    val secondPage = firstPage + 1
    val hasSecond = secondPage < renderer.pageCount

    val leftPage = if (isHorizontalRtl && hasSecond) secondPage else firstPage
    val rightPage = if (isHorizontalRtl && hasSecond) firstPage else if (hasSecond) secondPage else -1

    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
            PdfPageItem(
                renderer = renderer,
                pageIndex = leftPage,
                pageColorMode = pageColorMode,
                cardBg = cardBg,
                readingLayout = ReadingLayout.HORIZONTAL,
                uri = uri,
                textExtractor = textExtractor,
                highlights = highlightsByPage[leftPage] ?: emptyList(),
                inkStrokes = strokesByPage[leftPage] ?: emptyList(),
                selectedSpans = if (selectedPage == leftPage) selectedSpans else emptyList(),
                selectedHighlight = if (selectedHighlight?.pageIndex == leftPage) selectedHighlight else null,
                searchQuery = searchQuery,
                pageSearchMatches = matchesByPage[leftPage] ?: emptyList(),
                activeSearchMatch = activeSearchMatch?.takeIf { it.pageIndex == leftPage },
                renderTargetWidth = (renderTargetWidth / 2).coerceAtLeast(720),
                zoomScale = zoomScale,
                zoomOffsetX = zoomOffsetX,
                zoomOffsetY = zoomOffsetY,
                viewportSize = viewportSize,
                isSelectionModeActive = isSelectionModeActive,
                isInkModeActive = isInkModeActive,
                inkColorArgb = inkColorArgb,
                inkWidthNorm = inkWidthNorm,
                isInkEraserActive = isInkEraserActive,
                cropMargins = cropMargins,
                contrastLevel = contrastLevel,
                rotationDegrees = pageRotations[leftPage] ?: 0,
                onSelectSpans = { spans -> onSelectSpans(leftPage, spans) },
                onTapHighlight = onTapHighlight,
                onClearSelection = onClearSelection,
                onStrokeCompleted = onStrokeCompleted,
                onReplaceErasedStroke = onReplaceErasedStroke
            )
        }
        if (rightPage >= 0) {
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .fillMaxHeight(0.92f)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            )
            Box(modifier = Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                PdfPageItem(
                    renderer = renderer,
                    pageIndex = rightPage,
                    pageColorMode = pageColorMode,
                    cardBg = cardBg,
                    readingLayout = ReadingLayout.HORIZONTAL,
                    uri = uri,
                    textExtractor = textExtractor,
                    highlights = highlightsByPage[rightPage] ?: emptyList(),
                    inkStrokes = strokesByPage[rightPage] ?: emptyList(),
                    selectedSpans = if (selectedPage == rightPage) selectedSpans else emptyList(),
                    selectedHighlight = if (selectedHighlight?.pageIndex == rightPage) selectedHighlight else null,
                    searchQuery = searchQuery,
                    pageSearchMatches = matchesByPage[rightPage] ?: emptyList(),
                    activeSearchMatch = activeSearchMatch?.takeIf { it.pageIndex == rightPage },
                    renderTargetWidth = (renderTargetWidth / 2).coerceAtLeast(720),
                    zoomScale = zoomScale,
                    zoomOffsetX = zoomOffsetX,
                    zoomOffsetY = zoomOffsetY,
                    viewportSize = viewportSize,
                    isSelectionModeActive = isSelectionModeActive,
                    isInkModeActive = isInkModeActive,
                    inkColorArgb = inkColorArgb,
                    inkWidthNorm = inkWidthNorm,
                    isInkEraserActive = isInkEraserActive,
                    cropMargins = cropMargins,
                    contrastLevel = contrastLevel,
                    rotationDegrees = pageRotations[rightPage] ?: 0,
                    onSelectSpans = { spans -> onSelectSpans(rightPage, spans) },
                    onTapHighlight = onTapHighlight,
                    onClearSelection = onClearSelection,
                    onStrokeCompleted = onStrokeCompleted,
                    onReplaceErasedStroke = onReplaceErasedStroke
                )
            }
        }
    }
}
