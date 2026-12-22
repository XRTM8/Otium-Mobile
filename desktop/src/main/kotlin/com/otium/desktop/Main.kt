package com.otium.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.otium.desktop.beam.BeamPairingDialog
import com.otium.desktop.beam.DesktopBeamHost
import com.otium.desktop.i18n.stringsFor
import com.otium.desktop.library.DesktopLibraryScreen
import com.otium.desktop.model.*
import com.otium.desktop.pdf.DesktopPdfRenderer
import com.otium.desktop.pdf.DesktopPrintHelper
import com.otium.desktop.pdf.PdfOpenStatus
import com.otium.desktop.reader.DesktopReaderScreen
import com.otium.desktop.reader.components.PdfPasswordDialog
import com.otium.desktop.settings.DesktopSettingsScreen
import com.otium.desktop.store.DesktopBackupManager
import com.otium.desktop.store.DesktopFtsIndexer
import com.otium.desktop.store.DesktopLibraryStore
import com.otium.desktop.store.PdfImportResult
import com.otium.desktop.ui.CommandPaletteDialog
import com.otium.desktop.ui.DesktopAppShell
import com.otium.desktop.ui.DesktopTitleBar
import com.otium.desktop.ui.DropTargetOverlay
import com.otium.desktop.update.DesktopUpdateBanner
import com.otium.desktop.update.DesktopUpdateManager
import com.otium.desktop.update.DesktopUpdateState
import com.otium.shared.core.SharedDocumentProgress
import com.otium.shared.core.SharedLibrarySyncEngine
import com.otium.shared.protocol.BeamMessage
import com.otium.shared.protocol.BeamPoint
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumTheme
import com.otium.shared.theme.OtiumThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.*
import java.io.File
import javax.imageio.ImageIO

private val DesktopTajawalFontFamily = FontFamily(
    Font("font/tajawal_regular.ttf", FontWeight.Normal),
    Font("font/tajawal_medium.ttf", FontWeight.Medium),
    Font("font/tajawal_bold.ttf", FontWeight.SemiBold),
    Font("font/tajawal_bold.ttf", FontWeight.Bold)
)

@OptIn(FlowPreview::class)
fun main(args: Array<String>) = application {
    val store = remember { DesktopLibraryStore() }
    val updateManager = remember { DesktopUpdateManager() }
    val scope = rememberCoroutineScope()
    val ftsIndexer = remember { DesktopFtsIndexer(store, scope) }
    val beamHost = remember { DesktopBeamHost(scope) }

    var documents by remember { mutableStateOf<List<DesktopDocument>>(emptyList()) }
    var prefs by remember { mutableStateOf(DesktopPreferences()) }
    var prefsLoaded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(DesktopNavTab.LIBRARY) }
    var openDocIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeDocId by remember { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showBeamDialog by remember { mutableStateOf(false) }
    var showCommandPalette by remember { mutableStateOf(false) }
    var passwordPromptFile by remember { mutableStateOf<File?>(null) }
    var passwordRetry by remember { mutableStateOf(false) }
    var isDraggingFile by remember { mutableStateOf(false) }
    var backupNotice by remember { mutableStateOf<String?>(null) }
    var laserPoint by remember { mutableStateOf<BeamPoint?>(null) }
    var updateState by remember { mutableStateOf<DesktopUpdateState>(DesktopUpdateState.Idle) }
    val beamStatus by beamHost.status.collectAsState()

    val windowState = rememberWindowState(size = DpSize(1360.dp, 860.dp))

    LaunchedEffect(Unit) {
        val loadedPrefs = store.loadPreferences()
        prefs = loadedPrefs
        prefsLoaded = true
        windowState.size = DpSize(loadedPrefs.windowWidthDp.dp, loadedPrefs.windowHeightDp.dp)
        if (loadedPrefs.windowMaximized) windowState.placement = WindowPlacement.Maximized

        var loadedDocs = store.loadDocuments()
        val pageFlagIdx = args.indexOfFirst { it == "--page" }
        val requestedPage = if (pageFlagIdx >= 0) args.getOrNull(pageFlagIdx + 1)?.toIntOrNull() else null
        val argFile = args.firstOrNull { !it.startsWith("--") && it.endsWith(".pdf", ignoreCase = true) }?.let { File(it) }
        if (argFile != null && argFile.exists()) {
            when (val imported = store.importOrUpdatePdf(argFile, loadedDocs)) {
                is PdfImportResult.Success -> {
                    val targetDoc = if (requestedPage != null) {
                        val clamped = requestedPage.coerceIn(1, imported.document.totalPages.coerceAtLeast(1))
                        imported.document.copy(lastPage = clamped)
                    } else imported.document
                    loadedDocs = imported.documents.map { if (it.id == targetDoc.id) targetDoc else it }
                    if (requestedPage != null) store.updateLastPage(targetDoc.id, targetDoc.lastPage)
                    openDocIds = listOf(targetDoc.id)
                    activeDocId = targetDoc.id
                    activeTab = DesktopNavTab.READER
                    ftsIndexer.enqueueIfNeeded(targetDoc)
                }
                is PdfImportResult.PasswordRequired -> passwordPromptFile = imported.file
                PdfImportResult.Failed -> {}
            }
        } else {
            val validIds = loadedDocs.map { it.id }.toSet()
            val restoredOpen = loadedPrefs.openDocIds.filter { it in validIds }
            if (restoredOpen.isNotEmpty()) {
                openDocIds = restoredOpen
                val restoredActiveId = loadedPrefs.activeDocId?.takeIf { it in restoredOpen } ?: restoredOpen.last()
                activeDocId = restoredActiveId
                loadedDocs.find { it.id == restoredActiveId }?.let { active ->
                    if (DesktopPdfRenderer.probeDocument(active.filePath) == PdfOpenStatus.PasswordRequired) {
                        passwordPromptFile = File(active.filePath)
                    }
                }
            }
        }
        documents = loadedDocs
        updateManager.checkForUpdates(silentOnNetworkError = true).collect { state ->
            if (state !is DesktopUpdateState.UpToDate) updateState = state
        }
    }

    LaunchedEffect(prefsLoaded) {
        if (!prefsLoaded) return@LaunchedEffect
        snapshotFlow { Triple(windowState.size.width.value, windowState.size.height.value, windowState.placement == WindowPlacement.Maximized) }
            .distinctUntilChanged()
            .debounce(400)
            .collect { (w, h, max) ->
                val next = prefs.copy(
                    windowWidthDp = if (!max) w.coerceIn(900f, 3840f) else prefs.windowWidthDp,
                    windowHeightDp = if (!max) h.coerceIn(600f, 2160f) else prefs.windowHeightDp,
                    windowMaximized = max
                )
                if (next != prefs) {
                    prefs = next
                    store.savePreferences(next)
                }
            }
    }

    fun savePrefs(next: DesktopPreferences) {
        prefs = next
        scope.launch { store.savePreferences(next) }
    }

    val openDocuments = remember(documents, openDocIds) { openDocIds.mapNotNull { id -> documents.find { it.id == id } } }
    val activeDoc = remember(documents, activeDocId) { documents.find { it.id == activeDocId } }
    val strings = remember(prefs.languageMode) { stringsFor(prefs.languageMode) }
    val layoutDirection = if (prefs.languageMode == OtiumLanguageMode.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr
    val snackbarHostState = remember { SnackbarHostState() }

    fun persistTabs(ids: List<String>, active: String?) {
        savePrefs(prefs.copy(openDocIds = ids, activeDocId = active))
    }

    fun openDocumentInTab(doc: DesktopDocument) {
        scope.launch {
            when (DesktopPdfRenderer.probeDocument(doc.filePath)) {
                PdfOpenStatus.PasswordRequired -> {
                    passwordPromptFile = File(doc.filePath)
                    return@launch
                }
                PdfOpenStatus.Failed -> {
                    snackbarHostState.showSnackbar(strings.importFailed)
                    return@launch
                }
                is PdfOpenStatus.Ready -> {}
            }
            val nextIds = if (doc.id !in openDocIds) openDocIds + doc.id else openDocIds
            openDocIds = nextIds
            activeDocId = doc.id
            activeTab = DesktopNavTab.READER
            ftsIndexer.enqueueIfNeeded(doc)
            persistTabs(nextIds, doc.id)
        }
    }

    fun closeDocumentTab(doc: DesktopDocument) {
        val remaining = openDocIds - doc.id
        openDocIds = remaining
        scope.launch { DesktopPdfRenderer.evictDocument(doc.filePath) }
        if (activeDocId == doc.id) {
            activeDocId = remaining.lastOrNull()
            if (activeDocId == null) activeTab = DesktopNavTab.LIBRARY
        }
        persistTabs(remaining, activeDocId)
    }

    fun closeOtherTabs(keep: DesktopDocument) {
        openDocIds.filter { it != keep.id }.forEach { id ->
            documents.find { it.id == id }?.let { d -> scope.launch { DesktopPdfRenderer.evictDocument(d.filePath) } }
        }
        openDocIds = listOf(keep.id)
        activeDocId = keep.id
        persistTabs(openDocIds, keep.id)
    }

    fun closeAllTabs() {
        openDocuments.forEach { d -> scope.launch { DesktopPdfRenderer.evictDocument(d.filePath) } }
        openDocIds = emptyList()
        activeDocId = null
        activeTab = DesktopNavTab.LIBRARY
        persistTabs(emptyList(), null)
    }

    var docSaveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var activeWindow by remember { mutableStateOf<java.awt.Frame?>(null) }

    fun saveDocsNow(target: List<DesktopDocument> = documents) {
        docSaveJob?.cancel()
        scope.launch { store.saveDocuments(target) }
    }

    fun saveDocsDebounced(target: List<DesktopDocument> = documents) {
        docSaveJob?.cancel()
        docSaveJob = scope.launch {
            delay(600)
            store.saveDocuments(target)
        }
    }

    fun importFile(file: File, password: String? = null) {
        scope.launch {
            when (val result = store.importOrUpdatePdf(file, documents, password)) {
                is PdfImportResult.Success -> {
                    passwordPromptFile = null
                    passwordRetry = false
                    documents = result.documents
                    openDocumentInTab(result.document)
                }
                is PdfImportResult.PasswordRequired -> {
                    passwordRetry = password != null
                    passwordPromptFile = result.file
                }
                PdfImportResult.Failed -> {
                    passwordPromptFile = null
                    passwordRetry = false
                    snackbarHostState.showSnackbar(strings.importFailed)
                }
            }
        }
    }

    fun openPdfPicker() {
        scope.launch {
            val chosenFile = withContext(Dispatchers.Swing) {
                val dialog = FileDialog(activeWindow, strings.openPdf, FileDialog.LOAD).apply {
                    file = "*.pdf"
                    setFilenameFilter { _, name -> name.endsWith(".pdf", ignoreCase = true) }
                    isVisible = true
                }
                val dir = dialog.directory
                val chosen = dialog.file
                if (dir != null && chosen != null) File(dir, chosen) else null
            }
            if (chosenFile != null) {
                importFile(chosenFile)
            }
        }
    }

    fun updateDocumentPage(docId: String, newPage: Int) {
        val doc = documents.find { it.id == docId } ?: return
        val clamped = newPage.coerceIn(1, doc.totalPages.coerceAtLeast(1))
        if (clamped == doc.lastPage) return
        val updated = doc.copy(lastPage = clamped, lastOpenedEpochMs = System.currentTimeMillis())
        val nextDocs = documents.map { if (it.id == docId) updated else it }
        documents = nextDocs
        saveDocsDebounced(nextDocs)
    }

    fun updatePage(newPage: Int, broadcastSync: Boolean = true) {
        val doc = activeDoc ?: return
        val clamped = newPage.coerceIn(1, doc.totalPages.coerceAtLeast(1))
        val now = System.currentTimeMillis()
        val updated = doc.copy(lastPage = clamped, lastOpenedEpochMs = now)
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        if (broadcastSync && beamStatus.running) {
            beamHost.broadcast(BeamMessage.PageSync(clamped))
            beamHost.broadcast(BeamMessage.DocumentProgressSync(doc.title, clamped, doc.bookmarks, now))
        }
        docSaveJob?.cancel()
        docSaveJob = scope.launch {
            delay(350)
            if (!store.updateLastPage(doc.id, clamped, now)) {
                store.saveDocuments(nextDocs)
            }
        }
    }

    LaunchedEffect(beamHost) {
        beamHost.incoming.collect { msg ->
            when (msg) {
                is BeamMessage.PageSync -> updatePage(msg.page, broadcastSync = false)
                is BeamMessage.LaserMove -> laserPoint = if (msg.active) BeamPoint(msg.x, msg.y) else null
                is BeamMessage.DocumentProgressSync -> {
                    val target = documents.find { it.title.equals(msg.title, ignoreCase = true) }
                    if (target != null) {
                        val merged = SharedLibrarySyncEngine.mergeProgress(
                            local = SharedDocumentProgress(
                                title = target.title,
                                lastPage = target.lastPage,
                                totalPages = target.totalPages,
                                bookmarks = target.bookmarks,
                                updatedAtEpochMs = target.lastOpenedEpochMs
                            ),
                            remote = SharedDocumentProgress(
                                title = msg.title,
                                lastPage = msg.lastPage,
                                totalPages = target.totalPages,
                                bookmarks = msg.bookmarks,
                                updatedAtEpochMs = msg.updatedAtEpochMs
                            )
                        )
                        val updated = target.copy(
                            lastPage = merged.lastPage,
                            bookmarks = merged.bookmarks,
                            lastOpenedEpochMs = merged.updatedAtEpochMs
                        )
                        documents = documents.map { if (it.id == target.id) updated else it }
                        scope.launch { store.saveDocuments(documents) }
                    }
                }
                is BeamMessage.HighlightSync -> {
                    val target = documents.find { it.title.equals(msg.title, ignoreCase = true) }
                    if (target != null) {
                        val cleanText = msg.text.trim()
                        val cleanNote = msg.note.trim()
                        val formatted = if (cleanNote.isNotEmpty()) "\"$cleanText\" — $cleanNote" else "\"$cleanText\""
                        val alreadyExists = target.notes.any { it.page == msg.page && it.text == formatted }
                        if (cleanText.isNotEmpty() && !alreadyExists) {
                            val newNote = DesktopPageNote(
                                id = java.util.UUID.randomUUID().toString(),
                                page = msg.page.coerceIn(1, target.totalPages.coerceAtLeast(1)),
                                text = formatted
                            )
                            val updated = target.copy(notes = target.notes + newNote)
                            val nextDocs = documents.map { if (it.id == target.id) updated else it }
                            documents = nextDocs
                            scope.launch { store.upsertDocument(updated) }
                        }
                    }
                }
                is BeamMessage.SessionHello, is BeamMessage.FileOffer -> {}
                is BeamMessage.StrokeAdd, is BeamMessage.StrokeUndo, BeamMessage.ClearStrokes -> {}
            }
        }
    }

    LaunchedEffect(beamHost) {
        beamHost.incomingFiles.collect { received ->
            when (val res = store.importOrUpdatePdf(received.file, documents)) {
                is PdfImportResult.Success -> {
                    val syncedDoc = if (received.lastPage > 1) {
                        val updated = res.document.copy(lastPage = received.lastPage.coerceIn(1, res.document.totalPages.coerceAtLeast(1)))
                        val list = listOf(updated) + res.documents.filterNot { it.id == updated.id }
                        store.saveDocuments(list)
                        documents = list
                        updated
                    } else {
                        documents = res.documents
                        res.document
                    }
                    openDocumentInTab(syncedDoc)
                }
                is PdfImportResult.PasswordRequired -> passwordPromptFile = res.file
                PdfImportResult.Failed -> {}
            }
        }
    }

    fun exportBackup() {
        scope.launch {
            val target = withContext(Dispatchers.Swing) {
                val dialog = FileDialog(activeWindow, strings.exportBackup, FileDialog.SAVE).apply {
                    file = "otium-backup.json"
                    isVisible = true
                }
                if (dialog.directory != null && dialog.file != null) File(dialog.directory, dialog.file) else null
            }
            if (target != null) {
                val ok = withContext(Dispatchers.IO) { DesktopBackupManager.exportToFile(target, documents) }
                if (ok) backupNotice = strings.backupDone else snackbarHostState.showSnackbar(strings.backupFailed)
            }
        }
    }

    fun importBackup() {
        scope.launch {
            val target = withContext(Dispatchers.Swing) {
                val dialog = FileDialog(activeWindow, strings.importBackup, FileDialog.LOAD).apply {
                    file = "*.json"
                    setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
                    isVisible = true
                }
                if (dialog.directory != null && dialog.file != null) File(dialog.directory, dialog.file) else null
            }
            if (target != null) {
                val merged = withContext(Dispatchers.IO) { DesktopBackupManager.importFromFile(target, documents) }
                if (merged != null) {
                    documents = merged
                    store.saveDocuments(merged)
                    backupNotice = strings.backupDone
                } else {
                    snackbarHostState.showSnackbar(strings.backupFailed)
                }
            }
        }
    }

    fun saveSingleDoc(updated: DesktopDocument, fallbackList: List<DesktopDocument>) {
        scope.launch {
            if (!store.upsertDocument(updated)) {
                store.saveDocuments(fallbackList)
            }
        }
    }

    fun toggleBookmarkForDoc(docId: String, page: Int) {
        val doc = documents.find { it.id == docId } ?: return
        val updatedMarks = if (page in doc.bookmarks) doc.bookmarks - page else doc.bookmarks + page
        val updated = doc.copy(bookmarks = updatedMarks.sorted())
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        saveSingleDoc(updated, nextDocs)
    }

    fun addNoteForDoc(docId: String, page: Int, text: String) {
        val doc = documents.find { it.id == docId } ?: return
        val clean = text.trim()
        if (clean.isEmpty()) return
        val newNote = DesktopPageNote(id = java.util.UUID.randomUUID().toString(), page = page, text = clean)
        val updated = doc.copy(notes = doc.notes + newNote)
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        saveSingleDoc(updated, nextDocs)
    }

    fun addHighlightsForDoc(docId: String, newHighlights: List<DesktopHighlight>) {
        if (newHighlights.isEmpty()) return
        val doc = documents.find { it.id == docId } ?: return
        val updated = doc.copy(highlights = doc.highlights + newHighlights)
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        saveSingleDoc(updated, nextDocs)
        if (beamStatus.running) {
            newHighlights.forEach { hl ->
                if (hl.textSnippet.isNotBlank()) {
                    beamHost.broadcast(
                        BeamMessage.HighlightSync(
                            title = doc.title,
                            page = hl.page,
                            text = hl.textSnippet,
                            colorHex = hl.colorHex
                        )
                    )
                }
            }
        }
    }

    fun toggleBookmark(page: Int) {
        val doc = activeDoc ?: return
        toggleBookmarkForDoc(doc.id, page)
    }

    fun addNote(page: Int, text: String) {
        val doc = activeDoc ?: return
        addNoteForDoc(doc.id, page, text)
    }

    fun addHighlights(newHighlights: List<DesktopHighlight>) {
        val doc = activeDoc ?: return
        addHighlightsForDoc(doc.id, newHighlights)
    }

    fun deleteNote(noteId: String) {
        val doc = activeDoc ?: return
        val updated = doc.copy(notes = doc.notes.filterNot { n -> n.id == noteId })
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        saveSingleDoc(updated, nextDocs)
    }

    fun deleteHighlight(highlightId: String) {
        val doc = activeDoc ?: return
        val target = doc.highlights.find { it.id == highlightId }
        val remaining = if (target != null && target.textSnippet.isNotBlank()) {
            doc.highlights.filterNot { it.page == target.page && it.textSnippet == target.textSnippet }
        } else {
            doc.highlights.filterNot { it.id == highlightId }
        }
        val updated = doc.copy(highlights = remaining)
        val nextDocs = documents.map { if (it.id == doc.id) updated else it }
        documents = nextDocs
        saveSingleDoc(updated, nextDocs)
    }

    val appIcon = remember {
        runCatching {
            DesktopLibraryStore::class.java.classLoader.getResourceAsStream("icons/otium.png")?.use { stream ->
                BitmapPainter(ImageIO.read(stream).toComposeImageBitmap())
            }
        }.getOrNull()
    }

    Window(
        onCloseRequest = ::exitApplication,
        state = windowState,
        title = strings.appTitle,
        icon = appIcon,
        undecorated = true,
        onKeyEvent = { event ->
            com.otium.desktop.ui.DesktopKeyboardShortcuts.handleWindowKey(
                event = event,
                isReaderActive = activeTab == DesktopNavTab.READER && activeDoc != null,
                isFullscreen = isFullscreen,
                onPrint = {
                    activeDoc?.let { d ->
                        scope.launch {
                            if (!DesktopPrintHelper.printDocument(d.filePath, d.title)) {
                                snackbarHostState.showSnackbar(strings.printFailed)
                            }
                        }
                    }
                },
                onToggleCommandPalette = { showCommandPalette = !showCommandPalette },
                onOpenPdf = ::openPdfPicker,
                onToggleFullscreen = { isFullscreen = !isFullscreen },
                onExitFullscreen = { isFullscreen = false },
                onOpenJumpDialog = { showJumpDialog = true },
                onToggleSearch = { showSearchBar = !showSearchBar },
                onCloseTab = { activeDoc?.let(::closeDocumentTab) },
                onZoomIn = { savePrefs(prefs.copy(zoomFitMode = ZoomFitMode.CUSTOM, zoomScale = (prefs.zoomScale + 0.15f).coerceAtMost(2.5f))) },
                onZoomOut = { savePrefs(prefs.copy(zoomFitMode = ZoomFitMode.CUSTOM, zoomScale = (prefs.zoomScale - 0.15f).coerceAtLeast(0.5f))) }
            )
        }
    ) {
        LaunchedEffect(window) { activeWindow = window }
        DisposableEffect(window) {
            val dropTarget = object : DropTarget() {
                override fun dragEnter(dtde: DropTargetDragEvent) {
                    if (dtde.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                        dtde.acceptDrag(DnDConstants.ACTION_COPY)
                        isDraggingFile = true
                    } else {
                        dtde.rejectDrag()
                    }
                }
                override fun dragExit(dte: DropTargetEvent) { isDraggingFile = false }
                @Synchronized
                override fun drop(evt: DropTargetDropEvent) {
                    isDraggingFile = false
                    var success = false
                    try {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        @Suppress("UNCHECKED_CAST")
                        val dropped = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        val pdfs = dropped?.filter { it.name.endsWith(".pdf", ignoreCase = true) }.orEmpty()
                        pdfs.forEach { importFile(it) }
                        success = pdfs.isNotEmpty()
                    } catch (_: Exception) {
                        success = false
                    } finally {
                        runCatching { evt.dropComplete(success) }
                    }
                }
            }
            window.dropTarget = dropTarget
            onDispose { window.dropTarget = null }
        }

        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            OtiumTheme(themeMode = prefs.themeMode, fontFamily = DesktopTajawalFontFamily) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onKeyEvent { event ->
                            if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                            if (activeTab != DesktopNavTab.READER || activeDoc == null) return@onKeyEvent false
                            val isRtl = layoutDirection == LayoutDirection.Rtl
                            when (event.key) {
                                Key.PageDown -> { updatePage(activeDoc.lastPage + 1); true }
                                Key.PageUp -> { updatePage(activeDoc.lastPage - 1); true }
                                Key.DirectionRight -> { updatePage(activeDoc.lastPage + if (isRtl) -1 else 1); true }
                                Key.DirectionLeft -> { updatePage(activeDoc.lastPage + if (isRtl) 1 else -1); true }
                                Key.MoveHome -> { updatePage(1); true }
                                Key.MoveEnd -> { updatePage(activeDoc.totalPages); true }
                                else -> false
                            }
                        }
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!isFullscreen) {
                            DesktopTitleBar(
                                title = strings.appTitle,
                                appIcon = appIcon,
                                isMaximized = windowState.placement == WindowPlacement.Maximized,
                                openDocuments = openDocuments,
                                activeDocId = activeDocId,
                                inReaderTab = activeTab == DesktopNavTab.READER,
                                strings = strings,
                                onSelectDoc = ::openDocumentInTab,
                                onCloseDoc = ::closeDocumentTab,
                                onCloseOtherDocs = ::closeOtherTabs,
                                onCloseAllDocs = ::closeAllTabs,
                                onOpenNewPdf = ::openPdfPicker,
                                onOpenCommandPalette = { showCommandPalette = true },
                                onMinimize = { windowState.isMinimized = true },
                                onToggleMaximize = {
                                    windowState.placement = if (windowState.placement == WindowPlacement.Maximized) WindowPlacement.Floating else WindowPlacement.Maximized
                                },
                                onClose = ::exitApplication
                            )
                        }

                        DesktopAppShell(
                            activeTab = activeTab,
                            isFullscreen = isFullscreen,
                            hasActiveDoc = activeDoc != null,
                            railCollapsed = prefs.railCollapsed,
                            strings = strings,
                            onToggleRail = { savePrefs(prefs.copy(railCollapsed = !prefs.railCollapsed)) },
                            onTabSelected = { activeTab = it }
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                DesktopUpdateBanner(
                                    state = updateState,
                                    strings = strings,
                                    onDownload = { info -> scope.launch { updateManager.downloadUpdate(info).collect { updateState = it } } },
                                    onInstallAndRestart = { file -> updateManager.installAndRestart(file) },
                                    onDismiss = { updateState = DesktopUpdateState.Idle }
                                )

                                when (activeTab) {
                                    DesktopNavTab.LIBRARY -> DesktopLibraryScreen(
                                        documents = documents,
                                        viewMode = prefs.libraryViewMode,
                                        sortMode = prefs.librarySortMode,
                                        strings = strings,
                                        onViewModeChange = { savePrefs(prefs.copy(libraryViewMode = it)) },
                                        onSortModeChange = { savePrefs(prefs.copy(librarySortMode = it)) },
                                        onOpenDocument = ::openDocumentInTab,
                                        onOpenPdfPicker = ::openPdfPicker,
                                        onRenameDocument = { doc, newTitle ->
                                            val nextDocs = documents.map { if (it.id == doc.id) it.copy(title = newTitle) else it }
                                            documents = nextDocs
                                            saveDocsNow(nextDocs)
                                        },
                                        onDeleteDocument = { doc ->
                                            ftsIndexer.cancel(doc.id)
                                            val nextDocs = documents.filterNot { it.id == doc.id }
                                            documents = nextDocs
                                            closeDocumentTab(doc)
                                            scope.launch {
                                                if (!store.deleteDocument(doc.id)) {
                                                    store.saveDocuments(nextDocs)
                                                }
                                            }
                                        },
                                        onSearchLibraryFts = { q -> store.searchLibraryFts(q) },
                                        onOpenDocumentAtPage = { doc, page ->
                                            val clamped = page.coerceIn(1, doc.totalPages.coerceAtLeast(1))
                                            val updated = doc.copy(lastPage = clamped, lastOpenedEpochMs = System.currentTimeMillis())
                                            documents = listOf(updated) + documents.filterNot { it.id == doc.id }
                                            scope.launch { store.updateLastPage(updated.id, updated.lastPage, updated.lastOpenedEpochMs) }
                                            openDocumentInTab(updated)
                                        },
                                        onRelinkDocument = { doc ->
                                            scope.launch(Dispatchers.IO) {
                                                val dialog = FileDialog(activeWindow, strings.relinkFileLabel, FileDialog.LOAD).apply {
                                                    file = "*.pdf"
                                                    setFilenameFilter { _, name -> name.endsWith(".pdf", ignoreCase = true) }
                                                    isVisible = true
                                                }
                                                val dir = dialog.directory
                                                val chosen = dialog.file
                                                if (dir != null && chosen != null) {
                                                    val targetFile = File(dir, chosen)
                                                    when (val st = DesktopPdfRenderer.probeDocument(targetFile.canonicalPath)) {
                                                        is PdfOpenStatus.Ready -> {
                                                            val nextDocs = documents.map {
                                                                if (it.id == doc.id) it.copy(filePath = targetFile.canonicalPath, totalPages = st.pageCount.coerceAtLeast(1)) else it
                                                            }
                                                            documents = nextDocs
                                                            saveDocsNow(nextDocs)
                                                        }
                                                        else -> snackbarHostState.showSnackbar(strings.importFailed)
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )

                                    DesktopNavTab.READER -> DesktopReaderScreen(
                                        document = activeDoc,
                                        openDocuments = openDocuments,
                                        pageColorMode = prefs.pageColorMode,
                                        zoomScale = prefs.zoomScale,
                                        zoomFitMode = prefs.zoomFitMode,
                                        inspectorWidthDp = prefs.inspectorWidthDp,
                                        isFocusMode = isFullscreen,
                                        viewLayout = prefs.viewLayout,
                                        beamRunning = beamStatus.running,
                                        laserPoint = laserPoint,
                                        showJumpDialog = showJumpDialog,
                                        showSearchBar = showSearchBar,
                                        strings = strings,
                                        onBackToLibrary = { activeTab = DesktopNavTab.LIBRARY },
                                        onOpenNewPdf = ::openPdfPicker,
                                        onPageChange = ::updatePage,
                                        onToggleBookmark = ::toggleBookmark,
                                        onAddNote = ::addNote,
                                        onAddHighlights = ::addHighlights,
                                        onDeleteNote = ::deleteNote,
                                        onDeleteHighlight = ::deleteHighlight,
                                        onPrintDocument = {
                                            activeDoc?.let { d ->
                                                scope.launch {
                                                    if (!DesktopPrintHelper.printDocument(d.filePath, d.title)) {
                                                        snackbarHostState.showSnackbar(strings.printFailed)
                                                    }
                                                }
                                            }
                                        },
                                        onSelectViewLayout = { savePrefs(prefs.copy(viewLayout = it)) },
                                        onSelectPageColor = { savePrefs(prefs.copy(pageColorMode = it)) },
                                        onOpenBeamDialog = { if (!beamStatus.running) beamHost.start(); showBeamDialog = true },
                                        onZoomChange = { savePrefs(prefs.copy(zoomFitMode = ZoomFitMode.CUSTOM, zoomScale = it)) },
                                        onFitModeChange = { savePrefs(prefs.copy(zoomFitMode = it)) },
                                        onInspectorWidthChange = { savePrefs(prefs.copy(inspectorWidthDp = it)) },
                                        onToggleFocusMode = { isFullscreen = !isFullscreen },
                                        onShowJumpDialog = { showJumpDialog = it },
                                        onShowSearchBar = { showSearchBar = it },
                                        onSecondaryPageChange = ::updateDocumentPage,
                                        onSecondaryToggleBookmark = ::toggleBookmarkForDoc,
                                        onSecondaryAddNote = ::addNoteForDoc,
                                        onSecondaryAddHighlights = ::addHighlightsForDoc,
                                        autoCropMargins = prefs.autoCropMargins,
                                        onToggleAutoCrop = { savePrefs(prefs.copy(autoCropMargins = !prefs.autoCropMargins)) },
                                        modifier = Modifier.weight(1f)
                                    )

                                    DesktopNavTab.SETTINGS -> DesktopSettingsScreen(
                                        themeMode = prefs.themeMode,
                                        languageMode = prefs.languageMode,
                                        currentVersion = updateManager.currentVersion,
                                        updateState = updateState,
                                        strings = strings,
                                        onThemeSelected = { savePrefs(prefs.copy(themeMode = it)) },
                                        onLanguageSelected = { savePrefs(prefs.copy(languageMode = it)) },
                                        onCheckUpdates = { scope.launch { updateManager.checkForUpdates(silentOnNetworkError = false).collect { updateState = it } } },
                                        onExportBackup = ::exportBackup,
                                        onImportBackup = ::importBackup,
                                        backupNotice = backupNotice,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }

                    DropTargetOverlay(visible = isDraggingFile, strings = strings)
                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp)
                    )
                }

                if (showCommandPalette) {
                    CommandPaletteDialog(
                        documents = documents,
                        strings = strings,
                        onOpenDocument = ::openDocumentInTab,
                        onOpenPdfPicker = ::openPdfPicker,
                        onGoLibrary = { activeTab = DesktopNavTab.LIBRARY },
                        onGoSettings = { activeTab = DesktopNavTab.SETTINGS },
                        onToggleTheme = {
                            val nextTheme = when (prefs.themeMode) {
                                OtiumThemeMode.LIGHT -> OtiumThemeMode.CREAM
                                OtiumThemeMode.CREAM -> OtiumThemeMode.AMOLED
                                OtiumThemeMode.AMOLED -> OtiumThemeMode.LIGHT
                            }
                            savePrefs(prefs.copy(themeMode = nextTheme))
                        },
                        onToggleLanguage = {
                            val nextLang = if (prefs.languageMode == OtiumLanguageMode.ARABIC) OtiumLanguageMode.ENGLISH else OtiumLanguageMode.ARABIC
                            savePrefs(prefs.copy(languageMode = nextLang))
                        },
                        onToggleFullscreen = { isFullscreen = !isFullscreen },
                        onDismiss = { showCommandPalette = false }
                    )
                }

                if (showBeamDialog) {
                    BeamPairingDialog(
                        status = beamStatus,
                        strings = strings,
                        onStopBeam = { beamHost.stop(); laserPoint = null },
                        onDismiss = { showBeamDialog = false }
                    )
                }

                passwordPromptFile?.let { targetFile ->
                    PdfPasswordDialog(
                        fileName = targetFile.name,
                        isRetry = passwordRetry,
                        strings = strings,
                        onDismiss = { passwordPromptFile = null; passwordRetry = false },
                        onUnlock = { pwd -> importFile(targetFile, pwd) }
                    )
                }
            }
        }
    }
}
