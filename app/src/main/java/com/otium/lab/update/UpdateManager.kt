package com.otium.lab.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.otium.lab.BuildConfig
import com.otium.lab.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val update: UpdateInfo) : UpdateState
    data class Downloading(val progress: Float, val downloadedMb: String, val totalMb: String) : UpdateState
    data class ReadyToInstall(val file: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

class UpdateManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val feedUrl = "https://github.com/XRTM8/Otium-Mobile/releases/latest/download/latest.json"
    private val apiFallbackUrl = "https://api.github.com/repos/XRTM8/Otium-Mobile/releases/latest"

    private fun updateApkFile(): File {
        val dir = File(context.cacheDir, "updates").apply { if (!exists()) mkdirs() }
        return File(dir, "Otium-update.apk")
    }

    fun cleanupStaleUpdateApk() {
        runCatching {
            val legacy = File(context.cacheDir, "Otium-update.apk")
            if (legacy.exists()) legacy.delete()
            val apk = updateApkFile()
            if (apk.exists()) apk.delete()
        }
    }

    fun checkForUpdates(silentOnNetworkError: Boolean = true): Flow<UpdateState> = flow {
        if (!silentOnNetworkError) emit(UpdateState.Checking)
        val current = BuildConfig.VERSION_NAME

        try {
            val updateInfo = fetchFeed()
            if (updateInfo != null && isNewer(updateInfo.version, current)) {
                emit(UpdateState.Available(updateInfo))
            } else {
                emit(UpdateState.UpToDate(current))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            if (silentOnNetworkError) {
                emit(UpdateState.Idle)
            } else {
                emit(UpdateState.Error(e.localizedMessage ?: context.getString(R.string.update_check_failed)))
            }
        }
    }.flowOn(Dispatchers.IO)

    fun downloadUpdate(update: UpdateInfo): Flow<UpdateState> = flow {
        if (!isTrustedDownloadUrl(update.downloadUrl)) {
            emit(UpdateState.Error(context.getString(R.string.update_download_error)))
            return@flow
        }
        if (update.sha256.isBlank()) {
            emit(UpdateState.Error(context.getString(R.string.update_hash_missing)))
            return@flow
        }

        val totalStrInit = String.format(Locale.US, "%.1f", update.sizeBytes / (1024f * 1024f))
        emit(UpdateState.Downloading(0f, "0.0", totalStrInit))

        val apkFile = updateApkFile()
        if (apkFile.exists()) apkFile.delete()

        try {
            val request = Request.Builder().url(update.downloadUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(UpdateState.Error(context.getString(R.string.update_download_failed_code, response.code)))
                    return@flow
                }

                val body = response.body ?: throw IllegalStateException("Empty response body")
                val totalBytes = if (update.sizeBytes > 0) update.sizeBytes else body.contentLength()
                var downloaded = 0L
                var lastEmitTime = 0L

                val digest = MessageDigest.getInstance("SHA-256")
                val buffer = ByteArray(8192)

                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        var bytesRead: Int
                        while (input.read(buffer).also { bytesRead = it } != -1) {
                            output.write(buffer, 0, bytesRead)
                            digest.update(buffer, 0, bytesRead)
                            downloaded += bytesRead

                            val now = System.currentTimeMillis()
                            if (now - lastEmitTime >= 150L || (totalBytes > 0 && downloaded >= totalBytes)) {
                                lastEmitTime = now
                                val progress = if (totalBytes > 0) (downloaded.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f
                                val downMb = String.format(Locale.US, "%.1f", downloaded / (1024f * 1024f))
                                val totMb = String.format(Locale.US, "%.1f", totalBytes.coerceAtLeast(downloaded) / (1024f * 1024f))
                                emit(UpdateState.Downloading(progress, downMb, totMb))
                            }
                        }
                    }
                }

                val computedHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!computedHash.equals(update.sha256.trim(), ignoreCase = true)) {
                    apkFile.delete()
                    emit(UpdateState.Error(context.getString(R.string.update_hash_mismatch)))
                    return@flow
                }

                if (!verifyApkSignatureMatchesInstalled(apkFile)) {
                    apkFile.delete()
                    emit(UpdateState.Error(context.getString(R.string.update_signature_mismatch)))
                    return@flow
                }
            }

            emit(UpdateState.ReadyToInstall(apkFile))
        } catch (e: Exception) {
            apkFile.delete()
            emit(UpdateState.Error(e.localizedMessage ?: context.getString(R.string.update_download_error)))
        }
    }.flowOn(Dispatchers.IO)

    private fun verifyApkSignatureMatchesInstalled(apkFile: File): Boolean {
        return try {
            val pm = context.packageManager
            val installedCerts = getCertDigests(pm, context.packageName, isArchive = false, filePath = null)
            val archiveCerts = getCertDigests(pm, context.packageName, isArchive = true, filePath = apkFile.absolutePath)
            installedCerts.isNotEmpty() && archiveCerts.isNotEmpty() && installedCerts.any { it in archiveCerts }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun getCertDigests(pm: PackageManager, pkg: String, isArchive: Boolean, filePath: String?): Set<String> {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        val pkgInfo = if (isArchive && filePath != null) {
            pm.getPackageArchiveInfo(filePath, flags)
        } else {
            pm.getPackageInfo(pkg, flags)
        } ?: return emptySet()

        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners
        } else {
            pkgInfo.signatures
        } ?: return emptySet()

        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.reset()
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun installApk(file: File): Boolean {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                if (!context.packageManager.canRequestPackageInstalls()) {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.update_unknown_sources_hint),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    val settingsIntent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                        data = android.net.Uri.parse("package:${context.packageName}")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    return false
                }
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            return true
        } catch (_: Exception) {
            android.widget.Toast.makeText(context, context.getString(R.string.update_installer_error), android.widget.Toast.LENGTH_SHORT).show()
            return false
        }
    }

    private fun fetchFeed(): UpdateInfo? {
        val is64Bit = Build.SUPPORTED_ABIS.contains("arm64-v8a")

        var lastError: Exception? = null
        // Tier 1: Static latest.json (zero GitHub API rate limits)
        try {
            val req = Request.Builder().url(feedUrl).build()
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful && res.body != null) {
                    parseLatestJson(res.body!!.string(), is64Bit)?.let { return it }
                }
            }
        } catch (e: Exception) {
            lastError = e
        }

        // Tier 2: GitHub Releases API fallback with mandatory .sha256 asset resolution
        try {
            val apiReq = Request.Builder()
                .url(apiFallbackUrl)
                .header("Accept", "application/vnd.github.v3+json")
                .build()

            client.newCall(apiReq).execute().use { res ->
                if (res.isSuccessful && res.body != null) {
                    val json = JSONObject(res.body!!.string())
                    val tag = json.getString("tag_name").removePrefix("v").trim()
                    val notes = json.optString("body", "")
                    val assetsArray = json.optJSONArray("assets") ?: return null

                    var downloadUrl = ""
                    var assetName = ""
                    var size = 0L

                    for (i in 0 until assetsArray.length()) {
                        val asset = assetsArray.getJSONObject(i)
                        val name = asset.getString("name")
                        if (is64Bit && name.contains("arm64-v8a", ignoreCase = true) && name.endsWith(".apk")) {
                            downloadUrl = asset.getString("browser_download_url")
                            assetName = name
                            size = asset.optLong("size", 0L)
                            break
                        } else if (name.contains("universal", ignoreCase = true) && name.endsWith(".apk")) {
                            downloadUrl = asset.getString("browser_download_url")
                            assetName = name
                            size = asset.optLong("size", 0L)
                        }
                    }

                    if (downloadUrl.isNotBlank()) {
                        var shaUrl = ""
                        for (i in 0 until assetsArray.length()) {
                            val asset = assetsArray.getJSONObject(i)
                            if (asset.getString("name") == "$assetName.sha256") {
                                shaUrl = asset.getString("browser_download_url")
                                break
                            }
                        }
                        val sha256 = if (shaUrl.isNotBlank()) fetchSha256Text(shaUrl) else ""
                        if (sha256.isNotBlank()) {
                            return UpdateInfo(
                                version = tag,
                                notes = notes,
                                downloadUrl = downloadUrl,
                                sha256 = sha256,
                                sizeBytes = size
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            lastError = e
        }

        if (lastError != null) throw lastError
        return null
    }

    private fun fetchSha256Text(url: String): String {
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { res ->
                if (res.isSuccessful && res.body != null) {
                    res.body!!.string().trim().split(Regex("\\s+")).firstOrNull().orEmpty()
                } else ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    companion object {
        private val allowedDownloadHosts = setOf(
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com"
        )

        internal fun isTrustedDownloadUrl(url: String): Boolean {
            val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
            if (!"https".equals(uri.scheme, ignoreCase = true)) return false
            val host = uri.host?.lowercase(Locale.ROOT) ?: return false
            return host in allowedDownloadHosts
        }

        internal fun parseLatestJson(rawJson: String, preferArm64: Boolean): UpdateInfo? {
            return try {
                val json = JSONObject(rawJson)
                val version = json.getString("version").removePrefix("v").trim()
                val notes = json.optString("notes", "")
                val assets = json.optJSONObject("assets") ?: return null

                val chosenAsset = if (preferArm64 && assets.has("androidArm64")) {
                    assets.getJSONObject("androidArm64")
                } else if (assets.has("androidUniversal")) {
                    assets.getJSONObject("androidUniversal")
                } else {
                    assets.optJSONObject("androidApk")
                } ?: return null

                val sha = chosenAsset.optString("sha256", "").trim()
                val url = chosenAsset.optString("url", "").trim()
                if (url.isBlank() || sha.isBlank()) return null

                UpdateInfo(
                    version = version,
                    notes = notes,
                    downloadUrl = url,
                    sha256 = sha,
                    sizeBytes = chosenAsset.optLong("size", 0L)
                )
            } catch (_: Exception) {
                null
            }
        }

        internal fun isNewer(candidate: String, current: String): Boolean {
            val candParts = candidate.split("-")[0].split(".").map { it.toIntOrNull() ?: 0 }
            val currParts = current.split("-")[0].split(".").map { it.toIntOrNull() ?: 0 }

            for (i in 0 until maxOf(candParts.size, currParts.size)) {
                val c = candParts.getOrElse(i) { 0 }
                val cur = currParts.getOrElse(i) { 0 }
                if (c > cur) return true
                if (c < cur) return false
            }
            return false
        }
    }
}
