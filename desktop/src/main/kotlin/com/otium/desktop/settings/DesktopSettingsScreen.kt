package com.otium.desktop.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.update.DesktopUpdateState
import com.otium.shared.theme.OtiumLanguageMode
import com.otium.shared.theme.OtiumThemeMode

@Composable
fun DesktopSettingsScreen(
    themeMode: OtiumThemeMode,
    languageMode: OtiumLanguageMode,
    currentVersion: String,
    updateState: DesktopUpdateState,
    strings: DesktopStrings,
    onThemeSelected: (OtiumThemeMode) -> Unit,
    onLanguageSelected: (OtiumLanguageMode) -> Unit,
    onCheckUpdates: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    backupNotice: String?,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 1160.dp)
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 32.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Text(
                text = strings.settingsTitle,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )

            // Theme Selection Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text(strings.themeSection, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        ThemeOptionCard(
                            label = strings.themeLight,
                            bgPreview = Color(0xFFFFFFFF),
                            surfacePreview = Color(0xFFF6F7F9),
                            accentPreview = Color(0xFF0A0A0A),
                            selected = themeMode == OtiumThemeMode.LIGHT,
                            onClick = { onThemeSelected(OtiumThemeMode.LIGHT) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionCard(
                            label = strings.themeCream,
                            bgPreview = Color(0xFFFBF7EE),
                            surfacePreview = Color(0xFFF4ECE0),
                            accentPreview = Color(0xFF0A0A0A),
                            selected = themeMode == OtiumThemeMode.CREAM,
                            onClick = { onThemeSelected(OtiumThemeMode.CREAM) },
                            modifier = Modifier.weight(1f)
                        )
                        ThemeOptionCard(
                            label = strings.themeAmoled,
                            bgPreview = Color(0xFF000000),
                            surfacePreview = Color(0xFF0E0F14),
                            accentPreview = Color(0xFFFFFFFF),
                            selected = themeMode == OtiumThemeMode.AMOLED,
                            onClick = { onThemeSelected(OtiumThemeMode.AMOLED) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Language Selection Card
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
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(strings.languageSection, style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilterChip(
                            selected = languageMode == OtiumLanguageMode.ARABIC,
                            onClick = { onLanguageSelected(OtiumLanguageMode.ARABIC) },
                            label = { Text(strings.langArabic) }
                        )
                        FilterChip(
                            selected = languageMode == OtiumLanguageMode.ENGLISH,
                            onClick = { onLanguageSelected(OtiumLanguageMode.ENGLISH) },
                            label = { Text(strings.langEnglish) }
                        )
                    }
                }
            }

            // Keyboard Shortcuts & About
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                val shortcuts = if (strings.isArabic) listOf(
                    "Ctrl+O" to "فتح ملف PDF",
                    "Ctrl+K" to "لوحة الأوامر",
                    "Ctrl+F" to "بحث داخل المستند",
                    "Ctrl+G" to "الانتقال إلى صفحة",
                    "Ctrl+P" to "طباعة المستند",
                    "Ctrl+W" to "إغلاق التبويب",
                    "Ctrl +/-" to "تكبير / تصغير",
                    "F11" to "وضع التركيز / ملء الشاشة"
                ) else listOf(
                    "Ctrl+O" to "Open PDF",
                    "Ctrl+K" to "Command Palette",
                    "Ctrl+F" to "Find in document",
                    "Ctrl+G" to "Go to page",
                    "Ctrl+P" to "Print document",
                    "Ctrl+W" to "Close tab",
                    "Ctrl +/-" to "Zoom in / out",
                    "F11" to "Focus / Fullscreen"
                )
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
                    Text(
                        strings.aboutDescription,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // In-App Updates Card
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
                        Text(
                            strings.currentVersionLabel(currentVersion),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        when (updateState) {
                            is DesktopUpdateState.UpToDate -> Text(
                                strings.upToDateLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            is DesktopUpdateState.Error -> Text(
                                updateState.message,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error
                            )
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

            // Default Windows PDF App Card (Windows only)
            if (System.getProperty("os.name").lowercase().contains("win")) {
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
                        Text(
                            strings.setDefaultPdfAppDesc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                ProcessBuilder("cmd.exe", "/c", "start", "ms-settings:defaultapps").start()
                            }
                        },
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

            // Cross-Device Backup Export/Import Card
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
                        OutlinedButton(
                            onClick = onImportBackup,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(strings.importBackup, style = MaterialTheme.typography.labelLarge)
                        }
                        Button(
                            onClick = onExportBackup,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(38.dp)
                        ) {
                            Text(strings.exportBackup, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Active PDF Engine Info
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
                        text = com.otium.desktop.pdf.DesktopPdfBackendRegistry.activeEngineLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp)
        )
    }
}

@Composable
private fun ThemeOptionCard(
    label: String,
    bgPreview: Color,
    surfacePreview: Color,
    accentPreview: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hoverSource = remember { MutableInteractionSource() }
    val hovered by hoverSource.collectIsHoveredAsState()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hovered && !selected) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = when {
                selected -> MaterialTheme.colorScheme.primary
                hovered -> MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = modifier.clip(RoundedCornerShape(16.dp)).hoverable(hoverSource).clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgPreview)
                    .padding(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(6.dp))
                            .background(surfacePreview)
                    )
                    Box(modifier = Modifier.size(16.dp).clip(CircleShape).background(accentPreview))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, style = MaterialTheme.typography.labelLarge)
                if (selected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
