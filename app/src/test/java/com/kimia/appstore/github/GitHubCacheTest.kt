package com.kimia.appstore.github

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

class GitHubCacheTest {
    @Test fun storesEtagAndSupportsClear() {
        val directory = Files.createTempDirectory("kimia-cache").toFile()
        val cache = GitHubCache(directory)
        cache.put("repos/owner/repo", "[]", "\"etag\"")
        assertEquals("[]", cache.get("repos/owner/repo")?.body)
        assertEquals("\"etag\"", cache.get("repos/owner/repo")?.etag)
        cache.clear()
        assertNull(cache.get("repos/owner/repo"))
        directory.deleteRecursively()
    }
}
