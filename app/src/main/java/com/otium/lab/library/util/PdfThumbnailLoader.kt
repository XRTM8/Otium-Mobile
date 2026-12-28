package com.otium.lab.library.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

object PdfThumbnailLoader {

    // In-memory cache for up to 60 fast document thumbnails (only ~50KB per thumbnail)
    private val memoryCache = LruCache<String, Bitmap>(60)
    private val renderSemaphore = Semaphore(2)

    private fun getCacheKey(uri: Uri): String {
        val bytes = MessageDigest.getInstance("MD5").digest(uri.toString().toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }

    suspend fun loadThumbnail(context: Context, uri: Uri, targetWidth: Int = 220): Bitmap? = withContext(Dispatchers.IO) {
        val key = getCacheKey(uri)
        val memBitmap = memoryCache.get(key)
        if (memBitmap != null && !memBitmap.isRecycled) {
            return@withContext memBitmap
        }

        val thumbDir = File(context.cacheDir, "pdf_thumbnails").apply { if (!exists()) mkdirs() }
        val diskFile = File(thumbDir, "$key.jpg")

        // 1. Try loading from disk cache (RGB_565 uses half the RAM of ARGB_8888)
        if (diskFile.exists() && diskFile.length() > 0) {
            try {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                val diskBitmap = BitmapFactory.decodeFile(diskFile.absolutePath, opts)
                if (diskBitmap != null) {
                    memoryCache.put(key, diskBitmap)
                    return@withContext diskBitmap
                }
            } catch (_: Exception) {}
        }

        // 2. Render page 0 using Android PdfRenderer (throttled to 2 concurrent renders)
        renderSemaphore.withPermit {
            var pfd: ParcelFileDescriptor? = null
            var renderer: PdfRenderer? = null
            try {
                pfd = if (uri.scheme == "file") {
                    ParcelFileDescriptor.open(File(uri.path ?: ""), ParcelFileDescriptor.MODE_READ_ONLY)
                } else {
                    context.contentResolver.openFileDescriptor(uri, "r")
                } ?: return@withPermit null

                renderer = PdfRenderer(pfd)
                if (renderer.pageCount <= 0) return@withPermit null

                val page = renderer.openPage(0)
                val bitmap = try {
                    if (page.width <= 0 || page.height <= 0) return@withPermit null
                    val aspect = page.height.toFloat() / page.width.toFloat()
                    val width = targetWidth.coerceIn(120, 400)
                    val height = (width * aspect).toInt().coerceIn(120, 600)

                    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp
                } finally {
                    try { page.close() } catch (_: Exception) {}
                }

                // Save to disk cache atomically
                try {
                    val tmpFile = File(thumbDir, "$key.tmp")
                    FileOutputStream(tmpFile).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                    }
                    if (!tmpFile.renameTo(diskFile)) {
                        tmpFile.copyTo(diskFile, overwrite = true)
                        tmpFile.delete()
                    }
                } catch (_: Exception) {}

                memoryCache.put(key, bitmap)
                bitmap
            } catch (_: Exception) {
                null
            } finally {
                try { renderer?.close() } catch (_: Exception) {}
                try { pfd?.close() } catch (_: Exception) {}
            }
        }
    }

    fun trimMemory() {
        memoryCache.evictAll()
    }

    fun deleteThumbnail(context: Context, uri: Uri) {
        val key = getCacheKey(uri)
        memoryCache.remove(key)
        try {
            val thumbDir = File(context.cacheDir, "pdf_thumbnails")
            val diskFile = File(thumbDir, "$key.jpg")
            if (diskFile.exists()) diskFile.delete()
        } catch (_: Exception) {}
    }

    fun migrateThumbnail(context: Context, oldUri: Uri, newUri: Uri) {
        if (oldUri == newUri) return
        val oldKey = getCacheKey(oldUri)
        val newKey = getCacheKey(newUri)
        memoryCache.remove(oldKey)?.let { bmp ->
            if (!bmp.isRecycled) memoryCache.put(newKey, bmp)
        }
        try {
            val thumbDir = File(context.cacheDir, "pdf_thumbnails")
            val oldFile = File(thumbDir, "$oldKey.jpg")
            val newFile = File(thumbDir, "$newKey.jpg")
            if (oldFile.exists()) {
                if (newFile.exists()) newFile.delete()
                oldFile.renameTo(newFile)
            }
        } catch (_: Exception) {}
    }
}
