package com.otium.desktop.store

import com.google.gson.GsonBuilder
import com.google.gson.reflect.TypeToken
import com.otium.desktop.model.*
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.PdfOpenStatus
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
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
    private val gson = GsonBuilder().setPrettyPrinting().create()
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
        val tmpPath = Files.createTempFile(target.parentFile.toPath(), "${target.name}.", ".tmp")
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
                val migrated = parseDocumentsJson(libraryFile.readText())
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
        parseDocumentsJson(libraryFile.readText())
    }

    internal fun parseDocumentsJson(json: String): List<DesktopDocument> = runCatching {
        val type = object : TypeToken<List<DesktopDocument>>() {}.type
        val list: List<DesktopDocument> = gson.fromJson(json, type) ?: emptyList()
        list.map { sanitizeDocument(it) }
            .sortedByDescending { it.lastOpenedEpochMs }
    }.getOrDefault(emptyList())

    @Suppress("USELESS_ELVIS")
    internal fun sanitizeDocument(doc: DesktopDocument): DesktopDocument = doc.copy(
        bookmarks = doc.bookmarks ?: emptyList(),
        notes = doc.notes ?: emptyList(),
        highlights = (doc.highlights ?: emptyList()).map { hl ->
            hl.copy(
                colorHex = hl.colorHex ?: "#FFD54F",
                textSnippet = hl.textSnippet ?: ""
            )
        }
    )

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
                writeAtomic(libraryFile, gson.toJson(documents))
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

    suspend fun savePreferences(prefs: DesktopPreferences): Boolean = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            runCatching {
                writeAtomic(prefsFile, gson.toJson(prefs))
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
        val canonical = file.canonicalPath
        val status = DesktopPdfRenderer.probeDocument(canonical, password)
        if (status is PdfOpenStatus.PasswordRequired) return PdfImportResult.PasswordRequired(file)
        if (status !is PdfOpenStatus.Ready || status.pageCount <= 0) return PdfImportResult.Failed

        val already = existing.find { it.filePath.equals(canonical, ignoreCase = true) }
        val now = System.currentTimeMillis()
        if (already != null) {
            val updated = already.copy(lastOpenedEpochMs = now)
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
