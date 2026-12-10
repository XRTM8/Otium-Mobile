package com.otium.lab.library.util

import android.content.Context
import android.net.Uri
import com.otium.lab.core.database.OtiumDbHelper
import com.otium.lab.library.DocumentStore
import java.io.File

/**
 * Cleans up unannotated imported external PDFs and prunes stale inaccessible content:// records.
 */
object StorageCleanupHelper {

    data class CleanupResult(
        val removedFiles: Int,
        val freedBytes: Long,
        val prunedDeadUris: Int
    )

    data class CleanupPreview(
        val unannotatedCount: Int,
        val unannotatedBytes: Long,
        val deadUriCount: Int
    )

    fun previewUnannotatedImportedAndDeadUris(
        context: Context,
        documentStore: DocumentStore
    ): CleanupPreview {
        val db = OtiumDbHelper.getInstance(context).readableDatabase
        val annotatedUris = mutableSetOf<String>()
        db.rawQuery(
            "SELECT DISTINCT ${OtiumDbHelper.COL_HL_URI} FROM ${OtiumDbHelper.TABLE_HIGHLIGHTS} " +
                "UNION SELECT DISTINCT ${OtiumDbHelper.COL_BM_URI} FROM ${OtiumDbHelper.TABLE_BOOKMARKS} " +
                "UNION SELECT DISTINCT ${OtiumDbHelper.COL_INK_URI} FROM ${OtiumDbHelper.TABLE_INK_STROKES}",
            null
        ).use { c ->
            while (c.moveToNext()) annotatedUris.add(c.getString(0))
        }

        var unannotatedCount = 0
        var unannotatedBytes = 0L
        var deadUriCount = 0
        val docs = documentStore.getDocuments()
        for (doc in docs) {
            if (!doc.isScanned && DocumentImportHelper.isManagedLocalFile(context, doc.uri)) {
                if (doc.uriString !in annotatedUris) {
                    val file = File(doc.uri.path ?: "")
                    unannotatedCount++
                    if (file.exists()) unannotatedBytes += file.length()
                }
            } else if (doc.uri.scheme == "content") {
                val canOpen = runCatching {
                    context.contentResolver.openAssetFileDescriptor(doc.uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
                if (!canOpen && doc.uriString !in annotatedUris) {
                    deadUriCount++
                }
            }
        }
        return CleanupPreview(unannotatedCount, unannotatedBytes, deadUriCount)
    }

    fun pruneDeadContentUris(
        context: Context,
        documentStore: DocumentStore,
        knownDeadUris: Set<String> = emptySet()
    ): Int {
        var pruned = 0
        val docs = documentStore.getDocuments()
        for (doc in docs) {
            if (doc.uri.scheme == "content") {
                val isDead = doc.uriString in knownDeadUris || !runCatching {
                    context.contentResolver.openAssetFileDescriptor(doc.uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
                if (isDead && documentStore.deleteDocument(doc)) {
                    pruned++
                }
            }
        }
        return pruned
    }

    fun cleanupUnannotatedImportedAndDeadUris(
        context: Context,
        documentStore: DocumentStore
    ): CleanupResult {
        var removedFiles = 0
        var freedBytes = 0L
        var prunedDeadUris = 0

        val dbHelper = OtiumDbHelper.getInstance(context)
        val db = dbHelper.writableDatabase

        val annotatedUris = mutableSetOf<String>()
        db.rawQuery(
            "SELECT DISTINCT ${OtiumDbHelper.COL_HL_URI} FROM ${OtiumDbHelper.TABLE_HIGHLIGHTS} " +
                "UNION SELECT DISTINCT ${OtiumDbHelper.COL_BM_URI} FROM ${OtiumDbHelper.TABLE_BOOKMARKS} " +
                "UNION SELECT DISTINCT ${OtiumDbHelper.COL_INK_URI} FROM ${OtiumDbHelper.TABLE_INK_STROKES}",
            null
        ).use { c ->
            while (c.moveToNext()) {
                annotatedUris.add(c.getString(0))
            }
        }

        val docs = documentStore.getDocuments()
        for (doc in docs) {
            if (!doc.isScanned && DocumentImportHelper.isManagedLocalFile(context, doc.uri)) {
                if (doc.uriString !in annotatedUris) {
                    val file = File(doc.uri.path ?: "")
                    val size = if (file.exists()) file.length() else 0L
                    if (documentStore.deleteDocument(doc)) {
                        removedFiles++
                        freedBytes += size
                    }
                }
            } else if (doc.uri.scheme == "content") {
                val canOpen = runCatching {
                    context.contentResolver.openAssetFileDescriptor(doc.uri, "r")?.use { true } ?: false
                }.getOrDefault(false)
                if (!canOpen && doc.uriString !in annotatedUris) {
                    if (documentStore.deleteDocument(doc)) {
                        prunedDeadUris++
                    }
                }
            }
        }

        // Also remove any orphaned files inside filesDir/imported not referenced in documents table
        val importedDir = File(context.filesDir, "imported")
        if (importedDir.exists() && importedDir.isDirectory) {
            val activeUris = documentStore.getDocuments()
                .map { it.uriString }
                .toSet()
            importedDir.listFiles()?.forEach { f ->
                if (f.isFile && Uri.fromFile(f).toString() !in activeUris) {
                    val size = f.length()
                    if (f.delete()) {
                        removedFiles++
                        freedBytes += size
                    }
                }
            }
        }

        // Also prune any orphaned annotations whose parent document no longer exists
        runCatching {
            db.execSQL("DELETE FROM ${OtiumDbHelper.TABLE_HIGHLIGHTS} WHERE ${OtiumDbHelper.COL_HL_URI} NOT IN (SELECT ${OtiumDbHelper.COL_DOC_URI} FROM ${OtiumDbHelper.TABLE_DOCUMENTS})")
            db.execSQL("DELETE FROM ${OtiumDbHelper.TABLE_BOOKMARKS} WHERE ${OtiumDbHelper.COL_BM_URI} NOT IN (SELECT ${OtiumDbHelper.COL_DOC_URI} FROM ${OtiumDbHelper.TABLE_DOCUMENTS})")
            db.execSQL("DELETE FROM ${OtiumDbHelper.TABLE_INK_STROKES} WHERE ${OtiumDbHelper.COL_INK_URI} NOT IN (SELECT ${OtiumDbHelper.COL_DOC_URI} FROM ${OtiumDbHelper.TABLE_DOCUMENTS})")
        }

        return CleanupResult(removedFiles, freedBytes, prunedDeadUris)
    }

    fun healWhatsAppDocumentTitles(context: Context, documentStore: DocumentStore): Int {
        var healed = 0
        val docs = documentStore.getDocuments()
        for (doc in docs) {
            val resolved = DocumentNameResolver.resolveSmartPdfTitle(context, doc.uri, doc.title)
            if (resolved != doc.title && resolved.isNotBlank()) {
                if (documentStore.renameDocument(doc, resolved)) {
                    healed++
                }
            }
        }
        return healed
    }
}
