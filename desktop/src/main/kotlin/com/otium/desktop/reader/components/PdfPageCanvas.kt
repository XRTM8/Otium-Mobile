package com.otium.desktop.reader.components

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isCtrlPressed
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopHighlight
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.model.ZoomFitMode
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.pdf.PdfHighlightGeometry
import com.otium.shared.core.NormalizedCropRect
import com.otium.shared.protocol.BeamPoint
import kotlinx.coroutines.delay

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
    onEditHighlightNote: ((DesktopHighlight) -> Unit)? = null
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
                filePath = filePath,
                totalPages = totalPages,
                currentPage = currentPage,
                pageWidth = singlePageWidth,
                effectiveScale = effectiveScale,
                pageColorMode = pageColorMode,
                colorFilter = colorFilter,
                highlights = highlights,
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                isSelectionModeActive = isSelectionModeActive,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                onDeleteHighlight = onDeleteHighlight,
                onUpdateHighlightColor = onUpdateHighlightColor,
                onEditHighlightNote = onEditHighlightNote,
                onVisiblePageChange = onVisiblePageChange
            )

            viewLayout == DesktopViewLayout.SPREAD && totalPages > 0 -> SpreadPdfView(
                filePath = filePath,
                totalPages = totalPages,
                currentPage = currentPage,
                pageWidth = spreadPageWidth,
                effectiveScale = (spreadPageWidth.value / 540f).coerceIn(0.6f, 2.2f),
                pageColorMode = pageColorMode,
                colorFilter = colorFilter,
                highlights = highlights,
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                isRtlReading = isRtlReading,
                isSelectionModeActive = isSelectionModeActive,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                onDeleteHighlight = onDeleteHighlight,
                onUpdateHighlightColor = onUpdateHighlightColor,
                onEditHighlightNote = onEditHighlightNote
            )

            else -> SinglePdfPageView(
                filePath = filePath,
                currentPage = currentPage,
                pageWidth = singlePageWidth,
                effectiveScale = effectiveScale,
                pageColorMode = pageColorMode,
                colorFilter = colorFilter,
                highlights = highlights.filter { it.page == currentPage },
                laserPoint = laserPoint,
                strings = strings,
                autoCropMargins = autoCropMargins,
                isSelectionModeActive = isSelectionModeActive,
                onAddHighlights = onAddHighlights,
                onAddNoteWithText = onAddNoteWithText,
                onDeleteHighlight = onDeleteHighlight,
                onUpdateHighlightColor = onUpdateHighlightColor,
                onEditHighlightNote = onEditHighlightNote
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

@Composable
private fun ContinuousPdfList(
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
    onVisiblePageChange: (Int) -> Unit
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
                        onEditHighlightNote = onEditHighlightNote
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
private fun SpreadPdfView(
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
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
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
                    ProgressivePdfPageCard(
                        filePath = filePath,
                        pageIndex = firstPage - 1,
                        pageNumber = firstPage,
                        totalPages = totalPages,
                        pageWidth = pageWidth,
                        effectiveScale = effectiveScale,
                        pageColorMode = pageColorMode,
                        colorFilter = colorFilter,
                        highlights = highlights.filter { it.page == firstPage },
                        laserPoint = if (currentPage == firstPage) laserPoint else null,
                        strings = strings,
                        autoCropMargins = autoCropMargins,
                        isSelectionModeActive = isSelectionModeActive,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText,
                        onDeleteHighlight = onDeleteHighlight,
                        onUpdateHighlightColor = onUpdateHighlightColor,
                        onEditHighlightNote = onEditHighlightNote
                    )
                    if (secondPage != null) {
                        ProgressivePdfPageCard(
                            filePath = filePath,
                            pageIndex = secondPage - 1,
                            pageNumber = secondPage,
                            totalPages = totalPages,
                            pageWidth = pageWidth,
                            effectiveScale = effectiveScale,
                            pageColorMode = pageColorMode,
                            colorFilter = colorFilter,
                            highlights = highlights.filter { it.page == secondPage },
                            laserPoint = if (currentPage == secondPage) laserPoint else null,
                            strings = strings,
                            autoCropMargins = autoCropMargins,
                            isSelectionModeActive = isSelectionModeActive,
                            onAddHighlights = onAddHighlights,
                            onAddNoteWithText = onAddNoteWithText,
                            onDeleteHighlight = onDeleteHighlight,
                            onUpdateHighlightColor = onUpdateHighlightColor,
                            onEditHighlightNote = onEditHighlightNote
                        )
                    }
                }
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(vScroll), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        HorizontalScrollbar(adapter = rememberScrollbarAdapter(hScroll), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp))
    }
}

@Composable
private fun ProgressivePdfPageCard(
    filePath: String,
    pageIndex: Int,
    pageNumber: Int,
    totalPages: Int,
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
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
) {
    var bitmap by remember(filePath, pageNumber) { mutableStateOf<ImageBitmap?>(null) }
    var activeCrop by remember(filePath, pageNumber) { mutableStateOf<NormalizedCropRect?>(null) }
    var aspectRatio by remember(filePath, pageNumber) { mutableStateOf(1.414f) }

    LaunchedEffect(filePath, pageNumber) {
        aspectRatio = DesktopPdfBackendRegistry.activeBackend.getPageAspectRatio(filePath, pageIndex)
    }

    LaunchedEffect(filePath, pageNumber, effectiveScale, autoCropMargins) {
        if (autoCropMargins) {
            val crop = DesktopPdfBackendRegistry.activeBackend.detectPageCrop(filePath, pageIndex)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfBackendRegistry.activeBackend.renderRegion(filePath, pageIndex, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    activeCrop = crop
                    bitmap = it
                    return@LaunchedEffect
                }
            }
        }
        activeCrop = null
        if (bitmap == null) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex, dpi = 72f)?.let { bitmap = it }
        } else {
            delay(120)
        }
        val crispDpi = (150f * effectiveScale.coerceIn(0.8f, 2.4f)).coerceAtMost(360f)
        DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex, dpi = crispDpi)?.let { bitmap = it }
        if (pageIndex + 1 < totalPages) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, pageIndex + 1, dpi = crispDpi)
        }
    }

    Box(
        modifier = Modifier
            .width(pageWidth)
            .heightIn(min = (pageWidth.value * aspectRatio).dp)
            .shadow(8.dp, RoundedCornerShape(8.dp))
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
        val img = bitmap
        if (img != null) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        bitmap = img,
                        contentDescription = strings.pageShort(pageNumber),
                        contentScale = ContentScale.FillWidth,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxWidth()
                    )
                    val displayHighlights = remember(highlights, activeCrop) {
                        if (activeCrop == null) highlights else highlights.map { PdfHighlightGeometry.mapHighlightToCrop(it, activeCrop) }
                    }
                    PageAnnotationsOverlay(
                        highlights = displayHighlights,
                        pageColorMode = pageColorMode,
                        laserPoint = laserPoint,
                        strings = strings,
                        interactive = !isSelectionModeActive,
                        onAddNoteWithText = onAddNoteWithText,
                        onDeleteHighlight = onDeleteHighlight,
                        onUpdateHighlightColor = onUpdateHighlightColor,
                        onEditHighlightNote = onEditHighlightNote,
                        modifier = Modifier.matchParentSize()
                    )
                    PdfPageSelectionOverlay(
                        filePath = filePath,
                        pageNumber = pageNumber,
                        strings = strings,
                        isSelectionModeActive = isSelectionModeActive,
                        cropRect = activeCrop,
                        onAddHighlights = onAddHighlights,
                        onAddNoteWithText = onAddNoteWithText,
                        modifier = Modifier.matchParentSize()
                    )
                }
            }
        } else {
            Text("$pageNumber", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SinglePdfPageView(
    filePath: String,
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
    onEditHighlightNote: ((DesktopHighlight) -> Unit)?
) {
    var pageBitmap by remember(filePath, currentPage) { mutableStateOf<ImageBitmap?>(null) }
    var activeCrop by remember(filePath, currentPage) { mutableStateOf<NormalizedCropRect?>(null) }
    var isLoading by remember(filePath, currentPage) { mutableStateOf(true) }

    LaunchedEffect(filePath, currentPage, effectiveScale, autoCropMargins) {
        isLoading = true
        if (autoCropMargins) {
            val crop = DesktopPdfBackendRegistry.activeBackend.detectPageCrop(filePath, currentPage - 1)
            if (crop.isCropped) {
                val targetW = (1100f * effectiveScale.coerceIn(0.8f, 2.2f)).toInt().coerceIn(700, 2200)
                DesktopPdfBackendRegistry.activeBackend.renderRegion(filePath, currentPage - 1, crop.left, crop.top, crop.right, crop.bottom, targetW)?.let {
                    activeCrop = crop
                    pageBitmap = it
                    isLoading = false
                    return@LaunchedEffect
                }
            }
        }
        activeCrop = null
        if (pageBitmap == null) {
            DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, currentPage - 1, dpi = 72f)?.let { pageBitmap = it }
        } else {
            delay(120)
        }
        val renderDpi = (150f * effectiveScale.coerceIn(0.8f, 2.4f)).coerceAtMost(360f)
        DesktopPdfBackendRegistry.activeBackend.renderPage(filePath, currentPage - 1, dpi = renderDpi)?.let { pageBitmap = it }
        isLoading = false
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    Box(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().verticalScroll(vScroll).horizontalScroll(hScroll).padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            val img = pageBitmap
            if (img != null) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Box(modifier = Modifier.width(pageWidth).shadow(8.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp))) {
                        Image(bitmap = img, contentDescription = strings.pageShort(currentPage), contentScale = ContentScale.FillWidth, colorFilter = colorFilter, modifier = Modifier.fillMaxWidth())
                        val displayHighlights = remember(highlights, activeCrop) {
                            if (activeCrop == null) highlights else highlights.map { PdfHighlightGeometry.mapHighlightToCrop(it, activeCrop) }
                        }
                        PageAnnotationsOverlay(
                            highlights = displayHighlights,
                            pageColorMode = pageColorMode,
                            laserPoint = laserPoint,
                            strings = strings,
                            interactive = !isSelectionModeActive,
                            onAddNoteWithText = onAddNoteWithText,
                            onDeleteHighlight = onDeleteHighlight,
                            onUpdateHighlightColor = onUpdateHighlightColor,
                            onEditHighlightNote = onEditHighlightNote,
                            modifier = Modifier.matchParentSize()
                        )
                        PdfPageSelectionOverlay(
                            filePath = filePath,
                            pageNumber = currentPage,
                            strings = strings,
                            isSelectionModeActive = isSelectionModeActive,
                            cropRect = activeCrop,
                            onAddHighlights = onAddHighlights,
                            onAddNoteWithText = onAddNoteWithText,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
            } else if (isLoading) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            }
        }
        VerticalScrollbar(adapter = rememberScrollbarAdapter(vScroll), modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 2.dp))
        HorizontalScrollbar(adapter = rememberScrollbarAdapter(hScroll), modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 2.dp))
    }
}
