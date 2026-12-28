package com.otium.lab.pdf.model

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure geometry and script utilities for PDF highlights, text selection,
 * and search match rendering. Keeps multi-word selections rendered as smooth
 * continuous line strokes while preserving column boundaries and RTL accuracy.
 */
object HighlightGeometry {

    /**
     * Detects Arabic characters across standard Unicode blocks, including
     * Presentation Forms frequently emitted by PDFBox text extraction.
     */
    fun isArabicText(text: String): Boolean = text.any { ch ->
        ch in '\u0600'..'\u06FF' ||
            ch in '\u0750'..'\u077F' ||
            ch in '\u08A0'..'\u08FF' ||
            ch in '\uFB50'..'\uFDFF' ||
            ch in '\uFE70'..'\uFEFF'
    }

    /**
     * Merges adjacent bounding boxes that sit on the same visual line into
     * continuous rounded rects. Large horizontal gaps (e.g. multi-column
     * gutters) are intentionally preserved as separate segments.
     */
    fun mergeBoundsIntoLines(bounds: List<NormalizedRect>): List<NormalizedRect> {
        val valid = bounds.mapNotNull { r ->
            val l = r.left.coerceIn(0f, 1f)
            val t = r.top.coerceIn(0f, 1f)
            val ri = r.right.coerceIn(0f, 1f)
            val b = r.bottom.coerceIn(0f, 1f)
            if (ri > l && b > t) NormalizedRect(l, t, ri, b) else null
        }
        if (valid.size <= 1) return valid

        val sortedByLine = valid.sortedWith(compareBy({ it.centerY }, { it.left }))
        val lineGroups = mutableListOf<MutableList<NormalizedRect>>()

        for (rect in sortedByLine) {
            val matchingLine = lineGroups.firstOrNull { group ->
                val ref = group.last()
                val minH = min(rect.height, ref.height).coerceAtLeast(0.004f)
                val overlapY = min(rect.bottom, ref.bottom) - max(rect.top, ref.top)
                overlapY > minH * 0.35f || abs(rect.centerY - ref.centerY) < minH * 0.52f
            }
            if (matchingLine != null) {
                matchingLine.add(rect)
            } else {
                lineGroups.add(mutableListOf(rect))
            }
        }

        val merged = mutableListOf<NormalizedRect>()
        for (group in lineGroups) {
            val byX = group.sortedBy { it.left }
            var current = byX.first()
            for (i in 1 until byX.size) {
                val next = byX[i]
                val lineHeight = max(current.height, next.height).coerceAtLeast(0.006f)
                val gap = next.left - current.right
                val maxMergeGap = max(0.032f, lineHeight * 1.45f)
                if (gap <= maxMergeGap) {
                    current = NormalizedRect(
                        left = min(current.left, next.left),
                        top = min(current.top, next.top),
                        right = max(current.right, next.right),
                        bottom = max(current.bottom, next.bottom)
                    )
                } else {
                    merged.add(current)
                    current = next
                }
            }
            merged.add(current)
        }
        return merged.sortedWith(compareBy({ it.top }, { it.left }))
    }

    /** Convenience wrapper for merging [PdfTextSpan] bounds into smooth lines. */
    fun mergeSpansIntoLines(spans: List<PdfTextSpan>): List<NormalizedRect> =
        mergeBoundsIntoLines(spans.map { it.toNormalizedRect() })

    /**
     * Computes clamped top/bottom vertical padding (in pixel space) for a
     * highlight line so dense multi-line PDFs—especially Arabic with tall
     * ascenders/diacritics—do not double-overlap or smear across neighbors.
     */
    fun computeSafeVerticalPaddingPx(
        lineIndex: Int,
        lines: List<NormalizedRect>,
        canvasHeight: Float,
        desiredPaddingPx: Float
    ): Pair<Float, Float> {
        if (desiredPaddingPx <= 0f || lines.size <= 1 || canvasHeight <= 0f) {
            return desiredPaddingPx to desiredPaddingPx
        }
        val curr = lines[lineIndex]
        var maxTop = desiredPaddingPx
        var maxBot = desiredPaddingPx
        for (i in lines.indices) {
            if (i == lineIndex) continue
            val other = lines[i]
            val horizOverlap = min(curr.right, other.right) - max(curr.left, other.left)
            if (horizOverlap <= 0f) continue
            if (other.bottom <= curr.top) {
                val gapPx = ((curr.top - other.bottom) * canvasHeight) * 0.42f
                maxTop = min(maxTop, max(0f, gapPx))
            } else if (other.top >= curr.bottom) {
                val gapPx = ((other.top - curr.bottom) * canvasHeight) * 0.42f
                maxBot = min(maxBot, max(0f, gapPx))
            }
        }
        return maxTop to maxBot
    }

    /**
     * Checks whether a normalized tap point hits a highlight, including the
     * small gaps between merged same-line word rectangles.
     */
    fun hitTestHighlight(
        highlight: PdfHighlight,
        normX: Float,
        normY: Float,
        toleranceX: Float = 0.008f,
        toleranceY: Float = 0.008f
    ): Boolean {
        if (highlight.bounds.any { it.contains(normX, normY, toleranceX, toleranceY) }) return true
        return mergeBoundsIntoLines(highlight.bounds).any {
            it.contains(normX, normY, toleranceX, toleranceY)
        }
    }

    /**
     * Returns the visual anchor point (normalized 0..1) for a subtle note
     * indicator dot on already-merged highlight line bounds (top-start for RTL,
     * top-end for LTR) without re-running [mergeBoundsIntoLines].
     */
    fun findNoteAnchorForMergedLines(lines: List<NormalizedRect>, isRtl: Boolean): Pair<Float, Float>? {
        if (lines.isEmpty()) return null
        val target = if (isRtl) {
            lines.minByOrNull { it.top * 10f + it.left }
        } else {
            lines.minByOrNull { it.top * 10f - it.right }
        }
        val line = target ?: lines.first()
        val x = (if (isRtl) line.left else line.right).coerceIn(0.01f, 0.99f)
        val y = line.top.coerceIn(0.01f, 0.99f)
        return x to y
    }

    /** Convenience overload when caller has raw unmerged bounds. */
    fun findNoteAnchor(bounds: List<NormalizedRect>, isRtl: Boolean): Pair<Float, Float>? =
        findNoteAnchorForMergedLines(mergeBoundsIntoLines(bounds), isRtl)
}
