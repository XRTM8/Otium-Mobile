package com.otium.lab

import com.otium.lab.pdf.model.HighlightGeometry
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfHighlight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightGeometryTest {

    @Test
    fun isArabicTextDetectsStandardExtendedAndPresentationForms() {
        assertTrue(HighlightGeometry.isArabicText("مرحبا بالعالم"))
        assertTrue(HighlightGeometry.isArabicText("Hello كتب world"))
        // Arabic Presentation Form-B (frequently emitted by PDFBox)
        assertTrue(HighlightGeometry.isArabicText("\uFE8D\uFEDF\uFEE4\uFE9F\uFEA4\uFEA9"))
        // Arabic Presentation Form-A
        assertTrue(HighlightGeometry.isArabicText("\uFB50\uFB51"))
        // Arabic Supplement / Extended-A
        assertTrue(HighlightGeometry.isArabicText("\u0750\u08A0"))

        assertFalse(HighlightGeometry.isArabicText("Pure English 123!"))
        assertFalse(HighlightGeometry.isArabicText(""))
    }

    @Test
    fun mergeBoundsIntoLinesMergesSameLineAndPreservesColumnGutterAndRows() {
        val raw = listOf(
            // Line 1 left column (two adjacent words with small gap)
            NormalizedRect(0.10f, 0.20f, 0.18f, 0.23f),
            NormalizedRect(0.19f, 0.201f, 0.30f, 0.229f),
            // Line 1 right column (wide gutter gap > merge threshold)
            NormalizedRect(0.58f, 0.20f, 0.72f, 0.23f),
            // Line 2 left column (distinct vertical row)
            NormalizedRect(0.10f, 0.28f, 0.26f, 0.31f),
            // Degenerate zero-width rect should be filtered out
            NormalizedRect(0.40f, 0.20f, 0.40f, 0.23f)
        )

        val merged = HighlightGeometry.mergeBoundsIntoLines(raw)
        assertEquals(3, merged.size)

        // First merged band combines the two left-column words
        assertEquals(0.10f, merged[0].left, 0.001f)
        assertEquals(0.30f, merged[0].right, 0.001f)
        // Right column stays separate
        assertEquals(0.58f, merged[1].left, 0.001f)
        assertEquals(0.72f, merged[1].right, 0.001f)
        // Second line stays separate
        assertEquals(0.28f, merged[2].top, 0.001f)
        assertEquals(0.26f, merged[2].right, 0.001f)
    }

    @Test
    fun hitTestHighlightMatchesGapInsideMergedLineButMissesOutside() {
        val hl = PdfHighlight(
            id = "hl-gap",
            pageIndex = 0,
            text = "Hello world",
            colorArgb = 0xFFFACC15L,
            bounds = listOf(
                NormalizedRect(0.10f, 0.20f, 0.18f, 0.23f),
                NormalizedRect(0.20f, 0.20f, 0.30f, 0.23f)
            )
        )

        // Exactly inside the small horizontal gap (x = 0.19) between word 1 and word 2
        assertTrue(HighlightGeometry.hitTestHighlight(hl, normX = 0.19f, normY = 0.215f))
        // Clearly outside vertically
        assertFalse(HighlightGeometry.hitTestHighlight(hl, normX = 0.19f, normY = 0.40f))
        // Clearly outside horizontally
        assertFalse(HighlightGeometry.hitTestHighlight(hl, normX = 0.80f, normY = 0.215f))
    }

    @Test
    fun findNoteAnchorForMergedLinesRespectsLtrAndRtl() {
        assertNull(HighlightGeometry.findNoteAnchorForMergedLines(emptyList(), isRtl = false))

        val lines = listOf(
            NormalizedRect(0.15f, 0.20f, 0.85f, 0.23f),
            NormalizedRect(0.15f, 0.26f, 0.60f, 0.29f)
        )

        val ltrAnchor = HighlightGeometry.findNoteAnchorForMergedLines(lines, isRtl = false)
        assertNotNull(ltrAnchor)
        assertEquals(0.85f, ltrAnchor!!.first, 0.001f)
        assertEquals(0.20f, ltrAnchor.second, 0.001f)

        val rtlAnchor = HighlightGeometry.findNoteAnchorForMergedLines(lines, isRtl = true)
        assertNotNull(rtlAnchor)
        assertEquals(0.15f, rtlAnchor!!.first, 0.001f)
        assertEquals(0.20f, rtlAnchor.second, 0.001f)
    }

    @Test
    fun computeSafeVerticalPaddingClampsDenseAdjacentLines() {
        val denseLines = listOf(
            NormalizedRect(0.10f, 0.200f, 0.80f, 0.220f),
            NormalizedRect(0.10f, 0.221f, 0.80f, 0.241f) // only 0.001 * 1000 = 1px gap
        )
        val (top0, bot0) = HighlightGeometry.computeSafeVerticalPaddingPx(
            lineIndex = 0,
            lines = denseLines,
            canvasHeight = 1000f,
            desiredPaddingPx = 4f
        )
        assertEquals(4f, top0, 0.01f)
        assertTrue(bot0 < 1f)

        val spacedLines = listOf(
            NormalizedRect(0.10f, 0.20f, 0.80f, 0.22f),
            NormalizedRect(0.10f, 0.30f, 0.80f, 0.32f)
        )
        val (sTop, sBot) = HighlightGeometry.computeSafeVerticalPaddingPx(
            lineIndex = 0,
            lines = spacedLines,
            canvasHeight = 1000f,
            desiredPaddingPx = 4f
        )
        assertEquals(4f, sTop, 0.01f)
        assertEquals(4f, sBot, 0.01f)
    }
}
