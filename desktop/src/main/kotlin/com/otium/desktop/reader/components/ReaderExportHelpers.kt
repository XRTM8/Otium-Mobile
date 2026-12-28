package com.otium.desktop.reader.components

import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.DesktopPdfAnnotationExporter
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.store.DesktopBackupManager
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

internal fun promptSaveTarget(title: String, suggestedName: String, extension: String): File? {
    val dialog = FileDialog(null as Frame?, title, FileDialog.SAVE)
    dialog.file = suggestedName
    dialog.isVisible = true
    val dir = dialog.directory ?: return null
    val fileName = dialog.file ?: return null
    return File(dir, if (fileName.endsWith(extension, ignoreCase = true)) fileName else "$fileName$extension")
}

internal fun sanitizeExportBaseName(title: String): String =
    title.replace(Regex("[^\\p{L}\\p{N}_-]+"), "_")

internal suspend fun exportMarkdownFile(document: DesktopDocument, strings: DesktopStrings): Boolean? {
    val title = if (strings.isArabic) "تصدير الملاحظات Markdown" else "Export Markdown"
    val target = promptSaveTarget(title, "${sanitizeExportBaseName(document.title)}_notes.md", ".md") ?: return null
    return runCatching { DesktopBackupManager.exportDocumentMarkdown(target, document) }.isSuccess
}

internal suspend fun exportAnnotatedPdfFile(document: DesktopDocument, strings: DesktopStrings): Boolean? {
    val title = if (strings.isArabic) "تصدير PDF بالهايلايت المدمج" else "Export Annotated PDF"
    val target = promptSaveTarget(title, "${sanitizeExportBaseName(document.title)}_annotated.pdf", ".pdf") ?: return null
    return runCatching {
        DesktopPdfAnnotationExporter.exportAnnotatedCopy(
            sourceFile = File(document.filePath),
            targetFile = target,
            highlights = document.highlights,
            password = DesktopPdfRenderer.getPassword(document.filePath)
        )
    }.isSuccess
}

internal fun buildRecoloredHighlights(
    highlights: List<DesktopHighlight>,
    highlightId: String,
    newColorHex: String
): List<DesktopHighlight>? {
    val target = highlights.find { it.id == highlightId } ?: return null
    val group = if (target.textSnippet.isNotBlank()) {
        highlights.filter { it.page == target.page && it.textSnippet == target.textSnippet }
    } else {
        listOf(target)
    }
    return group.map { it.copy(colorHex = newColorHex) }
}
