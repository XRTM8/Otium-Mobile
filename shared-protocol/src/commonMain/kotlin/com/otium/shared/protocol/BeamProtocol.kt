package com.otium.shared.protocol

const val BEAM_PROTOCOL_VERSION = 1

/**
 * Compatibility result for a Beam handshake between two Otium devices.
 */
enum class BeamCompatibility {
    COMPATIBLE,
    PEER_OUTDATED,
    LOCAL_OUTDATED
}

object BeamProtocolCompatibility {
    fun check(
        remoteVersion: Int,
        localVersion: Int = BEAM_PROTOCOL_VERSION
    ): BeamCompatibility = when {
        remoteVersion == localVersion -> BeamCompatibility.COMPATIBLE
        remoteVersion < localVersion -> BeamCompatibility.PEER_OUTDATED
        else -> BeamCompatibility.LOCAL_OUTDATED
    }

    fun isCompatible(
        remoteVersion: Int,
        localVersion: Int = BEAM_PROTOCOL_VERSION
    ): Boolean = check(remoteVersion, localVersion) == BeamCompatibility.COMPATIBLE
}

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
            """{"type":"laser","x":${safeFloat(msg.x)},"y":${safeFloat(msg.y)},"active":${msg.active}}"""
        is BeamMessage.StrokeAdd -> {
            val pts = msg.points.joinToString(",") { "[${safeFloat(it.x)},${safeFloat(it.y)}]" }
            """{"type":"stroke_add","id":"${escape(msg.id)}","page":${msg.page},"colorHex":"${escape(msg.colorHex)}","width":${safeFloat(msg.width)},"points":[$pts]}"""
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
        val obj = MiniJsonParser.parseObject(raw) ?: return null
        val type = obj.string("type") ?: return null
        return when (type) {
            "hello" -> BeamMessage.SessionHello(
                deviceName = obj.string("deviceName") ?: "Unknown",
                protocolVersion = obj.int("protocolVersion") ?: BEAM_PROTOCOL_VERSION
            )
            "page" -> BeamMessage.PageSync(
                page = obj.int("page") ?: return null
            )
            "laser" -> BeamMessage.LaserMove(
                x = obj.float("x") ?: 0f,
                y = obj.float("y") ?: 0f,
                active = obj.bool("active") ?: false
            )
            "stroke_undo" -> BeamMessage.StrokeUndo(
                page = obj.int("page") ?: 1
            )
            "stroke_clear" -> BeamMessage.ClearStrokes
            "doc_sync" -> {
                val title = obj.string("title") ?: return null
                val lastPage = obj.int("lastPage") ?: 1
                val bms = obj.intList("bookmarks")
                val updatedAt = obj.long("updatedAtEpochMs") ?: 0L
                BeamMessage.DocumentProgressSync(title, lastPage, bms, updatedAt)
            }
            "stroke_add" -> {
                val id = obj.string("id") ?: return null
                val page = obj.int("page") ?: 1
                val color = obj.string("colorHex") ?: "#B91C47"
                val width = obj.float("width") ?: 3f
                val pts = obj.pointList("points")
                BeamMessage.StrokeAdd(id, page, color, width, pts)
            }
            "file_offer" -> {
                val docId = obj.string("docId") ?: return null
                val title = obj.string("title") ?: "document"
                val size = obj.long("fileSize") ?: 0L
                val lastPage = obj.int("lastPage") ?: 1
                BeamMessage.FileOffer(docId, title, size, lastPage)
            }
            "hl_sync" -> {
                val title = obj.string("title") ?: return null
                val page = obj.int("page") ?: 1
                val text = obj.string("text") ?: ""
                val colorHex = obj.string("colorHex") ?: "#FFD54F"
                val note = obj.string("note") ?: ""
                BeamMessage.HighlightSync(title, page, text, colorHex, note)
            }
            else -> null
        }
    }

    private fun safeFloat(v: Float): Float = if (v.isFinite()) v else 0f

    private fun escape(s: String): String = buildString(s.length) {
        for (ch in s) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }
}

private class JsonObj(private val map: Map<String, Any?>) {
    fun string(key: String): String? = map[key] as? String
    fun int(key: String): Int? = when (val v = map[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull()
        else -> null
    }
    fun long(key: String): Long? = when (val v = map[key]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }
    fun float(key: String): Float? = when (val v = map[key]) {
        is Number -> v.toFloat()
        is String -> v.toFloatOrNull()
        else -> null
    }
    fun bool(key: String): Boolean? = map[key] as? Boolean
    fun intList(key: String): List<Int> {
        val list = map[key] as? List<*> ?: return emptyList()
        return list.mapNotNull { (it as? Number)?.toInt() }
    }
    fun pointList(key: String): List<BeamPoint> {
        val list = map[key] as? List<*> ?: return emptyList()
        return list.mapNotNull { entry ->
            val pair = entry as? List<*> ?: return@mapNotNull null
            if (pair.size < 2) return@mapNotNull null
            val x = (pair[0] as? Number)?.toFloat() ?: return@mapNotNull null
            val y = (pair[1] as? Number)?.toFloat() ?: return@mapNotNull null
            if (!x.isFinite() || !y.isFinite()) return@mapNotNull null
            BeamPoint(x, y)
        }
    }
}

private class MiniJsonParser(private val src: String) {
    private var pos = 0
    private var depth = 0

    companion object {
        private const val MAX_DEPTH = 32

        fun parseObject(input: String): JsonObj? = runCatching {
            val parser = MiniJsonParser(input)
            parser.skipWs()
            if (parser.peek() != '{') return null
            val map = parser.readObject()
            parser.skipWs()
            if (parser.pos != parser.src.length) return null
            JsonObj(map)
        }.getOrNull()
    }

    private fun peek(): Char? = if (pos < src.length) src[pos] else null

    private fun skipWs() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }

    private fun readObject(): Map<String, Any?> {
        if (++depth > MAX_DEPTH) error("JSON nesting depth exceeded")
        try {
            val result = LinkedHashMap<String, Any?>()
            pos++ // '{'
            skipWs()
            if (peek() == '}') {
                pos++
                return result
            }
            while (pos < src.length) {
                skipWs()
                if (peek() != '"') error("Expected string key at $pos")
                val key = readString()
                skipWs()
                if (peek() != ':') error("Expected ':' at $pos")
                pos++
                skipWs()
                result[key] = readValue()
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    '}' -> {
                        pos++
                        return result
                    }
                    else -> error("Expected ',' or '}' at $pos")
                }
            }
            error("Unterminated object")
        } finally {
            depth--
        }
    }

    private fun readArray(): List<Any?> {
        if (++depth > MAX_DEPTH) error("JSON nesting depth exceeded")
        try {
            val list = ArrayList<Any?>()
            pos++ // '['
            skipWs()
            if (peek() == ']') {
                pos++
                return list
            }
            while (pos < src.length) {
                skipWs()
                list.add(readValue())
                skipWs()
                when (peek()) {
                    ',' -> pos++
                    ']' -> {
                        pos++
                        return list
                    }
                    else -> error("Expected ',' or ']' at $pos")
                }
            }
            error("Unterminated array")
        } finally {
            depth--
        }
    }

    private fun readValue(): Any? = when (val ch = peek()) {
        '"' -> readString()
        '{' -> readObject()
        '[' -> readArray()
        't' -> {
            if (src.startsWith("true", pos)) { pos += 4; true } else error("Invalid token at $pos")
        }
        'f' -> {
            if (src.startsWith("false", pos)) { pos += 5; false } else error("Invalid token at $pos")
        }
        'n' -> {
            if (src.startsWith("null", pos)) { pos += 4; null } else error("Invalid token at $pos")
        }
        '-', in '0'..'9' -> readNumber()
        else -> error("Unexpected char '$ch' at $pos")
    }

    private fun readString(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < src.length) {
            val ch = src[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= src.length) error("Unterminated escape")
                    when (val esc = src[pos++]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 > src.length) error("Invalid unicode escape")
                            val hexStr = src.substring(pos, pos + 4)
                            if (!hexStr.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                                error("Invalid unicode escape '\\u$hexStr'")
                            }
                            sb.append(hexStr.toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("Invalid escape '\\$esc'")
                    }
                }
                else -> sb.append(ch)
            }
        }
        error("Unterminated string")
    }

    private fun readNumber(): Number {
        val start = pos
        if (peek() == '-') pos++
        while (pos < src.length && src[pos] in '0'..'9') pos++
        var isFloat = false
        if (peek() == '.') {
            isFloat = true
            pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        if (peek() == 'e' || peek() == 'E') {
            isFloat = true
            pos++
            if (peek() == '+' || peek() == '-') pos++
            while (pos < src.length && src[pos] in '0'..'9') pos++
        }
        val token = src.substring(start, pos)
        return if (isFloat) token.toDouble() else token.toLong()
    }
}
