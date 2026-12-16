package com.apexstudio.app.data.export

import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.StatFs
import android.system.Os
import androidx.media3.common.MimeTypes
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToLong

internal const val FINALIZATION_PROGRESS_START = 0.90f
internal const val FINALIZATION_PROGRESS_END = 0.98f

internal fun frameRateVerificationProgress(
    encodedTimeMs: Double,
    outputDurationMs: Long,
    startProgress: Float = FINALIZATION_PROGRESS_START
): Float? {
    if (!encodedTimeMs.isFinite() || encodedTimeMs < 0.0 || outputDurationMs <= 0L || !startProgress.isFinite()) {
        return null
    }
    val start = startProgress.coerceIn(0f, FINALIZATION_PROGRESS_END)
    val fraction = (encodedTimeMs / outputDurationMs.toDouble()).coerceIn(0.0, 1.0).toFloat()
    return start + (FINALIZATION_PROGRESS_END - start) * fraction
}

/** Explicit CFR generation after a readable H.264 output misses a cadence contract. */
internal object ExportCfrCadenceNormalizer {
    private const val MIN_FREE_BYTES = 64L * 1024L * 1024L

    /**
     * Ultra Smooth HDR frame blending is capped at 10 minutes: beyond
     * that the normalizer still repairs the cadence to 60 fps, but with
     * plain frame repetition (fps filter) instead of blending, so a very
     * long export does not pay the extra blend pass. Disclosed in the
     * Video quality tab.
     */
    internal const val ULTRA_SMOOTH_BLEND_MAX_DURATION_MS = 10L * 60L * 1_000L

    /**
     * True only when blending can actually add smoothness: Ultra Smooth
     * on, 60 fps target, and the rendered file's distinct frames average
     * below 60 fps (the encoder repeat-fill is disabled for Ultra Smooth
     * — see ExportOutputPolicy — so this average reflects the source
     * cadence, e.g. ~30 for a 30 fps clip). A native-60 render averages
     * ~60 and needs no blending (and no normalization at all).
     */
    internal fun shouldBlendFrames(
        config: ExportEngine.ExportConfig,
        audit: EncodedFrameRateAudit
    ): Boolean {
        if (!config.ultraSmooth) return false
        if (effectiveExportFrameRate(config.fps) != 60) return false
        val averageFps = audit.encodedAverageFps ?: return false
        if (!averageFps.isFinite() || averageFps >= 59.5) return false
        val durationMs = audit.outputDurationMs ?: return false
        return durationMs in 1..ULTRA_SMOOTH_BLEND_MAX_DURATION_MS
    }

    /**
     * Deterministic frame blending (weighted average of neighbouring
     * frames) — explicitly NOT AI/optical-flow motion interpolation.
     */
    internal fun videoFilter(targetFps: Int, blendFrames: Boolean): String =
        if (blendFrames) "minterpolate=fps=$targetFps:mi_mode=blend"
        else "fps=$targetFps"

    /**
     * Prince, 16 Dec: export sat at 90% for minutes ("91% hua lekin
     * bohat late se"). The slow step was a full software re-encode
     * of the whole video to repair 60 fps cadence. That now runs
     * ONLY for the explicit Ultra Smooth blend opt-in; a plain
     * cadence miss keeps the rendered file (fast metadata audit
     * only) and finishes with a plain warning.
     */
    /**
     * The software re-encode pass runs only when it is cheap or
     * explicitly opted into: Ultra Smooth blend, a frame-rate cap
     * below 60 (dropping frames is the requested output), or a short
     * video (<=30s, re-encode finishes in seconds). A long plain
     * 60 FPS export (Prince's 5:36) skips it and finishes fast with
     * a plain warning instead of sitting at 90% for minutes.
     */
    internal fun shouldRunSlowNormalization(
        config: ExportEngine.ExportConfig,
        audit: EncodedFrameRateAudit
    ): Boolean {
        if (shouldBlendFrames(config, audit)) return true
        if (effectiveExportFrameRate(config.fps) < 60) return true
        val durationMs = audit.outputDurationMs ?: return true
        return durationMs <= SHORT_NORMALIZATION_MAX_DURATION_MS
    }

    internal const val SHORT_NORMALIZATION_MAX_DURATION_MS = 30_000L

    /** Hard cap for the opt-in blend pass: never hang at 90%. */
    internal fun normalizationTimeoutMs(outputDurationMs: Long): Long =
        (outputDurationMs / 2L).coerceIn(60_000L, 300_000L)

    internal fun shouldNormalize(
        config: ExportEngine.ExportConfig,
        audit: EncodedFrameRateAudit,
        verifiedFasterCfrSource: Boolean = false
    ): Boolean {
        val targetFps = effectiveExportFrameRate(config.fps)
        if (config.videoMimeType != MimeTypes.VIDEO_H264) return false
        if (com.apexstudio.app.domain.model.ExportResolution.canonical(config.resolution) == "8K") return false
        if (!hasSafeVideoForNormalization(audit)) return false

        return when {
            targetFps == 60 -> {
                val rendererCountMismatch = audit.transformerFrameCountDelta?.let { delta ->
                    abs(delta) > maxOf(2L, (audit.sampleCount * 0.02).roundToLong())
                } == true
                !rendererCountMismatch && audit.strict60FpsCadenceError != null
            }
            targetFps in 24..59 -> verifiedFasterCfrSource && targetCadenceError(audit, targetFps) != null
            else -> false
        }
    }

    private fun hasSafeVideoForNormalization(audit: EncodedFrameRateAudit): Boolean =
        audit.sampleCount > 1 &&
            audit.outputDurationMs != null &&
            audit.expectedCfrSampleCount != null &&
            audit.videoMimeType == MimeTypes.VIDEO_H264 &&
            audit.videoWidth?.let { it >= 2 } == true &&
            audit.videoHeight?.let { it >= 2 } == true &&
            audit.duplicateTimestampCount == 0 &&
            audit.negativeTimestampCount == 0

    /** Null means the final encoded samples meet the requested cadence tolerance. */
    internal fun targetCadenceError(audit: EncodedFrameRateAudit, targetFps: Int): String? {
        val average = audit.encodedAverageFps
            ?: return "The final video could not be verified at $targetFps fps because its duration is unavailable."
        val expected = audit.expectedCfrSampleCount
            ?: return "The final video could not be verified at $targetFps fps because its sample count is unavailable."
        val targetIntervalUs = 1_000_000.0 / targetFps
        val minimumSamples = (expected - 1L).coerceAtLeast(1L)
        val maximumSamples = expected + 1L
        val minimumGapUs = (targetIntervalUs * 0.75).toLong()
        val maximumGapUs = ceil(targetIntervalUs * 1.5).toLong()
        val cadenceIsVerified = audit.sampleCount.toLong() in minimumSamples..maximumSamples &&
            average in (targetFps - 1.5)..(targetFps + 1.5) &&
            audit.sampleCount > 1 &&
            audit.minPositiveTimestampGapUs >= minimumGapUs &&
            audit.maxTimestampGapUs <= maximumGapUs
        if (cadenceIsVerified) return null
        val measured = "%.2f".format(java.util.Locale.ROOT, average)
        return "The final video did not meet the requested $targetFps fps cadence " +
            "(measured ${measured} fps; samples ${audit.sampleCount}/$expected; " +
            "PTS gaps ${audit.minPositiveTimestampGapUs}–${audit.maxTimestampGapUs} µs)."
    }

    /** Pure argument-array planner; paths stay individual arguments and never pass through a shell. */
    internal fun buildArguments(
        inputPath: String,
        outputPath: String,
        targetBitrate: Int,
        targetFps: Int = 60,
        blendFrames: Boolean = false
    ): Array<String> {
        require(inputPath.isNotBlank() && outputPath.isNotBlank()) { "CFR input and output paths are required." }
        require(targetBitrate in 1_000_000..100_000_000) { "CFR target bitrate is outside the supported export range." }
        require(targetFps in 24..120) { "CFR target frame rate is outside the supported export range." }
        return arrayOf(
            "-hide_banner", "-y",
            "-i", inputPath,
            "-map", "0:v:0",
            "-map", "0:a?",
            "-vf", videoFilter(targetFps, blendFrames),
            "-fps_mode", "cfr",
            "-c:v", "libopenh264",
            "-b:v", targetBitrate.toString(),
            "-pix_fmt", "yuv420p",
            "-c:a", "copy",
            "-map_metadata", "0",
            "-metadata:s:v:0", "rotate=0",
            "-movflags", "+faststart",
            "-max_muxing_queue_size", "1024",
            outputPath
        )
    }

    /** Encodes to a temporary sibling file; callers audit it before atomically replacing the source. */
    internal suspend fun transcode(
        inputFile: File,
        targetBitrate: Int,
        outputDurationMs: Long,
        targetFps: Int = 60,
        blendFrames: Boolean = false,
        finalizationProgressStart: Float = FINALIZATION_PROGRESS_START,
        onProgress: (Float) -> Unit = {}
    ): File =
        withContext(Dispatchers.IO) {
            require(inputFile.isFile && inputFile.length() > 0L) {
                "The rendered video is missing before $targetFps fps normalization."
            }
            require(outputDurationMs > 0L) { "The rendered video duration is unavailable before $targetFps fps normalization." }
            val parent = inputFile.parentFile
                ?: throw IllegalStateException("The rendered video has no parent directory.")
            val neededBytes = maxOf(MIN_FREE_BYTES, inputFile.length().coerceAtLeast(1L) * 2L)
            val availableBytes = StatFs(parent.absolutePath).availableBytes
            require(availableBytes >= neededBytes) {
                "Not enough free storage to create and verify a $targetFps fps copy " +
                    "(need about ${neededBytes / (1024L * 1024L)} MiB)."
            }
            currentCoroutineContext().ensureActive()
            val temporary = File.createTempFile("apex_cfr${targetFps}_", ".mp4", parent)
            try {
                val command = buildArguments(
                    inputFile.absolutePath,
                    temporary.absolutePath,
                    targetBitrate,
                    targetFps,
                    blendFrames
                )
                val session = executeCancellable(command) { encodedTimeMs ->
                    frameRateVerificationProgress(
                        encodedTimeMs,
                        outputDurationMs,
                        finalizationProgressStart
                    )?.let(onProgress)
                }
                check(ReturnCode.isSuccess(session.returnCode)) {
                    "The available OpenH264 encoder could not create the $targetFps fps copy " +
                        "(FFmpeg code ${session.returnCode?.value ?: "unknown"})."
                }
                check(temporary.isFile && temporary.length() > 0L) {
                    "The $targetFps fps conversion finished without producing a video file."
                }
                currentCoroutineContext().ensureActive()
                temporary
            } catch (cancelled: CancellationException) {
                temporary.delete()
                throw cancelled
            } catch (failure: Throwable) {
                temporary.delete()
                throw failure
            }
        }

    /** POSIX rename within the same directory publishes only after the candidate passes audit. */
    internal fun replaceAtomically(candidate: File, destination: File, targetFps: Int = 60) {
        require(candidate.isFile && candidate.length() > 0L) {
            "The verified $targetFps fps candidate is missing."
        }
        require(candidate.parentFile?.canonicalPath == destination.parentFile?.canonicalPath) {
            "The $targetFps fps candidate must be in the export's directory for an atomic replacement."
        }
        Os.rename(candidate.absolutePath, destination.absolutePath)
    }

    /** Reject a CFR candidate if remuxing loses, changes, or shifts any existing audio stream. */
    internal fun verifyAudioPreserved(
        sourceFile: File,
        candidateFile: File,
        sourceVideoDurationMs: Long,
        candidateVideoDurationMs: Long,
        targetFps: Int = 60
    ): Int {
        val sourceTracks = audioTracks(sourceFile)
        val candidateTracks = audioTracks(candidateFile)
        check(sourceTracks.size == candidateTracks.size) {
            "The $targetFps fps conversion changed the number of audio tracks " +
                "(${sourceTracks.size} to ${candidateTracks.size})."
        }
        if (sourceTracks.isEmpty()) return 0
        check(sourceVideoDurationMs > 0L && candidateVideoDurationMs > 0L) {
            "Audio synchronization could not be verified because a video duration is unavailable."
        }
        sourceTracks.zip(candidateTracks).forEachIndexed { index, (source, candidate) ->
            check(source.mimeType.equals(candidate.mimeType, ignoreCase = true)) {
                "The $targetFps fps conversion changed audio track ${index + 1}'s codec."
            }
            check(source.sampleRate == null || source.sampleRate == candidate.sampleRate) {
                "The $targetFps fps conversion changed audio track ${index + 1}'s sample rate."
            }
            check(source.channelCount == null || source.channelCount == candidate.channelCount) {
                "The $targetFps fps conversion changed audio track ${index + 1}'s channel count."
            }
            val candidateDurationUs = candidate.durationUs
                ?: throw IllegalStateException("The $targetFps fps conversion's audio duration could not be verified.")
            verifyAudioTrackTiming(
                sourceDurationUs = source.durationUs,
                candidateDurationUs = candidateDurationUs,
                sourceVideoDurationMs = sourceVideoDurationMs,
                candidateVideoDurationMs = candidateVideoDurationMs,
                trackNumber = index + 1,
                targetFps = targetFps
            )
        }
        return sourceTracks.size
    }

    /** Re-check audio-track presence after the audited candidate is atomically published. */
    internal fun verifyAudioTrackCount(file: File, expectedTrackCount: Int, targetFps: Int = 60) {
        require(expectedTrackCount >= 0) { "The expected audio-track count cannot be negative." }
        val publishedTrackCount = audioTracks(file).size
        check(publishedTrackCount == expectedTrackCount) {
            "The published $targetFps fps video changed the number of audio tracks " +
                "($expectedTrackCount to $publishedTrackCount)."
        }
    }

    /** A candidate is not publishable unless both source and candidate durations prove audio sync. */
    internal fun verifyAudioTrackTiming(
        sourceDurationUs: Long?,
        candidateDurationUs: Long?,
        sourceVideoDurationMs: Long,
        candidateVideoDurationMs: Long,
        trackNumber: Int = 1,
        targetFps: Int = 60
    ) {
        val verifiedSourceDurationUs = sourceDurationUs
            ?: throw IllegalStateException("The source audio duration could not be verified before $targetFps fps conversion.")
        val verifiedCandidateDurationUs = candidateDurationUs
            ?: throw IllegalStateException("The $targetFps fps conversion's audio duration could not be verified.")
        check(verifiedSourceDurationUs > 0L && verifiedCandidateDurationUs > 0L) {
            "Audio track $trackNumber has no positive, verifiable duration."
        }
        val sourceDriftUs = verifiedSourceDurationUs - sourceVideoDurationMs * 1_000L
        val candidateDriftUs = verifiedCandidateDurationUs - candidateVideoDurationMs * 1_000L
        check(abs(verifiedCandidateDurationUs - verifiedSourceDurationUs) <= AV_SYNC_TOLERANCE_US &&
            abs(candidateDriftUs - sourceDriftUs) <= AV_SYNC_TOLERANCE_US
        ) {
            "The $targetFps fps conversion changed audio track $trackNumber's duration or A/V synchronization."
        }
    }

    private fun audioTracks(file: File): List<AudioTrackSignature> {
        require(file.isFile && file.length() > 0L) { "Cannot inspect audio in a missing or empty export." }
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            return (0 until extractor.trackCount).mapNotNull { index ->
                val format = extractor.getTrackFormat(index)
                val mimeType = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (!mimeType.startsWith("audio/")) return@mapNotNull null
                AudioTrackSignature(
                    mimeType = mimeType,
                    sampleRate = format.intOrNull(MediaFormat.KEY_SAMPLE_RATE),
                    channelCount = format.intOrNull(MediaFormat.KEY_CHANNEL_COUNT),
                    durationUs = format.longOrNull(MediaFormat.KEY_DURATION)
                )
            }
        } finally {
            extractor.release()
        }
    }

    private fun MediaFormat.intOrNull(key: String): Int? =
        if (containsKey(key)) runCatching { getInteger(key) }.getOrNull() else null

    private fun MediaFormat.longOrNull(key: String): Long? =
        if (containsKey(key)) runCatching { getLong(key) }.getOrNull() else null

    private suspend fun executeCancellable(command: Array<String>, onEncodedTime: (Double) -> Unit): FFmpegSession =
        suspendCancellableCoroutine { continuation ->
            if (!continuation.isActive) return@suspendCancellableCoroutine
            val sessionRef = AtomicReference<FFmpegSession?>()
            continuation.invokeOnCancellation {
                sessionRef.get()?.let { FFmpegKit.cancel(it.sessionId) }
            }
            val session = FFmpegKit.executeWithArgumentsAsync(
                command,
                { completed ->
                    if (completed != null && continuation.isActive) continuation.resume(completed)
                    else if (completed == null && continuation.isActive) {
                        continuation.resumeWith(Result.failure(IllegalStateException("FFmpegKit returned no session result.")))
                    }
                },
                null,
                { statistics -> onEncodedTime(statistics.time) }
            )
            sessionRef.set(session)
            if (!continuation.isActive) FFmpegKit.cancel(session.sessionId)
        }

    private data class AudioTrackSignature(
        val mimeType: String,
        val sampleRate: Int?,
        val channelCount: Int?,
        val durationUs: Long?
    )

    private const val AV_SYNC_TOLERANCE_US = 150_000L
}
