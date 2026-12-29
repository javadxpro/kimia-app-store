package com.kimia.appstore.installed

import com.kimia.appstore.catalog.VersionComparator
import com.kimia.appstore.data.CatalogEntry
import com.kimia.appstore.data.InstalledAppInfo
import com.kimia.appstore.data.UpdateInfo

object UpdateDetector {
    fun findUpdates(entries: List<CatalogEntry>, installedApps: List<InstalledAppInfo>): List<UpdateInfo> {
        val installedByPackage = installedApps.associateBy { it.packageName }
        return entries.mapNotNull { entry ->
            val app = entry.app
            val installed = installedByPackage[app.packageName] ?: return@mapNotNull null
            val release = entry.release ?: return@mapNotNull null
            val asset = entry.selectedAsset ?: return@mapNotNull null
            if (!VersionComparator.isNewer(app.versionName ?: release.tag, installed.versionName)) return@mapNotNull null
            UpdateInfo(app, installed, release, asset, installed.versionName)
        }.distinctBy { it.app.packageName to it.release.tag }
    }
}
