package com.otium.desktop.beam

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.ConcurrentHashMap

@Serializable
internal data class TrustedBeamDevice(
    val deviceId: String,
    val deviceName: String,
    val tokenSha256: String,
    val pairedAtMs: Long
)

/**
 * Stores SHA-256 hashes of paired mobile device tokens so phones can reconnect
 * and send PDFs with one tap without re-typing a 6-digit PIN every session.
 */
internal class BeamTrustStore(
    private val file: File = File(System.getProperty("user.home"), ".otium-desktop/beam-trusted.json")
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
    private val secureRandom = SecureRandom()
    private val devices = ConcurrentHashMap<String, TrustedBeamDevice>()

    init {
        load()
    }

    private fun load() {
        if (!file.exists()) return
        runCatching {
            val list: List<TrustedBeamDevice> = json.decodeFromString(file.readText(Charsets.UTF_8))
            devices.clear()
            list.forEach { d ->
                if (d.deviceId.isNotBlank() && d.tokenSha256.length == 64) {
                    devices[d.deviceId] = d
                }
            }
        }
    }

    @Synchronized
    private fun save() {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(devices.values.toList()), Charsets.UTF_8)
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    fun issueToken(deviceId: String, deviceName: String): String {
        val cleanId = deviceId.trim().take(80).ifBlank { return "" }
        val cleanName = deviceName.trim().take(80).ifBlank { "Otium Android" }
        val rawBytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(rawBytes)
        val hash = sha256Hex(token)
        devices[cleanId] = TrustedBeamDevice(
            deviceId = cleanId,
            deviceName = cleanName,
            tokenSha256 = hash,
            pairedAtMs = System.currentTimeMillis()
        )
        save()
        return token
    }

    fun verifyToken(deviceId: String?, candidateToken: String?): Boolean {
        if (deviceId.isNullOrBlank() || candidateToken.isNullOrBlank()) return false
        val entry = devices[deviceId.trim()] ?: return false
        val candidateHash = sha256Hex(candidateToken.trim())
        return MessageDigest.isEqual(
            candidateHash.toByteArray(Charsets.UTF_8),
            entry.tokenSha256.toByteArray(Charsets.UTF_8)
        )
    }

    fun clearAll() {
        devices.clear()
        runCatching { if (file.exists()) file.delete() }
    }

    fun count(): Int = devices.size

    private fun sha256Hex(input: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
