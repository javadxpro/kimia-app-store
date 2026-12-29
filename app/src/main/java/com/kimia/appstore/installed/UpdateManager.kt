package com.kimia.appstore.installed

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.kimia.appstore.R
import com.kimia.appstore.catalog.CatalogRepository
import com.kimia.appstore.data.AppPreferences
import com.kimia.appstore.data.UpdateInfo
import com.kimia.appstore.data.UpdateRecord
import com.kimia.appstore.ui.MainActivity
import java.util.concurrent.TimeUnit

class UpdateManager(
    private val context: Context,
    private val catalog: CatalogRepository,
    private val installed: InstalledAppRepository,
    private val preferences: AppPreferences,
) {
    suspend fun checkAll(notify: Boolean = true): List<UpdateInfo> {
        val entries = catalog.load(preferences.settings.value.registryUrl, forceRefresh = true).entries
        val packageNames = entries.map { it.app.packageName }.filter { it.isNotBlank() }.toSet()
        val installedApps = installed.refresh(packageNames)
        val updates = UpdateDetector.findUpdates(entries, installedApps)
        updates.forEach { update ->
            preferences.addUpdateRecord(
                UpdateRecord(
                    packageName = update.app.packageName,
                    fromVersion = update.previousVersion,
                    toVersion = update.latestVersion,
                    checkedAt = System.currentTimeMillis(),
                    status = "AVAILABLE",
                )
            )
            if (notify) showNotification(update)
        }
        return updates
    }

    fun scheduleIfEnabled() {
        val workManager = WorkManager.getInstance(context)
        if (!preferences.settings.value.automaticUpdates) {
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private fun showNotification(update: UpdateInfo) {
        val manager = NotificationManagerCompat.from(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = android.app.NotificationChannel(
                CHANNEL_ID,
                "KIMIA updates",
                android.app.NotificationManager.IMPORTANCE_DEFAULT,
            )
            context.getSystemService(android.app.NotificationManager::class.java)?.createNotificationChannel(channel)
        }
        val intent = Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_UPDATES, true)
        val pendingIntent = android.app.PendingIntent.getActivity(
            context,
            update.app.id.hashCode(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle("Update available: ${update.app.name}")
            .setContentText("${update.previousVersion} → ${update.latestVersion}. Open KIMIA App Store to review it.")
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { manager.notify(update.app.id.hashCode(), notification) }
    }

    private companion object {
        const val WORK_NAME = "kimia_update_checks"
        const val CHANNEL_ID = "kimia_updates"
    }
}
