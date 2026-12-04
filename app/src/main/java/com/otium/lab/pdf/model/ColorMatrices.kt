package com.otium.lab.pdf.model

import androidx.compose.ui.graphics.ColorMatrix

val InvertColorMatrix = ColorMatrix(
    floatArrayOf(
        -1f,  0f,  0f,  0f, 255f,
         0f, -1f,  0f,  0f, 255f,
         0f,  0f, -1f,  0f, 255f,
         0f,  0f,  0f,  1f,   0f
    )
)

// Warm parchment tint that preserves crisp black ink while warming white paper
val SepiaColorMatrix = ColorMatrix(
    floatArrayOf(
        1.00f, 0.00f, 0.00f, 0f,  0f,
        0.00f, 0.94f, 0.00f, 0f,  0f,
        0.00f, 0.00f, 0.84f, 0f,  0f,
        0.00f, 0.00f, 0.00f, 1f,  0f
    )
)

fun buildPageColorMatrix(mode: PageColorMode, contrast: Float): ColorMatrix? {
    val c = contrast.coerceIn(1.0f, 1.8f)
    if (mode == PageColorMode.ORIGINAL && c <= 1.01f) return null

    val result = when (mode) {
        PageColorMode.AMOLED_BLACK -> ColorMatrix(InvertColorMatrix.values.copyOf())
        PageColorMode.SEPIA -> ColorMatrix(SepiaColorMatrix.values.copyOf())
        PageColorMode.ORIGINAL -> ColorMatrix()
    }
    if (c > 1.01f) {
        val translate = 128f * (1f - c)
        val contrastMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        result.timesAssign(contrastMatrix)
    }
    return result
}
