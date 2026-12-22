package com.apexstudio.app.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AudioWaveformData(
    val samples: FloatArray,
    val durationMs: Long,
    val peakLevel: Float
)

/**
 * Media analysis helpers.
 *
 * [analyzeAudioWaveform] extracts a *real* amplitude envelope for the
 * A1 track: the selected audio track is decoded to raw 16-bit PCM with
 * MediaCodec (MP3/AAC/whatever the container holds), then the decoded
 * samples are bucketed into [sampleCount] bars covering the [trimStartMs]
 * → [trimEndMs] window. Compressed frames are never read as PCM — that
 * produced noise-shaped garbage for every AAC/MP3 source.
 */
class MediaAnalyzer {

    suspend fun analyzeAudioWaveform(
        uri: String,
        context: Context,
        sampleCount: Int = 200,
        trimStartMs: Long = 0L,
        trimEndMs: Long = Long.MAX_VALUE
    ): AudioWaveformData = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var pfd: ParcelFileDescriptor? = null
        var decoder: MediaCodec? = null
        try {
            val parsedUri = android.net.Uri.parse(uri)
            pfd = context.contentResolver.openFileDescriptor(parsedUri, "r")
                ?: return@withContext emptyWaveform(sampleCount)
            extractor.setDataSource(pfd.fileDescriptor)
            val trackIndex = findAudioTrack(extractor)
            if (trackIndex < 0) return@withContext emptyWaveform(sampleCount)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext emptyWaveform(sampleCount)
            val sampleRate = if (android.os.Build.VERSION.SDK_INT >= 29) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 0
            val channelCount = if (android.os.Build.VERSION.SDK_INT >= 29) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            } else 0
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                format.getLong(MediaFormat.KEY_DURATION)
            } else 0L

            val startUs = (trimStartMs.coerceAtLeast(0L)) * 1000L
            val endUs = if (trimEndMs == Long.MAX_VALUE || trimEndMs <= 0L) {
                if (durationUs > 0L) durationUs else 0L
            } else {
                trimEndMs * 1000L
            }
            if (durationUs <= 0L || sampleRate <= 0 || channelCount <= 0) {
                return@withContext emptyWaveform(sampleCount)
            }
            val clampEnd = endUs.coerceIn(startUs, durationUs)
            if (clampEnd <= startUs) return@withContext emptyWaveform(sampleCount)

            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            decoder = MediaCodec.createDecoderByType(mime)
            decoder.configure(format, null, null, 0)
            decoder.start()

            // Decoded PCM frames (per-channel samples) inside the trim window.
            val totalFrames = ((clampEnd - startUs) * sampleRate) / 1_000_000L
                .coerceAtLeast(1L)
            val sums = DoubleArray(sampleCount)
            val counts = LongArray(sampleCount)
            val info = MediaCodec.BufferInfo()
            var inputEnded = false
            var outputEnded = false
            var fedOnce = false
            var idleStreak = 0
            var safetyIterations = 0

            while (!outputEnded && safetyIterations < 500_000) {
                safetyIterations++
                var progressed = false
                // --- Feed the decoder ---
                if (!inputEnded) {
                    val inIndex = decoder.dequeueInputBuffer(10_000L)
                    if (inIndex >= 0) {
                        val isEos = if (android.os.Build.VERSION.SDK_INT >= 28) {
                            extractor.sampleSize <= 0
                        } else {
                            extractor.sampleTime < 0L
                        }
                        if (isEos) {
                            decoder.queueInputBuffer(
                                inIndex, 0, 0, 0,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputEnded = true
                            fedOnce = true
                        } else {
                            val inBuf = decoder.getInputBuffer(inIndex)
                            if (inBuf != null) {
                                inBuf.clear()
                                val read = extractor.readSampleData(inBuf, 0).coerceAtLeast(0)
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                decoder.queueInputBuffer(inIndex, 0, read, ptsUs, 0)
                                fedOnce = true
                                extractor.advance()
                            }
                        }
                        progressed = true
                    }
                }

                // --- Drain the decoder ---
                val outIndex = decoder.dequeueOutputBuffer(info, 10_000L)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    progressed = true
                    continue
                }
                if (outIndex >= 0) {
                    progressed = true
                    idleStreak = 0
                    val codecConfig = (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0
                    val isEos = (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    if (!codecConfig && info.size > 0 && info.presentationTimeUs < clampEnd) {
                        val outBuf = decoder.getOutputBuffer(outIndex)
                        if (outBuf != null) {
                            accumulatePcm(
                                outBuf, info.offset, info.size, info.presentationTimeUs,
                                startUs, sampleRate, channelCount,
                                totalFrames, sums, counts
                            )
                        }
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (isEos) outputEnded = true
                } else {
                    // Nothing available this round. If we're still feeding
                    // input there may be more frames coming; once input is
                    // exhausted the decoder drains itself. Break out if the
                    // pipeline sits idle for a while (no EOS seen — avoid
                    // spinning forever on malformed input).
                    if (progressed) idleStreak = 0 else idleStreak++
                    if (idleStreak > 400) break
                }
            }
            decoder.stop()
            decoder.release()
            decoder = null

            // Average each bucket (mean amplitude) then normalise to the peak.
            val samples = FloatArray(sampleCount)
            var peak = 0f
            for (i in 0 until sampleCount) {
                if (counts[i] > 0L) {
                    samples[i] = (sums[i] / counts[i]).toFloat()
                    if (samples[i] > peak) peak = samples[i]
                }
            }
            if (peak > 0f) {
                for (i in samples.indices) samples[i] = (samples[i] / peak).coerceIn(0f, 1f)
            }
            AudioWaveformData(samples, clampEnd / 1000L - startUs / 1000L, peak)
        } catch (e: Exception) {
            // Decoding failed (exotic codec / corrupt file) — return a
            // flat line rather than noise-shaped garbage.
            emptyWaveform(sampleCount)
        } finally {
            try { extractor.release() } catch (_: Exception) { }
            try { decoder?.release() } catch (_: Exception) { }
            try { pfd?.close() } catch (_: Exception) { }
        }
    }

    /**
     * Fold a decoded PCM buffer into the amplitude buckets.
     * A buffer can start before [startUs]; its leading frames are clipped so
     * an overlapping buffer still contributes only samples inside the trim window.
     * [totalFrames] is the number of per-channel sample frames in that window,
     * so bucket = frameIndex * bucket count / totalFrames.
     * Every 16-bit sample contributes its absolute amplitude (stereo
     * interleaves both channels — fine for an envelope display).
     */
    internal fun accumulatePcm(
        buffer: java.nio.ByteBuffer,
        offset: Int,
        size: Int,
        presentationTimeUs: Long,
        startUs: Long,
        sampleRate: Int,
        channelCount: Int,
        totalFrames: Long,
        sums: DoubleArray,
        counts: LongArray
    ) {
        val bucketCount = sums.size
        if (bucketCount == 0 || counts.size != bucketCount || sampleRate <= 0 ||
            channelCount <= 0 || channelCount > Int.MAX_VALUE / 2 || totalFrames <= 0L ||
            offset < 0 || size <= 0 || offset > buffer.limit() - size
        ) return
        val bytesPerFrame = channelCount * 2
        val decodedFrameCount = size / bytesPerFrame
        if (decodedFrameCount <= 0) return

        val framesToSkip = if (presentationTimeUs < startUs) {
            val deltaUs = try {
                Math.subtractExact(startUs, presentationTimeUs)
            } catch (_: ArithmeticException) {
                Long.MAX_VALUE
            }
            framesForDuration(deltaUs, sampleRate, roundUp = true)
        } else 0L
        if (framesToSkip >= decodedFrameCount.toLong()) return

        val frameBase = if (presentationTimeUs < startUs) {
            0L
        } else {
            framesForDuration(presentationTimeUs - startUs, sampleRate, roundUp = false)
        }
        if (frameBase >= totalFrames) return

        val limit = offset + size
        var s = offset + framesToSkip.toInt() * bytesPerFrame
        var shortIndex = 0
        while (s + 1 < limit) {
            val low = (buffer.get(s).toInt() and 0xFF)
            val high = (buffer.get(s + 1).toInt() shl 8)
            val amp = kotlin.math.abs((low or high).toShort().toFloat()) / 32768f
            val frame = frameBase + shortIndex / channelCount
            if (frame < totalFrames) {
                val bucket = ((frame * bucketCount) / totalFrames).toInt()
                if (bucket in 0 until bucketCount) {
                    sums[bucket] += amp
                    counts[bucket]++
                }
            }
            shortIndex++
            s += 2
        }
    }

    private fun framesForDuration(durationUs: Long, sampleRate: Int, roundUp: Boolean): Long {
        if (durationUs <= 0L || sampleRate <= 0) return 0L
        val wholeSeconds = durationUs / 1_000_000L
        val remainderUs = durationUs % 1_000_000L
        val wholeFrames = try {
            Math.multiplyExact(wholeSeconds, sampleRate.toLong())
        } catch (_: ArithmeticException) {
            return Long.MAX_VALUE
        }
        val fractionalProduct = remainderUs * sampleRate.toLong()
        val fractionalFrames = if (roundUp) {
            (fractionalProduct + 999_999L) / 1_000_000L
        } else {
            fractionalProduct / 1_000_000L
        }
        return if (wholeFrames > Long.MAX_VALUE - fractionalFrames) {
            Long.MAX_VALUE
        } else {
            wholeFrames + fractionalFrames
        }
    }

    suspend fun getMediaDuration(uri: String, context: Context): Long =
        withContext(Dispatchers.IO) {
            return@withContext try {
                val retriever = MediaMetadataRetriever()
                retriever.setDataSource(context, android.net.Uri.parse(uri))
                val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                val duration = durationStr?.toLongOrNull() ?: 0L
                retriever.release()
                duration
            } catch (e: Exception) {
                0L
            }
        }

    private fun findAudioTrack(extractor: MediaExtractor): Int {
        for (i in 0 until extractor.trackCount) {
            val format = extractor.getTrackFormat(i)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) return i
        }
        return -1
    }

    private fun emptyWaveform(sampleCount: Int): AudioWaveformData =
        AudioWaveformData(FloatArray(sampleCount.coerceAtLeast(1)), 0L, 0f)
}
