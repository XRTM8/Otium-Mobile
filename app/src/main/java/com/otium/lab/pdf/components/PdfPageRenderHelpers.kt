package com.otium.lab.pdf.components

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntSize
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.model.NormalizedRect
import com.otium.lab.pdf.model.PdfSearchMatch
import com.otium.lab.pdf.model.PdfTextSpan
import com.otium.lab.pdf.text.PdfSearchEngine
import com.otium.lab.pdf.util.PdfMarginCropper
import com.otium.lab.pdf.util.PdfViewportTileMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class RenderedPageResult(
    val bitmap: Bitmap,
    val cropBounds: NormalizedRect?
)

internal suspend fun renderPageWithOptionalCrop(
    renderer: NativePdfRenderer,
    pageIndex: Int,
    targetWidth: Int,
    cropMargins: Boolean
): RenderedPageResult {
    val baseBmp = renderer.renderPage(pageIndex, targetWidth = targetWidth)
    if (!cropMargins) return RenderedPageResult(baseBmp, null)
    val bounds = withContext(Dispatchers.Default) { PdfMarginCropper.computeContentBounds(baseBmp) }
    val hasCrop = bounds.left > 0.02f || bounds.top > 0.02f || bounds.right < 0.98f || bounds.bottom < 0.98f
    if (!hasCrop) return RenderedPageResult(baseBmp, null)
    val cropped = renderer.renderRegion(
        pageIndex = pageIndex,
        normLeft = bounds.left,
        normTop = bounds.top,
        normRight = bounds.right,
        normBottom = bounds.bottom,
        targetWidth = targetWidth
    )
    return if (cropped != null) RenderedPageResult(cropped, bounds) else RenderedPageResult(baseBmp, null)
}

internal fun computeZoomDisplayRegion(
    bounds: Rect?,
    zoomScale: Float,
    zoomOffsetX: Float,
    zoomOffsetY: Float,
    viewportSize: IntSize
): NormalizedRect? {
    if (bounds != null && bounds.width > 1f && bounds.height > 1f && viewportSize.width > 0 && viewportSize.height > 0) {
        val rawL = ((0f - bounds.left) / bounds.width).coerceIn(0f, 1f)
        val rawR = ((viewportSize.width.toFloat() - bounds.left) / bounds.width).coerceIn(0f, 1f)
        val rawT = ((0f - bounds.top) / bounds.height).coerceIn(0f, 1f)
        val rawB = ((viewportSize.height.toFloat() - bounds.top) / bounds.height).coerceIn(0f, 1f)
        if (rawR - rawL > 0.04f && rawB - rawT > 0.04f) {
            val padX = (rawR - rawL) * 0.06f
            val padY = (rawB - rawT) * 0.06f
            val l = (rawL - padX).coerceIn(0f, 0.92f)
            val r = (rawR + padX).coerceIn(l + 0.08f, 1f)
            val t = (rawT - padY).coerceIn(0f, 0.92f)
            val b = (rawB + padY).coerceIn(t + 0.08f, 1f)
            return NormalizedRect(l, t, r, b)
        }
        return null
    }
    return PdfViewportTileMath.computeVisiblePageRegion(zoomScale, zoomOffsetX, zoomOffsetY, viewportSize)
}

internal fun filterSearchMatchedSpans(
    pageSpans: List<PdfTextSpan>,
    searchQuery: String,
    matches: List<PdfSearchMatch>
): List<PdfTextSpan> {
    if (matches.isEmpty() || pageSpans.isEmpty() || searchQuery.isBlank()) return emptyList()
    val hasExactOffsets = pageSpans.any { it.charEnd > 0 }
    if (hasExactOffsets) {
        return pageSpans.filter { span ->
            span.charStart >= 0 && matches.any { m -> span.charEnd > m.startOffset && span.charStart < m.endOffset }
        }
    }
    val snippets = matches.map { it.matchText }
    return pageSpans.filter { span ->
        snippets.any { snippet -> PdfSearchEngine.matchesToken(span.text, searchQuery, snippet) }
    }
}
