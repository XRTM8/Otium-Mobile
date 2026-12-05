package com.otium.desktop.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp)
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(strings.themeSection, style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    ThemeOptionCard(
                        label = strings.themeLight,
                        bgPreview = Color(0xFFFFFFFF),
                        accentPreview = Color(0xFF72142B),
                        selected = themeMode == OtiumThemeMode.LIGHT,
                        onClick = { onThemeSelected(OtiumThemeMode.LIGHT) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOptionCard(
                        label = strings.themeCream,
                        bgPreview = Color(0xFFFBF7EE),
                        accentPreview = Color(0xFF72142B),
                        selected = themeMode == OtiumThemeMode.CREAM,
                        onClick = { onThemeSelected(OtiumThemeMode.CREAM) },
                        modifier = Modifier.weight(1f)
                    )
                    ThemeOptionCard(
                        label = strings.themeAmoled,
                        bgPreview = Color(0xFF000000),
                        accentPreview = Color(0xFFB91C47),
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Translate, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.languageSection, style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(strings.shortcutsTitle, style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    strings.shortcutsBody,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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

                Button(
                    onClick = onCheckUpdates,
                    enabled = updateState !is DesktopUpdateState.Checking && updateState !is DesktopUpdateState.Downloading
                ) {
                    Text(if (updateState is DesktopUpdateState.Checking) strings.checkingUpdates else strings.checkForUpdates)
                }
            }
        }
    }
}

@Composable
private fun ThemeOptionCard(
    label: String,
    bgPreview: Color,
    accentPreview: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(bgPreview),
                    contentAlignment = Alignment.Center
                ) {
                    Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(accentPreview))
                }
                Text(label, style = MaterialTheme.typography.labelLarge)
            }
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
