package com.kimia.appstore.install

import com.kimia.appstore.data.InstallResult
import com.kimia.appstore.data.InstallStatus

/** A launched installer is pending until Android/package verification confirms the result. */
object InstallResultPolicy {
    fun launched(packageName: String): InstallResult = InstallResult(InstallStatus.PENDING, packageName)

    fun verified(packageName: String, verified: Boolean): InstallResult = if (verified) {
        InstallResult(InstallStatus.SUCCESS, packageName)
    } else {
        InstallResult(InstallStatus.FAILED, packageName, "Installation could not be verified")
    }
}
