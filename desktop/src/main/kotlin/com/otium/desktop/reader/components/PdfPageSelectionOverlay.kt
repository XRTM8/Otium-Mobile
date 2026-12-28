package com.otium.desktop.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfTextPositionExtractor
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.NormalizedCropRect
import com.otium.shared.core.OtiumHighlightColor
import java.awt.Cursor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun PdfPageSelectionOverlay(
    filePath: String,
    pageNumber: Int,
    strings: DesktopStrings,
    isSelectionModeActive: Boolean = false,
    cropRect: NormalizedCropRect? = null,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val clipboard = LocalClipboardManager.current
    var words by remember(filePath, pageNumber) { mutableStateOf<List<PdfWordBox>>(emptyList()) }
    var dragStart by remember(filePath, pageNumber) { mutableStateOf<Offset?>(null) }
    var dragEnd by remember(filePath, pageNumber) { mutableStateOf<Offset?>(null) }
    var activeColor by remember { mutableStateOf(OtiumHighlightColor.YELLOW) }

    LaunchedEffect(filePath, pageNumber, isSelectionModeActive) {
        if (!isSelectionModeActive) {
            dragStart = null
            dragEnd = null
            return@LaunchedEffect
        }
        if (words.isEmpty()) {
            words = PdfTextPositionExtractor.extractWords(filePath, pageNumber)
        }
    }

    if (!isSelectionModeActive) return

    val selectedWords = remember(words, dragStart, dragEnd, cropRect) {
        val s = dragStart
        val e = dragEnd
        if (s == null || e == null || words.isEmpty()) emptyList()
        else {
            val dist = hypot((e.x - s.x).toDouble(), (e.y - s.y).toDouble())
            if (dist < 0.008) emptyList()
            else {
                val (fullSx, fullSy) = PdfHighlightGeometry.displayToFullPoint(s.x, s.y, cropRect)
                val (fullEx, fullEy) = PdfHighlightGeometry.displayToFullPoint(e.x, e.y, cropRect)
                fun nearestIdx(px: Float, py: Float): Int {
                    var bestIdx = 0
                    var bestDist = Float.MAX_VALUE
                    words.forEachIndexed { idx, w ->
                        val cx = w.xFraction + w.wFraction * 0.5f
                        val cy = w.yFraction + w.hFraction * 0.5f
                        val dx = cx - px
                        val dy = (cy - py) * 2.2f
                        val d = dx * dx + dy * dy
                        if (d < bestDist) {
                            bestDist = d
                            bestIdx = idx
                        }
                    }
                    return bestIdx
                }
                val i1 = nearestIdx(fullSx, fullSy)
                val i2 = nearestIdx(fullEx, fullEy)
                words.subList(min(i1, i2), max(i1, i2) + 1)
            }
        }
    }

    val orderedSnippet = remember(selectedWords) {
        PdfHighlightGeometry.buildOrderedSnippet(selectedWords, maxChars = 1200)
    }

    val previewRects = remember(selectedWords, cropRect, activeColor) {
        if (selectedWords.isEmpty()) emptyList()
        else {
            PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                words = selectedWords,
                pageNumber = pageNumber,
                colorHex = activeColor.hex,
                snippet = orderedSnippet.take(240)
            ).map { PdfHighlightGeometry.mapHighlightToCrop(it, cropRect) }
        }
    }

    val selectionAccent = Color(0xFF3B82F6)
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .pointerHoverIcon(PointerIcon(Cursor(Cursor.TEXT_CURSOR)))
            .pointerInput(filePath, pageNumber, isSelectionModeActive) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val norm = Offset(
                            (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                            (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        )
                        dragStart = norm
                        dragEnd = norm
                    },
                    onDrag = { change, _ ->
                        change.consume()
                        dragEnd = Offset(
                            (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
                            (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        )
                    }
                )
            }
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        if (previewRects.isNotEmpty()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                previewRects.forEach { r ->
                    val h = r.hFraction * size.height
                    val padX = (h * 0.12f).coerceIn(1.5f, 3.5f)
                    val padY = (h * 0.04f).coerceIn(0.4f, 1.4f)
                    val left = (r.xFraction * size.width - padX).coerceAtLeast(0f)
                    val top = (r.yFraction * size.height - padY).coerceAtLeast(0f)
                    val right = (r.xFraction * size.width + r.wFraction * size.width + padX).coerceAtMost(size.width)
                    val bottom = (top + h + padY * 2f).coerceAtMost(size.height)
                    val radius = CornerRadius((h * 0.22f).coerceIn(2f, 5.5f))
                    val rectSize = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(2f))

                    drawRoundRect(
                        color = selectionAccent.copy(alpha = 0.26f),
                        topLeft = Offset(left, top),
                        size = rectSize,
                        cornerRadius = radius
                    )
                    drawRoundRect(
                        color = selectionAccent.copy(alpha = 0.52f),
                        topLeft = Offset(left, top),
                        size = rectSize,
                        cornerRadius = radius,
                        style = Stroke(width = 1.2f)
                    )
                }
            }
        }

        val anchorRect = remember(previewRects) {
            if (previewRects.isEmpty()) null
            else {
                val minX = previewRects.minOf { it.xFraction }
                val maxX = previewRects.maxOf { it.xFraction + it.wFraction }
                val minY = previewRects.minOf { it.yFraction }
                val maxY = previewRects.maxOf { it.yFraction + it.hFraction }
                Triple((minX + maxX) * 0.5f, minY, maxY)
            }
        }

        val barWPx = with(density) { 296.dp.toPx() }.coerceAtMost((containerW - 16f).coerceAtLeast(180f))
        val barHPx = with(density) { 44.dp.toPx() }
        val marginPx = with(density) { 8.dp.toPx() }

        val barOffset = anchorRect?.let { (cxNorm, topNorm, bottomNorm) ->
            val xPx = (cxNorm * containerW - barWPx * 0.5f)
                .coerceIn(marginPx, (containerW - barWPx - marginPx).coerceAtLeast(marginPx))
            val topPx = topNorm * containerH
            val bottomPx = bottomNorm * containerH
            val yPx = if (topPx - barHPx - marginPx >= 0f) {
                topPx - barHPx - marginPx
            } else {
                (bottomPx + marginPx).coerceAtMost((containerH - barHPx - marginPx).coerceAtLeast(marginPx))
            }
            IntOffset(xPx.roundToInt(), yPx.roundToInt())
        } ?: IntOffset(marginPx.roundToInt(), marginPx.roundToInt())

        AnimatedVisibility(
            visible = selectedWords.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier
                .offset { barOffset }
                .pointerHoverIcon(PointerIcon.Default)
        ) {
            SelectionActionBar(
                activeColor = activeColor,
                strings = strings,
                onCopy = {
                    if (orderedSnippet.isNotBlank()) {
                        clipboard.setText(AnnotatedString(orderedSnippet))
                    }
                    dragStart = null
                    dragEnd = null
                },
                onSelectColor = { hlColor ->
                    activeColor = hlColor
                    val mergedHighlights = PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                        words = selectedWords,
                        pageNumber = pageNumber,
                        colorHex = hlColor.hex,
                        snippet = orderedSnippet.take(240)
                    )
                    onAddHighlights(mergedHighlights)
                    dragStart = null
                    dragEnd = null
                },
                onAddNote = {
                    if (orderedSnippet.isNotBlank()) {
                        onAddNoteWithText(pageNumber, orderedSnippet)
                    }
                    dragStart = null
                    dragEnd = null
                },
                onCancel = {
                    dragStart = null
                    dragEnd = null
                }
            )
        }
    }
}
