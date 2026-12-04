package com.otium.lab

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.otium.lab.library.DocumentStore
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.util.PdfMarginCropper
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.JUnit4
import java.io.File
import java.io.FileOutputStream

@RunWith(JUnit4::class)
class OtiumReaderInstrumentationTest {

    @Test
    fun nativePdfRendererOpensRendersAndCropsRealPdf() {
        runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sampleFile = File(context.cacheDir, "inst_sample.pdf")
        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val paint = Paint().apply { textSize = 24f }
        page.canvas.drawText("Otium Instrumentation Test", 120f, 200f, paint)
        doc.finishPage(page)
        FileOutputStream(sampleFile).use { stream -> doc.writeTo(stream) }
        doc.close()

        val uri = Uri.fromFile(sampleFile)
        val renderer = NativePdfRenderer(context)
        try {
            renderer.open(uri, "inst_sample")
            assertEquals(1, renderer.pageCount)

            val fullBmp = renderer.renderPage(0, targetWidth = 720)
            assertTrue(fullBmp.width >= 720)

            val bounds = PdfMarginCropper.computeContentBounds(fullBmp)
            val regionBmp = renderer.renderRegion(0, bounds.left, bounds.top, bounds.right, bounds.bottom, targetWidth = 720)
            assertTrue(regionBmp != null && regionBmp.width >= 720)

            val store = DocumentStore(context)
            store.addOrUpdateDocument(uri, "inst_sample", isScanned = false, page = 1, total = 1)
            assertTrue(store.isDocumentSaved(uri))
            store.deleteDocument(store.getDocument(uri)!!)
        } finally {
            renderer.close()
            sampleFile.delete()
        }
        }
    }
}
