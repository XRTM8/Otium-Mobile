package com.otium.desktop.store

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopPreferences
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.LibrarySortMode
import com.otium.desktop.model.LibraryViewMode
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.model.ZoomFitMode
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class DesktopLibraryStore {
    private val gson = GsonBuilder().setPrettyPrinting().create()
    private val baseDir = File(System.getProperty("user.home"), ".otium-desktop").apply { mkdirs() }
    private val libraryFile = File(baseDir, "library.json")
    private val prefsFile = File(baseDir, "preferences.json")

    suspend fun loadDocuments(): List<DesktopDocument> = withContext(Dispatchers.IO) {
        if (!libraryFile.exists()) return@withContext emptyList()
        parseDocumentsJson(libraryFile.readText())
    }

    internal fun parseDocumentsJson(json: String): List<DesktopDocument> = runCatching {
        val type = object : TypeToken<List<DesktopDocument>>() {}.type
        val list: List<DesktopDocument> = gson.fromJson(json, type) ?: emptyList()
        list.map { sanitizeDocument(it) }
            .filter { File(it.filePath).exists() }
            .sortedByDescending { it.lastOpenedEpochMs }
    }.getOrDefault(emptyList())

    @Suppress("USELESS_ELVIS")
    internal fun sanitizeDocument(doc: DesktopDocument): DesktopDocument = doc.copy(
        bookmarks = doc.bookmarks ?: emptyList(),
        notes = doc.notes ?: emptyList(),
        highlights = doc.highlights ?: emptyList()
    )

    suspend fun saveDocuments(documents: List<DesktopDocument>) = withContext(Dispatchers.IO) {
        runCatching {
            libraryFile.writeText(gson.toJson(documents))
        }
    }

    suspend fun loadPreferences(): DesktopPreferences = withContext(Dispatchers.IO) {
        if (!prefsFile.exists()) return@withContext DesktopPreferences()
        runCatching {
            val raw = gson.fromJson(prefsFile.readText(), DesktopPreferences::class.java)
                ?: return@withContext DesktopPreferences()
            @Suppress("USELESS_ELVIS")
            raw.copy(
                themeMode = raw.themeMode ?: OtiumThemeMode.AMOLED,
                languageMode = raw.languageMode ?: OtiumLanguageMode.ARABIC,
                pageColorMode = raw.pageColorMode ?: PageColorMode.NORMAL,
                zoomScale = if (raw.zoomScale in 0.4f..3.0f) raw.zoomScale else 1.0f,
                zoomFitMode = raw.zoomFitMode ?: ZoomFitMode.FIT_WIDTH,
                viewLayout = raw.viewLayout ?: DesktopViewLayout.CONTINUOUS,
                libraryViewMode = raw.libraryViewMode ?: LibraryViewMode.GRID,
                librarySortMode = raw.librarySortMode ?: LibrarySortMode.RECENT,
                inspectorWidthDp = raw.inspectorWidthDp.coerceIn(200f, 440f).takeIf { it > 0f } ?: 276f,
                windowWidthDp = raw.windowWidthDp.coerceIn(900f, 3840f).takeIf { it > 0f } ?: 1360f,
                windowHeightDp = raw.windowHeightDp.coerceIn(600f, 2160f).takeIf { it > 0f } ?: 860f,
                openDocIds = raw.openDocIds ?: emptyList()
            )
        }.getOrDefault(DesktopPreferences())
    }

    suspend fun savePreferences(prefs: DesktopPreferences) = withContext(Dispatchers.IO) {
        runCatching {
            prefsFile.writeText(gson.toJson(prefs))
        }
    }

    suspend fun importOrUpdatePdf(file: File, existing: List<DesktopDocument>): Pair<DesktopDocument, List<DesktopDocument>>? {
        if (!file.exists() || !file.name.endsWith(".pdf", ignoreCase = true)) return null
        val canonical = file.canonicalPath
        val already = existing.find { it.filePath.equals(canonical, ignoreCase = true) }
        val now = System.currentTimeMillis()
        if (already != null) {
            val updated = already.copy(lastOpenedEpochMs = now)
            val newList = (listOf(updated) + existing.filterNot { it.id == already.id })
            saveDocuments(newList)
            return updated to newList
        }
        val pageCount = DesktopPdfRenderer.getPageCount(canonical)
        if (pageCount <= 0) return null
        val created = DesktopDocument(
            id = UUID.randomUUID().toString(),
            filePath = canonical,
            title = file.nameWithoutExtension,
            totalPages = pageCount,
            lastPage = 1,
            lastOpenedEpochMs = now
        )
        val newList = listOf(created) + existing
        saveDocuments(newList)
        return created to newList
    }
}
