package com.aircontrol.app.util

import com.aircontrol.app.model.BuiltInPresets
import com.aircontrol.app.model.EQ_BAND_LABELS
import com.aircontrol.app.model.EQ_FREQUENCIES_HZ
import com.aircontrol.app.model.TrackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersAndPresetsTest {

    @Test
    fun formatTimeHandlesSecondsMinutesAndHours() {
        assertEquals("0:00", Formatters.formatTime(0L))
        assertEquals("0:00", Formatters.formatTime(-5000L))
        assertEquals("0:42", Formatters.formatTime(42_000L))
        assertEquals("3:05", Formatters.formatTime(185_000L))
        assertEquals("1:02:03", Formatters.formatTime((3600 + 123) * 1000L))
    }

    @Test
    fun formatDbAndPercentAndSpeed() {
        assertEquals("0.0 dB", Formatters.formatDb(0.01f))
        assertEquals("+6.5 dB", Formatters.formatDb(6.5f))
        assertEquals("-3.2 dB", Formatters.formatDb(-3.2f))
        assertEquals("75%", Formatters.formatPercent(0.75f))
        assertEquals("100%", Formatters.formatPercent(1.5f))
        assertEquals("0%", Formatters.formatPercent(-0.2f))
        assertEquals("1.0x", Formatters.formatSpeed(1.0f))
        assertEquals("1.25x", Formatters.formatSpeed(1.25f))
        assertEquals("1.5x", Formatters.formatSpeed(1.5f))
    }

    @Test
    fun builtInPresetsHaveValid10BandDefinitions() {
        assertEquals(10, EQ_FREQUENCIES_HZ.size)
        assertEquals(10, EQ_BAND_LABELS.size)
        assertTrue(BuiltInPresets.all.size >= 10)
        BuiltInPresets.all.forEach { preset ->
            assertEquals("Preset ${preset.name} must have 10 bands", 10, preset.bandsDb.size)
            preset.bandsDb.forEach { db ->
                assertTrue("Band out of range in ${preset.name}: $db", db in -12f..12f)
            }
        }
    }

    @Test
    fun trackInfoFormatBadgeBuildsReadableString() {
        val flac = TrackInfo(
            uri = "content://test/1",
            title = "Song",
            mimeType = "audio/flac",
            sampleRateHz = 48000,
            bitrateKbps = 1411
        )
        assertEquals("FLAC • 48 kHz • 1411 kbps", flac.formatBadge)

        val mp3 = TrackInfo(
            uri = "content://test/2",
            title = "Track",
            mimeType = "audio/mpeg",
            sampleRateHz = 44100,
            bitrateKbps = 320
        )
        assertEquals("MP3 • 44.1 kHz • 320 kbps", mp3.formatBadge)
    }
}
