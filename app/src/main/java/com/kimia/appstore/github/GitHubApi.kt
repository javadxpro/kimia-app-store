package com.kimia.appstore.github

import com.kimia.appstore.data.ReleaseChannel
import com.kimia.appstore.data.ReleaseInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class TransportResponse(
    val status: Int,
    val headers: Map<String, String>,
    val body: String,
)

interface GitHubTransport {
    fun get(url: String, headers: Map<String, String>): TransportResponse
}

class HttpGitHubTransport : GitHubTransport {
    override fun get(url: String, headers: Map<String, String>): TransportResponse {
        if (!URL(url).protocol.equals("https", ignoreCase = true)) {
            throw IOException("GitHub API requires HTTPS")
        }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 20_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "KIMIA-App-Store/1.0")
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        headers.forEach(connection::setRequestProperty)
        val status = connection.responseCode
        if (!connection.url.protocol.equals("https", ignoreCase = true)) {
            connection.disconnect()
            throw IOException("GitHub API redirect must remain HTTPS")
        }
        val stream = if (status in 200..399) connection.inputStream else connection.errorStream
        val body = stream?.bufferedReader()?.use { reader ->
            val output = StringBuilder()
            val buffer = CharArray(8192)
            var count = 0
            while (true) {
                val read = reader.read(buffer)
                if (read < 0) break
                count += read
                if (count > 5_000_000) throw IOException("GitHub response is too large")
                output.append(buffer, 0, read)
            }
            output.toString()
        }.orEmpty()
        val responseHeaders = connection.headerFields.mapNotNull { (key, values) ->
            key?.let { it.lowercase(Locale.ROOT) to values.firstOrNull().orEmpty() }
        }.toMap()
        connection.disconnect()
        return TransportResponse(status, responseHeaders, body)
    }
}

data class RateLimitInfo(
    val remaining: Int = -1,
    val resetEpochSeconds: Long = 0L,
    val limited: Boolean = false,
)

class GitHubException(message: String, val status: Int = 0, val resetEpochSeconds: Long = 0L) : Exception(message)

data class ApiResult(val body: String, val fromCache: Boolean = false, val warning: String? = null)

class GitHubApi(
    private val cache: GitHubCache,
    private val transport: GitHubTransport = HttpGitHubTransport(),
) {
    private val _rateLimit = MutableStateFlow(RateLimitInfo())
    val rateLimit: StateFlow<RateLimitInfo> = _rateLimit.asStateFlow()

    suspend fun latestRelease(repository: String, channel: ReleaseChannel): ReleaseInfo? = withContext(Dispatchers.IO) {
        val releases = releaseHistory(repository)
        GitHubReleaseParser.latest(releases, channel)
    }

    suspend fun releaseHistory(repository: String): List<ReleaseInfo> = withContext(Dispatchers.IO) {
        validateRepository(repository)
        val result = request("repos/$repository/releases?per_page=30", "releases_$repository")
        GitHubReleaseParser.parseReleases(repository, JSONArray(result.body))
    }

    suspend fun rateLimit(): RateLimitInfo = withContext(Dispatchers.IO) {
        val result = request("rate_limit", "rate_limit")
        val json = org.json.JSONObject(result.body)
        val resources = json.optJSONObject("resources")?.optJSONObject("core")
        val info = RateLimitInfo(
            remaining = resources?.optInt("remaining", -1) ?: -1,
            resetEpochSeconds = resources?.optLong("reset", 0L) ?: 0L,
        )
        _rateLimit.value = info
        info
    }

    private fun request(path: String, cacheKey: String): ApiResult {
        val cached = cache.get(cacheKey)
        val headers = mutableMapOf<String, String>()
        cached?.etag?.let { headers["If-None-Match"] = it }
        try {
            val response = transport.get("https://api.github.com/$path", headers)
            updateRateLimit(response)
            when (response.status) {
                HttpURLConnection.HTTP_OK -> {
                    cache.put(cacheKey, response.body, response.headers["etag"])
                    return ApiResult(response.body)
                }
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    if (cached != null) return ApiResult(cached.body, fromCache = true)
                    throw GitHubException("GitHub returned 304 without a cached response", 304)
                }
                HttpURLConnection.HTTP_FORBIDDEN, 429 -> {
                    val reset = response.headers["x-ratelimit-reset"]?.toLongOrNull() ?: 0L
                    _rateLimit.value = _rateLimit.value.copy(
                        remaining = response.headers["x-ratelimit-remaining"]?.toIntOrNull() ?: 0,
                        resetEpochSeconds = reset,
                        limited = true,
                    )
                    cached?.let { return ApiResult(it.body, fromCache = true, warning = "GitHub API rate limit reached") }
                    throw GitHubException(
                        "GitHub API rate limit reached${if (reset > 0) "; reset at $reset" else ""}",
                        response.status,
                        reset,
                    )
                }
                HttpURLConnection.HTTP_NOT_FOUND -> throw GitHubException("Repository or release was not found", 404)
                else -> {
                    cached?.let { return ApiResult(it.body, fromCache = true, warning = "GitHub returned ${response.status}") }
                    throw GitHubException("GitHub request failed (${response.status})", response.status)
                }
            }
        } catch (error: GitHubException) {
            throw error
        } catch (error: Exception) {
            if (cached != null) {
                return ApiResult(cached.body, fromCache = true, warning = error.message ?: "Network unavailable")
            }
            throw GitHubException(error.message ?: "Network unavailable")
        }
    }

    private fun updateRateLimit(response: TransportResponse) {
        val remaining = response.headers["x-ratelimit-remaining"]?.toIntOrNull()
        val reset = response.headers["x-ratelimit-reset"]?.toLongOrNull()
        if (remaining != null || reset != null) {
            _rateLimit.value = RateLimitInfo(
                remaining = remaining ?: _rateLimit.value.remaining,
                resetEpochSeconds = reset ?: _rateLimit.value.resetEpochSeconds,
                limited = response.status == 403 || response.status == 429,
            )
        }
    }

    private fun validateRepository(repository: String) {
        if (!repository.matches(Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$"))) {
            throw GitHubException("Invalid GitHub repository")
        }
    }
}
