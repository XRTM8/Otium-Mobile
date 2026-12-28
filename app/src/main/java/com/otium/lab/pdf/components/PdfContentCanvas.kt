package com.otium.lab.pdf.components

import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.PdfOpenException
import com.otium.lab.pdf.model.*
import com.otium.lab.pdf.text.PdfTextExtractor
import com.otium.lab.pdf.util.detectPdfViewerGestures

@Composable
fun PdfContentCanvas(
    renderer: NativePdfRenderer, uri: Uri, isLoaded: Boolean, openError: PdfOpenException?, errorMessage: String?,
    readingLayout: ReadingLayout, isHorizontalRtl: Boolean, pageColorMode: PageColorMode, cardBg: Color,
    scale: Float, offsetX: Float, offsetY: Float, listState: LazyListState, pagerState: PagerState,
    textExtractor: PdfTextExtractor, allHighlights: List<PdfHighlight>,
    allInkStrokes: List<PdfInkStroke> = emptyList(),
    searchQuery: String, searchMatches: List<PdfSearchMatch>,
    activeSearchMatch: PdfSearchMatch? = null,
    isSelectionModeActive: Boolean,
    isInkModeActive: Boolean = false,
    inkColorArgb: Long = 0xFFEF4444L,
    inkWidthNorm: Float = 0.004f,
    isInkEraserActive: Boolean = false,
    isTwoPageSpread: Boolean = false,
    cropMargins: Boolean = false,
    contrastLevel: Float = 1.0f,
    pageRotations: Map<Int, Int> = emptyMap(),
    selectedSpans: List<PdfTextSpan>, selectedHighlight: PdfHighlight?,
    selectedPage: Int, onViewportSizeChanged: (IntSize) -> Unit,
    onSelectSpans: (Int, List<PdfTextSpan>) -> Unit, onTapHighlight: (PdfHighlight) -> Unit,
    onClearSelection: () -> Unit,
    onStrokeCompleted: (PdfInkStroke) -> Unit = {},
    onReplaceErasedStroke: (String, List<PdfInkStroke>) -> Unit = { _, _ -> },
    onTap: () -> Unit,
    onTapNextPage: () -> Unit = {}, onTapPrevPage: () -> Unit = {},
    onDoubleTap: (Offset) -> Unit,
    onTransform: (zoom: Float, pan: Offset, centroid: Offset) -> Offset,
    onSubmitPassword: (String, Boolean) -> Unit = { _, _ -> },
    onRelinkFile: () -> Unit = {},
    onClose: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isZoomed = scale > 1.05f
    val pagerDirection = if (isHorizontalRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    var viewportSizePx by remember { mutableStateOf(IntSize.Zero) }
    val viewportWidthPx = viewportSizePx.width
    var renderTargetWidth by remember { mutableIntStateOf(1440) }
    LaunchedEffect(scale, viewportWidthPx) {
        val base = if (viewportWidthPx > 0) (viewportWidthPx * 1.25f).toInt().coerceIn(1200, 2400) else 1440
        val desired = when {
            scale >= 2.2f -> maxOf(base, 2800)
            scale >= 1.4f -> maxOf(base, 2200)
            else -> base
        }
        if (desired != renderTargetWidth) {
            kotlinx.coroutines.delay(140)
            renderTargetWidth = desired
        }
    }
    val highlightsByPage = remember(allHighlights) { allHighlights.groupBy { it.pageIndex } }
    val strokesByPage = remember(allInkStrokes) { allInkStrokes.groupBy { it.pageIndex } }
    val matchesByPage = remember(searchMatches) { searchMatches.groupBy { it.pageIndex } }

    val latestIsZoomed by rememberUpdatedState(isZoomed)
    val latestReadingLayout by rememberUpdatedState(readingLayout)
    val latestIsHorizontalRtl by rememberUpdatedState(isHorizontalRtl)
    val latestSelectionMode by rememberUpdatedState(isSelectionModeActive)
    val latestInkMode by rememberUpdatedState(isInkModeActive)
    val latestViewportWidth by rememberUpdatedState(viewportWidthPx)
    val latestOnTransform by rememberUpdatedState(onTransform)
    val latestOnTap by rememberUpdatedState(onTap)
    val latestOnTapNextPage by rememberUpdatedState(onTapNextPage)
    val latestOnTapPrevPage by rememberUpdatedState(onTapPrevPage)
    val latestOnDoubleTap by rememberUpdatedState(onDoubleTap)

    Box(
        modifier = modifier.fillMaxSize()
            .onSizeChanged {
                viewportSizePx = it
                onViewportSizeChanged(it)
            }
            .pointerInput(Unit) {
                detectPdfViewerGestures(
                    isZoomedProvider = { latestIsZoomed },
                    onTransform = { zoom, pan, centroid ->
                        if (latestSelectionMode || latestInkMode) Offset.Zero
                        else latestOnTransform(zoom, pan, centroid)
                    },
                    onTap = { tapOffset ->
                        if (latestSelectionMode || latestInkMode) return@detectPdfViewerGestures
                        val vw = latestViewportWidth
                        if (latestReadingLayout == ReadingLayout.HORIZONTAL && !latestIsZoomed && vw > 0) {
                            val xNorm = tapOffset.x / vw.toFloat()
                            when {
                                xNorm < 0.22f -> if (latestIsHorizontalRtl) latestOnTapNextPage() else latestOnTapPrevPage()
                                xNorm > 0.78f -> if (latestIsHorizontalRtl) latestOnTapPrevPage() else latestOnTapNextPage()
                                else -> latestOnTap()
                            }
                        } else {
                            latestOnTap()
                        }
                    },
                    onDoubleTap = { offset ->
                        if (!latestSelectionMode && !latestInkMode) latestOnDoubleTap(offset)
                    }
                )
            }
    ) {
        when {
            errorMessage != null -> {
                val isPasswordError = openError is PdfOpenException.PasswordProtected || openError is PdfOpenException.InvalidPassword
                var passwordInput by remember(openError) { mutableStateOf("") }
                var passwordVisible by remember { mutableStateOf(false) }
                var rememberPassword by remember { mutableStateOf(true) }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = if (isPasswordError) Icons.Rounded.Lock else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = if (openError is PdfOpenException.PasswordProtected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(48.dp)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = if (isPasswordError) stringResource(R.string.password_dialog_title) else errorMessage,
                        color = MaterialTheme.colorScheme.onBackground,
                        style = if (isPasswordError) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                    if (isPasswordError) {
                        if (openError is PdfOpenException.InvalidPassword) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = errorMessage,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            singleLine = true,
                            label = { Text(stringResource(R.string.password_dialog_hint)) },
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { if (passwordInput.isNotEmpty()) onSubmitPassword(passwordInput, rememberPassword) }),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = stringResource(R.string.password_toggle_visibility)
                                    )
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().widthIn(max = 320.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.widthIn(max = 320.dp)
                        ) {
                            Checkbox(
                                checked = rememberPassword,
                                onCheckedChange = { rememberPassword = it }
                            )
                            Text(
                                text = stringResource(R.string.remember_password_label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (isPasswordError) {
                            Button(
                                onClick = { if (passwordInput.isNotEmpty()) onSubmitPassword(passwordInput, rememberPassword) },
                                enabled = passwordInput.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(stringResource(R.string.unlock_pdf))
                            }
                        } else if (openError is PdfOpenException.PermissionDenied) {
                            Button(
                                onClick = onRelinkFile,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.relink_file))
                            }
                        }
                        OutlinedButton(onClick = onClose, shape = RoundedCornerShape(12.dp)) {
                            Text(stringResource(R.string.back))
                        }
                    }
                }
            }
            !isLoaded -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }
            else -> {
                val pageItemContent: @Composable (Int) -> Unit = { pageIndex ->
                    val highlights = highlightsByPage[pageIndex] ?: emptyList()
                    val strokes = strokesByPage[pageIndex] ?: emptyList()
                    val pageMatches = matchesByPage[pageIndex] ?: emptyList()
                    val pageSelectedSpans = if (selectedPage == pageIndex) selectedSpans else emptyList()
                    val pageSelectedHighlight = if (selectedHighlight?.pageIndex == pageIndex) selectedHighlight else null

                    PdfPageItem(
                        renderer = renderer, pageIndex = pageIndex, pageColorMode = pageColorMode, cardBg = cardBg,
                        readingLayout = readingLayout, uri = uri, textExtractor = textExtractor, highlights = highlights,
                        inkStrokes = strokes,
                        selectedSpans = pageSelectedSpans, selectedHighlight = pageSelectedHighlight,
                        searchQuery = searchQuery, pageSearchMatches = pageMatches,
                        activeSearchMatch = activeSearchMatch?.takeIf { it.pageIndex == pageIndex },
                        renderTargetWidth = renderTargetWidth,
                        zoomScale = scale,
                        zoomOffsetX = offsetX,
                        zoomOffsetY = offsetY,
                        viewportSize = viewportSizePx,
                        isSelectionModeActive = isSelectionModeActive,
                        isInkModeActive = isInkModeActive,
                        inkColorArgb = inkColorArgb,
                        inkWidthNorm = inkWidthNorm,
                        isInkEraserActive = isInkEraserActive,
                        cropMargins = cropMargins,
                        contrastLevel = contrastLevel,
                        rotationDegrees = pageRotations[pageIndex] ?: 0,
                        onSelectSpans = { spans -> onSelectSpans(pageIndex, spans) },
                        onTapHighlight = onTapHighlight, onClearSelection = onClearSelection,
                        onStrokeCompleted = onStrokeCompleted,
                        onReplaceErasedStroke = onReplaceErasedStroke
                    )
                }

                if (readingLayout == ReadingLayout.VERTICAL) {
                    LazyColumn(
                        state = listState,
                        userScrollEnabled = !isSelectionModeActive && !isInkModeActive && !isZoomed,
                        modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        items(renderer.pageCount, key = { "${uri}_$it" }) { pageIndex -> pageItemContent(pageIndex) }
                    }
                } else {
                    CompositionLocalProvider(LocalLayoutDirection provides pagerDirection) {
                        HorizontalPager(
                            state = pagerState,
                            userScrollEnabled = !isSelectionModeActive && !isInkModeActive && !isZoomed,
                            key = { "${uri}_$it" },
                            modifier = Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offsetX, translationY = offsetY),
                            pageSpacing = 0.dp
                        ) { pagerIndex ->
                            if (isTwoPageSpread) {
                                PdfTwoPageSpreadItem(
                                    renderer = renderer,
                                    spreadIndex = pagerIndex,
                                    pageColorMode = pageColorMode,
                                    cardBg = cardBg,
                                    isHorizontalRtl = isHorizontalRtl,
                                    uri = uri,
                                    textExtractor = textExtractor,
                                    highlightsByPage = highlightsByPage,
                                    strokesByPage = strokesByPage,
                                    matchesByPage = matchesByPage,
                                    selectedSpans = selectedSpans,
                                    selectedHighlight = selectedHighlight,
                                    selectedPage = selectedPage,
                                    searchQuery = searchQuery,
                                    activeSearchMatch = activeSearchMatch,
                                    renderTargetWidth = renderTargetWidth,
                                    zoomScale = scale,
                                    zoomOffsetX = offsetX,
                                    zoomOffsetY = offsetY,
                                    viewportSize = viewportSizePx,
                                    isSelectionModeActive = isSelectionModeActive,
                                    isInkModeActive = isInkModeActive,
                                    inkColorArgb = inkColorArgb,
                                    inkWidthNorm = inkWidthNorm,
                                    isInkEraserActive = isInkEraserActive,
                                    cropMargins = cropMargins,
                                    contrastLevel = contrastLevel,
                                    pageRotations = pageRotations,
                                    onSelectSpans = onSelectSpans,
                                    onTapHighlight = onTapHighlight,
                                    onClearSelection = onClearSelection,
                                    onStrokeCompleted = onStrokeCompleted,
                                    onReplaceErasedStroke = onReplaceErasedStroke
                                )
                            } else {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { pageItemContent(pagerIndex) }
                            }
                        }
                    }
                }
            }
        }
    }
}
