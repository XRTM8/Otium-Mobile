package com.otium.lab.library.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File

object DocumentNameResolver {
    private val WHATSAPP_DOC_REGEX = Regex("^DOC-\\d{8}-WA\\d+.*", RegexOption.IGNORE_CASE)

    fun resolveSmartPdfTitle(context: Context, uri: Uri, fallbackTitle: String): String {
        if (!WHATSAPP_DOC_REGEX.matches(fallbackTitle.trim())) return fallbackTitle
        return runCatching {
            val input = if (uri.scheme == "file") {
                File(uri.path ?: "").takeIf { it.exists() }?.inputStream()
            } else {
                context.contentResolver.openInputStream(uri)
            } ?: return fallbackTitle
            input.use { stream ->
                PDDocument.load(stream, MemoryUsageSetting.setupTempFileOnly()).use { doc ->
                    val metaTitle = doc.documentInformation?.title?.trim()
                    if (!metaTitle.isNullOrBlank() && metaTitle.length in 2..80) metaTitle else fallbackTitle
                }
            }
        }.getOrDefault(fallbackTitle)
    }
    fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "file") {
            return File(uri.path ?: "").nameWithoutExtension.ifBlank { "مستند PDF" }
        }
        if (uri.scheme == "content") {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        val name = cursor.getString(nameIndex)
                        if (!name.isNullOrBlank()) {
                            return name.substringBeforeLast('.')
                        }
                    }
                }
            } catch (_: Exception) {}
        }
        val raw = uri.lastPathSegment ?: "مستند PDF"
        val clean = raw.substringAfterLast('/').substringAfterLast(':')
        return if (clean.matches(Regex("^\\d+$")) || clean.isBlank()) "مستند بدون عنوان" else clean.substringBeforeLast('.')
    }
}
