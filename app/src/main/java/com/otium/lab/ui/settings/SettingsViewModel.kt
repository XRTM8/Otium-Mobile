package com.otium.lab.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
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

    private var updateJob: Job? = null
    private var hasAutoChecked = false

    init {
        refreshCacheSize()
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            val (cache, imported) = withContext(Dispatchers.IO) {
                documentStore.getCacheUsageBytes() to documentStore.getImportedUsageBytes()
            }
            _cacheBytes.value = cache
            _importedBytes.value = imported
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

    fun cleanupUnusedImported(context: Context, onDone: (Int) -> Unit) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                StorageCleanupHelper.cleanupUnannotatedImportedAndDeadUris(context, documentStore)
            }
            refreshCacheSize()
            onDone(result.removedFiles + result.prunedDeadUris)
        }
    }

    fun autoCheckUpdatesIfNeeded() {
        if (hasAutoChecked || !themePreferences.autoCheckUpdates.value) return
        hasAutoChecked = true
        checkForUpdates(silentOnNetworkError = true)
    }

    fun checkForUpdates(silentOnNetworkError: Boolean = false) {
        if (_updateState.value is UpdateState.Downloading) return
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

    fun installUpdate(file: java.io.File) {
        updateManager.installApk(file)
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
