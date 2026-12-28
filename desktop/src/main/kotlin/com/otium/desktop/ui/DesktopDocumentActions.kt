package com.otium.desktop.ui

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import java.util.UUID

/**
 * Pure immutable document state mutation helpers extracted from Main.kt
 * so bookmark, note, highlight, and page updates are cleanly testable.
 */
object DesktopDocumentActions {

    fun updatePage(documents: List<DesktopDocument>, docId: String, newPage: Int): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val clamped = newPage.coerceIn(1, doc.totalPages.coerceAtLeast(1))
        val updated = doc.copy(lastPage = clamped, lastOpenedEpochMs = System.currentTimeMillis())
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun toggleBookmark(documents: List<DesktopDocument>, docId: String, page: Int): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val updatedMarks = if (page in doc.bookmarks) doc.bookmarks - page else doc.bookmarks + page
        val updated = doc.copy(bookmarks = updatedMarks.sorted())
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun addNote(documents: List<DesktopDocument>, docId: String, page: Int, text: String): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val newNote = DesktopPageNote(id = UUID.randomUUID().toString(), page = page, text = clean)
        val updated = doc.copy(notes = doc.notes + newNote)
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun addHighlights(
        documents: List<DesktopDocument>,
        docId: String,
        newHighlights: List<DesktopHighlight>
    ): Pair<DesktopDocument, List<DesktopDocument>>? {
        if (newHighlights.isEmpty()) return null
        val doc = documents.find { it.id == docId } ?: return null
        val updated = doc.copy(highlights = doc.highlights + newHighlights)
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun deleteNote(documents: List<DesktopDocument>, docId: String, noteId: String): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val updated = doc.copy(notes = doc.notes.filterNot { it.id == noteId })
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun deleteHighlight(documents: List<DesktopDocument>, docId: String, highlightId: String): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val target = doc.highlights.find { it.id == highlightId }
        val remaining = if (target != null && target.textSnippet.isNotBlank()) {
            doc.highlights.filterNot { it.page == target.page && it.textSnippet == target.textSnippet }
        } else {
            doc.highlights.filterNot { it.id == highlightId }
        }
        val updated = doc.copy(highlights = remaining)
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun updateHighlightColor(
        documents: List<DesktopDocument>,
        docId: String,
        highlightId: String,
        newColorHex: String
    ): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val target = doc.highlights.find { it.id == highlightId } ?: return null
        val updatedHighlights = doc.highlights.map { h ->
            val matches = if (target.textSnippet.isNotBlank()) {
                h.page == target.page && h.textSnippet == target.textSnippet
            } else {
                h.id == highlightId
            }
            if (matches) h.copy(colorHex = newColorHex) else h
        }
        val updated = doc.copy(highlights = updatedHighlights)
        return updated to documents.map { if (it.id == docId) updated else it }
    }

    fun toggleReadingDirection(documents: List<DesktopDocument>, docId: String): Pair<DesktopDocument, List<DesktopDocument>>? {
        val doc = documents.find { it.id == docId } ?: return null
        val updated = doc.copy(isRtlReading = !doc.isRtlReading)
        return updated to documents.map { if (it.id == docId) updated else it }
    }
}
