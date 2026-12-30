package com.pixel.player.data.service.player

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class HiResSampleRateCapAudioProcessorTest {

    @Test
    fun configure_keepsSupportedSampleRatesUntouched() {
        val processor = HiResSampleRateCapAudioProcessor()
        val input = AudioFormat(192_000, 2, C.ENCODING_PCM_16BIT)

        val output = processor.configure(input)

        assertThat(output).isEqualTo(input)
        assertThat(processor.isActive()).isFalse()
    }

    @Test
    fun configure_doesNotProcessUnsupportedPcmEncodings() {
        val processor = HiResSampleRateCapAudioProcessor()
        val input = AudioFormat(384_000, 2, C.ENCODING_PCM_24BIT)

        val output = processor.configure(input)

        assertThat(output).isEqualTo(input)
        assertThat(processor.isActive()).isFalse()
    }

    @Test
    fun configure_caps384KhzTo192KhzAnd352KhzTo176Khz() {
        val processor = HiResSampleRateCapAudioProcessor()

        val from384 = processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))
        assertThat(from384.sampleRate).isEqualTo(192_000)
        assertThat(from384.channelCount).isEqualTo(2)

        processor.flush()
        val from352 = processor.configure(AudioFormat(352_800, 2, C.ENCODING_PCM_16BIT))
        assertThat(from352.sampleRate).isEqualTo(176_400)
        assertThat(from352.channelCount).isEqualTo(2)
    }

    @Test
    fun queueInput_preservesDcGainAfterFilterSettles() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))
        val frames = 800
        val samples = IntArray(frames * 2) { index -> if (index % 2 == 0) 12_000 else -6_000 }

        processor.queueInput(shortBufferOf(*samples))
        val output = readShorts(processor.getOutput())

        // Ignore the short FIR startup interval while its history fills with real samples.
        val steadyState = output.drop(64)
        val leftMean = steadyState.filterIndexed { index, _ -> index % 2 == 0 }.average()
        val rightMean = steadyState.filterIndexed { index, _ -> index % 2 == 1 }.average()

        assertThat(leftMean).isWithin(20.0).of(12_000.0)
        assertThat(rightMean).isWithin(20.0).of(-6_000.0)
        assertThat(output).hasSize(frames)
    }

    @Test
    fun queueInput_resamplesPacked24BitPcmWithoutChangingDcLevel() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_24BIT))
        val inputFrames = 512
        val left = 4_000_000
        val right = -2_000_000
        val input = ByteBuffer.allocateDirect(inputFrames * 2 * 3).order(ByteOrder.nativeOrder())
        repeat(inputFrames) {
            input.put24(left)
            input.put24(right)
        }
        input.flip()

        processor.queueInput(input)
        val output = readPcm24(processor.getOutput())

        assertThat(output).hasSize(inputFrames)
        val steadyState = output.drop(64)
        val leftMean = steadyState.filterIndexed { index, _ -> index % 2 == 0 }.average()
        val rightMean = steadyState.filterIndexed { index, _ -> index % 2 == 1 }.average()
        assertThat(leftMean).isWithin(2_000.0).of(left.toDouble())
        assertThat(rightMean).isWithin(2_000.0).of(right.toDouble())
    }

    @Test
    fun queueInput_preservesAudibleLowFrequencyTone() {
        val output = processPcm16Tone(frequencyHz = 1_000.0, amplitude = 0.8)
        val rms = stereoRms(output.drop(64))

        // A 1 kHz tone sits safely inside the passband. Allow headroom for fixed-point quantization.
        assertThat(rms).isGreaterThan(0.52)
        assertThat(rms).isLessThan(0.62)
    }

    @Test
    fun queueInput_preservesWideHiResBandBelowOutputNyquist() {
        val output = processPcm16Tone(frequencyHz = 80_000.0, amplitude = 0.8)
        val rms = stereoRms(output.drop(64))

        // 80 kHz is still inside the FIR passband for 384 -> 192 kHz conversion.
        assertThat(rms).isGreaterThan(0.52)
        assertThat(rms).isLessThan(0.62)
    }

    @Test
    fun queueInput_suppressesUltrasonicToneThatWouldAliasIntoOutput() {
        val output = processPcm16Tone(frequencyHz = 140_000.0, amplitude = 0.8)
        val rms = stereoRms(output.drop(64))

        // 140 kHz aliases to 52 kHz after /2 decimation. The anti-alias FIR must reject it.
        assertThat(rms).isLessThan(0.02)
    }

    @Test
    fun queueInput_isIndependentOfDecoderBufferBoundaries() {
        val source = pcm16SineBytes(frequencyHz = 7_000.0, amplitude = 0.65, frames = 1_024)
        val wholeBufferOutput = processInChunks(source, intArrayOf(source.size))
        val irregularChunksOutput = processInChunks(source, intArrayOf(1, 7, 31, 2, 113, 19, 257, 3))

        assertThat(irregularChunksOutput).isEqualTo(wholeBufferOutput)
    }

    @Test
    fun queueInput_reusesPcm16OutputBufferAfterItHasBeenDrained() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))

        processor.queueInput(shortBufferOf(100, 200, 300, 400))
        val first = processor.getOutput()
        assertThat(first.remaining()).isEqualTo(2 * Short.SIZE_BYTES)
        first.position(first.limit())

        processor.queueInput(shortBufferOf(500, 600, 700, 800))
        val second = processor.getOutput()

        assertThat(second).isSameInstanceAs(first)
        assertThat(second.remaining()).isEqualTo(2 * Short.SIZE_BYTES)
    }

    @Test
    fun queueInput_growsFloatBufferThenReusesItsCapacity() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_FLOAT))

        processor.queueInput(floatBufferOf(0.1f, 0.2f, 0.1f, 0.2f))
        val first = processor.getOutput()
        first.position(first.limit())

        processor.queueInput(
            floatBufferOf(0.3f, 0.4f, 0.3f, 0.4f, 0.5f, 0.6f, 0.5f, 0.6f)
        )
        val grown = processor.getOutput()
        assertThat(grown).isNotSameInstanceAs(first)
        assertThat(grown.remaining()).isEqualTo(4 * Float.SIZE_BYTES)
        grown.position(grown.limit())

        processor.queueInput(floatBufferOf(0.7f, 0.8f, 0.7f, 0.8f))
        val smaller = processor.getOutput()
        assertThat(smaller).isSameInstanceAs(grown)
        assertThat(smaller.remaining()).isEqualTo(2 * Float.SIZE_BYTES)
    }

    @Test
    fun queueInput_carriesAnIncompletePcmFrameAcrossCalls() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))

        processor.queueInput(shortBufferOf(100, 200))
        assertThat(processor.getOutput().hasRemaining()).isFalse()

        processor.queueInput(shortBufferOf(300, 400))
        assertThat(processor.getOutput().remaining()).isEqualTo(2 * Short.SIZE_BYTES)
    }

    @Test
    @Suppress("DEPRECATION")
    fun flush_clearsFilterHistoryAndDecimationPhase() {
        val processor = HiResSampleRateCapAudioProcessor()
        val format = AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)

        processor.queueInput(shortBufferOf(100, 200, 300, 400, 500, 600))
        processor.getOutput()
        processor.flush()

        assertThat(processor.getOutput().hasRemaining()).isFalse()
        assertThat(processor.isEnded()).isFalse()

        processor.queueInput(shortBufferOf(700, 800, 900, 1_000))
        assertThat(processor.getOutput().remaining()).isEqualTo(2 * Short.SIZE_BYTES)
    }

    @Test
    fun reset_returnsProcessorToUnconfiguredState() {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_FLOAT))
        processor.queueInput(floatBufferOf(0.1f, 0.2f, 0.3f, 0.4f))
        processor.getOutput()

        processor.reset()

        assertThat(processor.isActive()).isFalse()
        assertThat(processor.configure(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)))
            .isEqualTo(AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT))
    }

    private fun processPcm16Tone(frequencyHz: Double, amplitude: Double): List<Int> {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))
        processor.queueInput(pcm16SineBytes(frequencyHz, amplitude, frames = 2_048).asDirectNativeBuffer())
        return readShorts(processor.getOutput())
    }

    private fun processInChunks(bytes: ByteArray, requestedChunks: IntArray): ByteArray {
        val processor = HiResSampleRateCapAudioProcessor()
        processor.configure(AudioFormat(384_000, 2, C.ENCODING_PCM_16BIT))
        val output = ByteArrayOutputStream()
        var offset = 0
        var chunkIndex = 0

        while (offset < bytes.size) {
            val requested = requestedChunks[chunkIndex % requestedChunks.size].coerceAtLeast(1)
            val count = minOf(requested, bytes.size - offset)
            val input = ByteBuffer.allocateDirect(count).order(ByteOrder.nativeOrder())
            input.put(bytes, offset, count)
            input.flip()
            processor.queueInput(input)
            val processed = processor.getOutput().duplicate()
            val block = ByteArray(processed.remaining())
            processed.get(block)
            output.write(block)
            offset += count
            chunkIndex += 1
        }
        return output.toByteArray()
    }

    private fun pcm16SineBytes(frequencyHz: Double, amplitude: Double, frames: Int): ByteArray {
        val buffer = ByteBuffer.allocate(frames * 2 * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        repeat(frames) { frame ->
            val value = (sin(2.0 * PI * frequencyHz * frame / 384_000.0) * amplitude * 32_767.0)
                .toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            buffer.putShort(value.toShort())
            buffer.putShort(value.toShort())
        }
        return buffer.array()
    }

    private fun stereoRms(samples: List<Int>): Double {
        val values = samples.map { it / 32_768.0 }
        return sqrt(values.sumOf { it * it } / values.size)
    }

    private fun shortBufferOf(vararg samples: Int): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * Short.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putShort(sample.toShort())
        buffer.flip()
        return buffer
    }

    private fun floatBufferOf(vararg samples: Float): ByteBuffer {
        val buffer = ByteBuffer.allocateDirect(samples.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        for (sample in samples) buffer.putFloat(sample)
        buffer.flip()
        return buffer
    }

    private fun ByteBuffer.put24(value: Int) {
        if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
            put(value.toByte())
            put((value shr 8).toByte())
            put((value shr 16).toByte())
        } else {
            put((value shr 16).toByte())
            put((value shr 8).toByte())
            put(value.toByte())
        }
    }

    private fun readPcm24(buffer: ByteBuffer): List<Int> {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val samples = mutableListOf<Int>()
        while (duplicate.remaining() >= 3) {
            val b0 = duplicate.get().toInt() and 0xFF
            val b1 = duplicate.get().toInt() and 0xFF
            val b2 = duplicate.get().toInt() and 0xFF
            val bits = if (ByteOrder.nativeOrder() == ByteOrder.LITTLE_ENDIAN) {
                b0 or (b1 shl 8) or (b2 shl 16)
            } else {
                (b0 shl 16) or (b1 shl 8) or b2
            }
            samples += if ((bits and 0x800000) != 0) bits or -0x1000000 else bits
        }
        return samples
    }

    private fun readShorts(buffer: ByteBuffer): List<Int> {
        val duplicate = buffer.duplicate().order(ByteOrder.nativeOrder())
        val samples = mutableListOf<Int>()
        while (duplicate.remaining() >= Short.SIZE_BYTES) samples += duplicate.short.toInt()
        return samples
    }

    private fun ByteArray.asDirectNativeBuffer(): ByteBuffer =
        ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).apply {
            put(this@asDirectNativeBuffer)
            flip()
        }
}
