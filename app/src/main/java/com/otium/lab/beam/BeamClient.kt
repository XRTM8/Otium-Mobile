package com.otium.lab.beam

import android.content.Context
import android.net.Uri
import com.otium.lab.library.util.DocumentExporter
import com.otium.shared.protocol.BEAM_PROTOCOL_VERSION
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamCompatibility
import com.otium.shared.protocol.BeamMessage
import com.otium.shared.protocol.BeamProtocolCompatibility
import com.otium.shared.protocol.BeamSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.BufferedSink
import java.io.File
import java.io.InputStream
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface BeamTransferState {
    data object Idle : BeamTransferState
    data class Uploading(
        val fileName: String,
        val bytesSent: Long,
        val totalBytes: Long
    ) : BeamTransferState {
        val progress: Float
            get() = if (totalBytes > 0L) (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else 0f
    }
    data class Success(val fileName: String) : BeamTransferState
    data class Error(val message: String) : BeamTransferState
}

class BeamClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _incoming = MutableSharedFlow<BeamMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<BeamMessage> = _incoming

    private val _transferState = MutableStateFlow<BeamTransferState>(BeamTransferState.Idle)
    val transferState: StateFlow<BeamTransferState> = _transferState

    @Volatile private var socket: WebSocket? = null
    @Volatile private var connectGeneration: Long = 0L

    @Volatile private var activeFingerprint: String = ""
    @Volatile private var pinnedClient: OkHttpClient? = null
    @Volatile private var pinnedClientFingerprint: String = ""

    private fun shutdownClient(target: OkHttpClient?) {
        if (target == null || target === client) return
        runCatching { target.dispatcher.executorService.shutdown() }
        runCatching { target.connectionPool.evictAll() }
    }

    private fun getClientForFingerprint(fingerprintSha256: String): OkHttpClient {
        if (fingerprintSha256.length != 64) return client
        val existing = pinnedClient
        if (existing != null && pinnedClientFingerprint.equals(fingerprintSha256, ignoreCase = true)) {
            return existing
        }
        val created = buildClient(fingerprintSha256)
        synchronized(this) {
            val prev = pinnedClient
            pinnedClient = created
            pinnedClientFingerprint = fingerprintSha256
            if (prev != null && prev !== created) shutdownClient(prev)
        }
        return created
    }

    private fun buildClient(fingerprintSha256: String): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
        if (fingerprintSha256.length == 64) {
            val trustManager = object : javax.net.ssl.X509TrustManager {
                override fun checkClientTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {}
                override fun checkServerTrusted(chain: Array<java.security.cert.X509Certificate>, authType: String) {
                    val leaf = chain.firstOrNull()
                        ?: throw java.security.cert.CertificateException("Empty server certificate chain")
                    val actualFp = MessageDigest.getInstance("SHA-256")
                        .digest(leaf.encoded)
                        .joinToString("") { "%02x".format(it) }
                    if (!BeamSecurity.matchesFingerprint(fingerprintSha256, actualFp)) {
                        throw java.security.cert.CertificateException("Beam TLS fingerprint mismatch")
                    }
                }
                override fun getAcceptedIssuers(): Array<java.security.cert.X509Certificate> = emptyArray()
            }
            val sslContext = javax.net.ssl.SSLContext.getInstance("TLS").apply {
                init(null, arrayOf<javax.net.ssl.TrustManager>(trustManager), java.security.SecureRandom())
            }
            builder.sslSocketFactory(sslContext.socketFactory, trustManager)
            builder.hostnameVerifier { _, _ -> true }
        }
        return builder.build()
    }

    fun connect(beamUri: String, deviceName: String = "Otium Android") {
        disconnect()
        val parsed = BeamSecurity.parseBeamUri(beamUri)
        val fp = parsed?.certFingerprintSha256.orEmpty()
        activeFingerprint = fp
        val isTls = fp.length == 64 || beamUri.startsWith("otium-beams://", ignoreCase = true)
        val wsUrl = beamUri
            .replace(Regex("^otium-beams://", RegexOption.IGNORE_CASE), "wss://")
            .replace(Regex("^otium-beam://", RegexOption.IGNORE_CASE), if (isTls) "wss://" else "ws://")
        val request = runCatching { Request.Builder().url(wsUrl).build() }.getOrElse {
            _connected.value = false
            return
        }
        val gen = ++connectGeneration
        val wsClient = if (isTls && fp.length == 64) getClientForFingerprint(fp) else client
        socket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (gen == connectGeneration) {
                    _connected.value = true
                }
                webSocket.send(BeamCodec.encode(BeamMessage.SessionHello(deviceName, BEAM_PROTOCOL_VERSION)))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (gen == connectGeneration) {
                    BeamCodec.decode(text)?.let { msg ->
                        if (msg is BeamMessage.SessionHello) {
                            when (BeamProtocolCompatibility.check(msg.protocolVersion)) {
                                BeamCompatibility.COMPATIBLE -> {}
                                BeamCompatibility.PEER_OUTDATED ->
                                    _transferState.value = BeamTransferState.Error(
                                        "Beam peer protocol v${msg.protocolVersion} is older than v$BEAM_PROTOCOL_VERSION; update Otium Desktop."
                                    )
                                BeamCompatibility.LOCAL_OUTDATED ->
                                    _transferState.value = BeamTransferState.Error(
                                        "Beam peer protocol v${msg.protocolVersion} is newer than v$BEAM_PROTOCOL_VERSION; update Otium Android."
                                    )
                            }
                        }
                        _incoming.tryEmit(msg)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (gen == connectGeneration) _connected.value = false
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (gen == connectGeneration) _connected.value = false
            }
        })
    }

    fun send(message: BeamMessage) {
        socket?.send(BeamCodec.encode(message))
    }

    fun disconnect() {
        connectGeneration++
        socket?.close(1000, "Disconnected")
        socket = null
        synchronized(this) {
            val prev = pinnedClient
            pinnedClient = null
            pinnedClientFingerprint = ""
            shutdownClient(prev)
        }
        _connected.value = false
    }

    fun resetTransferState() {
        _transferState.value = BeamTransferState.Idle
    }

    suspend fun uploadPdf(
        context: Context,
        ip: String,
        port: Int,
        pin: String,
        uri: Uri,
        title: String,
        lastPage: Int = 1,
        includeAnnotations: Boolean = true,
        certFingerprintSha256: String = "",
        deviceId: String = "",
        deviceToken: String = "",
        deviceName: String = "Otium Android",
        onTokenIssued: (String) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val annotatedTemp: File? = if (includeAnnotations) {
            runCatching { DocumentExporter.createAnnotatedCopyIfNeeded(context, uri, title) }.getOrNull()
        } else null
        var contentCopyTemp: File? = null

        try {
            val directFile: File? = when {
                annotatedTemp != null && annotatedTemp.exists() -> annotatedTemp
                uri.scheme == "file" -> File(uri.path ?: "").takeIf { it.exists() }
                else -> null
            }

            val md = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val uploadFile: File = if (directFile != null) {
                directFile.inputStream().use { src ->
                    val buf = ByteArray(65536)
                    while (true) {
                        val r = src.read(buf)
                        if (r <= 0) break
                        md.update(buf, 0, r)
                        totalBytes += r
                    }
                }
                directFile
            } else {
                val srcStream = context.contentResolver.openInputStream(uri) ?: run {
                    _transferState.value = BeamTransferState.Error("Cannot read PDF file")
                    return@withContext false
                }
                val tmp = File.createTempFile("beam_upload_", ".pdf", context.cacheDir)
                contentCopyTemp = tmp
                srcStream.use { src ->
                    tmp.outputStream().use { dst ->
                        val buf = ByteArray(65536)
                        while (true) {
                            val r = src.read(buf)
                            if (r <= 0) break
                            md.update(buf, 0, r)
                            dst.write(buf, 0, r)
                            totalBytes += r
                        }
                    }
                }
                tmp
            }

            if (totalBytes <= 0L) {
                _transferState.value = BeamTransferState.Error("Empty PDF file")
                return@withContext false
            }
            val sha256 = md.digest().joinToString("") { "%02x".format(it) }
            val safeName = (title.ifBlank { "document" }.removeSuffix(".pdf") + ".pdf")
            val encodedName = URLEncoder.encode(safeName, "UTF-8")

            _transferState.value = BeamTransferState.Uploading(safeName, 0L, totalBytes)

            val body = object : RequestBody() {
                override fun contentType() = "application/pdf".toMediaType()
                override fun contentLength(): Long = totalBytes
                override fun writeTo(sink: BufferedSink) {
                    uploadFile.inputStream().use { src ->
                        val buf = ByteArray(65536)
                        var sent = 0L
                        var lastEmitBytes = 0L
                        while (true) {
                            val r = src.read(buf)
                            if (r <= 0) break
                            sink.write(buf, 0, r)
                            sent += r
                            if (sent - lastEmitBytes >= 262_144L || sent == totalBytes) {
                                _transferState.value = BeamTransferState.Uploading(safeName, sent, totalBytes)
                                lastEmitBytes = sent
                            }
                        }
                    }
                }
            }

            val fp = BeamSecurity.normalizeFingerprint(certFingerprintSha256).ifEmpty { activeFingerprint }
            val scheme = if (fp.length == 64) "https" else "http"
            val httpClient = if (fp.length == 64) getClientForFingerprint(fp) else client
            val reqBuilder = Request.Builder()
                .url("$scheme://$ip:$port/beam/upload")
                .header("X-File-Name", encodedName)
                .header("X-File-Sha256", sha256)
                .header("X-Last-Page", lastPage.coerceAtLeast(1).toString())
                .post(body)
            if (pin.isNotBlank()) reqBuilder.header("X-Beam-Pin", sanitizeHeaderValue(pin))
            if (deviceId.isNotBlank()) reqBuilder.header("X-Beam-Device-Id", sanitizeHeaderValue(deviceId))
            if (deviceToken.isNotBlank()) reqBuilder.header("X-Beam-Token", sanitizeHeaderValue(deviceToken))
            val safeDeviceName = sanitizeHeaderValue(deviceName)
            if (safeDeviceName.isNotBlank()) reqBuilder.header("X-Beam-Device-Name", safeDeviceName)
            val req = reqBuilder.build()

            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    resp.header("X-Beam-Token")?.trim()?.takeIf { it.isNotBlank() }?.let(onTokenIssued)
                    _transferState.value = BeamTransferState.Success(safeName)
                    true
                } else {
                    val err = if (resp.code == 401) "Invalid PIN (401)" else "HTTP ${resp.code}"
                    _transferState.value = BeamTransferState.Error(err)
                    false
                }
            }
        } catch (e: Exception) {
            _transferState.value = BeamTransferState.Error(e.localizedMessage ?: "Transfer failed")
            false
        } finally {
            annotatedTemp?.delete()
            contentCopyTemp?.delete()
        }
    }

    private fun sanitizeHeaderValue(raw: String): String =
        raw.trim().filter { it.code in 0x20..0x7E }

    suspend fun downloadOfferedPdf(
        context: Context,
        ip: String,
        port: Int,
        pin: String,
        offer: BeamMessage.FileOffer
    ): File? = withContext(Dispatchers.IO) {
        try {
            val encodedId = URLEncoder.encode(offer.docId, "UTF-8")
            val fp = activeFingerprint
            val scheme = if (fp.length == 64) "https" else "http"
            val httpClient = if (fp.length == 64) getClientForFingerprint(fp) else client
            val req = Request.Builder()
                .url("$scheme://$ip:$port/beam/download?docId=$encodedId")
                .header("X-Beam-Pin", pin.trim())
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    val err = if (resp.code == 401) "Invalid PIN (401)" else "HTTP ${resp.code}"
                    _transferState.value = BeamTransferState.Error(err)
                    return@withContext null
                }
                val body = resp.body ?: run {
                    _transferState.value = BeamTransferState.Error("Empty response body")
                    return@withContext null
                }
                val expectedSha = resp.header("X-File-Sha256")?.trim()?.lowercase().orEmpty()
                val outDir = File(context.filesDir, "imported").apply { mkdirs() }
                val safeName = offer.title
                    .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                    .trim()
                    .trim('.')
                    .take(120)
                    .ifBlank { "document" }
                val stamp = System.currentTimeMillis()
                val partialFile = File(outDir, "${safeName}_$stamp.pdf.partial")
                val outFile = File(outDir, "${safeName}_$stamp.pdf")
                val md = MessageDigest.getInstance("SHA-256")
                try {
                    body.byteStream().use { src ->
                        partialFile.outputStream().use { dst ->
                            val buf = ByteArray(65536)
                            while (true) {
                                val r = src.read(buf)
                                if (r <= 0) break
                                md.update(buf, 0, r)
                                dst.write(buf, 0, r)
                            }
                        }
                    }
                    if (expectedSha.length != 64) {
                        partialFile.delete()
                        _transferState.value = BeamTransferState.Error("Missing SHA-256 checksum header")
                        return@withContext null
                    }
                    val actualSha = md.digest().joinToString("") { "%02x".format(it) }
                    if (!BeamSecurity.constantTimeEquals(actualSha.lowercase(), expectedSha)) {
                        partialFile.delete()
                        _transferState.value = BeamTransferState.Error("SHA-256 checksum mismatch")
                        return@withContext null
                    }
                    if (!partialFile.renameTo(outFile)) {
                        partialFile.copyTo(outFile, overwrite = true)
                        partialFile.delete()
                    }
                    _transferState.value = BeamTransferState.Success("$safeName.pdf")
                    outFile
                } catch (e: Exception) {
                    partialFile.delete()
                    throw e
                }
            }
        } catch (e: Exception) {
            _transferState.value = BeamTransferState.Error(e.localizedMessage ?: "Download failed")
            null
        }
    }
}
