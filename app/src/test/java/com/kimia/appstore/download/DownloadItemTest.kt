package com.kimia.appstore.download

import com.kimia.appstore.data.DownloadItem
import com.kimia.appstore.data.DownloadStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadItemTest {
    private fun item(status: DownloadStatus, bytes: Long = 50, total: Long = 100) = DownloadItem(
        id = 1, appId = "app", appName = "App", packageName = "com.example.app", version = "1.0",
        url = "https://example.com/app.apk", fileName = "app.apk", filePath = "/tmp/app.apk",
        partialPath = "/tmp/app.apk.part", status = status, bytesSoFar = bytes, totalBytes = total,
    )

    @Test fun progressAndActiveStateAreDerivedFromRealState() {
        assertEquals(0.5f, item(DownloadStatus.RUNNING).progress, 0.001f)
        assertTrue(item(DownloadStatus.RUNNING).isActive)
        assertFalse(item(DownloadStatus.PAUSED).isActive)
        assertEquals(1.0f, item(DownloadStatus.SUCCESSFUL, 100, 100).progress, 0.001f)
    }

    @Test fun unknownTotalDoesNotDivideByZero() {
        assertEquals(0.0f, item(DownloadStatus.RUNNING, total = 0).progress, 0.001f)
    }
}
