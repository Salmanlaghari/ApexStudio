package com.apexstudio.app.data.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Shared Media3 [AudioProcessor] implementing the Audio Studio DSP chain:
 * - **3-Band EQ** (Low-Shelf 80 Hz, Peaking 1 kHz, High-Shelf 5 kHz RBJ biquads)
 * - **Bass Boost** (Low-Shelf 90 Hz, up to +9 dB from strength 0..1000)
 * - **Echo** (Circular feedback delay line, ~260 ms delay, 0.38 feedback, 0.34 wet)
 * - **Reverb** (4-branch parallel Schroeder comb bank + 2-stage allpass diffuser,
 *   tuned for `PresetReverb` constants 0..6)
 *
 * Used identically by **BOTH** live preview (via [DenoiseRenderersFactory] attached
 * to ExoPlayer's `DefaultAudioSink`) AND export (via `ExportEngine`'s video and
 * audio processor chains), so preview == export by construction with zero reliance
 * on flaky global-session `android.media.audiofx` hardware effects.
 *
 * Threading: [settings] is `@Volatile` and snapshotted atomically once per buffer.
 * When all effects are neutral/disabled, buffers pass through bit-exact with zero DSP cost.
 */
class VoiceEffectsAudioProcessor(
    initialSettings: Settings = Settings(),
) : AudioProcessor {

    data class Settings(
        val lowEQ: Short = 0,
        val midEQ: Short = 0,
        val highEQ: Short = 0,
        val reverbEnabled: Boolean = false,
        val reverbPreset: Short = 0,
        val echoEnabled: Boolean = false,
        val bassBoostEnabled: Boolean = false,
        val bassBoostStrength: Short = 0,
    ) {
        val isEffectivelyOff: Boolean
            get() = lowEQ == 0.toShort() &&
                midEQ == 0.toShort() &&
                highEQ == 0.toShort() &&
                (!reverbEnabled || reverbPreset <= 0) &&
                !echoEnabled &&
                (!bassBoostEnabled || bassBoostStrength <= 0)
    }

    @Volatile
    var settings: Settings = initialSettings

    private var sampleRate: Int = 0
    private var channelCount: Int = 0
    private var encoding: Int = C.ENCODING_INVALID
    private var passthrough: Boolean = false

    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded: Boolean = false

    // Per-channel biquads (max 2 channels for standard mono/stereo; falls back gracefully for >2)
    private var lowShelf = Array(2) { Biquad() }
    private var midPeak = Array(2) { Biquad() }
    private var highShelf = Array(2) { Biquad() }
    private var bassShelf = Array(2) { Biquad() }

    private var appliedSettings: Settings? = null
    private var appliedSampleRate: Int = 0

    // Echo circular delay lines (per channel)
    private var echoBuf = Array(2) { FloatArray(0) }
    private var echoWriteIdx = 0

    // Schroeder reverb: 4 parallel comb filters + 2 series allpass filters per channel
    private var combBufs = Array(2) { Array(COMB_BASE_MS.size) { FloatArray(0) } }
    private var combIdx = Array(2) { IntArray(COMB_BASE_MS.size) }
    private var allpassBufs = Array(2) { Array(ALLPASS_BASE_MS.size) { FloatArray(0) } }
    private var allpassIdx = Array(2) { IntArray(ALLPASS_BASE_MS.size) }
    private var reverbWet: Float = 0f
    private var reverbFeedback: Float = 0.72f
    private var appliedReverbPreset: Short = -1

    override fun configure(inputAudioFormat: AudioFormat): AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        passthrough = encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT ||
            sampleRate <= 0 || channelCount !in 1..2
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        appliedSettings = null
        appliedSampleRate = 0
        appliedReverbPreset = -1
        if (!passthrough) {
            allocateDelayLines()
            updateCoefficientsIfNeeded(settings)
        }
        return inputAudioFormat
    }

    override fun isActive(): Boolean = true

    override fun isEnded(): Boolean = inputEnded && !outputBuffer.hasRemaining()

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val snap = settings
        if (passthrough || snap.isEffectivelyOff) {
            val out = ByteBuffer.allocateDirect(inputBuffer.remaining())
                .order(ByteOrder.LITTLE_ENDIAN)
            out.put(inputBuffer)
            out.flip()
            outputBuffer = out
            appliedSettings = snap
            return
        }

        updateCoefficientsIfNeeded(snap)

        val src = inputBuffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.position(inputBuffer.limit())

        val floats = when (encoding) {
            C.ENCODING_PCM_16BIT -> {
                val count = src.remaining() / 2
                FloatArray(count) { src.short / 32768f }
            }
            C.ENCODING_PCM_FLOAT -> {
                val count = src.remaining() / 4
                FloatArray(count) {
                    val v = src.float
                    if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
                }
            }
            else -> return
        }

        processInterleavedInPlace(floats, channelCount, snap)

        outputBuffer = when (encoding) {
            C.ENCODING_PCM_FLOAT -> {
                val out = ByteBuffer.allocateDirect(floats.size * 4)
                    .order(ByteOrder.LITTLE_ENDIAN)
                for (s in floats) out.putFloat(s.coerceIn(-1f, 1f))
                out.flip()
                out
            }
            else -> {
                val out = ByteBuffer.allocateDirect(floats.size * 2)
                    .order(ByteOrder.LITTLE_ENDIAN)
                for (s in floats) {
                    val clamped = (s * 32768f).coerceIn(-32768f, 32767f)
                    out.putShort(clamped.toInt().toShort())
                }
                out.flip()
                out
            }
        }
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val out = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return out
    }

    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        clearState()
    }

    override fun reset() {
        flush()
        sampleRate = 0
        channelCount = 0
        encoding = C.ENCODING_INVALID
        passthrough = false
        appliedSettings = null
        appliedSampleRate = 0
        appliedReverbPreset = -1
        echoBuf = Array(2) { FloatArray(0) }
        combBufs = Array(2) { Array(COMB_BASE_MS.size) { FloatArray(0) } }
        allpassBufs = Array(2) { Array(ALLPASS_BASE_MS.size) { FloatArray(0) } }
    }

    /** Processes interleaved float samples in [-1, 1] in-place. */
    private fun processInterleavedInPlace(
        samples: FloatArray,
        channels: Int,
        snap: Settings,
    ) {
        val frames = samples.size / channels
        val eqLowOn = snap.lowEQ != 0.toShort()
        val eqMidOn = snap.midEQ != 0.toShort()
        val eqHighOn = snap.highEQ != 0.toShort()
        val bassOn = snap.bassBoostEnabled && snap.bassBoostStrength > 0
        val echoOn = snap.echoEnabled && echoBuf[0].isNotEmpty()
        val reverbOn = snap.reverbEnabled && combBufs[0][0].isNotEmpty() && reverbWet > 0f

        for (f in 0 until frames) {
            for (c in 0 until channels) {
                var s = samples[f * channels + c]
                if (!s.isFinite()) s = 0f

                // 1. 3-band EQ
                if (eqLowOn) s = lowShelf[c].process(s)
                if (eqMidOn) s = midPeak[c].process(s)
                if (eqHighOn) s = highShelf[c].process(s)

                // 2. Bass boost low-shelf
                if (bassOn) s = bassShelf[c].process(s)

                // 3. Feedback echo delay (~260 ms)
                if (echoOn) {
                    val buf = echoBuf[c]
                    val delayed = buf[echoWriteIdx]
                    val feedbackSample = (s + delayed * ECHO_FEEDBACK).coerceIn(-1.5f, 1.5f)
                    buf[echoWriteIdx] = feedbackSample
                    s += delayed * ECHO_WET
                }

                // 4. Schroeder comb + allpass reverb
                if (reverbOn) {
                    var wet = 0f
                    val cBufs = combBufs[c]
                    val cIdxs = combIdx[c]
                    for (b in cBufs.indices) {
                        val buf = cBufs[b]
                        val idx = cIdxs[b]
                        val out = buf[idx]
                        buf[idx] = (s + out * reverbFeedback).coerceIn(-1.5f, 1.5f)
                        cIdxs[b] = if (idx + 1 >= buf.size) 0 else idx + 1
                        wet += out
                    }
                    wet *= (1f / cBufs.size)

                    val aBufs = allpassBufs[c]
                    val aIdxs = allpassIdx[c]
                    for (a in aBufs.indices) {
                        val buf = aBufs[a]
                        val idx = aIdxs[a]
                        val bufOut = buf[idx]
                        val v = -wet * ALLPASS_GAIN + bufOut
                        buf[idx] = (wet + bufOut * ALLPASS_GAIN).coerceIn(-1.5f, 1.5f)
                        aIdxs[a] = if (idx + 1 >= buf.size) 0 else idx + 1
                        wet = v
                    }
                    s = s * (1f - reverbWet * 0.45f) + wet * reverbWet
                }

                // Soft limiter to prevent harsh digital clipping when multiple boosts stack
                samples[f * channels + c] = if (s > 1f || s < -1f) tanh(s.toDouble()).toFloat() else s
            }
            if (echoOn) {
                val len = echoBuf[0].size
                echoWriteIdx = if (echoWriteIdx + 1 >= len) 0 else echoWriteIdx + 1
            }
        }
    }

    private fun allocateDelayLines() {
        val echoLen = ((sampleRate * ECHO_DELAY_MS) / 1000f).toInt().coerceAtLeast(1)
        echoBuf = Array(2) { FloatArray(echoLen) }
        echoWriteIdx = 0

        for (c in 0..1) {
            val stereoSpread = if (c == 1) 23 else 0
            for (b in COMB_BASE_MS.indices) {
                val len = (((sampleRate * COMB_BASE_MS[b]) / 1000f).toInt() + stereoSpread).coerceAtLeast(1)
                combBufs[c][b] = FloatArray(len)
                combIdx[c][b] = 0
            }
            for (a in ALLPASS_BASE_MS.indices) {
                val len = (((sampleRate * ALLPASS_BASE_MS[a]) / 1000f).toInt() + stereoSpread / 2).coerceAtLeast(1)
                allpassBufs[c][a] = FloatArray(len)
                allpassIdx[c][a] = 0
            }
        }
    }

    private fun clearState() {
        for (c in 0..1) {
            lowShelf[c].reset()
            midPeak[c].reset()
            highShelf[c].reset()
            bassShelf[c].reset()
            echoBuf[c].fill(0f)
            combBufs[c].forEach { it.fill(0f) }
            combIdx[c].fill(0)
            allpassBufs[c].forEach { it.fill(0f) }
            allpassIdx[c].fill(0)
        }
        echoWriteIdx = 0
    }

    private fun updateCoefficientsIfNeeded(snap: Settings) {
        if (snap == appliedSettings && sampleRate == appliedSampleRate) return
        appliedSettings = snap
        appliedSampleRate = sampleRate
        val sr = sampleRate.toDouble()

        // millibels (-1500..1500) -> dB (-15..15)
        val lowDb = (snap.lowEQ.toDouble() / 100.0).coerceIn(-15.0, 15.0)
        val midDb = (snap.midEQ.toDouble() / 100.0).coerceIn(-15.0, 15.0)
        val highDb = (snap.highEQ.toDouble() / 100.0).coerceIn(-15.0, 15.0)
        val bassDb = if (snap.bassBoostEnabled) {
            (snap.bassBoostStrength.coerceIn(0, 1000).toDouble() / 1000.0) * 9.0
        } else 0.0

        for (c in 0..1) {
            lowShelf[c].setLowShelf(sr, freqHz = 80.0, q = 0.707, gainDb = lowDb)
            midPeak[c].setPeaking(sr, freqHz = 1000.0, q = 1.0, gainDb = midDb)
            highShelf[c].setHighShelf(sr, freqHz = 5000.0, q = 0.707, gainDb = highDb)
            bassShelf[c].setLowShelf(sr, freqHz = 90.0, q = 0.707, gainDb = bassDb)
        }

        val preset = snap.reverbPreset.coerceIn(0, 6).toShort()
        if (preset != appliedReverbPreset) {
            appliedReverbPreset = preset
            val (fb, wet) = reverbParamsForPreset(preset)
            reverbFeedback = fb
            reverbWet = wet
        }
    }

    /** RBJ Audio EQ Cookbook biquad (direct form II transposed). */
    private class Biquad {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun reset() {
            z1 = 0.0
            z2 = 0.0
        }

        fun setLowShelf(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            if (gainDb == 0.0 || sampleRate <= 0.0) { setIdentity(); return }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(10.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        }

        fun setHighShelf(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            if (gainDb == 0.0 || sampleRate <= 0.0) { setIdentity(); return }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(10.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha
            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        }

        fun setPeaking(sampleRate: Double, freqHz: Double, q: Double, gainDb: Double) {
            if (gainDb == 0.0 || sampleRate <= 0.0) { setIdentity(); return }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freqHz.coerceIn(10.0, sampleRate * 0.45) / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosW0) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        private fun setIdentity() {
            b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
        }

        fun process(input: Float): Float {
            val x = input.toDouble()
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return if (y.isFinite()) y.toFloat() else input
        }
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer =
            ByteBuffer.allocateDirect(0).order(ByteOrder.LITTLE_ENDIAN)

        private const val ECHO_DELAY_MS = 260f
        private const val ECHO_FEEDBACK = 0.38f
        private const val ECHO_WET = 0.34f

        // Classic mutually-prime Schroeder comb & allpass times (ms)
        private val COMB_BASE_MS = floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)
        private val ALLPASS_BASE_MS = floatArrayOf(5.0f, 1.7f)
        private const val ALLPASS_GAIN = 0.5f

        /** Maps `android.media.audiofx.PresetReverb.PRESET_*` (0..6) to (feedback, wetMix). */
        internal fun reverbParamsForPreset(preset: Short): Pair<Float, Float> = when (preset.toInt()) {
            0 -> 0.0f to 0.0f     // PRESET_NONE
            1 -> 0.55f to 0.22f   // PRESET_SMALLROOM
            2 -> 0.65f to 0.30f   // PRESET_MEDIUMROOM
            3 -> 0.74f to 0.38f   // PRESET_LARGEROOM
            4 -> 0.79f to 0.44f   // PRESET_MEDIUMHALL
            5 -> 0.85f to 0.50f   // PRESET_LARGEHALL
            6 -> 0.81f to 0.46f   // PRESET_PLATE
            else -> 0.65f to 0.30f
        }
    }
}
