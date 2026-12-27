package com.otium.desktop.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.otium.shared.core.AutoCropDetector
import com.otium.shared.core.NormalizedCropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import org.apache.pdfbox.rendering.ImageType
import org.apache.pdfbox.rendering.PDFRenderer
import org.apache.pdfbox.text.PDFTextStripper
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap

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

object DesktopPdfRenderer : DesktopPdfBackend {
    override val name: String = "PDFBox"

    private val poolMutex = Mutex()
    private val cacheMutex = Mutex()
    private val textExtractMutex = Mutex()
    private val docMutexes = ConcurrentHashMap<String, Mutex>()
    private const val MAX_PAGE_CACHE_BYTES = 220L * 1024L * 1024L
    private const val MAX_TILE_CACHE_BYTES = 96L * 1024L * 1024L
    private const val MAX_OPEN_DOCS = 6
    private var currentCacheBytes = 0L
    private var currentTileCacheBytes = 0L

    private class OpenDocEntry(val doc: PDDocument) {
        val renderer: PDFRenderer = PDFRenderer(doc)
    }

    private val docPool = object : LinkedHashMap<String, OpenDocEntry>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, OpenDocEntry>?): Boolean {
            if (size > MAX_OPEN_DOCS && eldest != null) {
                runCatching { eldest.value.doc.close() }
                return true
            }
            return false
        }
    }

    private val aspectRatioCache = ConcurrentHashMap<String, Float>()
    private val passwordCache = ConcurrentHashMap<String, String>()

    private val pageCache = LinkedHashMap<String, ImageBitmap>(48, 0.75f, true)
    private val tileCache = LinkedHashMap<String, ImageBitmap>(48, 0.75f, true)

    private val thumbCache = object : LinkedHashMap<String, ImageBitmap>(120, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 120
    }

    private val pageTextCache = object : LinkedHashMap<String, List<String>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?): Boolean = size > 6
    }

    private fun docMutex(filePath: String): Mutex = docMutexes.computeIfAbsent(filePath) { Mutex() }

    private fun bucketDpi(dpi: Float): Int = when {
        dpi <= 78f -> 72
        dpi <= 108f -> 96
        dpi <= 135f -> 120
        dpi <= 170f -> 150
        dpi <= 216f -> 192
        dpi <= 270f -> 240
        dpi <= 330f -> 300
        else -> 360
    }

    private fun estimateBytes(bmp: ImageBitmap): Long = bmp.width.toLong() * bmp.height.toLong() * 4L

    private fun putPageCache(key: String, bmp: ImageBitmap) {
        val old = pageCache.remove(key)
        if (old != null) currentCacheBytes -= estimateBytes(old)
        currentCacheBytes += estimateBytes(bmp)
        pageCache[key] = bmp
        val iter = pageCache.entries.iterator()
        while (currentCacheBytes > MAX_PAGE_CACHE_BYTES && iter.hasNext()) {
            val eldest = iter.next()
            currentCacheBytes -= estimateBytes(eldest.value)
            iter.remove()
        }
    }

    private fun putTileCache(key: String, bmp: ImageBitmap) {
        val old = tileCache.remove(key)
        if (old != null) currentTileCacheBytes -= estimateBytes(old)
        currentTileCacheBytes += estimateBytes(bmp)
        tileCache[key] = bmp
        val iter = tileCache.entries.iterator()
        while (currentTileCacheBytes > MAX_TILE_CACHE_BYTES && iter.hasNext()) {
            val eldest = iter.next()
            currentTileCacheBytes -= estimateBytes(eldest.value)
            iter.remove()
        }
    }

    internal fun getPassword(filePath: String): String? = passwordCache[filePath]

    private suspend fun obtainEntry(filePath: String): OpenDocEntry? = poolMutex.withLock {
        docPool[filePath]?.let { return@withLock it }
        val file = File(filePath)
        if (!file.exists()) return@withLock null
        val pwd = passwordCache[filePath]
        runCatching {
            val doc = if (pwd != null) Loader.loadPDF(file, pwd) else Loader.loadPDF(file)
            OpenDocEntry(doc).also { docPool[filePath] = it }
        }.getOrNull()
    }

    internal suspend fun <T> withDocument(filePath: String, block: (PDDocument) -> T): T? = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            val entry = obtainEntry(filePath) ?: return@withLock null
            block(entry.doc)
        }
    }

    override suspend fun probeDocument(filePath: String, password: String?): PdfOpenStatus = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            poolMutex.withLock {
                docPool[filePath]?.let { return@withContext PdfOpenStatus.Ready(it.doc.numberOfPages) }
            }
            val file = File(filePath)
            if (!file.exists()) return@withLock PdfOpenStatus.Failed
            try {
                val pwd = password ?: passwordCache[filePath]
                val doc = if (pwd != null) Loader.loadPDF(file, pwd) else Loader.loadPDF(file)
                if (pwd != null) passwordCache[filePath] = pwd
                poolMutex.withLock { docPool[filePath] = OpenDocEntry(doc) }
                PdfOpenStatus.Ready(doc.numberOfPages)
            } catch (_: InvalidPasswordException) {
                PdfOpenStatus.PasswordRequired
            } catch (_: Exception) {
                PdfOpenStatus.Failed
            }
        }
    }

    override suspend fun evictDocument(filePath: String): Unit = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            poolMutex.withLock {
                docPool.remove(filePath)?.let { runCatching { it.doc.close() } }
            }
            passwordCache.remove(filePath)
            val prefix = "$filePath#"
            cacheMutex.withLock {
                val pageIter = pageCache.entries.iterator()
                while (pageIter.hasNext()) {
                    val entry = pageIter.next()
                    if (entry.key.startsWith(prefix)) {
                        currentCacheBytes -= estimateBytes(entry.value)
                        pageIter.remove()
                    }
                }
                val tileIter = tileCache.entries.iterator()
                while (tileIter.hasNext()) {
                    val entry = tileIter.next()
                    if (entry.key.startsWith(prefix)) {
                        currentTileCacheBytes -= estimateBytes(entry.value)
                        tileIter.remove()
                    }
                }
                val thumbIter = thumbCache.entries.iterator()
                while (thumbIter.hasNext()) {
                    if (thumbIter.next().key.startsWith(prefix)) thumbIter.remove()
                }
            }
            aspectRatioCache.keys.removeAll { it.startsWith(prefix) }
        }
        textExtractMutex.withLock {
            pageTextCache.remove(filePath)
        }
    }

    override suspend fun getPageCount(filePath: String): Int = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            obtainEntry(filePath)?.doc?.numberOfPages ?: 0
        }
    }

    override suspend fun getPageAspectRatio(filePath: String, pageIndexZeroBased: Int): Float = withContext(Dispatchers.IO) {
        val key = "$filePath#$pageIndexZeroBased"
        aspectRatioCache[key]?.let { return@withContext it }
        docMutex(filePath).withLock {
            aspectRatioCache[key]?.let { return@withLock it }
            val doc = obtainEntry(filePath)?.doc ?: return@withLock 1.414f
            if (pageIndexZeroBased !in 0 until doc.numberOfPages) return@withLock 1.414f
            val page = doc.getPage(pageIndexZeroBased)
            val box = page.cropBox ?: page.mediaBox
            val rotation = page.rotation
            val w = if (rotation == 90 || rotation == 270) box.height else box.width
            val h = if (rotation == 90 || rotation == 270) box.width else box.height
            val ratio = if (w > 0f) (h / w).coerceIn(0.4f, 3.0f) else 1.414f
            aspectRatioCache[key] = ratio
            ratio
        }
    }

    suspend fun renderThumbnail(filePath: String, dpi: Float = 52f): ImageBitmap? =
        renderThumbnailForPage(filePath, 0, dpi)

    override suspend fun renderThumbnailForPage(
        filePath: String,
        pageIndexZeroBased: Int,
        dpi: Float
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "$filePath#thumb#$pageIndexZeroBased@${dpi.toInt()}"
        cacheMutex.withLock { thumbCache[key] }?.let { return@withContext it }
        docMutex(filePath).withLock {
            cacheMutex.withLock { thumbCache[key] }?.let { return@withLock it }
            runCatching {
                val entry = obtainEntry(filePath) ?: return@withLock null
                if (pageIndexZeroBased !in 0 until entry.doc.numberOfPages) return@withLock null
                val buffered = entry.renderer.renderImageWithDPI(pageIndexZeroBased, dpi, ImageType.RGB)
                buffered.toComposeImageBitmap().also { bmp ->
                    cacheMutex.withLock { thumbCache[key] = bmp }
                }
            }.getOrNull()
        }
    }

    suspend fun extractPageText(filePath: String, pageNumberOneBased: Int): String = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            runCatching {
                val doc = obtainEntry(filePath)?.doc ?: return@withLock ""
                if (pageNumberOneBased !in 1..doc.numberOfPages) return@withLock ""
                PDFTextStripper().apply {
                    startPage = pageNumberOneBased
                    endPage = pageNumberOneBased
                }.getText(doc)?.trim().orEmpty()
            }.getOrDefault("")
        }
    }

    fun extractPagesTextFlow(filePath: String): Flow<Pair<Int, String>> = flow {
        val cached = textExtractMutex.withLock { pageTextCache[filePath] }
        if (cached != null) {
            cached.forEachIndexed { idx, txt -> emit((idx + 1) to txt) }
            return@flow
        }
        val file = File(filePath)
        if (!file.exists()) return@flow
        val pwd = passwordCache[filePath]
        val collected = mutableListOf<String>()
        val doc = runCatching {
            if (pwd != null) {
                Loader.loadPDF(file, pwd)
            } else {
                Loader.loadPDF(file)
            }
        }.getOrNull() ?: return@flow

        doc.use {
            val stripper = PDFTextStripper()
            for (pageNum in 1..it.numberOfPages) {
                stripper.startPage = pageNum
                stripper.endPage = pageNum
                val text = runCatching { stripper.getText(it) ?: "" }.getOrDefault("")
                collected.add(text)
                emit(pageNum to text)
            }
        }
        textExtractMutex.withLock { pageTextCache[filePath] = collected }
    }.flowOn(Dispatchers.IO)

    suspend fun extractPagesText(filePath: String): List<String> = withContext(Dispatchers.IO) {
        textExtractMutex.withLock { pageTextCache[filePath] }?.let { return@withContext it }
        val result = mutableListOf<String>()
        extractPagesTextFlow(filePath).collect { (_, text) -> result.add(text) }
        result
    }

    suspend fun extractOutline(filePath: String): List<PdfTocItem> = withContext(Dispatchers.IO) {
        docMutex(filePath).withLock {
            runCatching {
                val doc = obtainEntry(filePath)?.doc ?: return@withLock emptyList()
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

    override suspend fun renderPage(filePath: String, pageIndexZeroBased: Int, dpi: Float): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val bucket = bucketDpi(dpi)
            val key = "$filePath#$pageIndexZeroBased@$bucket"
            cacheMutex.withLock { pageCache[key] }?.let { return@withContext it }
            docMutex(filePath).withLock {
                cacheMutex.withLock { pageCache[key] }?.let { return@withLock it }
                try {
                    val entry = obtainEntry(filePath) ?: return@withLock null
                    if (pageIndexZeroBased !in 0 until entry.doc.numberOfPages) return@withLock null
                    val buffered = entry.renderer.renderImageWithDPI(pageIndexZeroBased, bucket.toFloat(), ImageType.RGB)
                    if (buffered.width <= 0 || buffered.height <= 0) return@withLock null
                    buffered.toComposeImageBitmap().also { bmp ->
                        cacheMutex.withLock { putPageCache(key, bmp) }
                    }
                } catch (t: Throwable) {
                    System.err.println("DesktopPdfRenderer.renderPage failed for $filePath page=$pageIndexZeroBased dpi=$bucket: ${t.message}")
                    null
                }
            }
        }

    override suspend fun renderRegion(
        filePath: String,
        pageIndexZeroBased: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        targetWidthPx: Int
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val l = normLeft.coerceIn(0f, 0.95f)
        val t = normTop.coerceIn(0f, 0.95f)
        val ri = normRight.coerceIn(l + 0.05f, 1f)
        val b = normBottom.coerceIn(t + 0.05f, 1f)
        val outW = targetWidthPx.coerceIn(256, 2560)
        val key = "$filePath#tile#$pageIndexZeroBased#${(l * 1000).toInt()}_${(t * 1000).toInt()}_${(ri * 1000).toInt()}_${(b * 1000).toInt()}@$outW"
        cacheMutex.withLock { tileCache[key] }?.let { return@withContext it }

        docMutex(filePath).withLock {
            cacheMutex.withLock { tileCache[key] }?.let { return@withLock it }
            try {
                val entry = obtainEntry(filePath) ?: return@withLock null
                if (pageIndexZeroBased !in 0 until entry.doc.numberOfPages) return@withLock null
                val page = entry.doc.getPage(pageIndexZeroBased)
                val box = page.cropBox ?: page.mediaBox
                val rot = page.rotation
                val pageW = if (rot == 90 || rot == 270) box.height else box.width
                val pageH = if (rot == 90 || rot == 270) box.width else box.height
                if (pageW <= 0f || pageH <= 0f) return@withLock null

                // Render with PDFBox's rock-solid renderImageWithDPI and crop via getSubimage
                // instead of manual Graphics2D translate/clipRect + renderPageToGraphics, which can
                // produce blank white regions on zoomed/translated/rotated pages.
                val regionFracW = (ri - l).coerceIn(0.05f, 1f)
                val desiredFullWidthPx = (outW / regionFracW).coerceIn(512f, 3200f)
                val renderDpi = ((desiredFullWidthPx / pageW) * 72f).coerceIn(72f, 300f)
                val fullImage = entry.renderer.renderImageWithDPI(pageIndexZeroBased, renderDpi, ImageType.RGB)
                val imgW = fullImage.width
                val imgH = fullImage.height
                if (imgW <= 0 || imgH <= 0) return@withLock null

                val cropX = (l * imgW).toInt().coerceIn(0, (imgW - 1).coerceAtLeast(0))
                val cropY = (t * imgH).toInt().coerceIn(0, (imgH - 1).coerceAtLeast(0))
                val cropW = ((ri - l) * imgW).toInt().coerceIn(1, imgW - cropX)
                val cropH = ((b - t) * imgH).toInt().coerceIn(1, imgH - cropY)
                val sub = fullImage.getSubimage(cropX, cropY, cropW, cropH)
                val croppedCopy = BufferedImage(sub.width, sub.height, BufferedImage.TYPE_INT_RGB)
                val g = croppedCopy.createGraphics()
                try {
                    g.drawImage(sub, 0, 0, null)
                } finally {
                    g.dispose()
                }
                croppedCopy.toComposeImageBitmap().also { bmp ->
                    cacheMutex.withLock { putTileCache(key, bmp) }
                }
            } catch (t: Throwable) {
                System.err.println("DesktopPdfRenderer.renderRegion failed for $filePath page=$pageIndexZeroBased: ${t.message}")
                null
            }
        }
    }

    override suspend fun detectPageCrop(filePath: String, pageIndexZeroBased: Int): NormalizedCropRect =
        withContext(Dispatchers.IO) {
            docMutex(filePath).withLock {
                runCatching {
                    val entry = obtainEntry(filePath) ?: return@withLock NormalizedCropRect()
                    if (pageIndexZeroBased !in 0 until entry.doc.numberOfPages) return@withLock NormalizedCropRect()
                    val buffered = entry.renderer.renderImageWithDPI(pageIndexZeroBased, 36f, ImageType.GRAY)
                    val w = buffered.width
                    val h = buffered.height
                    val luma = ByteArray(w * h)
                    var idx = 0
                    for (y in 0 until h) {
                        for (x in 0 until w) {
                            luma[idx++] = (buffered.getRGB(x, y) and 0xFF).toByte()
                        }
                    }
                    AutoCropDetector.detectContentBounds(luma, w, h)
                }.getOrDefault(NormalizedCropRect())
            }
        }
}
