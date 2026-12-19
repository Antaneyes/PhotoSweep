package com.josh.photosweep.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class MediaFormattersTest {
    @Test
    fun fileSizeFormatsUnitsAndIgnoresNonPositiveValues() {
        assertEquals("", MediaFormatters.formatFileSize(0L, Locale.US))
        assertEquals("", MediaFormatters.formatFileSize(-50L, Locale.US))
        assertEquals("512 B", MediaFormatters.formatFileSize(512L, Locale.US))
        assertEquals("2 KB", MediaFormatters.formatFileSize(2048L, Locale.US))
        assertEquals("1.5 MB", MediaFormatters.formatFileSize(1_572_864L, Locale.US))
        assertEquals("2.00 GB", MediaFormatters.formatFileSize(2_147_483_648L, Locale.US))
    }

    @Test
    fun durationFormatsSecondsMinutesAndHours() {
        assertEquals("", MediaFormatters.formatDuration(0L))
        assertEquals("", MediaFormatters.formatDuration(-100L))
        assertEquals("0:01", MediaFormatters.formatDuration(450L))
        assertEquals("0:42", MediaFormatters.formatDuration(42_000L))
        assertEquals("3:05", MediaFormatters.formatDuration(185_000L))
        assertEquals("1:02:09", MediaFormatters.formatDuration(3_729_000L))
    }

    @Test
    fun dateIgnoresEpochZeroAndFormatsValidDates() {
        assertEquals("", MediaFormatters.formatDate(0L, Locale.US))
        assertEquals("", MediaFormatters.formatDate(1_000L, Locale.US))
        assertTrue(MediaFormatters.formatDate(1_700_000_000_000L, Locale.US).contains("2023"))
    }

    @Test
    fun resolutionIgnoresMissingDimensions() {
        assertEquals("", MediaFormatters.formatResolution(0, 1080))
        assertEquals("", MediaFormatters.formatResolution(1920, 0))
        assertEquals("1920 × 1080", MediaFormatters.formatResolution(1920, 1080))
    }

    @Test
    fun coverZoomHandlesZeroDimensionsAndClampsExtremeRatios() {
        assertEquals(1f, MediaFormatters.calculateCoverZoom(0, 1000, 500, 1000), 0.001f)
        assertEquals(1f, MediaFormatters.calculateCoverZoom(1000, 0, 500, 1000), 0.001f)
        assertEquals(1f, MediaFormatters.calculateCoverZoom(1000, 1000, 0, 1000), 0.001f)
        assertEquals(1f, MediaFormatters.calculateCoverZoom(1000, 1000, 500, 500), 0.001f)
        assertEquals(2f, MediaFormatters.calculateCoverZoom(2000, 1000, 500, 500), 0.001f)
        // Panorama 10:1 clamped to maxCoverZoom (default 3.5f)
        assertEquals(3.5f, MediaFormatters.calculateCoverZoom(10000, 1000, 500, 1000), 0.001f)
    }

    @Test
    fun clampPanKeepsZoomedImageWithinViewportBounds() {
        assertEquals(0f, MediaFormatters.clampPan(150f, 1000, 1f), 0.001f)
        assertEquals(500f, MediaFormatters.clampPan(900f, 1000, 2f), 0.001f)
        assertEquals(-500f, MediaFormatters.clampPan(-900f, 1000, 2f), 0.001f)
        assertEquals(120f, MediaFormatters.clampPan(120f, 1000, 2f), 0.001f)
    }
}
