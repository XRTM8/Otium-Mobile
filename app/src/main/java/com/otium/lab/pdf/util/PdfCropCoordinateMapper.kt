package com.otium.lab.pdf.util

import com.otium.lab.pdf.model.NormalizedPoint
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import com.otium.lab.pdf.model.PdfInkStroke
import com.otium.lab.pdf.model.PdfTextSpan

/**
 * Maps normalized [0..1] coordinates between the full PDF page space (storage/extraction)
 * and the cropped visible region (display/touch) when auto-crop margins is active.
 */
object PdfCropCoordinateMapper {

    fun toDisplayX(fullX: Float, crop: NormalizedRect?): Float {
        if (crop == null) return fullX
        val w = (crop.right - crop.left).coerceAtLeast(0.05f)
        return ((fullX - crop.left) / w).coerceIn(0f, 1f)
    }

    fun toDisplayY(fullY: Float, crop: NormalizedRect?): Float {
        if (crop == null) return fullY
        val h = (crop.bottom - crop.top).coerceAtLeast(0.05f)
        return ((fullY - crop.top) / h).coerceIn(0f, 1f)
    }

    fun toFullX(displayX: Float, crop: NormalizedRect?): Float {
        if (crop == null) return displayX
        val w = (crop.right - crop.left).coerceAtLeast(0.05f)
        return (crop.left + displayX * w).coerceIn(0f, 1f)
    }

    fun toFullY(displayY: Float, crop: NormalizedRect?): Float {
        if (crop == null) return displayY
        val h = (crop.bottom - crop.top).coerceAtLeast(0.05f)
        return (crop.top + displayY * h).coerceIn(0f, 1f)
    }

    fun mapRectToDisplay(rect: NormalizedRect, crop: NormalizedRect?): NormalizedRect {
        if (crop == null) return rect
        return NormalizedRect(
            left = toDisplayX(rect.left, crop),
            top = toDisplayY(rect.top, crop),
            right = toDisplayX(rect.right, crop),
            bottom = toDisplayY(rect.bottom, crop)
        )
    }

    fun mapSpanToDisplay(span: PdfTextSpan, crop: NormalizedRect?): PdfTextSpan {
        if (crop == null) return span
        return span.copy(
            normLeft = toDisplayX(span.normLeft, crop),
            normTop = toDisplayY(span.normTop, crop),
            normRight = toDisplayX(span.normRight, crop),
            normBottom = toDisplayY(span.normBottom, crop)
        )
    }

    fun mapHighlightToDisplay(highlight: PdfHighlight, crop: NormalizedRect?): PdfHighlight {
        if (crop == null) return highlight
        return highlight.copy(bounds = highlight.bounds.map { mapRectToDisplay(it, crop) })
    }

    fun mapStrokeToDisplay(stroke: PdfInkStroke, crop: NormalizedRect?): PdfInkStroke {
        if (crop == null) return stroke
        val w = (crop.right - crop.left).coerceAtLeast(0.05f)
        return stroke.copy(
            strokeWidthNorm = (stroke.strokeWidthNorm / w).coerceIn(0.001f, 0.05f),
            points = stroke.points.map { NormalizedPoint(toDisplayX(it.x, crop), toDisplayY(it.y, crop)) }
        )
    }

    fun mapStrokeToFull(stroke: PdfInkStroke, crop: NormalizedRect?): PdfInkStroke {
        if (crop == null) return stroke
        val w = (crop.right - crop.left).coerceAtLeast(0.05f)
        return stroke.copy(
            strokeWidthNorm = (stroke.strokeWidthNorm * w).coerceIn(0.001f, 0.05f),
            points = stroke.points.map { NormalizedPoint(toFullX(it.x, crop), toFullY(it.y, crop)) }
        )
    }
}
