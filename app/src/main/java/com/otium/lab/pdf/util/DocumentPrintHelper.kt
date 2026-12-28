package com.otium.lab.pdf.util

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import com.otium.lab.library.util.DocumentExporter
import java.io.File
import java.io.FileOutputStream

object DocumentPrintHelper {

    fun printPdf(context: Context, uri: Uri, title: String, annotationUri: Uri = uri): Boolean {
        return try {
            val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
            val jobName = title.ifBlank { "Otium Document" }
            val adapter = object : PrintDocumentAdapter() {
                private var annotatedTemp: File? = null

                override fun onLayout(
                    oldAttributes: PrintAttributes?,
                    newAttributes: PrintAttributes?,
                    cancellationSignal: CancellationSignal?,
                    callback: LayoutResultCallback,
                    extras: Bundle?
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onLayoutCancelled()
                        return
                    }
                    val info = PrintDocumentInfo.Builder("$jobName.pdf")
                        .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                        .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                        .build()
                    callback.onLayoutFinished(info, true)
                }

                override fun onWrite(
                    pages: Array<out PageRange>?,
                    destination: ParcelFileDescriptor?,
                    cancellationSignal: CancellationSignal?,
                    callback: WriteResultCallback
                ) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    if (destination == null) {
                        callback.onWriteFailed("Invalid print destination")
                        return
                    }
                    try {
                        annotatedTemp = DocumentExporter.createAnnotatedCopyIfNeeded(context, annotationUri, title)
                        val input = when {
                            annotatedTemp != null && annotatedTemp!!.exists() -> annotatedTemp!!.inputStream()
                            uri.scheme == "file" -> File(uri.path ?: "").takeIf { it.exists() }?.inputStream()
                            else -> context.contentResolver.openInputStream(uri)
                        }
                        if (input == null) {
                            callback.onWriteFailed("Cannot open PDF")
                            return
                        }
                        input.use { src ->
                            FileOutputStream(destination.fileDescriptor).use { dst ->
                                val buf = ByteArray(16 * 1024)
                                var len: Int
                                while (src.read(buf).also { len = it } > 0) {
                                    if (cancellationSignal?.isCanceled == true) {
                                        callback.onWriteCancelled()
                                        return
                                    }
                                    dst.write(buf, 0, len)
                                }
                            }
                        }
                        callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (e: Exception) {
                        callback.onWriteFailed(e.localizedMessage ?: "Print failed")
                    } finally {
                        runCatching { annotatedTemp?.delete() }
                        annotatedTemp = null
                    }
                }
            }
            printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            true
        } catch (_: Exception) {
            false
        }
    }
}
