package com.otium.desktop.beam

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

internal class BeamDiscoveryService(private val scope: CoroutineScope) {
    private var udpSocket: DatagramSocket? = null
    private var discoveryJob: Job? = null

    fun start(
        discoveryPort: Int = 8766,
        preferredPortSupplier: () -> Int,
        fingerprintSupplier: () -> String = { "" }
    ) {
        stop()
        discoveryJob = scope.launch(Dispatchers.IO) {
            val ds = runCatching { DatagramSocket(discoveryPort) }.onFailure { err ->
                System.err.println("BeamDiscoveryService: UDP discovery port $discoveryPort unavailable: ${err.message}")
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
                    val fp = fingerprintSupplier().trim().lowercase()
                    val tls = fp.length == 64
                    val safeHost = jsonEscape(hostName)
                    val safeFp = jsonEscape(fp)
                    val reply = """{"deviceName":"$safeHost","ip":"$ip","port":$port,"tls":$tls,"fp":"$safeFp"}"""
                    val replyBytes = reply.toByteArray(Charsets.UTF_8)
                    val respPacket = DatagramPacket(replyBytes, replyBytes.size, packet.address, packet.port)
                    runCatching { ds.send(respPacket) }
                }
            }
        }
    }

    private fun jsonEscape(value: String): String = buildString {
        value.forEach { ch ->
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

    fun stop() {
        discoveryJob?.cancel()
        discoveryJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null
    }

    companion object {
        fun resolveLanIp(): String = runCatching {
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
}
