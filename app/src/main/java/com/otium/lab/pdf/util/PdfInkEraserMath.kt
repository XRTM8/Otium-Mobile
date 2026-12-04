package com.otium.lab.pdf.util

import com.otium.lab.pdf.model.NormalizedPoint
import com.otium.lab.pdf.model.PdfInkStroke
import kotlin.math.hypot

/**
 * Splits ink strokes at erased points so partial erasing removes only
 * the touched segment instead of deleting the entire stroke.
 */
object PdfInkEraserMath {

    fun eraseFromStroke(
        stroke: PdfInkStroke,
        eraseX: Float,
        eraseY: Float,
        radius: Float = 0.032f
    ): List<PdfInkStroke>? {
        var anyHit = false
        val segments = mutableListOf<MutableList<NormalizedPoint>>()
        var current = mutableListOf<NormalizedPoint>()

        for (pt in stroke.points) {
            val dist = hypot((pt.x - eraseX).toDouble(), (pt.y - eraseY).toDouble()).toFloat()
            if (dist <= radius) {
                anyHit = true
                if (current.size >= 2) {
                    segments.add(current)
                }
                current = mutableListOf()
            } else {
                current.add(pt)
            }
        }
        if (current.size >= 2) {
            segments.add(current)
        }

        if (!anyHit) return null
        return segments.mapIndexed { idx, pts ->
            if (idx == 0) stroke.copy(points = pts)
            else PdfInkStroke(
                pageIndex = stroke.pageIndex,
                colorArgb = stroke.colorArgb,
                strokeWidthNorm = stroke.strokeWidthNorm,
                points = pts,
                timestamp = stroke.timestamp + idx
            )
        }
    }
}
