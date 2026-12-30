package com.pixel.player.data.service.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Caps ultra-high-rate PCM to a rate Android devices handle more reliably.
 *
 * The old implementation averaged fixed groups of samples. That is a box filter, not a proper
 * sample-rate converter: it provides weak stop-band rejection and can fold ultrasonic content
 * back into the audible band. This implementation uses a streaming, linear-phase, Kaiser-windowed
 * sinc FIR low-pass filter before integer decimation.
 *
 * The filter keeps a bounded history between input buffers, so chunk boundaries do not change the
 * result. Only 16-bit integer and float PCM are processed; all other formats pass through unchanged.
 * Standard and supported Hi-Res rates are not resampled.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class HiResSampleRateCapAudioProcessor(
    private val maxOutputSampleRateHz: Int = 192_000
) : AudioProcessor {

    private companion object {
        private val NATIVE_ORDER = ByteOrder.nativeOrder()
        private const val PASSBAND_LIMIT_HZ = 20_000.0
        private const val KAISER_BETA = 5.65 // approximately 60 dB stop-band attenuation
        private const val MIN_FILTER_TAPS = 33
        private const val MAX_FILTER_TAPS = 127
    }

    private var inputFormat: AudioFormat = AudioFormat.NOT_SET
    private var outputFormat: AudioFormat = AudioFormat.NOT_SET
    private var downsampleFactor = 1

    private var taps = doubleArrayOf(1.0)
    private var history = DoubleArray(0)
    private var historyWriteFrame = 0
    private var decimationPhase = 0
    private var frameSamples = DoubleArray(0)

    // At most one incomplete PCM frame is carried between queueInput calls.
    private var pendingBytes = ByteArray(0)
    private var pendingSize = 0

    // Reuse the direct output allocation on the audio thread.
    private var reusableBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = AudioProcessor.EMPTY_BUFFER
    private var inputEnded = false

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        val shouldDownsample =
            maxOutputSampleRateHz > 0 &&
                (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
                    inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) &&
                inputAudioFormat.channelCount > 0 &&
                inputAudioFormat.sampleRate > maxOutputSampleRateHz

        if (!shouldDownsample) {
            inputFormat = AudioFormat.NOT_SET
            outputFormat = AudioFormat.NOT_SET
            downsampleFactor = 1
            taps = doubleArrayOf(1.0)
            history = DoubleArray(0)
            frameSamples = DoubleArray(0)
            pendingSize = 0
            historyWriteFrame = 0
            decimationPhase = 0
            inputEnded = false
            return inputAudioFormat
        }

        downsampleFactor = ceil(
            inputAudioFormat.sampleRate.toDouble() / maxOutputSampleRateHz.toDouble()
        ).toInt().coerceAtLeast(2)

        val outputSampleRate = inputAudioFormat.sampleRate / downsampleFactor
        if (outputSampleRate <= 0) {
            inputFormat = AudioFormat.NOT_SET
            outputFormat = AudioFormat.NOT_SET
            downsampleFactor = 1
            return inputAudioFormat
        }

        inputFormat = inputAudioFormat
        outputFormat = AudioFormat(
            outputSampleRate,
            inputAudioFormat.channelCount,
            inputAudioFormat.encoding
        )
        taps = designLowPassFilter(inputAudioFormat.sampleRate, outputSampleRate)
        history = DoubleArray(taps.size * inputAudioFormat.channelCount)
        frameSamples = DoubleArray(inputAudioFormat.channelCount)
        pendingSize = 0
        historyWriteFrame = 0
        decimationPhase = 0
        inputEnded = false
        ensurePendingCapacity(inputAudioFormat.channelCount * bytesPerSample(inputAudioFormat.encoding))
        return outputFormat
    }

    override fun isActive(): Boolean = outputFormat != AudioFormat.NOT_SET

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!isActive() || inputEnded) return

        val channelCount = inputFormat.channelCount
        val sampleBytes = bytesPerSample(inputFormat.encoding)
        val bytesPerFrame = channelCount * sampleBytes
        val source = inputBuffer.duplicate().order(NATIVE_ORDER)
        val completeFrames = (pendingSize + source.remaining()) / bytesPerFrame
        val outputFrames = (decimationPhase + completeFrames) / downsampleFactor

        outputBuffer = if (outputFrames > 0) {
            ensureOutputBuffer(outputFrames * bytesPerFrame)
        } else {
            AudioProcessor.EMPTY_BUFFER
        }

        // Complete a frame split across two decoder buffers, if there is one.
        if (pendingSize > 0) {
            val bytesNeeded = bytesPerFrame - pendingSize
            val copied = min(bytesNeeded, source.remaining())
            source.get(pendingBytes, pendingSize, copied)
            pendingSize += copied

            if (pendingSize < bytesPerFrame) {
                inputBuffer.position(inputBuffer.limit())
                return
            }

            val pendingFrame = ByteBuffer.wrap(pendingBytes, 0, bytesPerFrame).order(NATIVE_ORDER)
            readFrame(pendingFrame)
            processFrame()
            pendingSize = 0
        }

        while (source.remaining() >= bytesPerFrame) {
            readFrame(source)
            processFrame()
        }

        if (source.hasRemaining()) {
            val remaining = source.remaining()
            ensurePendingCapacity(remaining)
            source.get(pendingBytes, 0, remaining)
            pendingSize = remaining
        }

        inputBuffer.position(inputBuffer.limit())
        if (outputBuffer !== AudioProcessor.EMPTY_BUFFER) outputBuffer.flip()
    }

    private fun readFrame(source: ByteBuffer) {
        when (inputFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                for (channel in frameSamples.indices) {
                    frameSamples[channel] = source.short.toDouble() / 32_768.0
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                for (channel in frameSamples.indices) {
                    val sample = source.float.toDouble()
                    frameSamples[channel] = if (sample.isFinite()) sample.coerceIn(-1.0, 1.0) else 0.0
                }
            }
        }
    }

    /**
     * Adds one input frame to the FIR history and emits one output frame every D input frames.
     * Coefficients are symmetric, so paired taps share one multiply per channel.
     */
    private fun processFrame() {
        val channelCount = inputFormat.channelCount
        val tapCount = taps.size

        for (channel in 0 until channelCount) {
            history[historyWriteFrame * channelCount + channel] = frameSamples[channel]
        }
        historyWriteFrame = (historyWriteFrame + 1) % tapCount

        decimationPhase += 1
        if (decimationPhase < downsampleFactor) return
        decimationPhase = 0

        val newestFrame = (historyWriteFrame - 1 + tapCount) % tapCount
        val midpoint = tapCount / 2

        for (channel in 0 until channelCount) {
            var filtered = 0.0

            for (tapIndex in 0 until midpoint) {
                val nearFrame = (newestFrame - tapIndex + tapCount) % tapCount
                val farLag = tapCount - 1 - tapIndex
                val farFrame = (newestFrame - farLag + tapCount) % tapCount
                val nearSample = history[nearFrame * channelCount + channel]
                val farSample = history[farFrame * channelCount + channel]
                filtered += taps[tapIndex] * (nearSample + farSample)
            }

            val centreFrame = (newestFrame - midpoint + tapCount) % tapCount
            filtered += taps[midpoint] * history[centreFrame * channelCount + channel]
            writeOutputSample(filtered)
        }
    }

    private fun writeOutputSample(sample: Double) {
        when (inputFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                val value = (sample * 32_768.0).roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                outputBuffer.putShort(value.toShort())
            }
            C.ENCODING_PCM_FLOAT -> {
                outputBuffer.putFloat(sample.toFloat().coerceIn(-1f, 1f))
            }
        }
    }

    private fun designLowPassFilter(inputRate: Int, outputRate: Int): DoubleArray {
        val outputNyquistHz = outputRate / 2.0
        val passbandEdgeHz = min(PASSBAND_LIMIT_HZ, outputNyquistHz * 0.8)
        val transitionWidthHz = max(1.0, outputNyquistHz - passbandEdgeHz)
        val normalizedTransitionWidth = transitionWidthHz / inputRate.toDouble()

        // Kaiser order estimate for approximately 60 dB rejection. Keep the CPU cost bounded;
        // even at the upper supported PCM rates this remains a short FIR on the audio thread.
        val estimatedTaps = ceil(
            (60.0 - 8.0) / (2.285 * 2.0 * Math.PI * normalizedTransitionWidth)
        ).toInt().coerceIn(MIN_FILTER_TAPS, MAX_FILTER_TAPS)
        val tapCount = if (estimatedTaps % 2 == 0) {
            min(MAX_FILTER_TAPS, estimatedTaps + 1)
        } else {
            estimatedTaps
        }

        val cutoffHz = (passbandEdgeHz + outputNyquistHz) / 2.0
        val cutoff = cutoffHz / inputRate.toDouble()
        val denominator = besselI0(KAISER_BETA)
        val centre = (tapCount - 1) / 2.0
        val coefficients = DoubleArray(tapCount)
        var coefficientSum = 0.0

        for (index in coefficients.indices) {
            val distance = index - centre
            val normalizedDistance = distance / centre
            val window = besselI0(
                KAISER_BETA * sqrt(max(0.0, 1.0 - normalizedDistance * normalizedDistance))
            ) / denominator

            val scaledDistance = 2.0 * cutoff * distance
            val sinc = if (kotlin.math.abs(scaledDistance) < 1e-12) {
                1.0
            } else {
                sin(Math.PI * scaledDistance) / (Math.PI * scaledDistance)
            }
            val coefficient = 2.0 * cutoff * sinc * window
            coefficients[index] = coefficient
            coefficientSum += coefficient
        }

        // Unity DC gain prevents volume changes when the input is steady.
        if (coefficientSum != 0.0) {
            for (index in coefficients.indices) {
                coefficients[index] /= coefficientSum
            }
        }
        return coefficients
    }

    private fun besselI0(value: Double): Double {
        val half = value * 0.5
        var term = 1.0
        var sum = 1.0
        var order = 1
        while (order < 40) {
            term *= (half * half) / (order * order)
            sum += term
            if (term < sum * 1e-14) break
            order += 1
        }
        return sum
    }

    private fun ensurePendingCapacity(requiredCapacity: Int) {
        if (pendingBytes.size >= requiredCapacity) return
        pendingBytes = pendingBytes.copyOf(requiredCapacity.coerceAtLeast(1))
    }

    private fun ensureOutputBuffer(requiredCapacity: Int): ByteBuffer {
        if (reusableBuffer.capacity() < requiredCapacity) {
            reusableBuffer = ByteBuffer.allocateDirect(requiredCapacity).order(NATIVE_ORDER)
        } else {
            reusableBuffer.clear()
        }
        return reusableBuffer
    }

    override fun getOutput(): ByteBuffer {
        val pendingOutput = outputBuffer
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        return pendingOutput
    }

    override fun isEnded(): Boolean =
        inputEnded && pendingSize == 0 && outputBuffer === AudioProcessor.EMPTY_BUFFER

    override fun queueEndOfStream() {
        if (inputEnded) return
        pendingSize = 0 // An incomplete trailing PCM frame cannot be rendered.
        inputEnded = true
        if (!isActive()) return

        // Drain the FIR history so the last real input samples are not cut off at end-of-stream.
        val tailFrames = taps.size - 1
        val outputFrames = (decimationPhase + tailFrames) / downsampleFactor
        if (outputFrames == 0) {
            outputBuffer = AudioProcessor.EMPTY_BUFFER
            return
        }

        val bytesPerFrame = inputFormat.channelCount * bytesPerSample(inputFormat.encoding)
        outputBuffer = ensureOutputBuffer(outputFrames * bytesPerFrame)
        frameSamples.fill(0.0)
        repeat(tailFrames) {
            processFrame()
        }
        outputBuffer.flip()
    }

    @Deprecated("Media3 AudioProcessor now prefers flush(StreamMetadata); kept for interface compatibility")
    override fun flush() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        pendingSize = 0
        inputEnded = false
        historyWriteFrame = 0
        decimationPhase = 0
        history.fill(0.0)
    }

    override fun reset() {
        outputBuffer = AudioProcessor.EMPTY_BUFFER
        reusableBuffer = AudioProcessor.EMPTY_BUFFER
        pendingSize = 0
        inputEnded = false
        inputFormat = AudioFormat.NOT_SET
        outputFormat = AudioFormat.NOT_SET
        downsampleFactor = 1
        taps = doubleArrayOf(1.0)
        history = DoubleArray(0)
        frameSamples = DoubleArray(0)
        historyWriteFrame = 0
        decimationPhase = 0
    }

    private fun bytesPerSample(encoding: Int): Int = when (encoding) {
        C.ENCODING_PCM_16BIT -> Short.SIZE_BYTES
        C.ENCODING_PCM_FLOAT -> Float.SIZE_BYTES
        else -> 0
    }
}
