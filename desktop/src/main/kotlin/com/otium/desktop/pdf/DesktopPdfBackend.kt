package com.otium.desktop.pdf

import androidx.compose.ui.graphics.ImageBitmap
import com.otium.shared.core.NormalizedCropRect

/**
 * Clean backend abstraction for Desktop PDF rendering.
 * Currently backed by [PdfBoxDesktopBackend]; allows dropping in a native
 * PDFium or MuPDF backend later without changing any reader UI code.
 */
interface DesktopPdfBackend {
    val name: String
    suspend fun probeDocument(filePath: String, password: String? = null): PdfOpenStatus
    suspend fun getPageCount(filePath: String): Int
    suspend fun getPageAspectRatio(filePath: String, pageIndexZeroBased: Int): Float
    suspend fun renderPage(filePath: String, pageIndexZeroBased: Int, dpi: Float = 150f): ImageBitmap?
    suspend fun renderThumbnailForPage(filePath: String, pageIndexZeroBased: Int, dpi: Float = 40f): ImageBitmap?
    suspend fun renderRegion(
        filePath: String,
        pageIndexZeroBased: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        targetWidthPx: Int
    ): ImageBitmap?
    suspend fun detectPageCrop(filePath: String, pageIndexZeroBased: Int): NormalizedCropRect
    suspend fun evictDocument(filePath: String)
}
