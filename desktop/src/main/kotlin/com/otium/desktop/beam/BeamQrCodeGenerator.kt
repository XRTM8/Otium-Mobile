package com.otium.desktop.beam

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.awt.image.BufferedImage

/**
 * Generates crisp black-on-white QR codes for zero-typing Beam v3 pairing.
 */
object BeamQrCodeGenerator {
    fun generate(content: String, sizePx: Int = 320): ImageBitmap? {
        if (content.isBlank() || sizePx < 64) return null
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val img = BufferedImage(matrix.width, matrix.height, BufferedImage.TYPE_INT_RGB)
            val black = 0xFF111827.toInt()
            val white = 0xFFFFFFFF.toInt()
            for (y in 0 until matrix.height) {
                for (x in 0 until matrix.width) {
                    img.setRGB(x, y, if (matrix.get(x, y)) black else white)
                }
            }
            img.toComposeImageBitmap()
        }.onFailure { err ->
            System.err.println("BeamQrCodeGenerator failed: ${err.message}")
        }.getOrNull()
    }
}
