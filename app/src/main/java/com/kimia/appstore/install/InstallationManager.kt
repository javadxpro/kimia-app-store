package com.kimia.appstore.install

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kimia.appstore.data.InstallResult
import com.kimia.appstore.data.InstallStatus
import com.kimia.appstore.data.InstalledAppInfo
import com.kimia.appstore.data.RegistryApp
import com.kimia.appstore.data.ReleaseInfo
import com.kimia.appstore.install.root.InstallPolicy
import com.kimia.appstore.install.root.RootDetector
import com.kimia.appstore.install.root.RootInstaller
import com.kimia.appstore.apk.ApkVerifier
import com.kimia.appstore.apk.ChecksumUtils
import com.kimia.appstore.catalog.VersionComparator
import com.kimia.appstore.data.AppPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

class InstallationManager(context: Context, private val preferences: AppPreferences) {
    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val apkVerifier = ApkVerifier(appContext)
    private val rootDetector = RootDetector()
    private val handler = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, PendingInstall>()
    private val pendingUninstalls = ConcurrentHashMap<String, (InstallResult) -> Unit>()
    private val timeouts = ConcurrentHashMap<String, Runnable>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val packageName = intent?.data?.schemeSpecificPart ?: return
            when (intent.action) {
                Intent.ACTION_PACKAGE_ADDED, Intent.ACTION_PACKAGE_REPLACED -> {
                    pending[packageName]?.let { request ->
                        if (isInstalledVerified(packageName, request.expectedVersion, request.expectedCertificate)) {
                            completePending(packageName, InstallResult(InstallStatus.SUCCESS, packageName))
                        }
                    }
                }
                Intent.ACTION_PACKAGE_REMOVED -> {
                    if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
                    pending[packageName]?.let {
                        completePending(packageName, InstallResult(InstallStatus.FAILED, packageName, "Package was removed"))
                    }
                    pendingUninstalls.remove(packageName)?.invoke(
                        InstallResult(InstallStatus.SUCCESS, packageName)
                    )
                }
            }
        }
    }

    init {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            appContext.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            appContext.registerReceiver(receiver, filter)
        }
    }

    suspend fun install(
        apk: File,
        app: RegistryApp,
        release: ReleaseInfo,
        installed: InstalledAppInfo?,
        onResult: (InstallResult) -> Unit,
    ) = withContext(Dispatchers.IO) {
        val verification = apkVerifier.verify(
            file = apk,
            expectedPackage = app.packageName,
            expectedVersion = release.tag,
            trustedSha256 = app.trustedSha256,
            trustedCertificateSha256 = app.trustedCertificateSha256,
            installedCertificateSha256 = installed?.signerSha256,
        )
        if (!verification.valid) {
            onResult(InstallResult(InstallStatus.VERIFICATION_FAILED, app.packageName, verification.errors.joinToString()))
            return@withContext
        }
        val rootStatus = rootDetector.status(preferences.isRootAccessGranted())
        val method = InstallPolicy.select(
            preferences.settings.value.installationMethod,
            rootStatus.available,
            rootStatus.granted,
        )
        if (method == com.kimia.appstore.data.InstallationMethod.ROOT) {
            val rootInstaller = RootInstaller(verifyInstalled = { packageName ->
                isInstalledVerified(packageName, verification.versionName, verification.certificateSha256)
            })
            val result = rootInstaller.install(apk, app.packageName)
            preferences.setRootAccessGranted(result.status != com.kimia.appstore.data.InstallStatus.ROOT_DENIED && result.verified)
            if (result.status == InstallStatus.ROOT_DENIED) {
                preferences.setRootAccessGranted(false)
                onResult(InstallResult(InstallStatus.ROOT_DENIED, app.packageName, result.output))
                // Offer the standard flow immediately rather than leaving the user stuck.
                startStandardInstall(apk, app, release, verification, onResult)
            } else {
                onResult(InstallResult(result.status, app.packageName, result.output))
            }
        } else {
            startStandardInstall(apk, app, release, verification, onResult)
        }
    }

    private fun startStandardInstall(
        apk: File,
        app: RegistryApp,
        release: ReleaseInfo,
        verification: com.kimia.appstore.apk.ApkVerificationResult,
        onResult: (InstallResult) -> Unit,
    ) {
        if (!packageManager.canRequestPackageInstalls()) {
            openUnknownSourcesSettings()
            onResult(InstallResult(InstallStatus.PERMISSION_REQUIRED, app.packageName))
            return
        }
        val uri = runCatching {
            FileProvider.getUriForFile(appContext, "${appContext.packageName}.fileprovider", apk)
        }.getOrNull() ?: run {
            onResult(InstallResult(InstallStatus.FAILED, app.packageName, "Cannot share APK"))
            return
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        pending[app.packageName] = PendingInstall(
            expectedVersion = verification.versionName,
            expectedCertificate = verification.certificateSha256,
            callback = onResult,
        )
        scheduleTimeout(app.packageName)
        onResult(InstallResult(InstallStatus.PENDING, app.packageName))
        try {
            appContext.startActivity(intent)
        } catch (error: Exception) {
            completePending(app.packageName, InstallResult(InstallStatus.FAILED, app.packageName, error.message))
        }
    }

    fun uninstall(packageName: String, onResult: (InstallResult) -> Unit) {
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:$packageName"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        pendingUninstalls[packageName] = onResult
        try {
            appContext.startActivity(intent)
        } catch (error: Exception) {
            pendingUninstalls.remove(packageName)
            onResult(InstallResult(InstallStatus.FAILED, packageName, error.message))
        }
    }

    fun rootStatus() = rootDetector.status(preferences.isRootAccessGranted())

    fun openUnknownSourcesSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${appContext.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            appContext.startActivity(intent)
        } catch (_: Exception) {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${appContext.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(fallback)
        }
    }

    private fun isInstalledVerified(packageName: String, expectedVersion: String?, expectedCertificate: String?): Boolean = runCatching {
        val flags = PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, flags)
        }
        val versionMatches = expectedVersion == null || VersionComparator.compare(info.versionName ?: "", expectedVersion) == 0
        val signer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners else null
        val certificate = signer?.firstOrNull()?.toByteArray()?.let { ChecksumUtils.sha256(it) }
        versionMatches && (expectedCertificate == null || certificate?.equals(expectedCertificate, true) == true)
    }.getOrDefault(false)

    private fun scheduleTimeout(packageName: String) {
        timeouts.remove(packageName)?.let(handler::removeCallbacks)
        val timeout = Runnable {
            pending.remove(packageName)?.let {
                it.callback.invoke(InstallResult(InstallStatus.UNKNOWN, packageName, "Installation was not confirmed"))
            }
            timeouts.remove(packageName)
        }
        timeouts[packageName] = timeout
        handler.postDelayed(timeout, 60_000L)
    }

    private fun completePending(packageName: String, result: InstallResult) {
        timeouts.remove(packageName)?.let(handler::removeCallbacks)
        timeouts.remove(packageName)
        pending.remove(packageName)?.callback?.invoke(result)
    }

    private data class PendingInstall(
        val expectedVersion: String?,
        val expectedCertificate: String?,
        val callback: (InstallResult) -> Unit,
    )
}
