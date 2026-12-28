package com.otium.lab.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray

class OtiumDbHelper(private val context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        const val DATABASE_NAME = "otium_core.db"
        const val DATABASE_VERSION = 11
        private const val PREF_MIGRATION_STATE = "otium_db_migration"
        private const val KEY_PREFS_MIGRATED = "legacy_prefs_migrated_v1"

        const val TABLE_DOCUMENTS = "documents"
        const val COL_DOC_URI = "uri_string"
        const val COL_DOC_TITLE = "title"
        const val COL_DOC_IS_SCANNED = "is_scanned"
        const val COL_DOC_TIMESTAMP = "timestamp"
        const val COL_DOC_LAST_PAGE = "last_page"
        const val COL_DOC_TOTAL_PAGES = "total_pages"
        const val COL_DOC_SCROLL_OFFSET = "scroll_offset"
        const val COL_DOC_FOLDER = "folder"
        const val COL_DOC_LAYOUT = "reading_layout"
        const val COL_DOC_COLOR_MODE = "color_mode"
        const val COL_DOC_CROP_MARGINS = "crop_margins"
        const val COL_DOC_HASH = "file_hash"
        const val COL_DOC_CONTRAST = "contrast_level"
        const val COL_DOC_LOCK_PAN = "lock_horizontal_pan"
        const val COL_DOC_FAVORITE = "is_favorite"
        const val COL_DOC_HORIZONTAL_RTL = "horizontal_rtl"
        const val COL_DOC_TWO_PAGE_SPREAD = "two_page_spread"

        const val TABLE_INK_STROKES = "ink_strokes"
        const val COL_INK_ID = "id"
        const val COL_INK_URI = "uri_string"
        const val COL_INK_PAGE = "page_index"
        const val COL_INK_COLOR = "color_argb"
        const val COL_INK_WIDTH = "stroke_width"
        const val COL_INK_POINTS = "points_json"
        const val COL_INK_TIMESTAMP = "timestamp"

        const val TABLE_PAGE_TEXT_CACHE = "page_text_cache"
        const val COL_PTC_URI = "uri_string"
        const val COL_PTC_PAGE = "page_index"
        const val COL_PTC_TEXT = "text_content"

        const val TABLE_PAGE_TEXT_FTS = "page_text_fts"
        const val COL_FTS_URI = "uri_string"
        const val COL_FTS_PAGE = "page_index"
        const val COL_FTS_NORM_TEXT = "norm_text"

        const val TABLE_HIGHLIGHTS = "highlights"
        const val COL_HL_ID = "id"
        const val COL_HL_URI = "uri_string"
        const val COL_HL_PAGE = "page_index"
        const val COL_HL_TEXT = "text"
        const val COL_HL_COLOR = "color_argb"
        const val COL_HL_BOUNDS = "bounds_json"
        const val COL_HL_TIMESTAMP = "timestamp"
        const val COL_HL_NOTE = "note"
        const val COL_HL_STYLE = "highlight_style"

        const val TABLE_BOOKMARKS = "bookmarks"
        const val COL_BM_ID = "id"
        const val COL_BM_URI = "uri_string"
        const val COL_BM_PAGE = "page_index"
        const val COL_BM_LABEL = "label"
        const val COL_BM_TIMESTAMP = "timestamp"

        @Volatile
        private var instance: OtiumDbHelper? = null

        fun getInstance(context: Context): OtiumDbHelper {
            val appCtx = context.applicationContext
            val current = instance
            if (current != null && current.context === appCtx) return current
            return synchronized(this) {
                val synced = instance
                if (synced != null && synced.context === appCtx) synced
                else OtiumDbHelper(appCtx).also { instance = it }
            }
        }
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DOCUMENTS (
                $COL_DOC_URI TEXT PRIMARY KEY,
                $COL_DOC_TITLE TEXT NOT NULL,
                $COL_DOC_IS_SCANNED INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_TIMESTAMP INTEGER NOT NULL,
                $COL_DOC_LAST_PAGE INTEGER NOT NULL DEFAULT 1,
                $COL_DOC_TOTAL_PAGES INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_SCROLL_OFFSET INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_FOLDER TEXT NOT NULL DEFAULT '',
                $COL_DOC_LAYOUT TEXT NOT NULL DEFAULT '',
                $COL_DOC_COLOR_MODE TEXT NOT NULL DEFAULT '',
                $COL_DOC_CROP_MARGINS INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_HASH TEXT NOT NULL DEFAULT '',
                $COL_DOC_CONTRAST REAL NOT NULL DEFAULT 1.0,
                $COL_DOC_LOCK_PAN INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_FAVORITE INTEGER NOT NULL DEFAULT 0,
                $COL_DOC_HORIZONTAL_RTL INTEGER NOT NULL DEFAULT -1,
                $COL_DOC_TWO_PAGE_SPREAD INTEGER NOT NULL DEFAULT 0
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_docs_time ON $TABLE_DOCUMENTS ($COL_DOC_TIMESTAMP DESC);")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_docs_hash ON $TABLE_DOCUMENTS ($COL_DOC_HASH);")

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HIGHLIGHTS (
                $COL_HL_ID TEXT PRIMARY KEY,
                $COL_HL_URI TEXT NOT NULL,
                $COL_HL_PAGE INTEGER NOT NULL,
                $COL_HL_TEXT TEXT NOT NULL,
                $COL_HL_COLOR INTEGER NOT NULL,
                $COL_HL_BOUNDS TEXT NOT NULL,
                $COL_HL_TIMESTAMP INTEGER NOT NULL,
                $COL_HL_NOTE TEXT NOT NULL DEFAULT '',
                $COL_HL_STYLE TEXT NOT NULL DEFAULT 'HIGHLIGHT'
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_hl_uri_page ON $TABLE_HIGHLIGHTS ($COL_HL_URI, $COL_HL_PAGE);")

        createBookmarksTable(db)
        createInkStrokesTable(db)
        createPageTextCacheTable(db)
        migrateFromPreferences(db)
    }

    private inline fun execMigrationStep(step: String, block: () -> Unit) {
        try {
            block()
        } catch (e: Exception) {
            android.util.Log.w("OtiumDbHelper", "Migration step '$step' skipped: ${e.message}")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            execMigrationStep("v2_folder") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_FOLDER TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 3) {
            execMigrationStep("v3_hl_note") {
                db.execSQL("ALTER TABLE $TABLE_HIGHLIGHTS ADD COLUMN $COL_HL_NOTE TEXT NOT NULL DEFAULT ''")
            }
            createBookmarksTable(db)
        }
        if (oldVersion < 4) {
            // Clean up any orphaned highlights or bookmarks whose parent document no longer exists
            execMigrationStep("v4_orphan_cleanup") {
                db.execSQL("DELETE FROM $TABLE_HIGHLIGHTS WHERE $COL_HL_URI NOT IN (SELECT $COL_DOC_URI FROM $TABLE_DOCUMENTS)")
                db.execSQL("DELETE FROM $TABLE_BOOKMARKS WHERE $COL_BM_URI NOT IN (SELECT $COL_DOC_URI FROM $TABLE_DOCUMENTS)")
            }
        }
        if (oldVersion < 5) {
            execMigrationStep("v5_layout") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_LAYOUT TEXT NOT NULL DEFAULT ''")
            }
            execMigrationStep("v5_color_mode") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_COLOR_MODE TEXT NOT NULL DEFAULT ''")
            }
        }
        if (oldVersion < 6) {
            execMigrationStep("v6_crop_margins") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_CROP_MARGINS INTEGER NOT NULL DEFAULT 0")
            }
            createInkStrokesTable(db)
            createPageTextCacheTable(db)
        }
        if (oldVersion < 7) {
            execMigrationStep("v7_doc_hash") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_HASH TEXT NOT NULL DEFAULT ''")
            }
            execMigrationStep("v7_idx_docs_hash") {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_docs_hash ON $TABLE_DOCUMENTS ($COL_DOC_HASH);")
            }
        }
        if (oldVersion < 8) {
            execMigrationStep("v8_contrast") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_CONTRAST REAL NOT NULL DEFAULT 1.0")
            }
            execMigrationStep("v8_lock_pan") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_LOCK_PAN INTEGER NOT NULL DEFAULT 0")
            }
        }
        if (oldVersion < 9) {
            execMigrationStep("v9_favorite") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_FAVORITE INTEGER NOT NULL DEFAULT 0")
            }
            execMigrationStep("v9_horizontal_rtl") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_HORIZONTAL_RTL INTEGER NOT NULL DEFAULT -1")
            }
            execMigrationStep("v9_two_page_spread") {
                db.execSQL("ALTER TABLE $TABLE_DOCUMENTS ADD COLUMN $COL_DOC_TWO_PAGE_SPREAD INTEGER NOT NULL DEFAULT 0")
            }
        }
        if (oldVersion < 10) {
            execMigrationStep("v10_highlight_style") {
                db.execSQL("ALTER TABLE $TABLE_HIGHLIGHTS ADD COLUMN $COL_HL_STYLE TEXT NOT NULL DEFAULT 'HIGHLIGHT'")
            }
        }
        if (oldVersion < 11) {
            execMigrationStep("v11_page_text_fts") {
                createPageTextFtsTable(db)
            }
        }
    }

    private fun createBookmarksTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_BOOKMARKS (
                $COL_BM_ID TEXT PRIMARY KEY,
                $COL_BM_URI TEXT NOT NULL,
                $COL_BM_PAGE INTEGER NOT NULL,
                $COL_BM_LABEL TEXT NOT NULL DEFAULT '',
                $COL_BM_TIMESTAMP INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_bm_uri_page ON $TABLE_BOOKMARKS ($COL_BM_URI, $COL_BM_PAGE);")
    }

    private fun createInkStrokesTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_INK_STROKES (
                $COL_INK_ID TEXT PRIMARY KEY,
                $COL_INK_URI TEXT NOT NULL,
                $COL_INK_PAGE INTEGER NOT NULL,
                $COL_INK_COLOR INTEGER NOT NULL,
                $COL_INK_WIDTH REAL NOT NULL DEFAULT 0.004,
                $COL_INK_POINTS TEXT NOT NULL,
                $COL_INK_TIMESTAMP INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_ink_uri_page ON $TABLE_INK_STROKES ($COL_INK_URI, $COL_INK_PAGE);")
    }

    private fun createPageTextCacheTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_PAGE_TEXT_CACHE (
                $COL_PTC_URI TEXT NOT NULL,
                $COL_PTC_PAGE INTEGER NOT NULL,
                $COL_PTC_TEXT TEXT NOT NULL,
                PRIMARY KEY ($COL_PTC_URI, $COL_PTC_PAGE)
            );
            """.trimIndent()
        )
        createPageTextFtsTable(db)
    }

    private fun createPageTextFtsTable(db: SQLiteDatabase) {
        try {
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS $TABLE_PAGE_TEXT_FTS USING fts5(
                    $COL_FTS_URI UNINDEXED,
                    $COL_FTS_PAGE UNINDEXED,
                    $COL_FTS_NORM_TEXT,
                    tokenize='unicode61'
                );
                """.trimIndent()
            )
        } catch (_: Exception) {
            try {
                db.execSQL(
                    """
                    CREATE VIRTUAL TABLE IF NOT EXISTS $TABLE_PAGE_TEXT_FTS USING fts4(
                        $COL_FTS_URI,
                        $COL_FTS_PAGE,
                        $COL_FTS_NORM_TEXT,
                        tokenize=unicode61
                    );
                    """.trimIndent()
                )
            } catch (e: Exception) {
                android.util.Log.w("OtiumDbHelper", "FTS table unavailable: ${e.message}")
            }
        }
    }

    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        migrateFromPreferences(db)
    }

    private fun migrateFromPreferences(db: SQLiteDatabase) {
        val statePrefs = context.getSharedPreferences(PREF_MIGRATION_STATE, Context.MODE_PRIVATE)
        if (statePrefs.getBoolean(KEY_PREFS_MIGRATED, false)) {
            return
        }
        val docPrefs = context.getSharedPreferences("otium_doc_store", Context.MODE_PRIVATE)
        val annoPrefs = context.getSharedPreferences("otium_pdf_annotations", Context.MODE_PRIVATE)
        val hasPendingDoc = docPrefs.contains("recent_docs")
        val hasPendingAnno = annoPrefs.all.isNotEmpty()
        if (!hasPendingDoc && !hasPendingAnno) {
            statePrefs.edit().putBoolean(KEY_PREFS_MIGRATED, true).apply()
            return
        }

        try {
            val jsonStr = docPrefs.getString("recent_docs", null)
            if (!jsonStr.isNullOrBlank()) {
                val arr = JSONArray(jsonStr)
                db.beginTransaction()
                var stmt: android.database.sqlite.SQLiteStatement? = null
                try {
                    stmt = db.compileStatement(
                        """
                        INSERT OR REPLACE INTO $TABLE_DOCUMENTS 
                        ($COL_DOC_URI, $COL_DOC_TITLE, $COL_DOC_IS_SCANNED, $COL_DOC_TIMESTAMP, $COL_DOC_LAST_PAGE, $COL_DOC_TOTAL_PAGES, $COL_DOC_SCROLL_OFFSET)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    )
                    for (i in 0 until arr.length()) {
                        val obj = arr.getJSONObject(i)
                        val uri = obj.optString("uri", "")
                        if (uri.isBlank()) continue
                        stmt.bindString(1, uri)
                        stmt.bindString(2, obj.optString("title", "مستند PDF"))
                        stmt.bindLong(3, if (obj.optBoolean("isScanned", false)) 1L else 0L)
                        stmt.bindLong(4, obj.optLong("timestamp", System.currentTimeMillis()))
                        stmt.bindLong(5, obj.optLong("lastPage", 1L))
                        stmt.bindLong(6, obj.optLong("totalPages", 0L))
                        stmt.bindLong(7, obj.optLong("scrollOffset", 0L))
                        stmt.executeInsert()
                    }
                    db.setTransactionSuccessful()
                    docPrefs.edit().remove("recent_docs").apply()
                } finally {
                    try { stmt?.close() } catch (e: Exception) { android.util.Log.w("OtiumDbHelper", "stmt close failed", e) }
                    db.endTransaction()
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("OtiumDbHelper", "Legacy migration failed", e)
        }

        try {
            val annoPrefs = context.getSharedPreferences("otium_pdf_annotations", Context.MODE_PRIVATE)
            val allEntries = annoPrefs.all
            if (allEntries.isNotEmpty()) {
                db.beginTransaction()
                var stmt: android.database.sqlite.SQLiteStatement? = null
                try {
                    stmt = db.compileStatement(
                        """
                        INSERT OR REPLACE INTO $TABLE_HIGHLIGHTS
                        ($COL_HL_ID, $COL_HL_URI, $COL_HL_PAGE, $COL_HL_TEXT, $COL_HL_COLOR, $COL_HL_BOUNDS, $COL_HL_TIMESTAMP, $COL_HL_NOTE)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """.trimIndent()
                    )
                    for ((uriKey, value) in allEntries) {
                        val arrStr = value as? String ?: continue
                        val arr = JSONArray(arrStr)
                        for (i in 0 until arr.length()) {
                            val obj = arr.getJSONObject(i)
                            stmt.bindString(1, obj.optString("id", java.util.UUID.randomUUID().toString()))
                            stmt.bindString(2, uriKey)
                            stmt.bindLong(3, obj.optLong("pageIndex", 0L))
                            stmt.bindString(4, obj.optString("text", ""))
                            stmt.bindLong(5, obj.optLong("colorArgb", 0L))
                            stmt.bindString(6, (obj.optJSONArray("bounds") ?: JSONArray()).toString())
                            stmt.bindLong(7, obj.optLong("timestamp", System.currentTimeMillis()))
                            stmt.bindString(8, obj.optString("note", ""))
                            stmt.executeInsert()
                        }
                    }
                    db.setTransactionSuccessful()
                    annoPrefs.edit().clear().apply()
                } finally {
                    try { stmt?.close() } catch (e: Exception) { android.util.Log.w("OtiumDbHelper", "stmt close failed", e) }
                    db.endTransaction()
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("OtiumDbHelper", "Legacy migration failed", e)
        }

        if (!docPrefs.contains("recent_docs") && annoPrefs.all.isEmpty()) {
            statePrefs.edit().putBoolean(KEY_PREFS_MIGRATED, true).apply()
        }
    }
}
