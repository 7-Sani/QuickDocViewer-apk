package com.sani.docviewer.reader.util

import java.util.Locale

object Formatters {
    fun formatFileSize(bytes: Long, unknownLabel: String = "Size unknown"): String {
        return when {
            bytes <= 0L -> unknownLabel
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
    }

    fun relativeTime(
        timeMs: Long,
        nowMs: Long = System.currentTimeMillis(),
        justNowLabel: String = "Just now",
        oneHourAgoLabel: String = "1 hour ago",
        yesterdayLabel: String = "Yesterday"
    ): String {
        val minutes = ((nowMs - timeMs) / 60_000L).coerceAtLeast(0L)
        return when {
            minutes < 1L -> justNowLabel
            minutes < 60L -> "$minutes min ago"
            minutes < 120L -> oneHourAgoLabel
            minutes < 1440L -> "${minutes / 60L} hours ago"
            minutes < 2880L -> yesterdayLabel
            else -> "${minutes / 1440L} days ago"
        }
    }
}
