package com.otium.lab

import com.otium.lab.pdf.util.ZoomPanMath
import com.otium.lab.pdf.util.ZoomPanState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomPanMathTest {

    @Test
    fun pinchZoomAtCenterKeepsOffsetsZero() {
        val res = ZoomPanMath.applyTransform(
            current = ZoomPanState(1f, 0f, 0f),
            zoomChange = 2f,
            panX = 0f,
            panY = 0f,
            centroidX = 500f,
            centroidY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f
        )
        assertEquals(2f, res.state.scale, 0.001f)
        assertEquals(0f, res.state.offsetX, 0.001f)
        assertEquals(0f, res.state.offsetY, 0.001f)
    }

    @Test
    fun pinchZoomAtPointKeepsFocalPointStationary() {
        val vw = 1000f
        val vh = 2000f
        val cx = vw / 2f
        val cy = vh / 2f
        val fx = 700f
        val fy = 1400f
        val initial = ZoomPanState(1.5f, -50f, 80f)

        // Content point in local coordinates (relative to center) before transform:
        val localX = (fx - cx - initial.offsetX) / initial.scale
        val localY = (fy - cy - initial.offsetY) / initial.scale

        val res = ZoomPanMath.applyTransform(
            current = initial,
            zoomChange = 1.4f,
            panX = 0f,
            panY = 0f,
            centroidX = fx,
            centroidY = fy,
            viewportWidth = vw,
            viewportHeight = vh
        )

        // Screen position of the same local content point after transform:
        val screenXAfter = cx + localX * res.state.scale + res.state.offsetX
        val screenYAfter = cy + localY * res.state.scale + res.state.offsetY

        assertEquals(fx, screenXAfter, 0.01f)
        assertEquals(fy, screenYAfter, 0.01f)
    }

    @Test
    fun clampingAllowsReachingAllFourEdges() {
        val vw = 1000f
        val vh = 2000f
        val scale = 2f
        // At 2x, maxOffset is half viewport: 500px X, 1000px Y.
        val res = ZoomPanMath.applyTransform(
            current = ZoomPanState(scale, 0f, 0f),
            zoomChange = 1f,
            panX = 9999f,
            panY = -9999f,
            centroidX = 500f,
            centroidY = 1000f,
            viewportWidth = vw,
            viewportHeight = vh
        )
        assertEquals(500f, res.state.offsetX, 0.01f)
        assertEquals(-1000f, res.state.offsetY, 0.01f)
        assertTrue(res.unconsumedPanX > 0f)
        assertTrue(res.unconsumedPanY < 0f)
    }

    @Test
    fun zoomBelowThresholdResetsCleanlyToFit() {
        val res = ZoomPanMath.applyTransform(
            current = ZoomPanState(1.2f, 40f, -60f),
            zoomChange = 0.7f,
            panX = 0f,
            panY = 0f,
            centroidX = 500f,
            centroidY = 1000f,
            viewportWidth = 1000f,
            viewportHeight = 2000f
        )
        assertEquals(1f, res.state.scale, 0.001f)
        assertEquals(0f, res.state.offsetX, 0.001f)
        assertEquals(0f, res.state.offsetY, 0.001f)
    }

    @Test
    fun doubleTapTogglesZoomAnchoredAtTapAndResets() {
        val zoomed = ZoomPanMath.computeDoubleTapTarget(
            current = ZoomPanState(1f, 0f, 0f),
            tapX = 250f,
            tapY = 1500f,
            viewportWidth = 1000f,
            viewportHeight = 2000f,
            zoomInScale = 2f
        )
        assertEquals(2f, zoomed.scale, 0.001f)
        // tapX=250 (250 left of center) -> shift right +250
        assertEquals(250f, zoomed.offsetX, 0.01f)
        // tapY=1500 (500 below center) -> shift up -500
        assertEquals(-500f, zoomed.offsetY, 0.01f)

        val reset = ZoomPanMath.computeDoubleTapTarget(
            current = zoomed,
            tapX = 250f,
            tapY = 1500f,
            viewportWidth = 1000f,
            viewportHeight = 2000f
        )
        assertEquals(ZoomPanState(1f, 0f, 0f), reset)
    }

    @Test
    fun lerpInterpolatesScaleAndOffsetsSynchronously() {
        val from = ZoomPanState(1f, 0f, 0f)
        val to = ZoomPanState(2f, 200f, -400f)
        val mid = ZoomPanMath.lerp(from, to, 0.5f)
        assertEquals(1.5f, mid.scale, 0.001f)
        assertEquals(100f, mid.offsetX, 0.001f)
        assertEquals(-200f, mid.offsetY, 0.001f)
    }
}
