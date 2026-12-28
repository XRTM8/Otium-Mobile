package com.otium.shared.core

/**
 * Normalized crop bounds in [0..1] page coordinates.
 */
data class NormalizedCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    val widthFraction: Float get() = (right - left).coerceIn(0.05f, 1f)
    val heightFraction: Float get() = (bottom - top).coerceIn(0.05f, 1f)
    val isCropped: Boolean get() = left > 0.01f || top > 0.01f || right < 0.99f || bottom < 0.99f
}

/**
 * Pure, dependency-free smart margin detector for scanned PDFs.
 * Operates on a grayscale luminance row-major array (0 = black, 255 = white).
 */
object AutoCropDetector {

    fun detectContentBounds(
        luminance: ByteArray,
        width: Int,
        height: Int,
        whiteThreshold: Int = 240,
        paddingFraction: Float = 0.02f,
        maxMarginFraction: Float = 0.30f,
        minDarkPixelsPerLine: Int = 2
    ): NormalizedCropRect {
        if (width <= 0 || height <= 0 || luminance.size.toLong() < width.toLong() * height.toLong()) {
            return NormalizedCropRect()
        }

        val safeMaxMargin = maxMarginFraction.coerceIn(0f, 0.45f)
        val safePadding = paddingFraction.coerceAtLeast(0f)
        val safeMinDark = minDarkPixelsPerLine.coerceAtLeast(1)

        val maxLeft = (width * safeMaxMargin).toInt()
        val minRight = width - maxLeft - 1
        val maxTop = (height * safeMaxMargin).toInt()
        val minBottom = height - maxTop - 1

        fun isDarkAt(x: Int, y: Int): Boolean {
            val luma = luminance[y * width + x].toInt() and 0xFF
            return luma < whiteThreshold
        }

        var top = 0
        while (top < maxTop) {
            var dark = 0
            var x = 0
            while (x < width) {
                if (isDarkAt(x, top) && ++dark >= safeMinDark) break
                x++
            }
            if (dark >= safeMinDark) break
            top++
        }

        var bottom = height - 1
        while (bottom > minBottom) {
            var dark = 0
            var x = 0
            while (x < width) {
                if (isDarkAt(x, bottom) && ++dark >= safeMinDark) break
                x++
            }
            if (dark >= safeMinDark) break
            bottom--
        }

        var left = 0
        while (left < maxLeft) {
            var dark = 0
            var y = top
            while (y <= bottom) {
                if (isDarkAt(left, y) && ++dark >= safeMinDark) break
                y++
            }
            if (dark >= safeMinDark) break
            left++
        }

        var right = width - 1
        while (right > minRight) {
            var dark = 0
            var y = top
            while (y <= bottom) {
                if (isDarkAt(right, y) && ++dark >= safeMinDark) break
                y++
            }
            if (dark >= safeMinDark) break
            right--
        }

        if (right <= left || bottom <= top) return NormalizedCropRect()

        val l = ((left.toFloat() / width) - safePadding).coerceIn(0f, safeMaxMargin)
        val t = ((top.toFloat() / height) - safePadding).coerceIn(0f, safeMaxMargin)
        val r = (((right + 1).toFloat() / width) + safePadding).coerceIn(1f - safeMaxMargin, 1f)
        val b = (((bottom + 1).toFloat() / height) + safePadding).coerceIn(1f - safeMaxMargin, 1f)

        return if (r - l < 0.2f || b - t < 0.2f) NormalizedCropRect() else NormalizedCropRect(l, t, r, b)
    }
}
