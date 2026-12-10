package com.otium.lab.pdf.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.model.HighlightStyle
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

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
    var dragStartOffset by remember { mutableStateOf<Offset?>(null) }
    var dragCurrentOffset by remember { mutableStateOf<Offset?>(null) }

    val orderedSpans = remember(spans) {
        val hasArabic = spans.any { s -> s.text.any { it in '\u0600'..'\u06FF' } }
        PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = hasArabic)
    }

    fun findNearestSpanIndex(normX: Float, normY: Float): Int {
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(pageIndex, spans, highlights, isSelectionModeActive, selectedSpans, selectedHighlight) {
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
                            if (event.changes.any { it.isConsumed }) {
                                movedTooFar = true
                                break
                            }
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                upOffset = change?.position ?: startOffset
                                // Only consume the tap if it actually hits a highlight or selection UI is active
                                val tapPos = upOffset!!
                                if ((tapPos - startOffset).getDistance() < touchSlop) {
                                    val normX = tapPos.x / size.width
                                    val normY = tapPos.y / size.height
                                    val hitHighlight = highlights.firstOrNull { h ->
                                        h.bounds.any { b -> normX in b.left..b.right && normY in b.top..b.bottom }
                                    }
                                    val hasActiveSelection = selectedSpans.isNotEmpty() || selectedHighlight != null
                                    if (hitHighlight != null) {
                                        change?.consume()
                                        onTapHighlight(hitHighlight)
                                    } else if (isSelectionModeActive) {
                                        change?.consume()
                                        val hitSpan = spans.firstOrNull { it.contains(normX, normY) }
                                        if (hitSpan != null) onSelectSpans(listOf(hitSpan)) else onClearSelection()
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
                            onRequestSpansForLongPress(normX, normY)
                        } else {
                            val hitSpan = spans.firstOrNull { it.contains(normX, normY) }
                            if (hitSpan != null) onSelectSpans(listOf(hitSpan))
                            else onNoSelectableText?.invoke()
                        }
                    }
                }
            }
            .then(
                if (selectedSpans.isNotEmpty() && orderedSpans.isNotEmpty()) {
                    Modifier.pointerInput(orderedSpans, selectedSpans) {
                        var draggingStartHandle = false
                        var draggingEndHandle = false
                        var anchorStartIdx = 0
                        var anchorEndIdx = 0
                        val isRtlSelection = selectedSpans.any { s -> s.text.any { it in '\u0600'..'\u06FF' } }
                        detectDragGestures(
                            onDragStart = { start ->
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                val first = selectedSpans.first()
                                val last = selectedSpans.last()
                                val startX = if (isRtlSelection) first.normRight else first.normLeft
                                val endX = if (isRtlSelection) last.normLeft else last.normRight
                                val startHandlePos = Offset(startX * size.width, first.normBottom * size.height)
                                val endHandlePos = Offset(endX * size.width, last.normBottom * size.height)
                                val hitRadius = 42.dp.toPx()
                                val distStart = (start - startHandlePos).getDistance()
                                val distEnd = (start - endHandlePos).getDistance()
                                anchorStartIdx = orderedSpans.indexOf(first).coerceAtLeast(0)
                                anchorEndIdx = orderedSpans.indexOf(last).coerceAtLeast(anchorStartIdx)
                                when {
                                    distStart <= hitRadius && distStart <= distEnd -> draggingStartHandle = true
                                    distEnd <= hitRadius -> draggingEndHandle = true
                                }
                            },
                            onDragEnd = { draggingStartHandle = false; draggingEndHandle = false },
                            onDragCancel = { draggingStartHandle = false; draggingEndHandle = false },
                            onDrag = { change, _ ->
                                if (!draggingStartHandle && !draggingEndHandle) return@detectDragGestures
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                change.consume()
                                val normX = (change.position.x / size.width).coerceIn(0f, 1f)
                                val normY = (change.position.y / size.height).coerceIn(0f, 1f)
                                val targetIdx = findNearestSpanIndex(normX, normY)
                                if (targetIdx >= 0) {
                                    val newStart = if (draggingStartHandle) min(targetIdx, anchorEndIdx) else anchorStartIdx
                                    val newEnd = if (draggingEndHandle) max(targetIdx, anchorStartIdx) else anchorEndIdx
                                    onSelectSpans(orderedSpans.subList(newStart, newEnd + 1))
                                }
                            }
                        )
                    }
                } else Modifier
            )
            .then(
                if (isSelectionModeActive) {
                    Modifier.pointerInput(orderedSpans) {
                        var anchorSpanIdx = -1
                        detectDragGestures(
                            onDragStart = { start ->
                                dragStartOffset = start
                                dragCurrentOffset = start
                                if (size.width > 0 && size.height > 0 && orderedSpans.isNotEmpty()) {
                                    val nx = (start.x / size.width).coerceIn(0f, 1f)
                                    val ny = (start.y / size.height).coerceIn(0f, 1f)
                                    anchorSpanIdx = findNearestSpanIndex(nx, ny)
                                    if (anchorSpanIdx >= 0) {
                                        onSelectSpans(listOf(orderedSpans[anchorSpanIdx]))
                                    }
                                }
                            },
                            onDragEnd = {
                                if (anchorSpanIdx < 0) {
                                    val s = dragStartOffset; val e = dragCurrentOffset
                                    if (s != null && e != null && size.width > 0 && size.height > 0) {
                                        val rL = min(s.x, e.x) / size.width; val rR = max(s.x, e.x) / size.width
                                        val rT = min(s.y, e.y) / size.height; val rB = max(s.y, e.y) / size.height
                                        if ((rR - rL) > 0.015f || (rB - rT) > 0.015f) {
                                            val matched = orderedSpans.filter { it.intersects(rL, rT, rR, rB) }
                                            if (matched.isNotEmpty()) onSelectSpans(matched)
                                            else onNoSelectableText?.invoke()
                                        }
                                    }
                                }
                                anchorSpanIdx = -1
                                dragStartOffset = null; dragCurrentOffset = null
                            },
                            onDragCancel = {
                                anchorSpanIdx = -1
                                dragStartOffset = null; dragCurrentOffset = null
                            },
                            onDrag = { change, _ ->
                                dragCurrentOffset = change.position
                                change.consume()
                                if (anchorSpanIdx >= 0 && size.width > 0 && size.height > 0 && orderedSpans.isNotEmpty()) {
                                    val nx = (change.position.x / size.width).coerceIn(0f, 1f)
                                    val ny = (change.position.y / size.height).coerceIn(0f, 1f)
                                    val currIdx = findNearestSpanIndex(nx, ny)
                                    if (currIdx >= 0) {
                                        val from = min(anchorSpanIdx, currIdx)
                                        val to = max(anchorSpanIdx, currIdx)
                                        onSelectSpans(orderedSpans.subList(from, to + 1))
                                    }
                                }
                            }
                        )
                    }
                } else Modifier
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            // 1. Draw saved highlights (boost gold brightness on dark AMOLED pages so yellow stays golden)
            highlights.forEach { highlight ->
                val baseColor = if (isDarkPage && highlight.colorArgb == 0xFFFACC15L) {
                    Color(0xFFFDE047L)
                } else {
                    Color(highlight.colorArgb)
                }
                val fillColor = baseColor.copy(alpha = if (isDarkPage) 0.40f else 0.34f)
                val lineColor = baseColor.copy(alpha = 0.92f)
                highlight.bounds.forEach { b ->
                    val left = b.left * canvasWidth; val top = b.top * canvasHeight
                    val width = (b.right - b.left) * canvasWidth; val height = (b.bottom - b.top) * canvasHeight
                    when (highlight.style) {
                        HighlightStyle.HIGHLIGHT -> drawRoundRect(
                            color = fillColor, topLeft = Offset(left, top), size = Size(width, height),
                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                        )
                        HighlightStyle.UNDERLINE -> {
                            val y = top + height - 1.dp.toPx()
                            drawLine(
                                color = lineColor,
                                start = Offset(left, y),
                                end = Offset(left + width, y),
                                strokeWidth = 2.2.dp.toPx()
                            )
                        }
                        HighlightStyle.STRIKETHROUGH -> {
                            val y = top + height * 0.52f
                            drawLine(
                                color = lineColor,
                                start = Offset(left, y),
                                end = Offset(left + width, y),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }
            }

            // 1.5 Draw search match highlights (distinguish active match from other matches)
            val searchColor = Color(0xFFF59E0B).copy(alpha = 0.36f)
            searchMatchedSpans.forEach { span ->
                val left = span.normLeft * canvasWidth; val top = span.normTop * canvasHeight
                val width = (span.normRight - span.normLeft) * canvasWidth; val height = (span.normBottom - span.normTop) * canvasHeight
                drawRoundRect(
                    color = searchColor, topLeft = Offset(left, top), size = Size(width, height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            val activeSearchColor = Color(0xFFEA580C).copy(alpha = 0.56f)
            activeSearchMatchedSpans.forEach { span ->
                val left = span.normLeft * canvasWidth; val top = span.normTop * canvasHeight
                val width = (span.normRight - span.normLeft) * canvasWidth; val height = (span.normBottom - span.normTop) * canvasHeight
                drawRoundRect(
                    color = activeSearchColor, topLeft = Offset(left, top), size = Size(width, height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }

            // 2. Draw currently selected text spans + draggable selection handles
            val selectionColor = Color(0xFF38BDF8).copy(alpha = 0.40f)
            selectedSpans.forEach { span ->
                val left = span.normLeft * canvasWidth; val top = span.normTop * canvasHeight
                val width = (span.normRight - span.normLeft) * canvasWidth; val height = (span.normBottom - span.normTop) * canvasHeight

                drawRoundRect(
                    color = selectionColor, topLeft = Offset(left, top), size = Size(width, height),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
            if (selectedSpans.isNotEmpty() && orderedSpans.isNotEmpty()) {
                val handleColor = Color(0xFF0284C7)
                val isRtlSelection = selectedSpans.any { s -> s.text.any { it in '\u0600'..'\u06FF' } }
                val first = selectedSpans.first()
                val last = selectedSpans.last()
                val handleRadius = 7.dp.toPx()
                val startX = (if (isRtlSelection) first.normRight else first.normLeft) * canvasWidth
                val startY = first.normBottom * canvasHeight
                val endX = (if (isRtlSelection) last.normLeft else last.normRight) * canvasWidth
                val endY = last.normBottom * canvasHeight

                drawLine(
                    color = handleColor,
                    start = Offset(startX, first.normTop * canvasHeight),
                    end = Offset(startX, startY),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(color = handleColor, radius = handleRadius, center = Offset(startX, startY + handleRadius * 0.6f))

                drawLine(
                    color = handleColor,
                    start = Offset(endX, last.normTop * canvasHeight),
                    end = Offset(endX, endY),
                    strokeWidth = 2.dp.toPx()
                )
                drawCircle(color = handleColor, radius = handleRadius, center = Offset(endX, endY + handleRadius * 0.6f))
            }

            // 3. Draw active drag selection rectangle
            val s = dragStartOffset
            val e = dragCurrentOffset
            if (s != null && e != null) {
                val dLeft = min(s.x, e.x); val dTop = min(s.y, e.y)
                val dWidth = max(abs(e.x - s.x), 2f); val dHeight = max(abs(e.y - s.y), 2f)
                drawRoundRect(
                    color = Color(0xFF38BDF8).copy(alpha = 0.28f),
                    topLeft = Offset(dLeft, dTop), size = Size(dWidth, dHeight),
                    cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                )
            }
        }
    }
}
