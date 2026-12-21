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
        appendLine("# ${documentTitle.trim().ifEmpty { "Untitled Document" }}")
        if (totalPages > 0) {
            appendLine()
            appendLine("- **Pages:** $totalPages")
        }

        val sortedBookmarks = bookmarks.distinct().sorted()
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
                appendLine()
                val quoteLines = hl.text.trim().lines()
                for (line in quoteLines) {
                    appendLine("> $line")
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
                appendLine("- **Page ${note.pageNumber}:** ${note.text.trim()}")
            }
            appendLine()
        }
    }.trimEnd() + "\n"
}
