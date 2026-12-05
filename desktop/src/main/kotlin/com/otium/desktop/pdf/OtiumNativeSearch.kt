package com.otium.desktop.pdf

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
                val cleanSnippet = pageText
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .take(110)
                PdfSearchHit(
                    pageNumber = index + 1,
                    matchCount = count,
                    snippet = cleanSnippet
                )
            } else null
        }
    }

    private fun fallbackCount(text: String, query: String): Int {
        var count = 0
        var start = 0
        while (true) {
            val idx = text.indexOf(query, startIndex = start, ignoreCase = true)
            if (idx < 0) break
            count++
            start = idx + query.length
        }
        return count
    }
}
