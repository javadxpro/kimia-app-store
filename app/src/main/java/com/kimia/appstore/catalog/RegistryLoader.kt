package com.kimia.appstore.catalog

import android.content.Context
import com.kimia.appstore.data.RegistryApp
import com.kimia.appstore.data.RegistryParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class RegistryLoadResult(
    val applications: List<RegistryApp>,
    val fromCache: Boolean = false,
    val error: String? = null,
)

class RegistryLoader(private val context: Context) {
    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "application-registry.json")

    suspend fun load(registryUrl: String): RegistryLoadResult = withContext(Dispatchers.IO) {
        val configured = registryUrl.trim()
        if (configured.isEmpty()) return@withContext loadBundled()
        if (!isHttps(configured)) return@withContext RegistryLoadResult(emptyList(), error = "Registry URL must use HTTPS")
        try {
            val text = fetch(configured)
            val apps = RegistryParser.parse(text)
            cacheFile.writeText(text)
            RegistryLoadResult(apps)
        } catch (networkError: Exception) {
            val cached = runCatching { RegistryParser.parse(cacheFile.readText()) }.getOrNull()
            if (cached != null) {
                RegistryLoadResult(cached, fromCache = true, error = networkError.message)
            } else {
                val bundled = runCatching { loadBundled() }.getOrNull()
                if (bundled != null && bundled.applications.isNotEmpty()) {
                    RegistryLoadResult(bundled.applications, fromCache = true, error = networkError.message)
                } else {
                    RegistryLoadResult(emptyList(), error = networkError.message ?: "Registry unavailable")
                }
            }
        }
    }

    private fun loadBundled(): RegistryLoadResult = try {
        val text = appContext.assets.open("registry.json").bufferedReader().use { it.readText() }
        RegistryLoadResult(RegistryParser.parse(text))
    } catch (error: Exception) {
        RegistryLoadResult(emptyList(), error = error.message ?: "Bundled registry unavailable")
    }

    private fun isHttps(value: String): Boolean = runCatching {
        URL(value).protocol.equals("https", ignoreCase = true) && URL(value).host.isNotBlank()
    }.getOrDefault(false)

    private fun fetch(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "KIMIA-App-Store/1.0")
        val status = connection.responseCode
        if (status !in 200..299) throw java.io.IOException("Registry returned HTTP $status")
        if (!connection.url.protocol.equals("https", ignoreCase = true)) {
            connection.disconnect()
            throw java.io.IOException("Registry redirect must remain HTTPS")
        }
        return connection.inputStream.bufferedReader().use { reader ->
            val builder = StringBuilder()
            val buffer = CharArray(8192)
            var count = 0
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                count += read
                if (count > 2_000_000) throw IllegalStateException("Registry response is too large")
                builder.append(buffer, 0, read)
            }
            builder.toString()
        }.also { connection.disconnect() }
    }
}
