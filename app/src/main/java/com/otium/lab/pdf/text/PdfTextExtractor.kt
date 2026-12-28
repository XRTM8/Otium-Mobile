package com.otium.lab.pdf.text

import android.content.Context
import android.net.Uri
import android.util.LruCache
import com.otium.lab.pdf.PdfTextBackend
import com.otium.lab.pdf.model.PdfTextSpan
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.StringWriter
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min

class PdfTextExtractor(private val context: Context) : PdfTextBackend {

    init {
        try {
            PDFBoxResourceLoader.init(context)
        } catch (_: Exception) {}
    }

    private val mutex = Mutex()
    private val idleScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var idleCloseJob: Job? = null
    @Volatile private var documentPassword: String? = null
    private val textCacheStore = PdfTextCacheStore(context)
    private val pageSpanCache = LruCache<Int, List<PdfTextSpan>>(40)
    private val pageTextCache = LruCache<Int, String>(200)
    private var cachedDocument: PDDocument? = null
    @Volatile private var cachedUri: Uri? = null
    private var cachedTempFile: File? = null

    override fun setPassword(password: String?) {
        if (documentPassword != password) {
            documentPassword = password
            idleScope.launch {
                mutex.withLock {
                    closeDocument(deleteTempFile = true)
                }
            }
        }
    }

    private fun scheduleIdleClose() {
        idleCloseJob?.cancel()
        idleCloseJob = idleScope.launch {
            delay(30_000L)
            mutex.withLock {
                closeDocument(deleteTempFile = false)
            }
        }
    }

    private fun tempFileFor(uri: Uri): File {
        val digest = MessageDigest.getInstance("MD5").digest(uri.toString().toByteArray())
        val hash = digest.joinToString("") { "%02x".format(it) }
        return File(context.cacheDir, "stream_doc_$hash.pdf")
    }

    private fun getOrLoadDocument(uri: Uri): PDDocument? {
        if (cachedUri == uri && cachedDocument != null) {
            scheduleIdleClose()
            return cachedDocument
        }
        if (cachedUri != null && cachedUri != uri) {
            pageSpanCache.evictAll()
            pageTextCache.evictAll()
        }
        closeDocument(deleteTempFile = cachedUri != null && cachedUri != uri)
        return try {
            val pwd = documentPassword ?: ""
            val docPath = uri.path
            val doc = if (uri.scheme == "file" && docPath != null) {
                val f = File(docPath)
                if (f.exists()) PDDocument.load(f, pwd, MemoryUsageSetting.setupTempFileOnly()) else loadFromResolver(uri, pwd)
            } else {
                loadFromResolver(uri, pwd)
            }
            if (doc != null) {
                cachedDocument = doc
                cachedUri = uri
                scheduleIdleClose()
            }
            doc
        } catch (_: Exception) {
            null
        }
    }

    private fun loadFromResolver(uri: Uri, password: String): PDDocument? {
        val cacheFile = tempFileFor(uri)
        return try {
            if (!cacheFile.exists() || cacheFile.length() == 0L) {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    java.io.FileOutputStream(cacheFile).use { output ->
                        input.copyTo(output)
                    }
                } ?: return null
            }
            cachedTempFile = cacheFile
            PDDocument.load(cacheFile, password, MemoryUsageSetting.setupTempFileOnly())
        } catch (_: Exception) {
            runCatching { cacheFile.delete() }
            cachedTempFile = null
            null
        }
    }

    private fun closeDocument(deleteTempFile: Boolean = false) {
        try { cachedDocument?.close() } catch (_: Exception) {}
        cachedDocument = null
        cachedUri = null
        if (deleteTempFile) {
            try { cachedTempFile?.delete() } catch (_: Exception) {}
            cachedTempFile = null
        }
    }

    suspend fun <T> withDocument(uri: Uri, block: (PDDocument) -> T): T? = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val doc = getOrLoadDocument(uri) ?: return@withLock null
                block(doc)
            } catch (_: Exception) {
                null
            }
        }
    }

    override suspend fun extractPageText(uri: Uri, pageIndex: Int): String = withContext(Dispatchers.IO) {
        if (cachedUri == uri) {
            pageTextCache.get(pageIndex)?.let { return@withContext it }
        }
        textCacheStore.getPageText(uri, pageIndex)?.let { persisted ->
            if (cachedUri == uri) pageTextCache.put(pageIndex, persisted)
            return@withContext persisted
        }
        cachedMapOrLoad(uri, pageIndex)
    }

    override fun getBulkCachedTexts(uri: Uri): Map<Int, String> = textCacheStore.getAllPagesForDocument(uri)

    fun searchCachedFts(query: String, uri: Uri? = null, limit: Int = 200): List<FtsPageHit> =
        textCacheStore.searchFts(query, uri, limit)

    private suspend fun cachedMapOrLoad(uri: Uri, pageIndex: Int): String = mutex.withLock {
        if (cachedUri == uri) {
            pageTextCache.get(pageIndex)?.let { return@withLock it }
        }
        textCacheStore.getPageText(uri, pageIndex)?.let { persisted ->
            if (cachedUri == uri) pageTextCache.put(pageIndex, persisted)
            return@withLock persisted
        }
        try {
            val doc = getOrLoadDocument(uri) ?: return@withLock ""
            if (pageIndex in 0 until doc.numberOfPages) {
                val stripper = object : PDFTextStripper() {
                    init {
                        startPage = pageIndex + 1
                        endPage = pageIndex + 1
                        sortByPosition = true
                    }
                }
                val text = stripper.getText(doc) ?: ""
                pageTextCache.put(pageIndex, text)
                runCatching { textCacheStore.putPageText(uri, pageIndex, text) }
                text
            } else ""
        } catch (_: Exception) {
            ""
        }
    }

    override fun clearCache() {
        idleCloseJob?.cancel()
        pageSpanCache.evictAll()
        pageTextCache.evictAll()
        idleScope.launch {
            mutex.withLock {
                closeDocument(deleteTempFile = true)
            }
        }
    }

    companion object {
        fun cleanupStaleStreamCache(context: Context) {
            try {
                context.cacheDir.listFiles()?.forEach { entry ->
                    if (entry.isFile && (entry.name.startsWith("stream_doc_") || entry.name.startsWith("annotated_") || entry.name.startsWith("decrypted_"))) {
                        entry.delete()
                    }
                }
            } catch (t: Throwable) {
                android.util.Log.w("PdfTextExtractor", "cleanupStaleStreamCache failed: ${t.message}")
            }
        }
    }

    override fun close() = clearCache()

    override suspend fun extractPageSpans(uri: Uri, pageIndex: Int): List<PdfTextSpan> = withContext(Dispatchers.IO) {
        if (cachedUri == uri) {
            pageSpanCache.get(pageIndex)?.let { return@withContext it }
        }

        val spans = mutableListOf<PdfTextSpan>()
        var success = false
        mutex.withLock {
            if (cachedUri == uri) {
                pageSpanCache.get(pageIndex)?.let { return@withLock }
            }
            try {
                val document = getOrLoadDocument(uri) ?: return@withLock
                if (pageIndex in 0 until document.numberOfPages) {
                    val pdPage = document.getPage(pageIndex)
                    val mediaBox = pdPage.mediaBox
                    val cropBox = pdPage.cropBox ?: mediaBox
                    val rotation = ((pdPage.rotation ?: 0) % 360 + 360) % 360
                    val isRotated = rotation == 90 || rotation == 270
                    val pWidth = if (isRotated) cropBox.height else cropBox.width
                    val pHeight = if (isRotated) cropBox.width else cropBox.height
                    if (pWidth <= 0f || pHeight <= 0f) return@withLock

                    val leftCropOffset = when (rotation) {
                        0 -> cropBox.lowerLeftX - (mediaBox?.lowerLeftX ?: 0f)
                        90 -> cropBox.lowerLeftY - (mediaBox?.lowerLeftY ?: 0f)
                        180 -> (mediaBox?.upperRightX ?: cropBox.upperRightX) - cropBox.upperRightX
                        270 -> (mediaBox?.upperRightY ?: cropBox.upperRightY) - cropBox.upperRightY
                        else -> 0f
                    }.coerceAtLeast(0f)
                    val topCropOffset = when (rotation) {
                        0 -> (mediaBox?.upperRightY ?: cropBox.upperRightY) - cropBox.upperRightY
                        90 -> cropBox.lowerLeftX - (mediaBox?.lowerLeftX ?: 0f)
                        180 -> cropBox.lowerLeftY - (mediaBox?.lowerLeftY ?: 0f)
                        270 -> (mediaBox?.upperRightX ?: cropBox.upperRightX) - cropBox.upperRightX
                        else -> 0f
                    }.coerceAtLeast(0f)

                    val sw = StringWriter()
                    var currentLine = 0

                    val stripper = object : PDFTextStripper() {
                        init {
                            startPage = pageIndex + 1
                            endPage = pageIndex + 1
                            sortByPosition = true
                        }

                        override fun writeLineSeparator() {
                            currentLine++
                            super.writeLineSeparator()
                        }

                        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                            val baseOffset = sw.buffer.length
                            val rawChunk = text ?: ""
                            var searchCursor = 0

                            val currentWord = StringBuilder()
                            val currentPositions = mutableListOf<TextPosition>()

                            fun flushWord() {
                                val word = currentWord.toString().trim()
                                if (word.isNotEmpty() && currentPositions.isNotEmpty()) {
                                    val minX = (currentPositions.minOfOrNull { it.xDirAdj } ?: 0f) - leftCropOffset
                                    val maxX = (currentPositions.maxOfOrNull { it.xDirAdj + it.widthDirAdj } ?: 0f) - leftCropOffset
                                    val minY = (currentPositions.minOfOrNull { it.yDirAdj - it.heightDir } ?: 0f) - topCropOffset
                                    val maxY = (currentPositions.maxOfOrNull { it.yDirAdj + (it.heightDir * 0.35f) } ?: 0f) - topCropOffset
                                    val left = min(minX, maxX); val right = max(minX, maxX)
                                    val top = min(minY, maxY); val bottom = max(minY, maxY)

                                    val nLeft = (left / pWidth).coerceIn(0f, 1f)
                                    val nTop = (top / pHeight).coerceIn(0f, 1f)
                                    val nRight = (right / pWidth).coerceIn(0f, 1f)
                                    val nBottom = (bottom / pHeight).coerceIn(0f, 1f)
                                    if (nRight > nLeft && nBottom > nTop) {
                                        val relIdx = if (rawChunk.isNotEmpty()) rawChunk.indexOf(word, searchCursor) else -1
                                        val cStart = if (relIdx >= 0) baseOffset + relIdx else -1
                                        val cEnd = if (relIdx >= 0) cStart + word.length else -1
                                        if (relIdx >= 0) searchCursor = relIdx + word.length

                                        spans.add(
                                            PdfTextSpan(
                                                text = word,
                                                pageIndex = pageIndex,
                                                normLeft = nLeft,
                                                normTop = nTop,
                                                normRight = nRight,
                                                normBottom = nBottom,
                                                lineIndex = currentLine,
                                                charStart = cStart,
                                                charEnd = cEnd
                                            )
                                        )
                                    }
                                }
                                currentWord.clear()
                                currentPositions.clear()
                            }

                            textPositions?.forEach { tp ->
                                if (tp.unicode.isNullOrBlank()) flushWord()
                                else { currentWord.append(tp.unicode); currentPositions.add(tp) }
                            }
                            flushWord()
                            super.writeString(text, textPositions)
                        }
                    }
                    stripper.writeText(document, sw)
                    pageTextCache.put(pageIndex, sw.toString())
                    success = true
                }
            } catch (t: Throwable) {
                android.util.Log.w("PdfTextExtractor", "extractPageSpans failed page=$pageIndex: ${t.message}")
            }
        }
        if (success) {
            pageSpanCache.put(pageIndex, spans)
            spans
        } else {
            pageSpanCache.get(pageIndex) ?: spans
        }
    }
}
