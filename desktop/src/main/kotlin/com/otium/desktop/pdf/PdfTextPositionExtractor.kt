package com.otium.desktop.pdf

import com.otium.desktop.model.DesktopHighlight
import com.otium.shared.core.NormalizedCropRect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.util.UUID
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class PdfWordBox(
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val wFraction: Float,
    val hFraction: Float,
    val lineIndex: Int = 0
)

/**
 * Pure geometry helpers for highlight merging and CropBox / auto-crop coordinate mapping.
 */
object PdfHighlightGeometry {

    /**
     * Merges selected word boxes into at most one [DesktopHighlight] per visual line,
     * eliminating overlapping word gaps and record bloat.
     */
    fun mergeWordsIntoLineHighlights(
        words: List<PdfWordBox>,
        pageNumber: Int,
        colorHex: String,
        snippet: String = words.joinToString(" ") { it.text }.take(240)
    ): List<DesktopHighlight> {
        if (words.isEmpty()) return emptyList()
        val sorted = words.sortedWith(compareBy<PdfWordBox>({ it.yFraction }, { it.xFraction }))
        val lines = mutableListOf<MutableList<PdfWordBox>>()
        for (word in sorted) {
            val midY = word.yFraction + word.hFraction * 0.5f
            val targetLine = lines.firstOrNull { line ->
                val ref = line.first()
                val refMidY = ref.yFraction + ref.hFraction * 0.5f
                val tolerance = max(ref.hFraction, word.hFraction) * 0.65f
                word.lineIndex == ref.lineIndex || abs(midY - refMidY) <= tolerance
            }
            if (targetLine != null) targetLine.add(word)
            else lines.add(mutableListOf(word))
        }
        return lines.map { line ->
            val minX = line.minOf { it.xFraction }.coerceIn(0f, 1f)
            val minY = line.minOf { it.yFraction }.coerceIn(0f, 1f)
            val maxX = line.maxOf { it.xFraction + it.wFraction }.coerceIn(minX, 1f)
            val maxY = line.maxOf { it.yFraction + it.hFraction }.coerceIn(minY, 1f)
            DesktopHighlight(
                id = UUID.randomUUID().toString(),
                page = pageNumber,
                xFraction = minX,
                yFraction = minY,
                wFraction = (maxX - minX).coerceAtLeast(0.002f),
                hFraction = (maxY - minY).coerceAtLeast(0.004f),
                colorHex = colorHex,
                textSnippet = snippet
            )
        }
    }

    /** Maps a full-page normalized highlight into the displayed auto-cropped coordinate space. */
    fun mapHighlightToCrop(hl: DesktopHighlight, crop: NormalizedCropRect?): DesktopHighlight {
        if (crop == null || !crop.isCropped) return hl
        val cw = (crop.right - crop.left).coerceAtLeast(0.01f)
        val ch = (crop.bottom - crop.top).coerceAtLeast(0.01f)
        val left = ((hl.xFraction - crop.left) / cw).coerceIn(0f, 1f)
        val top = ((hl.yFraction - crop.top) / ch).coerceIn(0f, 1f)
        val right = (((hl.xFraction + hl.wFraction) - crop.left) / cw).coerceIn(left, 1f)
        val bottom = (((hl.yFraction + hl.hFraction) - crop.top) / ch).coerceIn(top, 1f)
        return hl.copy(
            xFraction = left,
            yFraction = top,
            wFraction = (right - left).coerceAtLeast(0.001f),
            hFraction = (bottom - top).coerceAtLeast(0.001f)
        )
    }

    /** Maps a display-space normalized word box into the displayed auto-cropped coordinate space. */
    fun mapWordToCrop(word: PdfWordBox, crop: NormalizedCropRect?): PdfWordBox {
        if (crop == null || !crop.isCropped) return word
        val cw = (crop.right - crop.left).coerceAtLeast(0.01f)
        val ch = (crop.bottom - crop.top).coerceAtLeast(0.01f)
        val left = ((word.xFraction - crop.left) / cw).coerceIn(0f, 1f)
        val top = ((word.yFraction - crop.top) / ch).coerceIn(0f, 1f)
        val right = (((word.xFraction + word.wFraction) - crop.left) / cw).coerceIn(left, 1f)
        val bottom = (((word.yFraction + word.hFraction) - crop.top) / ch).coerceIn(top, 1f)
        return word.copy(
            xFraction = left,
            yFraction = top,
            wFraction = (right - left).coerceAtLeast(0.001f),
            hFraction = (bottom - top).coerceAtLeast(0.001f)
        )
    }

    /** Maps a display-space normalized point (0..1) inside a cropped page back to full-page space. */
    fun displayToFullPoint(x: Float, y: Float, crop: NormalizedCropRect?): Pair<Float, Float> {
        if (crop == null || !crop.isCropped) return x.coerceIn(0f, 1f) to y.coerceIn(0f, 1f)
        val fullX = (crop.left + x.coerceIn(0f, 1f) * (crop.right - crop.left)).coerceIn(0f, 1f)
        val fullY = (crop.top + y.coerceIn(0f, 1f) * (crop.bottom - crop.top)).coerceIn(0f, 1f)
        return fullX to fullY
    }
}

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
            val mediaBox = page.mediaBox
            val cropBox = page.cropBox ?: mediaBox
            val rot = ((page.rotation % 360) + 360) % 360
            val isRotated = rot == 90 || rot == 270
            val pageW = if (isRotated) cropBox.height else cropBox.width
            val pageH = if (isRotated) cropBox.width else cropBox.height
            if (pageW <= 0f || pageH <= 0f) return@withDocument emptyList()

            // Compensate for CropBox offset inside MediaBox so highlights never drift.
            val leftOffset = when (rot) {
                0 -> cropBox.lowerLeftX - (mediaBox?.lowerLeftX ?: 0f)
                90 -> cropBox.lowerLeftY - (mediaBox?.lowerLeftY ?: 0f)
                180 -> (mediaBox?.upperRightX ?: cropBox.upperRightX) - cropBox.upperRightX
                270 -> (mediaBox?.upperRightY ?: cropBox.upperRightY) - cropBox.upperRightY
                else -> 0f
            }.coerceAtLeast(0f)
            val topOffset = when (rot) {
                0 -> (mediaBox?.upperRightY ?: cropBox.upperRightY) - cropBox.upperRightY
                90 -> cropBox.lowerLeftX - (mediaBox?.lowerLeftX ?: 0f)
                180 -> cropBox.lowerLeftY - (mediaBox?.lowerLeftY ?: 0f)
                270 -> (mediaBox?.upperRightX ?: cropBox.upperRightX) - cropBox.upperRightX
                else -> 0f
            }.coerceAtLeast(0f)

            val extracted = mutableListOf<PdfWordBox>()
            var lineIdx = 0
            try {
                val stripper = object : PDFTextStripper() {
                    init {
                        sortByPosition = true
                        startPage = pageNumberOneBased
                        endPage = pageNumberOneBased
                    }

                    override fun writeLineSeparator() {
                        lineIdx++
                        super.writeLineSeparator()
                    }

                    override fun writeString(text: String, textPositions: List<TextPosition>) {
                        if (textPositions.isEmpty()) return
                        var currentWord = StringBuilder()
                        var minX = Float.MAX_VALUE
                        var minY = Float.MAX_VALUE
                        var maxX = -Float.MAX_VALUE
                        var maxY = -Float.MAX_VALUE

                        fun flushWord() {
                            val str = currentWord.toString().trim()
                            if (str.isNotEmpty() && maxX > minX && maxY > minY) {
                                val x0 = ((minX - leftOffset) / pageW).coerceIn(0f, 1f)
                                val y0 = ((minY - topOffset) / pageH).coerceIn(0f, 1f)
                                val x1 = ((maxX - leftOffset) / pageW).coerceIn(x0, 1f)
                                val y1 = ((maxY - topOffset) / pageH).coerceIn(y0, 1f)
                                extracted.add(
                                    PdfWordBox(
                                        text = str,
                                        xFraction = x0,
                                        yFraction = y0,
                                        wFraction = (x1 - x0).coerceIn(0.002f, 1f),
                                        hFraction = (y1 - y0).coerceIn(0.004f, 1f),
                                        lineIndex = lineIdx
                                    )
                                )
                            }
                            currentWord = StringBuilder()
                            minX = Float.MAX_VALUE
                            minY = Float.MAX_VALUE
                            maxX = -Float.MAX_VALUE
                            maxY = -Float.MAX_VALUE
                        }

                        for (tp in textPositions) {
                            val ch = tp.unicode ?: ""
                            if (ch.isBlank()) {
                                flushWord()
                            } else {
                                currentWord.append(ch)
                                val x0 = tp.xDirAdj
                                val h = tp.heightDir.coerceAtLeast(1f)
                                val y0 = tp.yDirAdj - h
                                val x1 = x0 + tp.widthDirAdj
                                val y1 = tp.yDirAdj + h * 0.22f
                                minX = min(minX, min(x0, x1))
                                maxX = max(maxX, max(x0, x1))
                                minY = min(minY, min(y0, y1))
                                maxY = max(maxY, max(y0, y1))
                            }
                        }
                        flushWord()
                    }
                }
                stripper.getText(doc)
            } catch (t: Throwable) {
                System.err.println("PdfTextPositionExtractor failed for $filePath page=$pageNumberOneBased: ${t.message}")
            }
            extracted
        } ?: return@withContext emptyList()

        cacheMutex.withLock { cache[key] = words }
        words
    }
}
