package com.otium.desktop.pdf

import com.otium.desktop.model.DesktopHighlight
import com.otium.shared.core.NormalizedCropRect
import com.otium.shared.core.SharedHighlightGeometry
import com.otium.shared.core.SharedRect
import com.otium.shared.core.SharedTextSpan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.apache.pdfbox.text.PDFTextStripper
import org.apache.pdfbox.text.TextPosition
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

data class PdfWordBox(
    val text: String,
    val xFraction: Float,
    val yFraction: Float,
    val wFraction: Float,
    val hFraction: Float,
    val lineIndex: Int = 0
) {
    fun toSharedRect(): SharedRect = SharedRect.fromOriginSize(xFraction, yFraction, wFraction, hFraction)
    fun toSharedSpan(): SharedTextSpan = SharedTextSpan(text = text, bounds = toSharedRect(), lineIndex = lineIndex)
}

/**
 * Pure geometry helpers for highlight merging and CropBox / auto-crop coordinate mapping.
 * Delegates core RTL, line-grouping, snippet-ordering, hit-testing, and crop math to [SharedHighlightGeometry].
 */
object PdfHighlightGeometry {

    /** Returns true if the text contains Arabic, Hebrew, or Syriac RTL script characters. */
    fun isRtlText(text: String): Boolean = SharedHighlightGeometry.isRtlText(text)

    /**
     * Orders selected words in natural reading order per visual line:
     * top-to-bottom across lines, right-to-left on predominantly RTL lines,
     * and left-to-right on LTR lines.
     */
    fun buildOrderedSnippet(words: List<PdfWordBox>, maxChars: Int = 240): String =
        SharedHighlightGeometry.buildOrderedSnippet(words.map { it.toSharedSpan() }, maxChars = maxChars)

    /**
     * Merges selected word boxes into at most one [DesktopHighlight] per visual line,
     * eliminating overlapping word gaps and record bloat.
     */
    fun mergeWordsIntoLineHighlights(
        words: List<PdfWordBox>,
        pageNumber: Int,
        colorHex: String,
        snippet: String = buildOrderedSnippet(words)
    ): List<DesktopHighlight> {
        if (words.isEmpty()) return emptyList()
        val lines = SharedHighlightGeometry.groupSpansIntoLines(words.map { it.toSharedSpan() })
        return lines.map { line ->
            val minX = line.minOf { it.bounds.left }.coerceIn(0f, 1f)
            val minY = line.minOf { it.bounds.top }.coerceIn(0f, 1f)
            val maxX = line.maxOf { it.bounds.right }.coerceIn(minX, 1f)
            val maxY = line.maxOf { it.bounds.bottom }.coerceIn(minY, 1f)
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

    /**
     * Returns the most specific highlight containing normalized point ([normX], [normY]),
     * allowing a small forgiving [padding] around narrow highlight bands.
     */
    fun findHighlightAt(
        highlights: List<DesktopHighlight>,
        normX: Float,
        normY: Float,
        padding: Float = 0.004f
    ): DesktopHighlight? {
        return highlights
            .filter { hl ->
                SharedRect.fromOriginSize(hl.xFraction, hl.yFraction, hl.wFraction, hl.hFraction)
                    .contains(normX, normY, toleranceX = padding, toleranceY = padding)
            }
            .minByOrNull { it.wFraction * it.hFraction }
    }

    /**
     * Groups multi-line highlight spans sharing the same page & snippet into one
     * representative item sorted by page number and vertical position.
     */
    fun groupHighlightsByPassage(highlights: List<DesktopHighlight>): List<DesktopHighlight> {
        return highlights
            .sortedWith(compareBy<DesktopHighlight>({ it.page }, { it.yFraction }, { it.xFraction }))
            .distinctBy { if (it.textSnippet.isNotBlank()) "${it.page}#${it.textSnippet}" else it.id }
    }

    /** Maps a full-page normalized highlight into the displayed auto-cropped coordinate space. */
    fun mapHighlightToCrop(hl: DesktopHighlight, crop: NormalizedCropRect?): DesktopHighlight {
        val mapped = SharedHighlightGeometry.mapRectToCrop(
            SharedRect.fromOriginSize(hl.xFraction, hl.yFraction, hl.wFraction, hl.hFraction),
            crop
        )
        return hl.copy(
            xFraction = mapped.left,
            yFraction = mapped.top,
            wFraction = mapped.width.coerceAtLeast(0.001f),
            hFraction = mapped.height.coerceAtLeast(0.001f)
        )
    }

    /** Maps a display-space normalized word box into the displayed auto-cropped coordinate space. */
    fun mapWordToCrop(word: PdfWordBox, crop: NormalizedCropRect?): PdfWordBox {
        val mapped = SharedHighlightGeometry.mapRectToCrop(word.toSharedRect(), crop)
        return word.copy(
            xFraction = mapped.left,
            yFraction = mapped.top,
            wFraction = mapped.width.coerceAtLeast(0.001f),
            hFraction = mapped.height.coerceAtLeast(0.001f)
        )
    }

    /** Maps a display-space normalized point (0..1) inside a cropped page back to full-page space. */
    fun displayToFullPoint(x: Float, y: Float, crop: NormalizedCropRect?): Pair<Float, Float> =
        SharedHighlightGeometry.displayToFullPoint(x, y, crop)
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
