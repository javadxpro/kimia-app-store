package com.kimia.appstore.apk

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.zip.ZipFile

class ApkVerifier(context: Context) {
    private val packageManager = context.applicationContext.packageManager

    fun verify(
        file: File,
        expectedPackage: String = "",
        expectedVersion: String? = null,
        trustedSha256: String? = null,
        trustedCertificateSha256: String? = null,
        installedCertificateSha256: String? = null,
    ): ApkVerificationResult {
        val metadata = runCatching { readMetadata(file) }.getOrNull()
        return ApkVerificationPolicy.verify(
            file,
            metadata,
            VerificationExpectations(
                expectedPackage = expectedPackage,
                expectedVersion = expectedVersion,
                trustedSha256 = trustedSha256,
                trustedCertificateSha256 = trustedCertificateSha256,
                installedCertificateSha256 = installedCertificateSha256,
                deviceAbis = Build.SUPPORTED_ABIS.toList(),
                deviceSdk = Build.VERSION.SDK_INT,
            ),
        )
    }

    private fun readMetadata(file: File): ApkMetadata? {
        if (!file.isFile || file.length() <= 0L || !file.name.endsWith(".apk", ignoreCase = true)) return null
        val abis = mutableSetOf<String>()
        var hasManifest = false
        var hasCodeOrResources = false
        var entries = 0
        var uncompressed = 0L
        ZipFile(file).use { zip ->
            val enumeration = zip.entries()
            while (enumeration.hasMoreElements()) {
                val entry = enumeration.nextElement()
                entries++
                if (entries > 20_000) return null
                uncompressed += entry.size.coerceAtLeast(0L)
                if (uncompressed > 2L * 1024 * 1024 * 1024) return null
                when {
                    entry.name == "AndroidManifest.xml" -> hasManifest = true
                    entry.name.endsWith(".dex") || entry.name == "resources.arsc" -> hasCodeOrResources = true
                    entry.name.startsWith("lib/") && entry.name.endsWith(".so") -> {
                        val parts = entry.name.split('/')
                        if (parts.size >= 3) abis.add(parts[1])
                    }
                }
                // Reading every entry verifies ZIP CRCs instead of trusting the filename.
                zip.getInputStream(entry).use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (input.read(buffer) >= 0) {
                        // CRC is checked by ZipFile when the entry reaches EOF.
                    }
                }
            }
        }
        if (!hasManifest || !hasCodeOrResources) return null
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageArchiveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageArchiveInfo(file.absolutePath, flags)
        } ?: return null
        val signingInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo else null
        val certificates = signingInfo?.apkContentsSigners
            ?: signingInfo?.signingCertificateHistory
            ?: emptyArray()
        return ApkMetadata(
            packageName = info.packageName ?: return null,
            versionName = info.versionName ?: "unknown",
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong(),
            minSdk = info.applicationInfo?.minSdkVersion,
            signerCertificates = certificates.map { it.toByteArray() },
            abis = abis,
        )
    }
}
