package com.apexstudio.app.data.export

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.StatFs
import android.util.Log
import com.apexstudio.app.data.audio.AudioTimelineMath
import com.apexstudio.app.domain.model.AudioTrack
import java.io.File
import java.io.RandomAccessFile
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.floor
import kotlin.math.min

internal fun selectEnabledMusicTracks(tracks: List<AudioTrack>): List<AudioTrack> =
    tracks.filter { AudioTimelineMath.isEnabled(it, tracks) }

internal fun mixDurationFrames(videoDurationUs: Long, sampleRate: Int): Long? {
    if (videoDurationUs <= 0L) return null
    require(sampleRate > 0) { "Sample rate must be positive" }
    return ((videoDurationUs.toDouble() / 1_000_000.0) * sampleRate).toLong()
}

internal fun mixDurationFitsWav(videoDurationUs: Long, sampleRate: Int, maxFrames: Long): Boolean =
    mixDurationFrames(videoDurationUs, sampleRate)?.let { it <= maxFrames } ?: true

/** Estimate extra disk needed while the input video remains beside the mix artifacts. */
internal fun estimateMusicMixRequiredBytes(
    videoDurationUs: Long,
    sampleRate: Int,
    inputVideoBytes: Long,
    aacBitrate: Int
): Long? {
    val frames = mixDurationFrames(videoDurationUs, sampleRate) ?: return null
    require(inputVideoBytes >= 0L) { "Input video size must not be negative" }
    require(aacBitrate > 0) { "AAC bitrate must be positive" }

    val wavBytes = saturatedAdd(44L, saturatedMultiply(frames, 4L))
    val aacBytes = saturatedCeilMultiplyDivide(videoDurationUs, aacBitrate.toLong(), 8_000_000L)
    val encodedSamples = ceilDivide(frames, 1024L)
    val spoolBytes = saturatedAdd(aacBytes, saturatedMultiply(encodedSamples, 16L))
    // The muxed video track is copied bit-for-bit; input size is a conservative
    // proxy for it, with the newly encoded AAC track added separately.
    val muxBytes = saturatedAdd(inputVideoBytes, aacBytes)
    val unreservedBytes = saturatedAdd(wavBytes, saturatedAdd(spoolBytes, muxBytes))
    return saturatedAdd(unreservedBytes, ceilDivide(unreservedBytes, 10L))
}

internal fun requireMusicMixStorageAvailable(availableBytes: Long, requiredBytes: Long) {
    require(availableBytes >= 0L) { "Available storage must not be negative" }
    require(requiredBytes >= 0L) { "Required storage must not be negative" }
    if (availableBytes < requiredBytes) {
        val mib = 1024L * 1024L
        throw IllegalStateException(
            "Not enough free storage to mix timeline audio (need about ${ceilDivide(requiredBytes, mib)} MiB; " +
                "${availableBytes / mib} MiB available). Free up storage and try again."
        )
    }
}

private fun ceilDivide(value: Long, divisor: Long): Long =
    value / divisor + if (value % divisor == 0L) 0L else 1L

private fun saturatedAdd(left: Long, right: Long): Long =
    if (left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right

private fun saturatedMultiply(left: Long, right: Long): Long =
    if (left == 0L || right == 0L) 0L
    else if (left > Long.MAX_VALUE / right) Long.MAX_VALUE
    else left * right

private fun saturatedCeilMultiplyDivide(value: Long, multiplier: Long, divisor: Long): Long {
    val whole = value / divisor
    val remainder = value % divisor
    return saturatedAdd(
        saturatedMultiply(whole, multiplier),
        ceilDivide(saturatedMultiply(remainder, multiplier), divisor)
    )
}

internal data class EncodedAudioSample(val data: ByteArray, val ptsUs: Long, val flags: Int)

/** Temporary-file backed AAC samples; only one sample payload is resident while muxing. */
internal class EncodedAudioSampleSpool(val file: File) : AutoCloseable {
    private var output: DataOutputStream? = DataOutputStream(BufferedOutputStream(FileOutputStream(file)))
    private var input: DataInputStream? = null

    var sampleCount: Int = 0
        private set

    fun append(sample: EncodedAudioSample) {
        require(sample.data.isNotEmpty()) { "Encoded audio samples must not be empty" }
        val sink = checkNotNull(output) { "AAC sample spool is already closed for writing" }
        sink.writeInt(sample.data.size)
        sink.writeLong(sample.ptsUs)
        sink.writeInt(sample.flags)
        sink.write(sample.data)
        sampleCount = Math.addExact(sampleCount, 1)
    }

    fun finishWriting() {
        output?.flush()
        output?.close()
        output = null
    }

    fun readNext(): EncodedAudioSample? {
        finishWriting()
        val source = input ?: DataInputStream(BufferedInputStream(FileInputStream(file))).also { input = it }
        val size = try {
            source.readInt()
        } catch (_: EOFException) {
            return null
        }
        require(size > 0) { "Invalid encoded audio sample size" }
        val ptsUs = source.readLong()
        val flags = source.readInt()
        val data = ByteArray(size)
        source.readFully(data)
        return EncodedAudioSample(data, ptsUs, flags)
    }

    override fun close() {
        runCatching { output?.close() }
        runCatching { input?.close() }
        output = null
        input = null
        file.delete()
    }
}

/**
 * Mixes timeline music tracks into an exported video file.
 *
 * Media3 Transformer (used by [ExportEngine]) renders the selected clip with
 * all its audio effects, but it cannot mix extra timeline audio tracks on top.
 * This mixer closes that gap: it decodes the exported file's audio plus every
 * unmuted [AudioTrack], mixes them in software (per-track volume, fade
 * in/out, each placed at its [AudioTrack.startTimeMs] timeline offset),
 * re-encodes to AAC and muxes with the video track copied bit-for-bit.
 *
 * Pipeline (all streaming, bounded memory):
 *  1. Decode every source to stereo 44.1 kHz float and mix window-by-window
 *     into a temporary PCM WAV (capped at the video duration).
 *  2. Transcode the WAV to a temporary AAC-sample spool on disk.
 *  3. Mux: video track copied from the input + the mixed AAC track,
 *     interleaved by presentation timestamp.
 *
 * Must be called on a background thread (blocking MediaCodec I/O).
 * Unreadable added tracks are skipped. If the input's existing audio cannot be
 * decoded, preserve the input instead of replacing it with an incomplete mix.
 */
object MusicExportMixer {

    /** Maps MediaExtractor sample flags to MediaCodec.BufferInfo flags explicitly. */
    private fun extractorFlagsToCodecFlags(sampleFlags: Int): Int {
        var flags = 0
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
        }
        if (sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
            flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
        }
        return flags
    }

    private const val TAG = "MusicExportMixer"
    private const val SAMPLE_RATE = 44100
    private const val CHANNELS = 2
    private const val WINDOW_FRAMES = 2048
    private const val AAC_BITRATE = 128_000

    /**
     * Max stereo 44.1 kHz frames addressable in a 32-bit WAV:
     * (2^31 - 1 - 36 header bytes) / 4 bytes per frame ≈ 3.4 hours.
     */
    internal const val MAX_WAV_FRAMES = (Int.MAX_VALUE - 36) / (CHANNELS * 2)

    data class MixResult(
        val outputFile: File,
        val mixedTracks: Int,
        val skippedTracks: Int,
        val warning: String? = null
    )

    private class PlacedTrack(
        val track: AudioTrack,
        val decoder: TrackDecoder,
        val startFrame: Long,
        val playFrames: Long,
        var done: Boolean = false
    )

    private data class EncodedAudio(
        val format: MediaFormat,
        val frames: EncodedAudioSampleSpool
    )

    fun mixMusicIntoVideo(
        context: Context,
        inputVideo: File,
        tracks: List<AudioTrack>,
        outputVideo: File,
        onStage: (ExportProgressStage) -> Unit = {},
        checkCancelled: () -> Unit = {}
    ): MixResult {
        checkCancelled()
        onStage(ExportProgressStage.AUDIO_PREPARATION)
        require(inputVideo.exists()) { "Input video missing: ${inputVideo.absolutePath}" }
        val outputDirectory = requireNotNull(outputVideo.absoluteFile.parentFile)
        if (!outputDirectory.exists() && !outputDirectory.mkdirs()) {
            throw IllegalStateException("Cannot create music mix temporary directory")
        }
        val enabledTracks = selectEnabledMusicTracks(tracks)
        if (enabledTracks.isEmpty()) {
            inputVideo.copyTo(outputVideo, overwrite = true)
            return MixResult(outputVideo, 0, 0)
        }

        // ---- 1. Probe input -------------------------------------------------
        val probe = MediaExtractor()
        var videoTrackIdx = -1
        var videoFormat: MediaFormat? = null
        var inputAudioTrackIdx = -1
        try {
            probe.setDataSource(inputVideo.absolutePath)
            for (i in 0 until probe.trackCount) {
                val f = probe.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && videoTrackIdx == -1) {
                    videoTrackIdx = i
                    videoFormat = f
                }
                if (mime.startsWith("audio/") && inputAudioTrackIdx == -1) inputAudioTrackIdx = i
            }
        } finally {
            probe.release()
        }
        val vFormat = videoFormat
            ?: throw IllegalArgumentException("No video track in ${inputVideo.name}")
        val videoDurationUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) {
            vFormat.getLong(MediaFormat.KEY_DURATION)
        } else 0L
        // Bail before burning decode/mix CPU on a mix that could never fit
        // in the 32-bit WAV intermediate (only checkable when the video
        // duration is known; otherwise the mix stops at source exhaustion).
        require(mixDurationFitsWav(videoDurationUs, SAMPLE_RATE, MAX_WAV_FRAMES.toLong())) {
            "Music mix too long for the WAV intermediate (~3.4h max)"
        }
        estimateMusicMixRequiredBytes(
            videoDurationUs = videoDurationUs,
            sampleRate = SAMPLE_RATE,
            inputVideoBytes = inputVideo.length(),
            aacBitrate = AAC_BITRATE
        )?.let { requiredBytes ->
            requireMusicMixStorageAvailable(
                availableBytes = StatFs(outputDirectory.absolutePath).availableBytes,
                requiredBytes = requiredBytes
            )
        }
        val durationCapFrames = mixDurationFrames(videoDurationUs, SAMPLE_RATE) ?: Long.MAX_VALUE

        // ---- 2. Open source decoders ----------------------------------------
        val original: TrackDecoder? = if (inputAudioTrackIdx != -1) {
            try {
                TrackDecoder.open(inputVideo.absolutePath, inputAudioTrackIdx)
            } catch (e: Exception) {
                Log.w(TAG, "Original audio not decodable; preserving input and skipping added audio mix", e)
                null
            }
        } else null

        preserveOriginalVideoWhenAudioCannotBeDecoded(
            inputVideo = inputVideo,
            outputVideo = outputVideo,
            inputHasAudioTrack = inputAudioTrackIdx != -1,
            originalAudioDecoded = original != null,
            requestedTrackCount = enabledTracks.size
        )?.let { return it }

        val placed = mutableListOf<PlacedTrack>()
        var skipped = 0
        try {
            for (t in enabledTracks) {
                checkCancelled()
                val placement = AudioTimelineMath.placement(t, SAMPLE_RATE)
                if (placement == null || placement.playFrames <= 0L) {
                    skipped++
                    continue
                }
                val decoder = try {
                    TrackDecoder.openUri(context, t.uri, placement.sourceWindow.startMs)
                } catch (e: Exception) {
                    Log.w(TAG, "Skipping undecodable music track: ${t.name}", e)
                    null
                }
                if (decoder == null) {
                    skipped++
                    continue
                }
                if (placement.startFrame >= durationCapFrames) {
                    decoder.release()
                    skipped++
                    continue
                }
                placed.add(PlacedTrack(t, decoder, placement.startFrame, placement.playFrames))
            }

            if (placed.isEmpty()) {
                // Nothing to mix — keep the original file untouched.
                inputVideo.copyTo(outputVideo, overwrite = true)
                return MixResult(outputVideo, 0, skipped)
            }

            // ---- 3. Mix to a temporary WAV ----------------------------------
            val wavFile = File.createTempFile("apex_mix_", ".wav", outputDirectory)
            var encodedAudio: EncodedAudio? = null
            try {
                onStage(ExportProgressStage.AUDIO_MIX)
                renderMixWav(original, placed, durationCapFrames, wavFile, checkCancelled)
                // ---- 4. WAV -> AAC ------------------------------------------
                val encoded = transcodeWavToAac(wavFile, checkCancelled)
                encodedAudio = encoded
                if (wavFile.exists() && !wavFile.delete()) {
                    Log.w(TAG, "Could not delete PCM mix before muxing")
                }
                // ---- 5. Mux video copy + mixed AAC --------------------------
                onStage(ExportProgressStage.MUX)
                muxVideoWithAudio(
                    inputVideo, videoTrackIdx, vFormat,
                    encoded.frames, encoded.format, outputVideo, checkCancelled
                )
            } finally {
                wavFile.delete()
                encodedAudio?.frames?.close()
            }
            return MixResult(outputVideo, placed.size, skipped)
        } finally {
            original?.release()
            placed.forEach { runCatching { it.decoder.release() } }
        }
    }

    // ------------------------------------------------------------------
    // Pass 1: software mix to PCM WAV
    // ------------------------------------------------------------------

    private fun renderMixWav(
        original: TrackDecoder?,
        placed: List<PlacedTrack>,
        durationCapFrames: Long,
        wavFile: File,
        checkCancelled: () -> Unit
    ) {
        val mix = FloatArray(WINDOW_FRAMES * CHANNELS)
        val tmp = FloatArray(WINDOW_FRAMES * CHANNELS)
        val pcm = ByteArray(WINDOW_FRAMES * CHANNELS * 2)
        // Volume keyframes, sorted once per track (sorting per sample
        // would allocate on the audio hot path). Empty list = the
        // track's scalar volume applies (see interpolate below).
        val sortedVolumeKfsByTrack = placed.map {
            it.track.volumeKeyframes.sortedBy { kf -> kf.timeMs }
        }
        val sortedPanKfsByTrack = placed.map {
            it.track.panKeyframes.sortedBy { kf -> kf.timeMs }
        }

        RandomAccessFile(wavFile, "rw").use { raf ->
            // Placeholder header; rewritten with real sizes at the end.
            raf.write(wavHeader(0))
            var globalFrame = 0L
            var totalFrames = 0L

            while (globalFrame < durationCapFrames) {
                checkCancelled()
                val frames = min(WINDOW_FRAMES.toLong(), durationCapFrames - globalFrame).toInt()
                mix.fill(0f)

                // Original clip audio (Transformer already applied its fx/volume).
                if (original != null) {
                    val n = original.readFrames(tmp, frames)
                    for (i in 0 until n) {
                        mix[i * 2] += tmp[i * 2]
                        mix[i * 2 + 1] += tmp[i * 2 + 1]
                    }
                }

                // Music tracks.
                for ((trackIdx, p) in placed.withIndex()) {
                    if (p.done) continue
                    val w0 = globalFrame
                    val w1 = globalFrame + frames
                    val s0 = maxOf(w0, p.startFrame)
                    val endFrame = ExportAudioTimelineMapping.endFrame(p.startFrame, p.playFrames)
                    val s1 = minOf(w1, endFrame)
                    if (s1 > s0) {
                        val need = (s1 - s0).toInt()
                        val n = p.decoder.readFrames(tmp, need)
                        val sortedVolumeKfs = sortedVolumeKfsByTrack[trackIdx]
                        val sortedPanKfs = sortedPanKfsByTrack[trackIdx]
                        for (i in 0 until n) {
                            val g = s0 + i
                            val env = AudioTimelineMath.fadeEnvelopeAtFrame(
                                g - p.startFrame, p.playFrames,
                                p.track.fadeInMs, p.track.fadeOutMs, SAMPLE_RATE
                            )
                            val timelineMs = AudioTimelineMath.frameTimeMs(g, SAMPLE_RATE)
                            // Volume keyframes: interpolated absolute
                            // volume at this frame's timeline time
                            // (sample-accurate; no keyframes = scalar
                            // volume, muted = 0 — same as before).
                            val kfVol = if (p.track.isMuted) 0f else
                                AudioTimelineMath.volumeAt(p.track, timelineMs, sortedVolumeKfs)
                            val v = kfVol * env
                            val (panLeft, panRight) = AudioTimelineMath.stereoGainsAt(
                                p.track, timelineMs, sortedPanKfs
                            )
                            val idx = ((g - w0) * 2).toInt()
                            mix[idx] += tmp[i * 2] * v * panLeft
                            mix[idx + 1] += tmp[i * 2 + 1] * v * panRight
                        }
                    }
                    if (w0 >= endFrame || p.decoder.isEos()) {
                        p.done = true
                    }
                }

                // Clamp + convert to PCM16LE.
                for (i in 0 until frames * CHANNELS) {
                    val s = (mix[i] * 32767f).toInt().coerceIn(-32768, 32767)
                    pcm[i * 2] = (s and 0xFF).toByte()
                    pcm[i * 2 + 1] = ((s shr 8) and 0xFF).toByte()
                }
                raf.write(pcm, 0, frames * CHANNELS * 2)
                globalFrame += frames
                totalFrames = globalFrame

                // All sources exhausted: stop early instead of writing silence
                // up to the duration cap.
                val allDone = (original?.isEos() ?: true) && placed.all { it.done }
                if (allDone) break
            }

            // Rewrite the header with the real data size. The 36 bytes of
            // header must fit in the 32-bit size field too, hence MAX_WAV_FRAMES.
            require(totalFrames <= MAX_WAV_FRAMES) {
                "Mixed audio exceeds WAV size limits"
            }
            raf.seek(0)
            raf.write(wavHeader((totalFrames * CHANNELS * 2).toInt()))
        }
    }

    private fun wavHeader(dataBytes: Int): ByteArray {
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        header.put("RIFF".toByteArray())
        header.putInt(36 + dataBytes)
        header.put("WAVE".toByteArray())
        header.put("fmt ".toByteArray())
        header.putInt(16)
        header.putShort(1) // PCM
        header.putShort(CHANNELS.toShort())
        header.putInt(SAMPLE_RATE)
        header.putInt(SAMPLE_RATE * CHANNELS * 2)
        header.putShort((CHANNELS * 2).toShort())
        header.putShort(16)
        header.put("data".toByteArray())
        header.putInt(dataBytes)
        return header.array()
    }

    // ------------------------------------------------------------------
    // Pass 2: WAV -> AAC
    // ------------------------------------------------------------------

    private fun transcodeWavToAac(wavFile: File, checkCancelled: () -> Unit): EncodedAudio {
        val encFormat = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, CHANNELS
        )
        encFormat.setInteger(
            MediaFormat.KEY_AAC_PROFILE,
            MediaCodecInfo.CodecProfileLevel.AACObjectLC
        )
        encFormat.setInteger(MediaFormat.KEY_BIT_RATE, AAC_BITRATE)
        encFormat.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 32 * 1024)

        val encoder = setupWithCleanup(
            resource = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC),
            setup = {
                it.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                it.start()
            },
            cleanup = { it.release() }
        )
        var frameSpoolForCleanup: EncodedAudioSampleSpool? = null
        var handedOff = false
        try {
            val frameSpool = EncodedAudioSampleSpool(
                File.createTempFile("apex_aac_", ".frames", wavFile.parentFile)
            )
            frameSpoolForCleanup = frameSpool
            var outFormat: MediaFormat? = null
            val info = MediaCodec.BufferInfo()
            // Derive every PTS from cumulative frames, avoiding per-chunk drift.
            var totalFramesIn = 0L
            fun framePtsUs() = (totalFramesIn * 1_000_000L) / SAMPLE_RATE

            RandomAccessFile(wavFile, "r").use { raf ->
                raf.seek(44)
                var inputDone = false
                val chunk = ByteArray(16 * 1024)
                pumpCodecUntilOutputEos {
                    checkCancelled()
                    var progressed = false
                    if (!inputDone) {
                        val inIdx = encoder.dequeueInputBuffer(5000)
                        if (inIdx >= 0) {
                            val ib = requireNotNull(encoder.getInputBuffer(inIdx)) {
                                "AAC encoder returned no input buffer"
                            }
                            ib.clear()
                            check(ib.remaining() >= CHANNELS * 2) {
                                "AAC encoder input buffer cannot hold a PCM frame"
                            }
                            val want = min(chunk.size, ib.remaining()) / (CHANNELS * 2) * (CHANNELS * 2)
                            val n = raf.read(chunk, 0, want)
                            if (n <= 0) {
                                encoder.queueInputBuffer(
                                    inIdx, 0, 0, framePtsUs(),
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                check(n % (CHANNELS * 2) == 0) { "Truncated PCM frame" }
                                ib.put(chunk, 0, n)
                                encoder.queueInputBuffer(inIdx, 0, n, framePtsUs(), 0)
                                totalFramesIn += n / (CHANNELS * 2)
                            }
                            progressed = true
                        }
                    }
                    val outIdx = encoder.dequeueOutputBuffer(info, 8000)
                    var outputEnded = false
                    when {
                        outIdx >= 0 -> {
                            try {
                                if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                                    info.size > 0
                                ) {
                                    frameSpool.append(
                                        EncodedAudioSample(
                                            copyEncodedOutput(
                                                encoder.getOutputBuffer(outIdx), info.offset, info.size
                                            ),
                                            info.presentationTimeUs,
                                            info.flags
                                        )
                                    )
                                }
                                outputEnded = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                                // Empty non-EOS output is not forward progress.
                                progressed = progressed || info.size > 0 || outputEnded
                            } finally {
                                encoder.releaseOutputBuffer(outIdx, false)
                            }
                        }
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            outFormat = encoder.outputFormat
                            progressed = true
                        }
                    }
                    CodecPumpStep(progressed, outputEnded)
                }
            }
            // The encoder's actual format contains codec-specific AAC data.
            // A requested input format is not a valid substitute for it.
            val fmt = checkNotNull(outFormat) { "AAC encoder produced no output format" }
            check(frameSpool.sampleCount > 0) { "AAC encoder produced no audio samples" }
            frameSpool.finishWriting()
            handedOff = true
            return EncodedAudio(fmt, frameSpool)
        } finally {
            if (!handedOff) frameSpoolForCleanup?.close()
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
        }
    }

    // ------------------------------------------------------------------
    // Pass 3: mux (video copied + mixed AAC, interleaved by pts)
    // ------------------------------------------------------------------

    private fun muxVideoWithAudio(
        inputVideo: File,
        videoTrackIdx: Int,
        videoFormat: MediaFormat,
        audioFrames: EncodedAudioSampleSpool,
        audioFormat: MediaFormat,
        outputVideo: File,
        checkCancelled: () -> Unit
    ) {
        withExportResource(
            acquire = { MediaExtractor() },
            cleanup = { extractor -> runCatching { extractor.release() } }
        ) { vEx ->
            vEx.setDataSource(inputVideo.absolutePath)
            vEx.selectTrack(videoTrackIdx)

            withExportResource(
                acquire = {
                    MediaMuxer(outputVideo.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                },
                cleanup = { muxer -> runCatching { muxer.release() } }
            ) { muxer ->
                // The video samples are copied unchanged, but MediaMuxer does not
                // infer the MP4 display transform from the input MediaFormat.
                // Keep portrait/rotated clips upright after adding the AAC track.
                val rotation = if (videoFormat.containsKey(MediaFormat.KEY_ROTATION)) {
                    videoFormat.getInteger(MediaFormat.KEY_ROTATION)
                } else 0
                if (rotation == 90 || rotation == 180 || rotation == 270) {
                    muxer.setOrientationHint(rotation)
                }
                val vOut = muxer.addTrack(videoFormat)
                val aOut = muxer.addTrack(audioFormat)
                muxer.start()

                // Size the sample buffer from the track's max input size when
                // declared — 4K keyframes can exceed a small fixed buffer — but
                // cap it: extractors can report absurd values that would OOM.
                val maxInputSize = if (videoFormat.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                    videoFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                } else 0
                val vBuf = ByteBuffer.allocate(
                    maxOf(8 * 1024 * 1024, min(maxInputSize, 64 * 1024 * 1024))
                )
                val vInfo = MediaCodec.BufferInfo()
                fun readVideo(): Boolean {
                    val n = vEx.readSampleData(vBuf, 0)
                    if (n < 0) return false
                    vInfo.set(0, n, vEx.sampleTime, extractorFlagsToCodecFlags(vEx.sampleFlags))
                    vEx.advance()
                    return true
                }

                fun writeVideo() {
                    vBuf.position(vInfo.offset)
                    vBuf.limit(vInfo.offset + vInfo.size)
                    muxer.writeSampleData(vOut, vBuf, vInfo)
                }

                fun writeAudio(f: EncodedAudioSample) {
                    val buf = ByteBuffer.wrap(f.data)
                    val bi = MediaCodec.BufferInfo()
                    bi.set(0, f.data.size, f.ptsUs, f.flags)
                    muxer.writeSampleData(aOut, buf, bi)
                }

                var videoAvail = readVideo()
                var audioSample = audioFrames.readNext()
                while (videoAvail || audioSample != null) {
                    checkCancelled()
                    val a = audioSample
                    if (videoAvail && (a == null || vInfo.presentationTimeUs <= a.ptsUs)) {
                        writeVideo()
                        videoAvail = readVideo()
                    } else if (a != null) {
                        writeAudio(a)
                        audioSample = audioFrames.readNext()
                    } else {
                        break
                    }
                }
                muxer.stop()
            }
        }
    }

    // ------------------------------------------------------------------
    // Mixer internals
    // ------------------------------------------------------------------

    /**
     * Volume envelope 0..1 for a music frame at [posFrames] inside its play
     * window ([playFrames] long), with linear fade in/out. Pure function,
     * unit-tested.
     */
    internal fun fadeEnvelope(
        posFrames: Long,
        playFrames: Long,
        fadeInMs: Long,
        fadeOutMs: Long
    ): Float = AudioTimelineMath.fadeEnvelopeAtFrame(
        posFrames, playFrames, fadeInMs, fadeOutMs, SAMPLE_RATE
    )

    /** Keeps source audio intact rather than muxing an incomplete added-audio mix. */
    internal fun preserveOriginalVideoWhenAudioCannotBeDecoded(
        inputVideo: File,
        outputVideo: File,
        inputHasAudioTrack: Boolean,
        originalAudioDecoded: Boolean,
        requestedTrackCount: Int
    ): MixResult? {
        if (!inputHasAudioTrack || originalAudioDecoded) return null
        outputVideo.parentFile?.mkdirs()
        inputVideo.copyTo(outputVideo, overwrite = true)
        return MixResult(
            outputFile = outputVideo,
            mixedTracks = 0,
            skippedTracks = requestedTrackCount,
            warning = AudioMixExportNotice.ORIGINAL_AUDIO_PRESERVED
        )
    }

    /**
     * Decodes one audio track to stereo 44.1 kHz float frames.
     * Handles file paths, `file://` URIs and `content://` URIs.
     */
    private class TrackDecoder private constructor(
        private val extractor: MediaExtractor,
        private val decoder: MediaCodec,
        private val sourceStartUs: Long
    ) {
        private val info = MediaCodec.BufferInfo()
        private var inputDone = false
        private var outputDone = false
        private var inSampleRate = SAMPLE_RATE
        private var inChannels = CHANNELS
        private var pcmEncoding = 2

        private val pending = ExportPcmQueue(CHANNELS)

        // Linear-resample state (carried across decoder output buffers).
        private var rsPos = 0.0
        private val rsCarry = FloatArray(CHANNELS)

        companion object {
            /** Opens track [audioTrackIndex] of a plain file path. */
            fun open(path: String, audioTrackIndex: Int): TrackDecoder {
                val ex = MediaExtractor()
                try {
                    ex.setDataSource(path)
                } catch (e: Exception) {
                    ex.release()
                    throw e
                }
                return openSelected(ex, audioTrackIndex, 0L)
            }

            /** Opens the first audio track of a path / file:// / content:// URI. */
            fun openUri(context: Context, uri: String, sourceStartMs: Long): TrackDecoder {
                val ex = MediaExtractor()
                val audioIdx = prepareWithCleanup(
                    resource = ex,
                    prepare = { extractor ->
                        val sourceUri = Uri.parse(uri)
                        when (sourceUri.scheme) {
                            "content" -> extractor.setDataSource(context, sourceUri, null)
                            "file" -> {
                                // Uri.path decodes escaped characters such as %20 before the native path API.
                                val decodedPath = sourceUri.path
                                    ?: throw IllegalArgumentException("Missing file path in $uri")
                                extractor.setDataSource(decodedPath)
                            }
                            else -> extractor.setDataSource(uri)
                        }
                        (0 until extractor.trackCount).firstOrNull { index ->
                            extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
                                ?.startsWith("audio/") == true
                        } ?: throw IllegalArgumentException("No audio track in $uri")
                    },
                    cleanup = { extractor -> runCatching { extractor.release() } }
                )
                return openSelected(ex, audioIdx, ExportAudioTimelineMapping.millisToMicros(sourceStartMs))
            }

            private fun openSelected(ex: MediaExtractor, idx: Int, sourceStartUs: Long): TrackDecoder {
                try {
                    val format = ex.getTrackFormat(idx)
                    val mime = format.getString(MediaFormat.KEY_MIME)
                        ?: throw IllegalArgumentException("Missing MIME")
                    ex.selectTrack(idx)
                    // Seek near the source in-point, then discard decoded
                    // preroll by presentation timestamp in convertAndAppend.
                    if (sourceStartUs > 0L) {
                        ex.seekTo(sourceStartUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }
                    val dec = MediaCodec.createDecoderByType(mime)
                    setupWithCleanup(
                        resource = dec,
                        setup = {
                            it.configure(format, null, null, 0)
                            it.start()
                        },
                        cleanup = { it.release() }
                    )
                    return TrackDecoder(ex, dec, sourceStartUs)
                } catch (e: Throwable) {
                    ex.release()
                    throw e
                }
            }
        }

        /** Reads up to [frames] stereo-interleaved 44.1 kHz float samples. 0 = EOS. */
        fun readFrames(out: FloatArray, frames: Int): Int {
            var written = 0
            while (written < frames) {
                if (pending.isEmpty && !fillPending()) break
                written += pending.read(out, written, frames - written)
            }
            return written
        }

        fun isEos(): Boolean = outputDone && pending.isEmpty

        fun release() {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { extractor.release() }
        }

        private fun updateFormat(format: MediaFormat) {
            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                inSampleRate = rate?.takeIf { it > 0 } ?: SAMPLE_RATE
            }
            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                val ch = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                inChannels = ch?.takeIf { it > 0 } ?: CHANNELS
            }
            // "pcm-encoding" string key avoids the API-28+ constant; 2 = 16-bit.
            // getInteger(key, default) is API 29; guard it for minSdk 26 with a real fallback.
            pcmEncoding = if (android.os.Build.VERSION.SDK_INT >= 29) format.getInteger("pcm-encoding", 2) else 2
            ExportPcmSamples.bytesPerSample(pcmEncoding)
        }

        /** Decodes the next output buffer into [pending]. False when drained. */
        private fun fillPending(): Boolean {
            pending.prepareAppend(0)
            val watchdog = ExportCodecWatchdog()
            while (pending.isEmpty && !outputDone) {
                if (!inputDone) {
                    val inIdx = decoder.dequeueInputBuffer(2000)
                    if (inIdx >= 0) {
                        val ib = decoder.getInputBuffer(inIdx)
                        if (ib == null) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, 0)
                            watchdog.progressed()
                        } else {
                            val n = extractor.readSampleData(ib, 0)
                            if (n < 0) {
                                decoder.queueInputBuffer(
                                    inIdx, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                                watchdog.progressed()
                            } else {
                                decoder.queueInputBuffer(inIdx, 0, n, extractor.sampleTime, 0)
                                extractor.advance()
                                watchdog.progressed()
                            }
                        }
                    }
                }
                watchdog.throwIfTimedOut()
                val outIdx = decoder.dequeueOutputBuffer(
                    info,
                    min(8000L, watchdog.remainingMs() * 1000L).coerceAtLeast(1L)
                )
                when {
                    outIdx >= 0 -> {
                        watchdog.progressed()
                        try {
                            val ob = decoder.getOutputBuffer(outIdx)
                            if (ob != null && info.size > 0) {
                                updateFormat(decoder.outputFormat)
                                convertAndAppend(
                                    ExportPcmSamples.window(ob, info.offset, info.size),
                                    info.size, info.presentationTimeUs
                                )
                            }
                        } finally {
                            decoder.releaseOutputBuffer(outIdx, false)
                        }
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                            return !pending.isEmpty
                        }
                    }
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        updateFormat(decoder.outputFormat)
                        watchdog.progressed()
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        // EOS on input is not EOS on output. The codec may still
                        // have delayed samples to emit, so wait for an actual
                        // output EOS, failing only after sustained inactivity.
                        watchdog.throwIfTimedOut()
                    }
                }
            }
            return !pending.isEmpty
        }

        private fun nativeSample(le: ByteBuffer, size: Int, frame: Int, ch: Int): Float {
            val srcCh = when {
                inChannels == 1 -> 0
                ch < inChannels -> ch
                else -> 0
            }
            val sample = frame * inChannels + srcCh
            val bytes = ExportPcmSamples.bytesPerSample(pcmEncoding)
            return if (sample.toLong() * bytes + bytes > size) 0f
                else ExportPcmSamples.sample(le, sample, pcmEncoding)
        }

        /**
         * Converts one decoder output buffer to stereo 44.1 kHz float and
         * appends it to [pending], with linear resampling when the decoder's
         * native rate differs. Resample state ([rsPos]/[rsCarry]) carries
         * across buffers so there are no clicks at buffer boundaries.
         */
        private fun convertAndAppend(ob: ByteBuffer, size: Int, presentationTimeUs: Long) {
            val le = ob.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            val bytesPerSample = ExportPcmSamples.bytesPerSample(pcmEncoding)
            val frames = size / bytesPerSample / inChannels.coerceAtLeast(1)
            if (frames <= 0) return
            val step = inSampleRate.toDouble() / SAMPLE_RATE
            // Upper bound on output frames for this buffer.
            val maxOut = ((frames + 1) / step).toInt() + 2
            pending.prepareAppend(maxOut)

            fun s(idx: Int, ch: Int): Float =
                if (idx < 0) rsCarry[ch] else nativeSample(le, size, idx, ch)

            var f = 0
            while (true) {
                val i = floor(rsPos).toInt()
                if (i + 1 >= frames) break
                val frac = (rsPos - i).toFloat()
                val outputTimeUs = presentationTimeUs + ((rsPos * 1_000_000.0) / inSampleRate).toLong()
                if (outputTimeUs >= sourceStartUs) {
                    for (c in 0 until CHANNELS) {
                        val s0 = s(i, c)
                        val s1 = s(i + 1, c)
                        pending.samples[(pending.frames + f) * CHANNELS + c] = s0 + (s1 - s0) * frac
                    }
                    f++
                }
                rsPos += step
            }
            // Carry the last input frame and rebase the position for the next buffer.
            for (c in 0 until CHANNELS) rsCarry[c] = nativeSample(le, size, frames - 1, c)
            rsPos -= frames
            pending.appended(f)
        }
    }
}
