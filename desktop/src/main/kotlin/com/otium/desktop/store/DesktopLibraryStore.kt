package com.otium.desktop.store

import com.otium.desktop.model.*
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.PdfOpenStatus
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

sealed interface PdfImportResult {
    data class Success(val document: DesktopDocument, val documents: List<DesktopDocument>) : PdfImportResult
    data class PasswordRequired(val file: File) : PdfImportResult
    data object Failed : PdfImportResult
}

class DesktopLibraryStore {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
    private val baseDir = File(System.getProperty("user.home"), ".otium-desktop").apply { mkdirs() }
    private val libraryFile = File(baseDir, "library.json")
    private val libraryBackupFile = File(baseDir, "library.json.bak")
    private val prefsFile = File(baseDir, "preferences.json")
    private val sqliteStore by lazy {
        runCatching { DesktopSqliteStore(File(baseDir, "otium_desktop.db")) }.onFailure { err ->
            System.err.println("DesktopLibraryStore: SQLite unavailable, falling back to JSON: ${err.message}")
        }.getOrNull()
    }
    private val writeMutex = Mutex()

    private fun writeAtomic(target: File, content: String) {
        val parentDir = target.parentFile?.toPath() ?: File(".").toPath()
        val tmpPath = Files.createTempFile(parentDir, "${target.name}.", ".tmp")
        val tmp = tmpPath.toFile()
        try {
            tmp.writeText(content, Charsets.UTF_8)
            runCatching {
                Files.move(tmpPath, target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            }.onFailure {
                Files.move(tmpPath, target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            runCatching { Files.deleteIfExists(tmpPath) }
            throw t
        }
    }

    suspend fun loadDocuments(): List<DesktopDocument> = withContext(Dispatchers.IO) {
        val sql = sqliteStore
        if (sql != null) {
            val existing = runCatching { sql.loadAllDocuments() }.getOrNull()
            if (existing != null && existing.isNotEmpty()) {
                runCatching { sql.markLegacyJsonMigrated() }
                return@withContext existing
            }
            val alreadyMigrated = runCatching { sql.isLegacyJsonMigrated() }.getOrDefault(false)
            if (!alreadyMigrated && libraryFile.exists()) {
                val migrated = parseDocumentsJson(libraryFile.readText(Charsets.UTF_8))
                if (migrated.isNotEmpty()) {
                    runCatching {
                        sql.replaceAllDocuments(migrated)
                        sql.markLegacyJsonMigrated()
                        if (!libraryBackupFile.exists()) {
                            libraryFile.copyTo(libraryBackupFile, overwrite = false)
                        }
                    }
                    return@withContext migrated
                }
            }
            return@withContext emptyList()
        }
        if (!libraryFile.exists()) return@withContext emptyList()
        parseDocumentsJson(libraryFile.readText(Charsets.UTF_8))
    }

    internal fun parseDocumentsJson(rawJson: String): List<DesktopDocument> = runCatching {
        val list: List<DesktopDocument> = json.decodeFromString(rawJson)
        list.map { sanitizeDocument(it) }
            .sortedByDescending { it.lastOpenedEpochMs }
    }.getOrDefault(emptyList())

    internal fun sanitizeDocument(doc: DesktopDocument): DesktopDocument = doc

    suspend fun saveDocuments(documents: List<DesktopDocument>): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val sql = sqliteStore
            if (sql != null) {
                val savedSql = runCatching {
                    sql.replaceAllDocuments(documents)
                    true
                }.onFailure { err ->
                    System.err.println("DesktopLibraryStore: failed to save SQLite documents: ${err.message}")
                }.getOrDefault(false)
                if (savedSql) return@withLock true
            }
            runCatching {
                writeAtomic(libraryFile, json.encodeToString(documents))
                true
            }.onFailure { err ->
                System.err.println("DesktopLibraryStore: failed to save documents: ${err.message}")
            }.getOrDefault(false)
        }
    }

    suspend fun upsertDocument(document: DesktopDocument): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val sql = sqliteStore ?: return@withLock false
                sql.upsertDocument(document)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun updateLastPage(docId: String, lastPage: Int, lastOpenedEpochMs: Long = System.currentTimeMillis()): Boolean =
        withContext(Dispatchers.IO) {
            writeMutex.withLock {
                runCatching {
                    val sql = sqliteStore ?: return@withLock false
                    sql.updateLastPage(docId, lastPage, lastOpenedEpochMs)
                    true
                }.getOrDefault(false)
            }
        }

    suspend fun deleteDocument(docId: String): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                val sql = sqliteStore ?: return@withLock false
                sql.deleteDocument(docId)
                true
            }.getOrDefault(false)
        }
    }

    suspend fun hasIndexedPages(docId: String): Boolean = withContext(Dispatchers.IO) {
        runCatching { sqliteStore?.hasIndexedPages(docId) ?: false }.getOrDefault(false)
    }

    suspend fun indexDocumentPageText(docId: String, pageNumber: Int, rawText: String) = withContext(Dispatchers.IO) {
        runCatching { sqliteStore?.indexPageText(docId, pageNumber, rawText) }
    }

    suspend fun searchLibraryFts(query: String, docId: String? = null): List<DesktopFtsHit> = withContext(Dispatchers.IO) {
        runCatching { sqliteStore?.searchFts(query, docId).orEmpty() }.getOrDefault(emptyList())
    }

    suspend fun loadPreferences(): DesktopPreferences = withContext(Dispatchers.IO) {
        if (!prefsFile.exists()) return@withContext DesktopPreferences()
        runCatching {
            val raw = json.decodeFromString<DesktopPreferences>(prefsFile.readText(Charsets.UTF_8))
            raw.copy(
                zoomScale = if (raw.zoomScale in 0.4f..3.0f) raw.zoomScale else 1.0f,
                inspectorWidthDp = raw.inspectorWidthDp.coerceIn(200f, 440f).takeIf { it > 0f } ?: 276f,
                windowWidthDp = raw.windowWidthDp.coerceIn(900f, 3840f).takeIf { it > 0f } ?: 1360f,
                windowHeightDp = raw.windowHeightDp.coerceIn(600f, 2160f).takeIf { it > 0f } ?: 860f
            )
        }.getOrDefault(DesktopPreferences())
    }

    suspend fun savePreferences(prefs: DesktopPreferences): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                writeAtomic(prefsFile, json.encodeToString(prefs))
                true
            }.onFailure { err ->
                System.err.println("DesktopLibraryStore: failed to save preferences: ${err.message}")
            }.getOrDefault(false)
        }
    }

    suspend fun importOrUpdatePdf(
        file: File,
        existing: List<DesktopDocument>,
        password: String? = null
    ): PdfImportResult {
        if (!file.exists() || !file.name.endsWith(".pdf", ignoreCase = true)) return PdfImportResult.Failed
        val canonical = runCatching { file.canonicalPath }.getOrElse { file.absolutePath }
        val status = DesktopPdfBackendRegistry.activeBackend.probeDocument(canonical, password)
        if (status is PdfOpenStatus.PasswordRequired) return PdfImportResult.PasswordRequired(file)
        if (status !is PdfOpenStatus.Ready || status.pageCount <= 0) return PdfImportResult.Failed

        val already = existing.find { it.filePath.equals(canonical, ignoreCase = true) }
        val now = System.currentTimeMillis()
        if (already != null) {
            val updated = already.copy(
                lastOpenedEpochMs = now,
                totalPages = status.pageCount,
                lastPage = already.lastPage.coerceIn(1, status.pageCount)
            )
            val newList = listOf(updated) + existing.filterNot { it.id == already.id }
            saveDocuments(newList)
            return PdfImportResult.Success(updated, newList)
        }
        val created = DesktopDocument(
            id = UUID.randomUUID().toString(),
            filePath = canonical,
            title = file.nameWithoutExtension,
            totalPages = status.pageCount,
            lastPage = 1,
            lastOpenedEpochMs = now
        )
        val newList = listOf(created) + existing
        saveDocuments(newList)
        return PdfImportResult.Success(created, newList)
    }
}
