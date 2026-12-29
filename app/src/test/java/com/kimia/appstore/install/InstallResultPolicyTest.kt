package com.kimia.appstore.install

import com.kimia.appstore.data.InstallStatus
import org.junit.Assert.assertEquals
import org.junit.Test

class InstallResultPolicyTest {
    @Test fun launchedInstallerRemainsPendingUntilVerification() {
        assertEquals(InstallStatus.PENDING, InstallResultPolicy.launched("com.example.app").status)
        assertEquals(InstallStatus.SUCCESS, InstallResultPolicy.verified("com.example.app", true).status)
        assertEquals(InstallStatus.FAILED, InstallResultPolicy.verified("com.example.app", false).status)
    }
}
