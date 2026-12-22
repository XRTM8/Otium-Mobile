package com.otium.lab.pdf.model

import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.otium.lab.R
import com.otium.lab.core.extensions.appContainer
import com.otium.lab.core.extensions.findActivity
import com.otium.lab.library.DocumentStore
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.NativePdfRenderer
import com.otium.lab.pdf.PdfOpenException
import com.otium.lab.pdf.store.AnnotationStore
import com.otium.lab.pdf.store.InkAnnotationStore
import com.otium.lab.pdf.store.PdfPasswordStore
import com.otium.lab.pdf.text.PdfBackgroundIndexer
import com.otium.lab.pdf.text.PdfOutlineExtractor
import com.otium.lab.pdf.text.PdfSearchEngine
import com.otium.lab.pdf.text.PdfTextExtractor
import com.otium.lab.ui.theme.AppThemeMode
import com.otium.lab.ui.theme.ThemePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class LoadedDocData(
    val doc: com.otium.lab.library.StoredDocument?,
    val highlights: List<PdfHighlight>,
    val bookmarks: List<PdfBookmark>,
    val strokes: List<PdfInkStroke>
)

private data class InkHistoryEntry(
    val deleted: List<PdfInkStroke>,
    val added: List<PdfInkStroke>
)

@Stable
class PdfViewerState(
    val uri: Uri,
    val title: String,
    val context: Context,
    val renderer: NativePdfRenderer,
    val documentStore: DocumentStore,
    val annotationStore: AnnotationStore,
    val inkAnnotationStore: InkAnnotationStore,
    val textExtractor: PdfTextExtractor,
    val listState: LazyListState,
    val pagerState: PagerState,
    val onMarkSavedToLibrary: (Uri, String) -> Unit = { _, _ -> }
) {
    var activeUri by mutableStateOf(uri)
    var effectiveUri by mutableStateOf(uri)
    var pdfPassword by mutableStateOf<String?>(null)
    var showThumbnailsGrid by mutableStateOf(false)
    var showReflowDialog by mutableStateOf(false)
    var isSavedToLibrary by mutableStateOf(true)
    var isLoaded by mutableStateOf(false)
    var openError by mutableStateOf<PdfOpenException?>(null)
    var errorMessage by mutableStateOf<String?>(null)
    var showControls by mutableStateOf(true)
    var showJumpDialog by mutableStateOf(false)
    var showNoteDialog by mutableStateOf(false)
    var isSelectionModeActive by mutableStateOf(false)
    var activeHighlightStyle by mutableStateOf(HighlightStyle.HIGHLIGHT)
    var isInkModeActive by mutableStateOf(false)
    var inkColorArgb by mutableLongStateOf(0xFFEF4444L)
    var inkWidthNorm by mutableFloatStateOf(0.003f)
    var isInkEraserActive by mutableStateOf(false)
    private var inkUndoStack by mutableStateOf<List<InkHistoryEntry>>(emptyList())
    private var inkRedoStack by mutableStateOf<List<InkHistoryEntry>>(emptyList())
    val canUndoInk: Boolean get() = inkUndoStack.isNotEmpty()
    val canRedoInk: Boolean get() = inkRedoStack.isNotEmpty()
    var isTwoPageSpread by mutableStateOf(false)
    var cropMargins by mutableStateOf(false)
    var contrastLevel by mutableFloatStateOf(1.0f)
    var brightnessOverride by mutableStateOf<Float?>(null)
    var keepScreenOnOverride by mutableStateOf<Boolean?>(null)
    var isManualLandscape by mutableStateOf(false)
    var lockHorizontalPan by mutableStateOf(false)
    var isHorizontalRtl by mutableStateOf(true)
    var lastOverlayInteractionMs by mutableLongStateOf(0L)
    var pageRotations by mutableStateOf<Map<Int, Int>>(emptyMap())
    val jumpHistory = com.otium.shared.core.PageJumpHistory(maxEntries = 50)
    var previousJumpPage by mutableStateOf<Int?>(null)

    fun recordJump(fromPage: Int, toPage: Int) {
        jumpHistory.recordJump(fromPage, toPage)
        previousJumpPage = if (jumpHistory.canGoBack) fromPage else null
    }

    fun popJumpBack(currentPage: Int): Int? {
        val target = jumpHistory.goBack(currentPage) ?: return null
        previousJumpPage = jumpHistory.peekBack()
        return target
    }

    fun popJumpForward(currentPage: Int): Int? {
        val target = jumpHistory.goForward(currentPage) ?: return null
        previousJumpPage = jumpHistory.peekBack()
        return target
    }

    fun buildAnnotationsMarkdown(documentTitle: String, totalPages: Int): String {
        return com.otium.shared.core.SharedAnnotationsMarkdownExporter.exportToMarkdown(
            documentTitle = documentTitle,
            totalPages = totalPages,
            bookmarks = allBookmarks.map { it.pageIndex + 1 },
            highlights = allHighlights.map { hl ->
                com.otium.shared.core.ExportableHighlight(
                    pageNumber = hl.pageIndex + 1,
                    text = hl.text,
                    note = hl.note,
                    colorHex = String.format("#%06X", (0xFFFFFF and hl.colorArgb.toInt()))
                )
            }
        )
    }

    fun rotatePage90(pageIndex: Int) {
        val current = pageRotations[pageIndex] ?: 0
        val next = (current + 90) % 360
        pageRotations = if (next == 0) pageRotations - pageIndex else pageRotations + (pageIndex to next)
    }

    var savedPage by mutableIntStateOf(1)
    var savedOffset by mutableIntStateOf(0)
    var allHighlights by mutableStateOf<List<PdfHighlight>>(emptyList())
    var allBookmarks by mutableStateOf<List<PdfBookmark>>(emptyList())
    var allInkStrokes by mutableStateOf<List<PdfInkStroke>>(emptyList())

    var selectedSpans by mutableStateOf<List<PdfTextSpan>>(emptyList())
    var selectedHighlight by mutableStateOf<PdfHighlight?>(null)
    var selectedPage by mutableIntStateOf(0)

    var hasRestoredPosition by mutableStateOf(false)
    var showResumePill by mutableStateOf(false)
    var readingLayout by mutableStateOf(ReadingLayout.VERTICAL)
    var pageColorMode by mutableStateOf(PageColorMode.ORIGINAL)

    var viewportSize by mutableStateOf(IntSize.Zero)
    var targetScale by mutableFloatStateOf(1f)
    var offsetX by mutableFloatStateOf(0f)
    var offsetY by mutableFloatStateOf(0f)

    var isDraggingSlider by mutableStateOf(false)
    var sliderValue by mutableFloatStateOf(1f)

    var showSearch by mutableStateOf(false)
    var showTocDialog by mutableStateOf(false)
    var showDisplaySheet by mutableStateOf(false)
    var searchQuery by mutableStateOf("")
    var searchMatches by mutableStateOf<List<PdfSearchMatch>>(emptyList())
    var searchReachedCap by mutableStateOf(false)
    var currentMatchIndex by mutableIntStateOf(0)
    var isSearching by mutableStateOf(false)
    var searchJob: Job? = null
    var outline by mutableStateOf<List<PdfOutlineItem>>(emptyList())

    fun clearSelection() {
        selectedSpans = emptyList()
        selectedHighlight = null
    }

    fun handleBack(onClose: () -> Unit) {
        when {
            showNoteDialog -> showNoteDialog = false
            showThumbnailsGrid -> showThumbnailsGrid = false
            showReflowDialog -> showReflowDialog = false
            showDisplaySheet -> showDisplaySheet = false
            showSearch -> closeSearch()
            showTocDialog -> showTocDialog = false
            selectedSpans.isNotEmpty() || selectedHighlight != null -> clearSelection()
            isInkModeActive -> isInkModeActive = false
            isSelectionModeActive -> isSelectionModeActive = false
            else -> onClose()
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        showSearch = false
        searchQuery = ""
        searchMatches = emptyList()
        searchReachedCap = false
        isSearching = false
    }

    fun updateSearchQuery(scope: CoroutineScope, query: String, onScrollToPage: (Int) -> Unit) {
        searchQuery = query
        searchJob?.cancel()
        if (query.isBlank()) {
            searchMatches = emptyList()
            searchReachedCap = false
            isSearching = false
            return
        }
        searchJob = scope.launch {
            delay(250)
            isSearching = true
            var scrolledToFirst = false
            val maxResults = 100
            val res = PdfSearchEngine.search(
                extractor = textExtractor,
                uri = effectiveUri,
                pageCount = renderer.pageCount,
                query = query,
                maxResults = maxResults,
                onProgress = { partial ->
                    searchMatches = partial
                    if (!scrolledToFirst && partial.isNotEmpty()) {
                        scrolledToFirst = true
                        currentMatchIndex = 0
                        onScrollToPage(partial[0].pageIndex)
                    }
                }
            )
            searchMatches = res
            searchReachedCap = res.size >= maxResults
            currentMatchIndex = 0
            isSearching = false
            if (!scrolledToFirst && res.isNotEmpty()) onScrollToPage(res[0].pageIndex)
        }
    }

    fun cycleHighlightStyle(scope: CoroutineScope) {
        val next = when (activeHighlightStyle) {
            HighlightStyle.HIGHLIGHT -> HighlightStyle.UNDERLINE
            HighlightStyle.UNDERLINE -> HighlightStyle.STRIKETHROUGH
            HighlightStyle.STRIKETHROUGH -> HighlightStyle.HIGHLIGHT
        }
        activeHighlightStyle = next
        val existing = selectedHighlight
        if (existing != null) {
            val updated = existing.copy(style = next)
            selectedHighlight = updated
            scope.launch {
                allHighlights = withContext(Dispatchers.IO) {
                    annotationStore.saveHighlight(activeUri, updated)
                    annotationStore.getAllHighlights(activeUri)
                }
            }
        }
    }

    fun applyHighlight(scope: CoroutineScope, colorArgb: Long, noteOverride: String? = null) {
        val existing = selectedHighlight
        val spans = selectedSpans
        val targetPage = selectedPage
        val chosenStyle = activeHighlightStyle
        clearSelection()
        isSelectionModeActive = false
        scope.launch {
            val toSave = existing?.copy(
                colorArgb = colorArgb,
                note = noteOverride ?: existing.note
            ) ?: if (spans.isNotEmpty()) {
                PdfHighlight(
                    pageIndex = targetPage,
                    text = spans.joinToString(" ") { it.text },
                    colorArgb = colorArgb,
                    bounds = spans.map { NormalizedRect(it.normLeft, it.normTop, it.normRight, it.normBottom) },
                    note = noteOverride ?: "",
                    style = chosenStyle
                )
            } else null
            if (toSave != null) {
                val targetUri = if (!isSavedToLibrary) {
                    val (importedUri, importedTitle) = withContext(Dispatchers.IO) {
                        documentStore.importExternalAndSave(activeUri, title)
                    }
                    activeUri = importedUri
                    isSavedToLibrary = true
                    onMarkSavedToLibrary(importedUri, importedTitle)
                    importedUri
                } else {
                    activeUri
                }
                allHighlights = withContext(Dispatchers.IO) {
                    annotationStore.saveHighlight(targetUri, toSave)
                    annotationStore.getAllHighlights(targetUri)
                }
                documentStore.addOrUpdateDocument(targetUri, title)
                val beamClient = context.appContainer().beamClient
                if (beamClient.connected.value && toSave.text.isNotBlank()) {
                    beamClient.send(
                        com.otium.shared.protocol.BeamMessage.HighlightSync(
                            title = title,
                            page = toSave.pageIndex + 1,
                            text = toSave.text,
                            colorHex = String.format("#%06X", (0xFFFFFF and toSave.colorArgb.toInt())),
                            note = toSave.note
                        )
                    )
                }
                if (existing == null) {
                    Toast.makeText(context, context.getString(R.string.highlight_saved), Toast.LENGTH_SHORT).show()
                } else if (noteOverride != null) {
                    Toast.makeText(context, context.getString(R.string.note_saved), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun deleteHighlight(scope: CoroutineScope, target: PdfHighlight?) {
        selectedHighlight = null
        isSelectionModeActive = false
        if (target == null) return
        scope.launch {
            allHighlights = withContext(Dispatchers.IO) {
                annotationStore.deleteHighlight(activeUri, target.id)
                annotationStore.getAllHighlights(activeUri)
            }
            Toast.makeText(context, context.getString(R.string.highlight_deleted), Toast.LENGTH_SHORT).show()
        }
    }

    fun toggleBookmark(scope: CoroutineScope, pageIndex: Int) {
        val chapterLabel = outline.lastOrNull { it.pageIndex <= pageIndex }?.title ?: ""
        scope.launch {
            val targetUri = if (!isSavedToLibrary) {
                val (importedUri, importedTitle) = withContext(Dispatchers.IO) {
                    documentStore.importExternalAndSave(activeUri, title)
                }
                activeUri = importedUri
                isSavedToLibrary = true
                onMarkSavedToLibrary(importedUri, importedTitle)
                importedUri
            } else {
                activeUri
            }
            val added = withContext(Dispatchers.IO) {
                annotationStore.toggleBookmark(targetUri, pageIndex, chapterLabel)
            }
            allBookmarks = withContext(Dispatchers.IO) { annotationStore.getBookmarks(targetUri) }
            val msg = if (added) {
                context.getString(R.string.bookmark_added_toast, pageIndex + 1)
            } else {
                context.getString(R.string.bookmark_removed_toast)
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteBookmark(scope: CoroutineScope, bookmark: PdfBookmark) {
        scope.launch {
            allBookmarks = withContext(Dispatchers.IO) {
                annotationStore.deleteBookmark(bookmark.id)
                annotationStore.getBookmarks(activeUri)
            }
        }
    }

    fun shareDocument(scope: CoroutineScope) {
        scope.launch {
            val intent = withContext(Dispatchers.IO) {
                DocumentExporter.prepareShareIntent(context, activeUri, title)
            }
            if (intent != null) {
                context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_document_chooser)))
            } else {
                Toast.makeText(context, context.getString(R.string.share_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun saveInkStroke(scope: CoroutineScope, stroke: PdfInkStroke) {
        scope.launch {
            val isNewSave = !isSavedToLibrary
            val targetUri = if (isNewSave) {
                val (importedUri, importedTitle) = withContext(Dispatchers.IO) {
                    documentStore.importExternalAndSave(activeUri, title)
                }
                activeUri = importedUri
                isSavedToLibrary = true
                onMarkSavedToLibrary(importedUri, importedTitle)
                Toast.makeText(context, context.getString(R.string.saved_to_library_toast), Toast.LENGTH_SHORT).show()
                importedUri
            } else {
                activeUri
            }
            inkUndoStack = inkUndoStack + InkHistoryEntry(deleted = emptyList(), added = listOf(stroke))
            inkRedoStack = emptyList()
            allInkStrokes = withContext(Dispatchers.IO) {
                inkAnnotationStore.saveStroke(targetUri, stroke)
                inkAnnotationStore.getAllStrokes(targetUri)
            }
        }
    }

    fun undoLastInkStroke(scope: CoroutineScope, pageIndex: Int) {
        val entry = inkUndoStack.lastOrNull()
        if (entry != null) {
            inkUndoStack = inkUndoStack.dropLast(1)
            inkRedoStack = inkRedoStack + entry
            scope.launch {
                allInkStrokes = withContext(Dispatchers.IO) {
                    entry.added.forEach { inkAnnotationStore.deleteStroke(it.id) }
                    entry.deleted.forEach { inkAnnotationStore.saveStroke(activeUri, it) }
                    inkAnnotationStore.getAllStrokes(activeUri)
                }
            }
            return
        }
        val lastOnPage = allInkStrokes.lastOrNull { it.pageIndex == pageIndex }
            ?: allInkStrokes.lastOrNull()
            ?: return
        replaceErasedInkStroke(scope, lastOnPage.id, emptyList())
    }

    fun redoLastInkStroke(scope: CoroutineScope) {
        val entry = inkRedoStack.lastOrNull() ?: return
        inkRedoStack = inkRedoStack.dropLast(1)
        inkUndoStack = inkUndoStack + entry
        scope.launch {
            allInkStrokes = withContext(Dispatchers.IO) {
                entry.deleted.forEach { inkAnnotationStore.deleteStroke(it.id) }
                entry.added.forEach { inkAnnotationStore.saveStroke(activeUri, it) }
                inkAnnotationStore.getAllStrokes(activeUri)
            }
        }
    }

    fun replaceErasedInkStroke(scope: CoroutineScope, oldStrokeId: String, replacements: List<PdfInkStroke>) {
        val deletedStroke = allInkStrokes.firstOrNull { it.id == oldStrokeId }
        if (deletedStroke != null) {
            inkUndoStack = inkUndoStack + InkHistoryEntry(deleted = listOf(deletedStroke), added = replacements)
            inkRedoStack = emptyList()
        }
        scope.launch {
            allInkStrokes = withContext(Dispatchers.IO) {
                inkAnnotationStore.deleteStroke(oldStrokeId)
                for (s in replacements) {
                    inkAnnotationStore.saveStroke(activeUri, s)
                }
                inkAnnotationStore.getAllStrokes(activeUri)
            }
        }
    }

    fun clearPageInk(scope: CoroutineScope, pageIndex: Int) {
        val pageStrokes = allInkStrokes.filter { it.pageIndex == pageIndex }
        if (pageStrokes.isEmpty()) return
        inkUndoStack = inkUndoStack + InkHistoryEntry(deleted = pageStrokes, added = emptyList())
        inkRedoStack = emptyList()
        scope.launch {
            allInkStrokes = withContext(Dispatchers.IO) {
                pageStrokes.forEach { inkAnnotationStore.deleteStroke(it.id) }
                inkAnnotationStore.getAllStrokes(activeUri)
            }
        }
    }
}

@Composable
fun rememberPdfViewerState(
    uri: Uri,
    title: String,
    themePreferences: ThemePreferences,
    initialSavedToLibrary: Boolean = true,
    onMarkSavedToLibrary: (Uri, String) -> Unit = { _, _ -> }
): PdfViewerState {
    val context = LocalContext.current
    val layoutDir = LocalLayoutDirection.current
    val container = remember(context) { context.appContainer() }
    val renderer = remember(uri) { NativePdfRenderer(context) }
    val textExtractor = remember(uri) { PdfTextExtractor(context) }

    var isTwoPageSpreadState by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = {
            val total = renderer.pageCount.coerceAtLeast(1)
            if (isTwoPageSpreadState) ((total + 1) / 2).coerceAtLeast(1) else total
        }
    )

    val passwordStore = remember(context) { PdfPasswordStore(context) }
    val state = remember(uri) {
        PdfViewerState(
            uri = uri,
            title = title,
            context = context,
            renderer = renderer,
            documentStore = container.documentStore,
            annotationStore = container.annotationStore,
            inkAnnotationStore = container.inkAnnotationStore,
            textExtractor = textExtractor,
            listState = listState,
            pagerState = pagerState,
            onMarkSavedToLibrary = onMarkSavedToLibrary
        ).apply {
            readingLayout = if (themePreferences.defaultHorizontalLayout.value) ReadingLayout.HORIZONTAL else ReadingLayout.VERTICAL
            isHorizontalRtl = layoutDir == LayoutDirection.Rtl
            pageColorMode = when (themePreferences.currentTheme.value) {
                AppThemeMode.AMOLED -> PageColorMode.AMOLED_BLACK
                AppThemeMode.CREAM -> PageColorMode.SEPIA
                else -> PageColorMode.ORIGINAL
            }
            isSavedToLibrary = initialSavedToLibrary
        }
    }

    LaunchedEffect(uri) {
        if (state.pdfPassword == null) {
            state.pdfPassword = withContext(Dispatchers.IO) { passwordStore.getPassword(uri) }
        }
    }

    LaunchedEffect(state.isTwoPageSpread) {
        isTwoPageSpreadState = state.isTwoPageSpread
    }

    val globalKeepScreenOn by themePreferences.keepScreenOn
    val effectiveKeepScreenOn = state.keepScreenOnOverride ?: globalKeepScreenOn
    DisposableEffect(effectiveKeepScreenOn) {
        val window = context.findActivity()?.window
        if (effectiveKeepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(state.brightnessOverride) {
        val window = context.findActivity()?.window
        if (window != null) {
            val lp = window.attributes
            lp.screenBrightness = state.brightnessOverride ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }
        onDispose {
            val w = context.findActivity()?.window
            if (w != null) {
                val lp = w.attributes
                lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                w.attributes = lp
            }
        }
    }
    DisposableEffect(state.isManualLandscape) {
        val activity = context.findActivity()
        if (activity != null) {
            activity.requestedOrientation = if (state.isManualLandscape) {
                ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            }
        }
        onDispose {
            context.findActivity()?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
    }
    DisposableEffect(state.showControls) {
        val window = context.findActivity()?.window
        val insets = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (state.showControls) {
            insets?.show(WindowInsetsCompat.Type.systemBars())
        } else {
            insets?.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            val window = context.findActivity()?.window
            val insets = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    LaunchedEffect(state.activeUri, state.pdfPassword) {
        state.isLoaded = false
        state.openError = null
        state.errorMessage = null
        try {
            val targetUri = state.activeUri
            val password = state.pdfPassword
            textExtractor.setPassword(password)
            val (storedDoc, highlights, bookmarks, strokes) = withContext(Dispatchers.IO) {
                renderer.open(targetUri, title, password)
                LoadedDocData(
                    doc = container.documentStore.getDocument(targetUri),
                    highlights = container.annotationStore.getAllHighlights(targetUri),
                    bookmarks = container.annotationStore.getBookmarks(targetUri),
                    strokes = container.inkAnnotationStore.getAllStrokes(targetUri)
                )
            }
            state.effectiveUri = renderer.effectiveUri ?: targetUri
            if (storedDoc != null) {
                state.isSavedToLibrary = true
                storedDoc.readingLayout.takeIf { it.isNotBlank() }?.let { savedLayout ->
                    runCatching { ReadingLayout.valueOf(savedLayout) }.getOrNull()?.let {
                        state.readingLayout = it
                    }
                }
                if (themePreferences.currentTheme.value != AppThemeMode.LIGHT) {
                    storedDoc.colorMode.takeIf { it.isNotBlank() }?.let { savedMode ->
                        runCatching { PageColorMode.valueOf(savedMode) }.getOrNull()?.let {
                            state.pageColorMode = it
                        }
                    }
                } else {
                    state.pageColorMode = PageColorMode.ORIGINAL
                }
                state.cropMargins = storedDoc.cropMargins
                state.contrastLevel = storedDoc.contrastLevel
                state.lockHorizontalPan = storedDoc.lockHorizontalPan
                storedDoc.horizontalRtl?.let { state.isHorizontalRtl = it }
                state.isTwoPageSpread = storedDoc.twoPageSpread
            }
            val lastPage = storedDoc?.lastPage ?: 1
            val lastOffset = storedDoc?.scrollOffset ?: 0
            state.savedPage = lastPage
            state.savedOffset = lastOffset
            state.allHighlights = highlights
            state.allBookmarks = bookmarks
            state.allInkStrokes = strokes
            state.hasRestoredPosition = lastPage <= 1
            state.showResumePill = lastPage > 1
            state.isLoaded = true
        } catch (e: PdfOpenException) {
            if (e is PdfOpenException.InvalidPassword) {
                passwordStore.clearPassword(state.activeUri)
            }
            state.openError = e
            state.errorMessage = when (e) {
                is PdfOpenException.PasswordProtected -> context.getString(R.string.error_password_protected)
                is PdfOpenException.InvalidPassword -> context.getString(R.string.password_wrong_error)
                is PdfOpenException.PermissionDenied -> context.getString(R.string.error_permission_lost)
                is PdfOpenException.InvalidDocument -> context.getString(R.string.error_invalid_pdf)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            state.errorMessage = e.localizedMessage ?: context.getString(R.string.error_invalid_pdf)
        }
    }
    val appContext = remember(context) { context.applicationContext }
    DisposableEffect(appContext, uri) {
        val callbacks = object : android.content.ComponentCallbacks2 {
            @Suppress("OVERRIDE_DEPRECATION")
            override fun onTrimMemory(level: Int) {
                if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
                    level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
                ) {
                    val keepIdx = (listState.firstVisibleItemIndex).coerceAtLeast(0)
                    renderer.trimMemory(keepPageIndex = keepIdx)
                    com.otium.lab.library.util.PdfThumbnailLoader.trimMemory()
                }
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {}

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onLowMemory() {
                renderer.trimMemory(keepPageIndex = null)
                com.otium.lab.library.util.PdfThumbnailLoader.trimMemory()
            }
        }
        appContext.registerComponentCallbacks(callbacks)
        onDispose {
            appContext.unregisterComponentCallbacks(callbacks)
            state.searchJob?.cancel()
            renderer.close()
            textExtractor.clearCache()
        }
    }

    LaunchedEffect(state.isLoaded, state.showControls, state.lastOverlayInteractionMs) {
        if (state.isLoaded && state.showControls) {
            val waitMs = if (state.lastOverlayInteractionMs == 0L) 2200L else 3600L
            delay(waitMs)
            val hasActiveUi = state.showSearch ||
                state.showThumbnailsGrid ||
                state.showReflowDialog ||
                state.showJumpDialog ||
                state.showNoteDialog ||
                state.showTocDialog ||
                state.showDisplaySheet ||
                state.isSelectionModeActive ||
                state.isInkModeActive ||
                state.openError != null ||
                state.isDraggingSlider
            val idleSinceInteraction = state.lastOverlayInteractionMs == 0L ||
                (System.currentTimeMillis() - state.lastOverlayInteractionMs >= 3200L)
            if (!hasActiveUi && idleSinceInteraction) {
                state.showControls = false
            }
        }
    }

    LaunchedEffect(state.effectiveUri, state.isLoaded) {
        if (state.isLoaded) {
            delay(450)
            state.outline = PdfOutlineExtractor.extractOutline(textExtractor, state.effectiveUri)
            PdfBackgroundIndexer.startIndexing(
                scope = this,
                extractor = textExtractor,
                uri = state.effectiveUri,
                startPageIndex = (state.savedPage - 1).coerceAtLeast(0),
                pageCount = renderer.pageCount,
                isBusyProvider = {
                    listState.isScrollInProgress ||
                        pagerState.isScrollInProgress ||
                        state.targetScale > 1.05f
                }
            )
        }
    }

    return state
}
