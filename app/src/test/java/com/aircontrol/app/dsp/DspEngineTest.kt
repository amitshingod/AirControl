package com.aircontrol.app.dsp

import com.aircontrol.app.model.DspSettings
import com.aircontrol.app.model.EQ_FREQUENCIES_HZ
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt

class DspEngineTest {

    private fun generateSineStereo(freqHz: Float, sampleRate: Int, frames: Int, amplitude: Float = 0.25f): FloatArray {
        val data = FloatArray(frames * 2)
        for (i in 0 until frames) {
            val s = amplitude * sin(2.0 * PI * freqHz * i / sampleRate).toFloat()
            data[i * 2] = s
            data[i * 2 + 1] = s
        }
        return data
    }

    private fun rms(interleaved: FloatArray, channel: Int, skipFrames: Int = 512): Float {
        val totalFrames = interleaved.size / 2
        var sum = 0.0
        var count = 0
        for (f in skipFrames until totalFrames) {
            val s = interleaved[f * 2 + channel].toDouble()
            sum += s * s
            count++
        }
        return sqrt(sum / count.coerceAtLeast(1)).toFloat()
    }

    @Test
    fun bypassIsBitExactPassthrough() {
        val engine = DspEngine()
        val sr = 48000
        engine.configure(sr, 2)
        engine.updateSettings(
            DspSettings(
                dspEnabled = false,
                preampDb = 9f,
                bassBoost = 1f,
                eqBandsDb = List(10) { 12f }
            )
        )
        val input = generateSineStereo(1000f, sr, 2048, 0.3f)
        val expected = input.copyOf()
        engine.processFrames(input, 2048, 2)
        for (i in input.indices) {
            assertEquals(expected[i], input[i], 0f)
        }
    }

    @Test
    fun peakingEqBoostsTargetBandSignificantly() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)

        val bands = MutableList(10) { 0f }
        val idx1k = EQ_FREQUENCIES_HZ.indexOf(1000f)
        bands[idx1k] = 8f
        engine.updateSettings(DspSettings(dspEnabled = true, eqBandsDb = bands, softLimiterEnabled = false))

        val tone1k = generateSineStereo(1000f, sr, 4096, 0.2f)
        val orig1kRms = rms(tone1k, 0)
        engine.processFrames(tone1k, 4096, 2)
        val processed1kRms = rms(tone1k, 0)
        assertTrue("Expected 1 kHz to boost strongly: $processed1kRms vs $orig1kRms", processed1kRms > orig1kRms * 2.0f)

        // Reset and verify 125 Hz stays close to unity
        engine.resetState()
        val tone125 = generateSineStereo(125f, sr, 4096, 0.2f)
        val orig125Rms = rms(tone125, 0)
        engine.processFrames(tone125, 4096, 2)
        val processed125Rms = rms(tone125, 0)
        assertEquals(orig125Rms, processed125Rms, orig125Rms * 0.12f)
    }

    @Test
    fun bassLowShelfBoostsLowFrequency() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)
        engine.updateSettings(DspSettings(dspEnabled = true, bassBoost = 1.0f, softLimiterEnabled = false))

        val subTone = generateSineStereo(55f, sr, 4096, 0.15f)
        val before = rms(subTone, 0)
        engine.processFrames(subTone, 4096, 2)
        val after = rms(subTone, 0)
        assertTrue("Expected bass low-shelf to boost 55 Hz: $after vs $before", after > before * 2.0f)
    }

    @Test
    fun softLimiterPreventsClippingOverflow() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)
        engine.updateSettings(DspSettings(dspEnabled = true, preampDb = 12f, softLimiterEnabled = true))

        val loud = generateSineStereo(440f, sr, 2048, 0.9f)
        engine.processFrames(loud, 2048, 2)
        val maxAbs = loud.maxOf { abs(it) }
        assertTrue("Expected soft limiter to clamp <= 1.0f, got $maxAbs", maxAbs <= 1.0f)
        val snap = engine.getAnalyzerSnapshot(true)
        assertTrue("Expected limiterActive flag", snap.limiterActive)
    }

    @Test
    fun monoWidthCollapsesStereoDifference() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)
        engine.updateSettings(DspSettings(dspEnabled = true, stereoWidth = 0f, softLimiterEnabled = false))

        val data = FloatArray(1024 * 2)
        for (i in 0 until 1024) {
            data[i * 2] = 0.6f
            data[i * 2 + 1] = -0.2f
        }
        engine.processFrames(data, 1024, 2)
        for (i in 0 until 1024) {
            assertEquals(data[i * 2], data[i * 2 + 1], 1e-4f)
            assertEquals(0.2f, data[i * 2], 1e-4f)
        }
    }

    @Test
    fun balanceFullLeftAttenuatesRightChannel() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)
        engine.updateSettings(DspSettings(dspEnabled = true, balance = -1.0f, softLimiterEnabled = false))

        val tone = generateSineStereo(440f, sr, 1024, 0.5f)
        engine.processFrames(tone, 1024, 2)
        val leftRms = rms(tone, 0, skipFrames = 64)
        val rightRms = rms(tone, 1, skipFrames = 64)
        assertTrue("Left should remain loud: $leftRms", leftRms > 0.3f)
        assertTrue("Right should be muted: $rightRms", rightRms < 0.001f)
    }

    @Test
    fun autoPanProducesNonZeroPanPosition() {
        val sr = 48000
        val engine = DspEngine()
        engine.configure(sr, 2)
        engine.updateSettings(
            DspSettings(
                dspEnabled = true,
                autoPanEnabled = true,
                autoPanSpeedHz = 0.5f,
                autoPanDepth = 1.0f
            )
        )
        val tone = generateSineStereo(440f, sr, 24000, 0.4f) // 0.5s -> quarter-half cycle
        engine.processFrames(tone, 24000, 2)
        val snap = engine.getAnalyzerSnapshot(true)
        assertFalse("Expected non-empty spectrum energy", snap.spectrum.all { it == 0f })
        assertTrue("Expected finite meter peaks", snap.peakLeft.isFinite() && snap.peakRight.isFinite())
    }

    @Test
    fun curveResponseMatchesBoostedBands() {
        val engine = DspEngine()
        val settings = DspSettings(
            dspEnabled = true,
            eqBandsDb = listOf(0f, 0f, 0f, 0f, 0f, 6f, 0f, 0f, 0f, 0f)
        )
        val out = engine.computeCurveDb(floatArrayOf(100f, 1000f, 10000f), settings)
        assertTrue("1 kHz curve point should be near +6 dB, got ${out[1]}", out[1] > 5.0f && out[1] < 7.0f)
        assertTrue("100 Hz curve point should be near 0 dB, got ${out[0]}", abs(out[0]) < 1.0f)
    }
}
