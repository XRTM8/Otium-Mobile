package com.otium.desktop.reader.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
    showInspector: Boolean,
    showSearchBar: Boolean,
    isBookmarked: Boolean,
    viewLayout: DesktopViewLayout,
    beamRunning: Boolean,
    strings: DesktopStrings,
    onBack: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCycleViewLayout: () -> Unit,
    onOpenBeamDialog: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    onOpenPageText: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onCyclePageColor: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onEnterFocusMode: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = modifier.fillMaxWidth()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Group 1: Back, Inspector, Title & Page Navigation
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ToolbarTipButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        tooltip = strings.navLibrary,
                        onClick = onBack
                    )
                    ToolbarTipButton(
                        icon = Icons.AutoMirrored.Rounded.ViewSidebar,
                        tooltip = strings.toggleThumbnails,
                        active = showInspector,
                        onClick = onToggleInspector
                    )

                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 4.dp)
                    )

                    VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 4.dp))

                    ToolbarTipButton(
                        icon = Icons.AutoMirrored.Rounded.NavigateBefore,
                        tooltip = strings.prevPage,
                        enabled = currentPage > 1,
                        onClick = onPrevPage
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenJumpDialog)
                    ) {
                        Text(
                            text = "$currentPage / ${document.totalPages}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    ToolbarTipButton(
                        icon = Icons.AutoMirrored.Rounded.NavigateNext,
                        tooltip = strings.nextPage,
                        enabled = currentPage < document.totalPages,
                        onClick = onNextPage
                    )
                }

                // Group 2: Zoom, Layout & Paper Tone
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ToolbarTipButton(
                        icon = Icons.Rounded.ZoomOut,
                        tooltip = strings.zoomOut,
                        onClick = onZoomOut
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onResetZoom)
                    ) {
                        Text(
                            text = "${(zoomScale * 100).toInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                    ToolbarTipButton(
                        icon = Icons.Rounded.ZoomIn,
                        tooltip = strings.zoomIn,
                        onClick = onZoomIn
                    )

                    VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 4.dp))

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
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.height(34.dp)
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
                                },
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        modifier = Modifier.height(34.dp)
                    )

                    VerticalDivider(modifier = Modifier.height(22.dp).padding(horizontal = 4.dp))

                    // Group 3: Search, Copy, Bookmark, Note, Beam & Focus Mode
                    ToolbarTipButton(
                        icon = Icons.Rounded.Search,
                        tooltip = strings.searchAction,
                        active = showSearchBar,
                        onClick = onToggleSearch
                    )
                    ToolbarTipButton(
                        icon = Icons.Rounded.ContentCopy,
                        tooltip = strings.copyPageText,
                        onClick = onOpenPageText
                    )
                    ToolbarTipButton(
                        icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        tooltip = if (isBookmarked) strings.removeBookmark else strings.addBookmark,
                        active = isBookmarked,
                        onClick = onToggleBookmark
                    )
                    ToolbarTipButton(
                        icon = Icons.AutoMirrored.Rounded.NoteAdd,
                        tooltip = strings.addNote,
                        onClick = onOpenNoteDialog
                    )
                    ToolbarTipButton(
                        icon = Icons.Rounded.Cast,
                        tooltip = strings.beamAction,
                        active = beamRunning,
                        onClick = onOpenBeamDialog
                    )
                    ToolbarTipButton(
                        icon = Icons.Rounded.CenterFocusStrong,
                        tooltip = strings.focusMode,
                        onClick = onEnterFocusMode
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ToolbarTipButton(
    icon: ImageVector,
    tooltip: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = {
            PlainTooltip {
                Text(tooltip, style = MaterialTheme.typography.labelSmall)
            }
        },
        state = rememberTooltipState()
    ) {
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier.size(36.dp)
        ) {
            Icon(icon, contentDescription = tooltip, modifier = Modifier.size(19.dp))
        }
    }
}
