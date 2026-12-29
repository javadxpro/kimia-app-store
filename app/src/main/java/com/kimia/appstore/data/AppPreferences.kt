package com.kimia.appstore.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("kimia_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(readSettings())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    @Synchronized
    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putString(KEY_LANGUAGE, next.language)
            .putString(KEY_THEME, next.theme.name)
            .putString(KEY_ACCENT, next.accent.name)
            .putString(KEY_INSTALLATION_METHOD, next.installationMethod.name)
            .putString(KEY_DOWNLOAD_LOCATION, next.downloadLocation.name)
            .putBoolean(KEY_AUTOMATIC_UPDATES, next.automaticUpdates)
            .putString(KEY_REGISTRY_URL, next.registryUrl)
            .apply()
        _settings.value = next
    }

    fun isRootAccessGranted(): Boolean = prefs.getBoolean(KEY_ROOT_GRANTED, false)

    fun setRootAccessGranted(granted: Boolean) {
        prefs.edit().putBoolean(KEY_ROOT_GRANTED, granted).apply()
    }

    fun readUpdateHistory(): List<UpdateRecord> {
        val raw = prefs.getString(KEY_UPDATE_HISTORY, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.getJSONObject(i)
                    add(
                        UpdateRecord(
                            packageName = item.getString("packageName"),
                            fromVersion = item.optString("fromVersion"),
                            toVersion = item.getString("toVersion"),
                            checkedAt = item.optLong("checkedAt"),
                            status = item.optString("status", "AVAILABLE"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addUpdateRecord(record: UpdateRecord) {
        val history = (readUpdateHistory() + record).takeLast(100)
        val array = JSONArray()
        history.forEach { item ->
            array.put(
                JSONObject()
                    .put("packageName", item.packageName)
                    .put("fromVersion", item.fromVersion)
                    .put("toVersion", item.toVersion)
                    .put("checkedAt", item.checkedAt)
                    .put("status", item.status)
            )
        }
        prefs.edit().putString(KEY_UPDATE_HISTORY, array.toString()).apply()
    }

    fun clearUpdateHistory() = prefs.edit().remove(KEY_UPDATE_HISTORY).apply()

    private fun readSettings(): AppSettings = AppSettings(
        language = prefs.getString(KEY_LANGUAGE, "en") ?: "en",
        theme = enumValue(KEY_THEME, ThemeMode.SYSTEM),
        accent = enumValue(KEY_ACCENT, AccentColor.PURPLE),
        installationMethod = enumValue(KEY_INSTALLATION_METHOD, InstallationMethod.AUTOMATIC),
        downloadLocation = enumValue(KEY_DOWNLOAD_LOCATION, DownloadLocation.APP_PRIVATE),
        automaticUpdates = prefs.getBoolean(KEY_AUTOMATIC_UPDATES, true),
        registryUrl = prefs.getString(KEY_REGISTRY_URL, "") ?: "",
    )

    private inline fun <reified T : Enum<T>> enumValue(key: String, default: T): T {
        val value = prefs.getString(key, default.name) ?: return default
        return runCatching { java.lang.Enum.valueOf(T::class.java, value) }.getOrDefault(default)
    }

    private companion object {
        const val KEY_LANGUAGE = "language"
        const val KEY_THEME = "theme"
        const val KEY_ACCENT = "accent"
        const val KEY_INSTALLATION_METHOD = "installation_method"
        const val KEY_DOWNLOAD_LOCATION = "download_location"
        const val KEY_AUTOMATIC_UPDATES = "automatic_updates"
        const val KEY_REGISTRY_URL = "registry_url"
        const val KEY_ROOT_GRANTED = "root_access_granted"
        const val KEY_UPDATE_HISTORY = "update_history"
    }
}
