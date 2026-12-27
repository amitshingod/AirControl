package com.aircontrol.app.model

import androidx.compose.runtime.Immutable

/**
 * Standard 10-band ISO graphic equalizer center frequencies (Hz).
 */
val EQ_FREQUENCIES_HZ: List<Float> = listOf(
    31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
)

val EQ_BAND_LABELS: List<String> = listOf(
    "31", "62", "125", "250", "500", "1K", "2K", "4K", "8K", "16K"
)

const val EQ_MIN_DB = -12f
const val EQ_MAX_DB = 12f
const val PREAMP_MIN_DB = -12f
const val PREAMP_MAX_DB = 12f

enum class RepeatModeOption {
    OFF, ALL, ONE
}

enum class SleepTimerOption(val label: String, val durationMs: Long, val endOfTrack: Boolean = false) {
    OFF("Off", 0L),
    MIN_15("15 min", 15 * 60_000L),
    MIN_30("30 min", 30 * 60_000L),
    MIN_45("45 min", 45 * 60_000L),
    MIN_60("60 min", 60 * 60_000L),
    END_OF_TRACK("End of track", 0L, endOfTrack = true)
}

@Immutable
data class TrackInfo(
    val uri: String,
    val title: String,
    val artist: String = "Local Audio",
    val album: String = "",
    val durationMs: Long = 0L,
    val mimeType: String = "",
    val bitrateKbps: Int = 0,
    val sampleRateHz: Int = 0,
    val sizeBytes: Long = 0L
) {
    val formatBadge: String
        get() {
            val parts = mutableListOf<String>()
            val ext = when {
                mimeType.contains("flac", ignoreCase = true) -> "FLAC"
                mimeType.contains("mpeg", ignoreCase = true) || mimeType.contains("mp3", ignoreCase = true) -> "MP3"
                mimeType.contains("mp4", ignoreCase = true) || mimeType.contains("aac", ignoreCase = true) || mimeType.contains("m4a", ignoreCase = true) -> "AAC"
                mimeType.contains("wav", ignoreCase = true) -> "WAV"
                mimeType.contains("ogg", ignoreCase = true) || mimeType.contains("vorbis", ignoreCase = true) -> "OGG"
                mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                else -> mimeType.substringAfter('/').uppercase().takeIf { it.isNotBlank() } ?: "AUDIO"
            }
            parts.add(ext)
            if (sampleRateHz > 0) {
                val khz = if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz"
                else String.format(java.util.Locale.US, "%.1f kHz", sampleRateHz / 1000f)
                parts.add(khz)
            }
            if (bitrateKbps > 0) {
                parts.add("$bitrateKbps kbps")
            }
            return parts.joinToString(" • ")
        }
}

@Immutable
data class EqPreset(
    val name: String,
    val bandsDb: List<Float>,
    val bassBoost: Float = 0f,
    val trebleBoost: Float = 0f,
    val stereoWidth: Float = 0.5f,
    val isCustom: Boolean = false
)

object BuiltInPresets {
    val all: List<EqPreset> = listOf(
        EqPreset(
            name = "Flat",
            bandsDb = listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)
        ),
        EqPreset(
            name = "Bass Boost",
            bandsDb = listOf(6.5f, 5.5f, 4f, 1.5f, 0f, 0f, 0.5f, 1f, 1.5f, 1f),
            bassBoost = 0.45f
        ),
        EqPreset(
            name = "Deep Sub",
            bandsDb = listOf(8f, 7f, 4.5f, 1f, -0.5f, -0.5f, 0f, 1f, 2f, 2f),
            bassBoost = 0.70f,
            stereoWidth = 0.58f
        ),
        EqPreset(
            name = "Vocal",
            bandsDb = listOf(-2f, -1.5f, -0.5f, 1.5f, 3.5f, 4.5f, 4f, 2.5f, 1f, 0f),
            stereoWidth = 0.48f
        ),
        EqPreset(
            name = "Pop",
            bandsDb = listOf(-1f, 1.5f, 3.5f, 4f, 2.5f, 0f, -1f, -0.5f, 1.5f, 2.5f),
            stereoWidth = 0.55f
        ),
        EqPreset(
            name = "Rock",
            bandsDb = listOf(4.5f, 3.5f, 2f, 0.5f, -1f, -0.5f, 1.5f, 3.5f, 4.5f, 4f),
            bassBoost = 0.25f,
            trebleBoost = 0.20f
        ),
        EqPreset(
            name = "Electronic",
            bandsDb = listOf(5.5f, 4.5f, 2f, 0f, -1.5f, 1.5f, 0.5f, 2f, 4.5f, 5f),
            bassBoost = 0.40f,
            trebleBoost = 0.25f,
            stereoWidth = 0.68f
        ),
        EqPreset(
            name = "Hip-Hop",
            bandsDb = listOf(6f, 5f, 2.5f, 1f, -0.5f, -0.5f, 1.5f, 2f, 3f, 2f),
            bassBoost = 0.55f
        ),
        EqPreset(
            name = "Classical",
            bandsDb = listOf(3.5f, 2.5f, 1.5f, 0.5f, -1f, -1f, 0f, 2f, 3.5f, 4f),
            stereoWidth = 0.66f
        ),
        EqPreset(
            name = "Acoustic",
            bandsDb = listOf(3f, 2.5f, 1.5f, 0.5f, 1.5f, 1.5f, 2.5f, 3f, 2.5f, 1.5f),
            stereoWidth = 0.54f
        ),
        EqPreset(
            name = "Podcast",
            bandsDb = listOf(-4f, -3f, -1f, 2f, 4.5f, 5f, 4f, 1.5f, -1f, -2f),
            stereoWidth = 0.35f
        ),
        EqPreset(
            name = "Night Mode",
            bandsDb = listOf(-3f, -2f, 0f, 1.5f, 2f, 2f, 1f, -0.5f, -2f, -3f),
            bassBoost = 0.1f,
            stereoWidth = 0.45f
        )
    )
}

@Immutable
data class DspSettings(
    val dspEnabled: Boolean = true,
    val preampDb: Float = 0f,
    val eqBandsDb: List<Float> = List(10) { 0f },
    val activePresetName: String = "Flat",
    val bassBoost: Float = 0f,
    val trebleBoost: Float = 0f,
    val stereoWidth: Float = 0.5f,
    val balance: Float = 0f,
    val autoPanEnabled: Boolean = false,
    val autoPanSpeedHz: Float = 0.18f,
    val autoPanDepth: Float = 0.75f,
    val softLimiterEnabled: Boolean = true,
    val hardwareEffectsEnabled: Boolean = false,
    val hwBassBoost: Float = 0f,
    val hwVirtualizer: Float = 0f,
    val hwLoudnessMb: Int = 0,
    val hwEqBandsDb: List<Float> = emptyList(),
    val hwPresetIndex: Int = -1,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f
)

@Immutable
data class AnalyzerSnapshot(
    val spectrum: FloatArray = FloatArray(24),
    val peakLeft: Float = 0f,
    val peakRight: Float = 0f,
    val rmsLeft: Float = 0f,
    val rmsRight: Float = 0f,
    val autoPanPosition: Float = 0f,
    val limiterActive: Boolean = false
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AnalyzerSnapshot) return false
        return spectrum.contentEquals(other.spectrum) &&
            peakLeft == other.peakLeft &&
            peakRight == other.peakRight &&
            rmsLeft == other.rmsLeft &&
            rmsRight == other.rmsRight &&
            autoPanPosition == other.autoPanPosition &&
            limiterActive == other.limiterActive
    }

    override fun hashCode(): Int {
        var result = spectrum.contentHashCode()
        result = 31 * result + peakLeft.hashCode()
        result = 31 * result + peakRight.hashCode()
        result = 31 * result + rmsLeft.hashCode()
        result = 31 * result + rmsRight.hashCode()
        result = 31 * result + autoPanPosition.hashCode()
        result = 31 * result + limiterActive.hashCode()
        return result
    }
}

@Immutable
data class OutputDeviceInfo(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val category: DeviceCategory,
    val sampleRates: List<Int>,
    val channelCounts: List<Int>,
    val isBluetooth: Boolean,
    val isActive: Boolean
)

enum class DeviceCategory {
    BLUETOOTH, WIRED, USB, SPEAKER, OTHER
}

@Immutable
data class BluetoothBondedDevice(
    val name: String,
    val addressMasked: String,
    val deviceClassLabel: String
)

@Immutable
data class HardwareEffectCapabilities(
    val audioSessionId: Int = 0,
    val eqSupported: Boolean = false,
    val eqBandCount: Int = 0,
    val eqCenterFreqHz: List<Int> = emptyList(),
    val eqMinDb: Float = -15f,
    val eqMaxDb: Float = 15f,
    val eqPresets: List<String> = emptyList(),
    val bassBoostSupported: Boolean = false,
    val bassStrengthSupported: Boolean = false,
    val virtualizerSupported: Boolean = false,
    val virtualizerStrengthSupported: Boolean = false,
    val loudnessEnhancerSupported: Boolean = false,
    val hardwareSampleRateHz: Int = 0,
    val optimalBufferFrames: Int = 0,
    val statusNote: String = "Play a track to probe system AudioEffect drivers."
)

@Immutable
data class PlayerUiState(
    val queue: List<TrackInfo> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModeOption = RepeatModeOption.OFF,
    val statusMessage: String = "Choose audio files to start listening",
    val errorMessage: String? = null,
    val audioSessionId: Int = 0,
    val dsp: DspSettings = DspSettings(),
    val customPresets: List<EqPreset> = emptyList(),
    val analyzer: AnalyzerSnapshot = AnalyzerSnapshot(),
    val sleepTimerOption: SleepTimerOption = SleepTimerOption.OFF,
    val sleepRemainingMs: Long = 0L,
    val mediaVolume: Int = 0,
    val maxMediaVolume: Int = 15,
    val isMuted: Boolean = false,
    val outputDevices: List<OutputDeviceInfo> = emptyList(),
    val bluetoothPermissionGranted: Boolean = false,
    val bondedBluetoothDevices: List<BluetoothBondedDevice> = emptyList(),
    val hardwareCaps: HardwareEffectCapabilities = HardwareEffectCapabilities()
) {
    val currentTrack: TrackInfo?
        get() = queue.getOrNull(currentIndex)

    val hasTrack: Boolean
        get() = currentTrack != null

    val allPresets: List<EqPreset>
        get() = BuiltInPresets.all + customPresets

    val totalQueueDurationMs: Long
        get() = queue.sumOf { it.durationMs.coerceAtLeast(0L) }
}
