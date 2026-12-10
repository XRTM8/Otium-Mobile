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
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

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

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val clients = CopyOnWriteArrayList<OutputStream>()
    private val clientSockets = CopyOnWriteArrayList<Socket>()

    fun start(preferredPort: Int = 8765) {
        if (_status.value.running) return
        val sessionPin = (100000..999999).random().toString()
        acceptJob = scope.launch(Dispatchers.IO) {
            val server = runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
            serverSocket = server
            val ip = resolveLanIp()
            _status.value = BeamHostStatus(running = true, hostIp = ip, port = server.localPort, connectedClients = 0, pin = sessionPin)

            while (isActive && !server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                launch { handleClient(socket, sessionPin) }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clientSockets.forEach { runCatching { it.close() } }
        clientSockets.clear()
        clients.clear()
        _status.value = BeamHostStatus(running = false)
    }

    fun broadcast(message: BeamMessage) {
        val payload = BeamCodec.encode(message).toByteArray(Charsets.UTF_8)
        val frame = encodeFrame(0x81, payload)
        scope.launch(Dispatchers.IO) {
            for (out in clients) {
                runCatching {
                    synchronized(out) {
                        out.write(frame)
                        out.flush()
                    }
                }
            }
        }
    }

    private suspend fun handleClient(socket: Socket, expectedPin: String) {
        var clientOut: OutputStream? = null
        clientSockets.add(socket)
        try {
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val handshake = readHandshake(input) ?: return
            if (expectedPin.isNotBlank()) {
                val pinMatch = Regex("""[?&]pin=(\d+)""").find(handshake.requestLine)?.groupValues?.getOrNull(1)
                if (pinMatch != expectedPin) {
                    output.write("HTTP/1.1 401 Unauthorized\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    output.flush()
                    return
                }
            }
            val accept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest((handshake.wsKey + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
            )
            val response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n"
            output.write(response.toByteArray(Charsets.US_ASCII))
            output.flush()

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
            _status.value = _status.value.copy(connectedClients = clients.size)
            runCatching { socket.close() }
        }
    }

    private data class HandshakeData(val requestLine: String, val wsKey: String)

    private fun readHandshake(input: InputStream): HandshakeData? {
        val sb = StringBuilder()
        var curr: Int
        while (input.read().also { curr = it } != -1) {
            sb.append(curr.toChar())
            if (sb.length > 16384) return null
            if (sb.endsWith("\r\n\r\n")) break
        }
        val raw = sb.toString()
        val requestLine = raw.lineSequence().firstOrNull().orEmpty()
        val regex = Regex("""Sec-WebSocket-Key:\s*(.+)\r?\n""", RegexOption.IGNORE_CASE)
        val key = regex.find(raw)?.groupValues?.getOrNull(1)?.trim() ?: return null
        return HandshakeData(requestLine, key)
    }

    private fun readTextFrame(input: InputStream, output: OutputStream): String? {
        while (true) {
            val b1 = input.read()
            val b2 = input.read()
            if (b1 == -1 || b2 == -1) return null
            val opcode = b1 and 0x0F
            if (opcode == 0x8) return null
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
                else -> return String(payload, Charsets.UTF_8)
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
        NetworkInterface.getNetworkInterfaces().toList()
            .asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList().asSequence() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress }
            ?.hostAddress ?: "127.0.0.1"
    }.getOrDefault("127.0.0.1")
}
