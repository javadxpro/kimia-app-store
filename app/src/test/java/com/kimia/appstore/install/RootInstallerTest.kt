package com.kimia.appstore.install

import com.kimia.appstore.data.InstallStatus
import com.kimia.appstore.install.root.InstallPolicy
import com.kimia.appstore.install.root.RootCommandExecutor
import com.kimia.appstore.install.root.RootCommandResult
import com.kimia.appstore.install.root.RootInstaller
import com.kimia.appstore.data.InstallationMethod
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class RootInstallerTest {
    private class FakeExecutor(private val permission: RootCommandResult, private val install: RootCommandResult) : RootCommandExecutor {
        override fun execute(command: String, timeoutMillis: Long): RootCommandResult = if (command == "id -u") permission else install
    }

    @Test fun automaticModeNeverSelectsRootWithoutExplicitGrant() {
        assertEquals(InstallationMethod.STANDARD, InstallPolicy.select(InstallationMethod.AUTOMATIC, true, false))
        assertEquals(InstallationMethod.ROOT, InstallPolicy.select(InstallationMethod.AUTOMATIC, true, true))
        assertEquals(InstallationMethod.STANDARD, InstallPolicy.select(InstallationMethod.AUTOMATIC, false, true))
    }

    @Test fun deniedRootPermissionDoesNotReportSuccess() = runTest {
        val installer = RootInstaller(FakeExecutor(RootCommandResult(1, "denied"), RootCommandResult(0, "installed"))) { true }
        val result = installer.install(File("test.apk"), "com.example.app")
        assertEquals(InstallStatus.ROOT_DENIED, result.status)
    }

    @Test fun rootSuccessRequiresVerification() = runTest {
        val installer = RootInstaller(FakeExecutor(RootCommandResult(0, "0"), RootCommandResult(0, "Success"))) { false }
        assertEquals(InstallStatus.UNKNOWN, installer.install(File("test.apk"), "com.example.app").status)
    }
}
