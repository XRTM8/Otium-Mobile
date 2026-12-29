package com.otium.lab.pdf.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import com.otium.lab.pdf.model.HighlightGeometry
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfTextSpan
import kotlin.math.hypot

/**
 * Tap, long-press, and nearest-span hit-testing helpers extracted from
 * [PdfSelectionGestureHandlers] to keep every UI file concise (<200 lines).
 */
internal object PdfSelectionTapHandlers {

    fun findNearestSpanIndex(orderedSpans: List<PdfTextSpan>, normX: Float, normY: Float): Int {
        if (orderedSpans.isEmpty()) return -1
        val exact = orderedSpans.indexOfFirst { it.contains(normX, normY) }
        if (exact >= 0) return exact
        var bestIdx = 0
        var bestDist = Float.MAX_VALUE
        orderedSpans.forEachIndexed { idx, s ->
            val cx = (s.normLeft + s.normRight) / 2f
            val cy = (s.normTop + s.normBottom) / 2f
            val d = hypot((normX - cx).toDouble(), ((normY - cy) * 1.5).toDouble()).toFloat()
            if (d < bestDist) {
                bestDist = d
                bestIdx = idx
            }
        }
        return bestIdx
    }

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
    ): Modifier = pointerInput(pageIndex, spans, highlights, isSelectionModeActive, selectedSpans, selectedHighlight) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (size.width <= 0 || size.height <= 0) return@awaitEachGesture
            val startOffset = down.position
            val touchSlop = viewConfiguration.touchSlop
            var movedTooFar = false
            var upOffset: Offset? = null

            val timedOut = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } >= 2 || event.changes.any { it.isConsumed }) {
                        movedTooFar = true
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                    if (change == null || !change.pressed) {
                        val tapPos = change?.position ?: startOffset
                        upOffset = tapPos
                        if ((tapPos - startOffset).getDistance() < touchSlop) {
                            val normX = tapPos.x / size.width
                            val normY = tapPos.y / size.height
                            val hitHighlight = highlights.firstOrNull { h ->
                                HighlightGeometry.hitTestHighlight(h, normX, normY)
                            }
                            val hasActiveSelection = selectedSpans.isNotEmpty() || selectedHighlight != null
                            if (hitHighlight != null) {
                                change?.consume()
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onTapHighlight(hitHighlight)
                            } else if (isSelectionModeActive) {
                                change?.consume()
                                val hitSpan = spans.firstOrNull { it.contains(normX, normY) }
                                if (hitSpan != null) {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelectSpans(listOf(hitSpan))
                                } else onClearSelection()
                            } else if (hasActiveSelection) {
                                change?.consume()
                                onClearSelection()
                            }
                        }
                        break
                    }
                    if ((change.position - startOffset).getDistance() > touchSlop) {
                        movedTooFar = true
                        break
                    }
                }
                false
            } ?: true

            if (timedOut && !movedTooFar && upOffset == null) {
                val normX = startOffset.x / size.width
                val normY = startOffset.y / size.height
                if (spans.isEmpty() && onRequestSpansForLongPress != null) {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestSpansForLongPress(normX, normY)
                } else {
                    val hitSpan = spans.firstOrNull { it.contains(normX, normY) }
                    if (hitSpan != null) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelectSpans(listOf(hitSpan))
                    } else onNoSelectableText?.invoke()
                }
            }
        }
    }
}
