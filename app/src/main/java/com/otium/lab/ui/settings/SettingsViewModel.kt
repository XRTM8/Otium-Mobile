package com.otium.lab.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.otium.lab.core.database.BackupManager
import com.otium.lab.library.DocumentStore
import com.otium.lab.library.util.StorageCleanupHelper
import com.otium.lab.ui.theme.ThemePreferences
import com.otium.lab.update.UpdateInfo
import com.otium.lab.update.UpdateManager
import com.otium.lab.update.UpdateState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val documentStore: DocumentStore,
    private val updateManager: UpdateManager,
    private val themePreferences: ThemePreferences
) : ViewModel() {

    private val _updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val updateState: StateFlow<UpdateState> = _updateState.asStateFlow()

    private val _cacheBytes = MutableStateFlow(0L)
    val cacheBytes: StateFlow<Long> = _cacheBytes.asStateFlow()

    private val _importedBytes = MutableStateFlow(0L)
    val importedBytes: StateFlow<Long> = _importedBytes.asStateFlow()

    private val _scansBytes = MutableStateFlow(0L)
    val scansBytes: StateFlow<Long> = _scansBytes.asStateFlow()

    private var updateJob: Job? = null
    private var hasAutoChecked = false

    init {
        viewModelScope.launch {
            documentStore.changesTick.collect {
                refreshCacheSize()
            }
        }
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val (cache, imported, scans) = withContext(Dispatchers.IO) {
                Triple(
                    documentStore.getCacheUsageBytes(),
                    documentStore.getImportedUsageBytes(),
                    documentStore.getScansUsageBytes()
                )
            }
            _cacheBytes.value = cache
            _importedBytes.value = imported
            _scansBytes.value = scans
        }
    }

    fun clearCache(onDone: () -> Unit) {
        viewModelScope.launch {
            _cacheBytes.value = withContext(Dispatchers.IO) {
                documentStore.clearTemporaryCache()
                documentStore.getCacheUsageBytes()
            }
            onDone()
        }
    }

    fun previewCleanup(context: Context, onReady: (StorageCleanupHelper.CleanupPreview) -> Unit) {
        viewModelScope.launch {
            val preview = withContext(Dispatchers.IO) {
                StorageCleanupHelper.previewUnannotatedImportedAndDeadUris(context, documentStore)
            }
            onReady(preview)
        }
    }

    fun cleanupUnusedImported(context: Context, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageCleanupHelper.cleanupUnannotatedImportedAndDeadUris(context, documentStore)
            }
            refreshCacheSize()
            onDone(result.removedFiles + result.prunedDeadUris)
        }
    }

    fun exportBackup(context: Context, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { BackupManager.exportToUri(context, uri) }
            onDone(ok)
        }
    }

    fun exportZipBackup(context: Context, uri: Uri, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { BackupManager.exportZipToUri(context, uri) }
            onDone(ok)
        }
    }

    fun inspectBackup(context: Context, uri: Uri, onResult: (Result<BackupManager.BackupSummary>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { BackupManager.inspectUri(context, uri) }
            onResult(res)
        }
    }

    fun importBackup(context: Context, uri: Uri, onResult: (Result<Int>) -> Unit) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                BackupManager.importFromUri(context, uri).also {
                    if (it.isSuccess) documentStore.notifyChanged()
                }
            }
            onResult(res)
        }
    }

    fun autoCheckUpdatesIfNeeded() {
        if (hasAutoChecked || !themePreferences.autoCheckUpdates.value) return
        hasAutoChecked = true
        checkForUpdates(silentOnNetworkError = true)
    }

    fun checkForUpdates(silentOnNetworkError: Boolean = false) {
        if (_updateState.value is UpdateState.Downloading || _updateState.value is UpdateState.ReadyToInstall) return
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateManager.checkForUpdates(silentOnNetworkError = silentOnNetworkError).collect { state ->
                _updateState.value = state
            }
        }
    }

    fun downloadUpdate(update: UpdateInfo) {
        updateJob?.cancel()
        updateJob = viewModelScope.launch {
            updateManager.downloadUpdate(update).collect { state ->
                _updateState.value = state
            }
        }
    }

    fun cancelOrDismissUpdate() {
        updateJob?.cancel()
        updateJob = null
        _updateState.value = UpdateState.Idle
    }

    fun installUpdate(file: java.io.File): Boolean {
        return updateManager.installApk(file)
    }

    class Factory(
        private val documentStore: DocumentStore,
        private val updateManager: UpdateManager,
        private val themePreferences: ThemePreferences
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(documentStore, updateManager, themePreferences) as T
    }
}
