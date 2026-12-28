package com.otium.lab.pdf.util

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Unified PDF viewer gesture detector supporting:
 * - Zero-latency 2-finger pinch-to-zoom anchored at the live finger centroid
 * - Free 1-finger X/Y panning when zoomed (passing edge overflow back to pager/list)
 * - Clean tap / double-tap detection that never fires after a pinch or drag
 *
 * Callers should read dynamic state (like `isZoomed`) via `rememberUpdatedState`
 * so `pointerInput` is NEVER restarted mid-gesture when scale crosses 1.02x.
 */
suspend fun PointerInputScope.detectPdfViewerGestures(
    isZoomedProvider: () -> Boolean,
    onTransform: (zoom: Float, pan: Offset, centroid: Offset) -> Offset,
    onTap: (Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit
) = coroutineScope {
    var lastTapTime = 0L
    var lastTapOffset = Offset.Zero
    var pendingTapJob: Job? = null
    val doubleTapTimeout = 220L
    val touchSlop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downTime = System.currentTimeMillis()
        val downOffset = down.position
        var isTransformActive = false
        var wasMultiTouch = false
        var hasConsumedEvent = false
        var totalPan = Offset.Zero

        do {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) {
                hasConsumedEvent = true
                isTransformActive = true
                pendingTapJob?.cancel()
                continue
            }
            val pressedPointers = event.changes.filter { it.pressed }
            val count = pressedPointers.size

            if (count >= 2) {
                wasMultiTouch = true
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                val centroid = event.calculateCentroid(useCurrent = true)
                if (centroid != Offset.Unspecified && (zoomChange != 1f || panChange != Offset.Zero)) {
                    isTransformActive = true
                    pendingTapJob?.cancel()
                    onTransform(zoomChange, panChange, centroid)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } else if (count == 1 && isZoomedProvider() && !wasMultiTouch) {
                val panChange = event.calculatePan()
                totalPan += panChange
                if (isTransformActive || abs(totalPan.x) > touchSlop || abs(totalPan.y) > touchSlop) {
                    isTransformActive = true
                    pendingTapJob?.cancel()
                    val centroid = pressedPointers.first().position
                    val consumed = onTransform(1f, panChange, centroid)
                    if (abs(consumed.x) > 0.5f || abs(consumed.y) > 0.5f) {
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            } else if (count == 1 && !wasMultiTouch) {
                totalPan += event.calculatePan()
                if (abs(totalPan.x) > touchSlop || abs(totalPan.y) > touchSlop) {
                    pendingTapJob?.cancel()
                }
            }
        } while (event.changes.any { it.pressed })

        val duration = System.currentTimeMillis() - downTime
        if (!hasConsumedEvent && !isTransformActive && !wasMultiTouch &&
            duration < 320L && totalPan.getDistance() < touchSlop
        ) {
            val now = System.currentTimeMillis()
            val distanceFromLastTap = (downOffset - lastTapOffset).getDistance()

            if (now - lastTapTime < doubleTapTimeout && distanceFromLastTap < touchSlop * 3f) {
                pendingTapJob?.cancel()
                pendingTapJob = null
                lastTapTime = 0L
                lastTapOffset = Offset.Zero
                onDoubleTap(downOffset)
            } else {
                lastTapTime = now
                lastTapOffset = downOffset
                pendingTapJob?.cancel()
                pendingTapJob = launch {
                    delay(doubleTapTimeout)
                    onTap(downOffset)
                }
            }
        }
    }
}
