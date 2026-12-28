package com.otium.desktop.update

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale
import java.util.Properties
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

data class DesktopUpdateInfo(
    val version: String,
    val notes: String,
    val downloadUrl: String,
    val sha256: String,
    val sizeBytes: Long
)

sealed interface DesktopUpdateState {
    data object Idle : DesktopUpdateState
    data object Checking : DesktopUpdateState
    data class UpToDate(val currentVersion: String) : DesktopUpdateState
    data class Available(val update: DesktopUpdateInfo) : DesktopUpdateState
    data class Downloading(val progress: Float, val downloadedMb: String, val totalMb: String) : DesktopUpdateState
    data class ReadyToInstall(val installerFile: File) : DesktopUpdateState
    data class Error(val message: String) : DesktopUpdateState
}

class DesktopUpdateManager {

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val feedUrl = "https://github.com/XRTM8/Otium-Mobile/releases/download/desktop-latest/latest-desktop.json"
    private val apiFallbackUrl = "https://api.github.com/repos/XRTM8/Otium-Mobile/releases?per_page=15"

    private val updatesDir = File(System.getProperty("user.home"), ".otium-desktop/updates").apply { mkdirs() }

    val currentVersion: String by lazy {
        runCatching {
            val stream = DesktopUpdateManager::class.java.classLoader.getResourceAsStream("version.properties")
            if (stream != null) {
                stream.use { input ->
                    Properties().apply { load(input) }.getProperty("version", "1.0.0")
                }
            } else "1.0.0"
        }.getOrDefault("1.0.0")
    }

    fun checkForUpdates(silentOnNetworkError: Boolean = true): Flow<DesktopUpdateState> = flow {
        if (!silentOnNetworkError) emit(DesktopUpdateState.Checking)
        try {
            val info = fetchFeed()
            if (info != null && isNewer(info.version, currentVersion)) {
                emit(DesktopUpdateState.Available(info))
            } else {
                emit(DesktopUpdateState.UpToDate(currentVersion))
            }
        } catch (e: Exception) {
            if (silentOnNetworkError) {
                emit(DesktopUpdateState.Idle)
            } else {
                emit(DesktopUpdateState.Error(e.localizedMessage ?: "Failed to check for updates"))
            }
        }
    }.flowOn(Dispatchers.IO)

    private val allowedDownloadHosts = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    private fun isTrustedDownloadUrl(url: String): Boolean {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return false
        if (!"https".equals(uri.scheme, ignoreCase = true)) return false
        val host = uri.host?.lowercase(Locale.ROOT) ?: return false
        return host in allowedDownloadHosts
    }

    fun downloadUpdate(update: DesktopUpdateInfo): Flow<DesktopUpdateState> = flow {
        if (!isTrustedDownloadUrl(update.downloadUrl)) {
            emit(DesktopUpdateState.Error("Untrusted update download URL"))
            return@flow
        }
        val safeVersion = update.version.replace(Regex("[^0-9A-Za-z._-]"), "").take(40).ifBlank { "latest" }
        val ext = if (update.downloadUrl.endsWith(".msi", ignoreCase = true)) ".msi" else ".exe"
        val targetFile = File(updatesDir, "Otium-Desktop-$safeVersion$ext")
        if (targetFile.exists()) targetFile.delete()

        val totalMb = String.format(Locale.US, "%.1f", update.sizeBytes.coerceAtLeast(1L) / (1024f * 1024f))
        emit(DesktopUpdateState.Downloading(0f, "0.0", totalMb))

        try {
            val request = Request.Builder().url(update.downloadUrl).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(DesktopUpdateState.Error("HTTP ${response.code}"))
                    return@flow
                }
                val body = response.body ?: run {
                    emit(DesktopUpdateState.Error("Empty response"))
                    return@flow
                }
                val contentLength = body.contentLength().takeIf { it > 0 } ?: update.sizeBytes
                val digest = MessageDigest.getInstance("SHA-256")
                var downloaded = 0L

                body.byteStream().use { input ->
                    FileOutputStream(targetFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            downloaded += read
                            val progress = if (contentLength > 0) (downloaded.toFloat() / contentLength).coerceIn(0f, 1f) else 0f
                            val dlMb = String.format(Locale.US, "%.1f", downloaded / (1024f * 1024f))
                            emit(DesktopUpdateState.Downloading(progress, dlMb, totalMb))
                        }
                    }
                }

                if (update.sha256.isBlank()) {
                    targetFile.delete()
                    emit(DesktopUpdateState.Error("Missing SHA-256 verification hash"))
                    return@flow
                }
                val actualHash = digest.digest().joinToString("") { "%02x".format(it) }
                if (!com.otium.shared.protocol.BeamSecurity.constantTimeEquals(
                        actualHash.lowercase(Locale.ROOT),
                        update.sha256.trim().lowercase(Locale.ROOT)
                    )
                ) {
                    targetFile.delete()
                    emit(DesktopUpdateState.Error("SHA-256 verification failed"))
                    return@flow
                }
                emit(DesktopUpdateState.ReadyToInstall(targetFile))
            }
        } catch (e: Exception) {
            targetFile.delete()
            emit(DesktopUpdateState.Error(e.localizedMessage ?: "Download failed"))
        }
    }.flowOn(Dispatchers.IO)

    fun installAndRestart(installerFile: File) {
        if (!installerFile.exists()) return
        if (!System.getProperty("os.name").lowercase().contains("win")) return
        val pid = ProcessHandle.current().pid()
        val exePath = ProcessHandle.current().info().command().orElse("")
        val isExe = installerFile.name.endsWith(".exe", ignoreCase = true)

        val safeInstallerPath = installerFile.absolutePath.replace("'", "''")
        val safeExePath = exePath.replace("'", "''")
        val scriptFile = File(updatesDir, "apply-update.ps1")
        val installCommand = if (isExe) {
            "Start-Process -FilePath '$safeInstallerPath' -ArgumentList '/passive','/norestart' -Wait"
        } else {
            "Start-Process -FilePath 'msiexec.exe' -ArgumentList '/i','\"$safeInstallerPath\"','/passive','/norestart' -Wait"
        }

        val relaunchBlock = if (exePath.endsWith("Otium Desktop.exe", ignoreCase = true) && File(exePath).exists()) {
            "Start-Process -FilePath '$safeExePath'"
        } else {
            ""
        }

        val safeScriptPath = scriptFile.absolutePath.replace("'", "''")
        scriptFile.writeText(
            """
            |while (Get-Process -Id $pid -ErrorAction SilentlyContinue) { Start-Sleep -Milliseconds 300 }
            |$installCommand
            |$relaunchBlock
            |Remove-Item -LiteralPath '$safeScriptPath' -Force -ErrorAction SilentlyContinue
            |""".trimMargin()
        )

        ProcessBuilder(
            "powershell.exe",
            "-NoProfile",
            "-ExecutionPolicy", "Bypass",
            "-WindowStyle", "Hidden",
            "-File", scriptFile.absolutePath
        ).start()

        exitProcess(0)
    }

    private fun fetchFeed(): DesktopUpdateInfo? {
        runCatching {
            val freshUrl = "$feedUrl?t=${System.currentTimeMillis()}"
            val req = Request.Builder()
                .url(freshUrl)
                .header("Cache-Control", "no-cache")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = Json.parseToJsonElement(resp.body?.string() ?: "").jsonObject
                    return DesktopUpdateInfo(
                        version = json["version"]?.jsonPrimitive?.content ?: return null,
                        notes = json["notes"]?.jsonPrimitive?.content ?: "",
                        downloadUrl = json["downloadUrl"]?.jsonPrimitive?.content ?: return null,
                        sha256 = json["sha256"]?.jsonPrimitive?.content ?: "",
                        sizeBytes = json["sizeBytes"]?.jsonPrimitive?.longOrNull ?: 0L
                    )
                }
            }
        }

        val req = Request.Builder()
            .url(apiFallbackUrl)
            .header("Accept", "application/vnd.github+json")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val releases = Json.parseToJsonElement(resp.body?.string() ?: "").jsonArray
            for (relElem in releases) {
                val json = relElem.jsonObject
                val rawTag = json["tag_name"]?.jsonPrimitive?.content ?: continue
                if (!rawTag.startsWith("desktop-v") && rawTag != "desktop-latest") continue
                val tag = rawTag.removePrefix("desktop-v").removePrefix("v")
                if (tag == "desktop-latest") continue
                val notes = json["body"]?.jsonPrimitive?.content ?: ""
                val assets = json["assets"]?.jsonArray ?: continue
                for (elem in assets) {
                    val asset = elem.jsonObject
                    val name = asset["name"]?.jsonPrimitive?.content ?: continue
                    if (name.endsWith(".exe", ignoreCase = true) || name.endsWith(".msi", ignoreCase = true)) {
                        val shaAssetUrl = assets.firstOrNull {
                            it.jsonObject["name"]?.jsonPrimitive?.content == "$name.sha256"
                        }?.jsonObject?.get("browser_download_url")?.jsonPrimitive?.content
                        val sha = if (!shaAssetUrl.isNullOrBlank()) fetchSha256Text(shaAssetUrl) else ""
                        if (sha.isNotBlank()) {
                            return DesktopUpdateInfo(
                                version = tag,
                                notes = notes,
                                downloadUrl = asset["browser_download_url"]?.jsonPrimitive?.content ?: continue,
                                sha256 = sha,
                                sizeBytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0L
                            )
                        }
                    }
                }
            }
        }
        return null
    }

    private fun fetchSha256Text(url: String): String = runCatching {
        client.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (res.isSuccessful) res.body?.string()?.trim()?.split(Regex("\\s+"))?.firstOrNull().orEmpty() else ""
        }
    }.getOrDefault("")

    internal fun isNewer(remote: String, local: String): Boolean =
        com.otium.shared.core.SemverUtils.isNewer(remote, local)
}
