package com.kimia.appstore.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.kimia.appstore.R
import com.kimia.appstore.data.DownloadItem
import com.kimia.appstore.data.DownloadStatus

object DownloadNotifications {
    const val CHANNEL_ID = "kimia_downloads"
    const val SERVICE_ID = 4101

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "KIMIA downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) }
            context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    fun notification(context: Context, item: DownloadItem): Notification {
        val active = item.isActive
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(if (active) "Downloading ${item.appName}" else item.appName)
            .setContentText(
                when (item.status) {
                    DownloadStatus.RUNNING, DownloadStatus.PENDING -> "${(item.progress * 100).toInt()}% · ${item.bytesSoFar} / ${item.totalBytes} bytes"
                    DownloadStatus.PAUSED -> "Paused"
                    DownloadStatus.SUCCESSFUL -> "Download complete"
                    DownloadStatus.FAILED -> item.error ?: "Download failed"
                    DownloadStatus.CANCELLED -> "Cancelled"
                }
            )
            .setProgress(100, (item.progress * 100).toInt(), item.totalBytes <= 0L && active)
            .setOngoing(active)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun show(context: Context, item: DownloadItem) {
        runCatching {
            NotificationManagerCompat.from(context).notify(item.id.hashCode(), notification(context, item))
        }
    }

    fun showService(context: Context): Notification = NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_launcher)
        .setContentTitle("KIMIA App Store")
        .setContentText("Preparing downloads")
        .setOngoing(true)
        .setCategory(NotificationCompat.CATEGORY_PROGRESS)
        .setPriority(NotificationCompat.PRIORITY_LOW)
        .build()
}
