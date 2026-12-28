package com.otium.lab.pdf.model

import com.otium.shared.core.SharedHighlightGeometry
import com.otium.shared.core.SharedRect
import com.otium.shared.core.SharedTextSpan

/**
 * Thin Android adapter delegating pure geometry and RTL/Arabic helpers
 * to `:shared-core`'s [SharedHighlightGeometry] so Android and Desktop
 * share a single source of truth for highlight rendering and hit-testing.
 */
object HighlightGeometry {

    private fun NormalizedRect.toShared(): SharedRect =
        SharedRect(left = left, top = top, right = right, bottom = bottom)

    private fun SharedRect.toNormalized(): NormalizedRect =
        NormalizedRect(left = left, top = top, right = right, bottom = bottom)

    private fun PdfTextSpan.toShared(): SharedTextSpan =
        SharedTextSpan(text = text, bounds = SharedRect(normLeft, normTop, normRight, normBottom), lineIndex = lineIndex)

    fun isArabicText(text: String): Boolean = SharedHighlightGeometry.isArabicText(text)

    fun mergeBoundsIntoLines(bounds: List<NormalizedRect>): List<NormalizedRect> =
        SharedHighlightGeometry.mergeBoundsIntoLines(bounds.map { it.toShared() }).map { it.toNormalized() }

    fun mergeSpansIntoLines(spans: List<PdfTextSpan>): List<NormalizedRect> =
        SharedHighlightGeometry.mergeSpansIntoLines(spans.map { it.toShared() }).map { it.toNormalized() }

    fun computeSafeVerticalPaddingPx(
        lineIndex: Int,
        lines: List<NormalizedRect>,
        canvasHeight: Float,
        desiredPaddingPx: Float
    ): Pair<Float, Float> = SharedHighlightGeometry.computeSafeVerticalPadding(
        lineIndex = lineIndex,
        lines = lines.map { it.toShared() },
        canvasHeight = canvasHeight,
        desiredPadding = desiredPaddingPx
    )

    fun hitTestHighlight(
        highlight: PdfHighlight,
        normX: Float,
        normY: Float,
        toleranceX: Float = 0.008f,
        toleranceY: Float = 0.008f
    ): Boolean = SharedHighlightGeometry.hitTestMergedLines(
        x = normX,
        y = normY,
        rects = highlight.bounds.map { it.toShared() },
        toleranceX = toleranceX,
        toleranceY = toleranceY
    )

    fun findNoteAnchorForMergedLines(lines: List<NormalizedRect>, isRtl: Boolean): Pair<Float, Float>? =
        SharedHighlightGeometry.findNoteAnchorForMergedLines(lines.map { it.toShared() }, isRtl)

    fun findNoteAnchor(bounds: List<NormalizedRect>, isRtl: Boolean): Pair<Float, Float>? =
        SharedHighlightGeometry.findNoteAnchor(bounds.map { it.toShared() }, isRtl)
}
