package com.kimia.appstore.data

import java.time.Instant

enum class ReleaseChannel { STABLE, BETA }
enum class InstallationMethod { AUTOMATIC, STANDARD, ROOT }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class AccentColor { PURPLE, BLUE, TEAL, ORANGE, PINK }
enum class DownloadLocation { APP_PRIVATE, PUBLIC }

data class RegistryApp(
    val id: String,
    val name: String,
    val packageName: String,
    val owner: String,
    val repo: String,
    val category: String,
    val description: String,
    val features: List<String> = emptyList(),
    val iconUrl: String? = null,
    val screenshotUrls: List<String> = emptyList(),
    val featured: Boolean = false,
    val minSdk: Int = 33,
    val supportedAbis: List<String> = emptyList(),
    val channel: ReleaseChannel = ReleaseChannel.STABLE,
    val trustedSha256: String? = null,
    val trustedCertificateSha256: String? = null,
    /** Exact release asset name when a repository contains multiple APK applications. */
    val assetName: String? = null,
    /** APK versionName when it differs from the GitHub release tag. */
    val versionName: String? = null,
) {
    val repository: String get() = "$owner/$repo"
}

data class ReleaseAsset(
    val id: Long,
    val name: String,
    val size: Long,
    val downloadUrl: String,
    val contentType: String? = null,
)

data class ReleaseInfo(
    val repository: String,
    val tag: String,
    val name: String,
    val body: String,
    val publishedAt: Instant?,
    val prerelease: Boolean,
    val draft: Boolean,
    val htmlUrl: String,
    val assets: List<ReleaseAsset> = emptyList(),
)

data class CatalogEntry(
    val app: RegistryApp,
    val release: ReleaseInfo? = null,
    val selectedAsset: ReleaseAsset? = null,
    val history: List<ReleaseInfo> = emptyList(),
    val fromCache: Boolean = false,
    val error: String? = null,
)

data class InstalledAppInfo(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val firstInstallTime: Long,
    val lastUpdateTime: Long,
    val sourceDir: String?,
    val isSystemApp: Boolean,
    val signerSha256: String?,
    val storageBytes: Long? = null,
)

data class UpdateInfo(
    val app: RegistryApp,
    val installed: InstalledAppInfo,
    val release: ReleaseInfo,
    val asset: ReleaseAsset,
    val previousVersion: String,
) {
    val latestVersion: String get() = app.versionName ?: release.tag
}

data class UpdateRecord(
    val packageName: String,
    val fromVersion: String,
    val toVersion: String,
    val checkedAt: Long,
    val status: String,
)

enum class DownloadStatus {
    PENDING, RUNNING, PAUSED, SUCCESSFUL, FAILED, CANCELLED
}

data class DownloadItem(
    val id: Long,
    val appId: String,
    val appName: String,
    val packageName: String,
    val version: String,
    val url: String,
    val fileName: String,
    val filePath: String,
    val partialPath: String,
    val status: DownloadStatus = DownloadStatus.PENDING,
    val bytesSoFar: Long = 0L,
    val totalBytes: Long = 0L,
    val speedBytesPerSecond: Double = 0.0,
    val error: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val retryCount: Int = 0,
) {
    val progress: Float
        get() = if (totalBytes <= 0L) 0f else (bytesSoFar.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)

    val isActive: Boolean
        get() = status == DownloadStatus.PENDING || status == DownloadStatus.RUNNING
}

data class AppSettings(
    val language: String = "en",
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val accent: AccentColor = AccentColor.PURPLE,
    val installationMethod: InstallationMethod = InstallationMethod.AUTOMATIC,
    val downloadLocation: DownloadLocation = DownloadLocation.APP_PRIVATE,
    val automaticUpdates: Boolean = true,
    val registryUrl: String = "",
)

data class StorageInfo(
    val totalBytes: Long,
    val availableBytes: Long,
    val appBytes: Long? = null,
)

enum class InstallStatus {
    PERMISSION_REQUIRED,
    PENDING,
    SUCCESS,
    FAILED,
    UNKNOWN,
    ROOT_DENIED,
    VERIFICATION_FAILED,
}

data class InstallResult(
    val status: InstallStatus,
    val packageName: String,
    val message: String? = null,
)
