package com.otium.lab.library

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class StoredDocument(
    val uriString: String,
    val title: String,
    val isScanned: Boolean,
    val timestamp: Long,
    val lastPage: Int = 1,
    val totalPages: Int = 0,
    val scrollOffset: Int = 0,
    val folder: String = "",
    val highlightCount: Int = 0,
    val readingLayout: String = "",
    val colorMode: String = "",
    val cropMargins: Boolean = false,
    val fileHash: String = "",
    val contrastLevel: Float = 1.0f,
    val lockHorizontalPan: Boolean = false,
    val isFavorite: Boolean = false,
    val horizontalRtl: Boolean? = null,
    val twoPageSpread: Boolean = false
) {
    val uri: Uri get() = Uri.parse(uriString)
}
