package com.otium.shared.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SharedHighlightGeometryTest {

    @Test
    fun detectsArabicAndRtlAcrossStandardAndPresentationForms() {
        assertTrue(SharedHighlightGeometry.isArabicText("الكتاب"))
        assertTrue(SharedHighlightGeometry.isArabicText("\uFE8E\uFE91")) // Presentation Forms-B
        assertTrue(SharedHighlightGeometry.isArabicText("\uFB50")) // Presentation Forms-A
        assertFalse(SharedHighlightGeometry.isArabicText("Otium Reader"))

        assertTrue(SharedHighlightGeometry.isRtlText("שלום"))
        assertTrue(SharedHighlightGeometry.isRtlText("مرحبا"))
        assertFalse(SharedHighlightGeometry.isRtlText("Hello World"))
    }

    @Test
    fun mergeBoundsIntoLinesJoinsWordsPreservesColumnGutterAndFiltersDegenerate() {
        val merged = SharedHighlightGeometry.mergeBoundsIntoLines(
            listOf(
                SharedRect(0.10f, 0.20f, 0.20f, 0.23f),
                SharedRect(0.21f, 0.20f, 0.35f, 0.23f),
                // Right column separated by large gutter
                SharedRect(0.55f, 0.20f, 0.72f, 0.23f),
                // Next line below
                SharedRect(0.10f, 0.30f, 0.40f, 0.33f),
                // Degenerate / NaN bounds must be ignored
                SharedRect(0.20f, 0.20f, 0.20f, 0.25f),
                SharedRect(Float.NaN, 0.10f, 0.30f, 0.20f)
            )
        )
        assertEquals(3, merged.size)
        assertEquals(SharedRect(0.10f, 0.20f, 0.35f, 0.23f), merged[0])
        assertEquals(SharedRect(0.55f, 0.20f, 0.72f, 0.23f), merged[1])
        assertEquals(SharedRect(0.10f, 0.30f, 0.40f, 0.33f), merged[2])
    }

    @Test
    fun buildOrderedSnippetOrdersRtlRightToLeftAndLtrLeftToRight() {
        val arabicLine = listOf(
            SharedTextSpan("الثاني", SharedRect(0.30f, 0.20f, 0.45f, 0.23f)),
            SharedTextSpan("الأول", SharedRect(0.50f, 0.20f, 0.65f, 0.23f)),
            SharedTextSpan("  ", SharedRect(0.46f, 0.20f, 0.49f, 0.23f))
        )
        assertEquals("الأول الثاني", SharedHighlightGeometry.buildOrderedSnippet(arabicLine))

        val latinLines = listOf(
            SharedTextSpan("World", SharedRect(0.22f, 0.20f, 0.32f, 0.23f)),
            SharedTextSpan("Hello", SharedRect(0.10f, 0.20f, 0.20f, 0.23f)),
            SharedTextSpan("Line2", SharedRect(0.10f, 0.30f, 0.20f, 0.33f))
        )
        assertEquals("Hello World Line2", SharedHighlightGeometry.buildOrderedSnippet(latinLines))
    }

    @Test
    fun hitTestNoteAnchorSafePaddingAndCropMappingWork() {
        val raw = listOf(
            SharedRect(0.10f, 0.20f, 0.20f, 0.23f),
            SharedRect(0.22f, 0.20f, 0.35f, 0.23f)
        )
        // Gap at x=0.21 falls inside the merged line segment.
        assertTrue(SharedHighlightGeometry.hitTestMergedLines(0.21f, 0.215f, raw, toleranceX = 0f))
        assertFalse(SharedHighlightGeometry.hitTestMergedLines(0.80f, 0.80f, raw, toleranceX = 0.008f))

        val denseLines = listOf(
            SharedRect(0.10f, 0.20f, 0.80f, 0.23f),
            SharedRect(0.10f, 0.234f, 0.80f, 0.264f)
        )
        val (topPad, botPad) = SharedHighlightGeometry.computeSafeVerticalPadding(0, denseLines, canvasHeight = 1000f, desiredPadding = 6f)
        assertEquals(6f, topPad, 0.001f)
        assertTrue(botPad < 2f)

        val ltrAnchor = SharedHighlightGeometry.findNoteAnchorForMergedLines(denseLines, isRtl = false)
        val rtlAnchor = SharedHighlightGeometry.findNoteAnchorForMergedLines(denseLines, isRtl = true)
        assertNotNull(ltrAnchor)
        assertNotNull(rtlAnchor)
        assertEquals(0.80f, ltrAnchor.first, 0.001f)
        assertEquals(0.10f, rtlAnchor.first, 0.001f)
        assertNull(SharedHighlightGeometry.findNoteAnchorForMergedLines(emptyList(), isRtl = false))

        val crop = NormalizedCropRect(left = 0.1f, top = 0.1f, right = 0.9f, bottom = 0.9f)
        val mapped = SharedHighlightGeometry.mapRectToCrop(SharedRect(0.1f, 0.1f, 0.5f, 0.5f), crop)
        assertEquals(0f, mapped.left, 0.001f)
        assertEquals(0.5f, mapped.right, 0.001f)
        val (fx, fy) = SharedHighlightGeometry.displayToFullPoint(0.5f, 0.5f, crop)
        assertEquals(0.5f, fx, 0.001f)
        assertEquals(0.5f, fy, 0.001f)
    }

    @Test
    fun normalizeHighlightBoundsClampsSortsFiltersAndDeduplicates() {
        val normalized = SharedHighlightGeometry.normalizeHighlightBounds(
            listOf(
                SharedRect(0.10f, 0.40f, 0.50f, 0.43f),
                SharedRect(-0.05f, 0.10f, 0.30f, 0.14f),
                // Nearly identical duplicate of second rect (after clamping -0.05 -> 0f)
                SharedRect(0.001f, 0.101f, 0.301f, 0.140f),
                // Degenerate / NaN rects
                SharedRect(0.20f, 0.20f, 0.20f, 0.25f),
                SharedRect(Float.NaN, 0.1f, 0.3f, 0.2f)
            )
        )
        assertEquals(2, normalized.size)
        assertEquals(0f, normalized[0].left, 0.002f)
        assertEquals(0.10f, normalized[0].top, 0.002f)
        assertEquals(0.40f, normalized[1].top, 0.002f)
    }

    @Test
    fun opticalPaddingBaselinesAndContrastPaletteWorkAcrossThemes() {
        val line = SharedRect(0.10f, 0.20f, 0.70f, 0.23f)
        val (hPad, vPad) = SharedHighlightGeometry.computeOpticalLinePadding(line)
        assertTrue(hPad in 0.001f..0.012f)
        assertTrue(vPad in 0.001f..0.008f)
        assertEquals(0f to 0f, SharedHighlightGeometry.computeOpticalLinePadding(SharedRect(0.1f, 0.2f, 0.3f, 0.2f)))

        val underlineY = SharedHighlightGeometry.computeUnderlineBaselineY(line, canvasHeight = 1000f)
        val strikeY = SharedHighlightGeometry.computeStrikethroughY(line, canvasHeight = 1000f)
        val geoCenterY = line.centerY * 1000f
        assertTrue(underlineY > line.bottom * 1000f, "Underline should sit below descender bottom")
        assertTrue(strikeY < geoCenterY, "Strikethrough should sit slightly above geometric center")
        assertTrue(strikeY > line.top * 1000f, "Strikethrough should stay inside band")

        assertTrue(SharedHighlightGeometry.contrastCheckTintIsDark("#FFD54F")) // Yellow
        assertTrue(SharedHighlightGeometry.contrastCheckTintIsDark("#81C784")) // Green
        assertTrue(SharedHighlightGeometry.contrastCheckTintIsDark("#F48FB1")) // Pink
        assertTrue(SharedHighlightGeometry.contrastCheckTintIsDark("#64B5F6")) // Blue
        assertFalse(SharedHighlightGeometry.contrastCheckTintIsDark("#A855F7")) // Violet
        assertFalse(SharedHighlightGeometry.contrastCheckTintIsDark("#881337")) // Burgundy

        val light = SharedHighlightGeometry.resolveHighlightBlendPalette("#FFD54F", isDarkSurface = false)
        val dark = SharedHighlightGeometry.resolveHighlightBlendPalette("#881337", isDarkSurface = true)
        assertEquals(0.34f, light.fillAlpha, 0.001f)
        assertEquals(0f, light.edgeGlowAlpha, 0.001f)
        assertTrue(light.useDarkCheckTint)
        assertEquals(0.30f, dark.fillAlpha, 0.001f)
        assertTrue(dark.edgeGlowAlpha > 0f)
        assertFalse(dark.useDarkCheckTint)
        assertEquals("#FFD54F", SharedHighlightGeometry.resolveHighlightBlendPalette("invalid", false).colorHex)
    }
}
