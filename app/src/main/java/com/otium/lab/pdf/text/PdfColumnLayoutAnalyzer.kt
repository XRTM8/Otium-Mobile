package com.otium.lab.pdf.text

import com.otium.lab.pdf.model.PdfTextSpan

/**
 * Detects multi-column layouts from extracted text spans and orders spans
 * in natural column-by-column reading order, grouping lines into paragraphs
 * for Reflow Reader Mode and accurate selection.
 */
object PdfColumnLayoutAnalyzer {

    fun orderSpansReadingOrder(
        spans: List<PdfTextSpan>,
        isRtlDocument: Boolean = false
    ): List<PdfTextSpan> {
        if (spans.size < 6) {
            return spans.sortedWith(compareBy({ it.lineIndex }, { it.charStart }))
        }

        val splitX = detectTwoColumnSplitX(spans) ?: return spans.sortedWith(
            compareBy({ it.lineIndex }, { it.charStart })
        )

        val lineComparator = compareBy<PdfTextSpan>(
            { (it.normTop / 0.012f).toInt() },
            { if (isRtlDocument) -it.normRight else it.normLeft }
        )

        val crossing = spans.filter { it.normLeft < splitX - 0.015f && it.normRight > splitX + 0.015f }
        val bodySpans = spans.filterNot { it.normLeft < splitX - 0.015f && it.normRight > splitX + 0.015f }
        val minBodyTop = bodySpans.minOfOrNull { it.normTop } ?: 0f
        val maxBodyBottom = bodySpans.maxOfOrNull { it.normBottom } ?: 1f

        val headers = crossing.filter { it.normBottom <= minBodyTop + 0.02f }.sortedWith(lineComparator)
        val footers = crossing.filter { it.normTop >= maxBodyBottom - 0.02f && it !in headers }.sortedWith(lineComparator)
        val inlineCrossing = crossing.filter { it !in headers && it !in footers }

        val leftCol = (bodySpans + inlineCrossing).filter { (it.normLeft + it.normRight) / 2f < splitX }
            .sortedWith(lineComparator)
        val rightCol = (bodySpans + inlineCrossing).filter { (it.normLeft + it.normRight) / 2f >= splitX }
            .sortedWith(lineComparator)

        return if (isRtlDocument) headers + rightCol + leftCol + footers else headers + leftCol + rightCol + footers
    }

    fun detectTwoColumnSplitX(spans: List<PdfTextSpan>): Float? {
        if (spans.size < 10) return null
        val candidates = listOf(0.46f, 0.48f, 0.50f, 0.52f, 0.54f)
        for (mid in candidates) {
            val crossing = spans.count { it.normLeft < mid - 0.015f && it.normRight > mid + 0.015f }
            val leftCount = spans.count { it.normRight <= mid }
            val rightCount = spans.count { it.normLeft >= mid }
            if (crossing <= spans.size * 0.08f && leftCount >= 4 && rightCount >= 4) {
                return mid
            }
        }
        return null
    }

    fun buildReflowParagraphs(
        spans: List<PdfTextSpan>,
        isRtlDocument: Boolean = false
    ): List<String> {
        if (spans.isEmpty()) return emptyList()
        val ordered = orderSpansReadingOrder(spans, isRtlDocument)
        val paragraphs = mutableListOf<String>()
        val currentPara = StringBuilder()
        var lastTop = -1f
        var lastLineHeight = 0.02f

        for (span in ordered) {
            val h = (span.normBottom - span.normTop).coerceIn(0.01f, 0.08f)
            if (lastTop >= 0f) {
                val dy = span.normTop - lastTop
                if (dy > lastLineHeight * 1.9f || dy < -0.1f) {
                    val text = currentPara.toString().trim()
                    if (text.isNotEmpty()) paragraphs.add(text)
                    currentPara.clear()
                } else if (currentPara.isNotEmpty()) {
                    currentPara.append(' ')
                }
            }
            currentPara.append(span.text)
            lastTop = span.normTop
            lastLineHeight = (lastLineHeight + h) / 2f
        }
        val tail = currentPara.toString().trim()
        if (tail.isNotEmpty()) paragraphs.add(tail)
        return paragraphs
    }
}
