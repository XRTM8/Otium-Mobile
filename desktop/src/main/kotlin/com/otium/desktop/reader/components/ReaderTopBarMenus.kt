package com.otium.desktop.reader.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropPortrait
import androidx.compose.material.icons.rounded.ViewStream
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.model.DesktopViewLayout
import com.otium.desktop.model.PageColorMode

@Composable
internal fun ReaderLayoutMenuButton(
    viewLayout: DesktopViewLayout,
    strings: DesktopStrings,
    onSelectViewLayout: (DesktopViewLayout) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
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
            onClick = { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(strings.viewContinuous) },
                leadingIcon = { Icon(Icons.Rounded.ViewStream, null) },
                trailingIcon = if (viewLayout == DesktopViewLayout.CONTINUOUS) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectViewLayout(DesktopViewLayout.CONTINUOUS) }
            )
            DropdownMenuItem(
                text = { Text(strings.viewSinglePage) },
                leadingIcon = { Icon(Icons.Rounded.CropPortrait, null) },
                trailingIcon = if (viewLayout == DesktopViewLayout.SINGLE) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectViewLayout(DesktopViewLayout.SINGLE) }
            )
            DropdownMenuItem(
                text = { Text(strings.viewSpread) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.MenuBook, null) },
                trailingIcon = if (viewLayout == DesktopViewLayout.SPREAD) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectViewLayout(DesktopViewLayout.SPREAD) }
            )
        }
    }
}

@Composable
internal fun ReaderColorMenuButton(
    pageColorMode: PageColorMode,
    strings: DesktopStrings,
    onSelectPageColor: (PageColorMode) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        ToolbarTipButton(
            icon = Icons.Rounded.Contrast,
            tooltip = when (pageColorMode) {
                PageColorMode.NORMAL -> strings.pageColorNormal
                PageColorMode.CREAM -> strings.pageColorCream
                PageColorMode.DARK -> strings.pageColorDark
            },
            active = pageColorMode != PageColorMode.NORMAL,
            onClick = { expanded = true }
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(strings.pageColorNormal) },
                trailingIcon = if (pageColorMode == PageColorMode.NORMAL) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectPageColor(PageColorMode.NORMAL) }
            )
            DropdownMenuItem(
                text = { Text(strings.pageColorCream) },
                trailingIcon = if (pageColorMode == PageColorMode.CREAM) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectPageColor(PageColorMode.CREAM) }
            )
            DropdownMenuItem(
                text = { Text(strings.pageColorDark) },
                trailingIcon = if (pageColorMode == PageColorMode.DARK) ({ Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }) else null,
                onClick = { expanded = false; onSelectPageColor(PageColorMode.DARK) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ToolbarTipButton(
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
