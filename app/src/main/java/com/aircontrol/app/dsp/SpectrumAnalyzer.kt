package com.aircontrol.app.dsp

import com.aircontrol.app.model.AnalyzerSnapshot
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Lock-free audio ring buffer + radix-2 Cooley-Tukey FFT analyzer.
 * Computes 24 log-spaced spectrum bars and L/R peak/RMS meters without RECORD_AUDIO permission.
 */
class SpectrumAnalyzer(
    val fftSize: Int = 256,
    val barCount: Int = 24
) {
    private val ringBuffer = FloatArray(fftSize)
    @Volatile
    private var writeIndex = 0
    @Volatile
    private var sampleRateHz = 44100

    private val hannWindow = FloatArray(fftSize) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (fftSize - 1)))).toFloat()
    }

    // Scratch buffers accessed only from UI snapshot thread
    private val re = FloatArray(fftSize)
    private val im = FloatArray(fftSize)
    private val magnitudes = FloatArray(fftSize / 2)
    private val smoothedBars = FloatArray(barCount)

    // Meters written by audio thread, decayed by snapshot thread
    @Volatile
    private var pendingPeakL = 0f
    @Volatile
    private var pendingPeakR = 0f
    @Volatile
    private var pendingSumSqL = 0f
    @Volatile
    private var pendingSumSqR = 0f
    @Volatile
    private var pendingCount = 0
    @Volatile
    private var pendingLimiterHit = false
    @Volatile
    private var currentAutoPanPos = 0f

    private var smoothedPeakL = 0f
    private var smoothedPeakR = 0f
    private var smoothedRmsL = 0f
    private var smoothedRmsR = 0f
    private var limiterHoldFrames = 0

    fun setSampleRate(sampleRate: Int) {
        if (sampleRate > 0) sampleRateHz = sampleRate
    }

    fun pushFrame(left: Float, right: Float, autoPanPos: Float, limiterHit: Boolean) {
        val mono = (left + right) * 0.5f
        val idx = writeIndex
        ringBuffer[idx] = mono
        writeIndex = (idx + 1) and (fftSize - 1)

        val absL = abs(left)
        val absR = abs(right)
        if (absL > pendingPeakL) pendingPeakL = absL
        if (absR > pendingPeakR) pendingPeakR = absR
        pendingSumSqL += left * left
        pendingSumSqR += right * right
        pendingCount++
        if (limiterHit) pendingLimiterHit = true
        currentAutoPanPos = autoPanPos
    }

    fun reset() {
        ringBuffer.fill(0f)
        writeIndex = 0
        pendingPeakL = 0f
        pendingPeakR = 0f
        pendingSumSqL = 0f
        pendingSumSqR = 0f
        pendingCount = 0
        pendingLimiterHit = false
        currentAutoPanPos = 0f
        smoothedBars.fill(0f)
        smoothedPeakL = 0f
        smoothedPeakR = 0f
        smoothedRmsL = 0f
        smoothedRmsR = 0f
        limiterHoldFrames = 0
    }

    fun snapshot(isPlaying: Boolean): AnalyzerSnapshot {
        val count = pendingCount
        val rawPeakL = pendingPeakL
        val rawPeakR = pendingPeakR
        val rawRmsL = if (count > 0) sqrt(pendingSumSqL / count) else 0f
        val rawRmsR = if (count > 0) sqrt(pendingSumSqR / count) else 0f
        val limiterHit = pendingLimiterHit
        pendingPeakL = 0f
        pendingPeakR = 0f
        pendingSumSqL = 0f
        pendingSumSqR = 0f
        pendingCount = 0
        pendingLimiterHit = false

        if (limiterHit) limiterHoldFrames = 8
        else if (limiterHoldFrames > 0) limiterHoldFrames--

        if (!isPlaying) {
            for (i in 0 until barCount) smoothedBars[i] *= 0.82f
            smoothedPeakL *= 0.82f
            smoothedPeakR *= 0.82f
            smoothedRmsL *= 0.82f
            smoothedRmsR *= 0.82f
            return AnalyzerSnapshot(
                spectrum = smoothedBars.copyOf(),
                peakLeft = smoothedPeakL,
                peakRight = smoothedPeakR,
                rmsLeft = smoothedRmsL,
                rmsRight = smoothedRmsR,
                autoPanPosition = currentAutoPanPos,
                limiterActive = false
            )
        }

        // Smooth meters (instant attack, natural decay)
        smoothedPeakL = if (rawPeakL > smoothedPeakL) rawPeakL else smoothedPeakL * 0.84f
        smoothedPeakR = if (rawPeakR > smoothedPeakR) rawPeakR else smoothedPeakR * 0.84f
        smoothedRmsL = if (rawRmsL > smoothedRmsL) rawRmsL else smoothedRmsL * 0.80f
        smoothedRmsR = if (rawRmsR > smoothedRmsR) rawRmsR else smoothedRmsR * 0.80f

        // Snapshot latest samples with Hann window
        val start = writeIndex
        for (i in 0 until fftSize) {
            re[i] = ringBuffer[(start + i) and (fftSize - 1)] * hannWindow[i]
            im[i] = 0f
        }

        fftInPlace(re, im)

        val half = fftSize / 2
        val normFactor = 2.0f / fftSize
        for (i in 0 until half) {
            val mag = sqrt(re[i] * re[i] + im[i] * im[i]) * normFactor
            magnitudes[i] = mag
        }

        // Map FFT bins logarithmically from ~45 Hz to ~min(16000 Hz, nyquist)
        val nyquist = sampleRateHz * 0.5f
        val minFreq = 45f
        val maxFreq = nyquist.coerceAtMost(16000f).coerceAtLeast(1000f)
        val ratio = (maxFreq / minFreq).toDouble()

        for (bar in 0 until barCount) {
            val fLow = minFreq * ratio.pow(bar.toDouble() / barCount).toFloat()
            val fHigh = minFreq * ratio.pow((bar + 1).toDouble() / barCount).toFloat()
            val bLow = (fLow * fftSize / sampleRateHz).toInt().coerceIn(1, half - 1)
            val bHigh = (fHigh * fftSize / sampleRateHz).toInt().coerceIn(bLow, half - 1)

            var maxMag = 0f
            for (b in bLow..bHigh) {
                if (magnitudes[b] > maxMag) maxMag = magnitudes[b]
            }
            // Convert magnitude to visual 0..1 bar (-58 dB floor to -3 dB ceiling)
            val db = 20f * log10(maxMag.coerceAtLeast(1e-5f))
            // Apply subtle tilt so highs look balanced alongside bass energy
            val tilt = (bar.toFloat() / barCount) * 8f
            val normalized = ((db + tilt + 56f) / 52f).coerceIn(0f, 1f)

            val prev = smoothedBars[bar]
            smoothedBars[bar] = if (normalized > prev) {
                prev + (normalized - prev) * 0.72f
            } else {
                prev * 0.80f + normalized * 0.20f
            }
        }

        return AnalyzerSnapshot(
            spectrum = smoothedBars.copyOf(),
            peakLeft = smoothedPeakL.coerceIn(0f, 1f),
            peakRight = smoothedPeakR.coerceIn(0f, 1f),
            rmsLeft = smoothedRmsL.coerceIn(0f, 1f),
            rmsRight = smoothedRmsR.coerceIn(0f, 1f),
            autoPanPosition = currentAutoPanPos,
            limiterActive = limiterHoldFrames > 0
        )
    }

    private fun fftInPlace(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var len = 2
        while (len <= n) {
            val halfLen = len shr 1
            val angle = -2.0 * PI / len
            val wStepR = cos(angle).toFloat()
            val wStepI = sin(angle).toFloat()
            var i = 0
            while (i < n) {
                var wr = 1f
                var wi = 0f
                for (k in 0 until halfLen) {
                    val uR = real[i + k]
                    val uI = imag[i + k]
                    val vR = real[i + k + halfLen] * wr - imag[i + k + halfLen] * wi
                    val vI = real[i + k + halfLen] * wi + imag[i + k + halfLen] * wr
                    real[i + k] = uR + vR
                    imag[i + k] = uI + vI
                    real[i + k + halfLen] = uR - vR
                    imag[i + k + halfLen] = uI - vI
                    val nextWr = wr * wStepR - wi * wStepI
                    wi = wr * wStepI + wi * wStepR
                    wr = nextWr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
