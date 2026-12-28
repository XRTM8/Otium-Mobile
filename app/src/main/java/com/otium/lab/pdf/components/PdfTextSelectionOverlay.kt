package com.otium.lab.pdf.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.components.PdfHighlightCanvasRenderer.drawHighlights
import com.otium.lab.pdf.components.PdfHighlightCanvasRenderer.drawLineRects
import com.otium.lab.pdf.components.PdfSelectionHandlesRenderer.drawDragMarquee
import com.otium.lab.pdf.components.PdfSelectionHandlesRenderer.drawSelectionHandles
import com.otium.lab.pdf.model.HighlightGeometry
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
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
    val haptic = LocalHapticFeedback.current
    var dragStartOffset by remember { mutableStateOf<Offset?>(null) }
    var dragCurrentOffset by remember { mutableStateOf<Offset?>(null) }

    val isRtlDocument = remember(spans) {
        spans.any { HighlightGeometry.isArabicText(it.text) }
    }
    val orderedSpans = remember(spans, isRtlDocument) {
        PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = isRtlDocument)
    }
    val mergedHighlights = remember(highlights) {
        highlights.map { it to HighlightGeometry.mergeBoundsIntoLines(it.bounds) }
    }
    val mergedSearchRects = remember(searchMatchedSpans) {
        HighlightGeometry.mergeSpansIntoLines(searchMatchedSpans)
    }
    val mergedActiveSearchRects = remember(activeSearchMatchedSpans) {
        HighlightGeometry.mergeSpansIntoLines(activeSearchMatchedSpans)
    }
    val mergedSelectionRects = remember(selectedSpans) {
        HighlightGeometry.mergeSpansIntoLines(selectedSpans)
    }
    val isRtlSelection = remember(selectedSpans) {
        selectedSpans.any { HighlightGeometry.isArabicText(it.text) }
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
    } else {
        1f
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
            .then(
                if (selectedSpans.isNotEmpty() && orderedSpans.isNotEmpty()) {
                    Modifier.pointerInput(orderedSpans, selectedSpans, isRtlSelection) {
                        var draggingStartHandle = false
                        var draggingEndHandle = false
                        var anchorStartIdx = 0
                        var anchorEndIdx = 0
                        var lastRange = -1 to -1
                        detectDragGestures(
                            onDragStart = { start ->
                                if (size.width <= 0 || size.height <= 0) return@detectDragGestures
                                val first = selectedSpans.first()
                                val last = selectedSpans.last()
                                val startX = if (isRtlSelection) first.normRight else first.normLeft
                                val endX = if (isRtlSelection) last.normLeft else last.normRight
                                val startHandlePos = Offset(startX * size.width, first.normBottom * size.height)
                                val endHandlePos = Offset(endX * size.width, last.normBottom * size.height)
                                val hitRadius = 46.dp.toPx()
                                val distStart = (start - startHandlePos).getDistance()
                                val distEnd = (start - endHandlePos).getDistance()
                                anchorStartIdx = orderedSpans.indexOf(first).coerceAtLeast(0)
                                anchorEndIdx = orderedSpans.indexOf(last).coerceAtLeast(anchorStartIdx)
                                when {
                                    distStart <= hitRadius && distStart <= distEnd -> draggingStartHandle = true
                                    distEnd <= hitRadius -> draggingEndHandle = true
                                }
                            },
                            onDragEnd = { draggingStartHandle = false; draggingEndHandle = false; lastRange = -1 to -1 },
                            onDragCancel = { draggingStartHandle = false; draggingEndHandle = false; lastRange = -1 to -1 },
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
                                    if (newStart to newEnd != lastRange) {
                                        lastRange = newStart to newEnd
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onSelectSpans(orderedSpans.subList(newStart, newEnd + 1))
                                    }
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
                        var lastRange = -1 to -1
                        detectDragGestures(
                            onDragStart = { start ->
                                dragStartOffset = start
                                dragCurrentOffset = start
                                if (size.width > 0 && size.height > 0 && orderedSpans.isNotEmpty()) {
                                    val nx = (start.x / size.width).coerceIn(0f, 1f)
                                    val ny = (start.y / size.height).coerceIn(0f, 1f)
                                    anchorSpanIdx = findNearestSpanIndex(nx, ny)
                                    if (anchorSpanIdx >= 0) {
                                        lastRange = anchorSpanIdx to anchorSpanIdx
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                anchorSpanIdx = -1; lastRange = -1 to -1
                                dragStartOffset = null; dragCurrentOffset = null
                            },
                            onDragCancel = {
                                anchorSpanIdx = -1; lastRange = -1 to -1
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
                                        if (from to to != lastRange) {
                                            lastRange = from to to
                                            onSelectSpans(orderedSpans.subList(from, to + 1))
                                        }
                                    }
                                }
                            }
                        )
                    }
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
            drawDragMarquee(dragStartOffset, dragCurrentOffset)
        }
    }
}
