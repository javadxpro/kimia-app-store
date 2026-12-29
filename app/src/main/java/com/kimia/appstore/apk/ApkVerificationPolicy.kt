package com.kimia.appstore.apk

import com.kimia.appstore.catalog.VersionComparator
import java.io.File

enum class ApkIssue {
    CORRUPTED_APK,
    MISSING_SIGNATURE,
    INCOMPATIBLE_ANDROID,
    INCOMPATIBLE_ABI,
    CHECKSUM_MISMATCH,
    CERTIFICATE_MISMATCH,
    PACKAGE_MISMATCH,
    VERSION_MISMATCH,
}

data class ApkMetadata(
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val minSdk: Int? = null,
    val signerCertificates: List<ByteArray> = emptyList(),
    val abis: Set<String> = emptySet(),
)

data class ApkVerificationResult(
    val valid: Boolean,
    val errors: List<ApkIssue>,
    val warnings: List<String>,
    val packageName: String?,
    val versionName: String?,
    val versionCode: Long?,
    val sha256: String,
    val certificateSha256: String?,
    val abis: Set<String>,
)

data class VerificationExpectations(
    val expectedPackage: String = "",
    val expectedVersion: String? = null,
    val trustedSha256: String? = null,
    val trustedCertificateSha256: String? = null,
    val installedCertificateSha256: String? = null,
    val deviceAbis: List<String> = emptyList(),
    val deviceSdk: Int = 33,
)

/** Pure policy layer, kept separate from Android's package parser for testability. */
object ApkVerificationPolicy {
    fun verify(file: File, metadata: ApkMetadata?, expectations: VerificationExpectations): ApkVerificationResult {
        val errors = mutableListOf<ApkIssue>()
        val warnings = mutableListOf<String>()
        val actualSha = runCatching { ChecksumUtils.sha256(file) }.getOrDefault("")
        if (actualSha.isEmpty()) errors.add(ApkIssue.CORRUPTED_APK)
        if (metadata == null) {
            errors.add(ApkIssue.CORRUPTED_APK)
            return ApkVerificationResult(false, errors.distinct(), warnings, null, null, null, actualSha, null, emptySet())
        }
        if (metadata.signerCertificates.isEmpty()) errors.add(ApkIssue.MISSING_SIGNATURE)
        val certificate = metadata.signerCertificates.firstOrNull()?.let { ChecksumUtils.sha256(it) }
        if (expectations.trustedSha256 != null &&
            !actualSha.equals(expectations.trustedSha256, ignoreCase = true)
        ) errors.add(ApkIssue.CHECKSUM_MISMATCH)
        if (expectations.trustedCertificateSha256 != null &&
            certificate?.equals(expectations.trustedCertificateSha256, ignoreCase = true) != true
        ) errors.add(ApkIssue.CERTIFICATE_MISMATCH)
        if (expectations.installedCertificateSha256 != null &&
            certificate?.equals(expectations.installedCertificateSha256, ignoreCase = true) != true
        ) errors.add(ApkIssue.CERTIFICATE_MISMATCH)
        if (expectations.expectedPackage.isNotBlank() && metadata.packageName != expectations.expectedPackage) {
            errors.add(ApkIssue.PACKAGE_MISMATCH)
        }
        if (expectations.expectedVersion != null &&
            !VersionComparator.compare(metadata.versionName, expectations.expectedVersion).let { it == 0 }
        ) errors.add(ApkIssue.VERSION_MISMATCH)
        if (metadata.minSdk != null && metadata.minSdk > expectations.deviceSdk) {
            errors.add(ApkIssue.INCOMPATIBLE_ANDROID)
        }
        if (metadata.abis.isNotEmpty() && expectations.deviceAbis.isNotEmpty() &&
            metadata.abis.intersect(expectations.deviceAbis.toSet()).isEmpty()
        ) errors.add(ApkIssue.INCOMPATIBLE_ABI)
        if (expectations.trustedSha256 == null) warnings.add("NO_TRUSTED_CHECKSUM")
        if (certificate == null) warnings.add("NO_CERTIFICATE")
        return ApkVerificationResult(
            valid = errors.isEmpty(),
            errors = errors.distinct(),
            warnings = warnings.distinct(),
            packageName = metadata.packageName,
            versionName = metadata.versionName,
            versionCode = metadata.versionCode,
            sha256 = actualSha,
            certificateSha256 = certificate,
            abis = metadata.abis,
        )
    }
}
