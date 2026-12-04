package com.otium.lab.pdf.text

/**
 * Pure-Kotlin port of otium-core's Arabic normalization, offset-mapped matching,
 * and light morphological stemming. Eliminates JNI/JNA overhead during search.
 */
object ArabicSearchMatcher {

    data class MatchOffset(val startOffset: Int, val endOffset: Int)

    fun normalizeArabicChar(ch: Char): Char? {
        val code = ch.code
        return when {
            code in 0x0610..0x061A || code in 0x064B..0x065F || code == 0x0670 || code in 0x06D6..0x06ED -> null
            code == 0x0640 -> null // Tatweel / Kashida
            code in 0x200B..0x200F || code in 0x202A..0x202E || code in 0x2066..0x2069 || code == 0xFEFF -> null
            code == 0x0622 || code == 0x0623 || code == 0x0625 || code == 0x0671 -> '\u0627' // Bare Alef
            code == 0x0649 || code == 0x0626 -> '\u064A' // Yaa
            code == 0x0624 -> '\u0648' // Waw
            code == 0x0629 -> '\u0647' // Taa Marbuta -> Haa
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

        if (norm.length >= 5 && (norm.endsWith("هما") || norm.endsWith("تما"))) {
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
}
