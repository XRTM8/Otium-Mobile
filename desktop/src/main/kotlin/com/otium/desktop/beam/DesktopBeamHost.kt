package com.otium.desktop.beam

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
    val connectedClients: Int = 0
) {
    val beamUri: String get() = "otium-beam://$hostIp:$port"
}

class DesktopBeamHost(private val scope: CoroutineScope) {
    private val _status = MutableStateFlow(BeamHostStatus())
    val status: StateFlow<BeamHostStatus> = _status

    private val _incoming = MutableSharedFlow<BeamMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<BeamMessage> = _incoming

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val clients = CopyOnWriteArrayList<OutputStream>()

    fun start(preferredPort: Int = 8765) {
        if (_status.value.running) return
        acceptJob = scope.launch(Dispatchers.IO) {
            val server = runCatching { ServerSocket(preferredPort) }.getOrElse { ServerSocket(0) }
            serverSocket = server
            val ip = resolveLanIp()
            _status.value = BeamHostStatus(running = true, hostIp = ip, port = server.localPort, connectedClients = 0)

            while (isActive && !server.isClosed) {
                val socket = runCatching { server.accept() }.getOrNull() ?: break
                launch { handleClient(socket) }
            }
        }
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
        clients.clear()
        _status.value = BeamHostStatus(running = false)
    }

    fun broadcast(message: BeamMessage) {
        val payload = BeamCodec.encode(message).toByteArray(Charsets.UTF_8)
        val frame = encodeTextFrame(payload)
        for (out in clients) {
            runCatching {
                out.write(frame)
                out.flush()
            }
        }
    }

    private suspend fun handleClient(socket: Socket) {
        var clientOut: OutputStream? = null
        try {
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            val key = readHandshakeKey(input) ?: return
            val accept = Base64.getEncoder().encodeToString(
                MessageDigest.getInstance("SHA-1")
                    .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").toByteArray())
            )
            val response = "HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: $accept\r\n\r\n"
            output.write(response.toByteArray(Charsets.US_ASCII))
            output.flush()

            clientOut = output
            clients.add(output)
            _status.value = _status.value.copy(connectedClients = clients.size)

            while (!socket.isClosed) {
                val text = readTextFrame(input) ?: break
                BeamCodec.decode(text)?.let { _incoming.emit(it) }
            }
        } catch (_: Exception) {
        } finally {
            clientOut?.let { clients.remove(it) }
            _status.value = _status.value.copy(connectedClients = clients.size)
            runCatching { socket.close() }
        }
    }

    private fun readHandshakeKey(input: InputStream): String? {
        val sb = StringBuilder()
        var prev = 0
        var curr: Int
        while (input.read().also { curr = it } != -1) {
            sb.append(curr.toChar())
            if (sb.endsWith("\r\n\r\n")) break
            prev = curr
        }
        val regex = Regex("""Sec-WebSocket-Key:\s*(.+)\r?\n""", RegexOption.IGNORE_CASE)
        return regex.find(sb.toString())?.groupValues?.getOrNull(1)?.trim()
    }

    private fun readTextFrame(input: InputStream): String? {
        val b1 = input.read()
        val b2 = input.read()
        if (b1 == -1 || b2 == -1) return null
        val opcode = b1 and 0x0F
        if (opcode == 0x8) return null
        val masked = (b2 and 0x80) != 0
        var len = (b2 and 0x7F).toLong()
        if (len == 126L) {
            len = ((input.read() shl 8) or input.read()).toLong()
        } else if (len == 127L) {
            len = 0
            repeat(8) { len = (len shl 8) or input.read().toLong() }
        }
        val mask = if (masked) ByteArray(4) { input.read().toByte() } else null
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
        return String(payload, Charsets.UTF_8)
    }

    private fun encodeTextFrame(payload: ByteArray): ByteArray {
        val header = when {
            payload.size <= 125 -> byteArrayOf(0x81.toByte(), payload.size.toByte())
            payload.size <= 65535 -> byteArrayOf(
                0x81.toByte(), 126.toByte(),
                (payload.size shr 8).toByte(), (payload.size and 0xFF).toByte()
            )
            else -> byteArrayOf(0x81.toByte(), 127.toByte()) + ByteArray(8) { idx ->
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
