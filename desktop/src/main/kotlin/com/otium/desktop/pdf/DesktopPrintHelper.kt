package com.otium.desktop.pdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.printing.PDFPageable
import java.awt.print.PrinterJob

object DesktopPrintHelper {
    suspend fun printDocument(filePath: String, documentTitle: String): Boolean = withContext(Dispatchers.IO) {
        val doc = DesktopPdfRenderer.obtainDocument(filePath) ?: return@withContext false
        runCatching {
            val job = PrinterJob.getPrinterJob()
            job.jobName = documentTitle
            job.setPageable(PDFPageable(doc))
            if (job.printDialog()) {
                job.print()
                true
            } else {
                false
            }
        }.getOrDefault(false)
    }
}
