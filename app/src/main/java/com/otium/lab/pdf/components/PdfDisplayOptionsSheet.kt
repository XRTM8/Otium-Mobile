package com.otium.lab.pdf.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.pdf.model.PageColorMode
import com.otium.lab.pdf.model.ReadingLayout
import java.util.Locale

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
    val contrastStep = remember { mutableIntStateOf(((contrastLevel - 1.0f) * 10f).toInt()) }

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
                QuickActionTile(Icons.Rounded.GridView, stringResource(R.string.quick_pages), false, { onDismiss(); onOpenThumbnailsGrid() }, Modifier.weight(1f))
                QuickActionTile(Icons.AutoMirrored.Rounded.Article, stringResource(R.string.quick_reflow), false, { onDismiss(); onOpenReflowMode() }, Modifier.weight(1f))
                QuickActionTile(Icons.Rounded.Search, stringResource(R.string.quick_search), false, { onDismiss(); onOpenSearch() }, Modifier.weight(1f))
                QuickActionTile(
                    icon = if (isTtsSpeaking) Icons.Rounded.StopCircle else Icons.Rounded.RecordVoiceOver,
                    label = stringResource(R.string.quick_listen),
                    active = isTtsSpeaking,
                    onClick = { onDismiss(); onToggleTts() },
                    modifier = Modifier.weight(1f)
                )
            }

            Text(text = stringResource(R.string.page_color_label), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            PageColorModeSelector(selectedMode = pageColorMode, onSelectColorMode = onSelectColorMode)

            DisplaySliderRow(
                label = stringResource(R.string.contrast_boost_label),
                valueText = String.format(Locale.US, "%.1fx", contrastLevel.coerceIn(1.0f, 1.8f)),
                value = contrastLevel.coerceIn(1.0f, 1.8f),
                valueRange = 1.0f..1.8f,
                steps = 7,
                resetLabel = if (contrastLevel > 1.02f) stringResource(R.string.contrast_reset) else null,
                onReset = if (contrastLevel > 1.02f) ({ onContrastChange(1.0f) }) else null,
                onValueChange = { next ->
                    val nextStep = ((next - 1.0f) * 10f).toInt()
                    if (nextStep != contrastStep.intValue) {
                        contrastStep.intValue = nextStep
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                    onContrastChange(next)
                }
            )

            DisplaySliderRow(
                label = stringResource(R.string.brightness_label),
                valueText = if (brightnessOverride != null) "${(brightnessOverride.coerceIn(0.05f, 1.0f) * 100).toInt()}%" else stringResource(R.string.brightness_auto),
                value = (brightnessOverride ?: 0.5f).coerceIn(0.05f, 1.0f),
                valueRange = 0.05f..1.0f,
                resetLabel = if (brightnessOverride != null) stringResource(R.string.brightness_auto) else null,
                onReset = if (brightnessOverride != null) ({ onBrightnessChange(null) }) else null,
                onValueChange = { onBrightnessChange(it) }
            )

            DisplayReadingLayoutSection(
                readingLayout = readingLayout,
                isHorizontalRtl = isHorizontalRtl,
                isTwoPageSpread = isTwoPageSpread,
                onSelectReadingLayout = onSelectReadingLayout,
                onToggleHorizontalDirection = onToggleHorizontalDirection,
                onToggleTwoPageSpread = onToggleTwoPageSpread
            )

            DisplayToolsAndActionsSection(
                cropMargins = cropMargins,
                isSelectionModeActive = isSelectionModeActive,
                isInkModeActive = isInkModeActive,
                lockHorizontalPan = lockHorizontalPan,
                keepScreenOn = keepScreenOn,
                isOrientationLocked = isOrientationLocked,
                onToggleCropMargins = onToggleCropMargins,
                onRotateCurrentPage = onRotateCurrentPage,
                onToggleSelectionMode = onToggleSelectionMode,
                onToggleInkMode = onToggleInkMode,
                onToggleLockHorizontalPan = onToggleLockHorizontalPan,
                onToggleKeepScreenOn = onToggleKeepScreenOn,
                onToggleOrientationLock = onToggleOrientationLock,
                onExportToDownloads = onExportToDownloads,
                onSendToPc = onSendToPc,
                onPrintDocument = onPrintDocument,
                onShareDocument = onShareDocument,
                onOpenInLibrary = onOpenInLibrary,
                onDismiss = onDismiss
            )
        }
    }
}
