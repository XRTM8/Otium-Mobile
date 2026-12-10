package com.otium.desktop.pdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition

data class PdfWordBox(
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val wFraction: Float,
    val hFraction: Float
)

object PdfTextPositionExtractor {
    private val cacheMutex = Mutex()
    private val cache = object : LinkedHashMap<String, List<PdfWordBox>>(40, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<PdfWordBox>>?): Boolean = size > 40
    }

    suspend fun extractWords(filePath: String, pageNumberOneBased: Int): List<PdfWordBox> = withContext(Dispatchers.IO) {
        val key = "$filePath#$pageNumberOneBased"
        cacheMutex.withLock { cache[key] }?.let { return@withContext it }

        val words = DesktopPdfRenderer.withDocument(filePath) { doc ->
            if (pageNumberOneBased !in 1..doc.numberOfPages) return@withDocument emptyList()

            val page = doc.getPage(pageNumberOneBased - 1)
            val box = page.cropBox ?: page.mediaBox
            val rot = page.rotation
            val pageW = if (rot == 90 || rot == 270) box.height else box.width
            val pageH = if (rot == 90 || rot == 270) box.width else box.height
            if (pageW <= 0f || pageH <= 0f) return@withDocument emptyList()

            val extracted = mutableListOf<PdfWordBox>()
            runCatching {
                val stripper = object : PDFTextStripper() {
                    override fun writeString(text: String, textPositions: List<TextPosition>) {
                        if (textPositions.isEmpty()) return
                        var currentWord = StringBuilder()
                        var minX = Float.MAX_VALUE
                        var minY = Float.MAX_VALUE
                        var maxX = 0f
                        var maxY = 0f

                        fun flushWord() {
                            val str = currentWord.toString().trim()
                            if (str.isNotEmpty() && maxX > minX && maxY > minY) {
                                extracted.add(
                                    PdfWordBox(
                                        text = str,
                                        xFraction = (minX / pageW).coerceIn(0f, 1f),
                                        yFraction = (minY / pageH).coerceIn(0f, 1f),
                                        wFraction = ((maxX - minX) / pageW).coerceIn(0.002f, 1f),
                                        hFraction = ((maxY - minY) / pageH).coerceIn(0.005f, 1f)
                                    )
                                )
                            }
                            currentWord = StringBuilder()
                            minX = Float.MAX_VALUE
                            minY = Float.MAX_VALUE
                            maxX = 0f
                            maxY = 0f
                        }

                        for (tp in textPositions) {
                            val ch = tp.unicode ?: ""
                            if (ch.isBlank()) {
                                flushWord()
                            } else {
                                currentWord.append(ch)
                                val x0 = tp.xDirAdj
                                val y0 = tp.yDirAdj - tp.heightDir * 1.15f
                                val x1 = x0 + tp.widthDirAdj
                                val y1 = tp.yDirAdj + tp.heightDir * 0.25f
                                if (x0 < minX) minX = x0
                                if (y0 < minY) minY = y0
                                if (x1 > maxX) maxX = x1
                                if (y1 > maxY) maxY = y1
                            }
                        }
                        flushWord()
                    }
                }
                stripper.startPage = pageNumberOneBased
                stripper.endPage = pageNumberOneBased
                stripper.getText(doc)
            }
            extracted
        } ?: return@withContext emptyList()

        cacheMutex.withLock { cache[key] = words }
        words
    }
}
