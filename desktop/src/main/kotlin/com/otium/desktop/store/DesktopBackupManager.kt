package com.otium.desktop.store

import com.google.gson.GsonBuilder
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class OtiumBackupDocument(
    val title: String,
    val lastPage: Int,
    val bookmarks: List<Int> = emptyList(),
    val notes: List<DesktopPageNote> = emptyList(),
    val highlights: List<DesktopHighlight> = emptyList()
)

data class OtiumBackupPayload(
    val formatVersion: Int = 1,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val documents: List<OtiumBackupDocument> = emptyList()
)

object DesktopBackupManager {
    private val gson = GsonBuilder().setPrettyPrinting().create()

    suspend fun exportToFile(targetFile: File, documents: List<DesktopDocument>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val payload = OtiumBackupPayload(
                documents = documents.map { doc ->
                    OtiumBackupDocument(
                        title = doc.title,
                        lastPage = doc.lastPage,
                        bookmarks = doc.bookmarks,
                        notes = doc.notes,
                        highlights = doc.highlights
                    )
                }
            )
            targetFile.writeText(gson.toJson(payload))
            true
        }.getOrDefault(false)
    }

    suspend fun importFromFile(
        sourceFile: File,
        existing: List<DesktopDocument>
    ): List<DesktopDocument>? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext null
        runCatching {
            val payload = gson.fromJson(sourceFile.readText(), OtiumBackupPayload::class.java)
                ?: return@withContext null
            val byTitle = payload.documents.associateBy { it.title.lowercase() }
            @Suppress("USELESS_ELVIS")
            existing.map { doc ->
                val backup = byTitle[doc.title.lowercase()] ?: return@map doc
                doc.copy(
                    lastPage = backup.lastPage.coerceIn(1, doc.totalPages.coerceAtLeast(1)),
                    bookmarks = ((doc.bookmarks ?: emptyList()) + (backup.bookmarks ?: emptyList())).distinct().sorted(),
                    notes = ((doc.notes ?: emptyList()) + (backup.notes ?: emptyList())).distinctBy { it.id },
                    highlights = ((doc.highlights ?: emptyList()) + (backup.highlights ?: emptyList())).distinctBy { it.id }
                )
            }
        }.getOrNull()
    }
}
