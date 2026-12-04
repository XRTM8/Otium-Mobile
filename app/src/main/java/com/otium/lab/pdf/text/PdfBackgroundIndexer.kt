package com.otium.lab.pdf.text

import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield

/**
 * Incrementally indexes uncached PDF pages in a low-priority background coroutine
 * radiating outward from the user's current reading page, so searches on large (+100MB)
 * documents hit SQLite cache immediately without UI stutter.
 */
object PdfBackgroundIndexer {

    fun buildSpiralOrder(startPageIndex: Int, pageCount: Int): List<Int> {
        if (pageCount <= 0) return emptyList()
        val center = startPageIndex.coerceIn(0, pageCount - 1)
        val order = ArrayList<Int>(pageCount)
        order.add(center)
        var offset = 1
        while (order.size < pageCount) {
            val forward = center + offset
            if (forward < pageCount) order.add(forward)
            val backward = center - offset
            if (backward >= 0) order.add(backward)
            offset++
        }
        return order
    }

    fun startIndexing(
        scope: CoroutineScope,
        extractor: PdfTextExtractor,
        uri: Uri,
        startPageIndex: Int,
        pageCount: Int,
        maxPagesToPreindex: Int = 250,
        isBusyProvider: () -> Boolean = { false }
    ): Job {
        return scope.launch(Dispatchers.IO) {
            try {
                delay(1500)
                if (!isActive || pageCount <= 0) return@launch
                val alreadyCached = runCatching { extractor.getBulkCachedTexts(uri).keys }.getOrDefault(emptySet())
                val order = buildSpiralOrder(startPageIndex, pageCount)
                var processed = 0
                for (pageIdx in order) {
                    if (!isActive || processed >= maxPagesToPreindex) break
                    while (isActive && isBusyProvider()) {
                        delay(220)
                    }
                    if (!isActive) break
                    if (pageIdx in alreadyCached) continue
                    extractor.extractPageText(uri, pageIdx)
                    processed++
                    yield()
                    delay(45)
                }
            } catch (_: CancellationException) {
                // Normal cancellation when reader closes or document changes
            } catch (_: Exception) {
                // Non-fatal background optimization
            }
        }
    }
}
