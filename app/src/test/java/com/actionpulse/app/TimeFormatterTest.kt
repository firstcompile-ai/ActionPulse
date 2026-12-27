package com.actionpulse.app

import com.actionpulse.app.core.util.TimeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class TimeFormatterTest {

    @Test
    fun formatsDurationsAccurately() {
        assertEquals("0s", TimeFormatter.formatDurationSeconds(0))
        assertEquals("42s", TimeFormatter.formatDurationSeconds(42))
        assertEquals("2m 5s", TimeFormatter.formatDurationSeconds(125))
        assertEquals("1h 1m 5s", TimeFormatter.formatDurationSeconds(3665))
        assertEquals("—", TimeFormatter.formatDurationSeconds(-1))
    }

    @Test
    fun formatsRunDurationForActiveAndCompletedRuns() {
        val start = "2026-12-27T12:00:00Z"
        val end = "2026-12-27T12:03:15Z"
        val now = Instant.parse("2026-12-27T12:01:30Z")

        assertEquals("3m 15s", TimeFormatter.formatRunDuration(start, end, isActive = false, now = now))
        assertEquals("1m 30s", TimeFormatter.formatRunDuration(start, end, isActive = true, now = now))
    }

    @Test
    fun formatsBytesCleanly() {
        assertEquals("512 B", TimeFormatter.formatBytes(512))
        assertEquals("2 KB", TimeFormatter.formatBytes(2048))
        assertEquals("1.5 MB", TimeFormatter.formatBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun formatsRelativeTime() {
        val now = Instant.parse("2026-12-27T12:10:00Z")
        assertEquals("just now", TimeFormatter.relativeTime("2026-12-27T12:09:40Z", now))
        assertEquals("5m ago", TimeFormatter.relativeTime("2026-12-27T12:05:00Z", now))
        assertEquals("2h ago", TimeFormatter.relativeTime("2026-12-27T10:10:00Z", now))
    }
}
