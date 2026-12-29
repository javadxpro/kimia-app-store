package com.kimia.appstore.catalog

import android.content.Context
import android.os.Build
import com.kimia.appstore.data.CatalogEntry
import com.kimia.appstore.data.ReleaseChannel
import com.kimia.appstore.data.ReleaseInfo
import com.kimia.appstore.data.RegistryApp
import com.kimia.appstore.github.GitHubApi
import com.kimia.appstore.github.GitHubCache
import com.kimia.appstore.github.GitHubReleaseParser
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import org.json.JSONArray
import java.io.File

data class CatalogLoadResult(
    val entries: List<CatalogEntry>,
    val error: String? = null,
    val fromCache: Boolean = false,
)

class CatalogRepository(context: Context) {
    private val appContext = context.applicationContext
    private val registryLoader = RegistryLoader(appContext)
    private val cache = GitHubCache(File(appContext.filesDir, "github-cache"))
    private val github = GitHubApi(cache)
    private val deviceAbis: List<String> get() = Build.SUPPORTED_ABIS.toList()

    suspend fun load(registryUrl: String, forceRefresh: Boolean = false): CatalogLoadResult {
        val registry = registryLoader.load(registryUrl)
        if (registry.applications.isEmpty()) {
            return CatalogLoadResult(emptyList(), registry.error ?: "No applications in registry")
        }
        val cached = registry.applications.map { cachedEntry(it) }
        val fresh = cached.all { entry ->
            entry.release != null && cache.get("releases_${entry.app.repository}")?.let {
                System.currentTimeMillis() - it.timestamp < CACHE_FRESH_MS
            } == true
        }
        if (!forceRefresh && fresh) {
            return CatalogLoadResult(cached, fromCache = true, error = registry.error)
        }
        val refreshed = coroutineScope {
            val semaphore = Semaphore(2)
            cached.map { entry ->
                async {
                    semaphore.acquire()
                    try {
                        refreshEntry(entry.app, entry)
                    } finally {
                        semaphore.release()
                    }
                }
            }.awaitAll()
        }
        val registryWarning = registry.error
        val errors = refreshed.mapNotNull { it.error }.distinct()
        return CatalogLoadResult(
            entries = refreshed,
            error = (listOfNotNull(registryWarning) + errors).distinct().joinToString("; ").ifBlank { null },
            fromCache = refreshed.all { it.fromCache },
        )
    }

    suspend fun loadHistory(app: RegistryApp): List<com.kimia.appstore.data.ReleaseInfo> =
        github.releaseHistory(app.repository)

    fun cachedEntry(app: RegistryApp): CatalogEntry {
        val cached = cache.get("releases_${app.repository}") ?: return CatalogEntry(app, error = "No cached release")
        return runCatching {
            val history = GitHubReleaseParser.parseReleases(app.repository, JSONArray(cached.body))
            val release = GitHubReleaseParser.latestWithCompatibleAsset(history, app, deviceAbis)
            CatalogEntry(
                app = app,
                release = release,
                selectedAsset = release?.let { GitHubReleaseParser.compatibleAsset(it, app, deviceAbis) },
                history = history,
                fromCache = true,
                error = if (release == null && hasEligibleRelease(history, app)) "No compatible APK asset" else null,
            )
        }.getOrDefault(CatalogEntry(app, fromCache = true, error = "Cached release is invalid"))
    }

    fun clearCache() {
        cache.clear()
        File(appContext.filesDir, "application-registry.json").delete()
    }

    fun cacheSize(): Long = cache.size() + File(appContext.filesDir, "application-registry.json").let {
        if (it.isFile) it.length() else 0L
    }

    private suspend fun refreshEntry(app: RegistryApp, previous: CatalogEntry): CatalogEntry = try {
        val history = github.releaseHistory(app.repository)
        val release = GitHubReleaseParser.latestWithCompatibleAsset(history, app, deviceAbis)
        CatalogEntry(
            app = app,
            release = release,
            selectedAsset = release?.let { GitHubReleaseParser.compatibleAsset(it, app, deviceAbis) },
            history = history,
            fromCache = false,
            error = if (release == null && hasEligibleRelease(history, app)) "No compatible APK asset" else null,
        )
    } catch (error: Exception) {
        previous.copy(error = error.message ?: "Release unavailable", fromCache = true)
    }

    private fun hasEligibleRelease(history: List<ReleaseInfo>, app: RegistryApp): Boolean =
        history.any { !it.draft && (app.channel == ReleaseChannel.BETA || !it.prerelease) }

    private companion object {
        const val CACHE_FRESH_MS = 15 * 60 * 1000L
    }
}
