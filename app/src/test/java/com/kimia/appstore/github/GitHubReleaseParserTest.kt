package com.kimia.appstore.github

import com.kimia.appstore.data.ReleaseChannel
import com.kimia.appstore.data.ReleaseAsset
import com.kimia.appstore.data.RegistryApp
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GitHubReleaseParserTest {
    private fun release(tag: String, prerelease: Boolean = false, assets: JSONArray = JSONArray()): JSONObject = JSONObject()
        .put("tag_name", tag)
        .put("name", tag)
        .put("body", "notes")
        .put("published_at", "2026-01-02T03:04:05Z")
        .put("prerelease", prerelease)
        .put("draft", false)
        .put("html_url", "https://github.com/owner/repo/releases/tag/$tag")
        .put("assets", assets)

    @Test
    fun parsesReleaseMetadataAndDirectAssetUrl() {
        val assets = JSONArray().put(JSONObject()
            .put("id", 42L).put("name", "app-arm64-v8a.apk").put("size", 1234L)
            .put("browser_download_url", "https://github.com/owner/repo/releases/download/v1/app-arm64-v8a.apk"))
        val parsed = GitHubReleaseParser.parseRelease("owner/repo", release("v1.2.0", assets = assets))
        assertEquals("v1.2.0", parsed.tag)
        assertEquals(Instant.parse("2026-01-02T03:04:05Z"), parsed.publishedAt)
        assertEquals("https://github.com/owner/repo/releases/download/v1/app-arm64-v8a.apk", parsed.assets.single().downloadUrl)
        assertEquals(1234L, parsed.assets.single().size)
    }

    @Test
    fun stableChannelSkipsPrereleasesAndBetaIncludesThem() {
        val releases = GitHubReleaseParser.parseReleases("owner/repo", JSONArray()
            .put(release("v1.0.0"))
            .put(release("v2.0.0-beta", prerelease = true)))
        assertEquals("v1.0.0", GitHubReleaseParser.latest(releases, ReleaseChannel.STABLE)?.tag)
        assertEquals("v2.0.0-beta", GitHubReleaseParser.latest(releases, ReleaseChannel.BETA)?.tag)
    }

    @Test
    fun rejectsNonHttpsAssets() {
        val assets = JSONArray().put(JSONObject().put("name", "bad.apk").put("browser_download_url", "http://example.com/bad.apk"))
        assertTrue(GitHubReleaseParser.parseRelease("owner/repo", release("v1", assets = assets)).assets.isEmpty())
    }

    @Test
    fun noReleasesReturnsNull() {
        assertNull(GitHubReleaseParser.latest(emptyList(), ReleaseChannel.STABLE))
    }

    @Test
    fun selectsNewestReleaseWithCompatibleApkAndExactAsset() {
        val releases = GitHubReleaseParser.parseReleases("owner/repo", JSONArray()
            .put(release("v2", assets = JSONArray().put(JSONObject()
                .put("name", "notes.txt")
                .put("browser_download_url", "https://example.com/notes.txt"))))
            .put(release("v1", assets = JSONArray()
                .put(JSONObject().put("name", "Other.apk").put("browser_download_url", "https://example.com/Other.apk"))
                .put(JSONObject().put("name", "Wanted.apk").put("browser_download_url", "https://example.com/Wanted.apk")))))
        val app = RegistryApp(
            id = "wanted", name = "Wanted", packageName = "com.example.wanted",
            owner = "owner", repo = "repo", category = "Tools", description = "",
            assetName = "Wanted.apk",
        )
        assertEquals("v1", GitHubReleaseParser.latestWithCompatibleAsset(releases, app, listOf("arm64-v8a"))?.tag)
    }
}
