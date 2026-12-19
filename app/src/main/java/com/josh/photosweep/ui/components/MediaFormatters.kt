package com.josh.photosweep.ui.components

import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object MediaFormatters {
    fun formatFileSize(bytes: Long, locale: Locale = Locale.getDefault()): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(locale, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(locale, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(locale, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    /** Número con separador de miles según el idioma (9986 → "9.986" en español). */
    fun formatCount(value: Int, locale: Locale = Locale.getDefault()): String {
        if (value < 1000) return value.toString()
        val symbols = java.text.DecimalFormatSymbols.getInstance(locale)
        // java.text agrupa siempre (también 4 cifras): "9.986".
        return java.text.DecimalFormat("#,##0", symbols).format(value)
    }

    /** Cabecera de mes para agrupar las galerías ("Diciembre 2024"). */
    fun formatMonth(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        if (timestampMs <= 86_400_000L) return "Sin fecha"
        val text = java.text.SimpleDateFormat("LLLL yyyy", locale).format(Date(timestampMs))
        return text.replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return ""
        val totalSeconds = (durationMs / 1_000L).coerceAtLeast(1L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDate(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        // Ignore missing/epoch-zero timestamps so we never show "1 de enero de 1970".
        if (timestampMs <= 86_400_000L) return ""
        return DateFormat.getDateInstance(DateFormat.LONG, locale).format(Date(timestampMs))
    }

    fun formatShortDate(timestampMs: Long, locale: Locale = Locale.getDefault()): String {
        if (timestampMs <= 86_400_000L) return ""
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(timestampMs))
    }

    fun formatResolution(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return ""
        return "$width × $height"
    }

    /**
     * Computes the scale factor required to fill [viewportWidth]x[viewportHeight]
     * when an image of [imageWidth]x[imageHeight] is laid out with ContentScale.Fit.
     * Safely falls back to 1f for unknown/zero dimensions.
     */
    fun calculateCoverZoom(
        imageWidth: Int,
        imageHeight: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        maxCoverZoom: Float = 3.5f
    ): Float {
        if (imageWidth <= 0 || imageHeight <= 0 || viewportWidth <= 0 || viewportHeight <= 0) {
            return 1f
        }
        val imageAspect = imageWidth.toFloat() / imageHeight.toFloat()
        val viewportAspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        if (!imageAspect.isFinite() || !viewportAspect.isFinite() || imageAspect <= 0f || viewportAspect <= 0f) {
            return 1f
        }
        return max(imageAspect / viewportAspect, viewportAspect / imageAspect)
            .coerceIn(1f, maxCoverZoom)
    }

    /**
     * Clamps pan offsets so a zoomed image cannot be dragged completely outside its viewport.
     */
    fun clampPan(pan: Float, viewportExtent: Int, zoom: Float): Float {
        if (viewportExtent <= 0 || zoom <= 1f) return 0f
        val maxOffset = (viewportExtent * (zoom - 1f)) / 2f
        return pan.coerceIn(-maxOffset, maxOffset)
    }
}
