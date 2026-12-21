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
        if (width <= 0 || height <= 0 || luminance.size < width * height) {
            return NormalizedCropRect()
        }

        val maxLeft = (width * maxMarginFraction).toInt()
        val minRight = width - maxLeft - 1
        val maxTop = (height * maxMarginFraction).toInt()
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
                if (isDarkAt(x, top) && ++dark >= minDarkPixelsPerLine) break
                x++
            }
            if (dark >= minDarkPixelsPerLine) break
            top++
        }

        var bottom = height - 1
        while (bottom > minBottom) {
            var dark = 0
            var x = 0
            while (x < width) {
                if (isDarkAt(x, bottom) && ++dark >= minDarkPixelsPerLine) break
                x++
            }
            if (dark >= minDarkPixelsPerLine) break
            bottom--
        }

        var left = 0
        while (left < maxLeft) {
            var dark = 0
            var y = top
            while (y <= bottom) {
                if (isDarkAt(left, y) && ++dark >= minDarkPixelsPerLine) break
                y++
            }
            if (dark >= minDarkPixelsPerLine) break
            left++
        }

        var right = width - 1
        while (right > minRight) {
            var dark = 0
            var y = top
            while (y <= bottom) {
                if (isDarkAt(right, y) && ++dark >= minDarkPixelsPerLine) break
                y++
            }
            if (dark >= minDarkPixelsPerLine) break
            right--
        }

        if (right <= left || bottom <= top) return NormalizedCropRect()

        val l = ((left.toFloat() / width) - paddingFraction).coerceIn(0f, maxMarginFraction)
        val t = ((top.toFloat() / height) - paddingFraction).coerceIn(0f, maxMarginFraction)
        val r = (((right + 1).toFloat() / width) + paddingFraction).coerceIn(1f - maxMarginFraction, 1f)
        val b = (((bottom + 1).toFloat() / height) + paddingFraction).coerceIn(1f - maxMarginFraction, 1f)

        return if (r - l < 0.2f || b - t < 0.2f) NormalizedCropRect() else NormalizedCropRect(l, t, r, b)
    }
}
