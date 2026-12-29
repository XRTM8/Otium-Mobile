package com.otium.lab

import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfColumnLayoutAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RtlSelectionOrderingTest {

    @Test
    fun fullWidthArabicSectionWithSmallTableAboveStaysInLineOrder() {
        val spans = listOf(
            // Small 2-column table at top (crossing = 0, but body below crosses mid-page)
            PdfTextSpan("رأس_يمين", 0, 0.58f, 0.10f, 0.85f, 0.13f, lineIndex = 0, charStart = -1),
            PdfTextSpan("رأس_يسار", 0, 0.15f, 0.10f, 0.42f, 0.13f, lineIndex = 0, charStart = -1),
            PdfTextSpan("خلية_1_يمين", 0, 0.58f, 0.15f, 0.85f, 0.18f, lineIndex = 1, charStart = -1),
            PdfTextSpan("خلية_1_يسار", 0, 0.15f, 0.15f, 0.42f, 0.18f, lineIndex = 1, charStart = -1),
            PdfTextSpan("خلية_2_يمين", 0, 0.58f, 0.20f, 0.85f, 0.23f, lineIndex = 2, charStart = -1),
            PdfTextSpan("خلية_2_يسار", 0, 0.15f, 0.20f, 0.42f, 0.23f, lineIndex = 2, charStart = -1),
            // Full-width Arabic section below with crossing span (must prevent false 2-column split)
            PdfTextSpan("بداية_السطر_الأول_بعرض_كامل", 0, 0.25f, 0.35f, 0.88f, 0.38f, lineIndex = 3, charStart = -1),
            PdfTextSpan("بداية_الثاني", 0, 0.60f, 0.40f, 0.88f, 0.43f, lineIndex = 4, charStart = -1),
            PdfTextSpan("وسط_الثاني_يمتد", 0, 0.36f, 0.40f, 0.58f, 0.43f, lineIndex = 4, charStart = -1),
            PdfTextSpan("نهاية_الثاني", 0, 0.12f, 0.40f, 0.34f, 0.43f, lineIndex = 4, charStart = -1),
            PdfTextSpan("السطر_الثالث_اليمين", 0, 0.55f, 0.45f, 0.88f, 0.48f, lineIndex = 5, charStart = -1),
            PdfTextSpan("السطر_الثالث_اليسار", 0, 0.12f, 0.45f, 0.45f, 0.48f, lineIndex = 5, charStart = -1)
        )

        assertNull(PdfColumnLayoutAnalyzer.detectTwoColumnSplitX(spans))

        val ordered = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = true)
        val texts = ordered.map { it.text }
        assertEquals(
            listOf(
                "رأس_يمين", "رأس_يسار",
                "خلية_1_يمين", "خلية_1_يسار",
                "خلية_2_يمين", "خلية_2_يسار",
                "بداية_السطر_الأول_بعرض_كامل",
                "بداية_الثاني", "وسط_الثاني_يمتد", "نهاية_الثاني",
                "السطر_الثالث_اليمين", "السطر_الثالث_اليسار"
            ),
            texts
        )
    }

    @Test
    fun genuineTwoColumnArabicDocumentSplitsRightColumnThenLeftColumn() {
        val rightCol = (0 until 6).map { i ->
            val top = 0.10f + i * 0.06f
            PdfTextSpan("يمين_$i", 0, 0.56f, top, 0.88f, top + 0.03f, lineIndex = i, charStart = -1)
        }
        val leftCol = (0 until 6).map { i ->
            val top = 0.10f + i * 0.06f
            PdfTextSpan("يسار_$i", 0, 0.12f, top, 0.44f, top + 0.03f, lineIndex = i, charStart = -1)
        }
        val ordered = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(leftCol + rightCol, isRtlDocument = true)
        assertEquals(
            listOf(
                "يمين_0", "يمين_1", "يمين_2", "يمين_3", "يمين_4", "يمين_5",
                "يسار_0", "يسار_1", "يسار_2", "يسار_3", "يسار_4", "يسار_5"
            ),
            ordered.map { it.text }
        )
    }

    @Test
    fun singleColumnOrderingIgnoresScrambledLineIndexAndNegativeCharStart() {
        val spans = listOf(
            PdfTextSpan("يسار_أسفل", 0, 0.12f, 0.40f, 0.40f, 0.43f, lineIndex = 0, charStart = -1),
            PdfTextSpan("يمين_أعلى", 0, 0.60f, 0.15f, 0.88f, 0.18f, lineIndex = 9, charStart = -1),
            PdfTextSpan("يمين_أسفل", 0, 0.60f, 0.40f, 0.88f, 0.43f, lineIndex = 1, charStart = -1),
            PdfTextSpan("يسار_أعلى", 0, 0.12f, 0.15f, 0.40f, 0.18f, lineIndex = 8, charStart = -1)
        )
        val ordered = PdfColumnLayoutAnalyzer.orderSpansReadingOrder(spans, isRtlDocument = true)
        assertEquals(
            listOf("يمين_أعلى", "يسار_أعلى", "يمين_أسفل", "يسار_أسفل"),
            ordered.map { it.text }
        )
    }
}
