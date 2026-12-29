package com.kimia.appstore.apk

import com.kimia.appstore.data.ReleaseAsset
import java.util.Locale

object ApkAssetSelector {
    private val abiNames = listOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86")

    fun compatibleAssets(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String>,
        deviceAbis: List<String>,
        assetName: String? = null,
    ): List<ReleaseAsset> = assets.filter { asset ->
        if (assetName != null && asset.name != assetName) return@filter false
        val name = asset.name.lowercase(Locale.ROOT)
        if (!name.endsWith(".apk") || name.contains("split") || name.contains(".apks") || name.contains(".xapk")) {
            return@filter false
        }
        val abi = detectAbi(name)
        val registryCompatible = supportedAbis.isEmpty() || abi == null || abi in supportedAbis
        val deviceCompatible = deviceAbis.isEmpty() || abi == null || abi in deviceAbis
        registryCompatible && deviceCompatible
    }.sortedWith(compareByDescending<ReleaseAsset> { score(it.name, supportedAbis, deviceAbis) }
        .thenByDescending { it.size })

    fun selectBest(
        assets: List<ReleaseAsset>,
        supportedAbis: List<String>,
        deviceAbis: List<String>,
        assetName: String? = null,
    ): ReleaseAsset? = compatibleAssets(assets, supportedAbis, deviceAbis, assetName).firstOrNull()

    fun detectAbi(fileName: String): String? {
        val name = fileName.lowercase(Locale.ROOT)
        return when {
            name.contains("arm64-v8a") || name.contains("aarch64") || name.contains("arm64") -> "arm64-v8a"
            name.contains("armeabi-v7a") || name.contains("armv7") || name.contains("arm-v7") -> "armeabi-v7a"
            name.contains("x86_64") || name.contains("x86-64") || name.contains("x64") -> "x86_64"
            name.contains("x86") || name.contains("i386") || name.contains("i686") -> "x86"
            else -> null
        }
    }

    private fun score(name: String, supportedAbis: List<String>, deviceAbis: List<String>): Int {
        val abi = detectAbi(name) ?: return 1
        var value = 0
        if (abi in deviceAbis) value += 4
        if (abi in supportedAbis) value += 2
        if (name.contains("universal") || name.contains("fat")) value += 1
        return value
    }
}
