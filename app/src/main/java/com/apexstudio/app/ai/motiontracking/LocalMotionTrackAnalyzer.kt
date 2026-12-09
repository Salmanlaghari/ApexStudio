package com.apexstudio.app.ai.motiontracking

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.apexstudio.app.ai.AiCancellationToken
import com.apexstudio.app.ai.LocalMediaSourcePolicy
import com.apexstudio.app.ai.OfflineVideoFrameDecoder
import com.apexstudio.app.ai.autoreframe.FaceTrackSampling
import com.apexstudio.app.ai.safety.GlobalModerationEnforcement
import com.apexstudio.app.ai.safety.ProtectedAiAction
import com.apexstudio.app.data.export.ProjectCompositionTimeline
import com.apexstudio.app.domain.model.timeline.XY
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

/** Seed selection from a tap point: pure so the fallback order is unit-testable. */
object MotionSeedSelector {
    sealed interface Seed {
        data class Detected(val box: TrackBoxF, val kind: TrackSeedKind) : Seed
        data object TemplateOnly : Seed
    }

    /**
     * Smallest object box containing the tap wins; otherwise the nearest object box within
     * 15% of frame diagonal; otherwise a face box containing the tap, expanded downward to
     * cover head + shoulders; otherwise the caller falls back to a template-only seed.
     */
    fun select(tap: XY, objectBoxes: List<TrackBoxF>, faceBoxes: List<TrackBoxF>): Seed {
        val containing = objectBoxes
            .filter { it.contains(tap.x, tap.y) }
            .minByOrNull { it.area }
        if (containing != null) return Seed.Detected(containing, TrackSeedKind.MLKIT_BOX)

        val tapBox = TrackBoxF(tap.x, tap.y, 0.01f, 0.01f)
        val nearest = objectBoxes.minByOrNull { it.centreDistanceTo(tapBox) }
        if (nearest != null && nearest.centreDistanceTo(tapBox) <= 0.15f) {
            return Seed.Detected(nearest, TrackSeedKind.MLKIT_BOX)
        }

        val face = faceBoxes
            .filter { it.contains(tap.x, tap.y) }
            .maxByOrNull { it.area }
        if (face != null) {
            val expandedHeight = face.h * 1.6f
            val top = face.top
            val expanded = TrackBoxF.fromEdges(
                left = (face.cx - face.w * 0.6f).coerceIn(0f, 1f),
                top = top.coerceIn(0f, 1f),
                right = (face.cx + face.w * 0.6f).coerceIn(0f, 1f),
                bottom = (top + expandedHeight).coerceIn(0f, 1f),
            )
            return Seed.Detected(expanded, TrackSeedKind.FACE_BOX)
        }
        return Seed.TemplateOnly
    }

    /** Synthetic seed box for the template-only path: ~22% of frame width, pixel-square. */
    fun templateSeedBox(tap: XY, frameAspect: Float): TrackBoxF {
        val w = 0.22f
        val h = (w * frameAspect).coerceIn(0.05f, 0.9f)
        return TrackBoxF(
            cx = tap.x.coerceIn(w / 2f, 1f - w / 2f),
            cy = tap.y.coerceIn(h / 2f, 1f - h / 2f),
            w = w,
            h = h,
        )
    }
}

/**
 * On-device motion tracking for one clip. Samples frames at a bounded cadence/resolution,
 * seeds from the user's tap (ML Kit object box, face box, or a template patch), then follows
 * the region with ML Kit object detection + association, falling back to template matching
 * (NCC) whenever detection misses. Everything is local: no downloads, no cloud, no generative
 * AI. Mirrors [com.apexstudio.app.ai.autoreframe.LocalFaceTrackAnalyzer]'s structure —
 * moderation scope, local-source policy, cancellable decode loop, per-sample progress.
 *
 * Times: [rangeStartOutputMs]/[rangeEndOutputMs] are clip-output-local (ms since the clip's
 * composition start); decode times come from the composition entry's own source mapping, so
 * trims and speed (including variable speed curves) are honoured exactly as the timeline
 * itself maps them.
 */
class LocalMotionTrackAnalyzer(
    private val config: MotionTrackConfig = MotionTrackConfig(),
    private val detectorFactory: () -> MotionDetector = { MlKitMotionDetector() },
) {
    internal suspend fun analyze(
        context: Context,
        entry: ProjectCompositionTimeline.Entry,
        rangeStartOutputMs: Long,
        rangeEndOutputMs: Long,
        seedPoint: XY,
        cancellation: AiCancellationToken = AiCancellationToken(),
        onProgress: (Float) -> Unit = {},
    ): MotionTrackResult = withContext(Dispatchers.IO) {
        val clip = entry.clip
        GlobalModerationEnforcement.requireApproved(ProtectedAiAction.MOTION_TRACKING, clip.uri)
        require(rangeStartOutputMs >= 0L && rangeEndOutputMs > rangeStartOutputMs) {
            "Invalid tracking range."
        }
        val parsedUri = Uri.parse(clip.uri)
        require(LocalMediaSourcePolicy.accepts(parsedUri.scheme, parsedUri.authority)) {
            "Motion tracking accepts local file paths and content providers, not network URLs."
        }
        val localUri = if (parsedUri.scheme == null) Uri.fromFile(File(clip.uri)) else parsedUri
        val rangeMs = rangeEndOutputMs - rangeStartOutputMs
        val timestamps = FaceTrackSampling.timestamps(
            rangeStartOutputMs,
            rangeEndOutputMs,
            config.resolveInterval(rangeMs),
            config.maxSamples,
        )

        val retriever = MediaMetadataRetriever()
        val samples = ArrayList<TrackSample>(timestamps.size)
        var seedKind: TrackSeedKind? = null
        var endReason = TrackEndReason.COMPLETED
        var lostAt: Long? = null
        var usedTemplate = false
        try {
            retriever.setDataSource(context.applicationContext, localUri)
            detectorFactory().use { detector ->
                var template: TemplateTracker? = null
                var lastMeasured: TrackBoxF? = null
                var lastMeasuredIndex = -1
                var velocity: Pair<Float, Float> = 0f to 0f
                var consecutiveMisses = 0

                suspend fun decodeAt(outputMs: Long): Bitmap? {
                    val sourceMs = entry.sourceTimeAtOutputOffset(outputMs)
                    val decoded = OfflineVideoFrameDecoder.decode(
                        retriever,
                        sourceMs * 1_000L,
                        config.maxDimension,
                    )
                    return decoded?.bitmap
                }

                fun luminanceOf(bitmap: Bitmap): FloatArray {
                    val pixels = IntArray(bitmap.width * bitmap.height)
                    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
                    return TemplateTracker.luminanceOf(pixels)
                }

                for ((index, timestampMs) in timestamps.withIndex()) {
                    cancellation.throwIfCancelled()
                    currentCoroutineContext().ensureActive()
                    val bitmap = decodeAt(timestampMs)
                    if (bitmap == null) {
                        samples += TrackSample(timestampMs, null, SampleSource.MISS)
                        consecutiveMisses++
                    } else {
                        try {
                            if (index == 0 || lastMeasured == null && seedKind == null) {
                                // Seed frame: find what the user tapped.
                                val objects = runCatching { detector.detectObjects(bitmap) }
                                    .getOrDefault(emptyList())
                                // Faces are always detected on the seed frame: the face fallback
                                // must also apply when object boxes exist but none match the tap
                                // (Kilo WARNING on PR #366).
                                val faces = runCatching { detector.detectFaces(bitmap) }
                                    .getOrDefault(emptyList())
                                when (val seed = MotionSeedSelector.select(seedPoint, objects, faces)) {
                                    is MotionSeedSelector.Seed.Detected -> {
                                        seedKind = seed.kind
                                        lastMeasured = seed.box
                                        template = TemplateTracker.extractTemplate(
                                            luminanceOf(bitmap), bitmap.width, bitmap.height, seed.box,
                                        )
                                        samples += TrackSample(timestampMs, seed.box, SampleSource.MLKIT)
                                    }
                                    MotionSeedSelector.Seed.TemplateOnly -> {
                                        seedKind = TrackSeedKind.TEMPLATE_ONLY
                                        val aspect =
                                            if (bitmap.height > 0) bitmap.width.toFloat() / bitmap.height else 1f
                                        val box = MotionSeedSelector.templateSeedBox(seedPoint, aspect)
                                        val candidate = TemplateTracker.extractTemplate(
                                            luminanceOf(bitmap), bitmap.width, bitmap.height, box,
                                        )
                                        if (candidate.templateStdDev < FLAT_PATCH_STDDEV) {
                                            return@withContext MotionTrackResult(
                                                samples = emptyList(),
                                                endReason = TrackEndReason.SEED_FAILED,
                                                lostAtOutputMs = null,
                                                seedKind = seedKind,
                                                usedTemplate = false,
                                            )
                                        }
                                        template = candidate
                                        lastMeasured = box
                                        usedTemplate = true
                                        samples += TrackSample(timestampMs, box, SampleSource.TEMPLATE)
                                    }
                                }
                                lastMeasuredIndex = index
                                consecutiveMisses = 0
                            } else {
                                val previous = lastMeasured!!
                                val gap = index - lastMeasuredIndex
                                val predicted = MotionTrackAssociation.predictBox(previous, velocity, gap)
                                val detections = runCatching { detector.detectObjects(bitmap) }
                                    .getOrDefault(emptyList())
                                val associated = MotionTrackAssociation.associate(
                                    predicted,
                                    detections,
                                    loosened = gap > 1,
                                )
                                if (associated != null) {
                                    velocity = MotionTrackAssociation.velocityPerSample(previous, associated, gap)
                                    lastMeasured = associated
                                    lastMeasuredIndex = index
                                    consecutiveMisses = 0
                                    template = TemplateTracker.extractTemplate(
                                        luminanceOf(bitmap), bitmap.width, bitmap.height, associated,
                                    )
                                    samples += TrackSample(timestampMs, associated, SampleSource.MLKIT)
                                } else {
                                    val tracker = template
                                    val found = if (tracker != null) {
                                        val luminance = luminanceOf(bitmap)
                                        val radiusBase = maxOf(
                                            12,
                                            (0.5f * tracker.templateWidth).toInt(),
                                            (0.5f * tracker.templateHeight).toInt(),
                                        )
                                        val widen = 1f + 0.75f * consecutiveMisses
                                        val radius = (radiusBase * widen).toInt()
                                            .coerceAtMost(maxOf(bitmap.width, bitmap.height))
                                        tracker.search(
                                            frame = luminance,
                                            frameWidth = bitmap.width,
                                            frameHeight = bitmap.height,
                                            predictedCx = predicted.cx * bitmap.width,
                                            predictedCy = predicted.cy * bitmap.height,
                                            radiusPx = radius,
                                            threshold = config.templateNccThreshold,
                                        )
                                    } else {
                                        null
                                    }
                                    if (found != null) {
                                        val (centrePx, _) = found
                                        val box = TrackBoxF(
                                            cx = centrePx.first / bitmap.width,
                                            cy = centrePx.second / bitmap.height,
                                            w = previous.w,
                                            h = previous.h,
                                        )
                                        velocity = MotionTrackAssociation.velocityPerSample(previous, box, gap)
                                        lastMeasured = box
                                        lastMeasuredIndex = index
                                        consecutiveMisses = 0
                                        usedTemplate = true
                                        samples += TrackSample(timestampMs, box, SampleSource.TEMPLATE)
                                    } else {
                                        consecutiveMisses++
                                        samples += TrackSample(timestampMs, null, SampleSource.MISS)
                                    }
                                }
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                    val lastMeasuredTime = samples.lastOrNull { it.box != null }?.outputTimeMs
                    if (lastMeasuredTime != null && timestampMs - lastMeasuredTime > config.lostGapMs &&
                        samples.any { it.box != null }
                    ) {
                        endReason = TrackEndReason.OBJECT_LOST
                        lostAt = timestampMs
                        onProgress((index + 1f) / timestamps.size)
                        break
                    }
                    onProgress((index + 1f) / timestamps.size)
                }
            }
        } finally {
            runCatching { retriever.release() }
        }
        MotionTrackResult(
            samples = samples,
            endReason = endReason,
            lostAtOutputMs = lostAt,
            seedKind = seedKind,
            usedTemplate = usedTemplate,
        )
    }

    private companion object {
        /** Below this luminance spread a tapped patch is effectively flat and untrackable. */
        const val FLAT_PATCH_STDDEV = 0.01f
    }
}
