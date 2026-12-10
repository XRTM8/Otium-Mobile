package com.otium.lab.ui

import android.net.Uri
import android.os.Build
import android.text.format.Formatter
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
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.otium.lab.R
import com.otium.lab.core.database.BackupManager
import com.otium.lab.library.util.StorageCleanupHelper
import com.otium.lab.ui.components.UpdateBanner
import com.otium.lab.ui.settings.SettingsViewModel
import com.otium.lab.ui.settings.components.*
import com.otium.lab.ui.theme.ThemePreferences
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    themePreferences: ThemePreferences,
    isLandscape: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val updateState by viewModel.updateState.collectAsState()
    val cacheBytes by viewModel.cacheBytes.collectAsState()
    val importedBytes by viewModel.importedBytes.collectAsState()
    val scansBytes by viewModel.scansBytes.collectAsState()

    var pendingCleanupPreview by remember { mutableStateOf<StorageCleanupHelper.CleanupPreview?>(null) }
    var pendingRestorePair by remember { mutableStateOf<Pair<Uri, BackupManager.BackupSummary>?>(null) }
    var pendingInstallFile by remember { mutableStateOf<java.io.File?>(null) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val file = pendingInstallFile
                if (file != null && file.exists()) {
                    val canInstall = Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                        context.packageManager.canRequestPackageInstalls()
                    if (canInstall) {
                        pendingInstallFile = null
                        viewModel.installUpdate(file)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            viewModel.exportBackup(context, uri) { ok ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(if (ok) R.string.backup_export_success else R.string.backup_failed))
                }
            }
        }
    }
    val exportZipBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) {
            viewModel.exportZipBackup(context, uri) { ok ->
                scope.launch {
                    snackbarHostState.showSnackbar(context.getString(if (ok) R.string.backup_export_success else R.string.backup_failed))
                }
            }
        }
    }
    val importBackupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            viewModel.inspectBackup(context, uri) { res ->
                res.fold(
                    onSuccess = { summary -> pendingRestorePair = uri to summary },
                    onFailure = {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.backup_failed)) }
                    }
                )
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.autoCheckUpdatesIfNeeded()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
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
                onInstall = { file ->
                    val launched = viewModel.installUpdate(file)
                    if (!launched) pendingInstallFile = file
                },
                onRetry = { viewModel.checkForUpdates(silentOnNetworkError = false) },
                onDismiss = viewModel::cancelOrDismissUpdate
            )

            SettingsSectionLabel(text = stringResource(R.string.section_appearance))
            ThemeSelectionCard(themePreferences = themePreferences)
            LanguageSelectionCard(themePreferences = themePreferences)

            SettingsSectionLabel(text = stringResource(R.string.section_reading))
            ReadingPreferencesCard(themePreferences = themePreferences)
            BeamSyncCard()

            SettingsSectionLabel(text = stringResource(R.string.section_storage))
            StorageCacheCard(
                cacheBytes = cacheBytes,
                importedBytes = importedBytes,
                scansBytes = scansBytes,
                onClearCache = {
                    viewModel.clearCache {
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.cache_cleared_toast)) }
                    }
                },
                onCleanupImported = {
                    viewModel.previewCleanup(context) { preview ->
                        if (preview.unannotatedCount == 0 && preview.deadUriCount == 0) {
                            scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.cleanup_nothing_to_clean)) }
                        } else {
                            pendingCleanupPreview = preview
                        }
                    }
                }
            )
            BackupRestoreCard(
                onExportJsonBackup = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportBackupLauncher.launch("otium_backup_$dateStamp.json")
                },
                onExportZipBackup = {
                    val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    exportZipBackupLauncher.launch("otium_full_backup_$dateStamp.zip")
                },
                onImportBackup = { importBackupLauncher.launch(arrayOf("application/zip", "application/json", "*/*")) }
            )

            SettingsSectionLabel(text = stringResource(R.string.section_about))
            AboutOtiumCard(
                updateState = updateState,
                onCheckUpdates = { viewModel.checkForUpdates(silentOnNetworkError = false) }
            )

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    pendingCleanupPreview?.let { preview ->
        val sizeText = Formatter.formatShortFileSize(context, preview.unannotatedBytes)
        AlertDialog(
            onDismissRequest = { pendingCleanupPreview = null },
            title = { Text(stringResource(R.string.cleanup_confirm_title)) },
            text = { Text(stringResource(R.string.cleanup_confirm_body, preview.unannotatedCount, sizeText)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingCleanupPreview = null
                    viewModel.cleanupUnusedImported(context) { removed ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                context.resources.getQuantityString(R.plurals.cleanup_imported_plural, removed, removed)
                            )
                        }
                    }
                }) {
                    Text(stringResource(R.string.delete_action), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingCleanupPreview = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    pendingRestorePair?.let { (uri, summary) ->
        AlertDialog(
            onDismissRequest = { pendingRestorePair = null },
            title = { Text(stringResource(R.string.backup_restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.backup_restore_confirm_body,
                        summary.docsCount,
                        summary.highlightsCount,
                        summary.bookmarksCount,
                        summary.strokesCount
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestorePair = null
                    viewModel.importBackup(context, uri) { res ->
                        val msg = res.fold(
                            onSuccess = { count ->
                                context.resources.getQuantityString(R.plurals.backup_import_plural, count, count)
                            },
                            onFailure = { context.getString(R.string.backup_failed) }
                        )
                        scope.launch { snackbarHostState.showSnackbar(msg) }
                    }
                }) {
                    Text(stringResource(R.string.backup_restore_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestorePair = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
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
