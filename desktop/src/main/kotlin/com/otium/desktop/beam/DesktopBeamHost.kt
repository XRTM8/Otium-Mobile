package com.otium.desktop.beam

import com.otium.shared.protocol.BEAM_PROTOCOL_VERSION
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamCompatibility
import com.otium.shared.protocol.BeamMessage
import com.otium.shared.protocol.BeamProtocolCompatibility
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList

data class BeamReceivedFile(
    val file: File,
    val title: String,
    val lastPage: Int = 1
)

data class BeamHostStatus(
    val running: Boolean = false,
    val hostIp: String = "127.0.0.1",
    val port: Int = 8765,
    val connectedClients: Int = 0,
    val trustedDeviceCount: Int = 0,
    val pin: String = "",
    val certFingerprintSha256: String = "",
    val compatibilityWarning: String = ""
) {
    val beamUri: String
        get() {
            val scheme = if (certFingerprintSha256.isNotBlank()) "otium-beams" else "otium-beam"
            val params = buildList {
                if (pin.isNotBlank()) add("pin=$pin")
                if (certFingerprintSha256.isNotBlank()) add("fp=$certFingerprintSha256")
            }
            return if (params.isNotEmpty()) "$scheme://$hostIp:$port?${params.joinToString("&")}" else "$scheme://$hostIp:$port"
        }
}

class DesktopBeamHost(private val scope: CoroutineScope) {
    private val _status = MutableStateFlow(BeamHostStatus())
    val status: StateFlow<BeamHostStatus> = _status

    private val _incoming = MutableSharedFlow<BeamMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<BeamMessage> = _incoming

    private val _incomingFiles = MutableSharedFlow<BeamReceivedFile>(extraBufferCapacity = 16)
    val incomingFiles: SharedFlow<BeamReceivedFile> = _incomingFiles

    private var serverSocket: ServerSocket? = null
    private val discoveryService = BeamDiscoveryService(scope)
    private var acceptJob: Job? = null
    private val clients = CopyOnWriteArrayList<OutputStream>()
    private val clientSockets = CopyOnWriteArrayList<Socket>()
    private val offeredFiles = java.util.concurrent.ConcurrentHashMap<String, File>()
    private val inboxDir = File(System.getProperty("user.home"), ".otium-desktop/beam-inbox").apply { mkdirs() }
    private val trustStore = BeamTrustStore()
    private val starting = java.util.concurrent.atomic.AtomicBoolean(false)
    private val failedPinAttempts = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Long>>()

    private val secureRandom = SecureRandom()

    private fun generatePin(): String = (100000 + secureRandom.nextInt(900000)).toString()

    private fun pinMatches(candidate: String?, expected: String): Boolean {
        if (expected.isBlank()) return true
        if (candidate == null) return false
        return MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            expected.toByteArray(Charsets.UTF_8)
        )
    }

    private fun computeFileSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { src ->
            val buf = ByteArray(65536)
            while (true) {
                val r = src.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun isPinRateLimited(remoteAddr: String): Boolean {
        val entry = failedPinAttempts[remoteAddr] ?: return false
        val (count, untilMs) = entry
        if (System.currentTimeMillis() > untilMs) {
            failedPinAttempts.remove(remoteAddr)
            return false
        }
        return count >= 5
    }

    private fun recordPinFailure(remoteAddr: String) {
        val now = System.currentTimeMillis()
        val current = failedPinAttempts[remoteAddr]
        val nextCount = if (current == null || now > current.second) 1 else current.first + 1
        failedPinAttempts[remoteAddr] = nextCount to (now + 60_000L)
    }

    private fun clearPinFailures(remoteAddr: String) {
        failedPinAttempts.remove(remoteAddr)
    }

    fun revokeAllTrustedDevices() {
        trustStore.clearAll()
        if (_status.value.running) {
            _status.value = _status.value.copy(trustedDeviceCount = 0)
        }
    }

    fun offerFile(docId: String, file: File, title: String, lastPage: Int) {
        if (!file.exists()) return
        offeredFiles[docId] = file
        broadcast(BeamMessage.FileOffer(docId = docId, title = title, fileSize = file.length(), lastPage = lastPage))
    }

    fun start(preferredPort: Int = 8765, enableTls: Boolean = true) {
        if (!starting.compareAndSet(false, true)) return
        if (_status.value.running) {
            starting.set(false)
            return
        }
        val sessionPin = generatePin()
        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val tlsSession = if (enableTls) BeamTlsFactory.createEphemeralSession() else null
                val server: ServerSocket = if (tlsSession != null) {
                    val ssf = tlsSession.sslContext.serverSocketFactory
                    runCatching { ssf.createServerSocket(preferredPort) }.getOrElse { ssf.createServerSocket(0) }
                } else {
                    runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
                }
                serverSocket = server
                val ip = BeamDiscoveryService.resolveLanIp()
                _status.value = BeamHostStatus(
                    running = true,
                    hostIp = ip,
                    port = server.localPort,
                    connectedClients = 0,
                    trustedDeviceCount = trustStore.count(),
                    pin = sessionPin,
                    certFingerprintSha256 = tlsSession?.fingerprintSha256.orEmpty()
                )

                while (isActive && !server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    if (clientSockets.size >= 32) {
                        runCatching { socket.close() }
                        continue
                    }
                    launch { handleClient(socket, sessionPin) }
                }
            } finally {
                starting.set(false)
            }
        }
        discoveryService.start(
            preferredPortSupplier = { serverSocket?.localPort ?: preferredPort },
            fingerprintSupplier = { _status.value.certFingerprintSha256 }
        )
    }

    fun stop() {
        starting.set(false)
        acceptJob?.cancel()
        acceptJob = null
        discoveryService.stop()
        runCatching { serverSocket?.close() }
        serverSocket = null
        clientSockets.forEach { runCatching { it.close() } }
        clientSockets.clear()
        clients.clear()
        offeredFiles.clear()
        failedPinAttempts.clear()
        _status.value = BeamHostStatus(running = false)
    }

    fun broadcast(message: BeamMessage) {
        val payload = BeamCodec.encode(message).toByteArray(Charsets.UTF_8)
        val frame = BeamWebSocketFraming.encodeFrame(0x81, payload)
        scope.launch(Dispatchers.IO) {
            val dead = mutableListOf<OutputStream>()
            for (out in clients) {
                val ok = runCatching {
                    synchronized(out) {
                        out.write(frame)
                        out.flush()
                    }
                }.isSuccess
                if (!ok) dead.add(out)
            }
            if (dead.isNotEmpty()) {
                clients.removeAll(dead.toSet())
                if (_status.value.running) {
                    _status.value = _status.value.copy(connectedClients = clients.size)
                }
            }
        }
    }

    private suspend fun handleClient(socket: Socket, expectedPin: String) {
        var clientOut: OutputStream? = null
        clientSockets.add(socket)
        try {
            runCatching { socket.soTimeout = 15_000 }
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val headerRaw = readHttpHeader(input) ?: return
            val requestLine = headerRaw.lineSequence().firstOrNull().orEmpty()

            val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
            if (requestLine.startsWith("POST /beam/upload", ignoreCase = true)) {
                handleHttpUpload(requestLine, headerRaw, input, output, expectedPin, remoteIp)
                return
            }
            if (requestLine.startsWith("GET /beam/download", ignoreCase = true)) {
                handleHttpDownload(requestLine, headerRaw, output, expectedPin, remoteIp)
                return
            }

            val key = Regex("""Sec-WebSocket-Key:\s*(.+)\r?\n""", RegexOption.IGNORE_CASE)
                .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()
            if (key == null) {
                output.write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                output.flush()
                return
            }
            if (expectedPin.isNotBlank()) {
                if (isPinRateLimited(remoteIp)) {
                    output.write("HTTP/1.1 429 Too Many Requests\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    output.flush()
                    return
                }
                val pinMatch = Regex("""[?&]pin=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
                if (!pinMatches(pinMatch, expectedPin)) {
                    recordPinFailure(remoteIp)
                    output.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    output.flush()
                    return
                }
                clearPinFailures(remoteIp)
            }
            val accept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
            )
            val response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n"
            output.write(response.toByteArray(Charsets.US_ASCII))
            output.flush()
            runCatching { socket.soTimeout = 0 }

            clientOut = output
            clients.add(output)
            _status.value = _status.value.copy(connectedClients = clients.size)

            val helloFrame = encodeFrame(0x81, BeamCodec.encode(BeamMessage.SessionHello("Otium Desktop", BEAM_PROTOCOL_VERSION)).toByteArray(Charsets.UTF_8))
            synchronized(output) {
                output.write(helloFrame)
                output.flush()
            }

            while (!socket.isClosed) {
                val text = readTextFrame(input, output) ?: break
                BeamCodec.decode(text)?.let { msg ->
                    if (msg is BeamMessage.SessionHello) {
                        when (BeamProtocolCompatibility.check(msg.protocolVersion)) {
                            BeamCompatibility.COMPATIBLE -> {
                                if (_status.value.running && _status.value.compatibilityWarning.isNotEmpty()) {
                                    _status.value = _status.value.copy(compatibilityWarning = "")
                                }
                            }
                            BeamCompatibility.PEER_OUTDATED -> {
                                val warn = "Beam peer protocol v${msg.protocolVersion} is older than v$BEAM_PROTOCOL_VERSION; update Otium Android."
                                System.err.println("DesktopBeamHost: $warn")
                                if (_status.value.running) _status.value = _status.value.copy(compatibilityWarning = warn)
                            }
                            BeamCompatibility.LOCAL_OUTDATED -> {
                                val warn = "Beam peer protocol v${msg.protocolVersion} is newer than v$BEAM_PROTOCOL_VERSION; update Otium Desktop."
                                System.err.println("DesktopBeamHost: $warn")
                                if (_status.value.running) _status.value = _status.value.copy(compatibilityWarning = warn)
                            }
                        }
                    }
                    _incoming.emit(msg)
                }
            }
        } catch (e: Exception) {
            System.err.println("DesktopBeamHost client error: ${e.message}")
        } finally {
            clientOut?.let { clients.remove(it) }
            clientSockets.remove(socket)
            if (_status.value.running) {
                _status.value = _status.value.copy(connectedClients = clients.size)
            }
            runCatching { socket.close() }
        }
    }

    private fun isAuthorized(
        headerVal: (String) -> String?,
        requestLine: String,
        expectedPin: String
    ): Pair<Boolean, String?> {
        val deviceId = headerVal("X-Beam-Device-Id")?.trim()
        val token = headerVal("X-Beam-Token")?.trim()
        if (!deviceId.isNullOrBlank() && !token.isNullOrBlank() && trustStore.verifyToken(deviceId, token)) {
            return true to null
        }
        val reqPin = headerVal("X-Beam-Pin")
            ?: Regex("""[?&]pin=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
        if (pinMatches(reqPin, expectedPin)) {
            val issuedToken = if (!deviceId.isNullOrBlank()) {
                trustStore.issueToken(deviceId, headerVal("X-Beam-Device-Name").orEmpty()).also {
                    if (_status.value.running) {
                        _status.value = _status.value.copy(trustedDeviceCount = trustStore.count())
                    }
                }
            } else null
            return true to issuedToken
        }
        return false to null
    }

    private fun handleHttpDownload(
        requestLine: String,
        headerRaw: String,
        output: OutputStream,
        expectedPin: String,
        remoteIp: String
    ) {
        if (expectedPin.isNotBlank() && isPinRateLimited(remoteIp)) {
            output.write("HTTP/1.1 429 Too Many Requests\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }
        fun headerVal(name: String): String? =
            Regex("""^$name:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()
        val (ok, _) = isAuthorized(::headerVal, requestLine, expectedPin)
        if (!ok) {
            recordPinFailure(remoteIp)
            output.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }
        clearPinFailures(remoteIp)
        val docId = Regex("""[?&]docId=([^&\s]+)""").find(requestLine)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val file = docId?.let { offeredFiles[it] }?.takeIf { it.exists() }
        if (file == null) {
            output.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }
        val sha256 = computeFileSha256(file)
        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/pdf\r\nContent-Length: ${file.length()}\r\nX-File-Sha256: $sha256\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.US_ASCII))
        file.inputStream().use { src ->
            val buf = ByteArray(65536)
            while (true) {
                val r = src.read(buf)
                if (r <= 0) break
                output.write(buf, 0, r)
            }
        }
        output.flush()
    }

    private suspend fun handleHttpUpload(
        requestLine: String,
        headerRaw: String,
        input: InputStream,
        output: OutputStream,
        expectedPin: String,
        remoteIp: String
    ) {
        fun sendJson(statusLine: String, body: String, extraHeaders: String = "") {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val resp = "HTTP/1.1 $statusLine\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\n${extraHeaders}Connection: close\r\n\r\n"
            output.write(resp.toByteArray(Charsets.US_ASCII))
            output.write(bytes)
            output.flush()
        }

        fun headerVal(name: String): String? =
            Regex("""^$name:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()

        if (expectedPin.isNotBlank() && isPinRateLimited(remoteIp)) {
            sendJson("429 Too Many Requests", """{"ok":false,"error":"rate_limited"}""")
            return
        }
        val (authorized, issuedToken) = isAuthorized(::headerVal, requestLine, expectedPin)
        if (!authorized) {
            recordPinFailure(remoteIp)
            sendJson("401 Unauthorized", """{"ok":false,"error":"invalid_pin"}""")
            return
        }
        clearPinFailures(remoteIp)
        val tokenHeader = if (!issuedToken.isNullOrBlank()) "X-Beam-Token: $issuedToken\r\n" else ""

        val contentLength = headerVal("Content-Length")?.toLongOrNull() ?: -1L
        if (contentLength <= 0L || contentLength > 512L * 1024L * 1024L) {
            sendJson("400 Bad Request", """{"ok":false,"error":"invalid_content_length"}""")
            return
        }

        val rawName = headerVal("X-File-Name")?.let {
            runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }.orEmpty()
        val safeLeaf = File(rawName.ifBlank { "document.pdf" }).name
            .replace(Regex("""[\\/:*?"<>|]"""), "_")
            .ifBlank { "document.pdf" }
        val baseTitle = safeLeaf.removeSuffix(".pdf").removeSuffix(".PDF").ifBlank { "document" }
        val expectedSha = headerVal("X-File-Sha256")?.lowercase()?.trim().orEmpty()
        val lastPage = headerVal("X-Last-Page")?.toIntOrNull()?.coerceAtLeast(1) ?: 1

        inboxDir.mkdirs()
        val partFile = File(inboxDir, "${UUID.randomUUID()}.part")
        val md = MessageDigest.getInstance("SHA-256")
        var remaining = contentLength
        val buf = ByteArray(65536)

        try {
            partFile.outputStream().use { out ->
                while (remaining > 0L) {
                    val toRead = minOf(buf.size.toLong(), remaining).toInt()
                    val r = input.read(buf, 0, toRead)
                    if (r == -1) {
                        runCatching { partFile.delete() }
                        sendJson("400 Bad Request", """{"ok":false,"error":"truncated_stream"}""")
                        return
                    }
                    md.update(buf, 0, r)
                    out.write(buf, 0, r)
                    remaining -= r
                }
            }

            val actualSha = md.digest().joinToString("") { "%02x".format(it) }
            if (expectedSha.length != 64 || !MessageDigest.isEqual(
                    expectedSha.toByteArray(Charsets.UTF_8),
                    actualSha.toByteArray(Charsets.UTF_8)
                )
            ) {
                runCatching { partFile.delete() }
                sendJson("422 Unprocessable Entity", """{"ok":false,"error":"sha256_mismatch"}""")
                return
            }

            var target = File(inboxDir, "$baseTitle.pdf")
            var suffix = 1
            while (target.exists()) {
                target = File(inboxDir, "${baseTitle}_$suffix.pdf")
                suffix++
            }
            Files.move(partFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            _incomingFiles.emit(BeamReceivedFile(file = target, title = baseTitle, lastPage = lastPage))
            val escapedName = buildString {
                target.name.forEach { ch ->
                    when (ch) {
                        '\\' -> append("\\\\")
                        '"' -> append("\\\"")
                        '\n' -> append("\\n")
                        '\r' -> append("\\r")
                        '\t' -> append("\\t")
                        else -> if (ch.code >= 0x20) append(ch)
                    }
                }
            }
            sendJson("200 OK", """{"ok":true,"fileName":"$escapedName"}""", tokenHeader)
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            sendJson("500 Internal Server Error", """{"ok":false,"error":"write_failed"}""")
        }
    }

    private fun readHttpHeader(input: InputStream): String? = BeamWebSocketFraming.readHttpHeader(input)

    private fun readTextFrame(input: InputStream, output: OutputStream): String? =
        BeamWebSocketFraming.readTextFrame(input, output)

    private fun encodeFrame(firstByte: Int, payload: ByteArray): ByteArray =
        BeamWebSocketFraming.encodeFrame(firstByte, payload)
}
