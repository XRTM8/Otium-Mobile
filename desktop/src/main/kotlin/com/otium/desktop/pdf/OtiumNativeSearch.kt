package com.otium.desktop.pdf

import com.otium.shared.core.SharedArabicSearchMatcher
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

data class PdfSearchHit(
    val pageNumber: Int,
    val matchCount: Int,
    val snippet: String
)

private interface OtiumBridgeNative : Library {
    fun otium_count_arabic_matches(text: String, query: String): Int
    fun otium_find_arabic_matches_json(text: String, query: String): Pointer?
    fun otium_free_string(ptr: Pointer?)
}

object OtiumNativeSearch {
    private val nativeLib: OtiumBridgeNative? by lazy {
        runCatching {
            val options = mapOf(Library.OPTION_STRING_ENCODING to "UTF-8")
            Native.load("otium_bridge", OtiumBridgeNative::class.java, options)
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

    fun findMatchOffsets(text: String, query: String): List<SharedArabicSearchMatcher.MatchOffset> {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || text.isEmpty()) return emptyList()
        val lib = nativeLib
        if (lib != null) {
            val nativeOffsets = runCatching {
                val ptr = lib.otium_find_arabic_matches_json(text, trimmed) ?: return@runCatching null
                try {
                    val json = ptr.getString(0, "UTF-8").orEmpty()
                    parseOffsetPairs(json)
                } finally {
                    lib.otium_free_string(ptr)
                }
            }.getOrNull()
            if (nativeOffsets != null) return nativeOffsets
        }
        return SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(text, trimmed)
    }

    private fun parseOffsetPairs(json: String): List<SharedArabicSearchMatcher.MatchOffset> {
        if (json.isBlank() || json == "[]") return emptyList()
        val regex = Regex("""\[\s*(\d+)\s*,\s*(\d+)\s*]""")
        return regex.findAll(json).mapNotNull { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val e = m.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            if (e >= s) SharedArabicSearchMatcher.MatchOffset(s, e) else null
        }.toList()
    }

    private fun buildSnippet(pageText: String, query: String): String {
        val normalized = pageText.replace(Regex("\\s+"), " ").trim()
        val firstTerm = query.split(Regex("\\s+")).firstOrNull().orEmpty()
        val matchIdx = if (firstTerm.isNotEmpty()) {
            SharedArabicSearchMatcher.findArabicMatches(normalized, firstTerm).firstOrNull()?.startOffset
                ?: normalized.indexOf(firstTerm, ignoreCase = true)
        } else -1
        return if (matchIdx >= 0 && normalized.length > 110) {
            val start = (matchIdx - 40).coerceAtLeast(0)
            val end = (start + 110).coerceAtMost(normalized.length)
            val prefix = if (start > 0) "…" else ""
            val suffix = if (end < normalized.length) "…" else ""
            prefix + normalized.substring(start, end) + suffix
        } else {
            normalized.take(110)
        }
    }

    fun searchDocumentStream(filePath: String, query: String): Flow<PdfSearchHit> = flow {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@flow
        DesktopPdfRenderer.extractPagesTextFlow(filePath).collect { (pageNumber, pageText) ->
            val count = countMatches(pageText, trimmed)
            if (count > 0) {
                emit(
                    PdfSearchHit(
                        pageNumber = pageNumber,
                        matchCount = count,
                        snippet = buildSnippet(pageText, trimmed)
                    )
                )
            }
        }
    }.flowOn(Dispatchers.IO)

    suspend fun searchDocument(filePath: String, query: String): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        val results = mutableListOf<PdfSearchHit>()
        searchDocumentStream(filePath, query).collect { results.add(it) }
        results
    }

    private fun fallbackCount(text: String, query: String): Int {
        return SharedArabicSearchMatcher.findArabicStemmedOrExactMatches(text, query).size
    }
}
