package com.kimia.appstore.util

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object Formats {
    fun bytes(value: Long): String {
        if (value <= 0) return "0 B"
        val units = listOf("B", "KB", "MB", "GB", "TB")
        var size = value.toDouble()
        var unit = 0
        while (size >= 1024 && unit < units.lastIndex) {
            size /= 1024
            unit++
        }
        return "%.1f %s".format(Locale.US, size, units[unit])
    }

    fun speed(bytesPerSecond: Double): String = if (bytesPerSecond <= 0.0) "0 B/s" else bytes(bytesPerSecond.toLong()) + "/s"

    fun date(instant: Instant?): String = instant?.atZone(ZoneId.systemDefault())
        ?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)) ?: "Unknown"
}
