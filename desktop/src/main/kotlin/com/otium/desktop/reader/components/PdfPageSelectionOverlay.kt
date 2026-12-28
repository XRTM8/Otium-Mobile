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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
        PdfSelectionMath.selectWordsInDragRange(words, dragStart, dragEnd, cropRect)
    }
    val orderedSnippet = remember(selectedWords) {
        PdfHighlightGeometry.buildOrderedSnippet(selectedWords, maxChars = 1200)
    }
    val previewRects = remember(selectedWords, cropRect, activeColor) {
        if (selectedWords.isEmpty()) emptyList()
        else PdfHighlightGeometry.mergeWordsIntoLineHighlights(
            words = selectedWords,
            pageNumber = pageNumber,
            colorHex = activeColor.hex,
            snippet = orderedSnippet.take(240)
        ).map { PdfHighlightGeometry.mapHighlightToCrop(it, cropRect) }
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
                    drawRoundedHighlightBand(
                        xFraction = r.xFraction,
                        yFraction = r.yFraction,
                        wFraction = r.wFraction,
                        hFraction = r.hFraction,
                        fillColor = selectionAccent.copy(alpha = 0.26f),
                        strokeColor = selectionAccent.copy(alpha = 0.52f),
                        strokeWidth = 1.2f
                    )
                }
            }
        }

        val barWPx = with(density) { 296.dp.toPx() }.coerceAtMost((containerW - 16f).coerceAtLeast(180f))
        val barHPx = with(density) { 44.dp.toPx() }
        val marginPx = with(density) { 8.dp.toPx() }

        val barOffset = if (previewRects.isNotEmpty()) {
            PdfSelectionMath.computeFloatingBarOffset(
                anchorCenterXNorm = (previewRects.minOf { it.xFraction } + previewRects.maxOf { it.xFraction + it.wFraction }) * 0.5f,
                anchorTopNorm = previewRects.minOf { it.yFraction },
                anchorBottomNorm = previewRects.maxOf { it.yFraction + it.hFraction },
                containerW = containerW,
                containerH = containerH,
                barW = barWPx,
                barH = barHPx,
                margin = marginPx
            )
        } else IntOffset(marginPx.toInt(), marginPx.toInt())

        AnimatedVisibility(
            visible = selectedWords.isNotEmpty(),
            enter = fadeIn() + scaleIn(initialScale = 0.94f),
            exit = fadeOut() + scaleOut(targetScale = 0.94f),
            modifier = Modifier.offset { barOffset }.pointerHoverIcon(PointerIcon.Default)
        ) {
            SelectionActionBar(
                activeColor = activeColor,
                strings = strings,
                onCopy = {
                    if (orderedSnippet.isNotBlank()) clipboard.setText(AnnotatedString(orderedSnippet))
                    dragStart = null; dragEnd = null
                },
                onSelectColor = { hlColor ->
                    activeColor = hlColor
                    onAddHighlights(
                        PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                            words = selectedWords,
                            pageNumber = pageNumber,
                            colorHex = hlColor.hex,
                            snippet = orderedSnippet.take(240)
                        )
                    )
                    dragStart = null; dragEnd = null
                },
                onAddNote = {
                    if (orderedSnippet.isNotBlank()) onAddNoteWithText(pageNumber, orderedSnippet)
                    dragStart = null; dragEnd = null
                },
                onCancel = { dragStart = null; dragEnd = null }
            )
        }
    }
}
