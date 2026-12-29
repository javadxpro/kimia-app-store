package com.kimia.appstore.download

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.kimia.appstore.KimiaApplication

class DownloadService : Service() {
    override fun onCreate() {
        super.onCreate()
        DownloadNotifications.createChannel(this)
        startForeground(DownloadNotifications.SERVICE_ID, DownloadNotifications.showService(this))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val downloads = (application as KimiaApplication).container.downloads
        downloads.onServiceStarted()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }
}
