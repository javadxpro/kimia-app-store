package com.kimia.appstore.github

import com.kimia.appstore.apk.ApkAssetSelector
import com.kimia.appstore.data.ReleaseAsset
import com.kimia.appstore.data.ReleaseChannel
import com.kimia.appstore.data.ReleaseInfo
import com.kimia.appstore.data.RegistryApp
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

object GitHubReleaseParser {
    fun parseRelease(repository: String, json: JSONObject): ReleaseInfo {
        val assetsJson = json.optJSONArray("assets") ?: JSONArray()
        val assets = buildList {
            for (i in 0 until assetsJson.length()) {
                val asset = assetsJson.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.isBlank() || !url.startsWith("https://")) continue
                add(
                    ReleaseAsset(
                        id = asset.optLong("id"),
                        name = name,
                        size = asset.optLong("size"),
                        downloadUrl = url,
                        contentType = asset.optString("content_type", null),
                    )
                )
            }
        }
        val published = json.optString("published_at", null)
        val created = json.optString("created_at", null)
        return ReleaseInfo(
            repository = repository,
            tag = json.optString("tag_name", json.optString("name", "unknown")),
            name = json.optString("name", json.optString("tag_name", "Release")),
            body = json.optString("body", ""),
            publishedAt = runCatching { Instant.parse(published ?: created) }.getOrNull(),
            prerelease = json.optBoolean("prerelease", false),
            draft = json.optBoolean("draft", false),
            htmlUrl = json.optString("html_url", "https://github.com/$repository/releases"),
            assets = assets,
        )
    }

    fun parseReleases(repository: String, json: JSONArray): List<ReleaseInfo> = buildList {
        for (i in 0 until json.length()) {
            val item = json.optJSONObject(i) ?: continue
            add(parseRelease(repository, item))
        }
    }.sortedWith(compareByDescending<ReleaseInfo> { it.publishedAt?.toEpochMilli() ?: 0L }
        .thenByDescending { it.tag })

    fun latest(releases: List<ReleaseInfo>, channel: ReleaseChannel): ReleaseInfo? =
        orderedReleases(releases, channel).firstOrNull()

    /** Selects the newest eligible release that actually has a compatible APK. */
    fun latestWithCompatibleAsset(
        releases: List<ReleaseInfo>,
        app: RegistryApp,
        deviceAbis: List<String>,
    ): ReleaseInfo? = orderedReleases(releases, app.channel)
        .firstOrNull { compatibleAsset(it, app, deviceAbis) != null }

    private fun orderedReleases(releases: List<ReleaseInfo>, channel: ReleaseChannel) =
        releases.asSequence()
            .filter { !it.draft && (channel == ReleaseChannel.BETA || !it.prerelease) }
            .sortedWith(compareByDescending<ReleaseInfo> { it.publishedAt?.toEpochMilli() ?: 0L }
                .thenByDescending { it.tag })

    fun compatibleAsset(release: ReleaseInfo, app: RegistryApp, deviceAbis: List<String>) =
        ApkAssetSelector.selectBest(release.assets, app.supportedAbis, deviceAbis, app.assetName)
}
