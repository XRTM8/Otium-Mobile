package com.otium.desktop

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.store.DesktopBackupManager
import com.otium.desktop.store.DesktopSqliteStore
import com.otium.shared.protocol.BeamSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.sql.DriverManager

class DesktopBackupAndFtsRegressionTest {

    @Test
    fun concurrentFtsIndexingAndQueriesProduceNoDuplicatesOrErrors() = runBlocking {
        val dbFile = File.createTempFile("otium_concurrent_fts_", ".db").apply { delete() }
        try {
            val store = DesktopSqliteStore(dbFile)
            store.upsertDocument(
                DesktopDocument(
                    id = "doc-conc",
                    filePath = "C:/books/concurrent.pdf",
                    title = "Concurrent Test",
                    totalPages = 10
                )
            )

            coroutineScope {
                repeat(8) { worker ->
                    launch(Dispatchers.IO) {
                        for (page in 1..5) {
                            store.indexPageText("doc-conc", page, "الفيزياء الحديثة عامل $worker صفحة $page")
                            store.searchFts("الفيزياء", docId = "doc-conc")
                        }
                    }
                }
            }

            // Exactly 5 rows (one per page), zero duplicate rows in page_text_fts.
            DriverManager.getConnection("jdbc:sqlite:${dbFile.absolutePath}").use { conn ->
                conn.createStatement().use { st ->
                    st.executeQuery("SELECT COUNT(*) FROM page_text_fts WHERE doc_id = 'doc-conc'").use { rs ->
                        assertTrue(rs.next())
                        assertEquals(5, rs.getInt(1))
                    }
                }
            }
            val hits = store.searchFts("الفيزياء", docId = "doc-conc")
            assertEquals(5, hits.size)
        } finally {
            dbFile.delete()
            File("${dbFile.absolutePath}-wal").delete()
            File("${dbFile.absolutePath}-shm").delete()
        }
    }

    @Test
    fun backupManagerLeavesNoTempFilesAndRejectsCorruptJson() = runBlocking {
        val dir = Files.createTempDirectory("otium_bk_reg_").toFile()
        val target = File(dir, "backup.json")
        val corrupt = File(dir, "corrupt.json").apply { writeText("{ not valid json", Charsets.UTF_8) }
        try {
            val docs = listOf(
                DesktopDocument("d1", "C:/a.pdf", "ملف اختبار", totalPages = 10, lastPage = 3)
            )
            assertTrue(DesktopBackupManager.exportToFile(target, docs))
            assertTrue(target.exists())
            assertTrue("No temp files should remain after atomic export", dir.listFiles()?.none { it.name.endsWith(".tmp") } == true)
            assertNull(DesktopBackupManager.importFromFile(corrupt, emptyList()))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun beamSecurityNormalizesFingerprintsAndPreventsInvalidMatches() {
        val rawHex = "a1b2c3d4".repeat(8)
        val colonUpper = rawHex.chunked(2).joinToString(":").uppercase()
        assertEquals(rawHex, BeamSecurity.normalizeFingerprint("  $colonUpper  "))
        assertTrue(BeamSecurity.matchesFingerprint(colonUpper, rawHex))
        assertFalse(BeamSecurity.matchesFingerprint("g".repeat(64), "g".repeat(64)))
        assertFalse(BeamSecurity.matchesFingerprint(rawHex.dropLast(2), rawHex))

        val parsed = BeamSecurity.parseBeamUri("otium-beams://192.168.1.42:8765/beam?pin=654321&fp=$colonUpper")
        assertNotNull(parsed)
        assertEquals(rawHex, parsed!!.certFingerprintSha256)
        assertEquals("654321", parsed.pin)
    }
}
