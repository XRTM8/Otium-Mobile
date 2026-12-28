package com.otium.desktop

import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.DesktopPdfAnnotationExporter
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfTextPositionExtractor
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.NormalizedCropRect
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    @Test
    fun mergeWordsSeparatesDistinctVerticalLinesEvenWithSameLineIndex() {
        val words = listOf(
            PdfWordBox("Top", 0.10f, 0.20f, 0.08f, 0.02f, lineIndex = 0),
            PdfWordBox("line", 0.20f, 0.20f, 0.08f, 0.02f, lineIndex = 0),
            PdfWordBox("Bottom", 0.10f, 0.40f, 0.10f, 0.02f, lineIndex = 0),
            PdfWordBox("line", 0.22f, 0.40f, 0.08f, 0.02f, lineIndex = 0)
        )
        val merged = PdfHighlightGeometry.mergeWordsIntoLineHighlights(
            words = words,
            pageNumber = 1,
            colorHex = "#81C784"
        )
        assertEquals("Distinct vertical lines with lineIndex=0 must stay separate", 2, merged.size)
    }

    @Test
    fun buildOrderedSnippetOrdersArabicWordsRightToLeft() {
        assertTrue(PdfHighlightGeometry.isRtlText("مرحبا"))
        assertFalse(PdfHighlightGeometry.isRtlText("Hello"))

        val arabicWords = listOf(
            PdfWordBox("جميل", 0.30f, 0.20f, 0.10f, 0.03f, lineIndex = 0),
            PdfWordBox("كتاب", 0.45f, 0.20f, 0.10f, 0.03f, lineIndex = 0),
            PdfWordBox("هذا", 0.60f, 0.20f, 0.08f, 0.03f, lineIndex = 0)
        )
        assertEquals("هذا كتاب جميل", PdfHighlightGeometry.buildOrderedSnippet(arabicWords))

        val englishWords = listOf(
            PdfWordBox("world", 0.30f, 0.20f, 0.10f, 0.03f, lineIndex = 0),
            PdfWordBox("Hello", 0.15f, 0.20f, 0.10f, 0.03f, lineIndex = 0)
        )
        assertEquals("Hello world", PdfHighlightGeometry.buildOrderedSnippet(englishWords))
    }

    @Test
    fun findHighlightAtReturnsSmallestOverlappingHighlight() {
        val outer = DesktopHighlight("outer", 1, 0.1f, 0.1f, 0.5f, 0.2f, "#FFD54F", "Outer")
        val inner = DesktopHighlight("inner", 1, 0.2f, 0.12f, 0.1f, 0.05f, "#64B5F6", "Inner")
        assertEquals("inner", PdfHighlightGeometry.findHighlightAt(listOf(outer, inner), 0.25f, 0.14f)?.id)
        assertEquals("outer", PdfHighlightGeometry.findHighlightAt(listOf(outer, inner), 0.45f, 0.15f)?.id)
        assertNull(PdfHighlightGeometry.findHighlightAt(listOf(outer, inner), 0.9f, 0.9f))
    }

    @Test
    fun groupHighlightsByPassageDeduplicatesAndSortsByPageAndY() {
        val h1 = DesktopHighlight("1", 2, 0.1f, 0.3f, 0.4f, 0.02f, "#FFD54F", "Quote B")
        val h2 = DesktopHighlight("2", 2, 0.1f, 0.33f, 0.3f, 0.02f, "#FFD54F", "Quote B")
        val h3 = DesktopHighlight("3", 1, 0.1f, 0.5f, 0.4f, 0.02f, "#81C784", "Quote A")
        val grouped = PdfHighlightGeometry.groupHighlightsByPassage(listOf(h1, h2, h3))
        assertEquals(2, grouped.size)
        assertEquals("Quote A", grouped[0].textSnippet)
        assertEquals("Quote B", grouped[1].textSnippet)
    }

    @Test
    fun exportAnnotatedCopyEmbedsHighlightAnnotation() = runBlocking {
        val src = File.createTempFile("otium_annot_src_", ".pdf")
        val dst = File.createTempFile("otium_annot_dst_", ".pdf")
        try {
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.A4))
                doc.save(src)
            }
            val hl = DesktopHighlight("h1", 1, 0.1f, 0.2f, 0.4f, 0.03f, "#FFD54F", "Important note")
            val res = DesktopPdfAnnotationExporter.exportAnnotatedCopy(src, dst, listOf(hl))
            assertTrue("Expected export success: ${res.exceptionOrNull()}", res.isSuccess)
            assertEquals(1, res.getOrNull())

            Loader.loadPDF(dst).use { out ->
                val annots = out.getPage(0).annotations
                assertEquals(1, annots.size)
                assertNotNull(annots[0].contents)
                assertEquals("Important note", annots[0].contents)
            }
        } finally {
            src.delete()
            dst.delete()
        }
    }

    @Test
    fun exportAnnotatedCopyHandlesAllRotationsAndSkipsDegenerateHighlights() = runBlocking {
        for (rotation in listOf(0, 90, 180, 270)) {
            val src = File.createTempFile("otium_rot_${rotation}_src_", ".pdf")
            val dst = File.createTempFile("otium_rot_${rotation}_dst_", ".pdf")
            try {
                PDDocument().use { doc ->
                    val page = PDPage(PDRectangle.A4)
                    page.rotation = rotation
                    doc.addPage(page)
                    doc.save(src)
                }
                val valid = DesktopHighlight("v1", 1, 0.1f, 0.2f, 0.3f, 0.05f, "#64B5F6", "Rot $rotation")
                val zeroW = DesktopHighlight("z1", 1, 0.1f, 0.2f, 0f, 0.05f, "#64B5F6", "Zero width")
                val zeroH = DesktopHighlight("z2", 1, 0.1f, 0.2f, 0.3f, 0f, "#64B5F6", "Zero height")
                val res = DesktopPdfAnnotationExporter.exportAnnotatedCopy(src, dst, listOf(valid, zeroW, zeroH))
                assertTrue("Rotation $rotation export should succeed", res.isSuccess)
                assertEquals("Only 1 valid highlight should be exported for rotation $rotation", 1, res.getOrNull())

                Loader.loadPDF(dst).use { out ->
                    val annots = out.getPage(0).annotations
                    assertEquals(1, annots.size)
                    val rect = annots[0].rectangle
                    assertTrue("Rectangle width must be positive for rot=$rotation", rect.width > 0f)
                    assertTrue("Rectangle height must be positive for rot=$rotation", rect.height > 0f)
                    assertEquals("Rot $rotation", annots[0].contents)
                }
            } finally {
                src.delete()
                dst.delete()
            }
        }
    }

    @Test
    fun mergeWordsHandlesEmptyInputAndOrdersHighlightsTopToBottom() {
        val empty = PdfHighlightGeometry.mergeWordsIntoLineHighlights(emptyList(), 1, "#FFD54F")
        assertTrue(empty.isEmpty())

        val hls = listOf(
            DesktopHighlight("b", 1, 0.5f, 0.1f, 0.2f, 0.02f, "#FFD54F", "Top right"),
            DesktopHighlight("a", 1, 0.1f, 0.1f, 0.2f, 0.02f, "#FFD54F", "Top left"),
            DesktopHighlight("c", 1, 0.1f, 0.4f, 0.2f, 0.02f, "#FFD54F", "Bottom")
        )
        val ordered = PdfHighlightGeometry.groupHighlightsByPassage(hls)
        assertEquals(listOf("Top left", "Top right", "Bottom"), ordered.map { it.textSnippet })
    }
}
