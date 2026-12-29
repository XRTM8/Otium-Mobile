package com.otium.lab.pdf.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.otium.lab.pdf.model.HighlightGeometry
import com.otium.lab.pdf.model.HighlightStyle
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import kotlin.math.min

/**
 * Pure Canvas drawing routines for PDF highlight bands, underlines,
 * strikethroughs, focus halos, note indicators, and search/selection bands.
 */
internal object PdfHighlightCanvasRenderer {

    private fun resolveDisplayColor(colorArgb: Long, isDarkPage: Boolean): Color {
        if (!isDarkPage) return Color(colorArgb)
        return when (colorArgb) {
            0xFFFACC15L -> Color(0xFFFDE047L) // Warm luminous gold on AMOLED
            0xFF22C55EL -> Color(0xFF4ADE80L) // Soft emerald pastel on AMOLED
            0xFF38BDF8L -> Color(0xFF7DD3FCL) // Luminous sky blue on AMOLED
            0xFFF43F5EL -> Color(0xFFFB7185L) // Luminous rose on AMOLED
            0xFFA855F7L -> Color(0xFFD8B4FEL) // Luminous violet on AMOLED
            0xFF881337L -> Color(0xFFFB7185L) // Readable rose-burgundy on AMOLED
            else -> Color(colorArgb)
        }
    }

    private fun resolveFillAlpha(colorArgb: Long, isDarkPage: Boolean): Float {
        if (isDarkPage) return 0.30f
        return when (colorArgb) {
            0xFFFACC15L -> 0.36f
            0xFF881337L, 0xFFA855F7L -> 0.28f
            else -> 0.34f
        }
    }

    fun DrawScope.drawHighlights(
        mergedHighlights: List<Pair<PdfHighlight, List<NormalizedRect>>>,
        selectedHighlightId: String?,
        isDarkPage: Boolean,
        selectionPulse: Float = 1f
    ) {
        val w = size.width
        val h = size.height
        val desiredPadX = 2.dp.toPx()
        val desiredPadY = 1.1.dp.toPx()

        for ((highlight, lines) in mergedHighlights) {
            val baseColor = resolveDisplayColor(highlight.colorArgb, isDarkPage)
            val isSelected = selectedHighlightId != null && highlight.id == selectedHighlightId
            val fillAlpha = resolveFillAlpha(highlight.colorArgb, isDarkPage)
            val effectiveFillAlpha = if (isSelected) (fillAlpha + 0.08f * selectionPulse).coerceAtMost(0.52f) else fillAlpha
            val fillColor = baseColor.copy(alpha = effectiveFillAlpha)
            val strokeColor = baseColor.copy(alpha = if (isDarkPage) 0.96f else 0.90f)

            lines.forEachIndexed { idx, b ->
                val (padTop, padBot) = HighlightGeometry.computeSafeVerticalPaddingPx(
                    lineIndex = idx,
                    lines = lines,
                    canvasHeight = h,
                    desiredPaddingPx = desiredPadY
                )
                val lineHeightPx = (b.bottom - b.top) * h
                val opticalPadX = min(desiredPadX, (lineHeightPx * 0.14f).coerceAtLeast(1.dp.toPx()))
                val left = (b.left * w - opticalPadX).coerceAtLeast(0f)
                val top = (b.top * h - padTop).coerceAtLeast(0f)
                val rectW = ((b.right - b.left) * w + opticalPadX * 2f).coerceAtMost(w - left)
                val rectH = (lineHeightPx + padTop + padBot).coerceAtMost(h - top)
                val cornerPx = min(4.5.dp.toPx(), rectH * 0.45f)
                val corner = CornerRadius(cornerPx, cornerPx)

                when (highlight.style) {
                    HighlightStyle.HIGHLIGHT -> {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, top),
                            size = Size(rectW, rectH),
                            cornerRadius = corner
                        )
                        if (isSelected) {
                            val edgeAlpha = (0.50f + 0.42f * selectionPulse).coerceIn(0f, 1f)
                            drawRoundRect(
                                color = strokeColor.copy(alpha = edgeAlpha),
                                topLeft = Offset(left, top),
                                size = Size(rectW, rectH),
                                cornerRadius = corner,
                                style = Stroke(width = 1.4.dp.toPx())
                            )
                        }
                    }
                    HighlightStyle.UNDERLINE -> {
                        val baselineY = (top + rectH + 0.6.dp.toPx()).coerceAtMost(h - 1.dp.toPx())
                        drawLine(
                            color = strokeColor,
                            start = Offset(left, baselineY),
                            end = Offset(left + rectW, baselineY),
                            strokeWidth = if (isSelected) (2.3f + 0.5f * selectionPulse).dp.toPx() else 2.1.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    HighlightStyle.STRIKETHROUGH -> {
                        // Optical x-height centerline sits slightly above geometric 0.5f
                        val strikeY = top + rectH * 0.46f
                        drawLine(
                            color = strokeColor,
                            start = Offset(left, strikeY),
                            end = Offset(left + rectW, strikeY),
                            strokeWidth = if (isSelected) (2.0f + 0.5f * selectionPulse).dp.toPx() else 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                }
            }

            if (highlight.note.isNotBlank() && lines.isNotEmpty()) {
                val isRtl = HighlightGeometry.isArabicText(highlight.text)
                val anchor = HighlightGeometry.findNoteAnchorForMergedLines(lines, isRtl)
                if (anchor != null) {
                    val center = Offset(anchor.first * w, anchor.second * h)
                    val outerRadius = 4.6.dp.toPx()
                    val ringColor = if (isDarkPage) Color(0xFF09090B) else Color.White
                    drawCircle(color = ringColor, radius = outerRadius + 1.1.dp.toPx(), center = center)
                    drawCircle(color = baseColor.copy(alpha = 0.96f), radius = outerRadius, center = center)
                    drawCircle(color = ringColor.copy(alpha = 0.88f), radius = 1.5.dp.toPx(), center = center)
                }
            }
        }
    }

    fun DrawScope.drawLineRects(
        rects: List<NormalizedRect>,
        color: Color,
        cornerDp: Float = 4f
    ) {
        val w = size.width
        val h = size.height
        val maxCorner = cornerDp.dp.toPx()
        for (b in rects) {
            val rectH = (b.bottom - b.top) * h
            val r = min(maxCorner, rectH * 0.45f)
            drawRoundRect(
                color = color,
                topLeft = Offset(b.left * w, b.top * h),
                size = Size((b.right - b.left) * w, rectH),
                cornerRadius = CornerRadius(r, r)
            )
        }
    }
}
