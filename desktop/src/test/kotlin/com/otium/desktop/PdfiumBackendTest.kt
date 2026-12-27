package com.otium.desktop

import androidx.compose.ui.graphics.toPixelMap
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.PdfOpenStatus
import com.otium.desktop.pdf.PdfiumDesktopBackend
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.awt.Color
import java.io.File

class PdfiumBackendTest {

    private fun createSamplePdf(): File {
        val file = File.createTempFile("otium_pdfium_test_", ".pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.setNonStrokingColor(Color(15, 60, 120))
                cs.addRect(50f, 450f, 220f, 250f)
                cs.fill()
                cs.setNonStrokingColor(Color(160, 35, 35))
                cs.addRect(320f, 120f, 220f, 250f)
                cs.fill()
            }
            doc.save(file)
        }
        return file
    }

    @Test
    fun pdfiumLoadsAndRendersRealPixelsAtHighZoom() = runBlocking {
        assertTrue("pdfium.dll should be loaded on Windows x64", PdfiumDesktopBackend.isAvailable)
        assertEquals("PDFium", DesktopPdfBackendRegistry.activeEngineLabel)

        val pdf = createSamplePdf()
        try {
            val status = PdfiumDesktopBackend.probeDocument(pdf.absolutePath)
            assertTrue("Expected Ready status, got $status", status is PdfOpenStatus.Ready)
            assertEquals(1, (status as PdfOpenStatus.Ready).pageCount)

            val aspect = PdfiumDesktopBackend.getPageAspectRatio(pdf.absolutePath, 0)
            assertTrue("Expected A4 aspect ratio ~1.414, got $aspect", aspect in 1.3f..1.5f)

            for (dpi in listOf(72f, 150f, 240f, 360f)) {
                val bmp = PdfiumDesktopBackend.renderPage(pdf.absolutePath, 0, dpi)
                assertNotNull("PDFium bitmap at $dpi DPI should not be null", bmp)
                val pixels = bmp!!.toPixelMap()
                var nonWhite = 0
                for (y in 0 until pixels.height step (pixels.height / 40).coerceAtLeast(1)) {
                    for (x in 0 until pixels.width step (pixels.width / 40).coerceAtLeast(1)) {
                        val c = pixels[x, y]
                        if (c.red < 0.9f || c.green < 0.9f || c.blue < 0.9f) nonWhite++
                    }
                }
                assertTrue("PDFium output at $dpi DPI appeared blank (nonWhite=$nonWhite)", nonWhite > 50)
            }
        } finally {
            PdfiumDesktopBackend.evictDocument(pdf.absolutePath)
            pdf.delete()
        }
    }
}
