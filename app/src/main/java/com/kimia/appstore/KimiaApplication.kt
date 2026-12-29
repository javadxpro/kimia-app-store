package com.kimia.appstore

import android.app.Application
import android.content.Context
import com.kimia.appstore.catalog.CatalogRepository
import com.kimia.appstore.data.AppPreferences
import com.kimia.appstore.download.DownloadRepository
import com.kimia.appstore.install.InstallationManager
import com.kimia.appstore.installed.InstalledAppRepository
import com.kimia.appstore.installed.UpdateManager

class KimiaApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        // WorkManager schedules only when the user enabled automatic checks.
        container.updates.scheduleIfEnabled()
    }
}

class AppContainer(context: Context) {
    val preferences = AppPreferences(context)
    val catalog = CatalogRepository(context)
    val installed = InstalledAppRepository(context)
    val downloads = DownloadRepository(context)
    val installation = InstallationManager(context, preferences)
    val updates = UpdateManager(context, catalog, installed, preferences)
}
