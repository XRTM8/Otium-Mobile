package com.otium.shared.core

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SharedAnnotationsExportTemplatesTest {

    private val sampleHighlights = listOf(
        ExportableHighlight(pageNumber = 12, text = "اقتباس عربي مهم", note = "", colorHex = "#81C784"),
        ExportableHighlight(pageNumber = 4, text = "First line\n\nSecond line", note = "Line 1\nLine 2", colorHex = "#FFD54F"),
        ExportableHighlight(pageNumber = 9, text = "", note = "Figure caption note", colorHex = "#81C784")
    )
    private val sampleNotes = listOf(
        ExportableNote(pageNumber = 7, text = "Standalone 1\nStandalone 2"),
        ExportableNote(pageNumber = 10, text = "   ")
    )

    @Test
    fun obsidianStyleIncludesYamlFrontmatterAndCallouts() {
        val md = SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = "كتاب \"التاريخ\"",
            totalPages = 120,
            bookmarks = listOf(3, 15),
            highlights = sampleHighlights,
            notes = sampleNotes,
            style = ExportStyle.OBSIDIAN,
            grouping = ExportGrouping.BY_PAGE,
            exportedDate = "2026-12-28",
            tags = listOf("#history", "arabic", "book-notes")
        )
        assertTrue(md.startsWith("---\ntitle: \"كتاب \\\"التاريخ\\\"\"\ntype: book-notes\npages: 120\nexported: 2026-12-28\n"))
        assertTrue(md.contains("  - book-notes\n  - history\n  - arabic\n---"))
        assertTrue(md.contains("> [!quote] Page 4 · Yellow\n> First line\n>\n> Second line\n>\n> **Note:** Line 1\n> Line 2"))
        assertTrue(md.contains("> [!note] Page 9 · Green\n> **Note:** Figure caption note"))
        assertTrue(md.contains("> [!note] Page 7\n> Standalone 1\n> Standalone 2"))
        assertFalse(md.contains("Page 10"))
    }

    @Test
    fun groupByColorOrdersCanonicallyAndNotesOnlyFiltersBareHighlightsAndBookmarks() {
        val byColor = SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = "Study",
            highlights = sampleHighlights,
            notes = sampleNotes,
            grouping = ExportGrouping.BY_COLOR,
            notesOnly = true
        )
        val yellowIdx = byColor.indexOf("### Yellow")
        val greenIdx = byColor.indexOf("### Green")
        assertTrue(yellowIdx >= 0 && greenIdx > yellowIdx)
        assertFalse(byColor.contains("## Bookmarks"))
        assertFalse(byColor.contains("اقتباس عربي مهم"))
        assertTrue(byColor.contains("Figure caption note"))
        assertTrue(byColor.contains("- **Page 7:** Standalone 1\n  Standalone 2"))
    }
}
