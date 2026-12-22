package com.otium.lab.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

sealed class PdfOpenException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class PasswordProtected(cause: Throwable? = null) :
        PdfOpenException("Document requires a password", cause)

    class InvalidPassword(cause: Throwable? = null) :
        PdfOpenException("Incorrect password", cause)

    class PermissionDenied(cause: Throwable? = null) :
        PdfOpenException("Access permission to this document was lost or denied", cause)

    class InvalidDocument(message: String, cause: Throwable? = null) :
        PdfOpenException(message, cause)
}

class NativePdfRenderer(private val context: Context) : PdfRenderBackend {

    private var fileDescriptor: ParcelFileDescriptor? = null
    private var renderer: PdfRenderer? = null
    private var renderExecutor = Executors.newSingleThreadExecutor()
    private var renderDispatcher = renderExecutor.asCoroutineDispatcher()

    // Unified byte-size bounded cache budget (1/6 of heap, clamped to 24-96 MB)
    private val totalCacheBudgetKb = ((Runtime.getRuntime().maxMemory() / 1024L) / 6L)
        .toInt()
        .coerceIn(24 * 1024, 96 * 1024)
    private val maxPageCacheKb = (totalCacheBudgetKb * 60) / 100
    private val maxTileCacheKb = (totalCacheBudgetKb * 28) / 100
    private val maxThumbCacheKb = (totalCacheBudgetKb * 12) / 100

    private val pageCache = object : LruCache<Int, Bitmap>(maxPageCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private var decryptedTempFile: File? = null
    private val thumbCache = object : LruCache<Int, Bitmap>(maxThumbCacheKb) {
        override fun sizeOf(key: Int, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
    private val tileCache = object : LruCache<String, Bitmap>(maxTileCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int =
            (value.allocationByteCount / 1024).coerceAtLeast(1)
    }

    private val aspectRatios = ConcurrentHashMap<Int, Float>()

    var defaultAspectRatio by mutableFloatStateOf(0.707f)
        private set

    override var pageCount by mutableIntStateOf(0)
        private set

    override var documentUri: Uri? = null
        private set

    var effectiveUri: Uri? = null
        private set

    var documentName: String = ""
        private set

    override fun getAspectRatio(pageIndex: Int): Float = aspectRatios[pageIndex] ?: defaultAspectRatio

    override fun open(uri: Uri, name: String, password: String?) {
        close()
        renderExecutor = Executors.newSingleThreadExecutor()
        renderDispatcher = renderExecutor.asCoroutineDispatcher()
        this.documentUri = uri
        this.effectiveUri = uri
        this.documentName = name

        var openTargetUri = uri
        val useNativeAndroid15Password = password != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        if (password != null && !useNativeAndroid15Password) {
            openTargetUri = decryptToTempUri(uri, password)
        }

        val pfd = try {
            if (openTargetUri.scheme == "file") {
                val file = openTargetUri.path?.let(::File)
                    ?: throw PdfOpenException.InvalidDocument("Invalid file path")
                if (!file.exists()) {
                    throw PdfOpenException.PermissionDenied(FileNotFoundException(file.name))
                }
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                context.contentResolver.openFileDescriptor(openTargetUri, "r")
                    ?: throw PdfOpenException.PermissionDenied()
            }
        } catch (e: PdfOpenException) {
            runCatching { decryptedTempFile?.delete() }
            decryptedTempFile = null
            throw e
        } catch (e: SecurityException) {
            runCatching { decryptedTempFile?.delete() }
            decryptedTempFile = null
            throw PdfOpenException.PermissionDenied(e)
        } catch (e: FileNotFoundException) {
            runCatching { decryptedTempFile?.delete() }
            decryptedTempFile = null
            throw PdfOpenException.PermissionDenied(e)
        } catch (e: Exception) {
            runCatching { decryptedTempFile?.delete() }
            decryptedTempFile = null
            val msg = e.message.orEmpty()
            if (openTargetUri.scheme == "content" ||
                msg.contains("No content provider", ignoreCase = true) ||
                msg.contains("permission", ignoreCase = true) ||
                msg.contains("ENOENT", ignoreCase = true)
            ) {
                throw PdfOpenException.PermissionDenied(e)
            }
            throw PdfOpenException.InvalidDocument(e.localizedMessage ?: "Failed to open document", e)
        }
        // Unlink temporary decrypted file from cacheDir immediately while open ParcelFileDescriptor keeps the inode alive
        runCatching { decryptedTempFile?.delete() }
        decryptedTempFile = null

        try {
            val r = if (useNativeAndroid15Password && Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
                val loadParams = LoadParams.Builder().setPassword(password).build()
                PdfRenderer(pfd, loadParams)
            } else {
                PdfRenderer(pfd)
            }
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
            if (password != null) throw PdfOpenException.InvalidPassword(e)
            throw PdfOpenException.PasswordProtected(e)
        } catch (e: Exception) {
            runCatching { pfd.close() }
            val msg = e.message.orEmpty()
            if (msg.contains("password", ignoreCase = true) || msg.contains("encrypt", ignoreCase = true)) {
                if (password != null) throw PdfOpenException.InvalidPassword(e)
                throw PdfOpenException.PasswordProtected(e)
            }
            throw PdfOpenException.InvalidDocument(e.localizedMessage ?: "Corrupt or unsupported PDF", e)
        }
    }

    override suspend fun renderPage(pageIndex: Int, targetWidth: Int): Bitmap {
        val clampedWidth = targetWidth.coerceIn(300, 3200)
        val cached = pageCache.get(pageIndex)
        if (cached != null && !cached.isRecycled && cached.width >= (clampedWidth * 0.85f).toInt()) {
            return cached
        }
        if (renderExecutor.isShutdown) {
            throw IllegalStateException("PdfRenderer is closed")
        }
        return try {
            withContext(renderDispatcher) {
                coroutineContext.ensureActive()
                val cachedInside = pageCache.get(pageIndex)
                if (cachedInside != null && !cachedInside.isRecycled && cachedInside.width >= (clampedWidth * 0.85f).toInt()) {
                    return@withContext cachedInside
                }

                val r = renderer ?: throw IllegalStateException("PdfRenderer is not open")
                if (pageIndex < 0 || pageIndex >= pageCount) {
                    throw IndexOutOfBoundsException("Invalid page index $pageIndex (count: $pageCount)")
                }

                coroutineContext.ensureActive()
                val page = r.openPage(pageIndex)
                try {
                    val widthToHeight = (page.width.toFloat() / page.height.toFloat().coerceAtLeast(1f)).coerceIn(0.25f, 4f)
                    aspectRatios[pageIndex] = widthToHeight
                    val heightToWidth = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val width = clampedWidth
                    val height = (width * heightToWidth).toInt().coerceIn(300, 4800)

                    coroutineContext.ensureActive()
                    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)

                    coroutineContext.ensureActive()
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pageCache.put(pageIndex, bitmap)
                    bitmap
                } finally {
                    try { page.close() } catch (_: Exception) {}
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            throw IllegalStateException("PdfRenderer is closed")
        }
    }

    override suspend fun renderRegion(
        pageIndex: Int,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float,
        targetWidth: Int
    ): Bitmap? {
        if (renderExecutor.isShutdown) return null
        val l = normLeft.coerceIn(0f, 0.95f)
        val t = normTop.coerceIn(0f, 0.95f)
        val ri = normRight.coerceIn(l + 0.05f, 1f)
        val b = normBottom.coerceIn(t + 0.05f, 1f)
        val outW = targetWidth.coerceIn(300, 2800)
        val cacheKey = "${pageIndex}_${(l * 1000).toInt()}_${(t * 1000).toInt()}_${(ri * 1000).toInt()}_${(b * 1000).toInt()}_$outW"
        val cachedTile = tileCache.get(cacheKey)
        if (cachedTile != null && !cachedTile.isRecycled) return cachedTile

        return try {
            withContext(renderDispatcher) {
                coroutineContext.ensureActive()
                val cachedInside = tileCache.get(cacheKey)
                if (cachedInside != null && !cachedInside.isRecycled) return@withContext cachedInside
                val r = renderer ?: return@withContext null
                if (pageIndex !in 0 until pageCount) return@withContext null
                coroutineContext.ensureActive()
                val page = r.openPage(pageIndex)
                try {
                    val regionWidthFrac = ri - l
                    val regionHeightFrac = b - t
                    val fullScale = outW / (page.width * regionWidthFrac).coerceAtLeast(1f)
                    val outH = (page.height * regionHeightFrac * fullScale).toInt().coerceIn(300, 3600)
                    coroutineContext.ensureActive()
                    val bitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    val matrix = Matrix().apply {
                        postTranslate(-l * page.width, -t * page.height)
                        postScale(fullScale, fullScale)
                    }
                    coroutineContext.ensureActive()
                    page.render(bitmap, null, matrix, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    tileCache.put(cacheKey, bitmap)
                    bitmap
                } finally {
                    try { page.close() } catch (_: Exception) {}
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            null
        }
    }

    override suspend fun renderThumbnail(pageIndex: Int, targetWidth: Int): Bitmap {
        val cached = thumbCache.get(pageIndex)
        if (cached != null && !cached.isRecycled) return cached
        if (renderExecutor.isShutdown) throw IllegalStateException("PdfRenderer is closed")
        return try {
            withContext(renderDispatcher) {
                coroutineContext.ensureActive()
                val cachedInside = thumbCache.get(pageIndex)
                if (cachedInside != null && !cachedInside.isRecycled) return@withContext cachedInside
                val r = renderer ?: throw IllegalStateException("PdfRenderer is not open")
                if (pageIndex < 0 || pageIndex >= pageCount) {
                    throw IndexOutOfBoundsException("Invalid page index $pageIndex")
                }
                coroutineContext.ensureActive()
                val page = r.openPage(pageIndex)
                try {
                    val width = targetWidth.coerceIn(120, 360)
                    val heightToWidth = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                    val height = (width * heightToWidth).toInt().coerceIn(120, 540)
                    coroutineContext.ensureActive()
                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    coroutineContext.ensureActive()
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    thumbCache.put(pageIndex, bmp)
                    bmp
                } finally {
                    try { page.close() } catch (_: Exception) {}
                }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) {
            throw IllegalStateException("PdfRenderer is closed")
        }
    }

    private fun decryptToTempUri(uri: Uri, password: String): Uri {
        try {
            PDFBoxResourceLoader.init(context)
        } catch (_: Exception) {}
        val outFile = File(context.cacheDir, "decrypted_${System.nanoTime()}.pdf")
        try {
            val input = if (uri.scheme == "file") {
                File(uri.path ?: "").takeIf { it.exists() }?.inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: throw PdfOpenException.PermissionDenied()

            input.use { stream ->
                PDDocument.load(stream, password).use { doc ->
                    doc.isAllSecurityToBeRemoved = true
                    doc.save(outFile)
                }
            }
            decryptedTempFile = outFile
            return Uri.fromFile(outFile)
        } catch (e: InvalidPasswordException) {
            outFile.delete()
            throw PdfOpenException.InvalidPassword(e)
        } catch (e: PdfOpenException) {
            outFile.delete()
            throw e
        } catch (e: Exception) {
            outFile.delete()
            throw PdfOpenException.InvalidDocument(e.localizedMessage ?: "Failed to unlock PDF", e)
        }
    }

    suspend fun prefetchPage(pageIndex: Int, targetWidth: Int = 1080) {
        if (pageIndex !in 0 until pageCount) return
        val cached = pageCache.get(pageIndex)
        if (cached != null && !cached.isRecycled) return
        runCatching { renderPage(pageIndex, targetWidth) }
    }

    override fun trimMemory(keepPageIndex: Int?) {
        thumbCache.evictAll()
        tileCache.evictAll()
        if (keepPageIndex == null) {
            pageCache.evictAll()
        } else {
            val snapshot = pageCache.snapshot()
            for (key in snapshot.keys) {
                if (key != keepPageIndex) pageCache.remove(key)
            }
        }
    }

    override fun close() {
        runCatching { pageCache.evictAll() }
        runCatching { thumbCache.evictAll() }
        runCatching { tileCache.evictAll() }
        runCatching { aspectRatios.clear() }
        val r = renderer
        val fd = fileDescriptor
        val tmp = decryptedTempFile
        renderer = null
        fileDescriptor = null
        decryptedTempFile = null
        pageCount = 0

        if (!renderExecutor.isShutdown) {
            runCatching {
                renderExecutor.execute {
                    runCatching { r?.close() }
                    runCatching { fd?.close() }
                    runCatching { tmp?.delete() }
                }
            }.onFailure {
                runCatching { r?.close() }
                runCatching { fd?.close() }
                runCatching { tmp?.delete() }
            }
            runCatching { renderExecutor.shutdown() }
        } else {
            runCatching { r?.close() }
            runCatching { fd?.close() }
            runCatching { tmp?.delete() }
        }
    }
}
