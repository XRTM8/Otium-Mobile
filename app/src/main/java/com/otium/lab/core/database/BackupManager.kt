package com.otium.lab.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

object BackupManager {

    private const val BACKUP_VERSION = 1

    data class BackupSummary(
        val version: Int,
        val exportedAt: Long,
        val docsCount: Int,
        val highlightsCount: Int,
        val bookmarksCount: Int,
        val strokesCount: Int
    )

    fun inspectJson(jsonStr: String): BackupSummary {
        val root = JSONObject(jsonStr)
        val version = root.optInt("version", 0)
        require(version >= 1) { "Unsupported backup format" }
        return BackupSummary(
            version = version,
            exportedAt = root.optLong("exportedAt", 0L),
            docsCount = root.optJSONArray("documents")?.length() ?: 0,
            highlightsCount = root.optJSONArray("highlights")?.length() ?: 0,
            bookmarksCount = root.optJSONArray("bookmarks")?.length() ?: 0,
            strokesCount = root.optJSONArray("ink_strokes")?.length() ?: 0
        )
    }

    fun inspectUri(context: Context, uri: Uri): Result<BackupSummary> = runCatching {
        val json = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Cannot read backup file")
        inspectJson(json)
    }

    fun exportToJson(dbHelper: OtiumDbHelper): String {
        val db = dbHelper.readableDatabase
        val root = JSONObject()
        root.put("version", BACKUP_VERSION)
        root.put("exportedAt", System.currentTimeMillis())

        val docs = JSONArray()
        db.query(OtiumDbHelper.TABLE_DOCUMENTS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val obj = JSONObject()
                for (i in 0 until c.columnCount) {
                    val col = c.getColumnName(i)
                    when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> obj.put(col, c.getLong(i))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> obj.put(col, c.getDouble(i))
                        android.database.Cursor.FIELD_TYPE_STRING -> obj.put(col, c.getString(i))
                    }
                }
                docs.put(obj)
            }
        }
        root.put("documents", docs)

        val highlights = JSONArray()
        db.query(OtiumDbHelper.TABLE_HIGHLIGHTS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val obj = JSONObject()
                for (i in 0 until c.columnCount) {
                    val col = c.getColumnName(i)
                    when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> obj.put(col, c.getLong(i))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> obj.put(col, c.getDouble(i))
                        android.database.Cursor.FIELD_TYPE_STRING -> obj.put(col, c.getString(i))
                    }
                }
                highlights.put(obj)
            }
        }
        root.put("highlights", highlights)

        val bookmarks = JSONArray()
        db.query(OtiumDbHelper.TABLE_BOOKMARKS, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val obj = JSONObject()
                for (i in 0 until c.columnCount) {
                    val col = c.getColumnName(i)
                    when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> obj.put(col, c.getLong(i))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> obj.put(col, c.getDouble(i))
                        android.database.Cursor.FIELD_TYPE_STRING -> obj.put(col, c.getString(i))
                    }
                }
                bookmarks.put(obj)
            }
        }
        root.put("bookmarks", bookmarks)

        val strokes = JSONArray()
        db.query(OtiumDbHelper.TABLE_INK_STROKES, null, null, null, null, null, null).use { c ->
            while (c.moveToNext()) {
                val obj = JSONObject()
                for (i in 0 until c.columnCount) {
                    val col = c.getColumnName(i)
                    when (c.getType(i)) {
                        android.database.Cursor.FIELD_TYPE_INTEGER -> obj.put(col, c.getLong(i))
                        android.database.Cursor.FIELD_TYPE_FLOAT -> obj.put(col, c.getDouble(i))
                        android.database.Cursor.FIELD_TYPE_STRING -> obj.put(col, c.getString(i))
                    }
                }
                strokes.put(obj)
            }
        }
        root.put("ink_strokes", strokes)

        return root.toString()
    }

    fun importFromJson(dbHelper: OtiumDbHelper, jsonStr: String): Int {
        val root = JSONObject(jsonStr)
        val docs = root.optJSONArray("documents") ?: JSONArray()
        val highlights = root.optJSONArray("highlights") ?: JSONArray()
        val bookmarks = root.optJSONArray("bookmarks") ?: JSONArray()
        val strokes = root.optJSONArray("ink_strokes") ?: JSONArray()

        val db = dbHelper.writableDatabase
        var restoredDocs = 0
        db.beginTransaction()
        try {
            for (i in 0 until docs.length()) {
                val obj = docs.optJSONObject(i) ?: continue
                val uri = obj.optString(OtiumDbHelper.COL_DOC_URI)
                if (uri.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_DOC_URI, uri)
                    put(OtiumDbHelper.COL_DOC_TITLE, obj.optString(OtiumDbHelper.COL_DOC_TITLE, "Document"))
                    put(OtiumDbHelper.COL_DOC_IS_SCANNED, obj.optInt(OtiumDbHelper.COL_DOC_IS_SCANNED, 0))
                    put(OtiumDbHelper.COL_DOC_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_DOC_TIMESTAMP, System.currentTimeMillis()))
                    put(OtiumDbHelper.COL_DOC_LAST_PAGE, obj.optInt(OtiumDbHelper.COL_DOC_LAST_PAGE, 1))
                    put(OtiumDbHelper.COL_DOC_TOTAL_PAGES, obj.optInt(OtiumDbHelper.COL_DOC_TOTAL_PAGES, 0))
                    put(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, obj.optInt(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, 0))
                    put(OtiumDbHelper.COL_DOC_FOLDER, obj.optString(OtiumDbHelper.COL_DOC_FOLDER, ""))
                    put(OtiumDbHelper.COL_DOC_LAYOUT, obj.optString(OtiumDbHelper.COL_DOC_LAYOUT, ""))
                    put(OtiumDbHelper.COL_DOC_COLOR_MODE, obj.optString(OtiumDbHelper.COL_DOC_COLOR_MODE, ""))
                    put(OtiumDbHelper.COL_DOC_CROP_MARGINS, obj.optInt(OtiumDbHelper.COL_DOC_CROP_MARGINS, 0))
                    put(OtiumDbHelper.COL_DOC_HASH, obj.optString(OtiumDbHelper.COL_DOC_HASH, ""))
                    put(OtiumDbHelper.COL_DOC_CONTRAST, obj.optDouble(OtiumDbHelper.COL_DOC_CONTRAST, 1.0))
                    put(OtiumDbHelper.COL_DOC_LOCK_PAN, obj.optInt(OtiumDbHelper.COL_DOC_LOCK_PAN, 0))
                    put(OtiumDbHelper.COL_DOC_FAVORITE, obj.optInt(OtiumDbHelper.COL_DOC_FAVORITE, 0))
                    put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, obj.optInt(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, -1))
                    put(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, obj.optInt(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, 0))
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_DOCUMENTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
                restoredDocs++
            }

            for (i in 0 until highlights.length()) {
                val obj = highlights.optJSONObject(i) ?: continue
                val id = obj.optString(OtiumDbHelper.COL_HL_ID)
                if (id.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_HL_ID, id)
                    put(OtiumDbHelper.COL_HL_URI, obj.optString(OtiumDbHelper.COL_HL_URI))
                    put(OtiumDbHelper.COL_HL_PAGE, obj.optInt(OtiumDbHelper.COL_HL_PAGE, 0))
                    put(OtiumDbHelper.COL_HL_TEXT, obj.optString(OtiumDbHelper.COL_HL_TEXT, ""))
                    put(OtiumDbHelper.COL_HL_COLOR, obj.optLong(OtiumDbHelper.COL_HL_COLOR, 0xFFFACC15L))
                    put(OtiumDbHelper.COL_HL_BOUNDS, obj.optString(OtiumDbHelper.COL_HL_BOUNDS, "[]"))
                    put(OtiumDbHelper.COL_HL_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_HL_TIMESTAMP, System.currentTimeMillis()))
                    put(OtiumDbHelper.COL_HL_NOTE, obj.optString(OtiumDbHelper.COL_HL_NOTE, ""))
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_HIGHLIGHTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (i in 0 until bookmarks.length()) {
                val obj = bookmarks.optJSONObject(i) ?: continue
                val id = obj.optString(OtiumDbHelper.COL_BM_ID)
                if (id.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_BM_ID, id)
                    put(OtiumDbHelper.COL_BM_URI, obj.optString(OtiumDbHelper.COL_BM_URI))
                    put(OtiumDbHelper.COL_BM_PAGE, obj.optInt(OtiumDbHelper.COL_BM_PAGE, 0))
                    put(OtiumDbHelper.COL_BM_LABEL, obj.optString(OtiumDbHelper.COL_BM_LABEL, ""))
                    put(OtiumDbHelper.COL_BM_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_BM_TIMESTAMP, System.currentTimeMillis()))
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_BOOKMARKS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (i in 0 until strokes.length()) {
                val obj = strokes.optJSONObject(i) ?: continue
                val id = obj.optString(OtiumDbHelper.COL_INK_ID)
                if (id.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_INK_ID, id)
                    put(OtiumDbHelper.COL_INK_URI, obj.optString(OtiumDbHelper.COL_INK_URI))
                    put(OtiumDbHelper.COL_INK_PAGE, obj.optInt(OtiumDbHelper.COL_INK_PAGE, 0))
                    put(OtiumDbHelper.COL_INK_COLOR, obj.optLong(OtiumDbHelper.COL_INK_COLOR, 0xFFEF4444L))
                    put(OtiumDbHelper.COL_INK_WIDTH, obj.optDouble(OtiumDbHelper.COL_INK_WIDTH, 0.004))
                    put(OtiumDbHelper.COL_INK_POINTS, obj.optString(OtiumDbHelper.COL_INK_POINTS, "[]"))
                    put(OtiumDbHelper.COL_INK_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_INK_TIMESTAMP, System.currentTimeMillis()))
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_INK_STROKES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return restoredDocs
    }

    fun exportToUri(context: Context, uri: Uri): Boolean = runCatching {
        val json = exportToJson(OtiumDbHelper.getInstance(context))
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(json.toByteArray(Charsets.UTF_8))
        } ?: return false
        true
    }.getOrDefault(false)

    fun importFromUri(context: Context, uri: Uri): Result<Int> = runCatching {
        val json = context.contentResolver.openInputStream(uri)?.use { input ->
            input.bufferedReader(Charsets.UTF_8).readText()
        } ?: error("Cannot read backup file")
        importFromJson(OtiumDbHelper.getInstance(context), json)
    }
}
