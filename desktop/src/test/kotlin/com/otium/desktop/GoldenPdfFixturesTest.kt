package com.otium.desktop

import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.DesktopPdfAnnotationExporter
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.OtiumNativeSearch
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfTextPositionExtractor
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.SharedArabicSearchMatcher
import com.otium.shared.core.SharedHighlightGeometry
import com.otium.shared.core.SharedRect
import com.otium.shared.core.SharedTextSpan
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Programmatic golden PDF fixture tests generated in memory with PDFBox
 * (zero binary assets, zero copyrighted content).
 */
class GoldenPdfFixturesTest {

    @Test
    fun rotatedPagesRoundTripHighlightRectsAccuratelyAcrossAllFourOrientations() = runBlocking {
        val src = File.createTempFile("golden_rotated_src_", ".pdf")
        val dst = File.createTempFile("golden_rotated_dst_", ".pdf")
        val rotations = listOf(0, 90, 180, 270)
        val a4 = PDRectangle.A4
        try {
            PDDocument().use { doc ->
                for (rot in rotations) {
                    val page = PDPage(a4)
                    page.rotation = rot
                    doc.addPage(page)
                }
                doc.save(src)
            }

            val highlights = rotations.mapIndexed { idx, rot ->
                DesktopHighlight(
                    id = "rot-$rot",
                    page = idx + 1,
                    xFraction = 0.10f,
                    yFraction = 0.20f,
                    wFraction = 0.30f,
                    hFraction = 0.05f,
                    colorHex = "#81C784",
                    textSnippet = "Rotated $rot"
                )
            }

            val result = DesktopPdfAnnotationExporter.exportAnnotatedCopy(src, dst, highlights)
            assertTrue("Expected export success: ${result.exceptionOrNull()}", result.isSuccess)
            assertEquals(4, result.getOrNull())

            Loader.loadPDF(dst).use { out ->
                val w = a4.width
                val h = a4.height
                val expectedBoxes = mapOf(
                    0 to floatArrayOf(0.10f * w, 0.75f * h, 0.40f * w, 0.80f * h),
                    90 to floatArrayOf(0.20f * w, 0.10f * h, 0.25f * w, 0.40f * h),
                    180 to floatArrayOf(0.60f * w, 0.20f * h, 0.90f * w, 0.25f * h),
                    270 to floatArrayOf(0.75f * w, 0.60f * h, 0.80f * w, 0.90f * h)
                )

                for ((idx, rot) in rotations.withIndex()) {
                    val annots = out.getPage(idx).annotations
                    assertEquals("Expected 1 annotation on rot=$rot page", 1, annots.size)
                    val rect = annots[0].rectangle
                    val exp = expectedBoxes.getValue(rot)
                    assertEquals("rot=$rot llx", exp[0], rect.lowerLeftX, 0.5f)
                    assertEquals("rot=$rot lly", exp[1], rect.lowerLeftY, 0.5f)
                    assertEquals("rot=$rot urx", exp[2], rect.upperRightX, 0.5f)
                    assertEquals("rot=$rot ury", exp[3], rect.upperRightY, 0.5f)
                    assertEquals("Rotated $rot", annots[0].contents)
                }
            }
        } finally {
            src.delete()
            dst.delete()
        }
    }

    @Test
    fun twoColumnPdfKeepsLeftAndRightColumnsSeparatedInSharedGeometry() = runBlocking {
        val pdf = File.createTempFile("golden_two_columns_", ".pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                val font = PDType1Font(Standard14Fonts.FontName.HELVETICA)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(font, 14f)
                    cs.newLineAtOffset(220f, 770f)
                    cs.showText("Document Header")
                    cs.endText()

                    cs.beginText()
                    cs.setFont(font, 11f)
                    cs.newLineAtOffset(50f, 680f)
                    cs.showText("Left column alpha")
                    cs.newLineAtOffset(0f, -20f)
                    cs.showText("Left column beta")
                    cs.endText()

                    cs.beginText()
                    cs.setFont(font, 11f)
                    cs.newLineAtOffset(360f, 680f)
                    cs.showText("Right column gamma")
                    cs.newLineAtOffset(0f, -20f)
                    cs.showText("Right column delta")
                    cs.endText()
                }
                doc.save(pdf)
            }

            val words = PdfTextPositionExtractor.extractWords(pdf.absolutePath, 1)
            assertTrue("Expected extracted words from 2-column PDF", words.size >= 12)

            val mergedLines = SharedHighlightGeometry.mergeBoundsIntoLines(
                words.map { w ->
                    SharedRect.fromOriginSize(w.xFraction, w.yFraction, w.wFraction, w.hFraction)
                }
            )
            // 1 header + 2 left column lines + 2 right column lines = 5 distinct bands
            assertEquals("Expected header + 2 left + 2 right lines without merging across gutter", 5, mergedLines.size)
            val bodyBands = mergedLines.drop(1)
            assertTrue("All body bands must stay strictly on left or right of gutter", bodyBands.all { it.right < 0.50f || it.left > 0.50f })

            // Verify Desktop PdfHighlightGeometry.mergeWordsIntoLineHighlights also preserves the gutter
            val desktopHighlights = PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                words = words,
                pageNumber = 1,
                colorHex = "#FFD54F"
            )
            assertEquals("Desktop mergeWordsIntoLineHighlights must preserve 2-column gutter", 5, desktopHighlights.size)
            val desktopBody = desktopHighlights.drop(1)
            assertTrue(
                "No Desktop highlight band may bridge the center column gutter",
                desktopBody.all { (it.xFraction + it.wFraction) < 0.50f || it.xFraction > 0.50f }
            )
        } finally {
            DesktopPdfRenderer.evictDocument(pdf.absolutePath)
            pdf.delete()
        }
    }

    @Test
    fun mixedBidiTextHandlesRtlOrderingDiacriticsTatweelAndDigits() {
        assertTrue(SharedHighlightGeometry.isRtlText("العربية"))
        assertFalse(SharedHighlightGeometry.isRtlText("English 2026"))

        val arabicSpans = listOf(
            SharedTextSpan("2026", SharedRect(0.20f, 0.20f, 0.28f, 0.23f)),
            SharedTextSpan("المُـفِيدُ", SharedRect(0.32f, 0.20f, 0.45f, 0.23f)),
            SharedTextSpan("الكِتَابُ", SharedRect(0.49f, 0.20f, 0.62f, 0.23f)),
            SharedTextSpan("هذا", SharedRect(0.65f, 0.20f, 0.72f, 0.23f)),
            SharedTextSpan("Otium", SharedRect(0.75f, 0.20f, 0.85f, 0.23f))
        )
        // Majority of spans are RTL (3 of 5) -> line orders right-to-left (still handles mixed Latin/number cleanly)
        val ordered = SharedHighlightGeometry.buildOrderedSnippet(arabicSpans)
        assertTrue(ordered.indexOf("الكِتَابُ") < ordered.indexOf("المُـفِيدُ"))

        val bidiCorpus = "صدرت طبعة الكِـتَابِ الرقميّ سنة ٢٠٢٦ مع Otium Reader"
        val matches = SharedArabicSearchMatcher.findArabicMatches(bidiCorpus, "الكتاب")
        assertEquals(1, matches.size)
        assertEquals("الكِـتَابِ", bidiCorpus.substring(matches[0].startOffset, matches[0].endOffset))
        assertEquals(1, SharedArabicSearchMatcher.findArabicMatches(bidiCorpus, "2026").size)
        assertEquals(1, SharedArabicSearchMatcher.findArabicMatches(bidiCorpus, "otium").size)
        assertEquals(1, SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(bidiCorpus, "كتاب").size)

        // Confirm Desktop wrapper delegates identically
        assertTrue(PdfHighlightGeometry.isRtlText("كِتَابٌ"))
        val desktopWords = listOf(
            PdfWordBox("مفيد", 0.30f, 0.20f, 0.10f, 0.03f),
            PdfWordBox("كتاب", 0.45f, 0.20f, 0.10f, 0.03f)
        )
        assertEquals("كتاب مفيد", PdfHighlightGeometry.buildOrderedSnippet(desktopWords))
    }

    @Test
    fun denseMultilinePaddingNeverOverlapsOrInverts() {
        val canvasHeight = 1000f
        val desiredPadding = 6f
        val lines = (0 until 6).map { i ->
            val top = 0.10f + i * 0.024f // line height 0.020, gap only 0.004 (4px!)
            SharedRect(0.10f, top, 0.90f, top + 0.020f)
        }
        val paddings = lines.indices.map { i ->
            SharedHighlightGeometry.computeSafeVerticalPadding(i, lines, canvasHeight, desiredPadding)
        }
        for (i in 0 until lines.lastIndex) {
            val currBottomPx = lines[i].bottom * canvasHeight + paddings[i].second
            val nextTopPx = lines[i + 1].top * canvasHeight - paddings[i + 1].first
            assertTrue("Bands $i and ${i + 1} must not overlap ($currBottomPx > $nextTopPx)", currBottomPx <= nextTopPx)
            assertTrue("Padding must be non-negative", paddings[i].first >= 0f && paddings[i].second >= 0f)
        }
    }

    @Test
    fun arabicSearchBenchmark500PagesReportsKotlinAndRustThroughput() {
        val baseParagraph = (
            "هذا الكِتَابُ المُـفِيدُ يبحث في تاريخ العلوم والرياضيات والفيزياء الحديثة " +
                "ومنهجية البحث العلمي في المكتبات العربية القديمة خلال القرن العاشر الهجري "
            ).repeat(6)
        val pages = List(500) { idx ->
            if (idx % 5 == 0) "$baseParagraph وهنا ذكر لمخطوطة نادرة رقم ${idx + 1}"
            else "$baseParagraph وملاحظات أخرى في الصفحة رقم ${idx + 1}"
        }
        val query = "الكتاب المفيد"

        // Warmup
        SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(pages[0], query)
        if (OtiumNativeSearch.isNativeActive) {
            OtiumNativeSearch.countMatches(pages[0], query)
        }

        val ktStart = System.nanoTime()
        var ktTotal = 0
        for (page in pages) {
            ktTotal += SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(page, query).size
        }
        val ktMs = (System.nanoTime() - ktStart) / 1_000_000.0

        val rustInfo = if (OtiumNativeSearch.isNativeActive) {
            val rsStart = System.nanoTime()
            var rsTotal = 0
            for (page in pages) {
                rsTotal += OtiumNativeSearch.countMatches(page, query)
            }
            val rsMs = (System.nanoTime() - rsStart) / 1_000_000.0
            "rustMatches=$rsTotal rustMs=${"%.2f".format(rsMs)}"
        } else {
            "rust=UNAVAILABLE"
        }
        println("BENCH_500P: ktMatches=$ktTotal ktMs=${"%.2f".format(ktMs)} $rustInfo")
        assertTrue("Expected matches across 500-page corpus", ktTotal > 0)
    }
}
