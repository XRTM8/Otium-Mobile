package com.otium.shared.core

data class ExportableHighlight(
    val pageNumber: Int,
    val text: String,
    val note: String = "",
    val colorHex: String = "#FFD54F"
)

data class ExportableNote(
    val pageNumber: Int,
    val text: String
)

object SharedAnnotationsMarkdownExporter {

    fun exportToMarkdown(
        documentTitle: String,
        totalPages: Int = 0,
        bookmarks: List<Int> = emptyList(),
        highlights: List<ExportableHighlight> = emptyList(),
        notes: List<ExportableNote> = emptyList()
    ): String = buildString {
        val cleanTitle = documentTitle.replace(Regex("\\s+"), " ").trim().ifEmpty { "Untitled Document" }
        appendLine("# $cleanTitle")
        if (totalPages > 0) {
            appendLine()
            appendLine("- **Pages:** $totalPages")
        }

        val sortedBookmarks = bookmarks.filter { it > 0 }.distinct().sorted()
        if (sortedBookmarks.isNotEmpty()) {
            appendLine()
            appendLine("## Bookmarks")
            appendLine()
            appendLine(sortedBookmarks.joinToString(", ") { "p. $it" })
        }

        val sortedHighlights = highlights.sortedBy { it.pageNumber }
        if (sortedHighlights.isNotEmpty()) {
            appendLine()
            appendLine("## Highlights")
            appendLine()
            for (hl in sortedHighlights) {
                val colorName = OtiumHighlightColor.fromHex(hl.colorHex).name.lowercase().replaceFirstChar { it.uppercase() }
                appendLine("### Page ${hl.pageNumber} · `[$colorName]`")
                val trimmedText = hl.text.trim()
                if (trimmedText.isNotEmpty()) {
                    appendLine()
                    for (line in trimmedText.lines()) {
                        if (line.isEmpty()) appendLine(">") else appendLine("> $line")
                    }
                }
                if (hl.note.isNotBlank()) {
                    appendLine()
                    appendLine("**Note:** ${hl.note.trim()}")
                }
                appendLine()
            }
        }

        val sortedNotes = notes.sortedBy { it.pageNumber }
        if (sortedNotes.isNotEmpty()) {
            appendLine("## Notes")
            appendLine()
            for (note in sortedNotes) {
                val lines = note.text.trim().lines()
                if (lines.isEmpty() || (lines.size == 1 && lines[0].isEmpty())) continue
                appendLine("- **Page ${note.pageNumber}:** ${lines[0]}")
                for (i in 1 until lines.size) {
                    if (lines[i].isEmpty()) appendLine() else appendLine("  ${lines[i]}")
                }
            }
            appendLine()
        }
    }.trimEnd() + "\n"
}
