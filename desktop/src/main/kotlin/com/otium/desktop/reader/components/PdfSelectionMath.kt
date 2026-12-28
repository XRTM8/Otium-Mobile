package com.otium.desktop.reader.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.IntOffset
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.NormalizedCropRect
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure geometry helpers shared by [PdfPageSelectionOverlay] and [PageAnnotationsOverlay].
 */
internal object PdfSelectionMath {

    fun selectWordsInDragRange(
        words: List<PdfWordBox>,
        dragStart: Offset?,
        dragEnd: Offset?,
        cropRect: NormalizedCropRect?
    ): List<PdfWordBox> {
        val s = dragStart ?: return emptyList()
        val e = dragEnd ?: return emptyList()
        if (words.isEmpty()) return emptyList()
        val dist = hypot((e.x - s.x).toDouble(), (e.y - s.y).toDouble())
        if (dist < 0.008) return emptyList()

        val (fullSx, fullSy) = PdfHighlightGeometry.displayToFullPoint(s.x, s.y, cropRect)
        val (fullEx, fullEy) = PdfHighlightGeometry.displayToFullPoint(e.x, e.y, cropRect)

        fun nearestIdx(px: Float, py: Float): Int {
            var bestIdx = 0
            var bestDist = Float.MAX_VALUE
            words.forEachIndexed { idx, w ->
                val cx = w.xFraction + w.wFraction * 0.5f
                val cy = w.yFraction + w.hFraction * 0.5f
                val dx = cx - px
                val dy = (cy - py) * 2.2f
                val d = dx * dx + dy * dy
                if (d < bestDist) {
                    bestDist = d
                    bestIdx = idx
                }
            }
            return bestIdx
        }

        val i1 = nearestIdx(fullSx, fullSy)
        val i2 = nearestIdx(fullEx, fullEy)
        return words.subList(min(i1, i2), max(i1, i2) + 1)
    }

    /**
     * Computes an edge-safe floating pill offset that flips below the anchor when near the top edge
     * and stays clamped horizontally within the container bounds.
     */
    fun computeFloatingBarOffset(
        anchorCenterXNorm: Float,
        anchorTopNorm: Float,
        anchorBottomNorm: Float,
        containerW: Float,
        containerH: Float,
        barW: Float,
        barH: Float,
        margin: Float
    ): IntOffset {
        val xPx = (anchorCenterXNorm * containerW - barW * 0.5f)
            .coerceIn(margin, (containerW - barW - margin).coerceAtLeast(margin))
        val topPx = anchorTopNorm * containerH
        val bottomPx = anchorBottomNorm * containerH
        val yPx = if (topPx - barH - margin >= 0f) {
            topPx - barH - margin
        } else {
            (bottomPx + margin).coerceAtMost((containerH - barH - margin).coerceAtLeast(margin))
        }
        return IntOffset(xPx.roundToInt(), yPx.roundToInt())
    }
}

/**
 * Draws a soft rounded translucent highlight band with optional crisp accent stroke.
 * Conservative vertical padding keeps dense multi-line highlights clean without smearing.
 */
internal fun DrawScope.drawRoundedHighlightBand(
    xFraction: Float,
    yFraction: Float,
    wFraction: Float,
    hFraction: Float,
    fillColor: Color,
    strokeColor: Color? = null,
    strokeWidth: Float = 1.4f
) {
    val h = hFraction * size.height
    val padX = (h * 0.12f).coerceIn(1.5f, 3.5f)
    val padY = (h * 0.04f).coerceIn(0.4f, 1.4f)
    val left = (xFraction * size.width - padX).coerceAtLeast(0f)
    val top = (yFraction * size.height - padY).coerceAtLeast(0f)
    val right = (xFraction * size.width + wFraction * size.width + padX).coerceAtMost(size.width)
    val bottom = (top + h + padY * 2f).coerceAtMost(size.height)
    val radius = CornerRadius((h * 0.22f).coerceIn(2f, 5.5f))
    val rectSize = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(2f))

    drawRoundRect(
        color = fillColor,
        topLeft = Offset(left, top),
        size = rectSize,
        cornerRadius = radius
    )
    if (strokeColor != null) {
        drawRoundRect(
            color = strokeColor,
            topLeft = Offset(left, top),
            size = rectSize,
            cornerRadius = radius,
            style = Stroke(width = strokeWidth)
        )
    }
}
