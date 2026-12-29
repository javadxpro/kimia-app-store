package com.kimia.appstore.apk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ApkVerificationPolicyTest {
    private fun apkFile(): File = Files.createTempFile("kimia-test", ".apk").toFile().apply { writeText("apk") }
    private fun metadata() = ApkMetadata(
        packageName = "com.example.app", versionName = "1.2.0", versionCode = 12,
        minSdk = 33, signerCertificates = listOf(byteArrayOf(1, 2, 3)), abis = setOf("arm64-v8a"),
    )

    @Test fun acceptsMatchingPackageCertificateAndArchitecture() {
        val file = apkFile()
        val result = ApkVerificationPolicy.verify(file, metadata(), VerificationExpectations(
            expectedPackage = "com.example.app", expectedVersion = "v1.2.0",
            trustedCertificateSha256 = ChecksumUtils.sha256(byteArrayOf(1, 2, 3)),
            deviceAbis = listOf("arm64-v8a"), deviceSdk = 35,
        ))
        assertTrue(result.valid)
        assertEquals(64, result.sha256.length)
        file.delete()
    }

    @Test fun rejectsCertificateAndPackageMismatch() {
        val file = apkFile()
        val result = ApkVerificationPolicy.verify(file, metadata(), VerificationExpectations(
            expectedPackage = "com.other.app", installedCertificateSha256 = "00".repeat(32),
            deviceAbis = listOf("arm64-v8a"),
        ))
        assertFalse(result.valid)
        assertTrue(result.errors.contains(ApkIssue.PACKAGE_MISMATCH))
        assertTrue(result.errors.contains(ApkIssue.CERTIFICATE_MISMATCH))
        file.delete()
    }

    @Test fun rejectsIncompatibleAndroidAndAbi() {
        val file = apkFile()
        val result = ApkVerificationPolicy.verify(file, metadata().copy(minSdk = 35), VerificationExpectations(
            deviceAbis = listOf("x86_64"), deviceSdk = 33,
        ))
        assertTrue(result.errors.contains(ApkIssue.INCOMPATIBLE_ANDROID))
        assertTrue(result.errors.contains(ApkIssue.INCOMPATIBLE_ABI))
        file.delete()
    }

    @Test fun trustedChecksumMismatchIsRejected() {
        val file = apkFile()
        val result = ApkVerificationPolicy.verify(file, metadata(), VerificationExpectations(trustedSha256 = "00".repeat(32)))
        assertTrue(result.errors.contains(ApkIssue.CHECKSUM_MISMATCH))
        file.delete()
    }
}
