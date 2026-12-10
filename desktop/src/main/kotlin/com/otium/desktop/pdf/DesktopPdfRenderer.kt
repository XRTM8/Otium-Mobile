package com.otium.desktop.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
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

sealed interface PdfOpenStatus {
    data class Ready(val pageCount: Int) : PdfOpenStatus
    data object PasswordRequired : PdfOpenStatus
    data object Failed : PdfOpenStatus
}

object DesktopPdfRenderer {

    private val renderMutex = Mutex()
    private const val MAX_PAGE_CACHE_BYTES = 220L * 1024L * 1024L
    private const val MAX_OPEN_DOCS = 3
    private var currentCacheBytes = 0L

    private val docPool = object : LinkedHashMap<String, PDDocument>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PDDocument>?): Boolean {
            if (size > MAX_OPEN_DOCS && eldest != null) {
                runCatching { eldest.value.close() }
                return true
            }
            return false
        }
    }

    private val aspectRatioCache = HashMap<String, Float>()
    private val passwordCache = HashMap<String, String>()

    private val pageCache = object : LinkedHashMap<String, ImageBitmap>(48, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            if (currentCacheBytes > MAX_PAGE_CACHE_BYTES && eldest != null) {
                currentCacheBytes -= estimateBytes(eldest.value)
                return true
            }
            return false
        }
    }

    private val thumbCache = object : LinkedHashMap<String, ImageBitmap>(120, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 120
    }

    private fun estimateBytes(bmp: ImageBitmap): Long = bmp.width.toLong() * bmp.height.toLong() * 4L

    private fun putPageCache(key: String, bmp: ImageBitmap) {
        val old = pageCache.remove(key)
        if (old != null) currentCacheBytes -= estimateBytes(old)
        currentCacheBytes += estimateBytes(bmp)
        pageCache[key] = bmp
    }

    internal fun getPassword(filePath: String): String? = passwordCache[filePath]

    private fun obtainDocument(filePath: String): PDDocument? {
        docPool[filePath]?.let { return it }
        val file = File(filePath)
        if (!file.exists()) return null
        val pwd = passwordCache[filePath]
        return runCatching {
            (if (pwd != null) PDDocument.load(file, pwd) else PDDocument.load(file)).also { docPool[filePath] = it }
        }.getOrNull()
    }

    internal suspend fun <T> withDocument(filePath: String, block: (PDDocument) -> T): T? = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            val doc = obtainDocument(filePath) ?: return@withLock null
            block(doc)
        }
    }

    suspend fun probeDocument(filePath: String, password: String? = null): PdfOpenStatus = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            docPool[filePath]?.let { return@withLock PdfOpenStatus.Ready(it.numberOfPages) }
            val file = File(filePath)
            if (!file.exists()) return@withLock PdfOpenStatus.Failed
            try {
                val pwd = password ?: passwordCache[filePath]
                val doc = if (pwd != null) PDDocument.load(file, pwd) else PDDocument.load(file)
                if (pwd != null) passwordCache[filePath] = pwd
                docPool[filePath] = doc
                PdfOpenStatus.Ready(doc.numberOfPages)
            } catch (_: InvalidPasswordException) {
                PdfOpenStatus.PasswordRequired
            } catch (_: Exception) {
                PdfOpenStatus.Failed
            }
        }
    }

    suspend fun evictDocument(filePath: String) = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            docPool.remove(filePath)?.let { runCatching { it.close() } }
        }
    }

    suspend fun getPageCount(filePath: String): Int = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            obtainDocument(filePath)?.numberOfPages ?: 0
        }
    }

    suspend fun getPageAspectRatio(filePath: String, pageIndexZeroBased: Int): Float = withContext(Dispatchers.IO) {
        val key = "$filePath#$pageIndexZeroBased"
        renderMutex.withLock {
            aspectRatioCache[key]?.let { return@withLock it }
            val doc = obtainDocument(filePath) ?: return@withLock 1.414f
            if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@withLock 1.414f
            val box = doc.getPage(pageIndexZeroBased).mediaBox
            val rotation = doc.getPage(pageIndexZeroBased).rotation
            val w = if (rotation == 90 || rotation == 270) box.height else box.width
            val h = if (rotation == 90 || rotation == 270) box.width else box.height
            val ratio = if (w > 0f) (h / w).coerceIn(0.4f, 3.0f) else 1.414f
            aspectRatioCache[key] = ratio
            ratio
        }
    }

    suspend fun renderThumbnail(filePath: String, dpi: Float = 52f): ImageBitmap? =
        renderThumbnailForPage(filePath, 0, dpi)

    suspend fun renderThumbnailForPage(
        filePath: String,
        pageIndexZeroBased: Int,
        dpi: Float = 40f
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "$filePath#thumb#$pageIndexZeroBased@${dpi.toInt()}"
        renderMutex.withLock {
            thumbCache[key]?.let { return@withLock it }
            runCatching {
                val doc = obtainDocument(filePath) ?: return@withLock null
                if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@withLock null
                val renderer = PDFRenderer(doc)
                val buffered = renderer.renderImageWithDPI(pageIndexZeroBased, dpi, ImageType.RGB)
                buffered.toComposeImageBitmap().also { thumbCache[key] = it }
            }.getOrNull()
        }
    }

    suspend fun extractPageText(filePath: String, pageNumberOneBased: Int): String = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                val doc = obtainDocument(filePath) ?: return@withLock ""
                if (pageNumberOneBased !in 1..doc.numberOfPages) return@withLock ""
                PDFTextStripper().apply {
                    startPage = pageNumberOneBased
                    endPage = pageNumberOneBased
                }.getText(doc)?.trim().orEmpty()
            }.getOrDefault("")
        }
    }

    suspend fun extractPagesText(filePath: String): List<String> = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                val doc = obtainDocument(filePath) ?: return@withLock emptyList()
                val stripper = PDFTextStripper()
                (1..doc.numberOfPages).map { pageNum ->
                    stripper.startPage = pageNum
                    stripper.endPage = pageNum
                    stripper.getText(doc) ?: ""
                }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun extractOutline(filePath: String): List<PdfTocItem> = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            runCatching {
                val doc = obtainDocument(filePath) ?: return@withLock emptyList()
                val outline = doc.documentCatalog?.documentOutline ?: return@withLock emptyList()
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
            }.getOrDefault(emptyList())
        }
    }

    suspend fun renderPage(filePath: String, pageIndexZeroBased: Int, dpi: Float = 150f): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val key = "$filePath#$pageIndexZeroBased@${dpi.toInt()}"
            renderMutex.withLock {
                pageCache[key]?.let { return@withLock it }
                runCatching {
                    val doc = obtainDocument(filePath) ?: return@withLock null
                    if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@withLock null
                    val renderer = PDFRenderer(doc)
                    val buffered = renderer.renderImageWithDPI(pageIndexZeroBased, dpi, ImageType.RGB)
                    buffered.toComposeImageBitmap().also { putPageCache(key, it) }
                }.getOrNull()
            }
        }
}
