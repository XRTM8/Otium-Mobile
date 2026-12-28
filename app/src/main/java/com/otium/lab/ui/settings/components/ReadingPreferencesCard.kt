package com.otium.lab.ui.settings.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.ui.theme.ThemePreferences

@Composable
fun ReadingPreferencesCard(themePreferences: ThemePreferences, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val keepScreenOn = themePreferences.keepScreenOn.value
    val defaultHorizontal = themePreferences.defaultHorizontalLayout.value
    val volumeKeysPageTurn = themePreferences.volumeKeysPageTurn.value
    val autoImportExternalPdfs = themePreferences.autoImportExternalPdfs.value
    val autoCheckUpdates = themePreferences.autoCheckUpdates.value

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(vertical = 6.dp)) {
            PreferenceToggleRow(
                title = stringResource(R.string.pref_keep_screen_on),
                subtitle = stringResource(R.string.pref_keep_screen_on_sub),
                icon = Icons.Rounded.LightMode,
                checked = keepScreenOn,
                onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); themePreferences.setKeepScreenOn(it) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PreferenceToggleRow(
                title = stringResource(R.string.pref_horizontal_default),
                subtitle = stringResource(R.string.pref_horizontal_default_sub),
                icon = Icons.Rounded.SwapHoriz,
                checked = defaultHorizontal,
                onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); themePreferences.setDefaultHorizontalLayout(it) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PreferenceToggleRow(
                title = stringResource(R.string.pref_volume_keys),
                subtitle = stringResource(R.string.pref_volume_keys_sub),
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                checked = volumeKeysPageTurn,
                onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); themePreferences.setVolumeKeysPageTurn(it) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PreferenceToggleRow(
                title = stringResource(R.string.pref_auto_import_external),
                subtitle = stringResource(R.string.pref_auto_import_external_sub),
                icon = Icons.Rounded.CreateNewFolder,
                checked = autoImportExternalPdfs,
                onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); themePreferences.setAutoImportExternalPdfs(it) }
            )
            HorizontalDivider(modifier = Modifier.padding(start = 64.dp, end = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            PreferenceToggleRow(
                title = stringResource(R.string.pref_auto_updates),
                subtitle = stringResource(R.string.pref_auto_updates_sub),
                icon = Icons.Rounded.SystemUpdate,
                checked = autoCheckUpdates,
                onCheckedChange = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); themePreferences.setAutoCheckUpdates(it) }
            )
        }
    }
}

@Composable
private fun PreferenceToggleRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val iconBg by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = tween(220),
        label = "pref_icon_bg"
    )
    val iconTint by animateColorAsState(
        targetValue = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(220),
        label = "pref_icon_tint"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null)
    }
}
