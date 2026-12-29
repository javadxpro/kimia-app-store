package com.kimia.appstore.download

class DownloadSpeedTracker {
    private var startedAt = 0L
    private var startedBytes = 0L
    private var lastSampleAt = 0L
    private var lastSampleBytes = 0L
    private var speed = 0.0

    fun start(offset: Long, now: Long = System.currentTimeMillis()) {
        startedAt = now
        startedBytes = offset
        lastSampleAt = now
        lastSampleBytes = offset
        speed = 0.0
    }

    fun sample(bytes: Long, now: Long = System.currentTimeMillis()): Double {
        val elapsed = now - startedAt
        if (elapsed >= 1_000L) {
            speed = ((bytes - startedBytes).coerceAtLeast(0L) * 1000.0 / elapsed).coerceAtLeast(0.0)
            startedAt = now
            startedBytes = bytes
        }
        if (now - lastSampleAt >= 250L) {
            val interval = now - lastSampleAt
            if (interval > 0) {
                val instantSpeed = ((bytes - lastSampleBytes).coerceAtLeast(0L) * 1000.0 / interval)
                speed = if (speed <= 0.0) instantSpeed else speed * 0.65 + instantSpeed * 0.35
            }
            lastSampleAt = now
            lastSampleBytes = bytes
        }
        return speed
    }
}
