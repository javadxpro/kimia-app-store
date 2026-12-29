package com.kimia.appstore.installed

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.app.usage.StorageStatsManager
import android.os.Process
import android.os.storage.StorageManager
import com.kimia.appstore.data.InstalledAppInfo
import com.kimia.appstore.data.StorageInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File

class InstalledAppRepository(context: Context) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val _installed = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    val installed: StateFlow<List<InstalledAppInfo>> = _installed.asStateFlow()

    suspend fun refresh(packageNames: Set<String> = CatalogPackageNames.names): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val knownPackages = packageNames
        val result = knownPackages.mapNotNull { packageName ->
            runCatching { readPackage(packageName) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
        _installed.value = result
        result
    }

    fun readPackage(packageName: String): InstalledAppInfo? = runCatching {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, flags)
        }
        val application = info.applicationInfo
        InstalledAppInfo(
            packageName = info.packageName,
            name = application?.loadLabel(packageManager)?.toString() ?: info.packageName,
            versionName = info.versionName ?: "unknown",
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong(),
            firstInstallTime = info.firstInstallTime,
            lastUpdateTime = info.lastUpdateTime,
            sourceDir = application?.sourceDir,
            isSystemApp = application != null && (application.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0,
            signerSha256 = readSigner(info),
            storageBytes = readStorage(packageName),
        )
    }.getOrNull()

    fun storageInfo(): StorageInfo? = runCatching {
        val path = android.os.Environment.getDataDirectory()
        val stat = android.os.StatFs(path.path)
        val blockSize = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.JELLY_BEAN_MR2) stat.blockSizeLong else stat.blockSize.toLong()
        val total = stat.blockCountLong * blockSize
        val available = stat.availableBlocksLong * blockSize
        val appBytes = _installed.value.sumOf { it.storageBytes ?: 0L }
        StorageInfo(total, available, appBytes)
    }.getOrNull()

    fun launch(packageName: String): Boolean = runCatching {
        packageManager.getLaunchIntentForPackage(packageName)
            ?.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { appContext.startActivity(it) } != null
    }.getOrDefault(false)

    fun openSettings(packageName: String): Boolean = runCatching {
        val intent = android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(android.net.Uri.parse("package:$packageName"))
            .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun readSigner(info: android.content.pm.PackageInfo): String? = runCatching {
        val signingInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo else null
        val certificates = signingInfo?.apkContentsSigners
            ?: @Suppress("DEPRECATION") info.signatures
        certificates?.firstOrNull()?.toByteArray()?.let { Checksums.sha256(it) }
    }.getOrNull()

    private fun readStorage(packageName: String): Long? = runCatching {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return@runCatching null
        val statsManager = appContext.getSystemService(StorageStatsManager::class.java)
        val stats = statsManager?.queryStatsForPackage(StorageManager.UUID_DEFAULT, packageName, Process.myUserHandle())
        stats?.let {
            it.appBytes + it.dataBytes + it.externalCacheBytes
        }
    }.getOrNull()

    /** Kept separate so registry package visibility can be updated without changing this repository. */
    private object CatalogPackageNames {
        val names: Set<String> = setOf(
            "com.kimia.recorder",
            "com.bpak.vpn",
            "com.javadxpro.tcp",
            "org.blender.android",
        )
    }
}

object Checksums {
    fun sha256(bytes: ByteArray): String = java.security.MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }
}
