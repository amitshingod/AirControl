package com.aircontrol.app.util

import java.util.Locale

object Formatters {
    fun formatTime(ms: Long): String {
        val safeMs = ms.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDb(db: Float): String {
        val rounded = if (kotlin.math.abs(db) < 0.05f) 0f else db
        val sign = if (rounded > 0f) "+" else ""
        return String.format(Locale.US, "%s%.1f dB", sign, rounded)
    }

    fun formatPercent(value: Float): String {
        val clamped = value.coerceIn(0f, 1f)
        return "${kotlin.math.round(clamped * 100f).toInt()}%"
    }

    fun formatSpeed(speed: Float): String {
        val s = String.format(Locale.US, "%.2f", speed)
        return when {
            s.endsWith(".00") -> "${s.dropLast(1)}x"
            s.endsWith("0") -> "${s.dropLast(1)}x"
            else -> "${s}x"
        }
    }

    fun formatHz(hz: Float): String {
        return if (hz >= 1000f) {
            val k = hz / 1000f
            if (k % 1f == 0f) "${k.toInt()} kHz" else String.format(Locale.US, "%.1f kHz", k)
        } else {
            "${hz.toInt()} Hz"
        }
    }
}
