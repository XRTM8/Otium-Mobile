package com.otium.lab.pdf.util

import androidx.compose.ui.unit.IntSize
import com.otium.lab.pdf.model.NormalizedRect

/**
 * Pure math helper that computes the visible normalized region of a PDF page
 * when zoomed & panned, so NativePdfRenderer.renderRegion can render crisp
 * high-DPI pixels for only the visible viewport.
 */
object PdfViewportTileMath {

    fun computeVisiblePageRegion(
        scale: Float,
        offsetX: Float,
        offsetY: Float,
        viewportSize: IntSize
    ): NormalizedRect? {
        if (!scale.isFinite() || !offsetX.isFinite() || !offsetY.isFinite() ||
            scale <= 1.5f || viewportSize.width <= 0 || viewportSize.height <= 0
        ) {
            return null
        }
        val vw = viewportSize.width.toFloat()
        val vh = viewportSize.height.toFloat()

        // Center of the viewport in normalized [0..1] coordinates of the scaled content
        val normCenterX = (0.5f - (offsetX / (vw * scale))).coerceIn(0f, 1f)
        val normCenterY = (0.5f - (offsetY / (vh * scale))).coerceIn(0f, 1f)

        val halfSpanX = (0.5f / scale).coerceIn(0.05f, 0.5f)
        val halfSpanY = (0.5f / scale).coerceIn(0.05f, 0.5f)

        // Add small over-scan margin (8%) so slight pans stay crisp without immediate re-render
        val marginX = halfSpanX * 0.08f
        val marginY = halfSpanY * 0.08f

        val left = (normCenterX - halfSpanX - marginX).coerceIn(0f, 0.9f)
        val right = (normCenterX + halfSpanX + marginX).coerceIn(left + 0.1f, 1f)
        val top = (normCenterY - halfSpanY - marginY).coerceIn(0f, 0.9f)
        val bottom = (normCenterY + halfSpanY + marginY).coerceIn(top + 0.1f, 1f)

        return NormalizedRect(left = left, top = top, right = right, bottom = bottom)
    }
}
