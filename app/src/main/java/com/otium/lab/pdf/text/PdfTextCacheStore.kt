package com.otium.lab.pdf.text

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.shared.core.SharedArabicSearchMatcher

data class FtsPageHit(
    val uriString: String,
    val pageIndex: Int
)

/**
 * Persistent SQLite cache + FTS index for extracted per-page PDF text.
 * Eliminates repeated PDFBox extraction across searches and sessions.
 */
class PdfTextCacheStore(context: Context) {

    private val dbHelper = OtiumDbHelper.getInstance(context)

    fun getAllPagesForDocument(uri: Uri): Map<Int, String> {
        val map = mutableMapOf<Int, String>()
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
            arrayOf(OtiumDbHelper.COL_PTC_PAGE, OtiumDbHelper.COL_PTC_TEXT),
            "${OtiumDbHelper.COL_PTC_URI} = ?",
            arrayOf(uri.toString()),
            null,
            null,
            null
        )
        cursor.use { c ->
            while (c.moveToNext()) {
                map[c.getInt(0)] = c.getString(1)
            }
        }
        return map
    }

    fun getPageText(uri: Uri, pageIndex: Int): String? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
            arrayOf(OtiumDbHelper.COL_PTC_TEXT),
            "${OtiumDbHelper.COL_PTC_URI} = ? AND ${OtiumDbHelper.COL_PTC_PAGE} = ?",
            arrayOf(uri.toString(), pageIndex.toString()),
            null,
            null,
            null
        )
        return cursor.use { if (it.moveToFirst()) it.getString(0) else null }
    }

    fun putPageText(uri: Uri, pageIndex: Int, text: String) {
        val db = dbHelper.writableDatabase
        val uriStr = uri.toString()
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put(OtiumDbHelper.COL_PTC_URI, uriStr)
                put(OtiumDbHelper.COL_PTC_PAGE, pageIndex)
                put(OtiumDbHelper.COL_PTC_TEXT, text)
            }
            db.insertWithOnConflict(
                OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
            runCatching {
                val normText = SharedArabicSearchMatcher.normalizeArabicText(text)
                db.execSQL(
                    "DELETE FROM ${OtiumDbHelper.TABLE_PAGE_TEXT_FTS} WHERE ${OtiumDbHelper.COL_FTS_URI} = ? AND CAST(${OtiumDbHelper.COL_FTS_PAGE} AS INTEGER) = ?",
                    arrayOf<Any>(uriStr, pageIndex)
                )
                val ftsValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_FTS_URI, uriStr)
                    put(OtiumDbHelper.COL_FTS_PAGE, pageIndex)
                    put(OtiumDbHelper.COL_FTS_NORM_TEXT, normText)
                }
                db.insert(OtiumDbHelper.TABLE_PAGE_TEXT_FTS, null, ftsValues)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun searchFts(query: String, uri: Uri? = null, limit: Int = 200): List<FtsPageHit> {
        val normQuery = SharedArabicSearchMatcher.normalizeArabicText(query).trim()
        if (normQuery.isEmpty()) return emptyList()
        val rawTerms = normQuery.split(Regex("\\s+"))
            .map { it.replace(Regex("""["'*^():\-+\\{}\[\]./]"""), " ").trim() }
            .flatMap { it.split(Regex("\\s+")) }
            .filter { it.isNotEmpty() }
        if (rawTerms.isEmpty()) return emptyList()
        val ftsTerms = rawTerms.filter { it.uppercase() !in setOf("AND", "OR", "NOT", "NEAR") }
        val matchExpr = ftsTerms.joinToString(" ") { "\"$it\"*" }
        val safeLimit = limit.coerceIn(1, 500)

        return if (matchExpr.isEmpty()) {
            emptyList()
        } else {
            runCatching {
                val db = dbHelper.readableDatabase
                val sql = if (uri != null) {
                    """
                    SELECT ${OtiumDbHelper.COL_FTS_URI}, ${OtiumDbHelper.COL_FTS_PAGE}
                    FROM ${OtiumDbHelper.TABLE_PAGE_TEXT_FTS}
                    WHERE ${OtiumDbHelper.TABLE_PAGE_TEXT_FTS} MATCH ? AND ${OtiumDbHelper.COL_FTS_URI} = ?
                    LIMIT $safeLimit
                    """.trimIndent()
                } else {
                    """
                    SELECT ${OtiumDbHelper.COL_FTS_URI}, ${OtiumDbHelper.COL_FTS_PAGE}
                    FROM ${OtiumDbHelper.TABLE_PAGE_TEXT_FTS}
                    WHERE ${OtiumDbHelper.TABLE_PAGE_TEXT_FTS} MATCH ?
                    LIMIT $safeLimit
                    """.trimIndent()
                }
                val args = if (uri != null) {
                    arrayOf(matchExpr, uri.toString())
                } else {
                    arrayOf(matchExpr)
                }
                val hits = mutableListOf<FtsPageHit>()
                db.rawQuery(sql, args).use { c ->
                    while (c.moveToNext()) {
                        hits.add(FtsPageHit(c.getString(0), c.getInt(1)))
                    }
                }
                hits
            }.getOrElse {
                // Safe normalized fallback for legacy SQLite builds without FTS5/unicode61
                val db = dbHelper.readableDatabase
                val selection = if (uri != null) "${OtiumDbHelper.COL_PTC_URI} = ?" else null
                val selArgs = if (uri != null) arrayOf(uri.toString()) else null
                val hits = mutableListOf<FtsPageHit>()
                db.query(
                    OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
                    arrayOf(OtiumDbHelper.COL_PTC_URI, OtiumDbHelper.COL_PTC_PAGE, OtiumDbHelper.COL_PTC_TEXT),
                    selection,
                    selArgs,
                    null,
                    null,
                    null
                ).use { c ->
                    while (c.moveToNext() && hits.size < safeLimit) {
                        val norm = SharedArabicSearchMatcher.normalizeArabicText(c.getString(2))
                        if (rawTerms.all { norm.contains(it) }) {
                            hits.add(FtsPageHit(c.getString(0), c.getInt(1)))
                        }
                    }
                }
                hits
            }
        }
    }

    fun clearForDocument(uri: Uri) {
        val db = dbHelper.writableDatabase
        db.delete(
            OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
            "${OtiumDbHelper.COL_PTC_URI} = ?",
            arrayOf(uri.toString())
        )
        runCatching {
            db.delete(
                OtiumDbHelper.TABLE_PAGE_TEXT_FTS,
                "${OtiumDbHelper.COL_FTS_URI} = ?",
                arrayOf(uri.toString())
            )
        }
    }

    fun clearAll() {
        val db = dbHelper.writableDatabase
        db.delete(OtiumDbHelper.TABLE_PAGE_TEXT_CACHE, null, null)
        runCatching {
            db.delete(OtiumDbHelper.TABLE_PAGE_TEXT_FTS, null, null)
        }
    }
}
