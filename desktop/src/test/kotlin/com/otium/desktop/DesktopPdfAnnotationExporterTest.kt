package com.otium.desktop

import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.DesktopPdfAnnotationExporter
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class DesktopPdfAnnotationExporterTest {

    @Test
    fun exportsEmbeddedHighlightAnnotationsReadableByPdfBox() = runBlocking {
        val src = File.createTempFile("otium_annot_src_", ".pdf")
        val dst = File.createTempFile("otium_annot_dst_", ".pdf")
        try {
            PDDocument().use { doc ->
                doc.addPage(PDPage(PDRectangle.A4))
                doc.save(src)
            }
            val hl = DesktopHighlight(
                id = "hl-1",
                page = 1,
                xFraction = 0.1f,
                yFraction = 0.2f,
                wFraction = 0.4f,
                hFraction = 0.05f,
                colorHex = "#FFD54F",
                textSnippet = "Embedded highlight test"
            )
            val result = DesktopPdfAnnotationExporter.exportAnnotatedCopy(src, dst, listOf(hl))
            assertTrue("Export should succeed", result.isSuccess)
            assertEquals(1, result.getOrNull())

            Loader.loadPDF(dst).use { outDoc ->
                val annots = outDoc.getPage(0).annotations
                assertEquals(1, annots.size)
                val markup = annots.first() as PDAnnotationTextMarkup
                assertEquals("Highlight", markup.subtype)
                assertEquals(8, markup.quadPoints.size)
                assertEquals("Embedded highlight test", markup.contents)
            }
        } finally {
            src.delete()
            dst.delete()
        }
    }
}
