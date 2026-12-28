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
 * Pure Canvas drawing routines for active text selection handles
 * (RTL/LTR aware) and the freehand drag marquee rectangle.
 */
internal object PdfSelectionHandlesRenderer {

    fun DrawScope.drawSelectionHandles(
        first: PdfTextSpan,
        last: PdfTextSpan,
        isRtlSelection: Boolean,
        isDarkPage: Boolean
    ) {
        val w = size.width
        val h = size.height
        val handleColor = if (isDarkPage) Color(0xFF38BDF8) else Color(0xFF0284C7)
        val haloColor = if (isDarkPage) Color(0xFF0F172A).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.92f)
        val handleRadius = 7.dp.toPx()
        val stemWidth = 2.dp.toPx()

        val startX = (if (isRtlSelection) first.normRight else first.normLeft) * w
        val startTopY = first.normTop * h
        val startBotY = first.normBottom * h

        val endX = (if (isRtlSelection) last.normLeft else last.normRight) * w
        val endTopY = last.normTop * h
        val endBotY = last.normBottom * h

        drawLine(
            color = handleColor,
            start = Offset(startX, startTopY),
            end = Offset(startX, startBotY),
            strokeWidth = stemWidth,
            cap = StrokeCap.Round
        )
        val startCenter = Offset(startX, startBotY + handleRadius * 0.65f)
        drawCircle(color = haloColor, radius = handleRadius + 1.5.dp.toPx(), center = startCenter)
        drawCircle(color = handleColor, radius = handleRadius, center = startCenter)

        drawLine(
            color = handleColor,
            start = Offset(endX, endTopY),
            end = Offset(endX, endBotY),
            strokeWidth = stemWidth,
            cap = StrokeCap.Round
        )
        val endCenter = Offset(endX, endBotY + handleRadius * 0.65f)
        drawCircle(color = haloColor, radius = handleRadius + 1.5.dp.toPx(), center = endCenter)
        drawCircle(color = handleColor, radius = handleRadius, center = endCenter)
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
