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

    @Test
    fun pageJumpHistoryBoundsBothStacksAndHandlesZeroLimit() {
        val history = PageJumpHistory(maxEntries = 2)
        history.recordJump(1, 10)
        history.recordJump(10, 20)
        assertEquals(10, history.goBack(30))
        assertEquals(1, history.goBack(40))
        // Forward stack must stay bounded at maxEntries=2
        assertEquals(40, history.goForward(50))
        assertEquals(30, history.goForward(60))
        assertNull(history.goForward(70))

        val zeroHistory = PageJumpHistory(maxEntries = 0)
        zeroHistory.recordJump(1, 2)
        assertFalse(zeroHistory.canGoBack)
        assertNull(zeroHistory.goBack(2))
    }

    @Test
    fun semverSupportsUppercasePrefixAndSyncFiltersInvalidBookmarks() {
        assertTrue(SemverUtils.isNewer("V2.0.0", "v1.9.9"))
        assertFalse(SemverUtils.isNewer("V1.2.3", "1.2.3"))

        val merged = SharedLibrarySyncEngine.mergeProgress(
            local = SharedDocumentProgress("Book", 1, 20, listOf(-1, 0, 5), 100L),
            remote = SharedDocumentProgress("Book", 10, 20, listOf(0, 12), 200L)
        )
        assertEquals(listOf(5, 12), merged.bookmarks)
    }

    @Test
    fun arabicMatcherHandlesPersianFormsAndPdfSpaces() {
        assertEquals("كتاب", SharedArabicSearchMatcher.normalizeArabicText("کتاب"))
        assertEquals("مفيد", SharedArabicSearchMatcher.normalizeArabicText("مفید"))
        val haystack = "هذا\u00A0كِتَابٌ\u200Bمُفِيدٌ"
        val matches = SharedArabicSearchMatcher.findArabicStemmedMatches(haystack, "كتاب مفيد")
        assertEquals(1, matches.size)
        assertEquals("كِتَابٌ\u200Bمُفِيدٌ", haystack.substring(matches[0].startOffset, matches[0].endOffset))
    }

    @Test
    fun markdownExporterHandlesMultilineTitlesBlankHighlightsAndMultilineNotes() {
        val md = SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = "Line1\n  Line2",
            totalPages = 50,
            bookmarks = listOf(-2, 0, 10, 3, 10),
            highlights = listOf(
                ExportableHighlight(pageNumber = 4, text = "", note = "Figure note", colorHex = "#64B5F6"),
                ExportableHighlight(pageNumber = 2, text = "First line\n\nSecond line", colorHex = "#81C784")
            ),
            notes = listOf(
                ExportableNote(pageNumber = 7, text = "Summary line 1\nSummary line 2")
            )
        )
        assertTrue(md.startsWith("# Line1 Line2\n"))
        assertTrue(md.contains("p. 3, p. 10"))
        assertFalse(md.contains("p. 0"))
        assertTrue(md.contains("> First line\n>\n> Second line"))
        assertFalse(md.contains("> \n"))
        assertTrue(md.contains("### Page 4 · `[Blue]`\n\n**Note:** Figure note"))
        assertTrue(md.contains("- **Page 7:** Summary line 1\n  Summary line 2"))
    }

    @Test
    fun readingSessionTrackerAccumulatesSubSecondTurnsAndClampsPages() {
        val tracker = ReadingSessionTracker(totalPages = 20, initialPage = 99)
        tracker.onPageVisited(1, 0L)
        // Ten 1.5s page turns = 15s (would lose 5s under per-event integer truncation)
        for (i in 1..10) {
            tracker.onPageVisited(i + 1, i * 1500L)
        }
        val snap = tracker.snapshot(currentPage = -5)
        assertEquals(15L, snap.totalReadingSeconds)
        assertEquals(19, snap.pagesRemaining)
    }

    @Test
    fun autoCropDetectorGuardsOverflowAndInvalidParameters() {
        val tiny = ByteArray(16) { 0 }
        assertFalse(AutoCropDetector.detectContentBounds(tiny, width = 100_000, height = 100_000).isCropped)

        val w = 100
        val h = 100
        val pixels = ByteArray(w * h) { 255.toByte() }
        for (y in 20 until 80) {
            for (x in 20 until 80) {
                pixels[y * w + x] = 10.toByte()
            }
        }
        val crop = AutoCropDetector.detectContentBounds(
            luminance = pixels,
            width = w,
            height = h,
            paddingFraction = -1f,
            maxMarginFraction = 0.9f,
            minDarkPixelsPerLine = 0
        )
        assertTrue(crop.left < crop.right)
        assertTrue(crop.top < crop.bottom)
    }
}
