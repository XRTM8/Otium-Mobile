package com.otium.lab.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.otium.lab.R
import com.otium.lab.core.database.BackupManager
import com.otium.lab.ui.components.UpdateBanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.otium.lab.ui.settings.SettingsViewModel
import com.otium.lab.ui.settings.components.*
import com.otium.lab.ui.theme.ThemePreferences

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    themePreferences: ThemePreferences,
    isLandscape: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val updateState by viewModel.updateState.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val importedBytes by viewModel.importedBytes.collectAsState()

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) { BackupManager.exportToUri(context, uri) }
                Toast.makeText(context, context.getString(if (ok) R.string.backup_export_success else R.string.backup_failed), Toast.LENGTH_SHORT).show()
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val res = withContext(Dispatchers.IO) { BackupManager.importFromUri(context, uri) }
                val msg = res.fold(
                    onSuccess = { count -> context.getString(R.string.backup_import_success, count) },
                    onFailure = { context.getString(R.string.backup_failed) }
                )
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshCacheSize()
        viewModel.autoCheckUpdatesIfNeeded()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = if (isLandscape) 32.dp else 20.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isLandscape) {
                Surface(
                    onClick = onBack,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back_to_library),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        UpdateBanner(
            updateState = updateState,
            onDownload = viewModel::downloadUpdate,
            onInstall = viewModel::installUpdate
        )

        SettingsSectionLabel(text = stringResource(R.string.section_appearance))
        ThemeSelectionCard(themePreferences = themePreferences)
        LanguageSelectionCard(themePreferences = themePreferences)

        SettingsSectionLabel(text = stringResource(R.string.section_reading))
        ReadingPreferencesCard(themePreferences = themePreferences)

        SettingsSectionLabel(text = stringResource(R.string.section_storage))
        StorageCacheCard(
            cacheBytes = cacheBytes,
            importedBytes = importedBytes,
            onClearCache = viewModel::clearCache,
            onCleanupImported = {
                viewModel.cleanupUnusedImported(context) { removedCount ->
                    Toast.makeText(context, context.getString(R.string.cleanup_imported_done, removedCount), Toast.LENGTH_SHORT).show()
                }
            }
        )
        BackupRestoreCard(
            onExportBackup = { exportBackupLauncher.launch("otium_backup.json") },
            onImportBackup = { importBackupLauncher.launch(arrayOf("application/json", "*/*")) }
        )

        SettingsSectionLabel(text = stringResource(R.string.section_about))
        AboutOtiumCard(
            updateState = updateState,
            onCheckUpdates = { viewModel.checkForUpdates(silentOnNetworkError = false) }
        )

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp)
    )
}
