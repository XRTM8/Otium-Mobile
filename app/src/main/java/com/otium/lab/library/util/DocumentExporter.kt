package com.otium.lab.library.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.otium.lab.R
import com.otium.lab.pdf.model.HighlightStyle
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.pdf.store.InkAnnotationStore
import com.otium.lab.pdf.store.PdfPasswordStore
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import java.io.File

object DocumentExporter {

    private const val SHARED_EXPORTS_DIR = "shared_exports"

    private fun mapDisplayPointToPdfCoords(
        nx: Float,
        ny: Float,
        box: PDRectangle,
        rotation: Int
    ): Pair<Float, Float> {
        val pw = box.width
        val ph = box.height
        val x = nx.coerceIn(0f, 1f)
        val y = ny.coerceIn(0f, 1f)
        val normRotation = ((rotation % 360) + 360) % 360
        return when (normRotation) {
            90 -> (box.lowerLeftX + y * pw) to (box.lowerLeftY + x * ph)
            180 -> (box.lowerLeftX + (1f - x) * pw) to (box.lowerLeftY + y * ph)
            270 -> (box.lowerLeftX + (1f - y) * pw) to (box.lowerLeftY + (1f - x) * ph)
            else -> (box.lowerLeftX + x * pw) to (box.lowerLeftY + (1f - y) * ph)
        }
    }

    internal fun mapDisplayRectToPdfCoords(
        rect: NormalizedRect,
        box: PDRectangle,
        rotation: Int
    ): FloatArray {
        val pw = box.width
        val ph = box.height
        val l = rect.left.coerceIn(0f, 1f)
        val t = rect.top.coerceIn(0f, 1f)
        val r = rect.right.coerceIn(l, 1f)
        val b = rect.bottom.coerceIn(t, 1f)

        val normRotation = ((rotation % 360) + 360) % 360
        return when (normRotation) {
            90 -> floatArrayOf(
                box.lowerLeftX + t * pw,
                box.lowerLeftY + l * ph,
                ((b - t) * pw).coerceAtLeast(1f),
                ((r - l) * ph).coerceAtLeast(1f)
            )
            180 -> floatArrayOf(
                box.lowerLeftX + (1f - r) * pw,
                box.lowerLeftY + t * ph,
                ((r - l) * pw).coerceAtLeast(1f),
                ((b - t) * ph).coerceAtLeast(1f)
            )
            270 -> floatArrayOf(
                box.lowerLeftX + (1f - b) * pw,
                box.lowerLeftY + (1f - r) * ph,
                ((b - t) * pw).coerceAtLeast(1f),
                ((r - l) * ph).coerceAtLeast(1f)
            )
            else -> floatArrayOf(
                box.lowerLeftX + l * pw,
                box.lowerLeftY + (1f - b) * ph,
                ((r - l) * pw).coerceAtLeast(1f),
                ((b - t) * ph).coerceAtLeast(1f)
            )
        }
    }

    fun createAnnotatedCopyIfNeeded(context: Context, uri: Uri, title: String): File? {
        return try {
            val highlights = AnnotationStore(context).getAllHighlights(uri)
            val inkStrokes = InkAnnotationStore(context).getAllStrokes(uri)
            if (highlights.isEmpty() && inkStrokes.isEmpty()) return null
            val input = if (uri.scheme == "file") {
                File(uri.path ?: "").takeIf { it.exists() }?.inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return null

            val exportsDir = File(context.cacheDir, SHARED_EXPORTS_DIR).apply { if (!exists()) mkdirs() }
            val safeName = title.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").ifBlank { "document" }
            val outFile = File(exportsDir, "${safeName}_annotated.pdf")
            input.use { stream ->
                val pwd = PdfPasswordStore(context).getPassword(uri) ?: ""
                PDDocument.load(stream, pwd, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    val byPage = highlights.groupBy { it.pageIndex }
                    val strokesByPage = inkStrokes.groupBy { it.pageIndex }
                    val allPages = (byPage.keys + strokesByPage.keys).distinct()
                    val gs = PDExtendedGraphicsState().apply { nonStrokingAlphaConstant = 0.35f }
                    val inkGs = PDExtendedGraphicsState().apply { strokingAlphaConstant = 1.0f }
                    for (pageIndex in allPages) {
                        if (pageIndex !in 0 until doc.numberOfPages) continue
                        val page = doc.getPage(pageIndex)
                        val box = page.cropBox ?: page.mediaBox
                        val rotation = page.rotation ?: 0
                        PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                            val pageHls = byPage[pageIndex].orEmpty()
                            if (pageHls.isNotEmpty()) {
                                cs.setGraphicsStateParameters(gs)
                                for (hl in pageHls) {
                                    val argb = hl.colorArgb.toInt()
                                    val r = ((argb shr 16) and 0xFF) / 255f
                                    val g = ((argb shr 8) and 0xFF) / 255f
                                    val b = (argb and 0xFF) / 255f
                                    cs.setNonStrokingColor(r, g, b)
                                    cs.setStrokingColor(r, g, b)
                                    cs.setLineWidth(1.8f)
                                    for (rect in hl.bounds) {
                                        val coords = mapDisplayRectToPdfCoords(rect, box, rotation)
                                        when (hl.style) {
                                            HighlightStyle.HIGHLIGHT -> {
                                                cs.addRect(coords[0], coords[1], coords[2], coords[3])
                                                cs.fill()
                                            }
                                            HighlightStyle.UNDERLINE -> {
                                                cs.moveTo(coords[0], coords[1])
                                                cs.lineTo(coords[0] + coords[2], coords[1])
                                                cs.stroke()
                                            }
                                            HighlightStyle.STRIKETHROUGH -> {
                                                val midY = coords[1] + coords[3] * 0.5f
                                                cs.moveTo(coords[0], midY)
                                                cs.lineTo(coords[0] + coords[2], midY)
                                                cs.stroke()
                                            }
                                        }
                                    }
                                }
                            }
                            val pageStrokes = strokesByPage[pageIndex].orEmpty()
                            if (pageStrokes.isNotEmpty()) {
                                cs.setGraphicsStateParameters(inkGs)
                                cs.setLineCapStyle(1)
                                cs.setLineJoinStyle(1)
                                for (stroke in pageStrokes) {
                                    if (stroke.points.size < 2) continue
                                    val argb = stroke.colorArgb.toInt()
                                    val r = ((argb shr 16) and 0xFF) / 255f
                                    val g = ((argb shr 8) and 0xFF) / 255f
                                    val b = (argb and 0xFF) / 255f
                                    cs.setStrokingColor(r, g, b)
                                    cs.setLineWidth((stroke.strokeWidthNorm * box.width).coerceAtLeast(1.2f))
                                    val p0 = stroke.points[0]
                                    val (x0, y0) = mapDisplayPointToPdfCoords(p0.x, p0.y, box, rotation)
                                    cs.moveTo(x0, y0)
                                    for (i in 1 until stroke.points.size) {
                                        val pt = stroke.points[i]
                                        val (xi, yi) = mapDisplayPointToPdfCoords(pt.x, pt.y, box, rotation)
                                        cs.lineTo(xi, yi)
                                    }
                                    cs.stroke()
                                }
                            }
                        }
                    }
                    doc.save(outFile)
                }
            }
            outFile
        } catch (_: Exception) {
            null
        }
    }

    fun prepareShareIntent(context: Context, uri: Uri, title: String): Intent? {
        return try {
            val annotated = createAnnotatedCopyIfNeeded(context, uri, title)
            val shareUri: Uri = when {
                annotated != null && annotated.exists() -> {
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", annotated)
                }
                uri.scheme == "file" -> {
                    val file = File(uri.path ?: "")
                    if (!file.exists()) return null
                    if (DocumentImportHelper.isManagedLocalFile(context, uri)) {
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    } else {
                        val exportsDir = File(context.cacheDir, SHARED_EXPORTS_DIR).apply { if (!exists()) mkdirs() }
                        val safeName = title.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").ifBlank { "document" }
                        val copy = File(exportsDir, "$safeName.pdf")
                        file.copyTo(copy, overwrite = true)
                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
                    }
                }
                else -> {
                    runCatching {
                        val exportsDir = File(context.cacheDir, SHARED_EXPORTS_DIR).apply { if (!exists()) mkdirs() }
                        val safeName = title.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").ifBlank { "document" }
                        val copy = File(exportsDir, "$safeName.pdf")
                        val input = context.contentResolver.openInputStream(uri)
                        if (input != null) {
                            input.use { src -> copy.outputStream().use { dst -> src.copyTo(dst) } }
                            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", copy)
                        } else {
                            uri
                        }
                    }.getOrDefault(uri)
                }
            }

            Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, shareUri)
                putExtra(Intent.EXTRA_SUBJECT, title)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun shareText(context: Context, title: String, text: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_quote_chooser)))
    }

    fun exportToDownloads(context: Context, uri: Uri, title: String): Boolean {
        val annotatedTemp = createAnnotatedCopyIfNeeded(context, uri, title)
        return try {
            val resolver = context.contentResolver
            val inputStream = when {
                annotatedTemp != null && annotatedTemp.exists() -> annotatedTemp.inputStream()
                uri.scheme == "file" -> File(uri.path ?: "").inputStream()
                else -> resolver.openInputStream(uri)
            } ?: return false

            val filename = "${title.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_").ifBlank { "document" }}.pdf"

            inputStream.use { src ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
                        put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
                    }
                    val destUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
                    val out = resolver.openOutputStream(destUri) ?: return false
                    out.use { dst -> src.copyTo(dst) }
                    true
                } else {
                    // Pre-Android 10 fallback into app-specific external Downloads without requiring WRITE_EXTERNAL_STORAGE
                    val appDownloads = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: return false
                    if (!appDownloads.exists()) appDownloads.mkdirs()
                    val destFile = File(appDownloads, filename)
                    destFile.outputStream().use { dst -> src.copyTo(dst) }
                    true
                }
            }
        } catch (_: Exception) {
            false
        } finally {
            annotatedTemp?.delete()
        }
    }
}
