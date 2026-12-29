package com.otium.desktop.reader.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.model.ZoomFitMode
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.shared.protocol.BeamPoint

private val DarkInversionMatrix = ColorMatrix(
    floatArrayOf(
        -0.88f, 0f, 0f, 0f, 235f,
        0f, -0.88f, 0f, 0f, 235f,
        0f, 0f, -0.88f, 0f, 235f,
        0f, 0f, 0f, 1f, 0f
    )
)

private val CreamTintMatrix = ColorMatrix(
    floatArrayOf(
        0.98f, 0f, 0f, 0f, 0f,
        0f, 0.94f, 0f, 0f, 0f,
        0f, 0f, 0.85f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f
    )
)

internal fun pageColorFilterFor(pageColorMode: PageColorMode): ColorFilter? = when (pageColorMode) {
    PageColorMode.NORMAL -> null
    PageColorMode.CREAM -> ColorFilter.colorMatrix(CreamTintMatrix)
    PageColorMode.DARK -> ColorFilter.colorMatrix(DarkInversionMatrix)
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun PdfPageCanvas(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    zoomScale: Float,
    zoomFitMode: ZoomFitMode,
    pageColorMode: PageColorMode,
    viewLayout: DesktopViewLayout,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean = false,
    isRtlReading: Boolean = false,
    isSelectionModeActive: Boolean = false,
    onVisiblePageChange: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onFitModeChange: (ZoomFitMode) -> Unit,
    onOpenPageText: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onPrintDocument: () -> Unit,
    onToggleFocusMode: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteHighlight: ((String) -> Unit)? = null,
    onUpdateHighlightColor: ((String, String) -> Unit)? = null,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)? = null,
    annotatedHighlightIds: Set<String> = emptySet()
) {
    val colorFilter = remember(pageColorMode) { pageColorFilterFor(pageColorMode) }

    var aspectRatio by remember(filePath, currentPage) { mutableStateOf(1.414f) }
    LaunchedEffect(filePath, currentPage) {
        aspectRatio = DesktopPdfBackendRegistry.activeBackend.getPageAspectRatio(filePath, (currentPage - 1).coerceAtLeast(0))
    }

    var contextMenuOpen by remember { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onPointerEvent(PointerEventType.Press) { event ->
                if (event.button == PointerButton.Secondary) contextMenuOpen = true
            }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                if (event.keyboardModifiers.isCtrlPressed) {
                    val delta = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                    if (delta < 0f) onZoomChange((zoomScale + 0.1f).coerceAtMost(2.5f))
                    else if (delta > 0f) onZoomChange((zoomScale - 0.1f).coerceAtLeast(0.5f))
                }
            }
    ) {
        val availableWidth = (maxWidth - 64.dp).coerceAtLeast(320.dp)
        val availableHeight = (maxHeight - 48.dp).coerceAtLeast(320.dp)

        val singlePageWidth: Dp = when (zoomFitMode) {
            ZoomFitMode.FIT_WIDTH -> availableWidth.coerceAtMost(1120.dp)
            ZoomFitMode.FIT_PAGE -> (availableHeight / aspectRatio).coerceIn(280.dp, availableWidth)
            ZoomFitMode.CUSTOM -> (720f * zoomScale).dp
        }
        val spreadPageWidth: Dp = when (zoomFitMode) {
            ZoomFitMode.FIT_WIDTH -> ((availableWidth - 16.dp) / 2f).coerceIn(260.dp, 680.dp)
            ZoomFitMode.FIT_PAGE -> (availableHeight / aspectRatio).coerceIn(240.dp, (availableWidth - 16.dp) / 2f)
            ZoomFitMode.CUSTOM -> (540f * zoomScale).dp
        }
        val effectiveScale = (singlePageWidth.value / 720f).coerceIn(0.6f, 2.4f)

        when {
            viewLayout == DesktopViewLayout.CONTINUOUS && totalPages > 0 -> ContinuousPdfList(
                filePath, totalPages, currentPage, singlePageWidth, effectiveScale,
                pageColorMode, colorFilter, highlights, laserPoint, strings,
                autoCropMargins, isSelectionModeActive, onAddHighlights, onAddNoteWithText,
                onDeleteHighlight, onUpdateHighlightColor, onEditHighlightNote, onVisiblePageChange, annotatedHighlightIds
            )

            viewLayout == DesktopViewLayout.SPREAD && totalPages > 0 -> SpreadPdfView(
                filePath, totalPages, currentPage, spreadPageWidth, (spreadPageWidth.value / 540f).coerceIn(0.6f, 2.2f),
                pageColorMode, colorFilter, highlights, laserPoint, strings,
                autoCropMargins, isRtlReading, isSelectionModeActive, onAddHighlights, onAddNoteWithText,
                onDeleteHighlight, onUpdateHighlightColor, onEditHighlightNote, annotatedHighlightIds
            )

            else -> SinglePdfPageView(
                filePath, currentPage, singlePageWidth, effectiveScale,
                pageColorMode, colorFilter, highlights.filter { it.page == currentPage }, laserPoint, strings,
                autoCropMargins, isSelectionModeActive, onAddHighlights, onAddNoteWithText,
                onDeleteHighlight, onUpdateHighlightColor, onEditHighlightNote, annotatedHighlightIds
            )
        }

        DropdownMenu(expanded = contextMenuOpen, onDismissRequest = { contextMenuOpen = false }) {
            DropdownMenuItem(text = { Text(strings.fitWidth) }, onClick = { contextMenuOpen = false; onFitModeChange(ZoomFitMode.FIT_WIDTH) })
            DropdownMenuItem(text = { Text(strings.fitPage) }, onClick = { contextMenuOpen = false; onFitModeChange(ZoomFitMode.FIT_PAGE) })
            DropdownMenuItem(text = { Text(strings.zoomIn) }, onClick = { contextMenuOpen = false; onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) })
            DropdownMenuItem(text = { Text(strings.zoomOut) }, onClick = { contextMenuOpen = false; onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.5f)) })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(strings.copyPageText) }, onClick = { contextMenuOpen = false; onOpenPageText() })
            DropdownMenuItem(text = { Text(strings.addBookmark) }, onClick = { contextMenuOpen = false; onToggleBookmark() })
            DropdownMenuItem(text = { Text(strings.addNote) }, onClick = { contextMenuOpen = false; onOpenNoteDialog() })
            DropdownMenuItem(text = { Text(strings.printDocument) }, onClick = { contextMenuOpen = false; onPrintDocument() })
            HorizontalDivider()
            DropdownMenuItem(text = { Text(strings.focusMode) }, onClick = { contextMenuOpen = false; onToggleFocusMode() })
        }
    }
}
