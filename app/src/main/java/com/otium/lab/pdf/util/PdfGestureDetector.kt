package com.otium.lab.pdf.util

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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

suspend fun PointerInputScope.detectPdfViewerGestures(
    isZoomed: Boolean,
    onTransform: (zoom: Float, pan: Offset) -> Offset,
    onTap: (Offset) -> Unit,
    onDoubleTap: (Offset) -> Unit
) = coroutineScope {
    var lastTapTime = 0L
    var lastTapOffset = Offset.Zero
    var pendingTapJob: Job? = null
    val doubleTapTimeout = 200L
    val touchSlop = viewConfiguration.touchSlop

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val downTime = System.currentTimeMillis()
        val downOffset = down.position
        var isTransformActive = false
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
                val zoomChange = event.calculateZoom()
                val panChange = event.calculatePan()
                if (zoomChange != 1f || panChange != Offset.Zero) {
                    isTransformActive = true
                    pendingTapJob?.cancel()
                    onTransform(zoomChange, panChange)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } else if (count == 1 && isZoomed) {
                val panChange = event.calculatePan()
                totalPan += panChange
                if (isTransformActive || abs(totalPan.x) > touchSlop || abs(totalPan.y) > touchSlop) {
                    isTransformActive = true
                    pendingTapJob?.cancel()
                    val consumed = onTransform(1f, panChange)
                    if (abs(consumed.x) > 0.5f || abs(consumed.y) > 0.5f) {
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        } while (event.changes.any { it.pressed })

        val duration = System.currentTimeMillis() - downTime
        if (!hasConsumedEvent && !isTransformActive && duration < 320L && totalPan.getDistance() < touchSlop) {
            val now = System.currentTimeMillis()
            val distanceFromLastTap = (downOffset - lastTapOffset).getDistance()

            if (now - lastTapTime < doubleTapTimeout && distanceFromLastTap < touchSlop * 3) {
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
