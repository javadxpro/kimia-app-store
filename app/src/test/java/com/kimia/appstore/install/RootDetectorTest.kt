package com.kimia.appstore.install

import com.kimia.appstore.install.root.RootCommandExecutor
import com.kimia.appstore.install.root.RootCommandResult
import com.kimia.appstore.install.root.RootDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RootDetectorTest {
    private class FakeShell(private val available: Boolean) : RootCommandExecutor {
        val commands = mutableListOf<String>()
        override fun execute(command: String, timeoutMillis: Long): RootCommandResult {
            commands.add(command)
            return RootCommandResult(if (available) 0 else 1, if (available) "/system/bin/su" else "not found")
        }
    }

    @Test fun availabilityProbeDoesNotInvokeSu() {
        val shell = FakeShell(true)
        val status = RootDetector(shell).status(grantedFromPreference = false)
        assertTrue(status.available)
        assertFalse(status.granted)
        assertFalse(shell.commands.single().startsWith("su"))
    }

    @Test fun unavailableRootCannotBeGranted() {
        val status = RootDetector(FakeShell(false)).status(grantedFromPreference = true)
        assertEquals(false, status.available)
        assertEquals(false, status.granted)
    }
}
