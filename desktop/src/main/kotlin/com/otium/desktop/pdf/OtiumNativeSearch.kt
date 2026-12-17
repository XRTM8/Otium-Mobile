package com.otium.desktop.pdf

import com.otium.shared.core.SharedArabicSearchMatcher
import com.sun.jna.Library
import com.sun.jna.Native
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PdfSearchHit(
    val pageNumber: Int,
    val matchCount: Int,
    val snippet: String
)

private interface OtiumBridgeNative : Library {
    fun otium_count_arabic_matches(text: String, query: String): Int
}

object OtiumNativeSearch {
    private val nativeLib: OtiumBridgeNative? by lazy {
        runCatching {
            Native.load("otium_bridge", OtiumBridgeNative::class.java)
        }.onFailure { err ->
            System.err.println("OtiumNativeSearch: otium_bridge unavailable, using shared-core fallback: ${err.message}")
        }.getOrNull()
    }

    val isNativeActive: Boolean
        get() = nativeLib != null

    fun countMatches(text: String, query: String): Int {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || text.isEmpty()) return 0
        val lib = nativeLib
        if (lib != null) {
            return runCatching { lib.otium_count_arabic_matches(text, trimmed) }.getOrElse {
                fallbackCount(text, trimmed)
            }
        }
        return fallbackCount(text, trimmed)
    }

    suspend fun searchDocument(filePath: String, query: String): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext emptyList()
        val pages = DesktopPdfRenderer.extractPagesText(filePath)
        pages.mapIndexedNotNull { index, pageText ->
            val count = countMatches(pageText, trimmed)
            if (count > 0) {
                val normalized = pageText.replace(Regex("\\s+"), " ").trim()
                val firstTerm = trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
                val matchIdx = if (firstTerm.isNotEmpty()) {
                    SharedArabicSearchMatcher.findArabicMatches(normalized, firstTerm).firstOrNull()?.startOffset
                        ?: normalized.indexOf(firstTerm, ignoreCase = true)
                } else -1
                val cleanSnippet = if (matchIdx >= 0 && normalized.length > 110) {
                    val start = (matchIdx - 40).coerceAtLeast(0)
                    val end = (start + 110).coerceAtMost(normalized.length)
                    val prefix = if (start > 0) "…" else ""
                    val suffix = if (end < normalized.length) "…" else ""
                    prefix + normalized.substring(start, end) + suffix
                } else {
                    normalized.take(110)
                }
                PdfSearchHit(
                    pageNumber = index + 1,
                    matchCount = count,
                    snippet = cleanSnippet
                )
            } else null
        }
    }

    private fun fallbackCount(text: String, query: String): Int {
        val isSingleWord = !query.any { it.isWhitespace() }
        if (isSingleWord) {
            val qStem = SharedArabicSearchMatcher.arabicLightStem(query)
            if (qStem.length >= 3) {
                val stemmed = Regex("[\\p{L}\\p{N}]+").findAll(text).count { match ->
                    SharedArabicSearchMatcher.arabicLightStem(match.value) == qStem
                }
                if (stemmed > 0) return stemmed
            }
        }
        return SharedArabicSearchMatcher.findArabicMatches(text, query).size
    }
}
