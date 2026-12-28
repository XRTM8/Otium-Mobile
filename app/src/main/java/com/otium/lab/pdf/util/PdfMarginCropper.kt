package com.otium.lab.pdf.util

import android.graphics.Bitmap
import android.graphics.Color
import com.otium.lab.pdf.model.NormalizedRect
import kotlin.math.max
import kotlin.math.min

/**
 * Analyzes rendered PDF page bitmaps to detect non-white content bounds
 * so excessive outer margins can be cropped cleanly.
 */
object PdfMarginCropper {

    fun computeContentBounds(
        bitmap: Bitmap,
        whiteThreshold: Int = 242,
        paddingFraction: Float = 0.015f
    ): NormalizedRect {
        if (bitmap.isRecycled) return NormalizedRect(0f, 0f, 1f, 1f)
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return NormalizedRect(0f, 0f, 1f, 1f)

        val stepX = (w / 160).coerceAtLeast(1)
        val stepY = (h / 200).coerceAtLeast(1)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val px = bitmap.getPixel(x, y)
                val r = Color.red(px)
                val g = Color.green(px)
                val b = Color.blue(px)
                if (r < whiteThreshold || g < whiteThreshold || b < whiteThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
                x += stepX
            }
            y += stepY
        }

        if (maxX <= minX || maxY <= minY) {
            return NormalizedRect(0f, 0f, 1f, 1f)
        }

        val normL = (minX.toFloat() / w - paddingFraction).coerceIn(0f, 0.4f)
        val normT = (minY.toFloat() / h - paddingFraction).coerceIn(0f, 0.4f)
        val normR = ((maxX + stepX).toFloat() / w + paddingFraction).coerceIn(0.6f, 1f)
        val normB = ((maxY + stepY).toFloat() / h + paddingFraction).coerceIn(0.6f, 1f)

        if ((normR - normL) < 0.25f || (normB - normT) < 0.25f) {
            return NormalizedRect(0f, 0f, 1f, 1f)
        }
        return NormalizedRect(
            left = min(normL, 0.35f),
            top = min(normT, 0.35f),
            right = max(normR, 0.65f),
            bottom = max(normB, 0.65f)
        )
    }
}
