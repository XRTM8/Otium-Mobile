package com.otium.desktop.settings.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.pdf.DesktopPdfBackendRegistry
import com.otium.desktop.update.DesktopUpdateState

@Composable
internal fun ShortcutsAndAboutCard(strings: DesktopStrings) {
    val shortcuts = if (strings.isArabic) listOf(
        "Ctrl+O" to "فتح ملف PDF",
        "Ctrl+K" to "لوحة الأوامر",
        "Ctrl+F" to "بحث داخل المستند",
        "Ctrl+G" to "الانتقال إلى صفحة",
        "Ctrl+P" to "طباعة المستند",
        "Ctrl+W" to "إغلاق التبويب",
        "Ctrl +/-" to "تكبير / تصغير",
        "Ctrl+0" to "إعادة ضبط الحجم",
        "F11" to "وضع التركيز / ملء الشاشة"
    ) else listOf(
        "Ctrl+O" to "Open PDF",
        "Ctrl+K" to "Command Palette",
        "Ctrl+F" to "Find in document",
        "Ctrl+G" to "Go to page",
        "Ctrl+P" to "Print document",
        "Ctrl+W" to "Close tab",
        "Ctrl +/-" to "Zoom in / out",
        "Ctrl+0" to "Reset zoom",
        "F11" to "Focus / Fullscreen"
    )
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(strings.shortcutsTitle, style = MaterialTheme.typography.titleMedium)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcuts.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        pair.forEach { (key, desc) ->
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = "\u2066$key\u2069",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            Text(strings.aboutSection, style = MaterialTheme.typography.titleSmall)
            Text(strings.aboutDescription, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun UpdatesSettingsCard(
    currentVersion: String,
    updateState: DesktopUpdateState,
    strings: DesktopStrings,
    onCheckUpdates: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.SystemUpdateAlt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.updatesSection, style = MaterialTheme.typography.titleMedium)
                }
                Text(strings.currentVersionLabel(currentVersion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                when (updateState) {
                    is DesktopUpdateState.UpToDate -> Text(strings.upToDateLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    is DesktopUpdateState.Error -> Text(updateState.message, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    else -> {}
                }
            }
            Spacer(Modifier.width(16.dp))
            Button(
                onClick = onCheckUpdates,
                enabled = updateState !is DesktopUpdateState.Checking && updateState !is DesktopUpdateState.Downloading,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Text(if (updateState is DesktopUpdateState.Checking) strings.checkingUpdates else strings.checkForUpdates, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun DefaultPdfAppCard(strings: DesktopStrings) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.setDefaultPdfApp, style = MaterialTheme.typography.titleMedium)
                }
                Text(strings.setDefaultPdfAppDesc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(
                onClick = { runCatching { ProcessBuilder("cmd.exe", "/c", "start", "ms-settings:defaultapps").start() } },
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                modifier = Modifier.height(38.dp)
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.openWindowsDefaultApps, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
internal fun BackupSettingsCard(
    backupNotice: String?,
    strings: DesktopStrings,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.backupSection, style = MaterialTheme.typography.titleMedium)
                }
                if (!backupNotice.isNullOrBlank()) {
                    Text(backupNotice, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onImportBackup, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.height(38.dp)) {
                    Text(strings.importBackup, style = MaterialTheme.typography.labelLarge)
                }
                Button(onClick = onExportBackup, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp), modifier = Modifier.height(38.dp)) {
                    Text(strings.exportBackup, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun PdfEngineInfoCard(strings: DesktopStrings) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (strings.isArabic) "محرك عرض PDF النشط" else "Active PDF engine",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = DesktopPdfBackendRegistry.activeEngineLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
