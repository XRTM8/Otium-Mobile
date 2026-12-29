package com.otium.shared.core

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure normalized [0..1] rectangle shared across Android and Desktop highlight engines.
 */
data class SharedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = max(0f, right - left)
    val height: Float get() = max(0f, bottom - top)
    val centerY: Float get() = (top + bottom) * 0.5f

    fun contains(
        x: Float,
        y: Float,
        toleranceX: Float = 0f,
        toleranceY: Float = toleranceX
    ): Boolean = x >= left - toleranceX &&
        x <= right + toleranceX &&
        y >= top - toleranceY &&
        y <= bottom + toleranceY

    companion object {
        fun fromOriginSize(x: Float, y: Float, width: Float, height: Float): SharedRect =
            SharedRect(left = x, top = y, right = x + width, bottom = y + height)
    }
}

/**
 * Platform-neutral extracted word/span box for shared line merging and snippet ordering.
 */
data class SharedTextSpan(
    val text: String,
    val bounds: SharedRect,
    val lineIndex: Int = 0
)

/**
 * Shared optical blending and contrast parameters for rendering highlights
 * consistently across Light/Cream and Dark/AMOLED pages on Android and Desktop.
 */
data class HighlightBlendPalette(
    val colorHex: String,
    val fillAlpha: Float,
    val selectedFillAlpha: Float,
    val edgeGlowAlpha: Float,
    val borderAlpha: Float,
    val useDarkCheckTint: Boolean
)

/**
 * Pure zero-dependency KMP geometry, RTL detection, snippet ordering, and hit-testing engine
 * shared by both Otium Android and Otium Desktop.
 */
object SharedHighlightGeometry {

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
     * Returns true if text contains Arabic, Hebrew, or Syriac RTL script characters.
     */
    fun isRtlText(text: String): Boolean = text.any { ch ->
        val code = ch.code
        code in 0x0590..0x08FF || code in 0xFB1D..0xFDFF || code in 0xFE70..0xFEFF
    }

    /**
     * Merges adjacent bounding boxes sitting on the same visual line into
     * continuous rectangles while preserving large horizontal gaps (e.g.
     * multi-column gutters) as separate segments.
     */
    fun mergeBoundsIntoLines(
        rects: List<SharedRect>,
        maxMergeGapFloor: Float = 0.032f,
        maxMergeGapHeightFactor: Float = 1.45f
    ): List<SharedRect> {
        val valid = rects.mapNotNull { r ->
            if (!r.left.isFinite() || !r.top.isFinite() || !r.right.isFinite() || !r.bottom.isFinite()) {
                return@mapNotNull null
            }
            val l = r.left.coerceIn(0f, 1f)
            val t = r.top.coerceIn(0f, 1f)
            val ri = r.right.coerceIn(0f, 1f)
            val b = r.bottom.coerceIn(0f, 1f)
            if (ri > l && b > t) SharedRect(l, t, ri, b) else null
        }
        if (valid.size <= 1) return valid

        val sortedByLine = valid.sortedWith(compareBy({ it.centerY }, { it.left }))
        val lineGroups = mutableListOf<MutableList<SharedRect>>()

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

        val merged = mutableListOf<SharedRect>()
        for (group in lineGroups) {
            val byX = group.sortedBy { it.left }
            var current = byX.first()
            for (i in 1 until byX.size) {
                val next = byX[i]
                val lineHeight = max(current.height, next.height).coerceAtLeast(0.006f)
                val gap = next.left - current.right
                val maxMergeGap = max(maxMergeGapFloor, lineHeight * maxMergeGapHeightFactor)
                if (gap <= maxMergeGap) {
                    current = SharedRect(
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

    /** Convenience wrapper for merging [SharedTextSpan] bounds into smooth lines. */
    fun mergeSpansIntoLines(
        spans: List<SharedTextSpan>,
        maxMergeGapFloor: Float = 0.032f,
        maxMergeGapHeightFactor: Float = 1.45f
    ): List<SharedRect> = mergeBoundsIntoLines(
        rects = spans.map { it.bounds },
        maxMergeGapFloor = maxMergeGapFloor,
        maxMergeGapHeightFactor = maxMergeGapHeightFactor
    )

    /**
     * Groups text spans into visual lines top-to-bottom, honoring explicit
     * [SharedTextSpan.lineIndex] when vertical centers are close.
     */
    fun groupSpansIntoLines(spans: List<SharedTextSpan>): List<List<SharedTextSpan>> {
        if (spans.isEmpty()) return emptyList()
        val sorted = spans.sortedWith(compareBy({ it.bounds.top }, { it.bounds.left }))
        val lines = mutableListOf<MutableList<SharedTextSpan>>()
        for (span in sorted) {
            val midY = span.bounds.centerY
            val targetLine = lines.firstOrNull { line ->
                val ref = line.first()
                val refMidY = ref.bounds.centerY
                val maxH = max(ref.bounds.height, span.bounds.height)
                val distY = abs(midY - refMidY)
                distY <= maxH * 0.65f || (span.lineIndex == ref.lineIndex && distY <= maxH * 1.15f)
            }
            if (targetLine != null) targetLine.add(span)
            else lines.add(mutableListOf(span))
        }
        return lines
    }

    /**
     * Orders selected spans in natural reading order per visual line:
     * top-to-bottom across lines, right-to-left on predominantly RTL lines,
     * and left-to-right on LTR lines.
     */
    fun buildOrderedSnippet(spans: List<SharedTextSpan>, maxChars: Int = 240): String {
        val nonBlank = spans.filter { it.text.isNotBlank() }
        if (nonBlank.isEmpty()) return ""
        val lines = groupSpansIntoLines(nonBlank)
        val joined = lines.joinToString(" ") { line ->
            val rtlCount = line.count { isRtlText(it.text) }
            val isLineRtl = rtlCount > line.size / 2
            val ordered = if (isLineRtl) {
                line.sortedByDescending { it.bounds.left }
            } else {
                line.sortedBy { it.bounds.left }
            }
            ordered.joinToString(" ") { it.text.trim() }
        }.trim()
        return if (maxChars > 0 && joined.length > maxChars) joined.take(maxChars) else joined
    }

    /**
     * Computes clamped top/bottom vertical padding (in pixel or viewport space)
     * for a highlight line so dense multi-line PDFs—especially Arabic with tall
     * ascenders/diacritics—do not double-overlap or smear across neighbors.
     */
    fun computeSafeVerticalPadding(
        lineIndex: Int,
        lines: List<SharedRect>,
        canvasHeight: Float,
        desiredPadding: Float
    ): Pair<Float, Float> {
        if (desiredPadding <= 0f || lines.size <= 1 || canvasHeight <= 0f || lineIndex !in lines.indices) {
            return desiredPadding to desiredPadding
        }
        val curr = lines[lineIndex]
        var maxTop = desiredPadding
        var maxBot = desiredPadding
        for (i in lines.indices) {
            if (i == lineIndex) continue
            val other = lines[i]
            val horizOverlap = min(curr.right, other.right) - max(curr.left, other.left)
            if (horizOverlap <= 0f) continue
            if (other.bottom <= curr.top) {
                val gap = ((curr.top - other.bottom) * canvasHeight) * 0.42f
                maxTop = min(maxTop, max(0f, gap))
            } else if (other.top >= curr.bottom) {
                val gap = ((other.top - curr.bottom) * canvasHeight) * 0.42f
                maxBot = min(maxBot, max(0f, gap))
            }
        }
        return maxTop to maxBot
    }

    /**
     * Checks whether a normalized tap point hits a highlight, including the
     * small gaps between merged same-line word rectangles.
     */
    fun hitTestMergedLines(
        x: Float,
        y: Float,
        rects: List<SharedRect>,
        toleranceX: Float = 0.008f,
        toleranceY: Float = toleranceX
    ): Boolean {
        if (rects.isEmpty() || !x.isFinite() || !y.isFinite()) return false
        if (rects.any { it.contains(x, y, toleranceX, toleranceY) }) return true
        return mergeBoundsIntoLines(rects).any { it.contains(x, y, toleranceX, toleranceY) }
    }

    /**
     * Returns the visual anchor point (normalized 0..1) for a subtle note
     * indicator dot on already-merged highlight line bounds (top-start for RTL,
     * top-end for LTR) without re-running [mergeBoundsIntoLines].
     */
    fun findNoteAnchorForMergedLines(lines: List<SharedRect>, isRtl: Boolean): Pair<Float, Float>? {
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

    /** Convenience overload when caller has raw unmerged rectangles. */
    fun findNoteAnchor(rects: List<SharedRect>, isRtl: Boolean): Pair<Float, Float>? =
        findNoteAnchorForMergedLines(mergeBoundsIntoLines(rects), isRtl)

    /**
     * Maps a full-page normalized rect into an auto-cropped display coordinate space.
     */
    fun mapRectToCrop(rect: SharedRect, crop: NormalizedCropRect?): SharedRect {
        if (crop == null || !crop.isCropped) return rect
        val cw = (crop.right - crop.left).coerceAtLeast(0.01f)
        val ch = (crop.bottom - crop.top).coerceAtLeast(0.01f)
        val left = ((rect.left - crop.left) / cw).coerceIn(0f, 1f)
        val top = ((rect.top - crop.top) / ch).coerceIn(0f, 1f)
        val right = ((rect.right - crop.left) / cw).coerceIn(left, 1f)
        val bottom = ((rect.bottom - crop.top) / ch).coerceIn(top, 1f)
        return SharedRect(left, top, right, bottom)
    }

    /**
     * Maps a display-space normalized point inside a cropped page back to full-page space.
     */
    fun displayToFullPoint(x: Float, y: Float, crop: NormalizedCropRect?): Pair<Float, Float> {
        if (crop == null || !crop.isCropped) return x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        val fullX = (crop.left + x.coerceIn(0f, 1f) * (crop.right - crop.left)).coerceIn(0f, 1f)
        val fullY = (crop.top + y.coerceIn(0f, 1f) * (crop.bottom - crop.top)).coerceIn(0f, 1f)
        return fullX to fullY
    }

    /**
     * Clamps highlight rects to [0, 1], drops non-finite or zero-area rects,
     * sorts top-to-bottom / left-to-right, and deduplicates nearly identical overlaps.
     */
    fun normalizeHighlightBounds(
        rects: List<SharedRect>,
        epsilon: Float = 0.002f
    ): List<SharedRect> {
        val safeEps = epsilon.coerceAtLeast(0f)
        val cleaned = rects.mapNotNull { r ->
            if (!r.left.isFinite() || !r.top.isFinite() || !r.right.isFinite() || !r.bottom.isFinite()) {
                return@mapNotNull null
            }
            val l = r.left.coerceIn(0f, 1f)
            val t = r.top.coerceIn(0f, 1f)
            val ri = r.right.coerceIn(0f, 1f)
            val b = r.bottom.coerceIn(0f, 1f)
            if (ri > l && b > t) SharedRect(l, t, ri, b) else null
        }.sortedWith(compareBy({ it.top }, { it.left }, { -it.width }, { -it.height }))

        if (cleaned.size <= 1) return cleaned
        val result = mutableListOf<SharedRect>()
        for (rect in cleaned) {
            val dupIdx = result.indexOfFirst { existing ->
                abs(existing.left - rect.left) <= safeEps &&
                    abs(existing.top - rect.top) <= safeEps &&
                    abs(existing.right - rect.right) <= safeEps &&
                    abs(existing.bottom - rect.bottom) <= safeEps
            }
            if (dupIdx < 0) {
                result.add(rect)
            } else {
                val existing = result[dupIdx]
                if (rect.width * rect.height > existing.width * existing.height) {
                    result[dupIdx] = rect
                }
            }
        }
        return result
    }

    /**
     * Computes subtle optical horizontal and vertical end-cap padding in normalized
     * coordinates scaled to the line height (returns `horizontalPad to verticalPad`).
     */
    fun computeOpticalLinePadding(
        rect: SharedRect,
        horizontalPadRatio: Float = 0.08f,
        verticalPadRatio: Float = 0.06f
    ): Pair<Float, Float> {
        val h = rect.height
        if (!h.isFinite() || h <= 0f) return 0f to 0f
        val hPad = (h * horizontalPadRatio.coerceAtLeast(0f)).coerceIn(0f, 0.012f)
        val vPad = (h * verticalPadRatio.coerceAtLeast(0f)).coerceIn(0f, 0.008f)
        return hPad to vPad
    }

    /**
     * Returns the optical underline Y coordinate (in canvas pixels) just below descenders.
     */
    fun computeUnderlineBaselineY(rect: SharedRect, canvasHeight: Float): Float {
        if (!canvasHeight.isFinite() || canvasHeight <= 0f || !rect.top.isFinite() || !rect.bottom.isFinite()) {
            return 0f
        }
        val offsetPx = (rect.height * canvasHeight * 0.08f).coerceIn(1f, 3.5f)
        return (rect.bottom * canvasHeight + offsetPx).coerceIn(0f, canvasHeight)
    }

    /**
     * Returns the optical strikethrough Y coordinate (in canvas pixels) aligned to the
     * visual x-height centerline (0.46 of line height) for Latin and Arabic legibility.
     */
    fun computeStrikethroughY(rect: SharedRect, canvasHeight: Float): Float {
        if (!canvasHeight.isFinite() || canvasHeight <= 0f || !rect.top.isFinite() || !rect.bottom.isFinite()) {
            return 0f
        }
        return ((rect.top + rect.height * 0.46f) * canvasHeight).coerceIn(0f, canvasHeight)
    }

    /**
     * Returns true when a dark icon/check tint gives stronger contrast over [colorHex]
     * than white, using WCAG sRGB relative luminance.
     */
    fun contrastCheckTintIsDark(colorHex: String): Boolean {
        val rgb = parseRgbHex(colorHex) ?: parseRgbHex(OtiumHighlightColor.fromHex(colorHex).hex) ?: return true
        val r = linearizeChannel(rgb.first)
        val g = linearizeChannel(rgb.second)
        val b = linearizeChannel(rgb.third)
        val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
        return luminance > 0.36f
    }

    /**
     * Resolves shared translucency, glow, border, and contrast parameters for a
     * highlight color on either light/cream or dark/AMOLED page surfaces.
     */
    fun resolveHighlightBlendPalette(
        colorHex: String,
        isDarkSurface: Boolean
    ): HighlightBlendPalette {
        val normalizedHex = if (parseRgbHex(colorHex) != null) {
            "#" + colorHex.trim().removePrefix("#").uppercase()
        } else {
            OtiumHighlightColor.fromHex(colorHex).hex
        }
        val useDarkCheck = contrastCheckTintIsDark(normalizedHex)
        return if (isDarkSurface) {
            HighlightBlendPalette(
                colorHex = normalizedHex,
                fillAlpha = 0.30f,
                selectedFillAlpha = 0.42f,
                edgeGlowAlpha = 0.45f,
                borderAlpha = 0.85f,
                useDarkCheckTint = useDarkCheck
            )
        } else {
            HighlightBlendPalette(
                colorHex = normalizedHex,
                fillAlpha = 0.34f,
                selectedFillAlpha = 0.46f,
                edgeGlowAlpha = 0f,
                borderAlpha = 0.70f,
                useDarkCheckTint = useDarkCheck
            )
        }
    }

    private fun parseRgbHex(hex: String): Triple<Float, Float, Float>? {
        val raw = hex.trim().removePrefix("#")
        val rgb6 = when (raw.length) {
            6 -> raw
            8 -> raw.substring(2) // strip ARGB alpha prefix
            else -> return null
        }
        if (!rgb6.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        val r = rgb6.substring(0, 2).toInt(16) / 255f
        val g = rgb6.substring(2, 4).toInt(16) / 255f
        val b = rgb6.substring(4, 6).toInt(16) / 255f
        return Triple(r, g, b)
    }

    private fun linearizeChannel(value: Float): Float =
        if (value <= 0.04045f) value / 12.92f
        else kotlin.math.exp(2.4 * kotlin.math.ln(((value + 0.055f) / 1.055f).toDouble())).toFloat()
}
