package com.otium.desktop

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.store.DesktopSqliteStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.DriverManager

class DesktopSqliteMigrationTest {

    private fun tempDbFile(): File {
        val f = File.createTempFile("otium_sqlite_test_", ".db")
        f.delete()
        return f
    }

    @Test
    fun migratesLegacyDocumentsTableAndPersistsNewFields() {
        val dbFile = tempDbFile()
        try {
            // Simulate an older database without folder, is_favorite, or is_rtl_reading columns.
            DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                conn.createStatement().use { st ->
                    st.execute(
                        """
                        CREATE TABLE documents (
                            id TEXT PRIMARY KEY,
                            file_path TEXT NOT NULL,
                            title TEXT NOT NULL,
                            total_pages INTEGER NOT NULL DEFAULT 0,
                            last_page INTEGER NOT NULL DEFAULT 1,
                            last_opened_ms INTEGER NOT NULL DEFAULT 0
                        );
                        """.trimIndent()
                    )
                    st.execute(
                        "INSERT INTO documents (id, file_path, title, total_pages, last_page, last_opened_ms) " +
                            "VALUES ('old-1', 'C:/books/legacy.pdf', 'Legacy Book', 120, 15, 1000);"
                    )
                }
            }

            val store = DesktopSqliteStore(dbFile)
            val loaded = store.loadAllDocuments()
            assertEquals(1, loaded.size)
            assertEquals("Legacy Book", loaded[0].title)
            assertEquals("", loaded[0].folder)
            assertFalse(loaded[0].isFavorite)
            assertFalse(loaded[0].isRtlReading)

            val updated = loaded[0].copy(
                folder = "Arabic",
                isFavorite = true,
                isRtlReading = true
            )
            store.upsertDocument(updated)

            val reloaded = store.loadAllDocuments()
            assertEquals("Arabic", reloaded[0].folder)
            assertTrue(reloaded[0].isFavorite)
            assertTrue(reloaded[0].isRtlReading)
        } finally {
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun legacyMigrationFlagAndFtsSanitizationWorkSafely() {
        val dbFile = tempDbFile()
        try {
            val store = DesktopSqliteStore(dbFile)
            assertFalse(store.isLegacyJsonMigrated())
            store.markLegacyJsonMigrated()
            assertTrue(store.isLegacyJsonMigrated())

            store.upsertDocument(
                DesktopDocument(
                    id = "doc-1",
                    filePath = "C:/books/sample.pdf",
                    title = "Sample",
                    totalPages = 10
                )
            )
            store.indexPageText("doc-1", 1, "مكتبة الكتاب العربي (اختبار: سريع)")

            // Special FTS5 characters and operators must not crash search.
            val trickyQueries = listOf(
                "(",
                "AND OR NOT NEAR",
                "كتاب\" -:",
                "مكتبة* (اختبار)"
            )
            for (q in trickyQueries) {
                store.searchFts(q)
            }

            val hits = store.searchFts("الكتاب")
            assertTrue("Expected at least one FTS hit for normalized Arabic query", hits.isNotEmpty())
        } finally {
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun replaceAllDocumentsCleansOrphanedFtsAndIndexPageTextReplacesAtomically() {
        val dbFile = tempDbFile()
        try {
            val store = DesktopSqliteStore(dbFile)
            val docA = DesktopDocument(id = "doc-a", filePath = "a.pdf", title = "Alpha", totalPages = 5)
            val docB = DesktopDocument(id = "doc-b", filePath = "b.pdf", title = "Beta", totalPages = 5)
            store.replaceAllDocuments(listOf(docA, docB))
            store.indexPageText("doc-a", 1, "الفيزياء الحديثة")
            store.indexPageText("doc-a", 1, "الكيمياء العضوية")
            store.indexPageText("doc-b", 1, "الفيزياء الكمية")

            // Re-indexing page 1 replaces old text and avoids duplicates.
            assertTrue(store.searchFts("الفيزياء", docId = "doc-a").isEmpty())
            assertEquals(1, store.searchFts("الكيمياء", docId = "doc-a").size)
            assertEquals(1, store.searchFts("الفيزياء", limit = 0).size)

            // Removing doc-b via replaceAllDocuments must delete its FTS rows too.
            store.replaceAllDocuments(listOf(docA))
            assertFalse(store.hasIndexedPages("doc-b"))
            assertTrue(store.searchFts("الفيزياء").isEmpty())
        } finally {
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun backupManagerRoundTripsArabicUtf8AndDeduplicatesRestoredEntries() = kotlinx.coroutines.runBlocking {
        val pdfFile = File.createTempFile("otium_arabic_bk_", ".pdf").apply { writeText("%PDF-1.4\n") }
        val backupDir = java.nio.file.Files.createTempDirectory("otium_bk_dir_").toFile()
        val backupFile = File(backupDir, "nested/backup.json")
        try {
            val doc = DesktopDocument(
                id = "ar-1",
                filePath = pdfFile.absolutePath,
                title = "تاريخ الأدب العربي",
                totalPages = 40,
                lastPage = 12,
                bookmarks = listOf(12, 5, 12),
                notes = listOf(
                    com.otium.desktop.model.DesktopPageNote("n1", 5, "ملاحظة مهمة"),
                    com.otium.desktop.model.DesktopPageNote("n1", 5, "مكررة")
                )
            )
            assertTrue(com.otium.desktop.store.DesktopBackupManager.exportToFile(backupFile, listOf(doc)))
            val restored = com.otium.desktop.store.DesktopBackupManager.importFromFile(backupFile, emptyList())
            assertEquals(1, restored?.size)
            assertEquals("تاريخ الأدب العربي", restored?.first()?.title)
            assertEquals(listOf(5, 12), restored?.first()?.bookmarks)
            assertEquals(1, restored?.first()?.notes?.size)
        } finally {
            pdfFile.delete()
            backupDir.deleteRecursively()
        }
    }
}
