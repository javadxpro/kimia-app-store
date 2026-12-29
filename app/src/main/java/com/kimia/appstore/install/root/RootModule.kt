package com.kimia.appstore.install.root

import com.kimia.appstore.data.InstallStatus
import com.kimia.appstore.data.InstallationMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

data class RootCommandResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean = false,
)

interface RootCommandExecutor {
    fun execute(command: String, timeoutMillis: Long = 120_000L): RootCommandResult
}

class ShellCommandExecutor : RootCommandExecutor {
    override fun execute(command: String, timeoutMillis: Long): RootCommandResult = executeProcess(
        listOf("sh", "-c", command), timeoutMillis,
    )
}

class SuCommandExecutor : RootCommandExecutor {
    override fun execute(command: String, timeoutMillis: Long): RootCommandResult = executeProcess(
        listOf("su", "-c", command), timeoutMillis,
    )
}

private fun executeProcess(command: List<String>, timeoutMillis: Long): RootCommandResult = runCatching {
    val process = ProcessBuilder(command).redirectErrorStream(true).start()
    val finished = process.waitFor(timeoutMillis, TimeUnit.MILLISECONDS)
    if (!finished) {
        process.destroyForcibly()
        return RootCommandResult(-1, "Command timed out", timedOut = true)
    }
    val output = process.inputStream.bufferedReader().use { it.readText() }
    RootCommandResult(process.exitValue(), output)
}.getOrElse { RootCommandResult(-1, it.message ?: "Command failed") }

data class RootStatus(val available: Boolean, val granted: Boolean)
data class RootInstallResult(
    val status: InstallStatus,
    val output: String,
    val verified: Boolean = false,
)

/** Availability probing uses a normal shell and never invokes su. */
class RootDetector(
    private val shell: RootCommandExecutor = ShellCommandExecutor(),
) {
    fun status(grantedFromPreference: Boolean): RootStatus {
        val available = shell.execute("command -v su || test -x /system/bin/su || test -x /system/xbin/su", 3_000L).exitCode == 0
        return RootStatus(available, grantedFromPreference && available)
    }
}

object InstallPolicy {
    fun select(
        preferred: InstallationMethod,
        rootAvailable: Boolean,
        rootPreviouslyGranted: Boolean,
    ): InstallationMethod = when (preferred) {
        InstallationMethod.STANDARD -> InstallationMethod.STANDARD
        InstallationMethod.ROOT -> InstallationMethod.ROOT
        InstallationMethod.AUTOMATIC -> if (rootAvailable && rootPreviouslyGranted) {
            InstallationMethod.ROOT
        } else {
            // Automatic mode must never trigger a Root permission dialog silently.
            InstallationMethod.STANDARD
        }
    }
}

/** All privileged operations are confined to this module. */
class RootInstaller(
    private val executor: RootCommandExecutor = SuCommandExecutor(),
    private val verifyInstalled: (String) -> Boolean = { false },
) {
    suspend fun install(apk: File, packageName: String): RootInstallResult = withContext(Dispatchers.IO) {
        val permission = executor.execute("id -u", 10_000L)
        if (permission.timedOut || permission.exitCode != 0 || permission.output.trim().lines().lastOrNull() != "0") {
            return@withContext RootInstallResult(InstallStatus.ROOT_DENIED, permission.output)
        }
        val quotedPath = "'" + apk.absolutePath.replace("'", "'\\''") + "'"
        // Do not use -t or any flag that bypasses Android package signature verification.
        val result = executor.execute("pm install -r $quotedPath", 120_000L)
        val verified = result.exitCode == 0 && !result.timedOut && verifyInstalled(packageName)
        val status = when {
            result.timedOut -> InstallStatus.UNKNOWN
            result.exitCode != 0 -> InstallStatus.FAILED
            !verified -> InstallStatus.UNKNOWN
            else -> InstallStatus.SUCCESS
        }
        RootInstallResult(status, result.output, verified)
    }
}
