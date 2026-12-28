package com.otium.lab.beam

import com.otium.shared.protocol.BeamSecurity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InterfaceAddress
import java.net.NetworkInterface

data class DiscoveredDesktop(
    val deviceName: String,
    val ip: String,
    val port: Int,
    val tlsEnabled: Boolean = false,
    val certFingerprintSha256: String = ""
)

object BeamLanDiscovery {
    private const val DISCOVERY_PORT = 8766
    private const val DISCOVERY_QUERY = "OTIUM_BEAM_DISCOVER"

    suspend fun discover(timeoutMs: Int = 1400): List<DiscoveredDesktop> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, DiscoveredDesktop>()
        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 350
                val payload = DISCOVERY_QUERY.toByteArray(Charsets.UTF_8)

                val broadcastTargets = collectBroadcastAddresses()
                for (addr in broadcastTargets) {
                    runCatching {
                        socket.send(DatagramPacket(payload, payload.size, addr, DISCOVERY_PORT))
                    }
                }

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(1024)
                while (currentCoroutineContext().isActive && System.currentTimeMillis() < deadline) {
                    val packet = DatagramPacket(buf, buf.size)
                    val received = runCatching { socket.receive(packet); true }.getOrDefault(false)
                    if (!received) continue
                    val raw = String(packet.data, 0, packet.length, Charsets.UTF_8)
                    runCatching {
                        val obj = JSONObject(raw)
                        val name = obj.optString("deviceName", "Otium Desktop")
                        val ip = obj.optString("ip", packet.address.hostAddress ?: "").trim()
                        val port = obj.optInt("port", 8765)
                        val fp = BeamSecurity.normalizeFingerprint(obj.optString("fp", ""))
                        val tls = obj.optBoolean("tls", fp.length == 64)
                        if (ip.isNotBlank() && port in 1..65535) {
                            found["$ip:$port"] = DiscoveredDesktop(
                                deviceName = name,
                                ip = ip,
                                port = port,
                                tlsEnabled = tls && fp.length == 64,
                                certFingerprintSha256 = fp
                            )
                        }
                    }
                }
            }
        }
        found.values.toList()
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val addrs = linkedSetOf<InetAddress>()
        runCatching { addrs.add(InetAddress.getByName("255.255.255.255")) }
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().forEach { ni ->
                if (!ni.isLoopback && ni.isUp) {
                    ni.interfaceAddresses.forEach { ia: InterfaceAddress ->
                        ia.broadcast?.let { addrs.add(it) }
                    }
                }
            }
        }
        return addrs.toList()
    }
}
