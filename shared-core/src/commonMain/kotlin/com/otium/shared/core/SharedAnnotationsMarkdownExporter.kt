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

enum class ExportStyle {
    STANDARD,
    OBSIDIAN
}

enum class ExportGrouping {
    BY_PAGE,
    BY_COLOR
}

object SharedAnnotationsMarkdownExporter {

    fun exportToMarkdown(
        documentTitle: String,
        totalPages: Int = 0,
        bookmarks: List<Int> = emptyList(),
        highlights: List<ExportableHighlight> = emptyList(),
        notes: List<ExportableNote> = emptyList(),
        style: ExportStyle = ExportStyle.STANDARD,
        grouping: ExportGrouping = ExportGrouping.BY_PAGE,
        notesOnly: Boolean = false,
        exportedDate: String? = null,
        tags: List<String> = emptyList()
    ): String = buildString {
        val cleanTitle = documentTitle.replace(Regex("\\s+"), " ").trim().ifEmpty { "Untitled Document" }
        val filteredHighlights = if (notesOnly) highlights.filter { it.note.isNotBlank() } else highlights
        val filteredNotes = notes.filter { it.text.isNotBlank() }
        val sortedBookmarks = if (notesOnly) emptyList() else bookmarks.filter { it > 0 }.distinct().sorted()

        if (style == ExportStyle.OBSIDIAN) {
            appendObsidianFrontmatter(cleanTitle, totalPages, exportedDate, tags)
        }

        appendLine("# $cleanTitle")
        if (totalPages > 0 && style == ExportStyle.STANDARD) {
            appendLine()
            appendLine("- **Pages:** $totalPages")
        }

        if (sortedBookmarks.isNotEmpty()) {
            appendLine()
            appendLine("## Bookmarks")
            appendLine()
            appendLine(sortedBookmarks.joinToString(", ") { "p. $it" })
        }

        if (filteredHighlights.isNotEmpty()) {
            appendLine()
            appendLine("## Highlights")
            appendLine()
            when (grouping) {
                ExportGrouping.BY_PAGE -> {
                    for (hl in filteredHighlights.sortedBy { it.pageNumber }) {
                        appendHighlight(hl, style, showColorTag = true)
                    }
                }
                ExportGrouping.BY_COLOR -> {
                    val byColor = filteredHighlights.groupBy { OtiumHighlightColor.fromHex(it.colorHex) }
                    for (color in OtiumHighlightColor.entries) {
                        val group = byColor[color]?.sortedBy { it.pageNumber }.orEmpty()
                        if (group.isEmpty()) continue
                        appendLine("### ${color.displayName()}")
                        appendLine()
                        for (hl in group) {
                            appendHighlight(hl, style, showColorTag = false)
                        }
                    }
                }
            }
        }

        val sortedNotes = filteredNotes.sortedBy { it.pageNumber }
        if (sortedNotes.isNotEmpty()) {
            appendLine("## Notes")
            appendLine()
            for (note in sortedNotes) {
                appendNote(note, style)
            }
            appendLine()
        }
    }.trimEnd() + "\n"

    private fun StringBuilder.appendObsidianFrontmatter(
        cleanTitle: String,
        totalPages: Int,
        exportedDate: String?,
        tags: List<String>
    ) {
        val escapedTitle = cleanTitle.replace("\\", "\\\\").replace("\"", "\\\"")
        val normalizedTags = (listOf("book-notes") + tags.map { it.trim().removePrefix("#") })
            .filter { it.isNotEmpty() }
            .distinct()
        appendLine("---")
        appendLine("title: \"$escapedTitle\"")
        appendLine("type: book-notes")
        if (totalPages > 0) {
            appendLine("pages: $totalPages")
        }
        val cleanDate = exportedDate?.trim().orEmpty()
        if (cleanDate.isNotEmpty()) {
            appendLine("exported: $cleanDate")
        }
        appendLine("tags:")
        for (tag in normalizedTags) {
            appendLine("  - $tag")
        }
        appendLine("---")
        appendLine()
    }

    private fun StringBuilder.appendHighlight(
        hl: ExportableHighlight,
        style: ExportStyle,
        showColorTag: Boolean
    ) {
        val colorName = OtiumHighlightColor.fromHex(hl.colorHex).displayName()
        val trimmedText = hl.text.trim()
        val trimmedNote = hl.note.trim()

        if (style == ExportStyle.OBSIDIAN) {
            val calloutType = if (trimmedText.isNotEmpty()) "quote" else "note"
            val label = if (showColorTag) "Page ${hl.pageNumber} · $colorName" else "Page ${hl.pageNumber}"
            appendLine("> [!$calloutType] $label")
            if (trimmedText.isNotEmpty()) {
                for (line in trimmedText.lines()) {
                    if (line.isEmpty()) appendLine(">") else appendLine("> $line")
                }
            }
            if (trimmedNote.isNotEmpty()) {
                if (trimmedText.isNotEmpty()) appendLine(">")
                val noteLines = trimmedNote.lines()
                appendLine("> **Note:** ${noteLines[0]}")
                for (i in 1 until noteLines.size) {
                    if (noteLines[i].isEmpty()) appendLine(">") else appendLine("> ${noteLines[i]}")
                }
            }
            appendLine()
            return
        }

        if (showColorTag) {
            appendLine("### Page ${hl.pageNumber} · `[$colorName]`")
        } else {
            appendLine("#### Page ${hl.pageNumber}")
        }
        if (trimmedText.isNotEmpty()) {
            appendLine()
            for (line in trimmedText.lines()) {
                if (line.isEmpty()) appendLine(">") else appendLine("> $line")
            }
        }
        if (trimmedNote.isNotEmpty()) {
            appendLine()
            val noteLines = trimmedNote.lines()
            appendLine("**Note:** ${noteLines[0]}")
            for (i in 1 until noteLines.size) {
                appendLine(noteLines[i])
            }
        }
        appendLine()
    }

    private fun StringBuilder.appendNote(note: ExportableNote, style: ExportStyle) {
        val lines = note.text.trim().lines()
        if (lines.isEmpty() || (lines.size == 1 && lines[0].isEmpty())) return
        if (style == ExportStyle.OBSIDIAN) {
            appendLine("> [!note] Page ${note.pageNumber}")
            for (line in lines) {
                if (line.isEmpty()) appendLine(">") else appendLine("> $line")
            }
            appendLine()
            return
        }
        appendLine("- **Page ${note.pageNumber}:** ${lines[0]}")
        for (i in 1 until lines.size) {
            if (lines[i].isEmpty()) appendLine() else appendLine("  ${lines[i]}")
        }
    }

    private fun OtiumHighlightColor.displayName(): String =
        name.lowercase().replaceFirstChar { it.uppercase() }
}
