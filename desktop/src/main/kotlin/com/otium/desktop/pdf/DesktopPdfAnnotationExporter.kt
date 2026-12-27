package com.otium.desktop.pdf

import com.otium.desktop.model.DesktopHighlight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.graphics.color.PDColor
import org.apache.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationTextMarkup
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationHighlight
import java.io.File

/**
 * Exports a copy of a PDF with standard ISO 32000 Highlight annotations embedded
 * so highlights render natively in Adobe Acrobat, Chrome, Edge, and Preview.
 */
object DesktopPdfAnnotationExporter {

    private fun parseHexRgb(hex: String): FloatArray {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return floatArrayOf(1f, 0.84f, 0.31f)
        return runCatching {
            val r = clean.substring(0, 2).toInt(16) / 255f
            val g = clean.substring(2, 4).toInt(16) / 255f
            val b = clean.substring(4, 6).toInt(16) / 255f
            floatArrayOf(r, g, b)
        }.getOrDefault(floatArrayOf(1f, 0.84f, 0.31f))
    }

    suspend fun exportAnnotatedCopy(
        sourceFile: File,
        targetFile: File,
        highlights: List<DesktopHighlight>,
        password: String? = null
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists()) error("Source PDF does not exist")
            val byPage = highlights.groupBy { it.page }
            var addedCount = 0

            val doc = if (!password.isNullOrEmpty()) Loader.loadPDF(sourceFile, password) else Loader.loadPDF(sourceFile)
            doc.use { pdf ->
                for ((pageNum, pageHighlights) in byPage) {
                    val idx = pageNum - 1
                    if (idx !in 0 until pdf.numberOfPages) continue
                    val page = pdf.getPage(idx)
                    val box = page.cropBox ?: page.mediaBox
                    val pageW = box.width
                    val pageH = box.height
                    val baseX = box.lowerLeftX
                    val baseY = box.lowerLeftY
                    val annotations = page.annotations

                    for (hl in pageHighlights) {
                        val llx = baseX + hl.xFraction.coerceIn(0f, 1f) * pageW
                        val urx = baseX + (hl.xFraction + hl.wFraction).coerceIn(hl.xFraction, 1f) * pageW
                        // Convert top-left normalized Y to PDF bottom-left user space.
                        val ury = baseY + (1f - hl.yFraction.coerceIn(0f, 1f)) * pageH
                        val lly = baseY + (1f - (hl.yFraction + hl.hFraction).coerceIn(hl.yFraction, 1f)) * pageH
                        if (urx <= llx || ury <= lly) continue

                        val annot: PDAnnotationTextMarkup = PDAnnotationHighlight().apply {
                            rectangle = PDRectangle(llx, lly, urx - llx, ury - lly)
                            quadPoints = floatArrayOf(
                                llx, ury,
                                urx, ury,
                                llx, lly,
                                urx, lly
                            )
                            color = PDColor(parseHexRgb(hl.colorHex), PDDeviceRGB.INSTANCE)
                            if (hl.textSnippet.isNotBlank()) {
                                contents = hl.textSnippet
                            }
                            setPrinted(true)
                        }
                        annotations.add(annot)
                        addedCount++
                    }
                    page.annotations = annotations
                }
                targetFile.parentFile?.mkdirs()
                pdf.save(targetFile)
            }
            addedCount
        }
    }
}
