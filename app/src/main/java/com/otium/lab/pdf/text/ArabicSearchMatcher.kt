package com.otium.lab.pdf.text

import com.otium.shared.core.SharedArabicSearchMatcher

/**
 * Delegates Arabic normalization, offset-mapped matching, and light stemming
 * to the KMP shared-core implementation.
 */
object ArabicSearchMatcher {

    data class MatchOffset(val startOffset: Int, val endOffset: Int)

    fun normalizeArabicChar(ch: Char): Char? = SharedArabicSearchMatcher.normalizeArabicChar(ch)

    fun normalizeArabicText(input: String): String = SharedArabicSearchMatcher.normalizeArabicText(input)

    fun findArabicMatches(haystack: String, query: String): List<MatchOffset> =
        SharedArabicSearchMatcher.findArabicMatches(haystack, query)
            .map { MatchOffset(it.startOffset, it.endOffset) }

    fun arabicLightStem(word: String): String = SharedArabicSearchMatcher.arabicLightStem(word)
}
