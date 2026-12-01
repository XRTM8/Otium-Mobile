package com.otium.lab.library.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

object DocumentImportHelper {

    private const val IMPORTED_DIR = "imported"
    private const val SCANS_DIR = "scans"

    fun isManagedLocalFile(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "file") return false
        val path = uri.path ?: return false
        val file = File(path)
        val scansRoot = File(context.filesDir, SCANS_DIR).absolutePath
        val importedRoot = File(context.filesDir, IMPORTED_DIR).absolutePath
        return file.absolutePath.startsWith(scansRoot) || file.absolutePath.startsWith(importedRoot)
    }

    fun hasPersistablePermission(context: Context, uri: Uri): Boolean {
        if (uri.scheme != "content") return false
        return runCatching {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    /**
     * Ensures external content:// URIs that do not grant persistable permissions
     * (e.g. WhatsApp, Telegram, File Managers) are copied into app-private storage
     * so reopening from the Library never fails with SecurityException.
     */
    fun resolveOrImportUri(context: Context, uri: Uri, resolvedTitle: String): Uri {
        if (uri.scheme == "file") return uri
        if (uri.scheme != "content") return uri

        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        if (hasPersistablePermission(context, uri)) {
            return uri
        }

        return copyToPrivateStorage(context, uri, resolvedTitle) ?: uri
    }

    private fun copyToPrivateStorage(context: Context, uri: Uri, title: String): Uri? {
        val importedDir = File(context.filesDir, IMPORTED_DIR).apply { if (!exists()) mkdirs() }
        val tempFile = File(importedDir, ".tmp_${System.nanoTime()}.pdf")
        return try {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(16 * 1024)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(tempFile).use { output ->
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                    }
                }
            } ?: return null

            if (!tempFile.exists() || tempFile.length() == 0L) {
                tempFile.delete()
                return null
            }

            val shortHash = digest.digest().take(6).joinToString("") { "%02x".format(it) }
            val safeBase = title.replace(Regex("[^a-zA-Z0-9_\\-\\u0600-\\u06FF]"), "_")
                .trim('_')
                .ifBlank { "document" }
            val targetFile = File(importedDir, "${safeBase}_$shortHash.pdf")
            if (targetFile.exists()) {
                tempFile.delete()
            } else if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            Uri.fromFile(targetFile)
        } catch (_: Exception) {
            tempFile.delete()
            null
        }
    }
}
