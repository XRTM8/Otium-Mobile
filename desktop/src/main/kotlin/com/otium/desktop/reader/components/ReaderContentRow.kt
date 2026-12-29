package com.otium.desktop.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.*
import com.otium.shared.protocol.BeamPoint
import java.awt.Cursor

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun ReaderContentRow(
    document: DesktopDocument,
    secondaryDoc: DesktopDocument?,
    splitPage: Int,
    isSplitView: Boolean,
    showInspector: Boolean,
    isFocusMode: Boolean,
    inspectorWidthDp: Float,
    zoomScale: Float,
    zoomFitMode: ZoomFitMode,
    pageColorMode: PageColorMode,
    viewLayout: DesktopViewLayout,
    laserPoint: BeamPoint?,
    autoCropMargins: Boolean,
    isSelectionModeActive: Boolean,
    strings: DesktopStrings,
    onInspectorWidthChange: (Float) -> Unit,
    onJumpToPage: (Int) -> Unit,
    onVisiblePageChange: (Int) -> Unit,
    onZoomChange: (Float) -> Unit,
    onFitModeChange: (ZoomFitMode) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onOpenPageText: (DesktopDocument, Int) -> Unit,
    onOpenNoteDialog: (String, Int, String) -> Unit,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNote: (Int, String) -> Unit,
    onDeleteNote: (String) -> Unit,
    onDeleteHighlight: (String) -> Unit,
    onUpdateHighlightColor: (String, String) -> Unit,
    onExportMarkdown: () -> Unit,
    onPeekPage: (Int) -> Unit,
    onPrintDocument: () -> Unit,
    onToggleFocusMode: () -> Unit,
    onSecondaryPageChange: (String, Int) -> Unit,
    onSecondaryToggleBookmark: (String, Int) -> Unit,
    onSecondaryAddNote: (String, Int, String) -> Unit,
    onSecondaryAddHighlights: (String, List<DesktopHighlight>) -> Unit
) {
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val currentInspectorWidth by rememberUpdatedState(inspectorWidthDp)
    val annotatedIds = remember(document.highlights, document.notes) {
        document.highlights.filter { hl ->
            hl.textSnippet.isNotBlank() && document.notes.any { n -> n.page == hl.page && n.text.contains(hl.textSnippet.take(24)) }
        }.mapTo(mutableSetOf()) { it.id }
    }
    val secondaryAnnotatedIds = remember(secondaryDoc?.highlights, secondaryDoc?.notes) {
        secondaryDoc?.highlights?.filter { hl ->
            hl.textSnippet.isNotBlank() && secondaryDoc.notes.any { n -> n.page == hl.page && n.text.contains(hl.textSnippet.take(24)) }
        }?.mapTo(mutableSetOf()) { it.id }.orEmpty()
    }

    Row(modifier = Modifier.fillMaxSize()) {
        AnimatedVisibility(visible = showInspector && !isFocusMode) {
            Row(modifier = Modifier.fillMaxHeight()) {
                PdfInspectorSidebar(
                    filePath = document.filePath,
                    totalPages = document.totalPages,
                    currentPage = document.lastPage,
                    bookmarks = document.bookmarks,
                    notes = document.notes,
                    highlights = document.highlights,
                    sidebarWidth = inspectorWidthDp.dp,
                    strings = strings,
                    onSelectPage = onJumpToPage,
                    onDeleteNote = onDeleteNote,
                    onDeleteHighlight = onDeleteHighlight,
                    onExportMarkdown = onExportMarkdown,
                    onPeekPage = onPeekPage
                )
                Box(
                    modifier = Modifier.width(5.dp).fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        .pointerHoverIcon(PointerIcon(Cursor(Cursor.E_RESIZE_CURSOR)))
                        .pointerInput(layoutDir) {
                            val sign = if (layoutDir == LayoutDirection.Rtl) -1f else 1f
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                onInspectorWidthChange((currentInspectorWidth + with(density) { dragAmount.toDp().value } * sign).coerceIn(200f, 440f))
                            }
                        }
                )
            }
        }
        PdfPageCanvas(
            filePath = document.filePath, totalPages = document.totalPages, currentPage = document.lastPage,
            zoomScale = zoomScale, zoomFitMode = zoomFitMode, pageColorMode = pageColorMode, viewLayout = viewLayout,
            highlights = document.highlights, laserPoint = laserPoint, strings = strings,
            annotatedHighlightIds = annotatedIds,
            autoCropMargins = autoCropMargins, isRtlReading = document.isRtlReading,
            isSelectionModeActive = isSelectionModeActive, onVisiblePageChange = onVisiblePageChange,
            onZoomChange = onZoomChange, onFitModeChange = onFitModeChange,
            onOpenPageText = { onOpenPageText(document, document.lastPage) },
            onToggleBookmark = { onToggleBookmark(document.lastPage) },
            onOpenNoteDialog = { onOpenNoteDialog(document.id, document.lastPage, "") },
            onAddHighlights = onAddHighlights, onAddNoteWithText = onAddNote,
            onPrintDocument = onPrintDocument, onToggleFocusMode = onToggleFocusMode,
            onDeleteHighlight = onDeleteHighlight, onUpdateHighlightColor = onUpdateHighlightColor,
            onEditHighlightNote = { hl -> onOpenNoteDialog(document.id, hl.page, hl.textSnippet) },
            modifier = Modifier.weight(1f).fillMaxHeight()
        )
        if (isSplitView && secondaryDoc != null) {
            VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            PdfPageCanvas(
                filePath = secondaryDoc.filePath, totalPages = secondaryDoc.totalPages, currentPage = splitPage,
                zoomScale = zoomScale, zoomFitMode = ZoomFitMode.FIT_WIDTH, pageColorMode = pageColorMode,
                viewLayout = DesktopViewLayout.CONTINUOUS, highlights = secondaryDoc.highlights, laserPoint = null, strings = strings,
                annotatedHighlightIds = secondaryAnnotatedIds,
                onVisiblePageChange = { page -> onSecondaryPageChange(secondaryDoc.id, page) },
                onZoomChange = onZoomChange, onFitModeChange = onFitModeChange,
                onOpenPageText = { onOpenPageText(secondaryDoc, splitPage) },
                onToggleBookmark = { onSecondaryToggleBookmark(secondaryDoc.id, splitPage) },
                onOpenNoteDialog = { onOpenNoteDialog(secondaryDoc.id, splitPage, "") },
                onAddHighlights = { hls -> onSecondaryAddHighlights(secondaryDoc.id, hls) },
                onAddNoteWithText = { page, txt -> onSecondaryAddNote(secondaryDoc.id, page, txt) },
                onPrintDocument = onPrintDocument, onToggleFocusMode = onToggleFocusMode,
                onEditHighlightNote = { hl -> onOpenNoteDialog(secondaryDoc.id, hl.page, hl.textSnippet) },
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }
    }
}
