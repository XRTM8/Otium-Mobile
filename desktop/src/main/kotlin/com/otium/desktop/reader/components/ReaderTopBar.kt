package com.otium.desktop.reader.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.NavigateBefore
import androidx.compose.material.icons.automirrored.rounded.NavigateNext
import androidx.compose.material.icons.automirrored.rounded.NoteAdd
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.ViewSidebar
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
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
    showInspector: Boolean,
    showSearchBar: Boolean,
    isBookmarked: Boolean,
    viewLayout: DesktopViewLayout,
    isSplitView: Boolean,
    canSplitView: Boolean,
    beamRunning: Boolean,
    strings: DesktopStrings,
    onBack: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit,
    onToggleInspector: () -> Unit,
    onToggleSearch: () -> Unit,
    onToggleBookmark: () -> Unit,
    onSelectViewLayout: (DesktopViewLayout) -> Unit,
    onSelectPageColor: (PageColorMode) -> Unit,
    onToggleSplitView: () -> Unit,
    onOpenBeamDialog: () -> Unit,
    onOpenJumpDialog: () -> Unit,
    onOpenPageText: () -> Unit,
    onOpenNoteDialog: () -> Unit,
    onPrintDocument: () -> Unit,
    onEnterFocusMode: () -> Unit,
    canJumpBack: Boolean = false,
    canJumpForward: Boolean = false,
    onJumpBack: () -> Unit = {},
    onJumpForward: () -> Unit = {},
    autoCropMargins: Boolean = false,
    onToggleAutoCrop: () -> Unit = {},
    isRtlReading: Boolean = false,
    onToggleReadingDirection: () -> Unit = {},
    isSelectionModeActive: Boolean = false,
    onToggleSelectionMode: () -> Unit = {},
    onExportAnnotatedPdf: () -> Unit = {},
    hasHighlights: Boolean = false,
    modifier: Modifier = Modifier
) {
    var layoutMenuOpen by remember { mutableStateOf(false) }
    var colorMenuOpen by remember { mutableStateOf(false) }

    Surface(color = MaterialTheme.colorScheme.surfaceContainerLowest, modifier = modifier.fillMaxWidth()) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    ToolbarTipButton(Icons.AutoMirrored.Rounded.ArrowBack, strings.navLibrary, onClick = onBack)
                    ToolbarTipButton(Icons.AutoMirrored.Rounded.ViewSidebar, strings.toggleThumbnails, active = showInspector, onClick = onToggleInspector)

                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall.copy(textDirection = TextDirection.ContentOrRtl),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 260.dp).padding(horizontal = 6.dp)
                    )

                    VerticalDivider(modifier = Modifier.height(20.dp).padding(horizontal = 4.dp))

                    ToolbarTipButton(Icons.AutoMirrored.Rounded.NavigateBefore, strings.prevPage, enabled = currentPage > 1, onClick = onPrevPage)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpenJumpDialog)
                    ) {
                        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                            Text(
                                text = "$currentPage / ${document.totalPages}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    ToolbarTipButton(Icons.AutoMirrored.Rounded.NavigateNext, strings.nextPage, enabled = currentPage < document.totalPages, onClick = onNextPage)
                    if (canJumpBack || canJumpForward) {
                        ToolbarTipButton(Icons.AutoMirrored.Rounded.Undo, if (strings.isArabic) "العودة للموضع السابق" else "Jump back", enabled = canJumpBack, onClick = onJumpBack)
                        ToolbarTipButton(Icons.AutoMirrored.Rounded.Redo, if (strings.isArabic) "التقدم للموضع التالي" else "Jump forward", enabled = canJumpForward, onClick = onJumpForward)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box {
                        ToolbarTipButton(
                            icon = when (viewLayout) {
                                DesktopViewLayout.CONTINUOUS -> Icons.Rounded.ViewStream
                                DesktopViewLayout.SINGLE -> Icons.Rounded.CropPortrait
                                DesktopViewLayout.SPREAD -> Icons.AutoMirrored.Rounded.MenuBook
                            },
                            tooltip = when (viewLayout) {
                                DesktopViewLayout.CONTINUOUS -> strings.viewContinuous
                                DesktopViewLayout.SINGLE -> strings.viewSinglePage
                                DesktopViewLayout.SPREAD -> strings.viewSpread
                            },
                            active = viewLayout != DesktopViewLayout.SINGLE,
                            onClick = { layoutMenuOpen = true }
                        )
                        DropdownMenu(expanded = layoutMenuOpen, onDismissRequest = { layoutMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.viewContinuous) },
                                leadingIcon = { Icon(Icons.Rounded.ViewStream, null) },
                                trailingIcon = if (viewLayout == DesktopViewLayout.CONTINUOUS) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { layoutMenuOpen = false; onSelectViewLayout(DesktopViewLayout.CONTINUOUS) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.viewSinglePage) },
                                leadingIcon = { Icon(Icons.Rounded.CropPortrait, null) },
                                trailingIcon = if (viewLayout == DesktopViewLayout.SINGLE) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { layoutMenuOpen = false; onSelectViewLayout(DesktopViewLayout.SINGLE) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.viewSpread) },
                                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null) },
                                trailingIcon = if (viewLayout == DesktopViewLayout.SPREAD) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { layoutMenuOpen = false; onSelectViewLayout(DesktopViewLayout.SPREAD) }
                            )
                        }
                    }

                    Box {
                        ToolbarTipButton(
                            icon = Icons.Rounded.Contrast,
                            tooltip = when (pageColorMode) {
                                PageColorMode.NORMAL -> strings.pageColorNormal
                                PageColorMode.CREAM -> strings.pageColorCream
                                PageColorMode.DARK -> strings.pageColorDark
                            },
                            active = pageColorMode != PageColorMode.NORMAL,
                            onClick = { colorMenuOpen = true }
                        )
                        DropdownMenu(expanded = colorMenuOpen, onDismissRequest = { colorMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.pageColorNormal) },
                                trailingIcon = if (pageColorMode == PageColorMode.NORMAL) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { colorMenuOpen = false; onSelectPageColor(PageColorMode.NORMAL) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.pageColorCream) },
                                trailingIcon = if (pageColorMode == PageColorMode.CREAM) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { colorMenuOpen = false; onSelectPageColor(PageColorMode.CREAM) }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.pageColorDark) },
                                trailingIcon = if (pageColorMode == PageColorMode.DARK) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                                onClick = { colorMenuOpen = false; onSelectPageColor(PageColorMode.DARK) }
                            )
                        }
                    }

                    if (canSplitView) {
                        ToolbarTipButton(
                            icon = Icons.Rounded.VerticalSplit,
                            tooltip = if (isSplitView) strings.splitViewClose else strings.splitViewToggle,
                            active = isSplitView,
                            onClick = onToggleSplitView
                        )
                    }

                    VerticalDivider(modifier = Modifier.height(20.dp).padding(horizontal = 4.dp))

                    ToolbarTipButton(Icons.Rounded.Search, "${strings.searchAction} (\u2066Ctrl+F\u2069)", active = showSearchBar, onClick = onToggleSearch)
                    ToolbarTipButton(
                        icon = Icons.Rounded.BorderColor,
                        tooltip = if (isSelectionModeActive) {
                            if (strings.isArabic) "إيقاف وضع التحديد والتظليل" else "Exit highlight/select mode"
                        } else {
                            if (strings.isArabic) "وضع التحديد والتظليل" else "Highlight & select text"
                        },
                        active = isSelectionModeActive,
                        emphasizedActive = true,
                        onClick = onToggleSelectionMode
                    )
                    ToolbarTipButton(
                        icon = Icons.Rounded.Crop,
                        tooltip = if (strings.isArabic) "قص الهوامش التلقائي" else "Auto-crop margins",
                        active = autoCropMargins,
                        onClick = onToggleAutoCrop
                    )
                    ToolbarTipButton(
                        icon = Icons.Rounded.SwapHoriz,
                        tooltip = if (isRtlReading) {
                            if (strings.isArabic) "اتجاه القراءة: من اليمين لليسار (RTL)" else "Reading direction: RTL"
                        } else {
                            if (strings.isArabic) "اتجاه القراءة: من اليسار لليمين (LTR)" else "Reading direction: LTR"
                        },
                        active = isRtlReading,
                        onClick = onToggleReadingDirection
                    )
                    ToolbarTipButton(Icons.Rounded.ContentCopy, strings.copyPageText, onClick = onOpenPageText)
                    if (hasHighlights) {
                        ToolbarTipButton(
                            icon = Icons.Rounded.SaveAs,
                            tooltip = if (strings.isArabic) "تصدير PDF بالهايلايت المدمج" else "Export PDF with embedded highlights",
                            onClick = onExportAnnotatedPdf
                        )
                    }
                    ToolbarTipButton(
                        icon = if (isBookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                        tooltip = if (isBookmarked) strings.removeBookmark else strings.addBookmark,
                        active = isBookmarked,
                        onClick = onToggleBookmark
                    )
                    ToolbarTipButton(Icons.AutoMirrored.Rounded.NoteAdd, strings.addNote, onClick = onOpenNoteDialog)
                    ToolbarTipButton(Icons.Rounded.Print, strings.printDocument, onClick = onPrintDocument)
                    ToolbarTipButton(Icons.Rounded.Cast, strings.beamAction, active = beamRunning, onClick = onOpenBeamDialog)
                    ToolbarTipButton(Icons.Rounded.CenterFocusStrong, strings.focusMode, onClick = onEnterFocusMode)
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
    emphasizedActive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltip, style = MaterialTheme.typography.labelSmall) } },
        state = rememberTooltipState()
    ) {
        val container = when {
            active && emphasizedActive -> MaterialTheme.colorScheme.primary
            active -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainerLow
        }
        val content = when {
            active && emphasizedActive -> MaterialTheme.colorScheme.onPrimary
            active -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        }
        FilledTonalIconButton(
            onClick = onClick,
            enabled = enabled,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = container,
                contentColor = content
            ),
            modifier = Modifier.size(34.dp)
        ) {
            Icon(icon, contentDescription = tooltip, modifier = Modifier.size(17.dp))
        }
    }
}
