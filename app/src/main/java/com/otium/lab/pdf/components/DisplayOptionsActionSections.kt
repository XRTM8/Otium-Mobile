package com.otium.lab.pdf.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.ReadingLayout

@Composable
internal fun DisplayReadingLayoutSection(
    readingLayout: ReadingLayout,
    isHorizontalRtl: Boolean,
    isTwoPageSpread: Boolean,
    onSelectReadingLayout: (ReadingLayout) -> Unit,
    onToggleHorizontalDirection: () -> Unit,
    onToggleTwoPageSpread: () -> Unit
) {
    Text(
        text = stringResource(R.string.reading_layout_label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ReadingLayout.entries.forEach { layout ->
            val isSelected = readingLayout == layout
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(
                    1.dp,
                    if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectReadingLayout(layout) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        if (layout == ReadingLayout.VERTICAL) Icons.Rounded.ViewStream else Icons.Rounded.AutoStories,
                        contentDescription = null,
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(layout.labelResId),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }

    if (readingLayout == ReadingLayout.HORIZONTAL) {
        OptionsGroupCard {
            SheetActionRow(
                icon = Icons.Rounded.SwapHoriz,
                title = stringResource(R.string.page_direction_label),
                subtitle = stringResource(if (isHorizontalRtl) R.string.direction_rtl else R.string.direction_ltr),
                active = isHorizontalRtl,
                onClick = onToggleHorizontalDirection
            )
            OptionsGroupDivider()
            SheetSwitchRow(
                icon = Icons.AutoMirrored.Rounded.MenuBook,
                title = stringResource(R.string.two_page_spread_title),
                subtitle = stringResource(R.string.two_page_spread_subtitle),
                checked = isTwoPageSpread,
                onToggle = onToggleTwoPageSpread
            )
        }
    }
}

@Composable
private fun OptionsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
private fun OptionsGroupDivider() {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 48.dp)
    )
}

@Composable
internal fun DisplayToolsAndActionsSection(
    cropMargins: Boolean,
    isSelectionModeActive: Boolean,
    isInkModeActive: Boolean,
    lockHorizontalPan: Boolean,
    keepScreenOn: Boolean,
    isOrientationLocked: Boolean,
    onToggleCropMargins: () -> Unit,
    onRotateCurrentPage: () -> Unit,
    onToggleSelectionMode: () -> Unit,
    onToggleInkMode: () -> Unit,
    onToggleLockHorizontalPan: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleOrientationLock: () -> Unit,
    onExportToDownloads: () -> Unit,
    onSendToPc: () -> Unit,
    onPrintDocument: () -> Unit,
    onShareDocument: () -> Unit,
    onOpenInLibrary: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    OptionsGroupCard {
        SheetSwitchRow(
            icon = Icons.Rounded.Crop,
            title = stringResource(R.string.crop_margins_title),
            subtitle = stringResource(R.string.crop_margins_subtitle),
            checked = cropMargins,
            onToggle = onToggleCropMargins
        )
        OptionsGroupDivider()
        SheetActionRow(
            icon = Icons.AutoMirrored.Rounded.RotateRight,
            title = stringResource(R.string.rotate_page_title),
            subtitle = stringResource(R.string.rotate_page_subtitle),
            active = false,
            onClick = onRotateCurrentPage
        )
        OptionsGroupDivider()
        SheetSwitchRow(
            icon = Icons.Rounded.Highlight,
            title = stringResource(R.string.highlight_tool_title),
            subtitle = stringResource(if (isSelectionModeActive) R.string.highlight_tool_active else R.string.highlight_tool_hint),
            checked = isSelectionModeActive,
            onToggle = { onToggleSelectionMode(); onDismiss() }
        )
        OptionsGroupDivider()
        SheetSwitchRow(
            icon = Icons.Rounded.Draw,
            title = stringResource(R.string.ink_mode_title),
            subtitle = stringResource(R.string.ink_mode_subtitle),
            checked = isInkModeActive,
            onToggle = { onToggleInkMode(); onDismiss() }
        )
    }

    OptionsGroupCard {
        SheetSwitchRow(
            icon = Icons.Rounded.Lock,
            title = stringResource(R.string.pan_lock_title),
            subtitle = stringResource(R.string.pan_lock_subtitle),
            checked = lockHorizontalPan,
            onToggle = onToggleLockHorizontalPan
        )
        OptionsGroupDivider()
        SheetSwitchRow(
            icon = Icons.Rounded.WbSunny,
            title = stringResource(R.string.pref_keep_screen_on),
            subtitle = stringResource(R.string.pref_keep_screen_on_sub),
            checked = keepScreenOn,
            onToggle = onToggleKeepScreenOn
        )
        OptionsGroupDivider()
        SheetSwitchRow(
            icon = Icons.Rounded.ScreenLockRotation,
            title = stringResource(R.string.orientation_lock_title),
            subtitle = stringResource(R.string.orientation_lock_subtitle),
            checked = isOrientationLocked,
            onToggle = onToggleOrientationLock
        )
    }

    OptionsGroupCard {
        SheetActionRow(
            icon = Icons.Rounded.Download,
            title = stringResource(R.string.export_annotated_title),
            subtitle = stringResource(R.string.export_annotated_subtitle),
            active = false,
            onClick = { onDismiss(); onExportToDownloads() }
        )
        OptionsGroupDivider()
        SheetActionRow(
            icon = Icons.Rounded.Cast,
            title = stringResource(R.string.beam_send_to_pc_title),
            subtitle = stringResource(R.string.beam_send_to_pc_subtitle),
            active = false,
            onClick = { onDismiss(); onSendToPc() }
        )
        OptionsGroupDivider()
        SheetActionRow(
            icon = Icons.Rounded.Print,
            title = stringResource(R.string.print_document),
            subtitle = stringResource(R.string.print_doc_subtitle),
            active = false,
            onClick = { onDismiss(); onPrintDocument() }
        )
        OptionsGroupDivider()
        SheetActionRow(
            icon = Icons.Rounded.Share,
            title = stringResource(R.string.share_document),
            subtitle = stringResource(R.string.share_doc_subtitle),
            active = false,
            onClick = { onDismiss(); onShareDocument() }
        )
        if (onOpenInLibrary != null) {
            OptionsGroupDivider()
            SheetActionRow(
                icon = Icons.AutoMirrored.Rounded.LibraryBooks,
                title = stringResource(R.string.open_in_library),
                subtitle = stringResource(R.string.library),
                active = false,
                onClick = { onDismiss(); onOpenInLibrary() }
            )
        }
    }
}
