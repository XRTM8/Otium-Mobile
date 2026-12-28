package com.otium.desktop.settings

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.otium.desktop.i18n.DesktopStrings
import com.otium.desktop.settings.components.*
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
            ThemeSelectionCard(themeMode = themeMode, strings = strings, onThemeSelected = onThemeSelected)
            LanguageSelectionCard(languageMode = languageMode, strings = strings, onLanguageSelected = onLanguageSelected)
            ShortcutsAndAboutCard(strings = strings)
            UpdatesSettingsCard(
                currentVersion = currentVersion,
                updateState = updateState,
                strings = strings,
                onCheckUpdates = onCheckUpdates
            )
            if (System.getProperty("os.name").lowercase().contains("win")) {
                DefaultPdfAppCard(strings = strings)
            }
            BackupSettingsCard(
                backupNotice = backupNotice,
                strings = strings,
                onExportBackup = onExportBackup,
                onImportBackup = onImportBackup
            )
            PdfEngineInfoCard(strings = strings)
        }
        VerticalScrollbar(
            adapter = rememberScrollbarAdapter(scrollState),
            modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(end = 4.dp)
        )
    }
}
