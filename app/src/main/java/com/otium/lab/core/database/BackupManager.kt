package com.otium.lab.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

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

    private const val MAX_BACKUP_JSON_BYTES = 50L * 1024 * 1024

    private fun readBoundedUtf8(stream: java.io.InputStream, maxBytes: Long = MAX_BACKUP_JSON_BYTES): String {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
            val r = stream.read(buf)
            if (r <= 0) break
            total += r
            if (total > maxBytes) error("Backup JSON exceeds max size limit")
            out.write(buf, 0, r)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun inspectUri(context: Context, uri: Uri): Result<BackupSummary> = runCatching {
        val jsonStr = context.contentResolver.openInputStream(uri)?.use { raw ->
            val bis = BufferedInputStream(raw)
            if (isZipStream(bis)) {
                extractJsonFromZipStream(bis) ?: error("No backup.json in archive")
            } else {
                readBoundedUtf8(bis)
            }
        } ?: error("Cannot read backup file")
        inspectJson(jsonStr)
    }

    private fun isZipStream(bis: BufferedInputStream): Boolean {
        bis.mark(4)
        val header = ByteArray(4)
        var total = 0
        while (total < 4) {
            val read = bis.read(header, total, 4 - total)
            if (read <= 0) break
            total += read
        }
        bis.reset()
        return total >= 4 && header[0] == 0x50.toByte() && header[1] == 0x4B.toByte()
    }

    private fun extractJsonFromZipStream(bis: BufferedInputStream): String? {
        ZipInputStream(bis).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory && entry.name == "backup.json") {
                    return readBoundedUtf8(zis)
                }
                entry = zis.nextEntry
            }
        }
        return null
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
        val version = root.optInt("version", 0)
        require(version >= 1) { "Unsupported backup format" }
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
                val uri = obj.optString(OtiumDbHelper.COL_HL_URI)
                if (id.isBlank() || uri.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_HL_ID, id)
                    put(OtiumDbHelper.COL_HL_URI, uri)
                    put(OtiumDbHelper.COL_HL_PAGE, obj.optInt(OtiumDbHelper.COL_HL_PAGE, 0))
                    put(OtiumDbHelper.COL_HL_TEXT, obj.optString(OtiumDbHelper.COL_HL_TEXT, ""))
                    put(OtiumDbHelper.COL_HL_COLOR, obj.optLong(OtiumDbHelper.COL_HL_COLOR, 0xFFFACC15L))
                    put(OtiumDbHelper.COL_HL_BOUNDS, obj.optString(OtiumDbHelper.COL_HL_BOUNDS, "[]"))
                    put(OtiumDbHelper.COL_HL_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_HL_TIMESTAMP, System.currentTimeMillis()))
                    put(OtiumDbHelper.COL_HL_NOTE, obj.optString(OtiumDbHelper.COL_HL_NOTE, ""))
                    put(OtiumDbHelper.COL_HL_STYLE, obj.optString(OtiumDbHelper.COL_HL_STYLE, "HIGHLIGHT").ifBlank { "HIGHLIGHT" })
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_HIGHLIGHTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (i in 0 until bookmarks.length()) {
                val obj = bookmarks.optJSONObject(i) ?: continue
                val id = obj.optString(OtiumDbHelper.COL_BM_ID)
                val uri = obj.optString(OtiumDbHelper.COL_BM_URI)
                if (id.isBlank() || uri.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_BM_ID, id)
                    put(OtiumDbHelper.COL_BM_URI, uri)
                    put(OtiumDbHelper.COL_BM_PAGE, obj.optInt(OtiumDbHelper.COL_BM_PAGE, 0))
                    put(OtiumDbHelper.COL_BM_LABEL, obj.optString(OtiumDbHelper.COL_BM_LABEL, ""))
                    put(OtiumDbHelper.COL_BM_TIMESTAMP, obj.optLong(OtiumDbHelper.COL_BM_TIMESTAMP, System.currentTimeMillis()))
                }
                db.insertWithOnConflict(OtiumDbHelper.TABLE_BOOKMARKS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }

            for (i in 0 until strokes.length()) {
                val obj = strokes.optJSONObject(i) ?: continue
                val id = obj.optString(OtiumDbHelper.COL_INK_ID)
                val uri = obj.optString(OtiumDbHelper.COL_INK_URI)
                if (id.isBlank() || uri.isBlank()) continue
                val values = ContentValues().apply {
                    put(OtiumDbHelper.COL_INK_ID, id)
                    put(OtiumDbHelper.COL_INK_URI, uri)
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

    fun exportZipToUri(context: Context, uri: Uri): Boolean = runCatching {
        val json = exportToJson(OtiumDbHelper.getInstance(context))
        context.contentResolver.openOutputStream(uri)?.use { rawOut ->
            ZipOutputStream(rawOut).use { zos ->
                zos.putNextEntry(ZipEntry("backup.json"))
                zos.write(json.toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                listOf("imported", "scans").forEach { dirName ->
                    val dir = File(context.filesDir, dirName)
                    if (dir.exists() && dir.isDirectory) {
                        dir.listFiles()?.filter { it.isFile }?.forEach { file ->
                            zos.putNextEntry(ZipEntry("$dirName/${file.name}"))
                            file.inputStream().use { it.copyTo(zos) }
                            zos.closeEntry()
                        }
                    }
                }
            }
        } ?: return false
        true
    }.getOrDefault(false)

    private const val MAX_EXTRACTED_FILE_BYTES = 250L * 1024 * 1024

    private fun copyBounded(src: java.io.InputStream, dst: java.io.OutputStream, maxBytes: Long = MAX_EXTRACTED_FILE_BYTES) {
        val buf = ByteArray(16384)
        var total = 0L
        while (true) {
            val r = src.read(buf)
            if (r <= 0) break
            total += r
            if (total > maxBytes) error("Backup archive entry exceeds max size limit")
            dst.write(buf, 0, r)
        }
    }

    fun importFromUri(context: Context, uri: Uri): Result<Int> = runCatching {
        context.contentResolver.openInputStream(uri)?.use { raw ->
            val bis = BufferedInputStream(raw)
            if (isZipStream(bis)) {
                var jsonStr: String? = null
                ZipInputStream(bis).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        val name = entry.name.replace('\\', '/')
                        if (!entry.isDirectory) {
                            if (name == "backup.json") {
                                jsonStr = readBoundedUtf8(zis)
                            } else if (name.startsWith("imported/") || name.startsWith("scans/")) {
                                val subDirName = name.substringBefore('/')
                                val fileName = File(name).name
                                if (fileName.isNotBlank() && fileName != "." && fileName != "..") {
                                    val outDir = File(context.filesDir, subDirName).apply { if (!exists()) mkdirs() }
                                    val outFile = File(outDir, fileName)
                                    val canonicalDir = outDir.canonicalPath + File.separator
                                    if (outFile.canonicalPath.startsWith(canonicalDir)) {
                                        outFile.outputStream().use { out -> copyBounded(zis, out) }
                                    }
                                }
                            }
                        }
                        entry = zis.nextEntry
                    }
                }
                val rawJson = jsonStr ?: error("No backup.json in archive")
                val rewrittenJson = rewriteLocalFileUris(context, rawJson)
                importFromJson(OtiumDbHelper.getInstance(context), rewrittenJson)
            } else {
                val json = readBoundedUtf8(bis)
                importFromJson(OtiumDbHelper.getInstance(context), json)
            }
        } ?: error("Cannot read backup file")
    }

    private fun rewriteLocalFileUris(context: Context, jsonStr: String): String {
        val root = JSONObject(jsonStr)
        val uriMap = mutableMapOf<String, String>()
        val docs = root.optJSONArray("documents") ?: JSONArray()
        for (i in 0 until docs.length()) {
            val obj = docs.optJSONObject(i) ?: continue
            val oldUri = obj.optString(OtiumDbHelper.COL_DOC_URI)
            if (oldUri.startsWith("file://")) {
                val parsed = Uri.parse(oldUri)
                val path = parsed.path ?: continue
                val subDir = when {
                    path.contains("/imported/") -> "imported"
                    path.contains("/scans/") -> "scans"
                    else -> null
                }
                if (subDir != null) {
                    val localFile = File(File(context.filesDir, subDir), File(path).name)
                    if (localFile.exists()) {
                        val newUri = Uri.fromFile(localFile).toString()
                        if (newUri != oldUri) {
                            uriMap[oldUri] = newUri
                            obj.put(OtiumDbHelper.COL_DOC_URI, newUri)
                        }
                    }
                }
            }
        }
        if (uriMap.isNotEmpty()) {
            listOf("highlights", "bookmarks", "ink_strokes").forEach { key ->
                val arr = root.optJSONArray(key) ?: return@forEach
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val oldU = obj.optString("uri_string")
                    uriMap[oldU]?.let { obj.put("uri_string", it) }
                }
            }
        }
        return root.toString()
    }
}
