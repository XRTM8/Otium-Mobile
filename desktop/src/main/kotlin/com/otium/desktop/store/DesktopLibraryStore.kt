package com.otium.desktop.store

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopPreferences
import com.otium.desktop.pdf.DesktopPdfRenderer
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
        runCatching {
            val type = object : TypeToken<List<DesktopDocument>>() {}.type
            val list: List<DesktopDocument> = gson.fromJson(libraryFile.readText(), type) ?: emptyList()
            list.filter { File(it.filePath).exists() }.sortedByDescending { it.lastOpenedEpochMs }
        }.getOrDefault(emptyList())
    }

    suspend fun saveDocuments(documents: List<DesktopDocument>) = withContext(Dispatchers.IO) {
        runCatching {
            libraryFile.writeText(gson.toJson(documents))
        }
    }

    suspend fun loadPreferences(): DesktopPreferences = withContext(Dispatchers.IO) {
        if (!prefsFile.exists()) return@withContext DesktopPreferences()
        runCatching {
            gson.fromJson(prefsFile.readText(), DesktopPreferences::class.java) ?: DesktopPreferences()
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
