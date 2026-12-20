package com.sani.docviewer.reader

import com.sani.docviewer.reader.data.RecentFile
import com.sani.docviewer.reader.data.RecentFilesStore
import com.sani.docviewer.reader.data.ThemeMode
import com.sani.docviewer.reader.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeHelpersTest {
    @Test
    fun starredFilesSortFirstThenByRecency() {
        val olderStar = RecentFile("content://1", "Alpha.pdf", "pdf", 100L, openedAt = 1000L, starred = true)
        val newestNormal = RecentFile("content://2", "Beta.docx", "docx", 200L, openedAt = 5000L, starred = false)
        val newerStar = RecentFile("content://3", "Gamma.xlsx", "xlsx", 300L, openedAt = 3000L, starred = true)
        val sorted = RecentFilesStore.sortFiles(listOf(newestNormal, olderStar, newerStar))
        assertEquals(listOf("content://3", "content://1", "content://2"), sorted.map { it.uri })
    }

    @Test
    fun filterMatchesNameCaseInsensitively() {
        val files = listOf(
            RecentFile("content://1", "Budget_2026.xlsx", "xlsx", 10L, 1L),
            RecentFile("content://2", "Invoice.pdf", "pdf", 10L, 2L)
        )
        assertEquals(listOf("Budget_2026.xlsx"), RecentFilesStore.filterByName(files, "budget").map { it.name })
        assertEquals(2, RecentFilesStore.filterByName(files, "  ").size)
    }

    @Test
    fun formatsSizeAndRelativeTimeCleanly() {
        assertEquals("Size unknown", Formatters.formatFileSize(0L))
        assertEquals("512 B", Formatters.formatFileSize(512L))
        assertEquals("12 KB", Formatters.formatFileSize(12 * 1024L))
        assertEquals("1.5 MB", Formatters.formatFileSize((1.5 * 1024 * 1024).toLong()))

        val now = 10_000_000_000L
        assertEquals("Just now", Formatters.relativeTime(now - 20_000L, now))
        assertEquals("5 min ago", Formatters.relativeTime(now - 5 * 60_000L, now))
        assertEquals("1 hour ago", Formatters.relativeTime(now - 75 * 60_000L, now))
        assertEquals("2 hours ago", Formatters.relativeTime(now - 2 * 60 * 60_000L, now))
        assertEquals("Yesterday", Formatters.relativeTime(now - 30 * 60 * 60_000L, now))
        assertEquals("3 days ago", Formatters.relativeTime(now - 3 * 24 * 60 * 60_000L, now))
    }

    @Test
    fun themeModeDefaultsToSystem() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("dark"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("unknown"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey(null))
    }
}
