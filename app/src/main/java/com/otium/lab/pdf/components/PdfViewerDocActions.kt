package com.otium.lab.pdf.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import com.otium.lab.R
import com.otium.lab.library.util.DocumentExporter
import com.otium.lab.pdf.model.PdfViewerState
import com.otium.lab.pdf.model.ReadingLayout
import com.otium.lab.pdf.util.DocumentPrintHelper
import com.otium.lab.pdf.util.PdfTtsController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal fun saveCurrentDocToLibrary(
    context: Context,
    state: PdfViewerState,
    scope: CoroutineScope,
    title: String,
    onMarkSavedToLibrary: (Uri, String) -> Unit
) {
    scope.launch {
        val (finalUri, resolvedTitle) = withContext(Dispatchers.IO) {
            state.documentStore.importExternalAndSave(state.activeUri, title)
        }
        state.activeUri = finalUri
        state.isSavedToLibrary = true
        onMarkSavedToLibrary(finalUri, resolvedTitle)
        Toast.makeText(context, context.getString(R.string.saved_to_library_toast), Toast.LENGTH_SHORT).show()
    }
}

internal fun exportCurrentDocToDownloads(
    context: Context,
    state: PdfViewerState,
    scope: CoroutineScope,
    title: String
) {
    scope.launch {
        val ok = withContext(Dispatchers.IO) { DocumentExporter.exportToDownloads(context, state.effectiveUri, title) }
        Toast.makeText(context, context.getString(if (ok) R.string.export_success else R.string.export_failed), Toast.LENGTH_SHORT).show()
    }
}

internal fun printCurrentDoc(context: Context, state: PdfViewerState, title: String) {
    if (!DocumentPrintHelper.printPdf(context, state.effectiveUri, title, state.activeUri)) {
        Toast.makeText(context, context.getString(R.string.print_failed), Toast.LENGTH_SHORT).show()
    }
}

internal fun copySelectedPdfText(context: Context, state: PdfViewerState) {
    val text = state.selectedHighlight?.text ?: state.selectedSpans.joinToString(" ") { it.text }
    (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText("Otium PDF", text))
    Toast.makeText(context, context.getString(R.string.copied_to_clipboard), Toast.LENGTH_SHORT).show()
    state.clearSelection()
    state.isSelectionModeActive = false
}

internal fun togglePdfTtsReading(
    context: Context,
    state: PdfViewerState,
    scope: CoroutineScope,
    currentPage: Int,
    ttsController: PdfTtsController
) {
    if (ttsController.isActive) {
        ttsController.stop()
    } else {
        scope.launch {
            val pageText = state.textExtractor.extractPageText(state.effectiveUri, currentPage - 1)
            if (pageText.isBlank()) {
                Toast.makeText(context, context.getString(R.string.tts_no_text), Toast.LENGTH_SHORT).show()
            } else {
                ttsController.speak(pageText)
            }
        }
    }
}

internal fun updateDocPrefAsync(state: PdfViewerState, scope: CoroutineScope, block: suspend () -> Unit) {
    if (state.isSavedToLibrary) scope.launch(Dispatchers.IO) { block() }
}

internal fun selectReadingLayoutAndPersist(
    state: PdfViewerState,
    scope: CoroutineScope,
    newLayout: ReadingLayout,
    currentPage: Int,
    onPendingLayoutRestore: (Int) -> Unit
) {
    if (state.readingLayout != newLayout) {
        onPendingLayoutRestore(currentPage)
        state.readingLayout = newLayout
        state.targetScale = 1f
        state.offsetX = 0f
        state.offsetY = 0f
        updateDocPrefAsync(state, scope) {
            state.documentStore.updateDocumentPreferences(state.activeUri, readingLayout = newLayout.name)
        }
    }
}
