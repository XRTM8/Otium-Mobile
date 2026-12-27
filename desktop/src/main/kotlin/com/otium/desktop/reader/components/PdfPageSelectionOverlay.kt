package com.otium.desktop.reader.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.desktop.pdf.PdfTextPositionExtractor
import com.otium.desktop.pdf.PdfWordBox
import com.otium.shared.core.NormalizedCropRect
import com.otium.shared.core.OtiumHighlightColor
import java.awt.Cursor
import kotlin.math.max
import kotlin.math.min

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

    // Only extract word boxes when selection mode is explicitly active so scrolling/zooming stays fast.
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
            val dist = kotlin.math.hypot((e.x - s.x).toDouble(), (e.y - s.y).toDouble())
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

    Box(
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
        if (selectedWords.isNotEmpty()) {
            val previewRects = remember(selectedWords, cropRect) {
                PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                    words = selectedWords,
                    pageNumber = pageNumber,
                    colorHex = "#3B82F6"
                ).map { PdfHighlightGeometry.mapHighlightToCrop(it, cropRect) }
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                previewRects.forEach { r ->
                    drawRect(
                        color = Color(0x503B82F6),
                        topLeft = Offset(r.xFraction * size.width, r.yFraction * size.height),
                        size = Size(r.wFraction * size.width, r.hFraction * size.height)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(selectedWords.joinToString(" ") { it.text }))
                            dragStart = null; dragEnd = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyAllText, modifier = Modifier.size(16.dp))
                    }
                    OtiumHighlightColor.entries.forEach { hlColor ->
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hlColor.badgeArgb))
                                .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                .clickable {
                                    // Emit ONE merged highlight per visual line (not 1 per word).
                                    val mergedHighlights = PdfHighlightGeometry.mergeWordsIntoLineHighlights(
                                        words = selectedWords,
                                        pageNumber = pageNumber,
                                        colorHex = hlColor.hex
                                    )
                                    onAddHighlights(mergedHighlights)
                                    dragStart = null; dragEnd = null
                                }
                        )
                    }
                    IconButton(
                        onClick = {
                            onAddNoteWithText(pageNumber, selectedWords.joinToString(" ") { it.text })
                            dragStart = null; dragEnd = null
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = strings.addNote, modifier = Modifier.size(16.dp))
                    }
                    IconButton(
                        onClick = { dragStart = null; dragEnd = null },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = strings.cancel, modifier = Modifier.size(14.dp))
                    }
                }
            }
        }
    }
}
