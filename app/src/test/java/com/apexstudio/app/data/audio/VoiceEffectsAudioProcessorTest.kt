package com.apexstudio.app.data.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEffectsAudioProcessorTest {

    private fun pcm16Buffer(samples: ShortArray): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) buf.putShort(s)
        buf.flip()
        return buf
    }

    private fun readShorts(buf: ByteBuffer): ShortArray {
        val dup = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        return ShortArray(dup.remaining() / 2) { dup.short }
    }

    private fun rms(samples: ShortArray, start: Int = 0, end: Int = samples.size): Double {
        if (end <= start) return 0.0
        var sum = 0.0
        for (i in start until end) {
            val v = samples[i].toDouble() / 32768.0
            sum += v * v
        }
        return sqrt(sum / (end - start))
    }

    private fun sinePcm16(sampleRate: Int, frames: Int, freqHz: Double, amp: Double = 0.25): ShortArray =
        ShortArray(frames) { i ->
            (sin(2.0 * PI * freqHz * i / sampleRate) * amp * 32767.0).toInt().toShort()
        }

    @Test
    fun `default settings are effectively off and pass through bit-exact`() {
        val settings = VoiceEffectsAudioProcessor.Settings()
        assertTrue(settings.isEffectivelyOff)
        val processor = VoiceEffectsAudioProcessor(settings)
        processor.configure(AudioFormat(48_000, 1, C.ENCODING_PCM_16BIT))

        val input = sinePcm16(48_000, 512, 440.0)
        processor.queueInput(pcm16Buffer(input))
        val out = readShorts(processor.output)
        assertEquals(input.size, out.size)
        for (i in input.indices) assertEquals(input[i], out[i])
    }

    @Test
    fun `reverb enabled with PRESET_NONE is effectively off`() {
        val settings = VoiceEffectsAudioProcessor.Settings(reverbEnabled = true, reverbPreset = 0)
        assertTrue(settings.isEffectivelyOff)
    }

    @Test
    fun `bass boost increases low-frequency RMS energy`() {
        val sr = 48_000
        val input = sinePcm16(sr, 4096, freqHz = 70.0, amp = 0.2)
        val baselineRms = rms(input, start = 1024)

        val settings = VoiceEffectsAudioProcessor.Settings(
            bassBoostEnabled = true,
            bassBoostStrength = 1000
        )
        assertFalse(settings.isEffectivelyOff)
        val processor = VoiceEffectsAudioProcessor(settings)
        processor.configure(AudioFormat(sr, 1, C.ENCODING_PCM_16BIT))
        processor.queueInput(pcm16Buffer(input))
        val out = readShorts(processor.output)
        assertEquals(input.size, out.size)
        assertTrue("Expected bass boost to raise 70 Hz RMS", rms(out, start = 1024) > baselineRms * 1.4)
    }

    @Test
    fun `3-band EQ boosts and cuts target frequency bands`() {
        val sr = 48_000
        val midSine = sinePcm16(sr, 4096, freqHz = 1000.0, amp = 0.2)
        val baseline = rms(midSine, start = 1024)

        val boost = VoiceEffectsAudioProcessor(VoiceEffectsAudioProcessor.Settings(midEQ = 1000))
        boost.configure(AudioFormat(sr, 1, C.ENCODING_PCM_16BIT))
        boost.queueInput(pcm16Buffer(midSine))
        val boostedOut = readShorts(boost.output)
        assertTrue("Expected midEQ +10 dB to boost 1 kHz", rms(boostedOut, start = 1024) > baseline * 1.8)

        val cut = VoiceEffectsAudioProcessor(VoiceEffectsAudioProcessor.Settings(midEQ = -1000))
        cut.configure(AudioFormat(sr, 1, C.ENCODING_PCM_16BIT))
        cut.queueInput(pcm16Buffer(midSine))
        val cutOut = readShorts(cut.output)
        assertTrue("Expected midEQ -10 dB to attenuate 1 kHz", rms(cutOut, start = 1024) < baseline * 0.5)
    }

    @Test
    fun `echo creates a delayed repeat near 260 ms`() {
        val sr = 48_000
        val totalFrames = sr // 1 second
        val impulse = ShortArray(totalFrames)
        impulse[0] = 20_000

        val processor = VoiceEffectsAudioProcessor(VoiceEffectsAudioProcessor.Settings(echoEnabled = true))
        processor.configure(AudioFormat(sr, 1, C.ENCODING_PCM_16BIT))
        processor.queueInput(pcm16Buffer(impulse))
        val out = readShorts(processor.output)

        val expectedDelay = (sr * 0.260).toInt()
        val windowPeak = out.sliceArray((expectedDelay - 50)..(expectedDelay + 50)).maxOf { abs(it.toInt()) }
        assertTrue("Expected echo peak near 260 ms, got $windowPeak", windowPeak > 2_000)
    }

    @Test
    fun `reverb produces decaying tail and flush clears delay line`() {
        val sr = 48_000
        val impulse = ShortArray(sr / 2)
        impulse[0] = 24_000

        val processor = VoiceEffectsAudioProcessor(
            VoiceEffectsAudioProcessor.Settings(reverbEnabled = true, reverbPreset = 5)
        )
        processor.configure(AudioFormat(sr, 2, C.ENCODING_PCM_16BIT))
        val stereo = ShortArray(impulse.size * 2) { idx -> impulse[idx / 2] }
        processor.queueInput(pcm16Buffer(stereo))
        val out = readShorts(processor.output)
        assertEquals(stereo.size, out.size)
        val tailEnergy = rms(out, start = 6_000, end = 20_000)
        assertTrue("Expected audible reverb tail for Large Hall, got $tailEnergy", tailEnergy > 0.001)

        // Flush must clear delay lines so subsequent silence stays silent
        processor.flush()
        val silence = ShortArray(1024)
        processor.queueInput(pcm16Buffer(silence))
        val afterFlush = readShorts(processor.output)
        assertEquals(0.0, rms(afterFlush), 0.0001)
    }
}
