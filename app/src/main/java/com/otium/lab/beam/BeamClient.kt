package com.otium.lab.beam

import com.otium.shared.protocol.BEAM_PROTOCOL_VERSION
import com.otium.shared.protocol.BeamCodec
import com.otium.shared.protocol.BeamMessage
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class BeamClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _incoming = MutableSharedFlow<BeamMessage>(extraBufferCapacity = 64)
    val incoming: SharedFlow<BeamMessage> = _incoming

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
}
