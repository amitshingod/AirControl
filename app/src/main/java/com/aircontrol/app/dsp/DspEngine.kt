package com.aircontrol.app.dsp

import com.aircontrol.app.model.AnalyzerSnapshot
import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.EQ_FREQUENCIES_HZ
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Pure Kotlin real-time stereo DSP engine:
 * Preamp -> Bass Low-Shelf -> 10-Band Peaking EQ -> Treble High-Shelf
 * -> Mid/Side Stereo Width -> Balance -> 8D Auto-Pan LFO -> Soft Limiter -> Spectrum Analyzer
 *
 * Uses immutable config swapping for lock-free thread safety between UI and audio thread.
 */
class DspEngine {
    data class DspParams(
        val enabled: Boolean = true,
        val preampGain: Float = 1f,
        val bassBoostDb: Float = 0f,
        val trebleBoostDb: Float = 0f,
        val eqBandsDb: FloatArray = FloatArray(10),
        val stereoWidth: Float = 0.5f,
        val balance: Float = 0f,
        val autoPanEnabled: Boolean = false,
        val autoPanSpeedHz: Float = 0.18f,
        val autoPanDepth: Float = 0.75f,
        val softLimiterEnabled: Boolean = true
    ) {
        override fun equals(other: Any?): Boolean = this === other
        override fun hashCode(): Int = System.identityHashCode(this)
    }

    private val bassShelf = BiquadFilter()
    private val trebleShelf = BiquadFilter()
    private val eqFilters = Array(EQ_FREQUENCIES_HZ.size) { BiquadFilter() }

    val analyzer = SpectrumAnalyzer(fftSize = 256, barCount = 24)

    @Volatile
    private var activeParams = DspParams()
    @Volatile
    private var appliedParams: DspParams? = null
    @Volatile
    private var sampleRateHz = 44100f
    @Volatile
    private var channelCount = 2

    private var autoPanPhase = 0.0

    fun configure(sampleRate: Int, channels: Int) {
        if (sampleRate > 0) {
            sampleRateHz = sampleRate.toFloat()
            analyzer.setSampleRate(sampleRate)
        }
        if (channels > 0) {
            channelCount = channels
        }
        resetState()
        appliedParams = null
        syncFiltersIfNeeded(activeParams)
    }

    fun updateSettings(settings: DspSettings) {
        val bands = FloatArray(EQ_FREQUENCIES_HZ.size) { i ->
            settings.eqBandsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f)
        }
        val preampLinear = 10.0.pow(settings.preampDb.coerceIn(-12f, 12f) / 20.0).toFloat()
        activeParams = DspParams(
            enabled = settings.dspEnabled,
            preampGain = preampLinear,
            bassBoostDb = settings.bassBoost.coerceIn(0f, 1f) * 10f,
            trebleBoostDb = settings.trebleBoost.coerceIn(0f, 1f) * 8f,
            eqBandsDb = bands,
            stereoWidth = settings.stereoWidth.coerceIn(0f, 1f),
            balance = settings.balance.coerceIn(-1f, 1f),
            autoPanEnabled = settings.autoPanEnabled,
            autoPanSpeedHz = settings.autoPanSpeedHz.coerceIn(0.05f, 0.60f),
            autoPanDepth = settings.autoPanDepth.coerceIn(0f, 1f),
            softLimiterEnabled = settings.softLimiterEnabled
        )
    }

    fun resetState() {
        bassShelf.reset()
        trebleShelf.reset()
        eqFilters.forEach { it.reset() }
        analyzer.reset()
        autoPanPhase = 0.0
    }

    fun getAnalyzerSnapshot(isPlaying: Boolean): AnalyzerSnapshot = analyzer.snapshot(isPlaying)

    /**
     * Computes composite frequency response (dB) across the given frequencies for UI curve rendering.
     */
    fun computeCurveDb(frequenciesHz: FloatArray, settings: DspSettings, referenceRateHz: Float = 48000f): FloatArray {
        if (!settings.dspEnabled) return FloatArray(frequenciesHz.size)
        val tempBass = BiquadFilter().apply {
            setLowShelf(referenceRateHz, 85f, settings.bassBoost.coerceIn(0f, 1f) * 10f, 0.9f)
        }
        val tempTreble = BiquadFilter().apply {
            setHighShelf(referenceRateHz, 10000f, settings.trebleBoost.coerceIn(0f, 1f) * 8f, 0.9f)
        }
        val tempBands = Array(EQ_FREQUENCIES_HZ.size) { i ->
            BiquadFilter().apply {
                setPeakingEq(
                    sampleRate = referenceRateHz,
                    frequencyHz = EQ_FREQUENCIES_HZ[i],
                    gainDb = settings.eqBandsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f),
                    q = 1.41f
                )
            }
        }
        return FloatArray(frequenciesHz.size) { idx ->
            val f = frequenciesHz[idx]
            var total = settings.preampDb + tempBass.magnitudeDbAt(f, referenceRateHz) +
                tempTreble.magnitudeDbAt(f, referenceRateHz)
            for (band in tempBands) {
                total += band.magnitudeDbAt(f, referenceRateHz)
            }
            total
        }
    }

    private fun syncFiltersIfNeeded(params: DspParams) {
        if (appliedParams === params) return
        val sr = sampleRateHz
        bassShelf.setLowShelf(sr, 85f, params.bassBoostDb, 0.9f)
        trebleShelf.setHighShelf(sr, 10000f, params.trebleBoostDb, 0.9f)
        for (i in eqFilters.indices) {
            eqFilters[i].setPeakingEq(sr, EQ_FREQUENCIES_HZ[i], params.eqBandsDb[i], 1.41f)
        }
        appliedParams = params
    }

    /**
     * Processes interleaved float frames in-place.
     * Supports mono (1 ch), stereo (2 ch), and graceful per-channel EQ for >2 channels.
     */
    fun processFrames(interleaved: FloatArray, frameCount: Int, channels: Int) {
        val params = activeParams
        syncFiltersIfNeeded(params)

        if (!params.enabled) {
            var idx = 0
            for (f in 0 until frameCount) {
                val l = interleaved[idx]
                val r = if (channels >= 2) interleaved[idx + 1] else l
                analyzer.pushFrame(l, r, 0f, false)
                idx += channels
            }
            return
        }

        val sr = sampleRateHz.toDouble()
        val phaseInc = (2.0 * PI * params.autoPanSpeedHz) / sr
        val sideGain = params.stereoWidth * 2f

        // Smooth balance attenuation (0 dB peak on kept channel)
        val bal = params.balance
        val balL = if (bal > 0f) cos(bal * PI * 0.5).toFloat().coerceIn(0f, 1f) else 1f
        val balR = if (bal < 0f) cos(-bal * PI * 0.5).toFloat().coerceIn(0f, 1f) else 1f

        val doPreamp = abs(params.preampGain - 1f) > 0.001f
        val doBass = params.bassBoostDb > 0.05f
        val doTreble = params.trebleBoostDb > 0.05f
        val doWidth = channels == 2 && abs(params.stereoWidth - 0.5f) > 0.01f
        val doBalance = channels == 2 && abs(bal) > 0.01f
        val doAutoPan = channels == 2 && params.autoPanEnabled && params.autoPanDepth > 0.01f
        val doLimiter = params.softLimiterEnabled

        var idx = 0
        for (f in 0 until frameCount) {
            if (channels == 2) {
                var l = interleaved[idx]
                var r = interleaved[idx + 1]

                if (doPreamp) {
                    l *= params.preampGain
                    r *= params.preampGain
                }
                if (doBass) {
                    l = bassShelf.process(l, 0)
                    r = bassShelf.process(r, 1)
                }
                for (b in eqFilters.indices) {
                    if (abs(params.eqBandsDb[b]) >= 0.05f) {
                        val filter = eqFilters[b]
                        l = filter.process(l, 0)
                        r = filter.process(r, 1)
                    }
                }
                if (doTreble) {
                    l = trebleShelf.process(l, 0)
                    r = trebleShelf.process(r, 1)
                }

                // Mid/Side Stereo Width
                if (doWidth) {
                    val mid = 0.5f * (l + r)
                    val side = 0.5f * (l - r) * sideGain
                    l = mid + side
                    r = mid - side
                }

                // Stereo Balance
                if (doBalance) {
                    l *= balL
                    r *= balR
                }

                // 8D Stereo Auto-Pan LFO (honest software stereo rotation)
                var panPos = 0f
                if (doAutoPan) {
                    val rawWave = sin(autoPanPhase).toFloat()
                    autoPanPhase += phaseInc
                    if (autoPanPhase >= 2.0 * PI) autoPanPhase -= 2.0 * PI

                    panPos = rawWave * params.autoPanDepth
                    // Subtle ear-to-ear sweep keeping a floor so neither ear feels fully dead
                    val panNorm = (panPos + 1f) * 0.5f // 0 (left) .. 1 (right)
                    val gL = cos(panNorm * PI * 0.42).toFloat().coerceIn(0.18f, 1f)
                    val gR = sin(panNorm * PI * 0.42 + PI * 0.08).toFloat().coerceIn(0.18f, 1f)
                    // Subtle cross-feed keeps center vocals warm during panning
                    val dryMix = 1f - params.autoPanDepth * 0.65f
                    val newL = l * (dryMix + (1f - dryMix) * gL * 1.18f)
                    val newR = r * (dryMix + (1f - dryMix) * gR * 1.18f)
                    l = newL
                    r = newR
                }

                var limiterHit = false
                if (doLimiter) {
                    if (abs(l) > 0.96f || abs(r) > 0.96f) limiterHit = true
                    l = softLimit(l)
                    r = softLimit(r)
                } else {
                    if (abs(l) > 1f || abs(r) > 1f) limiterHit = true
                    l = l.coerceIn(-1f, 1f)
                    r = r.coerceIn(-1f, 1f)
                }

                interleaved[idx] = l
                interleaved[idx + 1] = r
                analyzer.pushFrame(l, r, panPos, limiterHit)
            } else {
                var limiterHit = false
                for (c in 0 until channels) {
                    var s = interleaved[idx + c]
                    if (doPreamp) s *= params.preampGain
                    if (doBass) s = bassShelf.process(s, c)
                    for (b in eqFilters.indices) {
                        if (abs(params.eqBandsDb[b]) >= 0.05f) {
                            s = eqFilters[b].process(s, c)
                        }
                    }
                    if (doTreble) s = trebleShelf.process(s, c)
                    if (doLimiter) {
                        if (abs(s) > 0.96f) limiterHit = true
                        s = softLimit(s)
                    } else {
                        if (abs(s) > 1f) limiterHit = true
                        s = s.coerceIn(-1f, 1f)
                    }
                    interleaved[idx + c] = s
                }
                val first = interleaved[idx]
                val second = if (channels >= 2) interleaved[idx + 1] else first
                analyzer.pushFrame(first, second, 0f, limiterHit)
            }
            idx += channels
        }
    }

    private fun softLimit(x: Float): Float {
        val threshold = 0.88f
        val ax = abs(x)
        if (ax <= threshold) return x
        val headroom = 1f - threshold
        val shaped = threshold + headroom * tanh(((ax - threshold) / headroom).toDouble()).toFloat()
        return (if (x < 0f) -shaped else shaped).coerceIn(-0.998f, 0.998f)
    }
}
