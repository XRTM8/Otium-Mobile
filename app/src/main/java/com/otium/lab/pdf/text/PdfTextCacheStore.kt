package com.otium.lab.pdf.text

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.otium.lab.core.database.OtiumDbHelper

/**
 * Persistent SQLite cache for extracted per-page PDF text.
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
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_PTC_URI, uri.toString())
            put(OtiumDbHelper.COL_PTC_PAGE, pageIndex)
            put(OtiumDbHelper.COL_PTC_TEXT, text)
        }
        db.insertWithOnConflict(
            OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun clearForDocument(uri: Uri) {
        val db = dbHelper.writableDatabase
        db.delete(
            OtiumDbHelper.TABLE_PAGE_TEXT_CACHE,
            "${OtiumDbHelper.COL_PTC_URI} = ?",
            arrayOf(uri.toString())
        )
    }

    fun clearAll() {
        val db = dbHelper.writableDatabase
        db.delete(OtiumDbHelper.TABLE_PAGE_TEXT_CACHE, null, null)
    }
}
