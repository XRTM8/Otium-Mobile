package com.otium.lab.pdf.store

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.pdf.model.PdfInkStroke

/**
 * Persists freehand ink / signature strokes per document and page in SQLite.
 */
class InkAnnotationStore(context: Context) {

    private val dbHelper = OtiumDbHelper.getInstance(context)

    fun getAllStrokes(uri: Uri): List<PdfInkStroke> {
        val list = mutableListOf<PdfInkStroke>()
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            OtiumDbHelper.TABLE_INK_STROKES,
            null,
            "${OtiumDbHelper.COL_INK_URI} = ?",
            arrayOf(uri.toString()),
            null,
            null,
            "${OtiumDbHelper.COL_INK_TIMESTAMP} ASC"
        )
        cursor.use { c ->
            val idIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_ID)
            val pageIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_PAGE)
            val colorIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_COLOR)
            val widthIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_WIDTH)
            val pointsIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_POINTS)
            val timeIdx = c.getColumnIndexOrThrow(OtiumDbHelper.COL_INK_TIMESTAMP)
            while (c.moveToNext()) {
                val points = PdfInkStroke.parsePointsJson(c.getString(pointsIdx))
                if (points.isNotEmpty()) {
                    list.add(
                        PdfInkStroke(
                            id = c.getString(idIdx),
                            pageIndex = c.getInt(pageIdx),
                            colorArgb = c.getLong(colorIdx),
                            strokeWidthNorm = c.getFloat(widthIdx),
                            points = points,
                            timestamp = c.getLong(timeIdx)
                        )
                    )
                }
            }
        }
        return list
    }

    fun saveStroke(uri: Uri, stroke: PdfInkStroke) {
        if (stroke.points.isEmpty()) return
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_INK_ID, stroke.id)
            put(OtiumDbHelper.COL_INK_URI, uri.toString())
            put(OtiumDbHelper.COL_INK_PAGE, stroke.pageIndex)
            put(OtiumDbHelper.COL_INK_COLOR, stroke.colorArgb)
            put(OtiumDbHelper.COL_INK_WIDTH, stroke.strokeWidthNorm)
            put(OtiumDbHelper.COL_INK_POINTS, stroke.toPointsJson())
            put(OtiumDbHelper.COL_INK_TIMESTAMP, stroke.timestamp)
        }
        db.insertWithOnConflict(
            OtiumDbHelper.TABLE_INK_STROKES,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteStroke(strokeId: String) {
        val db = dbHelper.writableDatabase
        db.delete(
            OtiumDbHelper.TABLE_INK_STROKES,
            "${OtiumDbHelper.COL_INK_ID} = ?",
            arrayOf(strokeId)
        )
    }

    fun clearForDocument(uri: Uri) {
        val db = dbHelper.writableDatabase
        db.delete(
            OtiumDbHelper.TABLE_INK_STROKES,
            "${OtiumDbHelper.COL_INK_URI} = ?",
            arrayOf(uri.toString())
        )
    }
}
