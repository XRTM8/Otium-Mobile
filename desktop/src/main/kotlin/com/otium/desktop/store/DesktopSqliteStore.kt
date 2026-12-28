package com.otium.desktop.store

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopPageNote
import com.otium.shared.core.SharedArabicSearchMatcher
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

data class DesktopFtsHit(
    val docId: String,
    val pageNumber: Int,
    val snippet: String
)

/**
 * WAL-mode SQLite + FTS5 store for Otium Desktop.
 * Replaces O(N) full-library JSON rewrites with transactional per-document persistence
 * and instant normalized Arabic full-text search across the entire library.
 */
class DesktopSqliteStore(private val dbFile: File) {

    private val dbLock = Any()

    init {
        dbFile.parentFile?.mkdirs()
        withConnection { conn ->
            conn.createStatement().use { st ->
                st.execute("PRAGMA journal_mode=WAL;")
                st.execute("PRAGMA foreign_keys=ON;")
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS documents (
                        id TEXT PRIMARY KEY,
                        file_path TEXT NOT NULL,
                        title TEXT NOT NULL,
                        total_pages INTEGER NOT NULL DEFAULT 0,
                        last_page INTEGER NOT NULL DEFAULT 1,
                        last_opened_ms INTEGER NOT NULL DEFAULT 0,
                        folder TEXT NOT NULL DEFAULT '',
                        is_favorite INTEGER NOT NULL DEFAULT 0,
                        is_rtl_reading INTEGER NOT NULL DEFAULT 0
                    );
                    """.trimIndent()
                )
                ensureColumn(conn, "documents", "folder", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(conn, "documents", "is_favorite", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(conn, "documents", "is_rtl_reading", "INTEGER NOT NULL DEFAULT 0")
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS bookmarks (
                        doc_id TEXT NOT NULL,
                        page INTEGER NOT NULL,
                        PRIMARY KEY (doc_id, page),
                        FOREIGN KEY (doc_id) REFERENCES documents(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS notes (
                        id TEXT PRIMARY KEY,
                        doc_id TEXT NOT NULL,
                        page INTEGER NOT NULL,
                        text TEXT NOT NULL,
                        FOREIGN KEY (doc_id) REFERENCES documents(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS highlights (
                        id TEXT PRIMARY KEY,
                        doc_id TEXT NOT NULL,
                        page INTEGER NOT NULL,
                        x_frac REAL NOT NULL,
                        y_frac REAL NOT NULL,
                        w_frac REAL NOT NULL,
                        h_frac REAL NOT NULL,
                        color_hex TEXT NOT NULL,
                        snippet TEXT NOT NULL,
                        FOREIGN KEY (doc_id) REFERENCES documents(id) ON DELETE CASCADE
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS metadata (
                        key TEXT PRIMARY KEY,
                        value TEXT NOT NULL
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE TABLE IF NOT EXISTS sync_tombstones (
                        entity_type TEXT NOT NULL,
                        entity_id TEXT NOT NULL,
                        deleted_at_ms INTEGER NOT NULL,
                        PRIMARY KEY (entity_type, entity_id)
                    );
                    """.trimIndent()
                )
                st.execute(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS page_text_fts USING fts5(
                        doc_id UNINDEXED,
                        page UNINDEXED,
                        norm_text,
                        raw_text UNINDEXED
                    );
                    """.trimIndent()
                )
            }
        }
    }

    private fun ensureColumn(conn: Connection, table: String, column: String, definition: String) {
        val exists = conn.createStatement().use { st ->
            st.executeQuery("PRAGMA table_info($table);").use { rs ->
                var found = false
                while (rs.next()) {
                    if (column.equals(rs.getString("name"), ignoreCase = true)) {
                        found = true
                        break
                    }
                }
                found
            }
        }
        if (!exists) {
            conn.createStatement().use { st ->
                st.execute("ALTER TABLE $table ADD COLUMN $column $definition;")
            }
        }
    }

    private fun <T> withConnection(block: (Connection) -> T): T = synchronized(dbLock) {
        val url = "jdbc:sqlite:${dbFile.absolutePath}"
        DriverManager.getConnection(url).use { conn ->
            conn.createStatement().use { st ->
                st.execute("PRAGMA busy_timeout=5000;")
                st.execute("PRAGMA foreign_keys=ON;")
            }
            block(conn)
        }
    }

    fun loadAllDocuments(): List<DesktopDocument> = withConnection { conn ->
        val docs = LinkedHashMap<String, DesktopDocument>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT id, file_path, title, total_pages, last_page, last_opened_ms, folder, is_favorite, is_rtl_reading FROM documents ORDER BY last_opened_ms DESC").use { rs ->
                while (rs.next()) {
                    val id = rs.getString(1)
                    docs[id] = DesktopDocument(
                        id = id,
                        filePath = rs.getString(2),
                        title = rs.getString(3),
                        totalPages = rs.getInt(4),
                        lastPage = rs.getInt(5),
                        lastOpenedEpochMs = rs.getLong(6),
                        folder = rs.getString(7) ?: "",
                        isFavorite = rs.getInt(8) != 0,
                        isRtlReading = rs.getInt(9) != 0
                    )
                }
            }
        }
        val bookmarksByDoc = HashMap<String, MutableList<Int>>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT doc_id, page FROM bookmarks ORDER BY page ASC").use { rs ->
                while (rs.next()) {
                    bookmarksByDoc.getOrPut(rs.getString(1)) { mutableListOf() }.add(rs.getInt(2))
                }
            }
        }
        val notesByDoc = HashMap<String, MutableList<DesktopPageNote>>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT id, doc_id, page, text FROM notes").use { rs ->
                while (rs.next()) {
                    notesByDoc.getOrPut(rs.getString(2)) { mutableListOf() }
                        .add(DesktopPageNote(rs.getString(1), rs.getInt(3), rs.getString(4) ?: ""))
                }
            }
        }
        val highlightsByDoc = HashMap<String, MutableList<DesktopHighlight>>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT id, doc_id, page, x_frac, y_frac, w_frac, h_frac, color_hex, snippet FROM highlights").use { rs ->
                while (rs.next()) {
                    highlightsByDoc.getOrPut(rs.getString(2)) { mutableListOf() }.add(
                        DesktopHighlight(
                            id = rs.getString(1),
                            page = rs.getInt(3),
                            xFraction = rs.getFloat(4),
                            yFraction = rs.getFloat(5),
                            wFraction = rs.getFloat(6),
                            hFraction = rs.getFloat(7),
                            colorHex = rs.getString(8) ?: "#FFD54F",
                            textSnippet = rs.getString(9) ?: ""
                        )
                    )
                }
            }
        }
        docs.values.map { doc ->
            doc.copy(
                bookmarks = bookmarksByDoc[doc.id] ?: emptyList(),
                notes = notesByDoc[doc.id] ?: emptyList(),
                highlights = highlightsByDoc[doc.id] ?: emptyList()
            )
        }
    }

    fun replaceAllDocuments(documents: List<DesktopDocument>) = withConnection { conn ->
        conn.autoCommit = false
        try {
            val keepIds = documents.map { it.id }.toSet()
            val existingIds = mutableListOf<String>()
            conn.createStatement().use { st ->
                st.executeQuery("SELECT id FROM documents").use { rs ->
                    while (rs.next()) existingIds.add(rs.getString(1))
                }
            }
            conn.prepareStatement("DELETE FROM documents WHERE id = ?").use { del ->
                conn.prepareStatement("DELETE FROM page_text_fts WHERE doc_id = ?").use { delFts ->
                    for (id in existingIds) {
                        if (id !in keepIds) {
                            del.setString(1, id)
                            del.executeUpdate()
                            delFts.setString(1, id)
                            delFts.executeUpdate()
                        }
                    }
                }
            }
            conn.prepareStatement(
                """
                INSERT INTO documents (id, file_path, title, total_pages, last_page, last_opened_ms, folder, is_favorite, is_rtl_reading)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    file_path = excluded.file_path,
                    title = excluded.title,
                    total_pages = excluded.total_pages,
                    last_page = excluded.last_page,
                    last_opened_ms = excluded.last_opened_ms,
                    folder = excluded.folder,
                    is_favorite = excluded.is_favorite,
                    is_rtl_reading = excluded.is_rtl_reading
                """.trimIndent()
            ).use { psDoc ->
                conn.prepareStatement("DELETE FROM bookmarks WHERE doc_id = ?").use { delBm ->
                    conn.prepareStatement("INSERT OR IGNORE INTO bookmarks (doc_id, page) VALUES (?, ?)").use { insBm ->
                        conn.prepareStatement("DELETE FROM notes WHERE doc_id = ?").use { delNote ->
                            conn.prepareStatement("INSERT INTO notes (id, doc_id, page, text) VALUES (?, ?, ?, ?)").use { insNote ->
                                conn.prepareStatement("DELETE FROM highlights WHERE doc_id = ?").use { delHl ->
                                    conn.prepareStatement("INSERT INTO highlights (id, doc_id, page, x_frac, y_frac, w_frac, h_frac, color_hex, snippet) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)").use { insHl ->
                                        for (doc in documents) {
                                            psDoc.setString(1, doc.id)
                                            psDoc.setString(2, doc.filePath)
                                            psDoc.setString(3, doc.title)
                                            psDoc.setInt(4, doc.totalPages)
                                            psDoc.setInt(5, doc.lastPage)
                                            psDoc.setLong(6, doc.lastOpenedEpochMs)
                                            psDoc.setString(7, doc.folder)
                                            psDoc.setInt(8, if (doc.isFavorite) 1 else 0)
                                            psDoc.setInt(9, if (doc.isRtlReading) 1 else 0)
                                            psDoc.executeUpdate()

                                            delBm.setString(1, doc.id); delBm.executeUpdate()
                                            for (bm in doc.bookmarks.distinct()) {
                                                insBm.setString(1, doc.id); insBm.setInt(2, bm); insBm.executeUpdate()
                                            }

                                            delNote.setString(1, doc.id); delNote.executeUpdate()
                                            for (n in doc.notes) {
                                                insNote.setString(1, n.id); insNote.setString(2, doc.id)
                                                insNote.setInt(3, n.page); insNote.setString(4, n.text)
                                                insNote.executeUpdate()
                                            }

                                            delHl.setString(1, doc.id); delHl.executeUpdate()
                                            for (hl in doc.highlights) {
                                                insHl.setString(1, hl.id); insHl.setString(2, doc.id)
                                                insHl.setInt(3, hl.page); insHl.setFloat(4, hl.xFraction)
                                                insHl.setFloat(5, hl.yFraction); insHl.setFloat(6, hl.wFraction)
                                                insHl.setFloat(7, hl.hFraction); insHl.setString(8, hl.colorHex)
                                                insHl.setString(9, hl.textSnippet); insHl.executeUpdate()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            conn.commit()
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        }
    }

    fun upsertDocument(doc: DesktopDocument) = withConnection { conn ->
        conn.autoCommit = false
        try {
            conn.prepareStatement(
                """
                INSERT INTO documents (id, file_path, title, total_pages, last_page, last_opened_ms, folder, is_favorite, is_rtl_reading)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    file_path = excluded.file_path,
                    title = excluded.title,
                    total_pages = excluded.total_pages,
                    last_page = excluded.last_page,
                    last_opened_ms = excluded.last_opened_ms,
                    folder = excluded.folder,
                    is_favorite = excluded.is_favorite,
                    is_rtl_reading = excluded.is_rtl_reading
                """.trimIndent()
            ).use { psDoc ->
                psDoc.setString(1, doc.id)
                psDoc.setString(2, doc.filePath)
                psDoc.setString(3, doc.title)
                psDoc.setInt(4, doc.totalPages)
                psDoc.setInt(5, doc.lastPage)
                psDoc.setLong(6, doc.lastOpenedEpochMs)
                psDoc.setString(7, doc.folder)
                psDoc.setInt(8, if (doc.isFavorite) 1 else 0)
                psDoc.setInt(9, if (doc.isRtlReading) 1 else 0)
                psDoc.executeUpdate()
            }
            conn.prepareStatement("DELETE FROM bookmarks WHERE doc_id = ?").use { del ->
                del.setString(1, doc.id)
                del.executeUpdate()
            }
            conn.prepareStatement("INSERT OR IGNORE INTO bookmarks (doc_id, page) VALUES (?, ?)").use { ins ->
                for (bm in doc.bookmarks.distinct()) {
                    ins.setString(1, doc.id)
                    ins.setInt(2, bm)
                    ins.executeUpdate()
                }
            }
            conn.prepareStatement("DELETE FROM notes WHERE doc_id = ?").use { del ->
                del.setString(1, doc.id)
                del.executeUpdate()
            }
            conn.prepareStatement("INSERT INTO notes (id, doc_id, page, text) VALUES (?, ?, ?, ?)").use { ins ->
                for (n in doc.notes) {
                    ins.setString(1, n.id)
                    ins.setString(2, doc.id)
                    ins.setInt(3, n.page)
                    ins.setString(4, n.text)
                    ins.executeUpdate()
                }
            }
            conn.prepareStatement("DELETE FROM highlights WHERE doc_id = ?").use { del ->
                del.setString(1, doc.id)
                del.executeUpdate()
            }
            conn.prepareStatement("INSERT INTO highlights (id, doc_id, page, x_frac, y_frac, w_frac, h_frac, color_hex, snippet) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)").use { ins ->
                for (hl in doc.highlights) {
                    ins.setString(1, hl.id)
                    ins.setString(2, doc.id)
                    ins.setInt(3, hl.page)
                    ins.setFloat(4, hl.xFraction)
                    ins.setFloat(5, hl.yFraction)
                    ins.setFloat(6, hl.wFraction)
                    ins.setFloat(7, hl.hFraction)
                    ins.setString(8, hl.colorHex)
                    ins.setString(9, hl.textSnippet)
                    ins.executeUpdate()
                }
            }
            conn.commit()
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        }
    }

    fun updateLastPage(docId: String, lastPage: Int, lastOpenedEpochMs: Long = System.currentTimeMillis()) = withConnection { conn ->
        conn.prepareStatement("UPDATE documents SET last_page = ?, last_opened_ms = ? WHERE id = ?").use { ps ->
            ps.setInt(1, lastPage)
            ps.setLong(2, lastOpenedEpochMs)
            ps.setString(3, docId)
            ps.executeUpdate()
        }
    }

    fun deleteDocument(docId: String) = withConnection { conn ->
        conn.autoCommit = false
        try {
            conn.prepareStatement("DELETE FROM documents WHERE id = ?").use { ps ->
                ps.setString(1, docId)
                ps.executeUpdate()
            }
            conn.prepareStatement("DELETE FROM page_text_fts WHERE doc_id = ?").use { ps ->
                ps.setString(1, docId)
                ps.executeUpdate()
            }
            conn.commit()
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        }
    }

    fun hasIndexedPages(docId: String): Boolean = withConnection { conn ->
        conn.prepareStatement("SELECT 1 FROM page_text_fts WHERE doc_id = ? LIMIT 1").use { ps ->
            ps.setString(1, docId)
            ps.executeQuery().use { rs -> rs.next() }
        }
    }

    fun indexPageText(docId: String, pageNumber: Int, rawText: String) = withConnection { conn ->
        val normText = SharedArabicSearchMatcher.normalizeArabicText(rawText)
        conn.autoCommit = false
        try {
            conn.prepareStatement("DELETE FROM page_text_fts WHERE doc_id = ? AND page = ?").use { del ->
                del.setString(1, docId)
                del.setInt(2, pageNumber)
                del.executeUpdate()
            }
            conn.prepareStatement("INSERT INTO page_text_fts (doc_id, page, norm_text, raw_text) VALUES (?, ?, ?, ?)").use { ins ->
                ins.setString(1, docId)
                ins.setInt(2, pageNumber)
                ins.setString(3, normText)
                ins.setString(4, rawText)
                ins.executeUpdate()
            }
            conn.commit()
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        }
    }

    fun isLegacyJsonMigrated(): Boolean = withConnection { conn ->
        conn.prepareStatement("SELECT value FROM metadata WHERE key = 'legacy_json_migrated'").use { ps ->
            ps.executeQuery().use { rs -> rs.next() && rs.getString(1) == "1" }
        }
    }

    fun markLegacyJsonMigrated() = withConnection { conn ->
        conn.prepareStatement("INSERT OR REPLACE INTO metadata (key, value) VALUES ('legacy_json_migrated', '1')").use { ps ->
            ps.executeUpdate()
        }
    }

    fun recordTombstone(entityType: String, entityId: String, deletedAtEpochMs: Long = System.currentTimeMillis()) =
        withConnection { conn ->
            conn.prepareStatement(
                "INSERT OR REPLACE INTO sync_tombstones (entity_type, entity_id, deleted_at_ms) VALUES (?, ?, ?)"
            ).use { ps ->
                ps.setString(1, entityType)
                ps.setString(2, entityId)
                ps.setLong(3, deletedAtEpochMs)
                ps.executeUpdate()
            }
        }

    fun getTombstonesSince(sinceEpochMs: Long = 0L): List<com.otium.shared.core.SyncTombstone> =
        withConnection { conn ->
            conn.prepareStatement(
                "SELECT entity_type, entity_id, deleted_at_ms FROM sync_tombstones WHERE deleted_at_ms >= ?"
            ).use { ps ->
                ps.setLong(1, sinceEpochMs)
                val out = mutableListOf<com.otium.shared.core.SyncTombstone>()
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        out.add(
                            com.otium.shared.core.SyncTombstone(
                                entityType = rs.getString(1),
                                entityId = rs.getString(2),
                                deletedAtEpochMs = rs.getLong(3)
                            )
                        )
                    }
                }
                out
            }
        }

    fun searchFts(query: String, docId: String? = null, limit: Int = 100): List<DesktopFtsHit> {
        val normQuery = SharedArabicSearchMatcher.normalizeArabicText(query).trim()
        if (normQuery.isEmpty()) return emptyList()
        val expr = normQuery.split(Regex("\\s+"))
            .map { it.replace(Regex("""["*^():\-\\]"""), " ").trim() }
            .flatMap { it.split(Regex("\\s+")) }
            .filter { it.isNotEmpty() && it.uppercase() !in setOf("AND", "OR", "NOT", "NEAR") }
            .joinToString(" ") { "\"$it\"*" }
        if (expr.isEmpty()) return emptyList()

        val safeLimit = limit.coerceIn(1, 500)
        return withConnection { conn ->
            val sql = if (docId != null) {
                "SELECT doc_id, page, raw_text FROM page_text_fts WHERE page_text_fts MATCH ? AND doc_id = ? LIMIT ?"
            } else {
                "SELECT doc_id, page, raw_text FROM page_text_fts WHERE page_text_fts MATCH ? LIMIT ?"
            }
            conn.prepareStatement(sql).use { ps ->
                ps.setString(1, expr)
                if (docId != null) {
                    ps.setString(2, docId)
                    ps.setInt(3, safeLimit)
                } else {
                    ps.setInt(2, safeLimit)
                }
                val hits = mutableListOf<DesktopFtsHit>()
                ps.executeQuery().use { rs ->
                    while (rs.next()) {
                        val raw = (rs.getString(3) ?: "").replace(Regex("\\s+"), " ").trim()
                        hits.add(DesktopFtsHit(rs.getString(1), rs.getInt(2), raw.take(120)))
                    }
                }
                hits
            }
        }
    }
}
