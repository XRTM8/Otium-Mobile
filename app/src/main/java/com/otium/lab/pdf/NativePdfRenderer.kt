package com.otium.lab.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

sealed class PdfOpenException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class PasswordProtected(cause: Throwable? = null) :
        PdfOpenException("Document requires a password", cause)

    class PermissionDenied(cause: Throwable? = null) :
        PdfOpenException("Access permission to this document was lost or denied", cause)

    class InvalidDocument(message: String, cause: Throwable? = null) :
        PdfOpenException(message, cause)
}

class NativePdfRenderer(private val context: Context) : AutoCloseable {

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var renderExecutor = Executors.newSingleThreadExecutor()
    private var renderDispatcher = renderExecutor.asCoroutineDispatcher()

    // Byte-size bounded page cache (up to 96 MB or 1/6 of heap) to prevent OOM at high zoom
    private val maxCacheKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 6L)
        .toInt()
        .coerceIn(24 * 1024, 96 * 1024)
    private val pageCache = object : LruCache<Int, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private val aspectRatios = ConcurrentHashMap<Int, Float>()

    var defaultAspectRatio by mutableFloatStateOf(0.707f)
        private set

    var pageCount by mutableIntStateOf(0)
        private set

    var documentUri: Uri? = null
        private set

    var documentName: String = ""
        private set

    fun getAspectRatio(pageIndex: Int): Float = aspectRatios[pageIndex] ?: defaultAspectRatio

    fun open(uri: Uri, name: String = "Untitled PDF") {
        close()
        renderExecutor = Executors.newSingleThreadExecutor()
        renderDispatcher = renderExecutor.asCoroutineDispatcher()
        this.documentUri = uri
        this.documentName = name

        val pfd = try {
            if (uri.scheme == "file") {
                val file = uri.path?.let(::File)
                    ?: throw PdfOpenException.InvalidDocument("Invalid file path")
                if (!file.exists()) {
                    throw PdfOpenException.PermissionDenied(FileNotFoundException(file.name))
                }
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                context.contentResolver.openFileDescriptor(uri, "r")
                    ?: throw PdfOpenException.PermissionDenied()
            }
        } catch (e: PdfOpenException) {
            throw e
        } catch (e: SecurityException) {
            throw PdfOpenException.PermissionDenied(e)
        } catch (e: FileNotFoundException) {
            throw PdfOpenException.PermissionDenied(e)
        } catch (e: Exception) {
            throw PdfOpenException.InvalidDocument(e.localizedMessage ?: "Failed to open document", e)
        }

        try {
            val r = PdfRenderer(pfd)
            this.fileDescriptor = pfd
            this.renderer = r
            this.pageCount = r.pageCount
            pageCache.evictAll()
            aspectRatios.clear()
            if (r.pageCount > 0) {
                val first = r.openPage(0)
                try {
                    val ratio = (first.width.toFloat() / first.height.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    defaultAspectRatio = ratio
                    aspectRatios[0] = ratio
                } finally {
                    runCatching { first.close() }
                }
            }
        } catch (e: SecurityException) {
            runCatching { pfd.close() }
            throw PdfOpenException.PasswordProtected(e)
        } catch (e: Exception) {
            runCatching { pfd.close() }
            val msg = e.message.orEmpty()
            if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                throw PdfOpenException.PasswordProtected(e)
            }
            throw PdfOpenException.InvalidDocument(e.localizedMessage ?: "Corrupt or unsupported PDF", e)
        }
    }

    suspend fun renderPage(pageIndex: Int, targetWidth: Int = 1080): Bitmap {
        val clampedWidth = targetWidth.coerceIn(300, 3200)
        val cached = pageCache.get(pageIndex)
        if (cached != null && !cached.isRecycled && cached.width >= (clampedWidth * 0.85f).toInt()) {
            return cached
        }
        if (renderExecutor.isShutdown) {
            throw IllegalStateException("PdfRenderer is closed")
        }
        return withContext(renderDispatcher) {
            val cachedInside = pageCache.get(pageIndex)
            if (cachedInside != null && !cachedInside.isRecycled && cachedInside.width >= (clampedWidth * 0.85f).toInt()) {
                return@withContext cachedInside
            }

            val r = renderer ?: throw IllegalStateException("PdfRenderer is not open")
            if (pageIndex < 0 || pageIndex >= pageCount) {
                throw IndexOutOfBoundsException("Invalid page index $pageIndex (count: $pageCount)")
            }

            val page = r.openPage(pageIndex)
            try {
                val widthToHeight = (page.width.toFloat() / page.height.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                aspectRatios[pageIndex] = widthToHeight
                val heightToWidth = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                val width = clampedWidth
                val height = (width * heightToWidth).toInt().coerceIn(300, 4800)

                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)

                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                pageCache.put(pageIndex, bitmap)
                bitmap
            } finally {
                try { page.close() } catch (_: Exception) {}
            }
        }
    }

    suspend fun prefetchPage(pageIndex: Int, targetWidth: Int = 1080) {
        if (pageIndex !in 0 until pageCount) return
        val cached = pageCache.get(pageIndex)
        if (cached != null && !cached.isRecycled) return
        runCatching { renderPage(pageIndex, targetWidth) }
    }

    override fun close() {
        try {
            pageCache.evictAll()
            aspectRatios.clear()
            renderer?.close()
            fileDescriptor?.close()
            renderExecutor.shutdown()
        } catch (_: Exception) {}
        renderer = null
        fileDescriptor = null
        pageCount = 0
    }
}
