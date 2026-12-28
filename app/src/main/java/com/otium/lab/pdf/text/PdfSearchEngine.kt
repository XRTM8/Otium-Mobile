package com.otium.lab.pdf.text

import android.net.Uri
import com.otium.lab.pdf.model.PdfSearchMatch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

object PdfSearchEngine {

    suspend fun search(
        extractor: PdfTextExtractor,
        uri: Uri,
        pageCount: Int,
        query: String,
        maxResults: Int = 100,
        onProgress: ((List<PdfSearchMatch>) -> Unit)? = null
    ): List<PdfSearchMatch> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty() || pageCount <= 0 || maxResults <= 0) return@withContext emptyList()

        val bulkCached = runCatching { extractor.getBulkCachedTexts(uri) }.getOrDefault(emptyMap())
        val results = mutableListOf<PdfSearchMatch>()
        for (page in 0 until pageCount) {
            coroutineContext.ensureActive()
            val pageText = bulkCached[page] ?: extractor.extractPageText(uri, page)
            if (pageText.isBlank()) continue
            val beforeSize = results.size

            val matches = ArabicSearchMatcher.findArabicMatches(pageText, trimmed)
            for (m in matches) {
                val start = m.startOffset.coerceIn(0, pageText.length)
                val end = m.endOffset.coerceIn(start, pageText.length)
                val snippet = if (end > start) pageText.substring(start, end) else trimmed
                results.add(
                    PdfSearchMatch(
                        pageIndex = page,
                        matchText = snippet,
                        startOffset = start,
                        endOffset = end
                    )
                )
                if (results.size >= maxResults) {
                    onProgress?.let { cb -> withContext(Dispatchers.Main) { cb(results.toList()) } }
                    return@withContext results
                }
            }
            if (results.size > beforeSize && onProgress != null) {
                val snapshot = results.toList()
                withContext(Dispatchers.Main) { onProgress(snapshot) }
            }
        }
        results
    }

    fun matchesToken(spanText: String, query: String, matchedSnippet: String?): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        val cleanSpan = spanText.trim()
        if (cleanSpan.isEmpty()) return false

        val normSpan = ArabicSearchMatcher.normalizeArabicText(cleanSpan)
        val normQ = ArabicSearchMatcher.normalizeArabicText(q)
        if (cleanSpan.contains(q, ignoreCase = true) || (normQ.isNotEmpty() && normSpan.contains(normQ, ignoreCase = true))) {
            return true
        }
        val strippedSpan = normSpan.trim { it in "،؛؟«»()[]{}—–.-:\"'“”‘’/\\﴿﴾…•,!?;:" }
        if (!matchedSnippet.isNullOrBlank()) {
            val tokens = matchedSnippet.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (tokens.any { t ->
                    val normT = ArabicSearchMatcher.normalizeArabicText(t).trim { it in "،؛؟«»()[]{}—–.-:\"'“”‘’/\\﴿﴾…•,!?;:" }
                    cleanSpan.contains(t, ignoreCase = true) ||
                        (normT.isNotEmpty() && strippedSpan.contains(normT, ignoreCase = true)) ||
                        (cleanSpan.length >= 2 && t.contains(cleanSpan, ignoreCase = true)) ||
                        (strippedSpan.length >= 2 && normT.contains(strippedSpan, ignoreCase = true)) ||
                        (strippedSpan.isNotEmpty() && strippedSpan.equals(normT, ignoreCase = true))
                }
            ) {
                return true
            }
        }
        val qTokens = q.split(Regex("\\s+")).filter { it.isNotBlank() }
        val spanStem = ArabicSearchMatcher.arabicLightStem(strippedSpan.ifEmpty { cleanSpan })
        return spanStem.isNotEmpty() && qTokens.any {
            val qStem = ArabicSearchMatcher.arabicLightStem(it.trim { c -> c in "،؛؟«»()[]{}—–.-:\"'“”‘’/\\﴿﴾…•,!?;:" })
            qStem.isNotEmpty() && qStem == spanStem
        }
    }
}
