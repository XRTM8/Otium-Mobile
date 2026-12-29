package com.otium.lab.pdf.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalHapticFeedback
import com.otium.lab.pdf.components.PdfHighlightCanvasRenderer.drawHighlights
import com.otium.lab.pdf.components.PdfHighlightCanvasRenderer.drawLineRects
import com.otium.lab.pdf.components.PdfSelectionGestureHandlers.pdfHandleDrag
import com.otium.lab.pdf.components.PdfSelectionGestureHandlers.pdfSelectionModeDrag
import com.otium.lab.pdf.components.PdfSelectionGestureHandlers.pdfTapAndLongPress
import com.otium.lab.pdf.components.PdfSelectionHandlesRenderer.drawDragMarquee
import com.otium.lab.pdf.components.PdfSelectionHandlesRenderer.drawSelectionHandles
import com.otium.lab.pdf.model.HighlightGeometry
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer

@Composable
fun PdfTextSelectionOverlay(
    pageIndex: Int,
    spans: List<PdfTextSpan>,
    highlights: List<PdfHighlight>,
    selectedSpans: List<PdfTextSpan>,
    selectedHighlight: PdfHighlight?,
    searchMatchedSpans: List<PdfTextSpan> = emptyList(),
    activeSearchMatchedSpans: List<PdfTextSpan> = emptyList(),
    isSelectionModeActive: Boolean,
    isDarkPage: Boolean = false,
    onSelectSpans: (List<PdfTextSpan>) -> Unit,
    onTapHighlight: (PdfHighlight) -> Unit,
    onClearSelection: () -> Unit,
    onRequestSpansForLongPress: ((normX: Float, normY: Float) -> Unit)? = null,
    onNoSelectableText: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var dragStartOffset by remember { mutableStateOf<Offset?>(null) }
    var dragCurrentOffset by remember { mutableStateOf<Offset?>(null) }

    val isRtlDocument = remember(spans) { spans.any { HighlightGeometry.isArabicText(it.text) } }
    val orderedSpans = remember(spans, isRtlDocument) {
        PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = isRtlDocument)
    }
    val mergedHighlights = remember(highlights) {
        highlights.map { it to HighlightGeometry.mergeBoundsIntoLines(it.bounds) }
    }
    val mergedSearchRects = remember(searchMatchedSpans) { HighlightGeometry.mergeSpansIntoLines(searchMatchedSpans) }
    val mergedActiveSearchRects = remember(activeSearchMatchedSpans) {
        HighlightGeometry.mergeSpansIntoLines(activeSearchMatchedSpans)
    }
    val mergedSelectionRects = remember(selectedSpans) { HighlightGeometry.mergeSpansIntoLines(selectedSpans) }
    val isRtlSelection = remember(selectedSpans) { selectedSpans.any { HighlightGeometry.isArabicText(it.text) } }

    val hasSelectedHighlightOnPage = remember(selectedHighlight, highlights) {
        selectedHighlight != null && highlights.any { it.id == selectedHighlight.id }
    }
    val selectionPulse = if (hasSelectedHighlightOnPage) {
        val transition = rememberInfiniteTransition(label = "highlightFocusPulse")
        val value by transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "highlightFocusAlpha"
        )
        value
    } else 1f

    Box(
        modifier = modifier
            .fillMaxSize()
            .pdfTapAndLongPress(
                pageIndex = pageIndex,
                spans = spans,
                highlights = highlights,
                isSelectionModeActive = isSelectionModeActive,
                selectedSpans = selectedSpans,
                selectedHighlight = selectedHighlight,
                haptic = haptic,
                onSelectSpans = onSelectSpans,
                onTapHighlight = onTapHighlight,
                onClearSelection = onClearSelection,
                onRequestSpansForLongPress = onRequestSpansForLongPress,
                onNoSelectableText = onNoSelectableText
            )
            .then(
                if (selectedSpans.isNotEmpty() && orderedSpans.isNotEmpty()) {
                    Modifier.pdfHandleDrag(
                        orderedSpans = orderedSpans,
                        selectedSpans = selectedSpans,
                        isRtlSelection = isRtlSelection,
                        haptic = haptic,
                        onSelectSpans = onSelectSpans
                    )
                } else Modifier
            )
            .then(
                if (isSelectionModeActive) {
                    Modifier.pdfSelectionModeDrag(
                        orderedSpans = orderedSpans,
                        haptic = haptic,
                        getDragStart = { dragStartOffset },
                        getDragCurrent = { dragCurrentOffset },
                        onDragBoundsChange = { s, e -> dragStartOffset = s; dragCurrentOffset = e },
                        onSelectSpans = onSelectSpans,
                        onNoSelectableText = onNoSelectableText
                    )
                } else Modifier
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawHighlights(
                mergedHighlights = mergedHighlights,
                selectedHighlightId = selectedHighlight?.id,
                isDarkPage = isDarkPage,
                selectionPulse = selectionPulse
            )
            drawLineRects(mergedSearchRects, Color(0xFFF59E0B).copy(alpha = 0.34f))
            drawLineRects(mergedActiveSearchRects, Color(0xFFEA580C).copy(alpha = 0.54f))
            drawLineRects(mergedSelectionRects, Color(0xFF38BDF8).copy(alpha = 0.36f))
            if (selectedSpans.isNotEmpty() && orderedSpans.isNotEmpty()) {
                drawSelectionHandles(
                    first = selectedSpans.first(),
                    last = selectedSpans.last(),
                    isRtlSelection = isRtlSelection,
                    isDarkPage = isDarkPage
                )
            }
            if (orderedSpans.isEmpty()) {
                drawDragMarquee(dragStartOffset, dragCurrentOffset)
            }
        }
    }
}
