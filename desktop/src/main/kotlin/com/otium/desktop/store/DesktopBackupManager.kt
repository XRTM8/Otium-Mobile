package com.otium.desktop.store

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.shared.core.ExportableHighlight
import com.otium.shared.core.ExportableNote
import com.otium.shared.core.SharedAnnotationsMarkdownExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

@Serializable
data class OtiumBackupDocument(
    val title: String,
    val lastPage: Int,
    val bookmarks: List<Int> = emptyList(),
    val notes: List<DesktopPageNote> = emptyList(),
    val highlights: List<DesktopHighlight> = emptyList(),
    val id: String = "",
    val filePath: String = ""
)

@Serializable
data class OtiumBackupPayload(
    val formatVersion: Int = 1,
    val exportedAtEpochMs: Long = System.currentTimeMillis(),
    val documents: List<OtiumBackupDocument> = emptyList()
)

object DesktopBackupManager {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }

    suspend fun exportToFile(targetFile: File, documents: List<DesktopDocument>): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val payload = OtiumBackupPayload(
                documents = documents.map { doc ->
                    OtiumBackupDocument(
                        title = doc.title,
                        lastPage = doc.lastPage,
                        bookmarks = doc.bookmarks,
                        notes = doc.notes,
                        highlights = doc.highlights,
                        id = doc.id,
                        filePath = doc.filePath
                    )
                }
            )
            targetFile.parentFile?.mkdirs()
            val parentDir = targetFile.parentFile?.toPath() ?: File(".").toPath()
            val tmpPath = Files.createTempFile(parentDir, "${targetFile.name}.", ".tmp")
            try {
                tmpPath.toFile().writeText(json.encodeToString(payload), Charsets.UTF_8)
                runCatching {
                    Files.move(tmpPath, targetFile.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                }.onFailure {
                    Files.move(tmpPath, targetFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } catch (t: Throwable) {
                runCatching { Files.deleteIfExists(tmpPath) }
                throw t
            }
            true
        }.getOrDefault(false)
    }

    suspend fun importFromFile(
        sourceFile: File,
        existing: List<DesktopDocument>
    ): List<DesktopDocument>? = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) return@withContext null
        runCatching {
            val payload = json.decodeFromString<OtiumBackupPayload>(sourceFile.readText(Charsets.UTF_8))
            val byId = payload.documents.filter { it.id.isNotBlank() }.associateBy { it.id }
            val byTitle = payload.documents.groupBy { it.title.lowercase() }
            val matchedKeys = mutableSetOf<OtiumBackupDocument>()
            val mergedExisting = existing.map { doc ->
                val backup = byId[doc.id] ?: byTitle[doc.title.lowercase()]?.firstOrNull() ?: return@map doc
                matchedKeys.add(backup)
                doc.copy(
                    lastPage = backup.lastPage.coerceIn(1, doc.totalPages.coerceAtLeast(1)),
                    bookmarks = (doc.bookmarks + backup.bookmarks).distinct().sorted(),
                    notes = (doc.notes + backup.notes).distinctBy { it.id },
                    highlights = (doc.highlights + backup.highlights).distinctBy { it.id }
                )
            }
            val restoredNew = payload.documents
                .filter { it !in matchedKeys && it.filePath.isNotBlank() && File(it.filePath).exists() }
                .map { b ->
                    DesktopDocument(
                        id = b.id.ifBlank { java.util.UUID.randomUUID().toString() },
                        title = b.title,
                        filePath = b.filePath,
                        lastPage = b.lastPage.coerceAtLeast(1),
                        totalPages = b.lastPage.coerceAtLeast(1),
                        bookmarks = b.bookmarks.distinct().sorted(),
                        notes = b.notes.distinctBy { it.id },
                        highlights = b.highlights.distinctBy { it.id }
                    )
                }
            mergedExisting + restoredNew
        }.getOrNull()
    }

    suspend fun exportDocumentMarkdown(targetFile: File, document: DesktopDocument): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val md = SharedAnnotationsMarkdownExporter.exportToMarkdown(
                documentTitle = document.title,
                totalPages = document.totalPages,
                bookmarks = document.bookmarks,
                highlights = document.highlights.map { hl ->
                    ExportableHighlight(
                        pageNumber = hl.page,
                        text = hl.textSnippet,
                        note = "",
                        colorHex = hl.colorHex
                    )
                },
                notes = document.notes.map { note ->
                    ExportableNote(
                        pageNumber = note.page,
                        text = note.text
                    )
                }
            )
            targetFile.parentFile?.mkdirs()
            targetFile.writeText(md, Charsets.UTF_8)
            true
        }.getOrDefault(false)
    }
}
