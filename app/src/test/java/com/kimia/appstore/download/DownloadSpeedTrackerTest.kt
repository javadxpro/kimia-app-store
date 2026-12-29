package com.kimia.appstore.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadSpeedTrackerTest {
    @Test fun calculatesSpeedFromBytesAndElapsedTime() {
        val tracker = DownloadSpeedTracker()
        tracker.start(0, now = 0)
        val speed = tracker.sample(1000, now = 1000)
        assertTrue(speed > 0)
        assertEquals(1000.0, speed, 0.01)
    }
}
