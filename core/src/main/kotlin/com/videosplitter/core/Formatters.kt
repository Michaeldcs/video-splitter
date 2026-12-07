package com.videosplitter.core

import java.util.Locale
import kotlin.math.roundToLong

/** Text formats used across the screens (English UI, as in the mockups). */
object Formatters {

    /** "1h 00m 00s", "4m 05s", "35s" — the long form on the Extract Audio card. */
    fun longDuration(us: Long): String {
        val total = (us / 1_000_000.0).roundToLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return when {
            h > 0 -> String.format(Locale.US, "%dh %02dm %02ds", h, m, s)
            m > 0 -> String.format(Locale.US, "%dm %02ds", m, s)
            else -> "${s}s"
        }
    }

    /** "1:00:00", "45:20", "0:30" — thumbnails and player clock. */
    fun clock(us: Long): String {
        val total = (us / 1_000_000L).coerceAtLeast(0)
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }

    /** "1h", "45m", "12m", "30s" — the compact label above each thumbnail ("Video 1 • 1h"). */
    fun compact(us: Long): String {
        val total = (us / 1_000_000.0).roundToLong()
        return when {
            total >= 3600 -> {
                val h = total / 3600
                val m = (total % 3600) / 60
                if (m == 0L) "${h}h" else "${h}h ${m}m"
            }
            total >= 60 -> "${(total + 30) / 60}m"
            else -> "${total}s"
        }
    }

    /** "60s", "1m 30s", "2.5s" — clip length in the clip list. */
    fun clipLength(us: Long): String {
        val tenths = (us / 100_000.0).roundToLong()
        if (tenths < 600) {
            return if (tenths % 10 == 0L) "${tenths / 10}s" else String.format(Locale.US, "%.1fs", tenths / 10.0)
        }
        val total = (us / 1_000_000.0).roundToLong()
        if (total == 60L) return "60s"
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return buildString {
            if (h > 0) append("${h}h ")
            if (m > 0 || h > 0) append("${m}m")
            if (s > 0) append(" ${s}s")
        }.trim()
    }

    /** "12.4 MB", "980 KB", "1.2 GB" (decimal units, as the mockups show). */
    fun size(bytes: Long): String {
        if (bytes < 1000) return "$bytes B"
        val kb = bytes / 1000.0
        if (kb < 1000) return String.format(Locale.US, "%.0f KB", kb)
        val mb = kb / 1000.0
        if (mb < 1000) return String.format(Locale.US, if (mb < 100) "%.1f MB" else "%.0f MB", mb)
        return String.format(Locale.US, "%.1f GB", mb / 1000.0)
    }

    /** "01", "02" … "100" — padded to the width of the total. */
    fun clipNumber(index: Int, total: Int): String {
        val width = maxOf(2, total.toString().length)
        return index.toString().padStart(width, '0')
    }

    fun percent(fraction: Float): String = "${(fraction.coerceIn(0f, 1f) * 100).toInt()}%"

    /** Custom pill input: "45" -> 45 s, "2:30" -> 150 s, "1:00:00" -> 3600 s; null if invalid. */
    fun parseDuration(text: String): Double? {
        val parts = text.trim().split(':')
        if (parts.isEmpty() || parts.size > 3 || parts.any { it.isBlank() }) return null
        var total = 0.0
        for (p in parts) {
            val n = p.trim().toDoubleOrNull() ?: return null
            if (n < 0) return null
            total = total * 60 + n
        }
        return if (total > 0) total else null
    }
}
