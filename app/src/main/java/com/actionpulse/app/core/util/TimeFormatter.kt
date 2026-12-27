package com.actionpulse.app.core.util

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormatter {
    private val shortDateFormatter = DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.US)

    fun parseInstant(iso: String?): Instant? {
        if (iso.isNullOrBlank()) return null
        return runCatching { Instant.parse(iso) }.getOrNull()
    }

    fun relativeTime(iso: String?, now: Instant = Instant.now()): String {
        val instant = parseInstant(iso) ?: return "—"
        val seconds = Duration.between(instant, now).seconds
        if (seconds < 0) return "just now"
        return when {
            seconds < 45 -> "just now"
            seconds < 90 -> "1m ago"
            seconds < 3600 -> "${seconds / 60}m ago"
            seconds < 5400 -> "1h ago"
            seconds < 86400 -> "${seconds / 3600}h ago"
            seconds < 604800 -> "${seconds / 86400}d ago"
            else -> shortDateFormatter.format(instant.atZone(ZoneId.systemDefault()))
        }
    }

    fun formatDurationSeconds(seconds: Long): String {
        if (seconds < 0) return "—"
        val hrs = seconds / 3600
        val mins = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            hrs > 0 -> "${hrs}h ${mins}m ${secs}s"
            mins > 0 -> "${mins}m ${secs}s"
            else -> "${secs}s"
        }
    }

    fun formatRunDuration(
        startIso: String?,
        endIso: String?,
        isActive: Boolean,
        now: Instant = Instant.now()
    ): String {
        val start = parseInstant(startIso) ?: return "—"
        val end = if (isActive) now else (parseInstant(endIso) ?: return "—")
        val seconds = Duration.between(start, end).seconds.coerceAtLeast(0)
        return formatDurationSeconds(seconds)
    }

    fun runDurationSeconds(
        startIso: String?,
        endIso: String?,
        isActive: Boolean,
        now: Instant = Instant.now()
    ): Long? {
        val start = parseInstant(startIso) ?: return null
        val end = if (isActive) now else (parseInstant(endIso) ?: return null)
        return Duration.between(start, end).seconds.coerceAtLeast(0)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatResetTime(epochSeconds: Long): String {
        if (epochSeconds <= 0L) return "—"
        val instant = Instant.ofEpochSecond(epochSeconds)
        return DateTimeFormatter.ofPattern("HH:mm", Locale.US)
            .format(instant.atZone(ZoneId.systemDefault()))
    }
}
