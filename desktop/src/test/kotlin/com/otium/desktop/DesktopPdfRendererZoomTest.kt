package com.otium.desktop

import androidx.compose.ui.graphics.toPixelMap
import com.otium.desktop.pdf.DesktopPdfRenderer
import kotlinx.coroutines.runBlocking
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import java.awt.Color
import java.io.File
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopPdfRendererZoomTest {

    private fun createSamplePdf(): File {
        val file = File.createTempFile("otium_zoom_test_", ".pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                // Draw dark rectangles in all 4 quadrants so no quadrant is pure white.
                cs.setNonStrokingColor(Color(20, 40, 80))
                cs.addRect(40f, 520f, 200f, 240f) // top-left
                cs.fill()
                cs.setNonStrokingColor(Color(160, 40, 40))
                cs.addRect(340f, 520f, 200f, 240f) // top-right
                cs.fill()
                cs.setNonStrokingColor(Color(30, 120, 60))
                cs.addRect(40f, 80f, 200f, 240f) // bottom-left
                cs.fill()
                cs.setNonStrokingColor(Color(80, 40, 140))
                cs.addRect(340f, 80f, 200f, 240f) // bottom-right
                cs.fill()
            }
            doc.save(file)
        }
        return file
    }

    private fun countNonWhitePixels(bmp: androidx.compose.ui.graphics.ImageBitmap): Int {
        val pixels = bmp.toPixelMap()
        var nonWhite = 0
        val stepX = (pixels.width / 40).coerceAtLeast(1)
        val stepY = (pixels.height / 40).coerceAtLeast(1)
        var y = 0
        while (y < pixels.height) {
            var x = 0
            while (x < pixels.width) {
                val c = pixels[x, y]
                if (c.red < 0.95f || c.green < 0.95f || c.blue < 0.95f) nonWhite++
                x += stepX
            }
            y += stepY
        }
        return nonWhite
    }

    @Test
    fun renderPageAtHighZoomProducesVisibleContent() = runBlocking {
        val pdf = createSamplePdf()
        try {
            for (dpi in listOf(72f, 150f, 240f, 360f)) {
                val bmp = DesktopPdfRenderer.renderPage(pdf.absolutePath, 0, dpi)
                assertNotNull("Rendered bitmap at $dpi DPI should not be null", bmp)
                val nonNullBmp = bmp!!
                assertTrue("Invalid bitmap size at $dpi DPI", nonNullBmp.width > 0 && nonNullBmp.height > 0)
                val nonWhite = countNonWhitePixels(nonNullBmp)
                assertTrue("Expected visible content at $dpi DPI, got $nonWhite non-white samples", nonWhite > 50)
            }
        } finally {
            DesktopPdfRenderer.evictDocument(pdf.absolutePath)
            pdf.delete()
        }
    }

    @Test
    fun renderRegionQuadrantsProduceVisibleContent() = runBlocking {
        val pdf = createSamplePdf()
        try {
            val regions = listOf(
                listOf(0f, 0f, 0.5f, 0.5f),
                listOf(0.5f, 0f, 1f, 0.5f),
                listOf(0f, 0.5f, 0.5f, 1f),
                listOf(0.5f, 0.5f, 1f, 1f)
            )
            for ((idx, r) in regions.withIndex()) {
                val bmp = DesktopPdfRenderer.renderRegion(
                    pdf.absolutePath, 0, r[0], r[1], r[2], r[3], targetWidthPx = 800
                )
                assertNotNull("Region $idx should not be null", bmp)
                val nonWhite = countNonWhitePixels(bmp!!)
                assertTrue("Region $idx appeared blank white (nonWhite=$nonWhite)", nonWhite > 50)
            }
        } finally {
            DesktopPdfRenderer.evictDocument(pdf.absolutePath)
            pdf.delete()
        }
    }
}
