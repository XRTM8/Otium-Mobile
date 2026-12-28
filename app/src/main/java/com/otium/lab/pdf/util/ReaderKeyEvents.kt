package com.otium.lab.pdf.util

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

object ReaderKeyEvents {
    var onNextPage: (() -> Unit)? = null
    var onPrevPage: (() -> Unit)? = null
}

@Composable
fun BindReaderVolumeKeys(
    enabled: Boolean,
    currentPage: Int,
    pageCount: Int,
    onNext: () -> Unit,
    onPrev: () -> Unit
) {
    DisposableEffect(enabled, currentPage, pageCount) {
        val nextCb: () -> Unit = { if (currentPage < pageCount) onNext() }
        val prevCb: () -> Unit = { if (currentPage > 1) onPrev() }
        if (enabled) {
            ReaderKeyEvents.onNextPage = nextCb
            ReaderKeyEvents.onPrevPage = prevCb
        }
        onDispose {
            if (ReaderKeyEvents.onNextPage === nextCb) ReaderKeyEvents.onNextPage = null
            if (ReaderKeyEvents.onPrevPage === prevCb) ReaderKeyEvents.onPrevPage = null
        }
    }
}
