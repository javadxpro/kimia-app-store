package com.kimia.appstore.installed

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.kimia.appstore.KimiaApplication

class UpdateCheckWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        return try {
            val container = (applicationContext as KimiaApplication).container
            container.updates.checkAll(notify = true)
            Result.success()
        } catch (error: Exception) {
            Result.retry()
        }
    }
}
