package com.otium.desktop

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
import javax.imageio.ImageIO
import com.otium.desktop.beam.BeamPairingDialog
import com.otium.desktop.beam.DesktopBeamHost
import com.otium.desktop.i18n.stringsFor
import com.otium.desktop.library.DesktopLibraryScreen
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopNavTab
import com.otium.desktop.model.DesktopPageNote
import com.otium.desktop.model.DesktopPreferences
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.reader.DesktopReaderScreen
import com.otium.desktop.settings.DesktopSettingsScreen
import com.otium.desktop.store.DesktopBackupManager
import com.otium.desktop.store.DesktopLibraryStore
import com.otium.desktop.ui.DesktopAppShell
import com.otium.desktop.ui.DesktopTitleBar
import com.otium.desktop.update.DesktopUpdateBanner
import com.otium.desktop.update.DesktopUpdateManager
import com.otium.desktop.update.DesktopUpdateState
import com.otium.shared.protocol.BeamMessage
import com.otium.shared.protocol.BeamPoint
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumTheme
import kotlinx.coroutines.launch
import java.awt.FileDialog
import java.awt.Frame
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetDropEvent
import java.io.File

private val DesktopTajawalFontFamily = FontFamily(
    Font("font/tajawal_regular.ttf", FontWeight.Normal),
    Font("font/tajawal_medium.ttf", FontWeight.Medium),
    Font("font/tajawal_bold.ttf", FontWeight.SemiBold),
    Font("font/tajawal_bold.ttf", FontWeight.Bold)
)

fun main(args: Array<String>) = application {
    val store = remember { DesktopLibraryStore() }
    val updateManager = remember { DesktopUpdateManager() }
    val scope = rememberCoroutineScope()
    val beamHost = remember { DesktopBeamHost(scope) }

    var documents by remember { mutableStateOf<List<DesktopDocument>>(emptyList()) }
    var prefs by remember { mutableStateOf(DesktopPreferences()) }
    var activeTab by remember { mutableStateOf(DesktopNavTab.LIBRARY) }
    var openDocIds by remember { mutableStateOf<List<String>>(emptyList()) }
    var activeDocId by remember { mutableStateOf<String?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }
    var showJumpDialog by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showBeamDialog by remember { mutableStateOf(false) }
    var backupNotice by remember { mutableStateOf<String?>(null) }
    var laserPoint by remember { mutableStateOf<BeamPoint?>(null) }
    var updateState by remember { mutableStateOf<DesktopUpdateState>(DesktopUpdateState.Idle) }
    val beamStatus by beamHost.status.collectAsState()

    LaunchedEffect(Unit) {
        prefs = store.loadPreferences()
        var loadedDocs = store.loadDocuments()
        val argFile = args.firstOrNull()?.let { File(it) }
        if (argFile != null && argFile.exists() && argFile.name.endsWith(".pdf", ignoreCase = true)) {
            val imported = store.importOrUpdatePdf(argFile, loadedDocs)
            if (imported != null) {
                loadedDocs = imported.second
                openDocIds = listOf(imported.first.id)
                activeDocId = imported.first.id
                activeTab = DesktopNavTab.READER
            }
        }
        documents = loadedDocs
        updateManager.checkForUpdates(silentOnNetworkError = true).collect { state ->
            if (state !is DesktopUpdateState.UpToDate) {
                updateState = state
            }
        }
    }

    val openDocuments = remember(documents, openDocIds) {
        openDocIds.mapNotNull { id -> documents.find { it.id == id } }
    }
    val activeDoc = remember(documents, activeDocId) {
        documents.find { it.id == activeDocId }
    }
    val strings = remember(prefs.languageMode) { stringsFor(prefs.languageMode) }
    val layoutDirection = if (prefs.languageMode == OtiumLanguageMode.ARABIC) LayoutDirection.Rtl else LayoutDirection.Ltr

    fun openDocumentInTab(doc: DesktopDocument) {
        if (doc.id !in openDocIds) openDocIds = openDocIds + doc.id
        activeDocId = doc.id
        activeTab = DesktopNavTab.READER
    }

    fun closeDocumentTab(doc: DesktopDocument) {
        val remaining = openDocIds - doc.id
        openDocIds = remaining
        if (activeDocId == doc.id) {
            activeDocId = remaining.lastOrNull()
            if (activeDocId == null) activeTab = DesktopNavTab.LIBRARY
        }
    }

    fun importFile(file: File) {
        scope.launch {
            val result = store.importOrUpdatePdf(file, documents)
            if (result != null) {
                documents = result.second
                openDocumentInTab(result.first)
            }
        }
    }

    fun openPdfPicker() {
        val dialog = FileDialog(null as Frame?, strings.openPdf, FileDialog.LOAD).apply {
            setFilenameFilter { _, name -> name.endsWith(".pdf", ignoreCase = true) }
            isVisible = true
        }
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) {
            importFile(File(dir, file))
        }
    }

    fun updatePage(newPage: Int) {
        val doc = activeDoc ?: return
        val clamped = newPage.coerceIn(1, doc.totalPages.coerceAtLeast(1))
        val updated = doc.copy(lastPage = clamped, lastOpenedEpochMs = System.currentTimeMillis())
        documents = listOf(updated) + documents.filterNot { it.id == doc.id }
        if (beamStatus.running) {
            beamHost.broadcast(BeamMessage.PageSync(clamped))
        }
        scope.launch { store.saveDocuments(documents) }
    }

    LaunchedEffect(beamHost) {
        beamHost.incoming.collect { msg ->
            when (msg) {
                is BeamMessage.PageSync -> updatePage(msg.page)
                is BeamMessage.LaserMove -> laserPoint = if (msg.active) BeamPoint(msg.x, msg.y) else null
                else -> {}
            }
        }
    }

    fun exportBackup() {
        val dialog = FileDialog(null as Frame?, strings.exportBackup, FileDialog.SAVE).apply {
            file = "otium-backup.json"
            isVisible = true
        }
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) {
            scope.launch {
                val ok = DesktopBackupManager.exportToFile(File(dir, file), documents)
                if (ok) backupNotice = strings.backupDone
            }
        }
    }

    fun importBackup() {
        val dialog = FileDialog(null as Frame?, strings.importBackup, FileDialog.LOAD).apply {
            setFilenameFilter { _, name -> name.endsWith(".json", ignoreCase = true) }
            isVisible = true
        }
        val dir = dialog.directory
        val file = dialog.file
        if (dir != null && file != null) {
            scope.launch {
                val merged = DesktopBackupManager.importFromFile(File(dir, file), documents)
                if (merged != null) {
                    documents = merged
                    store.saveDocuments(merged)
                    backupNotice = strings.backupDone
                }
            }
        }
    }

    fun toggleBookmark(page: Int) {
        val doc = activeDoc ?: return
        val updatedMarks = if (page in doc.bookmarks) doc.bookmarks - page else doc.bookmarks + page
        val updated = doc.copy(bookmarks = updatedMarks.sorted())
        documents = documents.map { if (it.id == doc.id) updated else it }
        scope.launch { store.saveDocuments(documents) }
    }

    fun addNote(page: Int, text: String) {
        val doc = activeDoc ?: return
        val note = DesktopPageNote(id = java.util.UUID.randomUUID().toString(), page = page, text = text)
        val updated = doc.copy(notes = doc.notes + note)
        documents = documents.map { if (it.id == doc.id) updated else it }
        scope.launch { store.saveDocuments(documents) }
    }

    fun deleteNote(noteId: String) {
        val doc = activeDoc ?: return
        val updated = doc.copy(notes = doc.notes.filterNot { it.id == noteId })
        documents = documents.map { if (it.id == doc.id) updated else it }
        scope.launch { store.saveDocuments(documents) }
    }

    val windowState = rememberWindowState(
        size = DpSize(1240.dp, 820.dp),
        placement = if (isFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
    )

    LaunchedEffect(isFullscreen) {
        windowState.placement = if (isFullscreen) WindowPlacement.Fullscreen else WindowPlacement.Floating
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
            if (event.type != KeyEventType.KeyDown) return@Window false
            when {
                event.isCtrlPressed && event.key == Key.O -> {
                    openPdfPicker(); true
                }
                event.key == Key.F11 -> {
                    isFullscreen = !isFullscreen; true
                }
                event.key == Key.Escape && isFullscreen -> {
                    isFullscreen = false; true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && event.isCtrlPressed && event.key == Key.G -> {
                    showJumpDialog = true; true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && event.isCtrlPressed && event.key == Key.F -> {
                    showSearchBar = !showSearchBar; true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && event.isCtrlPressed && event.key == Key.W -> {
                    closeDocumentTab(activeDoc); true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && (event.key == Key.DirectionRight || event.key == Key.PageDown) -> {
                    updatePage(activeDoc.lastPage + 1); true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && (event.key == Key.DirectionLeft || event.key == Key.PageUp) -> {
                    updatePage(activeDoc.lastPage - 1); true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && event.key == Key.MoveHome -> {
                    updatePage(1); true
                }
                activeTab == DesktopNavTab.READER && activeDoc != null && event.key == Key.MoveEnd -> {
                    updatePage(activeDoc.totalPages); true
                }
                activeTab == DesktopNavTab.READER && event.isCtrlPressed && (event.key == Key.Equals || event.key == Key.NumPadAdd) -> {
                    val next = prefs.copy(zoomScale = (prefs.zoomScale + 0.15f).coerceAtMost(2.5f))
                    prefs = next
                    scope.launch { store.savePreferences(next) }
                    true
                }
                activeTab == DesktopNavTab.READER && event.isCtrlPressed && (event.key == Key.Minus || event.key == Key.NumPadSubtract) -> {
                    val next = prefs.copy(zoomScale = (prefs.zoomScale - 0.15f).coerceAtLeast(0.6f))
                    prefs = next
                    scope.launch { store.savePreferences(next) }
                    true
                }
                else -> false
            }
        }
    ) {
        // Enable native OS drag & drop for PDF files
        DisposableEffect(window) {
            val dropTarget = object : DropTarget() {
                @Synchronized
                override fun drop(evt: DropTargetDropEvent) {
                    runCatching {
                        evt.acceptDrop(DnDConstants.ACTION_COPY)
                        @Suppress("UNCHECKED_CAST")
                        val dropped = evt.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<File>
                        dropped?.firstOrNull { it.name.endsWith(".pdf", ignoreCase = true) }?.let { importFile(it) }
                    }
                }
            }
            window.dropTarget = dropTarget
            onDispose { window.dropTarget = null }
        }

        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            OtiumTheme(
                themeMode = prefs.themeMode,
                fontFamily = DesktopTajawalFontFamily
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    if (!isFullscreen) {
                        DesktopTitleBar(
                            title = strings.appTitle,
                            subtitle = if (activeTab == DesktopNavTab.READER) activeDoc?.title else null,
                            appIcon = appIcon,
                            isMaximized = windowState.placement == WindowPlacement.Maximized,
                            onMinimize = { windowState.isMinimized = true },
                            onToggleMaximize = {
                                windowState.placement = if (windowState.placement == WindowPlacement.Maximized) {
                                    WindowPlacement.Floating
                                } else {
                                    WindowPlacement.Maximized
                                }
                            },
                            onClose = ::exitApplication
                        )
                    }

                    DesktopAppShell(
                        activeTab = activeTab,
                        isFullscreen = isFullscreen,
                        hasActiveDoc = activeDoc != null,
                        appIcon = appIcon,
                        strings = strings,
                        onTabSelected = { activeTab = it }
                    ) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            DesktopUpdateBanner(
                                state = updateState,
                                strings = strings,
                                onDownload = { info ->
                                    scope.launch {
                                        updateManager.downloadUpdate(info).collect { updateState = it }
                                    }
                                },
                                onInstallAndRestart = { file ->
                                    updateManager.installAndRestart(file)
                                },
                                onDismiss = { updateState = DesktopUpdateState.Idle }
                            )

                            when (activeTab) {
                                DesktopNavTab.LIBRARY -> DesktopLibraryScreen(
                                    documents = documents,
                                    strings = strings,
                                    onOpenDocument = ::openDocumentInTab,
                                    onOpenPdfPicker = ::openPdfPicker,
                                    onRenameDocument = { doc, newTitle ->
                                        documents = documents.map { if (it.id == doc.id) it.copy(title = newTitle) else it }
                                        scope.launch { store.saveDocuments(documents) }
                                    },
                                    onDeleteDocument = { doc ->
                                        documents = documents.filterNot { it.id == doc.id }
                                        closeDocumentTab(doc)
                                        scope.launch { store.saveDocuments(documents) }
                                    },
                                    modifier = Modifier.weight(1f)
                                )

                                DesktopNavTab.READER -> DesktopReaderScreen(
                                    document = activeDoc,
                                    openDocuments = openDocuments,
                                    pageColorMode = prefs.pageColorMode,
                                    zoomScale = prefs.zoomScale,
                                    isFullscreen = isFullscreen,
                                    viewLayout = prefs.viewLayout,
                                    beamRunning = beamStatus.running,
                                    laserPoint = laserPoint,
                                    showJumpDialog = showJumpDialog,
                                    showSearchBar = showSearchBar,
                                    strings = strings,
                                    onBackToLibrary = { activeTab = DesktopNavTab.LIBRARY },
                                    onSelectTab = ::openDocumentInTab,
                                    onCloseTab = ::closeDocumentTab,
                                    onOpenNewPdf = ::openPdfPicker,
                                    onPageChange = ::updatePage,
                                    onToggleBookmark = ::toggleBookmark,
                                    onAddNote = ::addNote,
                                    onDeleteNote = ::deleteNote,
                                    onCycleViewLayout = {
                                        val nextLayout = when (prefs.viewLayout) {
                                            DesktopViewLayout.CONTINUOUS -> DesktopViewLayout.SINGLE
                                            DesktopViewLayout.SINGLE -> DesktopViewLayout.SPREAD
                                            DesktopViewLayout.SPREAD -> DesktopViewLayout.CONTINUOUS
                                        }
                                        val next = prefs.copy(viewLayout = nextLayout)
                                        prefs = next
                                        scope.launch { store.savePreferences(next) }
                                    },
                                    onOpenBeamDialog = {
                                        if (!beamStatus.running) beamHost.start()
                                        showBeamDialog = true
                                    },
                                    onCyclePageColor = {
                                        val nextMode = when (prefs.pageColorMode) {
                                            PageColorMode.NORMAL -> PageColorMode.CREAM
                                            PageColorMode.CREAM -> PageColorMode.DARK
                                            PageColorMode.DARK -> PageColorMode.NORMAL
                                        }
                                        val next = prefs.copy(pageColorMode = nextMode)
                                        prefs = next
                                        scope.launch { store.savePreferences(next) }
                                    },
                                    onZoomChange = { newZoom ->
                                        val next = prefs.copy(zoomScale = newZoom)
                                        prefs = next
                                        scope.launch { store.savePreferences(next) }
                                    },
                                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                                    onShowJumpDialog = { showJumpDialog = it },
                                    onShowSearchBar = { showSearchBar = it },
                                    modifier = Modifier.weight(1f)
                                )

                                DesktopNavTab.SETTINGS -> DesktopSettingsScreen(
                                    themeMode = prefs.themeMode,
                                    languageMode = prefs.languageMode,
                                    currentVersion = updateManager.currentVersion,
                                    updateState = updateState,
                                    strings = strings,
                                    onThemeSelected = { mode ->
                                        val next = prefs.copy(themeMode = mode)
                                        prefs = next
                                        scope.launch { store.savePreferences(next) }
                                    },
                                    onLanguageSelected = { lang ->
                                        val next = prefs.copy(languageMode = lang)
                                        prefs = next
                                        scope.launch { store.savePreferences(next) }
                                    },
                                    onCheckUpdates = {
                                        scope.launch {
                                            updateManager.checkForUpdates(silentOnNetworkError = false).collect { updateState = it }
                                        }
                                    },
                                    onExportBackup = ::exportBackup,
                                    onImportBackup = ::importBackup,
                                    backupNotice = backupNotice,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showBeamDialog) {
            OtiumTheme(themeMode = prefs.themeMode, fontFamily = DesktopTajawalFontFamily) {
                BeamPairingDialog(
                    status = beamStatus,
                    strings = strings,
                    onStopBeam = {
                        beamHost.stop()
                        laserPoint = null
                    },
                    onDismiss = { showBeamDialog = false }
                )
            }
        }
    }
}
