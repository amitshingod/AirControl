package com.aircontrol.app.dsp

import android.content.Context
import android.media.AudioManager
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.HardwareEffectCapabilities
import kotlin.math.roundToInt

/**
 * Safe controller for optional Android system AudioEffect drivers.
 * Fixes the original 0..10 scaling bug (now properly maps 0f..1f -> 0..1000),
 * re-applies settings whenever audioSessionId changes, and reports exact device capabilities.
 */
@Suppress("DEPRECATION")
class HardwareEffectsController(context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var eq: Equalizer? = null
    private var bass: BassBoost? = null
    private var virtualizer: Virtualizer? = null
    private var loudness: LoudnessEnhancer? = null
    private var currentSessionId: Int = 0
    private var lastSettings: DspSettings = DspSettings()

    @Volatile
    var capabilities: HardwareEffectCapabilities = readSystemAudioDefaults()
        private set

    private fun readSystemAudioDefaults(): HardwareEffectCapabilities {
        val sr = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0
        val buf = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0
        return HardwareEffectCapabilities(
            hardwareSampleRateHz = sr,
            optimalBufferFrames = buf
        )
    }

    @Synchronized
    fun attach(sessionId: Int, settings: DspSettings): HardwareEffectCapabilities {
        lastSettings = settings
        if (sessionId == 0) {
            release()
            capabilities = readSystemAudioDefaults().copy(
                statusNote = "Play a track to attach and probe system AudioEffects."
            )
            return capabilities
        }
        if (sessionId == currentSessionId && (eq != null || bass != null || virtualizer != null || loudness != null)) {
            applySettings(settings)
            return capabilities
        }

        release()
        currentSessionId = sessionId

        val notes = mutableListOf<String>()

        try {
            eq = Equalizer(0, sessionId)
        } catch (e: Exception) {
            notes += "EQ unavailable (${e.javaClass.simpleName})"
        }
        try {
            bass = BassBoost(0, sessionId)
        } catch (e: Exception) {
            notes += "BassBoost unavailable (${e.javaClass.simpleName})"
        }
        try {
            virtualizer = Virtualizer(0, sessionId)
        } catch (e: Exception) {
            notes += "Virtualizer unavailable (${e.javaClass.simpleName})"
        }
        try {
            loudness = LoudnessEnhancer(sessionId)
        } catch (e: Exception) {
            notes += "LoudnessEnhancer unavailable (${e.javaClass.simpleName})"
        }

        val sr = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull() ?: 0
        val buf = audioManager.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)?.toIntOrNull() ?: 0

        val eqRef = eq
        val bandCount = try { eqRef?.numberOfBands?.toInt() ?: 0 } catch (_: Exception) { 0 }
        val centerFreqs = try {
            if (eqRef != null) {
                List(bandCount) { i -> (eqRef.getCenterFreq(i.toShort()) / 1000) }
            } else emptyList()
        } catch (_: Exception) { emptyList() }
        val levelRange = try { eqRef?.bandLevelRange } catch (_: Exception) { null }
        val minDb = if (levelRange != null && levelRange.size >= 2) levelRange[0] / 100f else -15f
        val maxDb = if (levelRange != null && levelRange.size >= 2) levelRange[1] / 100f else 15f
        val presets = try {
            if (eqRef != null) {
                val count = eqRef.numberOfPresets.toInt()
                List(count) { i -> eqRef.getPresetName(i.toShort()) }
            } else emptyList()
        } catch (_: Exception) { emptyList() }

        capabilities = HardwareEffectCapabilities(
            audioSessionId = sessionId,
            eqSupported = eqRef != null && bandCount > 0,
            eqBandCount = bandCount,
            eqCenterFreqHz = centerFreqs,
            eqMinDb = minDb,
            eqMaxDb = maxDb,
            eqPresets = presets,
            bassBoostSupported = bass != null,
            bassStrengthSupported = try { bass?.strengthSupported ?: false } catch (_: Exception) { false },
            virtualizerSupported = virtualizer != null,
            virtualizerStrengthSupported = try { virtualizer?.strengthSupported ?: false } catch (_: Exception) { false },
            loudnessEnhancerSupported = loudness != null,
            hardwareSampleRateHz = sr,
            optimalBufferFrames = buf,
            statusNote = if (notes.isEmpty()) "System AudioEffects attached to session #$sessionId."
            else notes.joinToString(" • ")
        )

        applySettings(settings)
        return capabilities
    }

    @Synchronized
    fun applySettings(settings: DspSettings) {
        lastSettings = settings
        val enabled = settings.hardwareEffectsEnabled

        try {
            eq?.let { effect ->
                effect.enabled = enabled
                if (enabled) {
                    val count = effect.numberOfBands.toInt()
                    val presetIdx = settings.hwPresetIndex
                    if (presetIdx >= 0 && presetIdx < effect.numberOfPresets) {
                        effect.usePreset(presetIdx.toShort())
                    } else if (settings.hwEqBandsDb.isNotEmpty()) {
                        val range = effect.bandLevelRange
                        val minMb = range[0].toInt()
                        val maxMb = range[1].toInt()
                        for (i in 0 until count) {
                            val db = settings.hwEqBandsDb.getOrElse(i) { 0f }
                            val mb = (db * 100f).roundToInt().coerceIn(minMb, maxMb)
                            effect.setBandLevel(i.toShort(), mb.toShort())
                        }
                    }
                }
            }
        } catch (_: Exception) {}

        try {
            bass?.let { effect ->
                effect.enabled = enabled && settings.hwBassBoost > 0.005f
                if (effect.strengthSupported) {
                    // FIXED: Properly scale 0f..1f to 0..1000 (was wrongly * 10 in v1.0!)
                    val strength = (settings.hwBassBoost.coerceIn(0f, 1f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                    effect.setStrength(strength)
                }
            }
        } catch (_: Exception) {}

        try {
            virtualizer?.let { effect ->
                effect.enabled = enabled && settings.hwVirtualizer > 0.005f
                if (effect.strengthSupported) {
                    // FIXED: Properly scale 0f..1f to 0..1000 (was wrongly * 10 in v1.0!)
                    val strength = (settings.hwVirtualizer.coerceIn(0f, 1f) * 1000f).roundToInt().coerceIn(0, 1000).toShort()
                    effect.setStrength(strength)
                }
            }
        } catch (_: Exception) {}

        try {
            loudness?.let { effect ->
                val gainMb = settings.hwLoudnessMb.coerceIn(0, 1000)
                effect.enabled = enabled && gainMb > 0
                effect.setTargetGain(gainMb)
            }
        } catch (_: Exception) {}
    }

    @Synchronized
    fun release() {
        try { eq?.release() } catch (_: Exception) {}
        try { bass?.release() } catch (_: Exception) {}
        try { virtualizer?.release() } catch (_: Exception) {}
        try { loudness?.release() } catch (_: Exception) {}
        eq = null
        bass = null
        virtualizer = null
        loudness = null
        currentSessionId = 0
    }
}
