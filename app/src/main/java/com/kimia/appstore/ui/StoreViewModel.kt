package com.kimia.appstore.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kimia.appstore.KimiaApplication
import com.kimia.appstore.data.AppSettings
import com.kimia.appstore.data.CatalogEntry
import com.kimia.appstore.data.DownloadItem
import com.kimia.appstore.data.InstallResult
import com.kimia.appstore.data.InstalledAppInfo
import com.kimia.appstore.data.RegistryApp
import com.kimia.appstore.data.ReleaseInfo
import com.kimia.appstore.data.ReleaseAsset
import com.kimia.appstore.data.StorageInfo
import com.kimia.appstore.data.UpdateInfo
import com.kimia.appstore.install.root.RootStatus as RootInstallationStatus
import com.kimia.appstore.util.LocaleManager
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface StoreEvent {
    data class Message(val text: String) : StoreEvent
    data class Error(val text: String) : StoreEvent
}

class StoreViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as KimiaApplication).container
    private val _entries = MutableStateFlow<List<CatalogEntry>>(emptyList())
    val entries: StateFlow<List<CatalogEntry>> = _entries.asStateFlow()
    private val _installed = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installed: StateFlow<List<InstalledAppInfo>> = _installed.asStateFlow()
    private val _updates = MutableStateFlow<List<UpdateInfo>>(emptyList())
    val updates: StateFlow<List<UpdateInfo>> = _updates.asStateFlow()
    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()
    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _rootStatus = MutableStateFlow(RootInstallationStatus(false, container.preferences.isRootAccessGranted()))
    val rootStatus: StateFlow<RootInstallationStatus> = _rootStatus.asStateFlow()
    private val _events = MutableSharedFlow<StoreEvent>()
    val events: SharedFlow<StoreEvent> = _events.asSharedFlow()
    private val _installResults = MutableSharedFlow<InstallResult>()
    val installResults: SharedFlow<InstallResult> = _installResults.asSharedFlow()
    val downloads: StateFlow<List<DownloadItem>> = container.downloads.items
    val settings: StateFlow<AppSettings> = container.preferences.settings

    init {
        viewModelScope.launch {
            refreshRootStatus()
            loadCatalog()
        }
    }

    fun loadCatalog(force: Boolean = false) {
        if (_loading.value && !force) return
        viewModelScope.launch {
            _loading.value = true
            _error.value = null
            try {
                val result = container.catalog.load(settings.value.registryUrl, force)
                _entries.value = result.entries
                _error.value = result.error
                _updates.value = com.kimia.appstore.installed.UpdateDetector.findUpdates(result.entries, _installed.value)
                refreshInstalled()
            } catch (error: Exception) {
                _error.value = error.message ?: "Unable to load catalog"
            } finally {
                _loading.value = false
            }
        }
    }

    fun refreshInstalled() {
        viewModelScope.launch {
            val packageNames = _entries.value.map { it.app.packageName }.filter { it.isNotBlank() }.toSet()
            _installed.value = container.installed.refresh(packageNames)
            _updates.value = com.kimia.appstore.installed.UpdateDetector.findUpdates(_entries.value, _installed.value)
        }
    }

    fun checkUpdates() {
        if (_checking.value) return
        viewModelScope.launch {
            _checking.value = true
            try {
                _updates.value = container.updates.checkAll(notify = true)
                // The update check populates the same fresh cache used by the catalog.
                val result = container.catalog.load(settings.value.registryUrl)
                _entries.value = result.entries
                _error.value = result.error
            } catch (error: Exception) {
                _error.value = error.message ?: "Update check failed"
                _events.emit(StoreEvent.Error(_error.value ?: "Update check failed"))
            } finally {
                _checking.value = false
                refreshInstalled()
            }
        }
    }

    fun loadHistory(appId: String) {
        val app = _entries.value.firstOrNull { it.app.id == appId }?.app ?: return
        viewModelScope.launch {
            try {
                val history = container.catalog.loadHistory(app)
                _entries.update { current -> current.map { if (it.app.id == appId) it.copy(history = history) else it } }
            } catch (error: Exception) {
                _events.emit(StoreEvent.Error(error.message ?: "Release history unavailable"))
            }
        }
    }

    fun download(app: RegistryApp, release: ReleaseInfo, asset: ReleaseAsset) {
        try {
            container.downloads.enqueue(app, release.tag, asset, settings.value.downloadLocation)
            viewModelScope.launch { _events.emit(StoreEvent.Message("Download started")) }
        } catch (error: Exception) {
            viewModelScope.launch { _events.emit(StoreEvent.Error(error.message ?: "Download could not be started")) }
        }
    }

    fun pauseDownload(id: Long) = container.downloads.pause(id)
    fun resumeDownload(id: Long) = container.downloads.resume(id)
    fun retryDownload(id: Long) = container.downloads.retry(id)
    fun cancelDownload(id: Long) = container.downloads.cancel(id)
    fun deleteDownload(id: Long) = container.downloads.delete(id)

    fun install(apk: File, entry: CatalogEntry) {
        val release = entry.release ?: return
        val installedApp = _installed.value.firstOrNull { it.packageName == entry.app.packageName }
        viewModelScope.launch {
            container.installation.install(apk, entry.app, release, installedApp) { result ->
                _installResults.tryEmit(result)
                if (result.status == com.kimia.appstore.data.InstallStatus.SUCCESS) refreshInstalled()
            }
        }
    }

    fun installDownload(download: DownloadItem) {
        val entry = _entries.value.firstOrNull { it.app.id == download.appId && it.release?.tag == download.version } ?: return
        install(File(download.filePath), entry)
    }

    fun launchApp(packageName: String) {
        if (!container.installed.launch(packageName)) {
            viewModelScope.launch { _events.emit(StoreEvent.Error("Application cannot be launched")) }
        }
    }

    fun openAppSettings(packageName: String) {
        container.installed.openSettings(packageName)
    }

    fun uninstall(packageName: String) {
        container.installation.uninstall(packageName) { result ->
            _installResults.tryEmit(result)
            if (result.status == com.kimia.appstore.data.InstallStatus.SUCCESS) refreshInstalled()
        }
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) {
        val old = settings.value
        val new = transform(old)
        container.preferences.update { new }
        if (old.language != new.language) LocaleManager.apply(new.language)
        if (old.automaticUpdates != new.automaticUpdates) container.updates.scheduleIfEnabled()
    }

    fun saveRegistry(url: String) {
        updateSettings { it.copy(registryUrl = url.trim()) }
        loadCatalog(force = true)
    }

    fun clearCache() {
        container.catalog.clearCache()
        viewModelScope.launch { _events.emit(StoreEvent.Message("GitHub cache cleared")) }
    }

    fun storageInfo(): StorageInfo? = container.installed.storageInfo()
    fun updateHistory() = container.preferences.readUpdateHistory()

    fun refreshRootStatus() {
        viewModelScope.launch {
            _rootStatus.value = withContext(kotlinx.coroutines.Dispatchers.IO) { container.installation.rootStatus() }
        }
    }
}

class StoreViewModelFactory(private val application: Application) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(StoreViewModel::class.java)) return StoreViewModel(application) as T
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
