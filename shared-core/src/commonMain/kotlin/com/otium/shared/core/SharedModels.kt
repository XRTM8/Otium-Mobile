package com.otium.shared.core

enum class OtiumHighlightColor(val hex: String, val fillArgb: Long, val badgeArgb: Long) {
    YELLOW("#FFD54F", 0x55FFD54F, 0xFFFFB300),
    GREEN("#81C784", 0x5581C784, 0xFF4CAF50),
    PINK("#F48FB1", 0x55F48FB1, 0xFFE91E63),
    BLUE("#64B5F6", 0x5564B5F6, 0xFF2196F3),
    VIOLET("#A855F7", 0x55A855F7, 0xFFA855F7),
    BURGUNDY("#881337", 0x55881337, 0xFF881337);

    companion object {
        fun fromHex(hex: String?): OtiumHighlightColor =
            entries.firstOrNull { it.hex.equals(hex, ignoreCase = true) } ?: YELLOW
    }
}

data class SharedDocumentProgress(
    val title: String,
    val lastPage: Int,
    val totalPages: Int,
    val bookmarks: List<Int>,
    val updatedAtEpochMs: Long
)

object SharedLibrarySyncEngine {
    fun mergeProgress(local: SharedDocumentProgress, remote: SharedDocumentProgress): SharedDocumentProgress {
        val mergedBookmarks = (local.bookmarks + remote.bookmarks).filter { it > 0 }.distinct().sorted()
        val maxPages = maxOf(local.totalPages, remote.totalPages, 1)
        val chosenPage = if (remote.updatedAtEpochMs >= local.updatedAtEpochMs) {
            remote.lastPage.coerceIn(1, maxPages)
        } else {
            local.lastPage.coerceIn(1, maxPages)
        }
        return local.copy(
            lastPage = chosenPage,
            totalPages = maxPages,
            bookmarks = mergedBookmarks,
            updatedAtEpochMs = maxOf(local.updatedAtEpochMs, remote.updatedAtEpochMs)
        )
    }
}

object SemverUtils {
    fun isNewer(remote: String, current: String): Boolean {
        val rParts = remote.trim().removePrefix("v").removePrefix("V").split("-", "+")[0].split(".").mapNotNull { it.toIntOrNull() }
        val cParts = current.trim().removePrefix("v").removePrefix("V").split("-", "+")[0].split(".").mapNotNull { it.toIntOrNull() }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}

object SharedArabicSearchMatcher {
    data class MatchOffset(val startOffset: Int, val endOffset: Int)

    fun normalizeArabicChar(ch: Char): Char? {
        val code = ch.code
        return when {
            code in 0x0610..0x061A || code in 0x064B..0x065F || code == 0x0670 || code in 0x06D6..0x06ED -> null
            code == 0x0640 -> null // Tatweel / Kashida
            code in 0x200B..0x200F || code in 0x202A..0x202E || code in 0x2066..0x2069 || code == 0xFEFF -> null
            code == 0x0622 || code == 0x0623 || code == 0x0625 || code == 0x0671 -> '\u0627'
            code == 0x0649 || code == 0x0626 || code == 0x06CC -> '\u064A'
            code == 0x06A9 -> '\u0643'
            code == 0x0624 -> '\u0648'
            code == 0x0629 -> '\u0647'
            code in 0x0660..0x0669 -> ('0'.code + (code - 0x0660)).toChar()
            code in 0x06F0..0x06F9 -> ('0'.code + (code - 0x06F0)).toChar()
            ch in 'A'..'Z' -> ch.lowercaseChar()
            else -> ch
        }
    }

    fun normalizeArabicText(input: String): String {
        val sb = StringBuilder(input.length)
        for (i in 0 until input.length) {
            normalizeArabicChar(input[i])?.let { sb.append(it) }
        }
        return sb.toString()
    }

    fun findArabicMatches(haystack: String, query: String): List<MatchOffset> {
        if (query.isBlank() || haystack.isEmpty()) return emptyList()

        val normSb = StringBuilder(haystack.length)
        val origStartMap = IntArray(haystack.length)
        val origEndMap = IntArray(haystack.length)
        var normLen = 0

        for (i in 0 until haystack.length) {
            val normCh = normalizeArabicChar(haystack[i])
            if (normCh != null) {
                origStartMap[normLen] = i
                origEndMap[normLen] = i + 1
                normSb.append(normCh)
                normLen++
            }
        }

        val normQuery = normalizeArabicText(query)
        val qLen = normQuery.length
        if (qLen == 0 || qLen > normLen) return emptyList()

        val normHaystack = normSb.toString()
        val results = mutableListOf<MatchOffset>()
        var idx = normHaystack.indexOf(normQuery, 0)
        while (idx >= 0) {
            val origStart = origStartMap[idx]
            var origEnd = origEndMap[idx + qLen - 1]
            while (origEnd < haystack.length && normalizeArabicChar(haystack[origEnd]) == null) {
                origEnd++
            }
            results.add(MatchOffset(origStart, origEnd))
            idx = normHaystack.indexOf(normQuery, idx + qLen)
        }
        return results
    }

    fun arabicLightStem(word: String): String {
        var norm = normalizeArabicText(word)
        if (norm.length >= 7 && (norm.startsWith("وبال") || norm.startsWith("فبال") || norm.startsWith("وكال"))) {
            norm = norm.substring(4)
        } else if (norm.length >= 7 && norm.startsWith("ولل")) {
            norm = norm.substring(3)
        } else if (norm.length >= 6 && (norm.startsWith("وال") || norm.startsWith("فال") || norm.startsWith("بال") || norm.startsWith("كال"))) {
            norm = norm.substring(3)
        } else if (norm.length >= 5 && (norm.startsWith("ال") || norm.startsWith("لل"))) {
            norm = norm.substring(2)
        } else if (norm.length >= 4 && (norm[0] == 'و' || norm[0] == 'ف')) {
            norm = norm.substring(1)
        }

        if (norm.length >= 6 && (norm.endsWith("هما") || norm.endsWith("تما"))) {
            norm = norm.dropLast(3)
        } else if (norm.length >= 5 && (
                norm.endsWith("هم") || norm.endsWith("هن") || norm.endsWith("كم") ||
                norm.endsWith("كن") || norm.endsWith("نا") || norm.endsWith("ها") ||
                norm.endsWith("ان") || norm.endsWith("ين") || norm.endsWith("ون") || norm.endsWith("ات")
                )
        ) {
            norm = norm.dropLast(2)
        } else if (norm.length >= 4 && (norm.endsWith("ه") || norm.endsWith("ي") || norm.endsWith("ك"))) {
            norm = norm.dropLast(1)
        }
        return norm
    }

    private fun isWordSeparator(ch: Char): Boolean {
        return ch.isWhitespace() ||
            ch == '\u00A0' || ch == '\u2007' || ch == '\u202F' || ch == '\u200B' || ch == '\uFEFF' ||
            ch in "،؛؟«»()[]{}—–.-:\"'“”‘’/\\﴿﴾…•,!?;:"
    }

    private fun tokenizeWords(text: String): List<Triple<Int, Int, String>> {
        val tokens = mutableListOf<Triple<Int, Int, String>>()
        var start = -1
        for (i in 0 until text.length) {
            if (isWordSeparator(text[i])) {
                if (start >= 0) {
                    tokens.add(Triple(start, i, text.substring(start, i)))
                    start = -1
                }
            } else if (start < 0) {
                start = i
            }
        }
        if (start >= 0) {
            tokens.add(Triple(start, text.length, text.substring(start)))
        }
        return tokens
    }

    fun findArabicStemmedMatches(haystack: String, query: String): List<MatchOffset> {
        val queryStems = tokenizeWords(query).map { arabicLightStem(it.third) }.filter { it.isNotEmpty() }
        if (queryStems.isEmpty() || haystack.isEmpty()) return emptyList()

        val docWords = tokenizeWords(haystack)
        val qLen = queryStems.size
        if (docWords.size < qLen) return emptyList()

        val docStems = docWords.map { arabicLightStem(it.third) }
        val results = mutableListOf<MatchOffset>()
        var i = 0
        while (i + qLen <= docStems.size) {
            var matched = true
            for (j in 0 until qLen) {
                if (docStems[i + j] != queryStems[j]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                results.add(MatchOffset(docWords[i].first, docWords[i + qLen - 1].second))
                i += qLen
            } else {
                i++
            }
        }
        return results
    }

    fun findArabicStemmedOrExactMatches(haystack: String, query: String): List<MatchOffset> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || haystack.isEmpty()) return emptyList()
        val stemmed = findArabicStemmedMatches(haystack, trimmed)
        return if (stemmed.isNotEmpty()) stemmed else findArabicMatches(haystack, trimmed)
    }
}
