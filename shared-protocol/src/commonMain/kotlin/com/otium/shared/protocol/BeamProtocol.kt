package com.otium.shared.protocol

const val BEAM_PROTOCOL_VERSION = 1

data class BeamPoint(val x: Float, val y: Float)

sealed interface BeamMessage {
    val type: String

    data class SessionHello(
        val deviceName: String,
        val protocolVersion: Int = BEAM_PROTOCOL_VERSION
    ) : BeamMessage {
        override val type: String = "hello"
    }

    data class PageSync(val page: Int) : BeamMessage {
        override val type: String = "page"
    }

    data class LaserMove(val x: Float, val y: Float, val active: Boolean) : BeamMessage {
        override val type: String = "laser"
    }

    data class StrokeAdd(
        val id: String,
        val page: Int,
        val colorHex: String,
        val width: Float,
        val points: List<BeamPoint>
    ) : BeamMessage {
        override val type: String = "stroke_add"
    }

    data class StrokeUndo(val page: Int) : BeamMessage {
        override val type: String = "stroke_undo"
    }

    data object ClearStrokes : BeamMessage {
        override val type: String = "stroke_clear"
    }

    data class DocumentProgressSync(
        val title: String,
        val lastPage: Int,
        val bookmarks: List<Int>,
        val updatedAtEpochMs: Long = 0L
    ) : BeamMessage {
        override val type: String = "doc_sync"
    }

    data class FileOffer(
        val docId: String,
        val title: String,
        val fileSize: Long,
        val lastPage: Int = 1
    ) : BeamMessage {
        override val type: String = "file_offer"
    }

    data class HighlightSync(
        val title: String,
        val page: Int,
        val text: String,
        val colorHex: String,
        val note: String = ""
    ) : BeamMessage {
        override val type: String = "hl_sync"
    }
}

object BeamCodec {
    fun encode(msg: BeamMessage): String = when (msg) {
        is BeamMessage.SessionHello ->
            """{"type":"hello","deviceName":"${escape(msg.deviceName)}","protocolVersion":${msg.protocolVersion}}"""
        is BeamMessage.PageSync ->
            """{"type":"page","page":${msg.page}}"""
        is BeamMessage.LaserMove ->
            """{"type":"laser","x":${msg.x},"y":${msg.y},"active":${msg.active}}"""
        is BeamMessage.StrokeAdd -> {
            val pts = msg.points.joinToString(",") { "[${it.x},${it.y}]" }
            """{"type":"stroke_add","id":"${escape(msg.id)}","page":${msg.page},"colorHex":"${escape(msg.colorHex)}","width":${msg.width},"points":[$pts]}"""
        }
        is BeamMessage.StrokeUndo ->
            """{"type":"stroke_undo","page":${msg.page}}"""
        BeamMessage.ClearStrokes ->
            """{"type":"stroke_clear"}"""
        is BeamMessage.DocumentProgressSync -> {
            val bms = msg.bookmarks.joinToString(",")
            """{"type":"doc_sync","title":"${escape(msg.title)}","lastPage":${msg.lastPage},"bookmarks":[$bms],"updatedAtEpochMs":${msg.updatedAtEpochMs}}"""
        }
        is BeamMessage.FileOffer ->
            """{"type":"file_offer","docId":"${escape(msg.docId)}","title":"${escape(msg.title)}","fileSize":${msg.fileSize},"lastPage":${msg.lastPage}}"""
        is BeamMessage.HighlightSync ->
            """{"type":"hl_sync","title":"${escape(msg.title)}","page":${msg.page},"text":"${escape(msg.text)}","colorHex":"${escape(msg.colorHex)}","note":"${escape(msg.note)}"}"""
    }

    fun decode(raw: String): BeamMessage? {
        val type = extractString(raw, "type") ?: return null
        return when (type) {
            "hello" -> BeamMessage.SessionHello(
                deviceName = extractString(raw, "deviceName") ?: "Unknown",
                protocolVersion = extractInt(raw, "protocolVersion") ?: BEAM_PROTOCOL_VERSION
            )
            "page" -> BeamMessage.PageSync(
                page = extractInt(raw, "page") ?: return null
            )
            "laser" -> BeamMessage.LaserMove(
                x = extractFloat(raw, "x") ?: 0f,
                y = extractFloat(raw, "y") ?: 0f,
                active = extractBool(raw, "active") ?: false
            )
            "stroke_undo" -> BeamMessage.StrokeUndo(
                page = extractInt(raw, "page") ?: 1
            )
            "stroke_clear" -> BeamMessage.ClearStrokes
            "doc_sync" -> {
                val title = extractString(raw, "title") ?: return null
                val lastPage = extractInt(raw, "lastPage") ?: 1
                val arrMatch = Regex(""""bookmarks"\s*:\s*\[(.*?)]""").find(raw)?.groupValues?.getOrNull(1).orEmpty()
                val bms = arrMatch.split(",").mapNotNull { it.trim().toIntOrNull() }
                val updatedAt = extractLong(raw, "updatedAtEpochMs") ?: 0L
                BeamMessage.DocumentProgressSync(title, lastPage, bms, updatedAt)
            }
            "stroke_add" -> {
                val id = extractString(raw, "id") ?: return null
                val page = extractInt(raw, "page") ?: 1
                val color = extractString(raw, "colorHex") ?: "#B91C47"
                val width = extractFloat(raw, "width") ?: 3f
                val pts = extractPoints(raw)
                BeamMessage.StrokeAdd(id, page, color, width, pts)
            }
            "file_offer" -> {
                val docId = extractString(raw, "docId") ?: return null
                val title = extractString(raw, "title") ?: "document"
                val size = extractLong(raw, "fileSize") ?: 0L
                val lastPage = extractInt(raw, "lastPage") ?: 1
                BeamMessage.FileOffer(docId, title, size, lastPage)
            }
            "hl_sync" -> {
                val title = extractString(raw, "title") ?: return null
                val page = extractInt(raw, "page") ?: 1
                val text = extractString(raw, "text") ?: ""
                val colorHex = extractString(raw, "colorHex") ?: "#FFD54F"
                val note = extractString(raw, "note") ?: ""
                BeamMessage.HighlightSync(title, page, text, colorHex, note)
            }
            else -> null
        }
    }

    private fun escape(s: String): String = buildString(s.length) {
        for (ch in s) {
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

    private fun unescape(s: String): String = buildString(s.length) {
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '\\' && i + 1 < s.length) {
                when (s[i + 1]) {
                    '\\' -> { append('\\'); i += 2 }
                    '"' -> { append('"'); i += 2 }
                    '/' -> { append('/'); i += 2 }
                    'b' -> { append('\b'); i += 2 }
                    'f' -> { append('\u000C'); i += 2 }
                    'n' -> { append('\n'); i += 2 }
                    'r' -> { append('\r'); i += 2 }
                    't' -> { append('\t'); i += 2 }
                    'u' -> {
                        if (i + 5 < s.length) {
                            val hex = s.substring(i + 2, i + 6).toIntOrNull(16)
                            if (hex != null) {
                                append(hex.toChar())
                                i += 6
                            } else {
                                append(ch); i++
                            }
                        } else {
                            append(ch); i++
                        }
                    }
                    else -> { append(ch); i++ }
                }
            } else {
                append(ch)
                i++
            }
        }
    }

    private fun extractString(json: String, key: String): String? {
        val regex = Regex(""""$key"\s*:\s*"((?:[^"\\]|\\.)*)"""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.let(::unescape)
    }

    private fun extractInt(json: String, key: String): Int? {
        val regex = Regex(""""$key"\s*:\s*(-?\d+)""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun extractLong(json: String, key: String): Long? {
        val regex = Regex(""""$key"\s*:\s*(-?\d+)""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toLongOrNull()
    }

    private fun extractFloat(json: String, key: String): Float? {
        val regex = Regex(""""$key"\s*:\s*(-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?)""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toFloatOrNull()
    }

    private fun extractBool(json: String, key: String): Boolean? {
        val regex = Regex(""""$key"\s*:\s*(true|false)""")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toBooleanStrictOrNull()
    }

    private fun extractPoints(json: String): List<BeamPoint> {
        val num = """-?\d+(?:\.\d+)?(?:[eE][+-]?\d+)?"""
        val arrMatch = Regex(""""points"\s*:\s*\[((?:\s*\[\s*$num\s*,\s*$num\s*]\s*,?)*)]""")
            .find(json)?.groupValues?.getOrNull(1) ?: return emptyList()
        val pairRegex = Regex("""\[\s*($num)\s*,\s*($num)\s*]""")
        return pairRegex.findAll(arrMatch).mapNotNull { m ->
            val x = m.groupValues[1].toFloatOrNull()
            val y = m.groupValues[2].toFloatOrNull()
            if (x != null && y != null) BeamPoint(x, y) else null
        }.toList()
    }
}
