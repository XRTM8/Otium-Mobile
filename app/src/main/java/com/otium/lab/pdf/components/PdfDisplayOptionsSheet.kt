package com.otium.lab.pdf.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.model.ReadingLayout

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfDisplayOptionsSheet(
    pageColorMode: PageColorMode,
    readingLayout: ReadingLayout,
    isHorizontalRtl: Boolean,
    isSelectionModeActive: Boolean,
    isInkModeActive: Boolean = false,
    isTwoPageSpread: Boolean = false,
    cropMargins: Boolean = false,
    contrastLevel: Float = 1.0f,
    brightnessOverride: Float? = null,
    keepScreenOn: Boolean = false,
    isOrientationLocked: Boolean = false,
    isTtsSpeaking: Boolean = false,
    lockHorizontalPan: Boolean,
    onSelectColorMode: (PageColorMode) -> Unit,
    onContrastChange: (Float) -> Unit = {},
    onBrightnessChange: (Float?) -> Unit = {},
    onToggleKeepScreenOn: () -> Unit = {},
    onToggleOrientationLock: () -> Unit = {},
    onSelectReadingLayout: (ReadingLayout) -> Unit,
    onToggleHorizontalDirection: () -> Unit,
    onToggleTwoPageSpread: () -> Unit = {},
    onToggleCropMargins: () -> Unit = {},
    onRotateCurrentPage: () -> Unit = {},
    onToggleSelectionMode: () -> Unit,
    onToggleInkMode: () -> Unit = {},
    onToggleTts: () -> Unit = {},
    onToggleLockHorizontalPan: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenThumbnailsGrid: () -> Unit = {},
    onOpenReflowMode: () -> Unit = {},
    onExportToDownloads: () -> Unit = {},
    onSendToPc: () -> Unit = {},
    onPrintDocument: () -> Unit = {},
    onShareDocument: () -> Unit,
    onOpenInLibrary: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val haptic = LocalHapticFeedback.current
    val maxSheetHeight = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .align(Alignment.CenterHorizontally)
                .heightIn(max = maxSheetHeight)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = stringResource(R.string.display_options_title), style = MaterialTheme.typography.titleLarge)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickActionTile(
                    icon = Icons.Rounded.GridView,
                    label = stringResource(R.string.quick_pages),
                    active = false,
                    onClick = { onDismiss(); onOpenThumbnailsGrid() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.AutoMirrored.Rounded.Article,
                    label = stringResource(R.string.quick_reflow),
                    active = false,
                    onClick = { onDismiss(); onOpenReflowMode() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = Icons.Rounded.Search,
                    label = stringResource(R.string.quick_search),
                    active = false,
                    onClick = { onDismiss(); onOpenSearch() },
                    modifier = Modifier.weight(1f)
                )
                QuickActionTile(
                    icon = if (isTtsSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.RecordVoiceOver,
                    label = stringResource(R.string.quick_listen),
                    active = isTtsSpeaking,
                    onClick = { onDismiss(); onToggleTts() },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(text = stringResource(R.string.page_color_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PageColorMode.entries.forEach { mode ->
                    val isSelected = pageColorMode == mode
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = mode.cardBg,
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(14.dp)).clickable { onSelectColorMode(mode) }
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            if (isSelected) {
                                Box(modifier = Modifier.size(18.dp).align(Alignment.TopEnd).background(MaterialTheme.colorScheme.primary, CircleShape), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(11.dp))
                                }
                            }
                            Text(text = stringResource(mode.labelResId), style = MaterialTheme.typography.labelMedium, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = mode.textColor, modifier = Modifier.align(Alignment.BottomCenter), maxLines = 1)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.contrast_boost_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx", contrastLevel.coerceIn(1.0f, 1.8f)),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (contrastLevel > 1.02f) {
                    TextButton(onClick = { onContrastChange(1.0f) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text(text = stringResource(R.string.contrast_reset), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            val contrastStep = androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(((contrastLevel - 1.0f) * 10f).toInt()) }
            Slider(
                value = contrastLevel.coerceIn(1.0f, 1.8f),
                onValueChange = { next ->
                    val nextStep = ((next - 1.0f) * 10f).toInt()
                    if (nextStep != contrastStep.intValue) {
                        contrastStep.intValue = nextStep
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onContrastChange(next)
                },
                valueRange = 1.0f..1.8f,
                steps = 7,
                thumb = { Box(modifier = Modifier.size(16.dp).shadow(2.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape)) },
                track = { sliderState ->
                    val fraction = ((sliderState.value - sliderState.valueRange.start) / (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                    Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))) {
                        Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
                    }
                }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.brightness_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (brightnessOverride != null) "${(brightnessOverride.coerceIn(0.05f, 1.0f) * 100).toInt()}%" else stringResource(R.string.brightness_auto),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                if (brightnessOverride != null) {
                    TextButton(onClick = { onBrightnessChange(null) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text(text = stringResource(R.string.brightness_auto), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Slider(
                value = (brightnessOverride ?: 0.5f).coerceIn(0.05f, 1.0f),
                onValueChange = { onBrightnessChange(it) },
                valueRange = 0.05f..1.0f,
                thumb = { Box(modifier = Modifier.size(16.dp).shadow(2.dp, CircleShape).background(MaterialTheme.colorScheme.primary, CircleShape)) },
                track = { sliderState ->
                    val fraction = ((sliderState.value - sliderState.valueRange.start) / (sliderState.valueRange.endInclusive - sliderState.valueRange.start).coerceAtLeast(0.01f)).coerceIn(0f, 1f)
                    Box(modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f))) {
                        Box(modifier = Modifier.fillMaxWidth(fraction).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
                    }
                }
            )

            Text(text = stringResource(R.string.reading_layout_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReadingLayout.entries.forEach { layout ->
                    val isSelected = readingLayout == layout
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, if (isSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable { onSelectReadingLayout(layout) }
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                            Icon(if (layout == ReadingLayout.VERTICAL) Icons.Rounded.ViewStream else Icons.Rounded.AutoStories, contentDescription = null, tint = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(layout.labelResId), style = MaterialTheme.typography.labelLarge, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium, color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }

            if (readingLayout == ReadingLayout.HORIZONTAL) {
                SheetActionRow(
                    icon = Icons.Rounded.SwapHoriz,
                    title = stringResource(R.string.page_direction_label),
                    subtitle = stringResource(if (isHorizontalRtl) R.string.direction_rtl else R.string.direction_ltr),
                    active = isHorizontalRtl,
                    onClick = onToggleHorizontalDirection
                )
                SheetSwitchRow(
                    icon = Icons.AutoMirrored.Rounded.MenuBook,
                    title = stringResource(R.string.two_page_spread_title),
                    subtitle = stringResource(R.string.two_page_spread_subtitle),
                    checked = isTwoPageSpread,
                    onToggle = onToggleTwoPageSpread
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            SheetSwitchRow(
                icon = Icons.Rounded.Crop,
                title = stringResource(R.string.crop_margins_title),
                subtitle = stringResource(R.string.crop_margins_subtitle),
                checked = cropMargins,
                onToggle = onToggleCropMargins
            )
            SheetActionRow(
                icon = Icons.AutoMirrored.Rounded.RotateRight,
                title = stringResource(R.string.rotate_page_title),
                subtitle = stringResource(R.string.rotate_page_subtitle),
                active = false,
                onClick = onRotateCurrentPage
            )
            SheetSwitchRow(
                icon = Icons.Rounded.Highlight,
                title = stringResource(R.string.highlight_tool_title),
                subtitle = stringResource(if (isSelectionModeActive) R.string.highlight_tool_active else R.string.highlight_tool_hint),
                checked = isSelectionModeActive,
                onToggle = { onToggleSelectionMode(); onDismiss() }
            )
            SheetSwitchRow(
                icon = Icons.Rounded.Draw,
                title = stringResource(R.string.ink_mode_title),
                subtitle = stringResource(R.string.ink_mode_subtitle),
                checked = isInkModeActive,
                onToggle = { onToggleInkMode(); onDismiss() }
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            SheetSwitchRow(
                icon = Icons.Rounded.Lock,
                title = stringResource(R.string.pan_lock_title),
                subtitle = stringResource(R.string.pan_lock_subtitle),
                checked = lockHorizontalPan,
                onToggle = onToggleLockHorizontalPan
            )
            SheetSwitchRow(
                icon = Icons.Rounded.WbSunny,
                title = stringResource(R.string.pref_keep_screen_on),
                subtitle = stringResource(R.string.pref_keep_screen_on_sub),
                checked = keepScreenOn,
                onToggle = onToggleKeepScreenOn
            )
            SheetSwitchRow(
                icon = Icons.Rounded.ScreenLockRotation,
                title = stringResource(R.string.orientation_lock_title),
                subtitle = stringResource(R.string.orientation_lock_subtitle),
                checked = isOrientationLocked,
                onToggle = onToggleOrientationLock
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            SheetActionRow(
                icon = Icons.Rounded.Download,
                title = stringResource(R.string.export_annotated_title),
                subtitle = stringResource(R.string.export_annotated_subtitle),
                active = false,
                onClick = { onDismiss(); onExportToDownloads() }
            )
            SheetActionRow(
                icon = Icons.Rounded.Cast,
                title = stringResource(R.string.beam_send_to_pc_title),
                subtitle = stringResource(R.string.beam_send_to_pc_subtitle),
                active = false,
                onClick = { onDismiss(); onSendToPc() }
            )
            SheetActionRow(
                icon = Icons.Rounded.Print,
                title = stringResource(R.string.print_document),
                subtitle = stringResource(R.string.print_doc_subtitle),
                active = false,
                onClick = { onDismiss(); onPrintDocument() }
            )
            SheetActionRow(
                icon = Icons.Rounded.Share,
                title = stringResource(R.string.share_document),
                subtitle = stringResource(R.string.share_doc_subtitle),
                active = false,
                onClick = { onDismiss(); onShareDocument() }
            )
            if (onOpenInLibrary != null) {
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
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SheetSwitchRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onToggle: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, if (checked) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = { onToggle() })
    ) {
        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Switch(checked = checked, onCheckedChange = null)
        }
    }
}

@Composable
private fun SheetActionRow(icon: ImageVector, title: String, subtitle: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
