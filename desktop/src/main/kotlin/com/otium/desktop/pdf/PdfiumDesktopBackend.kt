package com.otium.desktop.pdf

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.otium.shared.core.AutoCropDetector
import com.otium.shared.core.NormalizedCropRect
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.ConcurrentHashMap

private interface PdfiumNative : Library {
    fun FPDF_InitLibrary()
    fun FPDF_DestroyLibrary()
    fun FPDF_LoadDocument(file_path: String, password: String?): Pointer?
    fun FPDF_GetLastError(): Int
    fun FPDF_CloseDocument(document: Pointer)
    fun FPDF_GetPageCount(document: Pointer): Int
    fun FPDF_LoadPage(document: Pointer, page_index: Int): Pointer?
    fun FPDF_ClosePage(page: Pointer)
    fun FPDF_GetPageWidthF(page: Pointer): Float
    fun FPDF_GetPageHeightF(page: Pointer): Float
    fun FPDFBitmap_Create(width: Int, height: Int, alpha: Int): Pointer?
    fun FPDFBitmap_FillRect(bitmap: Pointer, left: Int, top: Int, width: Int, height: Int, color: Int)
    fun FPDF_RenderPageBitmap(
        bitmap: Pointer,
        page: Pointer,
        start_x: Int,
        start_y: Int,
        size_x: Int,
        size_y: Int,
        rotate: Int,
        flags: Int
    )
    fun FPDFBitmap_GetBuffer(bitmap: Pointer): Pointer?
    fun FPDFBitmap_GetStride(bitmap: Pointer): Int
    fun FPDFBitmap_Destroy(bitmap: Pointer)
}

/**
 * High-speed native PDFium rendering backend (same PDF engine used by Google Chrome & Edge).
 * Falls back cleanly to [DesktopPdfRenderer] (PDFBox) on platforms where pdfium.dll is unavailable.
 */
object PdfiumDesktopBackend : DesktopPdfBackend {
    override val name: String = "PDFium"

    private const val FPDF_ERR_PASSWORD = 4
    private const val FPDF_ANNOT = 0x01
    private const val MAX_OPEN_DOCS = 6
    private const val MAX_PAGE_CACHE_BYTES = 220L * 1024L * 1024L

    private val native: PdfiumNative? by lazy {
        runCatching {
            val options = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
            val lib = Native.load("pdfium", PdfiumNative::class.java, options)
            lib.FPDF_InitLibrary()
            lib
        }.onFailure { err ->
            System.err.println("PdfiumDesktopBackend unavailable, falling back to PDFBox: ${err.message}")
        }.getOrNull()
    }

    val isAvailable: Boolean
        get() = native != null

    // PDFium C API is not thread-safe; serialize all native calls on one mutex.
    private val pdfiumMutex = Mutex()
    private val cacheMutex = Mutex()
    private val aspectRatioCache = ConcurrentHashMap<String, Float>()
    private val passwordCache = ConcurrentHashMap<String, String>()
    private var currentCacheBytes = 0L

    private val docPool = object : LinkedHashMap<String, Pointer>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pointer>?): Boolean {
            if (size > MAX_OPEN_DOCS && eldest != null) {
                native?.let { runCatching { it.FPDF_CloseDocument(eldest.value) } }
                return true
            }
            return false
        }
    }

    private val pageCache = LinkedHashMap<String, ImageBitmap>(48, 0.75f, true)
    private val thumbCache = object : LinkedHashMap<String, ImageBitmap>(120, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean = size > 120
    }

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

    private fun openDocLocked(lib: PdfiumNative, filePath: String, password: String?): Pointer? {
        docPool[filePath]?.let { return it }
        val file = File(filePath)
        if (!file.exists()) return null
        val pwd = password ?: passwordCache[filePath]
        val doc = lib.FPDF_LoadDocument(file.absolutePath, pwd)
        if (doc != null) {
            if (pwd != null) passwordCache[filePath] = pwd
            docPool[filePath] = doc
        }
        return doc
    }

    private fun renderPageToBufferedImage(
        lib: PdfiumNative,
        doc: Pointer,
        pageIndex: Int,
        dpi: Float
    ): BufferedImage? {
        val page = lib.FPDF_LoadPage(doc, pageIndex) ?: return null
        try {
            val pageW = lib.FPDF_GetPageWidthF(page)
            val pageH = lib.FPDF_GetPageHeightF(page)
            if (pageW <= 0f || pageH <= 0f) return null

            val scale = dpi / 72f
            var outW = (pageW * scale).toInt().coerceAtLeast(1)
            var outH = (pageH * scale).toInt().coerceAtLeast(1)
            val maxDim = 3200
            if (outW > maxDim || outH > maxDim) {
                val factor = maxDim.toFloat() / maxOf(outW, outH).toFloat()
                outW = (outW * factor).toInt().coerceAtLeast(1)
                outH = (outH * factor).toInt().coerceAtLeast(1)
            }

            val bitmap = lib.FPDFBitmap_Create(outW, outH, 0) ?: return null
            try {
                lib.FPDFBitmap_FillRect(bitmap, 0, 0, outW, outH, 0xFFFFFFFF.toInt())
                lib.FPDF_RenderPageBitmap(bitmap, page, 0, 0, outW, outH, 0, FPDF_ANNOT)
                val bufPtr = lib.FPDFBitmap_GetBuffer(bitmap) ?: return null
                val stride = lib.FPDFBitmap_GetStride(bitmap)
                val totalBytes = stride.toLong() * outH.toLong()
                if (stride <= 0 || totalBytes <= 0L || totalBytes > Int.MAX_VALUE) return null
                val raw = bufPtr.getByteArray(0L, totalBytes.toInt())
                val image = BufferedImage(outW, outH, BufferedImage.TYPE_INT_RGB)
                val rowPixels = IntArray(outW)
                for (y in 0 until outH) {
                    val rowOffset = y * stride
                    for (x in 0 until outW) {
                        val i = rowOffset + x * 4
                        val b = raw[i].toInt() and 0xFF
                        val g = raw[i + 1].toInt() and 0xFF
                        val r = raw[i + 2].toInt() and 0xFF
                        rowPixels[x] = (r shl 16) or (g shl 8) or b
                    }
                    image.setRGB(0, y, outW, 1, rowPixels, 0, outW)
                }
                return image
            } finally {
                lib.FPDFBitmap_Destroy(bitmap)
            }
        } finally {
            lib.FPDF_ClosePage(page)
        }
    }

    override suspend fun probeDocument(filePath: String, password: String?): PdfOpenStatus = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext DesktopPdfRenderer.probeDocument(filePath, password)
        pdfiumMutex.withLock {
            val existing = docPool[filePath]
            if (existing != null) {
                return@withLock PdfOpenStatus.Ready(lib.FPDF_GetPageCount(existing))
            }
            val file = File(filePath)
            if (!file.exists()) return@withLock PdfOpenStatus.Failed
            val pwd = password ?: passwordCache[filePath]
            val doc = lib.FPDF_LoadDocument(file.absolutePath, pwd)
            if (doc != null) {
                if (pwd != null) passwordCache[filePath] = pwd
                docPool[filePath] = doc
                return@withLock PdfOpenStatus.Ready(lib.FPDF_GetPageCount(doc))
            }
            val err = lib.FPDF_GetLastError()
            if (err == FPDF_ERR_PASSWORD) PdfOpenStatus.PasswordRequired else PdfOpenStatus.Failed
        }
    }

    override suspend fun getPageCount(filePath: String): Int = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext DesktopPdfRenderer.getPageCount(filePath)
        pdfiumMutex.withLock {
            val doc = openDocLocked(lib, filePath, null) ?: return@withLock 0
            lib.FPDF_GetPageCount(doc)
        }
    }

    override suspend fun getPageAspectRatio(filePath: String, pageIndexZeroBased: Int): Float = withContext(Dispatchers.IO) {
        val key = "$filePath#$pageIndexZeroBased"
        aspectRatioCache[key]?.let { return@withContext it }
        val lib = native ?: return@withContext DesktopPdfRenderer.getPageAspectRatio(filePath, pageIndexZeroBased)
        pdfiumMutex.withLock {
            aspectRatioCache[key]?.let { return@withLock it }
            val doc = openDocLocked(lib, filePath, null) ?: return@withLock 1.414f
            if (pageIndexZeroBased !in 0 until lib.FPDF_GetPageCount(doc)) return@withLock 1.414f
            val page = lib.FPDF_LoadPage(doc, pageIndexZeroBased) ?: return@withLock 1.414f
            try {
                val w = lib.FPDF_GetPageWidthF(page)
                val h = lib.FPDF_GetPageHeightF(page)
                val ratio = if (w > 0f) (h / w).coerceIn(0.4f, 3.0f) else 1.414f
                aspectRatioCache[key] = ratio
                ratio
            } finally {
                lib.FPDF_ClosePage(page)
            }
        }
    }

    override suspend fun renderPage(filePath: String, pageIndexZeroBased: Int, dpi: Float): ImageBitmap? =
        withContext(Dispatchers.IO) {
            val lib = native ?: return@withContext DesktopPdfRenderer.renderPage(filePath, pageIndexZeroBased, dpi)
            val bucket = bucketDpi(dpi)
            val key = "$filePath#$pageIndexZeroBased@$bucket"
            cacheMutex.withLock { pageCache[key] }?.let { return@withContext it }

            val image = pdfiumMutex.withLock {
                try {
                    val doc = openDocLocked(lib, filePath, null) ?: return@withLock null
                    if (pageIndexZeroBased !in 0 until lib.FPDF_GetPageCount(doc)) return@withLock null
                    renderPageToBufferedImage(lib, doc, pageIndexZeroBased, bucket.toFloat())
                } catch (t: Throwable) {
                    System.err.println("PdfiumDesktopBackend.renderPage failed: ${t.message}")
                    null
                }
            } ?: return@withContext DesktopPdfRenderer.renderPage(filePath, pageIndexZeroBased, dpi)

            image.toComposeImageBitmap().also { bmp ->
                cacheMutex.withLock { putPageCache(key, bmp) }
            }
        }

    override suspend fun renderThumbnailForPage(
        filePath: String,
        pageIndexZeroBased: Int,
        dpi: Float
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val lib = native ?: return@withContext DesktopPdfRenderer.renderThumbnailForPage(filePath, pageIndexZeroBased, dpi)
        val key = "$filePath#thumb#$pageIndexZeroBased@${dpi.toInt()}"
        cacheMutex.withLock { thumbCache[key] }?.let { return@withContext it }

        val image = pdfiumMutex.withLock {
            runCatching {
                val doc = openDocLocked(lib, filePath, null) ?: return@withLock null
                if (pageIndexZeroBased !in 0 until lib.FPDF_GetPageCount(doc)) return@withLock null
                renderPageToBufferedImage(lib, doc, pageIndexZeroBased, dpi)
            }.getOrNull()
        } ?: return@withContext DesktopPdfRenderer.renderThumbnailForPage(filePath, pageIndexZeroBased, dpi)

        image.toComposeImageBitmap().also { bmp ->
            cacheMutex.withLock { thumbCache[key] = bmp }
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
        val lib = native ?: return@withContext DesktopPdfRenderer.renderRegion(
            filePath, pageIndexZeroBased, normLeft, normTop, normRight, normBottom, targetWidthPx
        )
        val l = normLeft.coerceIn(0f, 0.95f)
        val t = normTop.coerceIn(0f, 0.95f)
        val ri = normRight.coerceIn(l + 0.05f, 1f)
        val b = normBottom.coerceIn(t + 0.05f, 1f)
        val regionFracW = (ri - l).coerceIn(0.05f, 1f)
        val desiredFullW = (targetWidthPx.coerceIn(256, 2560) / regionFracW).coerceIn(512f, 3200f)

        val cropped = pdfiumMutex.withLock {
            runCatching {
                val doc = openDocLocked(lib, filePath, null) ?: return@withLock null
                if (pageIndexZeroBased !in 0 until lib.FPDF_GetPageCount(doc)) return@withLock null
                val page = lib.FPDF_LoadPage(doc, pageIndexZeroBased) ?: return@withLock null
                val pageW = try { lib.FPDF_GetPageWidthF(page) } finally { lib.FPDF_ClosePage(page) }
                if (pageW <= 0f) return@withLock null
                val dpi = ((desiredFullW / pageW) * 72f).coerceIn(72f, 300f)
                val full = renderPageToBufferedImage(lib, doc, pageIndexZeroBased, dpi) ?: return@withLock null
                val cx = (l * full.width).toInt().coerceIn(0, (full.width - 1).coerceAtLeast(0))
                val cy = (t * full.height).toInt().coerceIn(0, (full.height - 1).coerceAtLeast(0))
                val cw = ((ri - l) * full.width).toInt().coerceIn(1, full.width - cx)
                val ch = ((b - t) * full.height).toInt().coerceIn(1, full.height - cy)
                val sub = full.getSubimage(cx, cy, cw, ch)
                val copy = BufferedImage(sub.width, sub.height, BufferedImage.TYPE_INT_RGB)
                val g = copy.createGraphics()
                try { g.drawImage(sub, 0, 0, null) } finally { g.dispose() }
                copy
            }.getOrNull()
        } ?: return@withContext DesktopPdfRenderer.renderRegion(
            filePath, pageIndexZeroBased, normLeft, normTop, normRight, normBottom, targetWidthPx
        )

        cropped.toComposeImageBitmap()
    }

    override suspend fun detectPageCrop(filePath: String, pageIndexZeroBased: Int): NormalizedCropRect =
        withContext(Dispatchers.IO) {
            val lib = native ?: return@withContext DesktopPdfRenderer.detectPageCrop(filePath, pageIndexZeroBased)
            val gray = pdfiumMutex.withLock {
                runCatching {
                    val doc = openDocLocked(lib, filePath, null) ?: return@withLock null
                    if (pageIndexZeroBased !in 0 until lib.FPDF_GetPageCount(doc)) return@withLock null
                    renderPageToBufferedImage(lib, doc, pageIndexZeroBased, 36f)
                }.getOrNull()
            } ?: return@withContext DesktopPdfRenderer.detectPageCrop(filePath, pageIndexZeroBased)

            val w = gray.width
            val h = gray.height
            val luma = ByteArray(w * h)
            var idx = 0
            for (y in 0 until h) {
                for (x in 0 until w) {
                    val rgb = gray.getRGB(x, y)
                    val r = (rgb shr 16) and 0xFF
                    val g = (rgb shr 8) and 0xFF
                    val b = rgb and 0xFF
                    luma[idx++] = ((r * 3 + g * 6 + b) / 10).toByte()
                }
            }
            AutoCropDetector.detectContentBounds(luma, w, h)
        }

    override suspend fun evictDocument(filePath: String): Unit = withContext(Dispatchers.IO) {
        val lib = native
        if (lib != null) {
            pdfiumMutex.withLock {
                docPool.remove(filePath)?.let { runCatching { lib.FPDF_CloseDocument(it) } }
            }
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
            val thumbIter = thumbCache.entries.iterator()
            while (thumbIter.hasNext()) {
                if (thumbIter.next().key.startsWith(prefix)) thumbIter.remove()
            }
        }
        aspectRatioCache.keys.removeAll { it.startsWith(prefix) }
        DesktopPdfRenderer.evictDocument(filePath)
    }
}
