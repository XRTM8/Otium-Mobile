package com.otium.lab.pdf.util

import kotlin.math.abs

data class ZoomPanState(
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f
)

data class ZoomPanStepResult(
    val state: ZoomPanState,
    val consumedPanX: Float,
    val consumedPanY: Float,
    val unconsumedPanX: Float,
    val unconsumedPanY: Float
)

/**
 * Pure focal-point-anchored zoom & pan math for TransformOrigin.Center.
 * Keeps the exact content point under the pinch centroid / double-tap point
 * fixed on screen while clamping pan symmetrically so all four edges are reachable.
 */
object ZoomPanMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4.5f
    const val ZOOMED_THRESHOLD = 1.02f

    fun maxOffset(viewportExtent: Float, scale: Float): Float {
        if (viewportExtent <= 0f || scale <= MIN_SCALE) return 0f
        return (viewportExtent * (scale - MIN_SCALE)) / 2f
    }

    fun clampOffset(value: Float, viewportExtent: Float, scale: Float): Float {
        val max = maxOffset(viewportExtent, scale)
        return value.coerceIn(-max, max)
    }

    fun applyTransform(
        current: ZoomPanState,
        zoomChange: Float,
        panX: Float,
        panY: Float,
        centroidX: Float,
        centroidY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        lockHorizontalPan: Boolean = false
    ): ZoomPanStepResult {
        val prevScale = current.scale.coerceIn(MIN_SCALE, MAX_SCALE)
        val safeZoom = if (zoomChange.isFinite() && zoomChange > 0f) zoomChange else 1f
        val newScale = (prevScale * safeZoom).coerceIn(MIN_SCALE, MAX_SCALE)

        if (newScale <= ZOOMED_THRESHOLD) {
            return ZoomPanStepResult(
                state = ZoomPanState(MIN_SCALE, 0f, 0f),
                consumedPanX = -current.offsetX,
                consumedPanY = -current.offsetY,
                unconsumedPanX = if (abs(safeZoom - 1f) < 0.001f) panX else 0f,
                unconsumedPanY = if (abs(safeZoom - 1f) < 0.001f) panY else 0f
            )
        }

        val cx = viewportWidth / 2f
        val cy = viewportHeight / 2f
        val scaleRatio = newScale / prevScale

        // Keep content point under (centroidX, centroidY) stationary across scale change.
        val rawX = if (lockHorizontalPan) {
            0f
        } else if (viewportWidth > 0f) {
            (centroidX - cx) - (centroidX - cx - current.offsetX) * scaleRatio + panX
        } else {
            current.offsetX + panX
        }

        val rawY = if (viewportHeight > 0f) {
            (centroidY - cy) - (centroidY - cy - current.offsetY) * scaleRatio + panY
        } else {
            current.offsetY + panY
        }

        val clampedX = if (lockHorizontalPan) 0f else clampOffset(rawX, viewportWidth, newScale)
        val clampedY = clampOffset(rawY, viewportHeight, newScale)

        val unconsumedX = if (lockHorizontalPan) 0f else rawX - clampedX
        val unconsumedY = rawY - clampedY

        return ZoomPanStepResult(
            state = ZoomPanState(newScale, clampedX, clampedY),
            consumedPanX = clampedX - current.offsetX,
            consumedPanY = clampedY - current.offsetY,
            unconsumedPanX = unconsumedX,
            unconsumedPanY = unconsumedY
        )
    }

    fun computeDoubleTapTarget(
        current: ZoomPanState,
        tapX: Float,
        tapY: Float,
        viewportWidth: Float,
        viewportHeight: Float,
        zoomInScale: Float = 2.25f,
        lockHorizontalPan: Boolean = false
    ): ZoomPanState {
        return if (current.scale > 1.2f) {
            ZoomPanState(MIN_SCALE, 0f, 0f)
        } else {
            applyTransform(
                current = ZoomPanState(MIN_SCALE, 0f, 0f),
                zoomChange = zoomInScale,
                panX = 0f,
                panY = 0f,
                centroidX = tapX,
                centroidY = tapY,
                viewportWidth = viewportWidth,
                viewportHeight = viewportHeight,
                lockHorizontalPan = lockHorizontalPan
            ).state
        }
    }

    fun lerp(from: ZoomPanState, to: ZoomPanState, fraction: Float): ZoomPanState {
        val f = fraction.coerceIn(0f, 1f)
        return ZoomPanState(
            scale = from.scale + (to.scale - from.scale) * f,
            offsetX = from.offsetX + (to.offsetX - from.offsetX) * f,
            offsetY = from.offsetY + (to.offsetY - from.offsetY) * f
        )
    }
}
