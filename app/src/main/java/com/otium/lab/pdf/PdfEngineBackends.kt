package com.otium.lab.pdf

import android.graphics.Bitmap
import android.net.Uri
import com.otium.lab.pdf.model.PdfOutlineItem
import com.otium.lab.pdf.model.PdfTextSpan

/**
 * Abstraction for PDF page rendering so the underlying native engine
 * (Android PdfRenderer today, PDFium C++ in the future) can be swapped
 * without modifying UI or state layers.
 */
interface PdfRenderBackend : AutoCloseable {
    val pageCount: Int
    val documentUri: Uri?
    fun getAspectRatio(pageIndex: Int): Float
    fun open(uri: Uri, name: String = "Untitled PDF", password: String? = null)
    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 1080): Bitmap
    suspend fun renderRegion(
        pageIndex: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        targetWidth: Int = 1440
    ): Bitmap?
    suspend fun renderThumbnail(pageIndex: Int, targetWidth: Int = 220): Bitmap
    fun trimMemory(keepPageIndex: Int? = null)
}

/**
 * Abstraction for PDF text extraction, outline parsing, and session caching.
 */
interface PdfTextBackend : AutoCloseable {
    fun setPassword(password: String?)
    suspend fun extractPageText(uri: Uri, pageIndex: Int): String
    suspend fun extractPageSpans(uri: Uri, pageIndex: Int): List<PdfTextSpan>
    fun getBulkCachedTexts(uri: Uri): Map<Int, String>
    fun clearCache()
}
