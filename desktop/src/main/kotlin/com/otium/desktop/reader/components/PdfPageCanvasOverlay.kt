package com.otium.desktop.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.protocol.BeamPoint
import java.awt.Cursor
import kotlin.math.roundToInt

internal fun highlightFillColorFor(
    colorHex: String,
    pageColorMode: PageColorMode,
    emphasized: Boolean = false
): Color {
    val parsed = OtiumHighlightColor.fromHex(colorHex)
    val base = Color(parsed.badgeArgb)
    return when (pageColorMode) {
        PageColorMode.NORMAL -> base.copy(alpha = if (emphasized) 0.44f else 0.30f)
        PageColorMode.CREAM -> lerp(base, Color(0xFFFFF8E1), 0.10f).copy(alpha = if (emphasized) 0.46f else 0.33f)
        PageColorMode.DARK -> lerp(base, Color.White, 0.18f).copy(alpha = if (emphasized) 0.44f else 0.30f)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PageAnnotationsOverlay(
    highlights: List<DesktopHighlight>,
    pageColorMode: PageColorMode,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    interactive: Boolean,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?,
    modifier: Modifier = Modifier
) {
    if (highlights.isEmpty() && laserPoint == null) return

    val clipboard = LocalClipboardManager.current
    var hoveredId by remember(highlights) { mutableStateOf<String?>(null) }
    var selectedHighlight by remember(highlights) { mutableStateOf<DesktopHighlight?>(null) }

    val activeKey = remember(hoveredId, selectedHighlight, highlights) {
        val active = selectedHighlight ?: highlights.find { it.id == hoveredId }
        active?.let { if (it.textSnippet.isNotBlank()) "${it.page}#${it.textSnippet}" else it.id }
    }

    BoxWithConstraints(
        modifier = modifier.then(
            if (interactive && highlights.isNotEmpty()) {
                Modifier
                    .onPointerEvent(PointerEventType.Move) { event ->
                        val pos = event.changes.firstOrNull()?.position ?: return@onPointerEvent
                        val w = size.width.coerceAtLeast(1).toFloat()
                        val h = size.height.coerceAtLeast(1).toFloat()
                        hoveredId = PdfHighlightGeometry.findHighlightAt(
                            highlights = highlights,
                            normX = pos.x / w,
                            normY = pos.y / h
                        )?.id
                    }
                    .onPointerEvent(PointerEventType.Exit) { hoveredId = null }
                    .pointerHoverIcon(
                        if (hoveredId != null) PointerIcon(Cursor(Cursor.HAND_CURSOR)) else PointerIcon.Default
                    )
                    .pointerInput(highlights) {
                        detectTapGestures { offset ->
                            val w = size.width.coerceAtLeast(1).toFloat()
                            val h = size.height.coerceAtLeast(1).toFloat()
                            val hit = PdfHighlightGeometry.findHighlightAt(
                                highlights = highlights,
                                normX = offset.x / w,
                                normY = offset.y / h
                            )
                            selectedHighlight = if (hit?.id == selectedHighlight?.id) null else hit
                        }
                    }
            } else {
                Modifier
            }
        )
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        Canvas(modifier = Modifier.fillMaxSize()) {
            highlights.forEach { hl ->
                val hlKey = if (hl.textSnippet.isNotBlank()) "${hl.page}#${hl.textSnippet}" else hl.id
                val isEmphasized = activeKey != null && activeKey == hlKey
                val h = hl.hFraction * size.height
                // Conservative horizontal/vertical padding keeps dense multi-line highlights crisp without smearing.
                val padX = (h * 0.12f).coerceIn(1.5f, 3.5f)
                val padY = (h * 0.04f).coerceIn(0.4f, 1.4f)
                val left = (hl.xFraction * size.width - padX).coerceAtLeast(0f)
                val top = (hl.yFraction * size.height - padY).coerceAtLeast(0f)
                val right = (hl.xFraction * size.width + hl.wFraction * size.width + padX).coerceAtMost(size.width)
                val bottom = (top + h + padY * 2f).coerceAtMost(size.height)
                val radius = CornerRadius((h * 0.22f).coerceIn(2f, 5.5f))
                val rectSize = Size((right - left).coerceAtLeast(2f), (bottom - top).coerceAtLeast(2f))

                drawRoundRect(
                    color = highlightFillColorFor(hl.colorHex, pageColorMode, emphasized = isEmphasized),
                    topLeft = Offset(left, top),
                    size = rectSize,
                    cornerRadius = radius
                )

                if (isEmphasized) {
                    val strokeColor = Color(OtiumHighlightColor.fromHex(hl.colorHex).badgeArgb).copy(alpha = 0.88f)
                    drawRoundRect(
                        color = strokeColor,
                        topLeft = Offset(left, top),
                        size = rectSize,
                        cornerRadius = radius,
                        style = Stroke(width = 1.6f)
                    )
                }
            }

            laserPoint?.let { pt ->
                val center = Offset(pt.x.coerceIn(0f, 1f) * size.width, pt.y.coerceIn(0f, 1f) * size.height)
                drawCircle(color = Color(0x33FF1744), radius = 22f, center = center)
                drawCircle(color = Color(0x66FF1744), radius = 12f, center = center)
                drawCircle(color = Color(0xFFFF1744), radius = 6f, center = center)
            }
        }

        val currentSelected = selectedHighlight
        if (interactive && currentSelected != null) {
            val estPopoverW = with(androidx.compose.ui.platform.LocalDensity.current) {
                (if (onUpdateHighlightColor != null) 360.dp else 250.dp).toPx()
            }.coerceAtMost((containerW - 16f).coerceAtLeast(180f))
            val estPopoverH = with(androidx.compose.ui.platform.LocalDensity.current) { 46.dp.toPx() }
            val marginPx = with(androidx.compose.ui.platform.LocalDensity.current) { 8.dp.toPx() }

            val anchorCenterX = (currentSelected.xFraction + currentSelected.wFraction * 0.5f) * containerW
            val anchorTop = currentSelected.yFraction * containerH
            val anchorBottom = (currentSelected.yFraction + currentSelected.hFraction) * containerH

            val xPx = (anchorCenterX - estPopoverW * 0.5f)
                .coerceIn(marginPx, (containerW - estPopoverW - marginPx).coerceAtLeast(marginPx))
            val yPx = if (anchorTop - estPopoverH - marginPx >= 0f) {
                anchorTop - estPopoverH - marginPx
            } else {
                (anchorBottom + marginPx).coerceAtMost((containerH - estPopoverH - marginPx).coerceAtLeast(marginPx))
            }

            AnimatedVisibility(
                visible = true,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .offset { IntOffset(xPx.roundToInt(), yPx.roundToInt()) }
                    .pointerHoverIcon(PointerIcon.Default)
            ) {
                HighlightActionPopover(
                    highlight = currentSelected,
                    strings = strings,
                    onCopy = {
                        if (currentSelected.textSnippet.isNotBlank()) {
                            clipboard.setText(AnnotatedString(currentSelected.textSnippet))
                        }
                        selectedHighlight = null
                    },
                    onUpdateColor = onUpdateHighlightColor?.let { cb ->
                        { newHex ->
                            cb(currentSelected.id, newHex)
                            selectedHighlight = currentSelected.copy(colorHex = newHex)
                        }
                    },
                    onEditNote = {
                        if (onEditHighlightNote != null) {
                            onEditHighlightNote(currentSelected)
                        } else if (currentSelected.textSnippet.isNotBlank()) {
                            onAddNoteWithText(currentSelected.page, currentSelected.textSnippet)
                        }
                        selectedHighlight = null
                    },
                    onDelete = onDeleteHighlight?.let { cb ->
                        {
                            cb(currentSelected.id)
                            selectedHighlight = null
                        }
                    },
                    onDismiss = { selectedHighlight = null }
                )
            }
        }
    }
}
