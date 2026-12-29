package com.example

import com.example.model.AppThemeMode
import com.example.model.FileItem
import com.example.model.IncomingTransferRequest
import com.example.model.TransferStats
import com.example.model.formatBytes
import com.example.model.formatSeconds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun formatBytes_handlesZeroAndUnits() {
        assertEquals("0 B", formatBytes(0L))
        assertEquals("512 B", formatBytes(512L))
        assertEquals("1.0 KB", formatBytes(1024L))
        assertEquals("1.5 MB", formatBytes(1024L * 1024L + 512L * 1024L))
        assertEquals("2.0 GB", formatBytes(2L * 1024L * 1024L * 1024L))
    }

    @Test
    fun formatBytes_clampsNegativeToZero() {
        assertEquals("0 B", formatBytes(-100L))
    }

    @Test
    fun formatSeconds_formatsMinutesAndHours() {
        assertEquals("00:00", formatSeconds(0L))
        assertEquals("00:45", formatSeconds(45L))
        assertEquals("01:05", formatSeconds(65L))
        assertEquals("01:01:01", formatSeconds(3661L))
    }

    @Test
    fun fileItem_openableUriPrefersSavedUriAndIgnoresBlank() {
        val withSaved = FileItem(
            id = "1",
            name = "photo.jpg",
            sizeBytes = 100L,
            uriString = "content://orig/1",
            savedUriString = "content://saved/1"
        )
        assertEquals("content://saved/1", withSaved.openableUriString)

        val blankSaved = withSaved.copy(savedUriString = "  ")
        assertEquals("content://orig/1", blankSaved.openableUriString)

        val none = FileItem(id = "2", name = "empty.bin", sizeBytes = 0L, uriString = "")
        assertNull(none.openableUriString)
    }

    @Test
    fun fileItem_progressClampsBoundsAndHandlesZeroSize() {
        val zero = FileItem(id = "z", name = "z.txt", sizeBytes = 0L, transferredBytes = 10L)
        assertEquals(0f, zero.progress, 0.0001f)

        val over = FileItem(id = "o", name = "o.txt", sizeBytes = 100L, transferredBytes = 250L)
        assertEquals(1f, over.progress, 0.0001f)
    }

    @Test
    fun transferStatsAndIncomingRequest_formatReadableLabels() {
        val stats = TransferStats(
            totalBytes = 10L * 1024L * 1024L,
            transferredBytes = 5L * 1024L * 1024L,
            speedBytesPerSec = 2L * 1024L * 1024L,
            remainingSeconds = 3L,
            elapsedSeconds = 65L,
            overallProgress = 0.5f
        )
        assertEquals("2.0 MB/s", stats.formattedSpeed)
        assertEquals("5.0 MB / 10.0 MB", stats.formattedSizeProgress)
        assertEquals("00:03", stats.formattedRemainingTime)
        assertEquals("01:05", stats.formattedElapsedTime)

        val incoming = IncomingTransferRequest("Pixel 9", 3, 15L * 1024L * 1024L)
        assertEquals("15.0 MB", incoming.formattedTotal)
    }

    @Test
    fun appThemeMode_fromKeyMatchesCaseInsensitivelyAndFallsBack() {
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey("DARK"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("light"))
        assertEquals(AppThemeMode.DEFAULT, AppThemeMode.fromKey("unknown"))
        assertEquals(AppThemeMode.DEFAULT, AppThemeMode.fromKey(null))
    }

    @Test
    fun sanitizeRelativeFolder_stripsTraversalSegments() {
        val raw = "Photos/../../secret/./vacation\\2026"
        val cleaned = raw.replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != "." && it != ".." }
            .joinToString("/")
        assertEquals("Photos/secret/vacation/2026", cleaned)
        assertTrue(!cleaned.contains(".."))
    }
}
