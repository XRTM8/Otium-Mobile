package com.otium.lab.pdf.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.model.PdfTextSpan
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Canvas drawing routines for optical teardrop text selection handles
 * (RTL/LTR aware with subtle shadow depth & contrast halo) and the fallback
 * drag marquee rectangle for image-only pages.
 */
internal object PdfSelectionHandlesRenderer {

    private fun DrawScope.drawSingleHandle(
        anchorX: Float,
        topY: Float,
        botY: Float,
        handleColor: Color,
        haloColor: Color,
        shadowColor: Color,
        handleRadius: Float,
        stemWidth: Float
    ) {
        drawLine(
            color = handleColor,
            start = Offset(anchorX, topY),
            end = Offset(anchorX, botY),
            strokeWidth = stemWidth,
            cap = StrokeCap.Round
        )
        val center = Offset(anchorX, botY + handleRadius * 0.72f)
        drawCircle(
            color = shadowColor,
            radius = handleRadius + 1.8.dp.toPx(),
            center = center + Offset(0f, 1.dp.toPx())
        )
        drawCircle(color = haloColor, radius = handleRadius + 1.4.dp.toPx(), center = center)
        drawCircle(color = handleColor, radius = handleRadius, center = center)
        drawCircle(color = haloColor.copy(alpha = 0.65f), radius = handleRadius * 0.30f, center = center)
    }

    fun DrawScope.drawSelectionHandles(
        first: PdfTextSpan,
        last: PdfTextSpan,
        isRtlSelection: Boolean,
        isDarkPage: Boolean
    ) {
        val w = size.width
        val h = size.height
        val handleColor = if (isDarkPage) Color(0xFF38BDF8) else Color(0xFF0284C7)
        val haloColor = if (isDarkPage) Color(0xFF09090B).copy(alpha = 0.90f) else Color.White.copy(alpha = 0.95f)
        val shadowColor = Color.Black.copy(alpha = if (isDarkPage) 0.45f else 0.16f)
        val handleRadius = 6.8.dp.toPx()
        val stemWidth = 2.dp.toPx()

        val startX = (if (isRtlSelection) first.normRight else first.normLeft) * w
        val endX = (if (isRtlSelection) last.normLeft else last.normRight) * w

        drawSingleHandle(startX, first.normTop * h, first.normBottom * h, handleColor, haloColor, shadowColor, handleRadius, stemWidth)
        drawSingleHandle(endX, last.normTop * h, last.normBottom * h, handleColor, haloColor, shadowColor, handleRadius, stemWidth)
    }

    fun DrawScope.drawDragMarquee(start: Offset?, end: Offset?) {
        if (start == null || end == null) return
        val dLeft = min(start.x, end.x)
        val dTop = min(start.y, end.y)
        val dWidth = max(abs(end.x - start.x), 2f)
        val dHeight = max(abs(end.y - start.y), 2f)
        val corner = CornerRadius(4.dp.toPx(), 4.dp.toPx())
        drawRoundRect(
            color = Color(0xFF38BDF8).copy(alpha = 0.22f),
            topLeft = Offset(dLeft, dTop),
            size = Size(dWidth, dHeight),
            cornerRadius = corner
        )
        drawRoundRect(
            color = Color(0xFF0284C7).copy(alpha = 0.45f),
            topLeft = Offset(dLeft, dTop),
            size = Size(dWidth, dHeight),
            cornerRadius = corner,
            style = Stroke(width = 1.dp.toPx())
        )
    }
}
