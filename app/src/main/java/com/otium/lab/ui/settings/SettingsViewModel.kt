package com.otium.lab.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.otium.lab.library.DocumentStore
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

    private var updateJob: Job? = null
    private var hasAutoChecked = false

    init {
        refreshCacheSize()
    }

    fun refreshCacheSize() {
        viewModelScope.launch {
            _cacheBytes.value = withContext(Dispatchers.IO) { documentStore.getCacheUsageBytes() }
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
