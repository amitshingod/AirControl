package com.aircontrol.app.dsp

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Direct Form II Transposed biquad filter implementing Robert Bristow-Johnson's
 * Audio EQ Cookbook formulas (Peaking EQ, Low Shelf, High Shelf).
 */
class BiquadFilter {
    @Volatile
    private var b0 = 1.0
    @Volatile
    private var b1 = 0.0
    @Volatile
    private var b2 = 0.0
    @Volatile
    private var a1 = 0.0
    @Volatile
    private var a2 = 0.0

    // Per-channel state arrays (supports up to 8 channels; mono/stereo typical)
    private var z1 = DoubleArray(8)
    private var z2 = DoubleArray(8)

    fun setBypass() {
        b0 = 1.0
        b1 = 0.0
        b2 = 0.0
        a1 = 0.0
        a2 = 0.0
    }

    fun setPeakingEq(sampleRate: Float, frequencyHz: Float, gainDb: Float, q: Float = 1.41f) {
        if (abs(gainDb) < 0.05f || sampleRate <= 0f) {
            setBypass()
            return
        }
        val safeFreq = frequencyHz.coerceIn(10f, sampleRate * 0.45f).toDouble()
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW0 = sin(w0)
        val cosW0 = cos(w0)
        val alpha = sinW0 / (2.0 * q.toDouble())

        val rawB0 = 1.0 + alpha * a
        val rawB1 = -2.0 * cosW0
        val rawB2 = 1.0 - alpha * a
        val rawA0 = 1.0 + alpha / a
        val rawA1 = -2.0 * cosW0
        val rawA2 = 1.0 - alpha / a

        normalize(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    fun setLowShelf(sampleRate: Float, frequencyHz: Float, gainDb: Float, slope: Float = 1.0f) {
        if (abs(gainDb) < 0.05f || sampleRate <= 0f) {
            setBypass()
            return
        }
        val safeFreq = frequencyHz.coerceIn(10f, sampleRate * 0.45f).toDouble()
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW0 = sin(w0)
        val cosW0 = cos(w0)
        val sqrtTerm = ((a + 1.0 / a) * (1.0 / slope.toDouble() - 1.0) + 2.0).coerceAtLeast(0.0)
        val alpha = (sinW0 / 2.0) * sqrt(sqrtTerm)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val rawB1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)
        val rawB2 = a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
        val rawA1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW0)
        val rawA2 = (a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha

        normalize(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    fun setHighShelf(sampleRate: Float, frequencyHz: Float, gainDb: Float, slope: Float = 1.0f) {
        if (abs(gainDb) < 0.05f || sampleRate <= 0f) {
            setBypass()
            return
        }
        val safeFreq = frequencyHz.coerceIn(10f, sampleRate * 0.45f).toDouble()
        val a = 10.0.pow(gainDb.toDouble() / 40.0)
        val w0 = 2.0 * PI * safeFreq / sampleRate.toDouble()
        val sinW0 = sin(w0)
        val cosW0 = cos(w0)
        val sqrtTerm = ((a + 1.0 / a) * (1.0 / slope.toDouble() - 1.0) + 2.0).coerceAtLeast(0.0)
        val alpha = (sinW0 / 2.0) * sqrt(sqrtTerm)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val rawB0 = a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)
        val rawB1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)
        val rawB2 = a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)
        val rawA0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
        val rawA1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW0)
        val rawA2 = (a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha

        normalize(rawB0, rawB1, rawB2, rawA0, rawA1, rawA2)
    }

    private fun normalize(
        rawB0: Double,
        rawB1: Double,
        rawB2: Double,
        rawA0: Double,
        rawA1: Double,
        rawA2: Double
    ) {
        if (abs(rawA0) < 1e-12 || !rawA0.isFinite()) {
            setBypass()
            return
        }
        val invA0 = 1.0 / rawA0
        b0 = rawB0 * invA0
        b1 = rawB1 * invA0
        b2 = rawB2 * invA0
        a1 = rawA1 * invA0
        a2 = rawA2 * invA0
    }

    fun process(sample: Float, channel: Int): Float {
        if (channel >= z1.size) {
            val newSize = channel + 2
            z1 = z1.copyOf(newSize)
            z2 = z2.copyOf(newSize)
        }
        val x = sample.toDouble()
        val y = b0 * x + z1[channel]
        var nextZ1 = b1 * x - a1 * y + z2[channel]
        var nextZ2 = b2 * x - a2 * y

        // Guard against denormals and numerical blow-up
        if (abs(nextZ1) < 1e-24) nextZ1 = 0.0
        if (abs(nextZ2) < 1e-24) nextZ2 = 0.0
        if (!y.isFinite() || !nextZ1.isFinite() || !nextZ2.isFinite()) {
            z1[channel] = 0.0
            z2[channel] = 0.0
            return sample
        }
        z1[channel] = nextZ1
        z2[channel] = nextZ2
        return y.toFloat()
    }

    fun reset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    /**
     * Computes theoretical magnitude response in dB at [freqHz] for a given [sampleRate].
     * Used to render the smooth interactive EQ curve in StudioScreen.
     */
    fun magnitudeDbAt(freqHz: Float, sampleRate: Float): Float {
        if (sampleRate <= 0f) return 0f
        val w = 2.0 * PI * freqHz.coerceIn(10f, sampleRate * 0.49f) / sampleRate
        val cosW = cos(w)
        val sinW = sin(w)
        val cos2W = cos(2.0 * w)
        val sin2W = sin(2.0 * w)

        val numRe = b0 + b1 * cosW + b2 * cos2W
        val numIm = -(b1 * sinW + b2 * sin2W)
        val denRe = 1.0 + a1 * cosW + a2 * cos2W
        val denIm = -(a1 * sinW + a2 * sin2W)

        val numMagSq = numRe * numRe + numIm * numIm
        val denMagSq = (denRe * denRe + denIm * denIm).coerceAtLeast(1e-24)
        val mag = sqrt(numMagSq / denMagSq).coerceAtLeast(1e-9)
        return (20.0 * kotlin.math.log10(mag)).toFloat()
    }
}
