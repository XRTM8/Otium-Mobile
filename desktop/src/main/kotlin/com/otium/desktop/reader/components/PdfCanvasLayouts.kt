package com.otium.desktop.reader.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.PageColorMode
import com.otium.shared.protocol.BeamPoint

@Composable
internal fun ContinuousPdfList(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    pageColorMode: PageColorMode,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean,
    isSelectionModeActive: Boolean,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?,
    onVisiblePageChange: (Int) -> Unit,
    annotatedHighlightIds: Set<String> = emptySet()
) {
    val listState = key(filePath) {
        rememberLazyListState(initialFirstVisibleItemIndex = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)))
    }
    var lastReported by remember(filePath) { mutableStateOf(currentPage) }
    val currentTotalPages by rememberUpdatedState(totalPages)
    val currentOnVisiblePageChange by rememberUpdatedState(onVisiblePageChange)

    LaunchedEffect(currentPage, filePath) {
        val targetIdx = (currentPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
        if (targetIdx != lastReported - 1) {
            lastReported = currentPage
            listState.scrollToItem(targetIdx)
        }
    }

    LaunchedEffect(listState, filePath) {
        snapshotFlow { listState.firstVisibleItemIndex + 1 }
            .collect { visiblePage ->
                val clamped = visiblePage.coerceIn(1, currentTotalPages.coerceAtLeast(1))
                if (clamped != lastReported) {
                    lastReported = clamped
                    currentOnVisiblePageChange(clamped)
                }
            }
    }

    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().horizontalScroll(hScroll),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(top = 18.dp, bottom = 48.dp, start = 24.dp, end = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxHeight().widthIn(min = pageWidth + 48.dp)
            ) {
                items(totalPages, key = { it }) { index ->
                    val pageNum = index + 1
                    ProgressivePdfPageCard(
                        filePath = filePath,
                        pageIndex = index,
                        pageNumber = pageNum,
                        totalPages = totalPages,
                        pageWidth = pageWidth,
                        effectiveScale = effectiveScale,
                        pageColorMode = pageColorMode,
                        colorFilter = colorFilter,
                        highlights = highlights.filter { it.page == pageNum },
                        laserPoint = if (pageNum == currentPage) laserPoint else null,
                        strings = strings,
                        autoCropMargins = autoCropMargins,
                        isSelectionModeActive = isSelectionModeActive,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText,
                        onDeleteHighlight = onDeleteHighlight,
                        onUpdateHighlightColor = onUpdateHighlightColor,
                        onEditHighlightNote = onEditHighlightNote,
                        annotatedHighlightIds = annotatedHighlightIds
                    )
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(listState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp, top = 4.dp, bottom = 4.dp)
        )
        HorizontalScrollbar(
            adapter = rememberScrollbarAdapter(hScroll),
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)
        )
    }
}

@Composable
internal fun SpreadPdfView(
    filePath: String,
    totalPages: Int,
    currentPage: Int,
    pageWidth: Dp,
    effectiveScale: Float,
    pageColorMode: PageColorMode,
    colorFilter: ColorFilter?,
    highlights: List<DesktopHighlight>,
    laserPoint: BeamPoint?,
    strings: DesktopStrings,
    autoCropMargins: Boolean,
    isRtlReading: Boolean,
    isSelectionModeActive: Boolean,
    onAddHighlights: (List<DesktopHighlight>) -> Unit,
    onAddNoteWithText: (Int, String) -> Unit,
    onDeleteHighlight: ((String) -> Unit)?,
    onUpdateHighlightColor: ((String, String) -> Unit)?,
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?,
    annotatedHighlightIds: Set<String> = emptySet()
) {
    val firstPage = if (currentPage % 2 == 1) currentPage else (currentPage - 1).coerceAtLeast(1)
    val secondPage = if (firstPage + 1 <= totalPages) firstPage + 1 else null
    val spreadDirection = if (isRtlReading) LayoutDirection.Rtl else LayoutDirection.Ltr
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(vScroll).horizontalScroll(hScroll).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            CompositionLocalProvider(LocalLayoutDirection provides spreadDirection) {
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.Top) {
                    listOfNotNull(firstPage, secondPage).forEach { pageNum ->
                        ProgressivePdfPageCard(
                            filePath = filePath,
                            pageIndex = pageNum - 1,
                            pageNumber = pageNum,
                            totalPages = totalPages,
                            pageWidth = pageWidth,
                            effectiveScale = effectiveScale,
                            pageColorMode = pageColorMode,
                            colorFilter = colorFilter,
                            highlights = highlights.filter { it.page == pageNum },
                            laserPoint = if (currentPage == pageNum) laserPoint else null,
                            strings = strings,
                            autoCropMargins = autoCropMargins,
                            isSelectionModeActive = isSelectionModeActive,
                            onAddHighlights = onAddHighlights,
                            onAddNoteWithText = onAddNoteWithText,
                            onDeleteHighlight = onDeleteHighlight,
                            onUpdateHighlightColor = onUpdateHighlightColor,
                            onEditHighlightNote = onEditHighlightNote,
                            annotatedHighlightIds = annotatedHighlightIds
                        )
                    }
                }
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(vScroll), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        HorizontalScrollbar(adapter = rememberScrollbarAdapter(hScroll), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp))
    }
}
