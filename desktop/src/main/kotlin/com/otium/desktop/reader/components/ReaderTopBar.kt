package com.otium.desktop.reader.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopDocument
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode

@Composable
fun ReaderTopBar(
    document: DesktopDocument,
    currentPage: Int,
    pageColorMode: PageColorMode,
    zoomScale: Float,
    isFullscreen: Boolean,
    showThumbnails: Boolean,
    showSearchBar: Boolean,
    viewLayout: DesktopViewLayout,
    beamRunning: Boolean,
    strings: DesktopStrings,
    onBack: () -> Unit,
    onToggleThumbnails: () -> Unit,
    onToggleSearch: () -> Unit,
    onCycleViewLayout: () -> Unit,
    onOpenBeamDialog: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    onOpenPageText: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onCyclePageColor: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = strings.navLibrary)
                }
                Spacer(modifier = Modifier.width(6.dp))
                Column {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.pageOf(currentPage, document.totalPages),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = onToggleThumbnails) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ViewSidebar,
                        contentDescription = strings.toggleThumbnails,
                        tint = if (showThumbnails) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onToggleSearch) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = strings.searchAction,
                        tint = if (showSearchBar) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onOpenJumpDialog) {
                    Icon(Icons.Rounded.FindInPage, contentDescription = strings.jumpToPage)
                }
                IconButton(onClick = onOpenPageText) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = strings.copyPageText)
                }
                IconButton(onClick = onOpenNoteDialog) {
                    Icon(Icons.AutoMirrored.Rounded.NoteAdd, contentDescription = strings.addNote)
                }
                IconButton(onClick = onOpenBeamDialog) {
                    Icon(
                        Icons.Rounded.Cast,
                        contentDescription = strings.beamAction,
                        tint = if (beamRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FilterChip(
                    selected = viewLayout != DesktopViewLayout.SINGLE,
                    onClick = onCycleViewLayout,
                    leadingIcon = { Icon(Icons.Rounded.ViewStream, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            when (viewLayout) {
                                DesktopViewLayout.CONTINUOUS -> strings.viewContinuous
                                DesktopViewLayout.SINGLE -> strings.viewSinglePage
                                DesktopViewLayout.SPREAD -> strings.viewSpread
                            }
                        )
                    }
                )
                FilterChip(
                    selected = pageColorMode != PageColorMode.NORMAL,
                    onClick = onCyclePageColor,
                    leadingIcon = { Icon(Icons.Rounded.Contrast, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        Text(
                            when (pageColorMode) {
                                PageColorMode.NORMAL -> strings.pageColorNormal
                                PageColorMode.CREAM -> strings.pageColorCream
                                PageColorMode.DARK -> strings.pageColorDark
                            }
                        )
                    }
                )

                IconButton(onClick = onZoomOut) {
                    Icon(Icons.Rounded.ZoomOut, contentDescription = strings.zoomOut)
                }
                TextButton(onClick = onResetZoom) {
                    Text("${(zoomScale * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(onClick = onZoomIn) {
                    Icon(Icons.Rounded.ZoomIn, contentDescription = strings.zoomIn)
                }
                IconButton(onClick = onToggleFullscreen) {
                    Icon(
                        if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                        contentDescription = strings.fullscreen
                    )
                }
            }
        }
    }
}
