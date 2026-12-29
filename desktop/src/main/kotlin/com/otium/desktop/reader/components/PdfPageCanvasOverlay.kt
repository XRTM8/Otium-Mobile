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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.shared.core.OtiumHighlightColor
import com.otium.shared.core.SharedHighlightGeometry
import com.otium.shared.protocol.BeamPoint
import java.awt.Cursor

internal fun highlightFillColorFor(
    colorHex: String,
    pageColorMode: PageColorMode,
    emphasized: Boolean = false
): Color {
    val parsed = OtiumHighlightColor.fromHex(colorHex)
    val palette = SharedHighlightGeometry.resolveHighlightBlendPalette(colorHex, pageColorMode == PageColorMode.DARK)
    val base = Color(parsed.badgeArgb)
    val alpha = if (emphasized) palette.selectedFillAlpha else palette.fillAlpha
    return when (pageColorMode) {
        PageColorMode.NORMAL -> base.copy(alpha = alpha)
        PageColorMode.CREAM -> lerp(base, Color(0xFFFFF8E1), 0.08f).copy(alpha = alpha)
        PageColorMode.DARK -> lerp(base, Color.White, 0.22f).copy(alpha = alpha)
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
    modifier: Modifier = Modifier,
    annotatedHighlightIds: Set<String> = emptySet()
) {
    if (highlights.isEmpty() && laserPoint == null) return

    val clipboard = LocalClipboardManager.current
    val density = LocalDensity.current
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
                        hoveredId = PdfHighlightGeometry.findHighlightAt(
                            highlights,
                            pos.x / size.width.coerceAtLeast(1).toFloat(),
                            pos.y / size.height.coerceAtLeast(1).toFloat()
                        )?.id
                    }
                    .onPointerEvent(PointerEventType.Exit) { hoveredId = null }
                    .pointerHoverIcon(if (hoveredId != null) PointerIcon(Cursor(Cursor.HAND_CURSOR)) else PointerIcon.Default)
                    .pointerInput(highlights) {
                        detectTapGestures { offset ->
                            val hit = PdfHighlightGeometry.findHighlightAt(
                                highlights,
                                offset.x / size.width.coerceAtLeast(1).toFloat(),
                                offset.y / size.height.coerceAtLeast(1).toFloat()
                            )
                            selectedHighlight = if (hit?.id == selectedHighlight?.id) null else hit
                        }
                    }
            } else Modifier
        )
    ) {
        val containerW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val badgeRingColor = if (pageColorMode == PageColorMode.DARK) Color(0xFF1A1A1A) else Color.White

        Canvas(modifier = Modifier.fillMaxSize()) {
            highlights.forEach { hl ->
                val hlKey = if (hl.textSnippet.isNotBlank()) "${hl.page}#${hl.textSnippet}" else hl.id
                val isEmphasized = activeKey != null && activeKey == hlKey
                val badge = Color(OtiumHighlightColor.fromHex(hl.colorHex).badgeArgb)
                val palette = SharedHighlightGeometry.resolveHighlightBlendPalette(hl.colorHex, pageColorMode == PageColorMode.DARK)
                drawRoundedHighlightBand(
                    xFraction = hl.xFraction,
                    yFraction = hl.yFraction,
                    wFraction = hl.wFraction,
                    hFraction = hl.hFraction,
                    fillColor = highlightFillColorFor(hl.colorHex, pageColorMode, emphasized = isEmphasized),
                    strokeColor = if (isEmphasized) badge.copy(alpha = palette.borderAlpha) else null,
                    strokeWidth = 1.6f,
                    glowColor = if (isEmphasized && palette.edgeGlowAlpha > 0f) badge.copy(alpha = palette.edgeGlowAlpha * 0.4f) else null
                )
                if (hl.id in annotatedHighlightIds) {
                    val isRtl = PdfHighlightGeometry.isRtlText(hl.textSnippet)
                    val cx = if (isRtl) hl.xFraction * size.width else (hl.xFraction + hl.wFraction) * size.width
                    val cy = hl.yFraction * size.height
                    drawCircle(color = badgeRingColor, radius = 5.5f, center = Offset(cx, cy))
                    drawCircle(color = badge, radius = 3.8f, center = Offset(cx, cy))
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
            val estPopoverW = with(density) { (if (onUpdateHighlightColor != null) 360.dp else 250.dp).toPx() }
                .coerceAtMost((containerW - 16f).coerceAtLeast(180f))
            val estPopoverH = with(density) { 46.dp.toPx() }
            val marginPx = with(density) { 8.dp.toPx() }

            val offset = PdfSelectionMath.computeFloatingBarOffset(
                anchorCenterXNorm = currentSelected.xFraction + currentSelected.wFraction * 0.5f,
                anchorTopNorm = currentSelected.yFraction,
                anchorBottomNorm = currentSelected.yFraction + currentSelected.hFraction,
                containerW = containerW,
                containerH = containerH,
                barW = estPopoverW,
                barH = estPopoverH,
                margin = marginPx
            )

            AnimatedVisibility(
                visible = true,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.offset { offset }.pointerHoverIcon(PointerIcon.Default)
            ) {
                HighlightActionPopover(
                    highlight = currentSelected,
                    strings = strings,
                    onCopy = {
                        if (currentSelected.textSnippet.isNotBlank()) clipboard.setText(AnnotatedString(currentSelected.textSnippet))
                        selectedHighlight = null
                    },
                    onUpdateColor = onUpdateHighlightColor?.let { cb ->
                        { newHex ->
                            cb(currentSelected.id, newHex)
                            selectedHighlight = currentSelected.copy(colorHex = newHex)
                        }
                    },
                    onEditNote = {
                        if (onEditHighlightNote != null) onEditHighlightNote(currentSelected)
                        else if (currentSelected.textSnippet.isNotBlank()) onAddNoteWithText(currentSelected.page, currentSelected.textSnippet)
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
