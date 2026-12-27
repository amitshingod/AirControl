package com.aircontrol.app.dsp

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Media3 AudioProcessor bridging ExoPlayer PCM output (16-bit int or 32-bit float)
 * into our real-time pure-Kotlin [DspEngine].
 */
@OptIn(UnstableApi::class)
class AirControlAudioProcessor(
    private val dspEngine: DspEngine
) : BaseAudioProcessor() {

    private var scratch = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        if (inputAudioFormat.channelCount <= 0 || inputAudioFormat.sampleRate <= 0) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        dspEngine.configure(inputAudioFormat.sampleRate, inputAudioFormat.channelCount)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val channels = inputAudioFormat.channelCount
        val bytesPerSample = if (inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val bytesPerFrame = channels * bytesPerSample
        val frameCount = remaining / bytesPerFrame
        if (frameCount <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }

        val totalSamples = frameCount * channels
        if (scratch.size < totalSamples) {
            scratch = FloatArray(totalSamples)
        }

        inputBuffer.order(ByteOrder.nativeOrder())
        val outBuffer = replaceOutputBuffer(frameCount * bytesPerFrame).order(ByteOrder.nativeOrder())

        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
            val invScale = 1f / 32768f
            for (i in 0 until totalSamples) {
                scratch[i] = inputBuffer.short * invScale
            }
            dspEngine.processFrames(scratch, frameCount, channels)
            for (i in 0 until totalSamples) {
                val pcm = (scratch[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                outBuffer.putShort(pcm)
            }
        } else {
            for (i in 0 until totalSamples) {
                scratch[i] = inputBuffer.float
            }
            dspEngine.processFrames(scratch, frameCount, channels)
            for (i in 0 until totalSamples) {
                outBuffer.putFloat(scratch[i])
            }
        }

        // Advance past any leftover trailing bytes if present
        if (inputBuffer.hasRemaining()) {
            inputBuffer.position(inputBuffer.limit())
        }
        outBuffer.flip()
    }

    override fun onFlush() {
        dspEngine.resetState()
    }

    override fun onReset() {
        dspEngine.resetState()
        scratch = FloatArray(0)
    }
}
