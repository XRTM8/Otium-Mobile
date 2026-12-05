package com.otium.desktop.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

data class PdfTocItem(
    val title: String,
    val pageNumber: Int,
    val level: Int
)

object DesktopPdfRenderer {

    private val renderMutex = Mutex()
    private const val MAX_PAGE_CACHE_BYTES = 160L * 1024L * 1024L
    private var currentCacheBytes = 0L
    private val pageCache = object : LinkedHashMap<String, ImageBitmap>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            if (currentCacheBytes > MAX_PAGE_CACHE_BYTES && eldest != null) {
                currentCacheBytes -= estimateBytes(eldest.value)
                return true
            }
            return false
        }
    }

    private fun estimateBytes(bmp: ImageBitmap): Long = bmp.width.toLong() * bmp.height.toLong() * 4L

    private fun putPageCache(key: String, bmp: ImageBitmap) {
        val old = pageCache.remove(key)
        if (old != null) currentCacheBytes -= estimateBytes(old)
        currentCacheBytes += estimateBytes(bmp)
        pageCache[key] = bmp
    }
    private val thumbCache = object : LinkedHashMap<String, ImageBitmap>(80, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 80
    }

    suspend fun getPageCount(filePath: String): Int = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext 0
        runCatching {
            PDDocument.load(file).use { doc -> doc.numberOfPages }
        }.getOrDefault(0)
    }

    suspend fun renderThumbnail(filePath: String, dpi: Float = 42f): ImageBitmap? =
        renderThumbnailForPage(filePath, 0, dpi)

    suspend fun renderThumbnailForPage(
        filePath: String,
        pageIndexZeroBased: Int,
        dpi: Float = 36f
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "$filePath#thumb#$pageIndexZeroBased"
        thumbCache[key]?.let { return@withContext it }
        val file = File(filePath)
        if (!file.exists()) return@withContext null

        renderMutex.withLock {
            thumbCache[key]?.let { return@withLock it }
            runCatching {
                PDDocument.load(file).use { doc ->
                    if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@use null
                    val renderer = PDFRenderer(doc)
                    val buffered = renderer.renderImageWithDPI(pageIndexZeroBased, dpi, ImageType.RGB)
                    buffered.toComposeImageBitmap().also { thumbCache[key] = it }
                }
            }.getOrNull()
        }
    }

    suspend fun extractPageText(filePath: String, pageNumberOneBased: Int): String = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext ""
        runCatching {
            PDDocument.load(file).use { doc ->
                if (pageNumberOneBased !in 1..doc.numberOfPages) return@use ""
                PDFTextStripper().apply {
                    startPage = pageNumberOneBased
                    endPage = pageNumberOneBased
                }.getText(doc)?.trim().orEmpty()
            }
        }.getOrDefault("")
    }

    suspend fun extractPagesText(filePath: String): List<String> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            PDDocument.load(file).use { doc ->
                val stripper = PDFTextStripper()
                (1..doc.numberOfPages).map { pageNum ->
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    stripper.getText(doc) ?: ""
                }
            }
        }.getOrDefault(emptyList())
    }

    suspend fun extractOutline(filePath: String): List<PdfTocItem> = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext emptyList()
        runCatching {
            PDDocument.load(file).use { doc ->
                val outline = doc.documentCatalog?.documentOutline ?: return@use emptyList()
                val items = mutableListOf<PdfTocItem>()
                fun walk(node: PDOutlineItem?, level: Int) {
                    var current = node
                    while (current != null && items.size < 500) {
                        val destPage = runCatching { current.findDestinationPage(doc) }.getOrNull()
                        val pageIdx = if (destPage != null) doc.pages.indexOf(destPage) else -1
                        val title = current.title?.trim().orEmpty()
                        if (title.isNotEmpty() && pageIdx >= 0) {
                            items.add(PdfTocItem(title = title, pageNumber = pageIdx + 1, level = level))
                        }
                        if (current.hasChildren()) {
                            walk(current.firstChild, level + 1)
                        }
                        current = current.nextSibling
                    }
                }
                walk(outline.firstChild, 0)
                items
            }
        }.getOrDefault(emptyList())
    }

    suspend fun renderPage(filePath: String, pageIndexZeroBased: Int, dpi: Float = 150f): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val key = "$filePath#$pageIndexZeroBased@${dpi.toInt()}"
            pageCache[key]?.let { return@withContext it }
            val file = File(filePath)
            if (!file.exists()) return@withContext null

            renderMutex.withLock {
                pageCache[key]?.let { return@withLock it }
                runCatching {
                    PDDocument.load(file).use { doc ->
                        if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@use null
                        val renderer = PDFRenderer(doc)
                        val buffered = renderer.renderImageWithDPI(pageIndexZeroBased, dpi, ImageType.RGB)
                        buffered.toComposeImageBitmap().also { putPageCache(key, it) }
                    }
                }.getOrNull()
            }
        }
}
