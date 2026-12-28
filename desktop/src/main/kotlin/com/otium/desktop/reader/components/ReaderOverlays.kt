package com.otium.desktop.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument

@Composable
internal fun ReaderEmptyState(
    strings: DesktopStrings,
    onOpenNewPdf: () -> Unit,
    onBackToLibrary: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(Icons.Rounded.AutoStories, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp))
            Text(strings.noDocOpen, style = MaterialTheme.typography.titleLarge)
            Text(strings.selectDocFromLibrary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onOpenNewPdf) { Text(strings.openPdf) }
                OutlinedButton(onClick = onBackToLibrary) { Text(strings.navLibrary) }
            }
        }
    }
}

@Composable
internal fun BoxScope.ReaderFocusExitPill(
    visible: Boolean,
    strings: DesktopStrings,
    onExitFocusMode: () -> Unit
) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 14.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 6.dp
        ) {
            TextButton(onClick = onExitFocusMode, contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                Icon(Icons.Rounded.FullscreenExit, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.exitFocusMode, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun BoxScope.ReaderStatusToastPill(notice: String?) {
    AnimatedVisibility(
        visible = notice != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.94f),
            shadowElevation = 6.dp
        ) {
            Text(
                text = notice.orEmpty(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }
    }
}

@Composable
internal fun ReaderDialogsHost(
    document: DesktopDocument,
    showJumpDialog: Boolean,
    showPageTextDialog: Boolean,
    pageTextTargetDoc: DesktopDocument,
    pageTextTargetPage: Int,
    showNoteDialog: Boolean,
    noteTargetPage: Int,
    noteQuoteSnippet: String,
    strings: DesktopStrings,
    onDismissJump: () -> Unit,
    onJump: (Int) -> Unit,
    onDismissPageText: () -> Unit,
    onDismissNote: () -> Unit,
    onSaveNote: (String) -> Unit
) {
    if (showJumpDialog) {
        PdfJumpDialog(
            currentPage = document.lastPage,
            totalPages = document.totalPages,
            strings = strings,
            onDismiss = onDismissJump,
            onJump = onJump
        )
    }
    if (showPageTextDialog) {
        PdfPageTextDialog(
            filePath = pageTextTargetDoc.filePath,
            pageNumber = pageTextTargetPage,
            strings = strings,
            onDismiss = onDismissPageText
        )
    }
    if (showNoteDialog) {
        PdfNoteDialog(
            pageNumber = noteTargetPage,
            strings = strings,
            quoteSnippet = noteQuoteSnippet,
            onDismiss = onDismissNote,
            onSave = onSaveNote
        )
    }
}
