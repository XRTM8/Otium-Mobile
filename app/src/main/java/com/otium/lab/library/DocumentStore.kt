package com.otium.lab.library

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.library.util.DocumentImportHelper
import com.otium.lab.library.util.DocumentNameResolver
import com.otium.lab.library.util.PdfThumbnailLoader
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.pdf.store.InkAnnotationStore
import com.otium.lab.pdf.text.PdfTextCacheStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class DocumentStore(private val context: Context) {

    private val dbHelper = OtiumDbHelper.getInstance(context)
    private val _changesTick = MutableStateFlow(0L)
    val changesTick: StateFlow<Long> = _changesTick.asStateFlow()

    fun notifyChanged() {
        _changesTick.value = System.nanoTime()
    }

    companion object {
        fun resolveDisplayName(context: Context, uri: Uri): String =
            DocumentNameResolver.resolveDisplayName(context, uri)
    }

    fun getStorageUsageBytes(): Long {
        var total = 0L
        try {
            listOf("scans", "imported").forEach { dirName ->
                val dir = File(context.filesDir, dirName)
                if (dir.exists()) dir.listFiles()?.forEach { total += it.length() }
            }
            total += getCacheUsageBytes()
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "getStorageUsageBytes failed", e)
        }
        return total
    }

    fun getScansUsageBytes(): Long {
        var total = 0L
        try {
            val dir = File(context.filesDir, "scans")
            if (dir.exists()) dir.listFiles()?.forEach { total += it.length() }
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "getScansUsageBytes failed", e)
        }
        return total
    }

    fun getImportedUsageBytes(): Long {
        var total = 0L
        try {
            val dir = File(context.filesDir, "imported")
            if (dir.exists()) dir.listFiles()?.forEach { total += it.length() }
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "getImportedUsageBytes failed", e)
        }
        return total
    }

    fun getCacheUsageBytes(): Long {
        var total = 0L
        try {
            val cacheDir = context.cacheDir
            if (cacheDir.exists()) {
                cacheDir.walkTopDown().filter { it.isFile }.forEach { total += it.length() }
            }
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "getCacheUsageBytes failed", e)
        }
        return total
    }

    fun clearTemporaryCache() {
        try {
            context.cacheDir.listFiles()?.forEach { entry ->
                if (entry.name != "updates") {
                    entry.deleteRecursively()
                }
            }
            PdfTextCacheStore(context).clearAll()
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "clearTemporaryCache failed", e)
        }
    }

    /**
     * Evicts oldest temporary cache files (excluding pending app updates) when cacheDir
     * grows beyond [maxBytes], preventing unbounded cache growth.
     */
    fun pruneCacheIfOverLimit(maxBytes: Long = 64L * 1024L * 1024L): Long {
        var reclaimed = 0L
        try {
            val cacheDir = context.cacheDir
            if (!cacheDir.exists()) return 0L
            val updatesDir = File(cacheDir, "updates").absolutePath
            val files = cacheDir.walkTopDown()
                .filter { it.isFile && !it.absolutePath.startsWith(updatesDir) }
                .sortedBy { it.lastModified() }
                .toList()
            var total = files.sumOf { it.length() }
            if (total <= maxBytes) return 0L
            val target = (maxBytes * 3L) / 4L
            for (file in files) {
                if (total <= target) break
                val size = file.length()
                if (file.delete()) {
                    total -= size
                    reclaimed += size
                }
            }
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "pruneCacheIfOverLimit failed", e)
        }
        return reclaimed
    }

    private fun Cursor.toStoredDocument(): StoredDocument {
        val folderIdx = getColumnIndex(OtiumDbHelper.COL_DOC_FOLDER)
        val layoutIdx = getColumnIndex(OtiumDbHelper.COL_DOC_LAYOUT)
        val colorIdx = getColumnIndex(OtiumDbHelper.COL_DOC_COLOR_MODE)
        val cropIdx = getColumnIndex(OtiumDbHelper.COL_DOC_CROP_MARGINS)
        val hashIdx = getColumnIndex(OtiumDbHelper.COL_DOC_HASH)
        val contrastIdx = getColumnIndex(OtiumDbHelper.COL_DOC_CONTRAST)
        val lockPanIdx = getColumnIndex(OtiumDbHelper.COL_DOC_LOCK_PAN)
        val favIdx = getColumnIndex(OtiumDbHelper.COL_DOC_FAVORITE)
        val rtlIdx = getColumnIndex(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL)
        val spreadIdx = getColumnIndex(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD)
        val rtlRaw = if (rtlIdx >= 0) getInt(rtlIdx) else -1
        return StoredDocument(
            uriString = getString(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_URI)),
            title = getString(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_TITLE)),
            isScanned = getInt(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_IS_SCANNED)) == 1,
            timestamp = getLong(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_TIMESTAMP)),
            lastPage = getInt(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_LAST_PAGE)),
            totalPages = getInt(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_TOTAL_PAGES)),
            scrollOffset = getInt(getColumnIndexOrThrow(OtiumDbHelper.COL_DOC_SCROLL_OFFSET)),
            folder = if (folderIdx >= 0) getString(folderIdx) ?: "" else "",
            readingLayout = if (layoutIdx >= 0) getString(layoutIdx) ?: "" else "",
            colorMode = if (colorIdx >= 0) getString(colorIdx) ?: "" else "",
            cropMargins = cropIdx >= 0 && getInt(cropIdx) == 1,
            fileHash = if (hashIdx >= 0) getString(hashIdx) ?: "" else "",
            contrastLevel = if (contrastIdx >= 0) getFloat(contrastIdx).coerceIn(1.0f, 1.8f) else 1.0f,
            lockHorizontalPan = lockPanIdx >= 0 && getInt(lockPanIdx) == 1,
            isFavorite = favIdx >= 0 && getInt(favIdx) == 1,
            horizontalRtl = when (rtlRaw) {
                1 -> true
                0 -> false
                else -> null
            },
            twoPageSpread = spreadIdx >= 0 && getInt(spreadIdx) == 1
        )
    }

    fun getDocuments(): List<StoredDocument> {
        val list = mutableListOf<StoredDocument>()
        val recentMap = mutableMapOf<String, StoredDocument>()
        val highlightCounts = mutableMapOf<String, Int>()

        val db = dbHelper.readableDatabase
        db.rawQuery(
            "SELECT ${OtiumDbHelper.COL_HL_URI}, COUNT(*) FROM ${OtiumDbHelper.TABLE_HIGHLIGHTS} GROUP BY ${OtiumDbHelper.COL_HL_URI}",
            null
        ).use { hc ->
            while (hc.moveToNext()) {
                highlightCounts[hc.getString(0)] = hc.getInt(1)
            }
        }

        val cursor = db.query(OtiumDbHelper.TABLE_DOCUMENTS, null, null, null, null, null, "${OtiumDbHelper.COL_DOC_TIMESTAMP} DESC")
        cursor.use { c ->
            while (c.moveToNext()) {
                val doc = c.toStoredDocument()
                recentMap[doc.uriString] = doc.copy(highlightCount = highlightCounts[doc.uriString] ?: 0)
            }
        }

        val scansDir = File(context.filesDir, "scans")
        if (scansDir.exists() && scansDir.isDirectory) {
            val files = scansDir.listFiles { f -> f.extension.equals("pdf", ignoreCase = true) } ?: emptyArray()
            files.sortedByDescending { it.lastModified() }.forEach { f ->
                val uriStr = Uri.fromFile(f).toString()
                val saved = recentMap[uriStr]
                list.add(
                    StoredDocument(
                        uriString = uriStr,
                        title = saved?.title?.ifBlank { f.nameWithoutExtension } ?: f.nameWithoutExtension,
                        isScanned = true,
                        timestamp = saved?.timestamp ?: f.lastModified(),
                        lastPage = saved?.lastPage ?: 1,
                        totalPages = saved?.totalPages ?: 0,
                        scrollOffset = saved?.scrollOffset ?: 0,
                        folder = saved?.folder ?: "",
                        highlightCount = highlightCounts[uriStr] ?: 0,
                        readingLayout = saved?.readingLayout ?: "",
                        colorMode = saved?.colorMode ?: "",
                        cropMargins = saved?.cropMargins == true,
                        fileHash = saved?.fileHash ?: "",
                        contrastLevel = saved?.contrastLevel ?: 1.0f,
                        lockHorizontalPan = saved?.lockHorizontalPan == true,
                        isFavorite = saved?.isFavorite == true,
                        horizontalRtl = saved?.horizontalRtl,
                        twoPageSpread = saved?.twoPageSpread == true
                    )
                )
            }
        }

        val seenUris = HashSet<String>(list.size * 2)
        list.forEach { seenUris.add(it.uriString) }
        for ((_, doc) in recentMap) {
            if (seenUris.add(doc.uriString)) {
                if (doc.uri.scheme == "file" && !File(doc.uri.path ?: "").exists()) continue
                list.add(doc)
            }
        }
        // Deduplicate true identical copies by SHA-256 hash (preferring managed local files, then most recent)
        val deduped = linkedMapOf<String, StoredDocument>()
        for (doc in list.sortedByDescending { it.timestamp }) {
            val key = doc.fileHash.takeIf { it.isNotBlank() }?.let { "hash:$it" } ?: doc.uriString
            val existing = deduped[key]
            if (existing == null) {
                deduped[key] = doc
            } else {
                val docIsLocal = doc.isScanned || DocumentImportHelper.isManagedLocalFile(context, doc.uri)
                val existingIsLocal = existing.isScanned || DocumentImportHelper.isManagedLocalFile(context, existing.uri)
                if (docIsLocal && !existingIsLocal) {
                    deduped[key] = doc
                }
            }
        }
        return deduped.values.sortedByDescending { it.timestamp }
    }

    fun importExternalAndSave(uri: Uri, preferredTitle: String? = null): Pair<Uri, String> {
        val baseTitle = if (!preferredTitle.isNullOrBlank() && !preferredTitle.startsWith("document:")) {
            preferredTitle
        } else {
            resolveDisplayName(context, uri)
        }
        val hash = DocumentImportHelper.computeSha256(context, uri) ?: ""
        val existingByHash = if (hash.isNotBlank()) findDocumentByHash(hash) else null
        if (existingByHash != null) {
            return existingByHash.uri to existingByHash.title
        }
        val finalUri = DocumentImportHelper.resolveOrImportUri(context, uri, baseTitle)
        val rawTitle = DocumentNameResolver.resolveSmartPdfTitle(context, finalUri, baseTitle)
        addOrUpdateDocument(finalUri, rawTitle, isScanned = false, fileHash = hash)
        return finalUri to rawTitle
    }

    fun addOrUpdateDocument(uri: Uri, title: String? = null, isScanned: Boolean = false, page: Int = 1, total: Int = 0, offset: Int = 0, fileHash: String = "") {
        val resolvedTitle = if (!title.isNullOrBlank() && !title.startsWith("document:")) title else resolveDisplayName(context, uri)
        val existing = getDocument(uri)
        val resolvedPage = if (page > 1) page else (existing?.lastPage ?: 1)
        val resolvedTotal = if (total > 0) total else (existing?.totalPages ?: 0)
        val resolvedOffset = if (page > 1) offset else (existing?.scrollOffset ?: 0)
        val resolvedScanned = isScanned || (existing?.isScanned == true)
        val resolvedHash = fileHash.ifBlank { existing?.fileHash ?: "" }

        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_DOC_URI, uri.toString())
            put(OtiumDbHelper.COL_DOC_TITLE, resolvedTitle)
            put(OtiumDbHelper.COL_DOC_IS_SCANNED, if (resolvedScanned) 1 else 0)
            put(OtiumDbHelper.COL_DOC_TIMESTAMP, System.currentTimeMillis())
            put(OtiumDbHelper.COL_DOC_LAST_PAGE, resolvedPage)
            put(OtiumDbHelper.COL_DOC_TOTAL_PAGES, resolvedTotal)
            put(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, resolvedOffset)
            put(OtiumDbHelper.COL_DOC_FOLDER, existing?.folder ?: "")
            put(OtiumDbHelper.COL_DOC_LAYOUT, existing?.readingLayout ?: "")
            put(OtiumDbHelper.COL_DOC_COLOR_MODE, existing?.colorMode ?: "")
            put(OtiumDbHelper.COL_DOC_CROP_MARGINS, if (existing?.cropMargins == true) 1 else 0)
            put(OtiumDbHelper.COL_DOC_HASH, resolvedHash)
            put(OtiumDbHelper.COL_DOC_CONTRAST, existing?.contrastLevel ?: 1.0f)
            put(OtiumDbHelper.COL_DOC_LOCK_PAN, if (existing?.lockHorizontalPan == true) 1 else 0)
            put(OtiumDbHelper.COL_DOC_FAVORITE, if (existing?.isFavorite == true) 1 else 0)
            if (existing?.horizontalRtl != null) {
                put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, if (existing.horizontalRtl) 1 else 0)
            } else {
                put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, -1)
            }
            put(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, if (existing?.twoPageSpread == true) 1 else 0)
        }
        db.insertWithOnConflict(OtiumDbHelper.TABLE_DOCUMENTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
        notifyChanged()
    }

    fun updateFolder(uri: Uri, folder: String) {
        val clean = folder.trim()
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_DOC_FOLDER, clean)
        }
        db.beginTransaction()
        try {
            val rows = db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(uri.toString()))
            if (rows == 0) {
                addOrUpdateDocument(uri)
                db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(uri.toString()))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        notifyChanged()
    }

    fun isDocumentSaved(uri: Uri): Boolean = getDocument(uri) != null

    fun findDocumentByHash(hash: String): StoredDocument? {
        if (hash.isBlank()) return null
        val db = dbHelper.readableDatabase
        val cursor = db.query(
            OtiumDbHelper.TABLE_DOCUMENTS,
            null,
            "${OtiumDbHelper.COL_DOC_HASH} = ?",
            arrayOf(hash),
            null,
            null,
            "${OtiumDbHelper.COL_DOC_TIMESTAMP} DESC"
        )
        return cursor.use { c ->
            while (c.moveToNext()) {
                val doc = c.toStoredDocument()
                if (doc.uri.scheme == "file") {
                    if (File(doc.uri.path ?: "").exists()) return@use doc
                } else {
                    return@use doc
                }
            }
            null
        }
    }

    fun backfillMissingFileHashes() {
        val docs = getDocuments()
        val db = dbHelper.writableDatabase
        for (doc in docs) {
            if (doc.fileHash.isBlank() && doc.uri.scheme == "file") {
                val hash = DocumentImportHelper.computeSha256(context, doc.uri)
                if (!hash.isNullOrBlank()) {
                    val values = ContentValues().apply { put(OtiumDbHelper.COL_DOC_HASH, hash) }
                    db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(doc.uriString))
                }
            }
        }
    }

    fun getDocument(uri: Uri): StoredDocument? {
        val db = dbHelper.readableDatabase
        val cursor = db.query(OtiumDbHelper.TABLE_DOCUMENTS, null, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(uri.toString()), null, null, null)
        return cursor.use { if (it.moveToFirst()) it.toStoredDocument() else null }
    }

    fun toggleFavorite(uri: Uri): Boolean {
        val current = getDocument(uri) ?: return false
        val newFav = !current.isFavorite
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_DOC_FAVORITE, if (newFav) 1 else 0)
        }
        val rows = dbHelper.writableDatabase.update(
            OtiumDbHelper.TABLE_DOCUMENTS,
            values,
            "${OtiumDbHelper.COL_DOC_URI} = ?",
            arrayOf(uri.toString())
        )
        if (rows > 0) notifyChanged()
        return newFav
    }

    fun renameFolder(oldFolder: String, newFolder: String): Int {
        val cleanOld = oldFolder.trim()
        val cleanNew = newFolder.trim()
        if (cleanOld.isBlank()) return 0
        val values = ContentValues().apply { put(OtiumDbHelper.COL_DOC_FOLDER, cleanNew) }
        val rows = dbHelper.writableDatabase.update(
            OtiumDbHelper.TABLE_DOCUMENTS,
            values,
            "${OtiumDbHelper.COL_DOC_FOLDER} = ?",
            arrayOf(cleanOld)
        )
        if (rows > 0) notifyChanged()
        return rows
    }

    fun updateDocumentPreferences(
        uri: Uri,
        readingLayout: String? = null,
        colorMode: String? = null,
        cropMargins: Boolean? = null,
        contrastLevel: Float? = null,
        lockHorizontalPan: Boolean? = null,
        horizontalRtl: Boolean? = null,
        twoPageSpread: Boolean? = null
    ) {
        val values = ContentValues()
        if (readingLayout != null) values.put(OtiumDbHelper.COL_DOC_LAYOUT, readingLayout)
        if (colorMode != null) values.put(OtiumDbHelper.COL_DOC_COLOR_MODE, colorMode)
        if (cropMargins != null) values.put(OtiumDbHelper.COL_DOC_CROP_MARGINS, if (cropMargins) 1 else 0)
        if (contrastLevel != null) values.put(OtiumDbHelper.COL_DOC_CONTRAST, contrastLevel.coerceIn(1.0f, 1.8f))
        if (lockHorizontalPan != null) values.put(OtiumDbHelper.COL_DOC_LOCK_PAN, if (lockHorizontalPan) 1 else 0)
        if (horizontalRtl != null) values.put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, if (horizontalRtl) 1 else 0)
        if (twoPageSpread != null) values.put(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, if (twoPageSpread) 1 else 0)
        if (values.size() == 0) return
        val db = dbHelper.writableDatabase
        val rows = db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(uri.toString()))
        if (rows > 0) notifyChanged()
    }

    fun relinkDocument(oldUri: Uri, newUri: Uri, preferredTitle: String? = null): Pair<Uri, String> {
        val rawTitle = if (!preferredTitle.isNullOrBlank() && !preferredTitle.startsWith("document:")) {
            preferredTitle
        } else {
            resolveDisplayName(context, newUri)
        }
        val finalUri = DocumentImportHelper.resolveOrImportUri(context, newUri, rawTitle)
        if (oldUri == finalUri) {
            addOrUpdateDocument(finalUri, rawTitle, isScanned = false)
            return finalUri to rawTitle
        }

        val oldDoc = getDocument(oldUri)
        val db = dbHelper.writableDatabase
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put(OtiumDbHelper.COL_DOC_URI, finalUri.toString())
                put(OtiumDbHelper.COL_DOC_TITLE, oldDoc?.title?.ifBlank { rawTitle } ?: rawTitle)
                put(OtiumDbHelper.COL_DOC_IS_SCANNED, if (oldDoc?.isScanned == true) 1 else 0)
                put(OtiumDbHelper.COL_DOC_TIMESTAMP, System.currentTimeMillis())
                put(OtiumDbHelper.COL_DOC_LAST_PAGE, oldDoc?.lastPage ?: 1)
                put(OtiumDbHelper.COL_DOC_TOTAL_PAGES, oldDoc?.totalPages ?: 0)
                put(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, oldDoc?.scrollOffset ?: 0)
                put(OtiumDbHelper.COL_DOC_FOLDER, oldDoc?.folder ?: "")
                put(OtiumDbHelper.COL_DOC_LAYOUT, oldDoc?.readingLayout ?: "")
                put(OtiumDbHelper.COL_DOC_COLOR_MODE, oldDoc?.colorMode ?: "")
                put(OtiumDbHelper.COL_DOC_CROP_MARGINS, if (oldDoc?.cropMargins == true) 1 else 0)
                put(OtiumDbHelper.COL_DOC_HASH, oldDoc?.fileHash ?: "")
                put(OtiumDbHelper.COL_DOC_CONTRAST, oldDoc?.contrastLevel ?: 1.0f)
                put(OtiumDbHelper.COL_DOC_LOCK_PAN, if (oldDoc?.lockHorizontalPan == true) 1 else 0)
                put(OtiumDbHelper.COL_DOC_FAVORITE, if (oldDoc?.isFavorite == true) 1 else 0)
                if (oldDoc?.horizontalRtl != null) {
                    put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, if (oldDoc.horizontalRtl) 1 else 0)
                } else {
                    put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, -1)
                }
                put(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, if (oldDoc?.twoPageSpread == true) 1 else 0)
            }
            db.insertWithOnConflict(OtiumDbHelper.TABLE_DOCUMENTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)

            val hlValues = ContentValues().apply { put(OtiumDbHelper.COL_HL_URI, finalUri.toString()) }
            db.update(OtiumDbHelper.TABLE_HIGHLIGHTS, hlValues, "${OtiumDbHelper.COL_HL_URI} = ?", arrayOf(oldUri.toString()))

            val bmValues = ContentValues().apply { put(OtiumDbHelper.COL_BM_URI, finalUri.toString()) }
            db.update(OtiumDbHelper.TABLE_BOOKMARKS, bmValues, "${OtiumDbHelper.COL_BM_URI} = ?", arrayOf(oldUri.toString()))

            val inkValues = ContentValues().apply { put(OtiumDbHelper.COL_INK_URI, finalUri.toString()) }
            db.update(OtiumDbHelper.TABLE_INK_STROKES, inkValues, "${OtiumDbHelper.COL_INK_URI} = ?", arrayOf(oldUri.toString()))

            val ptcValues = ContentValues().apply { put(OtiumDbHelper.COL_PTC_URI, finalUri.toString()) }
            db.update(OtiumDbHelper.TABLE_PAGE_TEXT_CACHE, ptcValues, "${OtiumDbHelper.COL_PTC_URI} = ?", arrayOf(oldUri.toString()))

            db.delete(OtiumDbHelper.TABLE_DOCUMENTS, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(oldUri.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        PdfThumbnailLoader.migrateThumbnail(context, oldUri, finalUri)
        notifyChanged()
        return finalUri to (oldDoc?.title?.ifBlank { rawTitle } ?: rawTitle)
    }

    fun getLastPage(uri: Uri): Int = getDocument(uri)?.lastPage ?: 1

    fun getLastScrollOffset(uri: Uri): Int = getDocument(uri)?.scrollOffset ?: 0

    fun updateProgress(uri: Uri, page: Int, total: Int, offset: Int = 0) {
        if (page < 1) return
        val db = dbHelper.writableDatabase
        val values = ContentValues().apply {
            put(OtiumDbHelper.COL_DOC_LAST_PAGE, page)
            if (total > 0) put(OtiumDbHelper.COL_DOC_TOTAL_PAGES, total)
            put(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, offset)
            put(OtiumDbHelper.COL_DOC_TIMESTAMP, System.currentTimeMillis())
        }
        val updated = db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(uri.toString()))
        if (updated == 0) addOrUpdateDocument(uri = uri, page = page, total = total, offset = offset)
        else notifyChanged()
    }

    fun deleteDocument(doc: StoredDocument): Boolean {
        if ((doc.isScanned || DocumentImportHelper.isManagedLocalFile(context, doc.uri)) && doc.uri.scheme == "file") {
            try { File(doc.uri.path ?: "").takeIf { it.exists() }?.delete() } catch (e: Exception) {
                android.util.Log.w("DocumentStore", "Failed to delete managed PDF file: ${e.message}")
            }
        }
        try {
            PdfThumbnailLoader.deleteThumbnail(context, doc.uri)
            AnnotationStore(context).clearAllHighlights(doc.uri)
            InkAnnotationStore(context).clearForDocument(doc.uri)
            PdfTextCacheStore(context).clearForDocument(doc.uri)
        } catch (e: Exception) {
            android.util.Log.w("DocumentStore", "Failed to clean up document artifacts: ${e.message}")
        }
        val db = dbHelper.writableDatabase
        val deleted = db.delete(OtiumDbHelper.TABLE_DOCUMENTS, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(doc.uriString)) > 0
        if (deleted) notifyChanged()
        return deleted
    }

    fun renameDocument(doc: StoredDocument, newTitle: String): Boolean {
        val cleanTitle = newTitle.trim().ifBlank { return false }
        val newUri = if (doc.isScanned && doc.uri.scheme == "file") {
            try {
                val oldFile = File(doc.uri.path ?: "")
                if (oldFile.exists()) {
                    val baseSanitized = cleanTitle.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_")
                        .ifBlank { "document" }
                    var candidate = File(oldFile.parentFile, "$baseSanitized.pdf")
                    var suffix = 1
                    while (candidate.exists() && candidate.absolutePath != oldFile.absolutePath) {
                        candidate = File(oldFile.parentFile, "${baseSanitized}_$suffix.pdf")
                        suffix++
                    }
                    if (candidate.absolutePath == oldFile.absolutePath || oldFile.renameTo(candidate)) {
                        Uri.fromFile(candidate)
                    } else {
                        doc.uri
                    }
                } else doc.uri
            } catch (_: Exception) { doc.uri }
        } else doc.uri

        val db = dbHelper.writableDatabase
        var updatedRows = 0
        db.beginTransaction()
        try {
            val values = ContentValues().apply {
                put(OtiumDbHelper.COL_DOC_TITLE, cleanTitle)
                put(OtiumDbHelper.COL_DOC_URI, newUri.toString())
            }
            updatedRows = db.update(OtiumDbHelper.TABLE_DOCUMENTS, values, "${OtiumDbHelper.COL_DOC_URI} = ?", arrayOf(doc.uriString))
            if (updatedRows == 0) {
                val insertValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_DOC_URI, newUri.toString())
                    put(OtiumDbHelper.COL_DOC_TITLE, cleanTitle)
                    put(OtiumDbHelper.COL_DOC_IS_SCANNED, if (doc.isScanned) 1 else 0)
                    put(OtiumDbHelper.COL_DOC_TIMESTAMP, doc.timestamp)
                    put(OtiumDbHelper.COL_DOC_LAST_PAGE, doc.lastPage)
                    put(OtiumDbHelper.COL_DOC_TOTAL_PAGES, doc.totalPages)
                    put(OtiumDbHelper.COL_DOC_SCROLL_OFFSET, doc.scrollOffset)
                    put(OtiumDbHelper.COL_DOC_FOLDER, doc.folder)
                    put(OtiumDbHelper.COL_DOC_LAYOUT, doc.readingLayout)
                    put(OtiumDbHelper.COL_DOC_COLOR_MODE, doc.colorMode)
                    put(OtiumDbHelper.COL_DOC_CROP_MARGINS, if (doc.cropMargins) 1 else 0)
                    put(OtiumDbHelper.COL_DOC_HASH, doc.fileHash)
                    put(OtiumDbHelper.COL_DOC_CONTRAST, doc.contrastLevel)
                    put(OtiumDbHelper.COL_DOC_LOCK_PAN, if (doc.lockHorizontalPan) 1 else 0)
                    put(OtiumDbHelper.COL_DOC_FAVORITE, if (doc.isFavorite) 1 else 0)
                    if (doc.horizontalRtl != null) {
                        put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, if (doc.horizontalRtl) 1 else 0)
                    } else {
                        put(OtiumDbHelper.COL_DOC_HORIZONTAL_RTL, -1)
                    }
                    put(OtiumDbHelper.COL_DOC_TWO_PAGE_SPREAD, if (doc.twoPageSpread) 1 else 0)
                }
                if (db.insertWithOnConflict(OtiumDbHelper.TABLE_DOCUMENTS, null, insertValues, SQLiteDatabase.CONFLICT_REPLACE) != -1L) {
                    updatedRows = 1
                }
            }
            if (newUri.toString() != doc.uriString) {
                val hlValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_HL_URI, newUri.toString())
                }
                db.update(OtiumDbHelper.TABLE_HIGHLIGHTS, hlValues, "${OtiumDbHelper.COL_HL_URI} = ?", arrayOf(doc.uriString))

                val bmValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_BM_URI, newUri.toString())
                }
                db.update(OtiumDbHelper.TABLE_BOOKMARKS, bmValues, "${OtiumDbHelper.COL_BM_URI} = ?", arrayOf(doc.uriString))

                val inkValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_INK_URI, newUri.toString())
                }
                db.update(OtiumDbHelper.TABLE_INK_STROKES, inkValues, "${OtiumDbHelper.COL_INK_URI} = ?", arrayOf(doc.uriString))

                val ptcValues = ContentValues().apply {
                    put(OtiumDbHelper.COL_PTC_URI, newUri.toString())
                }
                db.update(OtiumDbHelper.TABLE_PAGE_TEXT_CACHE, ptcValues, "${OtiumDbHelper.COL_PTC_URI} = ?", arrayOf(doc.uriString))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (updatedRows > 0 && newUri != doc.uri) {
            PdfThumbnailLoader.migrateThumbnail(context, doc.uri, newUri)
        }
        if (updatedRows > 0) notifyChanged()
        return updatedRows > 0
    }

    fun exportToDownloads(doc: StoredDocument): Boolean =
        DocumentExporter.exportToDownloads(context, doc.uri, doc.title)
}
