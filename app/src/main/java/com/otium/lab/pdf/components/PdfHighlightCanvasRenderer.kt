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

/**
 * Pure Canvas drawing routines for PDF highlight bands, underlines,
 * strikethroughs, focus halos, note indicators, and search/selection bands.
 */
internal object PdfHighlightCanvasRenderer {

    private fun resolveDisplayColor(colorArgb: Long, isDarkPage: Boolean): Color {
        if (!isDarkPage) return Color(colorArgb)
        return when (colorArgb) {
            0xFFFACC15L -> Color(0xFFFDE047L) // Brighter gold on dark pages
            0xFF881337L -> Color(0xFFFB7185L) // Soft rose-burgundy readable on AMOLED black
            0xFFA855F7L -> Color(0xFFC084FCL)
            else -> Color(colorArgb)
        }
    }

    private fun resolveFillAlpha(colorArgb: Long, isDarkPage: Boolean): Float {
        if (isDarkPage) return 0.36f
        return when (colorArgb) {
            0xFFFACC15L -> 0.32f
            0xFF881337L, 0xFFA855F7L -> 0.24f
            else -> 0.28f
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
        val corner = CornerRadius(3.5.dp.toPx(), 3.5.dp.toPx())
        val padX = 1.5.dp.toPx()
        val desiredPadY = 1.dp.toPx()

        for ((highlight, lines) in mergedHighlights) {
            val baseColor = resolveDisplayColor(highlight.colorArgb, isDarkPage)
            val isSelected = selectedHighlightId != null && highlight.id == selectedHighlightId
            val fillAlpha = resolveFillAlpha(highlight.colorArgb, isDarkPage)
            val effectiveFillAlpha = if (isSelected) (fillAlpha + 0.08f * selectionPulse).coerceAtMost(0.55f) else fillAlpha
            val fillColor = baseColor.copy(alpha = effectiveFillAlpha)
            val strokeColor = baseColor.copy(alpha = if (isDarkPage) 0.95f else 0.88f)

            lines.forEachIndexed { idx, b ->
                val (padTop, padBot) = HighlightGeometry.computeSafeVerticalPaddingPx(
                    lineIndex = idx,
                    lines = lines,
                    canvasHeight = h,
                    desiredPaddingPx = desiredPadY
                )
                val left = (b.left * w - padX).coerceAtLeast(0f)
                val top = (b.top * h - padTop).coerceAtLeast(0f)
                val rectW = ((b.right - b.left) * w + padX * 2f).coerceAtMost(w - left)
                val rectH = ((b.bottom - b.top) * h + padTop + padBot).coerceAtMost(h - top)

                when (highlight.style) {
                    HighlightStyle.HIGHLIGHT -> {
                        drawRoundRect(
                            color = fillColor,
                            topLeft = Offset(left, top),
                            size = Size(rectW, rectH),
                            cornerRadius = corner
                        )
                        if (isSelected) {
                            drawRoundRect(
                                color = strokeColor.copy(alpha = (0.55f + 0.40f * selectionPulse).coerceIn(0f, 1f)),
                                topLeft = Offset(left, top),
                                size = Size(rectW, rectH),
                                cornerRadius = corner,
                                style = Stroke(width = 1.5.dp.toPx())
                            )
                        }
                    }
                    HighlightStyle.UNDERLINE -> {
                        val y = top + rectH - 1.dp.toPx()
                        drawLine(
                            color = strokeColor,
                            start = Offset(left, y),
                            end = Offset(left + rectW, y),
                            strokeWidth = if (isSelected) (2.4f + 0.5f * selectionPulse).dp.toPx() else 2.2.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                    HighlightStyle.STRIKETHROUGH -> {
                        val y = top + rectH * 0.52f
                        drawLine(
                            color = strokeColor,
                            start = Offset(left, y),
                            end = Offset(left + rectW, y),
                            strokeWidth = if (isSelected) (2.1f + 0.5f * selectionPulse).dp.toPx() else 1.9.dp.toPx(),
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
                    val dotRadius = 4.dp.toPx()
                    drawCircle(
                        color = if (isDarkPage) Color(0xFF0F172A) else Color.White,
                        radius = dotRadius + 1.2.dp.toPx(),
                        center = center
                    )
                    drawCircle(
                        color = baseColor.copy(alpha = 0.96f),
                        radius = dotRadius,
                        center = center
                    )
                }
            }
        }
    }

    fun DrawScope.drawLineRects(
        rects: List<NormalizedRect>,
        color: Color,
        cornerDp: Float = 3.5f
    ) {
        val w = size.width
        val h = size.height
        val corner = CornerRadius(cornerDp.dp.toPx(), cornerDp.dp.toPx())
        for (b in rects) {
            drawRoundRect(
                color = color,
                topLeft = Offset(b.left * w, b.top * h),
                size = Size((b.right - b.left) * w, (b.bottom - b.top) * h),
                cornerRadius = corner
            )
        }
    }
}
