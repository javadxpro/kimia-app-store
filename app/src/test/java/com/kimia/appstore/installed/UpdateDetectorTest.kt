package com.kimia.appstore.installed

import com.kimia.appstore.data.CatalogEntry
import com.kimia.appstore.data.InstalledAppInfo
import com.kimia.appstore.data.ReleaseAsset
import com.kimia.appstore.data.ReleaseInfo
import com.kimia.appstore.data.RegistryApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class UpdateDetectorTest {
    private val app = RegistryApp("id", "App", "com.example.app", "owner", "repo", "Tools", "description")
    private val installed = InstalledAppInfo("com.example.app", "App", "1.0.0", 1, 0, 0, null, false, null)
    private val release = ReleaseInfo("owner/repo", "1.1.0", "1.1.0", "", Instant.now(), false, false, "https://github.com/owner/repo/releases", listOf(ReleaseAsset(1, "app.apk", 1, "https://example.com/app.apk")))

    @Test fun detectsOnlyNewerVersions() {
        val updates = UpdateDetector.findUpdates(listOf(CatalogEntry(app, release, release.assets.first())), listOf(installed))
        assertEquals(1, updates.size)
        assertEquals("1.1.0", updates.first().latestVersion)
        assertTrue(UpdateDetector.findUpdates(listOf(CatalogEntry(app, release.copy(tag = "1.0.0"), release.assets.first())), listOf(installed)).isEmpty())
    }

    @Test fun usesApkVersionWhenReleaseTagIsNotAVersion() {
        val probeApp = app.copy(versionName = "0.1-m1")
        val probeRelease = release.copy(tag = "m1-probe")
        val installedProbe = installed.copy(versionName = "0.1-m1")
        assertTrue(UpdateDetector.findUpdates(
            listOf(CatalogEntry(probeApp, probeRelease, probeRelease.assets.first())),
            listOf(installedProbe),
        ).isEmpty())
    }
}
