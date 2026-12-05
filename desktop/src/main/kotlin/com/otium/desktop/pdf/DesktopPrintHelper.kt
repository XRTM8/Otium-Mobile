package com.otium.desktop.pdf

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.printing.PDFPageable
import java.awt.print.PrinterJob
import java.io.File

object DesktopPrintHelper {
    suspend fun printDocument(filePath: String, documentTitle: String): Boolean = withContext(Dispatchers.IO) {
        val file = File(filePath)
        if (!file.exists()) return@withContext false
        val pwd = DesktopPdfRenderer.getPassword(filePath)
        runCatching {
            val loaded = if (pwd != null) PDDocument.load(file, pwd) else PDDocument.load(file)
            loaded.use { doc ->
                val job = PrinterJob.getPrinterJob()
                job.jobName = documentTitle
                job.setPageable(PDFPageable(doc))
                if (job.printDialog()) {
                    job.print()
                    true
                } else {
                    false
                }
            }
        }.getOrDefault(false)
    }
}
