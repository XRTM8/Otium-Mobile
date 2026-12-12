package com.otium.lab.beam

import android.content.Context
import android.net.Uri
import com.otium.lab.library.util.DocumentExporter
import com.otium.shared.protocol.BEAM_PROTOCOL_VERSION
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamMessage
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

    private var socket: WebSocket? = null

    fun connect(beamUri: String, deviceName: String = "Otium Android") {
        disconnect()
        val wsUrl = beamUri.replace("otium-beam://", "ws://")
        val request = Request.Builder().url(wsUrl).build()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _connected.value = true
                webSocket.send(BeamCodec.encode(BeamMessage.SessionHello(deviceName, BEAM_PROTOCOL_VERSION)))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                BeamCodec.decode(text)?.let { _incoming.tryEmit(it) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _connected.value = false
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _connected.value = false
            }
        })
    }

    fun send(message: BeamMessage) {
        socket?.send(BeamCodec.encode(message))
    }

    fun disconnect() {
        socket?.close(1000, "Disconnected")
        socket = null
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
        includeAnnotations: Boolean = true
    ): Boolean = withContext(Dispatchers.IO) {
        val annotatedTemp: File? = if (includeAnnotations) {
            runCatching { DocumentExporter.createAnnotatedCopyIfNeeded(context, uri, title) }.getOrNull()
        } else null

        try {
            fun openStream(): InputStream? = when {
                annotatedTemp != null && annotatedTemp.exists() -> annotatedTemp.inputStream()
                uri.scheme == "file" -> File(uri.path ?: "").takeIf { it.exists() }?.inputStream()
                else -> context.contentResolver.openInputStream(uri)
            }

            val md = MessageDigest.getInstance("SHA-256")
            var totalBytes = 0L
            val hashStream = openStream() ?: run {
                _transferState.value = BeamTransferState.Error("Cannot read PDF file")
                return@withContext false
            }
            hashStream.use { src ->
                val buf = ByteArray(65536)
                while (true) {
                    val r = src.read(buf)
                    if (r <= 0) break
                    md.update(buf, 0, r)
                    totalBytes += r
                }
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
                    val stream = openStream() ?: error("Stream unavailable")
                    stream.use { src ->
                        val buf = ByteArray(65536)
                        var sent = 0L
                        while (true) {
                            val r = src.read(buf)
                            if (r <= 0) break
                            sink.write(buf, 0, r)
                            sent += r
                            _transferState.value = BeamTransferState.Uploading(safeName, sent, totalBytes)
                        }
                    }
                }
            }

            val req = Request.Builder()
                .url("http://$ip:$port/beam/upload")
                .header("X-Beam-Pin", pin.trim())
                .header("X-File-Name", encodedName)
                .header("X-File-Sha256", sha256)
                .header("X-Last-Page", lastPage.coerceAtLeast(1).toString())
                .post(body)
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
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
        }
    }

    suspend fun downloadOfferedPdf(
        context: Context,
        ip: String,
        port: Int,
        pin: String,
        offer: BeamMessage.FileOffer
    ): File? = withContext(Dispatchers.IO) {
        runCatching {
            val encodedId = URLEncoder.encode(offer.docId, "UTF-8")
            val req = Request.Builder()
                .url("http://$ip:$port/beam/download?docId=$encodedId")
                .header("X-Beam-Pin", pin.trim())
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body ?: return@withContext null
                val outDir = File(context.filesDir, "imported").apply { mkdirs() }
                val safeName = offer.title.replace(Regex("""[\\/:*?"<>|]"""), "_").ifBlank { "document" }
                val outFile = File(outDir, "${safeName}_${System.currentTimeMillis()}.pdf")
                body.byteStream().use { src ->
                    outFile.outputStream().use { dst -> src.copyTo(dst) }
                }
                outFile
            }
        }.getOrNull()
    }
}
