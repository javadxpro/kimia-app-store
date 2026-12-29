package com.kimia.appstore.apk

import com.kimia.appstore.data.ReleaseAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ApkAssetSelectorTest {
    private fun asset(name: String) = ReleaseAsset(1, name, 100, "https://example.com/$name")

    @Test
    fun selectsBestDeviceArchitecture() {
        val assets = listOf(asset("app-x86.apk"), asset("app-arm64-v8a.apk"), asset("app-universal.apk"))
        assertEquals("app-arm64-v8a.apk", ApkAssetSelector.selectBest(assets, listOf("arm64-v8a"), listOf("arm64-v8a"))?.name)
    }

    @Test
    fun rejectsSplitAndNonApkPackages() {
        val assets = listOf(asset("app.apks"), asset("app-split-arm64.apk"), asset("app.zip"))
        assertNull(ApkAssetSelector.selectBest(assets, listOf("arm64-v8a"), listOf("arm64-v8a")))
    }

    @Test
    fun universalApkIsCompatibleWhenNoAbiIsNamed() {
        assertEquals("app.apk", ApkAssetSelector.selectBest(listOf(asset("app.apk")), listOf("arm64-v8a"), listOf("x86_64"))?.name)
    }

    @Test
    fun detectsAbiWithoutConfusingArmAndArm64() {
        assertEquals("arm64-v8a", ApkAssetSelector.detectAbi("app-arm64.apk"))
        assertEquals("x86_64", ApkAssetSelector.detectAbi("app-x86_64.apk"))
        assertNull(ApkAssetSelector.detectAbi("app-universal.apk"))
    }

    @Test
    fun exactAssetNameSelectsTheRequestedApplication() {
        val assets = listOf(asset("JXP-Manager.apk"), asset("JXP-Benchmark.apk"))
        assertEquals(
            "JXP-Benchmark.apk",
            ApkAssetSelector.selectBest(assets, emptyList(), listOf("arm64-v8a"), "JXP-Benchmark.apk")?.name,
        )
    }
}
