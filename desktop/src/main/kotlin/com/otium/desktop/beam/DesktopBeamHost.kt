package com.otium.desktop.beam

import com.otium.shared.protocol.BEAM_PROTOCOL_VERSION
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamMessage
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
    val pin: String = ""
) {
    val beamUri: String get() = if (pin.isNotBlank()) "otium-beam://$hostIp:$port?pin=$pin" else "otium-beam://$hostIp:$port"
}

class DesktopBeamHost(private val scope: CoroutineScope) {
    private val _status = MutableStateFlow(BeamHostStatus())
    val status: StateFlow<BeamHostStatus> = _status

    private val _incoming = MutableSharedFlow<BeamMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<BeamMessage> = _incoming

    private val _incomingFiles = MutableSharedFlow<BeamReceivedFile>(extraBufferCapacity = 16)
    val incomingFiles: SharedFlow<BeamReceivedFile> = _incomingFiles

    private var serverSocket: ServerSocket? = null
    private var udpSocket: DatagramSocket? = null
    private var acceptJob: Job? = null
    private var discoveryJob: Job? = null
    private val clients = CopyOnWriteArrayList<OutputStream>()
    private val clientSockets = CopyOnWriteArrayList<Socket>()
    private val offeredFiles = java.util.concurrent.ConcurrentHashMap<String, File>()
    private val inboxDir = File(System.getProperty("user.home"), ".otium-desktop/beam-inbox").apply { mkdirs() }
    private val starting = java.util.concurrent.atomic.AtomicBoolean(false)
    private val failedPinAttempts = java.util.concurrent.ConcurrentHashMap<String, Pair<Int, Long>>()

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

    fun offerFile(docId: String, file: File, title: String, lastPage: Int) {
        if (!file.exists()) return
        offeredFiles[docId] = file
        broadcast(BeamMessage.FileOffer(docId = docId, title = title, fileSize = file.length(), lastPage = lastPage))
    }

    fun start(preferredPort: Int = 8765) {
        if (!starting.compareAndSet(false, true)) return
        if (_status.value.running) {
            starting.set(false)
            return
        }
        val sessionPin = (100000..999999).random().toString()
        acceptJob = scope.launch(Dispatchers.IO) {
            try {
                val server = runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
                serverSocket = server
                val ip = resolveLanIp()
                _status.value = BeamHostStatus(running = true, hostIp = ip, port = server.localPort, connectedClients = 0, pin = sessionPin)

                while (isActive && !server.isClosed) {
                    val socket = runCatching { server.accept() }.getOrNull() ?: break
                    launch { handleClient(socket, sessionPin) }
                }
            } finally {
                starting.set(false)
            }
        }
        startUdpDiscovery(preferredPortSupplier = { serverSocket?.localPort ?: preferredPort })
    }

    private fun startUdpDiscovery(preferredPortSupplier: () -> Int) {
        discoveryJob = scope.launch(Dispatchers.IO) {
            val ds = runCatching { DatagramSocket(8766) }.onFailure { err ->
                System.err.println("DesktopBeamHost: UDP discovery port 8766 unavailable: ${err.message}")
            }.getOrNull() ?: return@launch
            udpSocket = ds
            val buf = ByteArray(512)
            while (isActive && !ds.isClosed) {
                val packet = DatagramPacket(buf, buf.size)
                runCatching { ds.receive(packet) }.getOrNull() ?: break
                val msg = String(packet.data, 0, packet.length, Charsets.UTF_8).trim()
                if (msg == "OTIUM_BEAM_DISCOVER") {
                    val hostName = runCatching { InetAddress.getLocalHost().hostName }.getOrDefault("Otium Desktop")
                    val ip = resolveLanIp()
                    val port = preferredPortSupplier()
                    val safeHost = hostName.replace("\\", "\\\\").replace("\"", "\\\"")
                    val reply = """{"deviceName":"$safeHost","ip":"$ip","port":$port}"""
                    val replyBytes = reply.toByteArray(Charsets.UTF_8)
                    val respPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                    runCatching { ds.send(respPacket) }
                }
            }
        }
    }

    fun stop() {
        starting.set(false)
        acceptJob?.cancel()
        acceptJob = null
        discoveryJob?.cancel()
        discoveryJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null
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
        val frame = encodeFrame(0x81, payload)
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

            if (requestLine.startsWith("POST /beam/upload", ignoreCase = true)) {
                handleHttpUpload(requestLine, headerRaw, input, output, expectedPin)
                return
            }
            if (requestLine.startsWith("GET /beam/download", ignoreCase = true)) {
                handleHttpDownload(requestLine, headerRaw, output, expectedPin)
                return
            }

            val key = Regex("""Sec-WebSocket-Key:\s*(.+)\r?\n""", RegexOption.IGNORE_CASE)
                .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()
            if (key == null) {
                output.write("HTTP/1.1 400 Bad Request\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                output.flush()
                return
            }
            val remoteIp = socket.inetAddress?.hostAddress ?: "unknown"
            if (expectedPin.isNotBlank()) {
                if (isPinRateLimited(remoteIp)) {
                    output.write("HTTP/1.1 429 Too Many Requests\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    output.flush()
                    return
                }
                val pinMatch = Regex("""[?&]pin=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
                if (pinMatch != expectedPin) {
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
                BeamCodec.decode(text)?.let { _incoming.emit(it) }
            }
        } catch (_: Exception) {
        } finally {
            clientOut?.let { clients.remove(it) }
            clientSockets.remove(socket)
            if (_status.value.running) {
                _status.value = _status.value.copy(connectedClients = clients.size)
            }
            runCatching { socket.close() }
        }
    }

    private fun handleHttpDownload(
        requestLine: String,
        headerRaw: String,
        output: OutputStream,
        expectedPin: String
    ) {
        val reqPin = Regex("""^X-Beam-Pin:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
            .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()
            ?: Regex("""[?&]pin=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
        if (expectedPin.isNotBlank() && reqPin != expectedPin) {
            output.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }
        val docId = Regex("""[?&]docId=([^&\s]+)""").find(requestLine)?.groupValues?.getOrNull(1)
            ?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
        val file = docId?.let { offeredFiles[it] }?.takeIf { it.exists() }
        if (file == null) {
            output.write("HTTP/1.1 404 Not Found\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
            output.flush()
            return
        }
        val hdr = "HTTP/1.1 200 OK\r\nContent-Type: application/pdf\r\nContent-Length: ${file.length()}\r\nConnection: close\r\n\r\n"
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
        expectedPin: String
    ) {
        fun sendJson(statusLine: String, body: String) {
            val bytes = body.toByteArray(Charsets.UTF_8)
            val resp = "HTTP/1.1 $statusLine\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
            output.write(resp.toByteArray(Charsets.US_ASCII))
            output.write(bytes)
            output.flush()
        }

        fun headerVal(name: String): String? =
            Regex("""^$name:\s*(.+)$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))
                .find(headerRaw)?.groupValues?.getOrNull(1)?.trim()

        val reqPin = headerVal("X-Beam-Pin")
            ?: Regex("""[?&]pin=(\d+)""").find(requestLine)?.groupValues?.getOrNull(1)
        if (expectedPin.isNotBlank() && reqPin != expectedPin) {
            sendJson("401 Unauthorized", """{"ok":false,"error":"invalid_pin"}""")
            return
        }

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
            if (expectedSha.isNotBlank() && expectedSha != actualSha) {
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
            sendJson("200 OK", """{"ok":true,"fileName":"${target.name.replace("\"", "")}"}""")
        } catch (t: Throwable) {
            runCatching { partFile.delete() }
            sendJson("500 Internal Server Error", """{"ok":false,"error":"write_failed"}""")
        }
    }

    private fun readHttpHeader(input: InputStream): String? {
        val sb = StringBuilder()
        var curr: Int
        while (input.read().also { curr = it } != -1) {
            sb.append(curr.toChar())
            if (sb.length > 16384) return null
            if (sb.endsWith("\r\n\r\n")) break
        }
        return if (sb.isEmpty()) null else sb.toString()
    }

    private fun readTextFrame(input: InputStream, output: OutputStream): String? {
        while (true) {
            val b1 = input.read()
            val b2 = input.read()
            if (b1 == -1 || b2 == -1) return null
            val fin = (b1 and 0x80) != 0
            val opcode = b1 and 0x0F
            if (opcode == 0x8) return null
            if (!fin && opcode != 0x9 && opcode != 0xA) return null
            val masked = (b2 and 0x80) != 0
            var len = (b2 and 0x7F).toLong()
            if (len == 126L) {
                val hi = input.read()
                val lo = input.read()
                if (hi == -1 || lo == -1) return null
                len = ((hi shl 8) or lo).toLong()
            } else if (len == 127L) {
                len = 0
                repeat(8) {
                    val b = input.read()
                    if (b == -1) return null
                    len = (len shl 8) or b.toLong()
                }
            }
            if (len < 0L || len > 4_194_304L) return null
            val mask = if (masked) {
                ByteArray(4).also { arr ->
                    for (i in 0 until 4) {
                        val b = input.read()
                        if (b == -1) return null
                        arr[i] = b.toByte()
                    }
                }
            } else null
            val payload = ByteArray(len.toInt())
            var readTotal = 0
            while (readTotal < payload.size) {
                val r = input.read(payload, readTotal, payload.size - readTotal)
                if (r == -1) return null
                readTotal += r
            }
            if (mask != null) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                }
            }
            when (opcode) {
                0x9 -> {
                    val pong = encodeFrame(0x8A, payload)
                    synchronized(output) {
                        output.write(pong)
                        output.flush()
                    }
                }
                0xA -> { /* Pong: ignore and read next frame */ }
                0x1 -> return String(payload, Charsets.UTF_8)
                else -> return null
            }
        }
    }

    private fun encodeFrame(firstByte: Int, payload: ByteArray): ByteArray {
        val header = when {
            payload.size <= 125 -> byteArrayOf(firstByte.toByte(), payload.size.toByte())
            payload.size <= 65535 -> byteArrayOf(
                firstByte.toByte(), 126.toByte(),
                (payload.size shr 8).toByte(), (payload.size and 0xFF).toByte()
            )
            else -> byteArrayOf(firstByte.toByte(), 127.toByte()) + ByteArray(8) { idx ->
                (payload.size.toLong() shr ((7 - idx) * 8)).toByte()
            }
        }
        return header + payload
    }

    private fun resolveLanIp(): String = runCatching {
        val virtualPattern = Regex("""(vethernet|wsl|hyper-v|docker|vmware|virtualbox|vbox|tailscale|zerotier|loopback)""", RegexOption.IGNORE_CASE)
        val candidates = NetworkInterface.getNetworkInterfaces().toList()
            .asSequence()
            .filter { it.isUp && !it.isLoopback && !it.isVirtual }
            .filter { nic ->
                val name = "${nic.name} ${nic.displayName}"
                !virtualPattern.containsMatchIn(name)
            }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<Inet4Address>()
            .filter { !it.isLoopbackAddress && !it.isLinkLocalAddress }
            .map { it.hostAddress }
            .toList()
        candidates.firstOrNull { it.startsWith("192.168.") || it.startsWith("10.") }
            ?: candidates.firstOrNull()
            ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
}
