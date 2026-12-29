package com.kimia.appstore.github

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.nio.file.Files

class GitHubApiTest {
    private class FakeTransport : GitHubTransport {
        val responses = mutableListOf<TransportResponse>()
        val requests = mutableListOf<Pair<String, Map<String, String>>>()
        override fun get(url: String, headers: Map<String, String>): TransportResponse {
            requests.add(url to headers)
            val response = responses.removeAt(0)
            if (response.status == -1) throw IOException("offline")
            return response
        }
    }

    private fun response(status: Int, body: String = "[]", etag: String? = null) = TransportResponse(
        status,
        if (etag == null) emptyMap() else mapOf("etag" to etag, "x-ratelimit-remaining" to "49"),
        body,
    )

    @Test fun revalidatesWithEtagAndUsesNotModifiedCache() = runTest {
        val cache = GitHubCache(Files.createTempDirectory("kimia-api-cache").toFile())
        val transport = FakeTransport()
        transport.responses.add(response(200, "[{\"tag_name\":\"v1.0.0\",\"assets\":[]}]", "\"v1\""))
        transport.responses.add(response(304))
        val api = GitHubApi(cache, transport)
        assertEquals(1, api.releaseHistory("owner/repo").size)
        assertEquals(1, api.releaseHistory("owner/repo").size)
        assertEquals("\"v1\"", transport.requests[1].second["If-None-Match"])
        cache.clear()
    }

    @Test fun networkFailureFallsBackToCachedRelease() = runTest {
        val cache = GitHubCache(Files.createTempDirectory("kimia-offline-cache").toFile())
        val transport = FakeTransport()
        transport.responses.add(response(200, "[{\"tag_name\":\"v1.0.0\",\"assets\":[]}]"))
        transport.responses.add(response(-1))
        val api = GitHubApi(cache, transport)
        api.releaseHistory("owner/repo")
        assertEquals("v1.0.0", api.releaseHistory("owner/repo").single().tag)
        cache.clear()
    }

    @Test fun rateLimitWithoutCacheIsReported() = runTest {
        val cache = GitHubCache(Files.createTempDirectory("kimia-rate-cache").toFile())
        val transport = FakeTransport()
        transport.responses.add(TransportResponse(403, mapOf("x-ratelimit-reset" to "123"), "limited"))
        val api = GitHubApi(cache, transport)
        val error = runCatching { api.releaseHistory("owner/repo") }.exceptionOrNull()
        assertTrue(error is GitHubException)
        val gitHubError = error as GitHubException
        assertEquals(403, gitHubError.status)
        assertEquals(123L, gitHubError.resetEpochSeconds)
        cache.clear()
    }
}
