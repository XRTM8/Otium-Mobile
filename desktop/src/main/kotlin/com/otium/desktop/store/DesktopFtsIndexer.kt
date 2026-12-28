package com.otium.desktop.store

import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.pdf.DesktopPdfRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.coroutineContext

/**
 * Background cancellable FTS5 indexer for Otium Desktop.
 * Extracts text page-by-page using DesktopPdfRenderer.extractPagesTextFlow and indexes
 * normalized Arabic/Latin text into SQLite without blocking the reader UI.
 */
class DesktopFtsIndexer(
    private val store: DesktopLibraryStore,
    private val scope: CoroutineScope
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()

    fun enqueueIfNeeded(document: DesktopDocument) {
        val file = File(document.filePath)
        if (!file.exists()) return
        if (activeJobs.containsKey(document.id)) return

        val job = scope.launch(Dispatchers.IO, start = CoroutineStart.LAZY) {
            val self = coroutineContext[Job]
            try {
                if (store.hasIndexedPages(document.id)) return@launch
                DesktopPdfRenderer.extractPagesTextFlow(document.filePath).collect { (pageNumber, text) ->
                    if (text.isNotBlank()) {
                        store.indexDocumentPageText(document.id, pageNumber, text)
                    }
                    yield()
                }
            } finally {
                if (self != null) {
                    activeJobs.remove(document.id, self)
                }
            }
        }
        if (activeJobs.putIfAbsent(document.id, job) == null) {
            job.start()
        } else {
            job.cancel()
        }
    }

    fun cancel(docId: String) {
        activeJobs.remove(docId)?.cancel()
    }

    fun cancelAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }
}
