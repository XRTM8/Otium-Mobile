package com.otium.desktop.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.PageColorMode
import com.otium.desktop.reader.components.PdfJumpDialog
import com.otium.desktop.reader.components.PdfPageCanvas
import com.otium.desktop.reader.components.PdfSearchBar
import com.otium.desktop.reader.components.PdfThumbnailsSidebar
import com.otium.desktop.reader.components.ReaderBottomBar
import com.otium.desktop.reader.components.ReaderTopBar

@Composable
fun DesktopReaderScreen(
    document: DesktopDocument?,
    pageColorMode: PageColorMode,
    zoomScale: Float,
    isFullscreen: Boolean,
    showJumpDialog: Boolean,
    showSearchBar: Boolean,
    strings: DesktopStrings,
    onBackToLibrary: () -> Unit,
    onPageChange: (Int) -> Unit,
    onCyclePageColor: () -> Unit,
    onZoomChange: (Float) -> Unit,
    onToggleFullscreen: () -> Unit,
    onShowJumpDialog: (Boolean) -> Unit,
    onShowSearchBar: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    if (document == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    Icons.Rounded.AutoStories,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                )
                Text(strings.noDocOpen, style = MaterialTheme.typography.titleLarge)
                Text(
                    strings.selectDocFromLibrary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onBackToLibrary) {
                    Text(strings.navLibrary)
                }
            }
        }
        return
    }

    var showThumbnails by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        ReaderTopBar(
            document = document,
            currentPage = document.lastPage,
            pageColorMode = pageColorMode,
            zoomScale = zoomScale,
            isFullscreen = isFullscreen,
            showThumbnails = showThumbnails,
            showSearchBar = showSearchBar,
            strings = strings,
            onBack = onBackToLibrary,
            onToggleThumbnails = { showThumbnails = !showThumbnails },
            onToggleSearch = { onShowSearchBar(!showSearchBar) },
            onOpenJumpDialog = { onShowJumpDialog(true) },
            onCyclePageColor = onCyclePageColor,
            onZoomIn = { onZoomChange((zoomScale + 0.15f).coerceAtMost(2.5f)) },
            onZoomOut = { onZoomChange((zoomScale - 0.15f).coerceAtLeast(0.6f)) },
            onResetZoom = { onZoomChange(1.0f) },
            onToggleFullscreen = onToggleFullscreen
        )

        AnimatedVisibility(visible = showSearchBar) {
            PdfSearchBar(
                filePath = document.filePath,
                strings = strings,
                onJumpToPage = onPageChange,
                onClose = { onShowSearchBar(false) }
            )
        }

        Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            AnimatedVisibility(visible = showThumbnails) {
                PdfThumbnailsSidebar(
                    filePath = document.filePath,
                    totalPages = document.totalPages,
                    currentPage = document.lastPage,
                    onSelectPage = onPageChange
                )
            }

            PdfPageCanvas(
                filePath = document.filePath,
                currentPage = document.lastPage,
                zoomScale = zoomScale,
                pageColorMode = pageColorMode,
                onZoomChange = onZoomChange,
                modifier = Modifier.weight(1f).fillMaxHeight()
            )
        }

        ReaderBottomBar(
            currentPage = document.lastPage,
            totalPages = document.totalPages,
            strings = strings,
            onPageSelected = onPageChange
        )
    }

    if (showJumpDialog) {
        PdfJumpDialog(
            currentPage = document.lastPage,
            totalPages = document.totalPages,
            strings = strings,
            onDismiss = { onShowJumpDialog(false) },
            onJump = { page ->
                onPageChange(page)
                onShowJumpDialog(false)
            }
        )
    }
}
