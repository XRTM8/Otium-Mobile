package com.otium.desktop.beam

import java.io.InputStream
import java.io.OutputStream

internal object BeamWebSocketFraming {

    fun readHttpHeader(input: InputStream): String? {
        val out = java.io.ByteArrayOutputStream(512)
        var state = 0
        while (true) {
            val curr = input.read()
            if (curr == -1) break
            out.write(curr)
            if (out.size() > 16384) return null
            state = when {
                curr == '\r'.code && (state == 0 || state == 2) -> state + 1
                curr == '\n'.code && (state == 1 || state == 3) -> state + 1
                curr == '\r'.code -> 1
                else -> 0
            }
            if (state == 4) break
        }
        return if (out.size() == 0) null else out.toString(Charsets.ISO_8859_1.name())
    }

    fun readTextFrame(input: InputStream, output: OutputStream): String? {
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

    fun encodeFrame(firstByte: Int, payload: ByteArray): ByteArray {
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
}
