package com.otium.desktop

import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfTextPositionExtractor
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.NormalizedCropRect
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType1Font
import org.apache.pdfbox.pdmodel.font.Standard14Fonts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopHighlightEngineTest {

    @Test
    fun mergeWordsIntoLineHighlightsCollapsesWordsPerLine() {
        val words = listOf(
            PdfWordBox("Hello", 0.10f, 0.20f, 0.08f, 0.02f, lineIndex = 0),
            PdfWordBox("world", 0.19f, 0.20f, 0.08f, 0.02f, lineIndex = 0),
            PdfWordBox("test", 0.28f, 0.20f, 0.06f, 0.02f, lineIndex = 0),
            PdfWordBox("Second", 0.10f, 0.26f, 0.10f, 0.02f, lineIndex = 1),
            PdfWordBox("line", 0.21f, 0.26f, 0.06f, 0.02f, lineIndex = 1),
            PdfWordBox("here", 0.28f, 0.26f, 0.06f, 0.02f, lineIndex = 1)
        )
        val merged = PdfHighlightGeometry.mergeWordsIntoLineHighlights(
            words = words,
            pageNumber = 1,
            colorHex = "#FFD54F"
        )
        assertEquals("6 words across 2 lines should merge into 2 highlights", 2, merged.size)
        assertEquals(0.10f, merged[0].xFraction, 0.001f)
        assertEquals(0.24f, merged[0].wFraction, 0.001f)
        assertEquals(0.10f, merged[1].xFraction, 0.001f)
        assertEquals(0.24f, merged[1].wFraction, 0.001f)
    }

    @Test
    fun cropCoordinateMappingRoundTripsAccurately() {
        val crop = NormalizedCropRect(left = 0.1f, top = 0.2f, right = 0.9f, bottom = 0.8f)
        val (fullX, fullY) = PdfHighlightGeometry.displayToFullPoint(0.5f, 0.5f, crop)
        assertEquals(0.5f, fullX, 0.001f)
        assertEquals(0.5f, fullY, 0.001f)

        val (originX, originY) = PdfHighlightGeometry.displayToFullPoint(0f, 0f, crop)
        assertEquals(0.1f, originX, 0.001f)
        assertEquals(0.2f, originY, 0.001f)
    }

    @Test
    fun extractWordsRespectsInsetCropBox() = runBlocking {
        val pdf = File.createTempFile("otium_cropbox_hl_", ".pdf")
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.A4) // 595 x 842
                page.cropBox = PDRectangle(50f, 50f, 500f, 700f)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font(Standard14Fonts.FontName.HELVETICA), 16f)
                    cs.newLineAtOffset(60f, 720f) // near top-left of CropBox
                    cs.showText("Otium Highlight Test")
                    cs.endText()
                }
                doc.save(pdf)
            }
            val words = PdfTextPositionExtractor.extractWords(pdf.absolutePath, 1)
            assertTrue("Expected extracted words from CropBox PDF", words.size >= 3)
            val first = words.first()
            assertTrue("First word xFraction should be near left edge (got ${first.xFraction})", first.xFraction in 0f..0.15f)
            assertTrue("First word yFraction should be near top edge (got ${first.yFraction})", first.yFraction in 0f..0.15f)
        } finally {
            DesktopPdfRenderer.evictDocument(pdf.absolutePath)
            pdf.delete()
        }
    }
}
