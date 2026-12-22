package com.otium.shared.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedCoreTests {

    @Test
    fun arabicNormalizationStripsDiacriticsAndUnifiesLetters() {
        val raw = "الكِتَابُ الإِلكترونيّ ١٢٣ — مَـدْرَسَة"
        val norm = SharedArabicSearchMatcher.normalizeArabicText(raw)
        assertEquals("الكتاب الالكتروني 123 — مدرسه", norm)
    }

    @Test
    fun arabicMatchOffsetsPointIntoOriginalTextWithDiacritics() {
        val text = "هذا الكِتَابُ مفيد جداً"
        val matches = SharedArabicSearchMatcher.findArabicMatches(text, "الكتاب")
        assertEquals(1, matches.size)
        val matched = text.substring(matches[0].startOffset, matches[0].endOffset)
        assertEquals("الكِتَابُ", matched)
    }

    @Test
    fun syncEnginePicksNewerTimestampAndMergesBookmarks() {
        val local = SharedDocumentProgress(
            title = "Book",
            lastPage = 10,
            totalPages = 100,
            bookmarks = listOf(3, 10),
            updatedAtEpochMs = 1000L
        )
        val remote = SharedDocumentProgress(
            title = "Book",
            lastPage = 42,
            totalPages = 100,
            bookmarks = listOf(10, 40),
            updatedAtEpochMs = 2000L
        )
        val merged = SharedLibrarySyncEngine.mergeProgress(local, remote)
        assertEquals(42, merged.lastPage)
        assertEquals(listOf(3, 10, 40), merged.bookmarks)
        assertEquals(2000L, merged.updatedAtEpochMs)
    }

    @Test
    fun semverComparisonHandlesPrefixAndPatch() {
        assertTrue(SemverUtils.isNewer("v3.11.2", "3.11.1"))
        assertTrue(SemverUtils.isNewer("4.0.0", "3.99.99"))
        assertFalse(SemverUtils.isNewer("3.11.1", "3.11.1"))
        assertFalse(SemverUtils.isNewer("3.10.9", "3.11.0"))
    }

    @Test
    fun pageJumpHistorySupportsBackForwardAndClearsForwardOnNewJump() {
        val history = PageJumpHistory(maxEntries = 3)
        history.recordJump(1, 10)
        history.recordJump(10, 25)
        assertEquals(10, history.goBack(25))
        assertEquals(1, history.goBack(10))
        assertNull(history.goBack(1))
        assertEquals(10, history.goForward(1))
        history.recordJump(10, 50)
        assertFalse(history.canGoForward)
    }
}
