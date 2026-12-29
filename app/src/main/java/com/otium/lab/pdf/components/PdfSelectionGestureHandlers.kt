package com.otium.lab.pdf.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.components.PdfSelectionTapHandlers.findNearestSpanIndex
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfTextSpan
import kotlin.math.max
import kotlin.math.min

/**
 * Drag gesture helpers (handle dragging and highlight-mode selection dragging)
 * extracted from [PdfTextSelectionOverlay]; tap/long-press lives in [PdfSelectionTapHandlers].
 */
internal object PdfSelectionGestureHandlers {

    fun Modifier.pdfTapAndLongPress(
        pageIndex: Int,
        spans: List<PdfTextSpan>,
        highlights: List<PdfHighlight>,
        isSelectionModeActive: Boolean,
        selectedSpans: List<PdfTextSpan>,
        selectedHighlight: PdfHighlight?,
        haptic: HapticFeedback,
        onSelectSpans: (List<PdfTextSpan>) -> Unit,
        onTapHighlight: (PdfHighlight) -> Unit,
        onClearSelection: () -> Unit,
        onRequestSpansForLongPress: ((normX: Float, normY: Float) -> Unit)?,
        onNoSelectableText: (() -> Unit)?
    ): Modifier = with(PdfSelectionTapHandlers) {
        this@pdfTapAndLongPress.pdfTapAndLongPress(
            pageIndex, spans, highlights, isSelectionModeActive, selectedSpans, selectedHighlight,
            haptic, onSelectSpans, onTapHighlight, onClearSelection, onRequestSpansForLongPress, onNoSelectableText
        )
    }

    fun Modifier.pdfHandleDrag(
        orderedSpans: List<PdfTextSpan>,
        selectedSpans: List<PdfTextSpan>,
        isRtlSelection: Boolean,
        haptic: HapticFeedback,
        onSelectSpans: (List<PdfTextSpan>) -> Unit
    ): Modifier = pointerInput(orderedSpans, selectedSpans, isRtlSelection) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
            val first = selectedSpans.first()
            val last = selectedSpans.last()
            val startX = if (isRtlSelection) first.normRight else first.normLeft
            val endX = if (isRtlSelection) last.normLeft else last.normRight
            val startHandlePos = Offset(startX * size.width, first.normBottom * size.height)
            val endHandlePos = Offset(endX * size.width, last.normBottom * size.height)
            val hitRadius = 46.dp.toPx()
            val distStart = (down.position - startHandlePos).getDistance()
            val distEnd = (down.position - endHandlePos).getDistance()
            val draggingStartHandle = distStart <= hitRadius && distStart <= distEnd
            val draggingEndHandle = !draggingStartHandle && distEnd <= hitRadius
            if (!draggingStartHandle && !draggingEndHandle) return@awaitEachGesture

            val anchorStartIdx = orderedSpans.indexOf(first).coerceAtLeast(0)
            val anchorEndIdx = orderedSpans.indexOf(last).coerceAtLeast(anchorStartIdx)
            var lastRange = -1 to -1

            while (true) {
                val event = awaitPointerEvent()
                if (event.changes.count { it.pressed } >= 2) break
                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                if (change == null || !change.pressed) break
                change.consume()
                val normX = (change.position.x / size.width).coerceIn(0f, 1f)
                val normY = (change.position.y / size.height).coerceIn(0f, 1f)
                val targetIdx = findNearestSpanIndex(orderedSpans, normX, normY)
                if (targetIdx >= 0) {
                    val newStart = if (draggingStartHandle) min(targetIdx, anchorEndIdx) else anchorStartIdx
                    val newEnd = if (draggingEndHandle) max(targetIdx, anchorStartIdx) else anchorEndIdx
                    if (newStart to newEnd != lastRange) {
                        lastRange = newStart to newEnd
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelectSpans(orderedSpans.subList(newStart, newEnd + 1))
                    }
                }
            }
        }
    }

    fun Modifier.pdfSelectionModeDrag(
        orderedSpans: List<PdfTextSpan>,
        haptic: HapticFeedback,
        getDragStart: () -> Offset?,
        getDragCurrent: () -> Offset?,
        onDragBoundsChange: (Offset?, Offset?) -> Unit,
        onSelectSpans: (List<PdfTextSpan>) -> Unit,
        onNoSelectableText: (() -> Unit)?
    ): Modifier = pointerInput(orderedSpans) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
            val touchSlop = viewConfiguration.touchSlop
            var startedDrag = false
            var anchorSpanIdx = -1
            var lastRange = -1 to -1
            var localDragStart: Offset? = null
            var localDragCurrent: Offset? = null

            try {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } >= 2) break
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        if (startedDrag && anchorSpanIdx < 0) {
                            val s = localDragStart
                            val e = localDragCurrent
                            if (s != null && e != null) {
                                val rL = min(s.x, e.x) / size.width; val rR = max(s.x, e.x) / size.width
                                val rT = min(s.y, e.y) / size.height; val rB = max(s.y, e.y) / size.height
                                if ((rR - rL) > 0.015f || (rB - rT) > 0.015f) {
                                    val matched = orderedSpans.filter { it.intersects(rL, rT, rR, rB) }
                                    if (matched.isNotEmpty()) onSelectSpans(matched)
                                    else onNoSelectableText?.invoke()
                                }
                            }
                        }
                        break
                    }
                    if (!startedDrag) {
                        if ((change.position - down.position).getDistance() > touchSlop) {
                            startedDrag = true
                            localDragStart = down.position
                            localDragCurrent = change.position
                            if (orderedSpans.isEmpty()) onDragBoundsChange(localDragStart, localDragCurrent)
                            else {
                                val nx = (down.position.x / size.width).coerceIn(0f, 1f)
                                val ny = (down.position.y / size.height).coerceIn(0f, 1f)
                                anchorSpanIdx = findNearestSpanIndex(orderedSpans, nx, ny)
                                if (anchorSpanIdx >= 0) {
                                    lastRange = anchorSpanIdx to anchorSpanIdx
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSpans(listOf(orderedSpans[anchorSpanIdx]))
                                }
                            }
                            change.consume()
                        }
                    } else {
                        localDragCurrent = change.position
                        if (orderedSpans.isEmpty()) onDragBoundsChange(localDragStart, localDragCurrent)
                        change.consume()
                        if (anchorSpanIdx >= 0 && orderedSpans.isNotEmpty()) {
                            val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                            val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                            val currIdx = findNearestSpanIndex(orderedSpans, nx, ny)
                            if (currIdx >= 0) {
                                val from = min(anchorSpanIdx, currIdx)
                                val to = max(anchorSpanIdx, currIdx)
                                if (from to to != lastRange) {
                                    lastRange = from to to
                                    onSelectSpans(orderedSpans.subList(from, to + 1))
                                }
                            }
                        }
                    }
                }
            } finally {
                if (localDragStart != null) onDragBoundsChange(null, null)
            }
        }
    }
}
