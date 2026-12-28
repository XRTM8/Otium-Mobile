package com.otium.shared.protocol

data class BeamEndpoint(
    val host: String,
    val port: Int,
    val pin: String = "",
    val certFingerprintSha256: String = ""
)

object BeamSecurity {
    fun normalizeFingerprint(raw: String): String =
        raw.trim().lowercase().replace(":", "").replace(" ", "")

    /**
     * Constant-time string comparison to avoid timing side channels when verifying
     * session PINs or SHA-256 certificate fingerprints.
     */
    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun isHex(s: String): Boolean =
        s.all { it in '0'..'9' || it in 'a'..'f' }

    fun matchesFingerprint(expectedHex: String, actualHex: String): Boolean {
        val normExpected = normalizeFingerprint(expectedHex)
        val normActual = normalizeFingerprint(actualHex)
        if (normExpected.length != 64 || normActual.length != 64) return false
        if (!isHex(normExpected) || !isHex(normActual)) return false
        return constantTimeEquals(normExpected, normActual)
    }

    fun parseBeamUri(uri: String): BeamEndpoint? {
        val trimmed = uri.trim()
        val schemeRemoved = when {
            trimmed.startsWith("otium-beam://", ignoreCase = true) -> trimmed.substring(13)
            trimmed.startsWith("otium-beams://", ignoreCase = true) -> trimmed.substring(14)
            else -> return null
        }
        val parts = schemeRemoved.split("?", limit = 2)
        val hostPort = parts[0].substringBefore('/').trimEnd('/')
        val colonIdx = hostPort.lastIndexOf(':')
        if (colonIdx <= 0 || colonIdx == hostPort.lastIndex) return null
        val host = hostPort.substring(0, colonIdx).trim()
        val port = hostPort.substring(colonIdx + 1).toIntOrNull() ?: return null
        if (host.isEmpty() || port !in 1..65535) return null

        var pin = ""
        var fp = ""
        if (parts.size == 2) {
            for (pair in parts[1].split("&")) {
                val kv = pair.split("=", limit = 2)
                if (kv.size != 2) continue
                when (kv[0].lowercase()) {
                    "pin" -> pin = kv[1].trim()
                    "fp" -> fp = normalizeFingerprint(kv[1])
                }
            }
        }
        return BeamEndpoint(host = host, port = port, pin = pin, certFingerprintSha256 = fp)
    }
}
