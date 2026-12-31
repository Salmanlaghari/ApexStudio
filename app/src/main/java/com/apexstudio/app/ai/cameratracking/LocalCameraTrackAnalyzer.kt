package com.apexstudio.app.ai.cameratracking

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.apexstudio.app.ai.AiCancellationToken
import com.apexstudio.app.ai.LocalMediaSourcePolicy
import com.apexstudio.app.ai.OfflineVideoFrameDecoder
import com.apexstudio.app.ai.autoreframe.FaceTrackSampling
import com.apexstudio.app.ai.mediapipe.BundledMediaPipeModels
import com.apexstudio.app.ai.mediapipe.MediaPipeLandmarkers
import com.apexstudio.app.ai.motiontracking.TemplateTracker
import com.apexstudio.app.ai.motiontracking.TrackBoxF
import com.apexstudio.app.ai.safety.GlobalModerationEnforcement
import com.apexstudio.app.ai.safety.ProtectedAiAction
import com.apexstudio.app.data.export.ProjectCompositionTimeline
import com.apexstudio.app.domain.model.BodyLandmark
import com.apexstudio.app.domain.model.CameraSubjectCandidate
import com.apexstudio.app.domain.model.CameraTrackKeyframe
import com.apexstudio.app.domain.model.CameraTrackingMath
import com.apexstudio.app.domain.model.SubjectBox
import com.apexstudio.app.domain.model.TrackingSubjectSource
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class CameraTrackAnalysisStatus {
    SUCCESS,
    NO_SUBJECT_FOUND,
    CANCELLED,
    FAILED,
}

data class CameraTrackAnalysisResult(
    val status: CameraTrackAnalysisStatus,
    val keyframes: List<CameraTrackKeyframe> = emptyList(),
    val candidatesAtSeed: List<CameraSubjectCandidate> = emptyList(),
    val selectedSubjectId: Int = 0,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    val usedPoseFallback: Boolean = false,
    val usedTemplateFallback: Boolean = false,
    val primarySource: TrackingSubjectSource = TrackingSubjectSource.FACE,
    val message: String = "",
)

/**
 * On-device multi-signal Camera Tracking engine combining:
 *  1. ML Kit Face Detection (accurate mode, minFaceSize=0.06) for frontal & angled faces.
 *  2. MediaPipe BlazePose (up to 5 people) for side profiles, turned/back-of-head subjects,
 *     occluded faces, and edge-of-frame people.
 *  3. Pure-Kotlin NCC [TemplateTracker] to bridge very fast motion, blur, and brief occlusions.
 *
 * Strictly local — zero cloud calls, zero downloads, zero fake tracking output.
 */
class LocalCameraTrackAnalyzer(
    private val sampleIntervalMs: Long = 120L,
    private val maxSamples: Int = 360,
    private val maxAnalysisDimension: Int = 384,
    private val maxLostGapSamples: Int = 8,
) {
    /** Fast single-frame multi-person detection for subject selection at the playhead. */
    internal suspend fun detectSubjectsAtPlayhead(
        context: Context,
        entry: ProjectCompositionTimeline.Entry,
        clipLocalMs: Long,
    ): List<CameraSubjectCandidate> = withContext(Dispatchers.IO) {
        val clip = entry.clip
        GlobalModerationEnforcement.requireApproved(ProtectedAiAction.MOTION_TRACKING, clip.uri)
        val localUri = resolveLocalUri(clip.uri)
        val retriever = MediaMetadataRetriever()
        val faceDetector = createFaceDetector()
        val poseDetector = runCatching { BundledMediaPipeModels.openPose(context, maxPoses = 5) }.getOrNull()
        try {
            retriever.setDataSource(context.applicationContext, localUri)
            val sourceMs = entry.sourceTimeAtOutputOffset(clipLocalMs.coerceIn(0L, entry.durationMs))
            val decoded = OfflineVideoFrameDecoder.decode(retriever, sourceMs * 1_000L, maxAnalysisDimension)
                ?: return@withContext emptyList()
            val prepared = prepareForDetection(decoded.bitmap)
            try {
                val (faces, poses) = detectFrame(prepared, faceDetector, poseDetector)
                CameraTrackingMath.buildCandidates(faces, poses, frameTimeMs = clipLocalMs.coerceAtLeast(0L))
            } finally {
                if (prepared !== decoded.bitmap && !prepared.isRecycled) prepared.recycle()
                if (!decoded.bitmap.isRecycled) decoded.bitmap.recycle()
            }
        } finally {
            runCatching { faceDetector.close() }
            runCatching { poseDetector?.close() }
            runCatching { retriever.release() }
        }
    }

    /**
     * Tracks either the explicitly chosen [seedCandidate] (including side-profile or edge-of-frame
     * subjects) or the best prominent subject across the entire clip range.
     */
    internal suspend fun analyzeClip(
        context: Context,
        entry: ProjectCompositionTimeline.Entry,
        seedOutputMs: Long = 0L,
        seedCandidate: CameraSubjectCandidate? = null,
        smoothing: Float = 0.68f,
        cancellation: AiCancellationToken = AiCancellationToken(),
        onProgress: (Float) -> Unit = {},
    ): CameraTrackAnalysisResult = withContext(Dispatchers.IO) {
        val clip = entry.clip
        GlobalModerationEnforcement.requireApproved(ProtectedAiAction.MOTION_TRACKING, clip.uri)
        val durationMs = entry.durationMs.coerceAtLeast(1L)
        val localUri = resolveLocalUri(clip.uri)

        val intervalMs = resolveInterval(durationMs)
        val timestamps = FaceTrackSampling.timestamps(0L, durationMs, intervalMs, maxSamples)
        if (timestamps.isEmpty()) {
            return@withContext CameraTrackAnalysisResult(
                status = CameraTrackAnalysisStatus.FAILED,
                message = "Clip has no decodable frames to track.",
            )
        }

        val retriever = MediaMetadataRetriever()
        val faceDetector = createFaceDetector()
        val poseDetector = runCatching { BundledMediaPipeModels.openPose(context, maxPoses = 5) }.getOrNull()

        try {
            retriever.setDataSource(context.applicationContext, localUri)
            val srcW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val srcH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0

            val rawSamples = ArrayList<CameraTrackKeyframe>(timestamps.size)
            var activeBox: SubjectBox? = seedCandidate?.box?.clamped()
            var activeSubjectId = seedCandidate?.subjectId ?: 1
            var activeSource = seedCandidate?.source ?: TrackingSubjectSource.FACE
            var seedCandidates: List<CameraSubjectCandidate> = seedCandidate?.let(::listOf).orEmpty()
            var velocityX = 0f
            var velocityY = 0f
            var lastMeasuredIndex = -1
            var missedCount = 0
            var usedPose = seedCandidate?.source == TrackingSubjectSource.POSE_PROFILE ||
                seedCandidate?.source == TrackingSubjectSource.POSE_BODY
            var usedTemplate = false
            var template: TemplateTracker? = null
            var seedTemplate: TemplateTracker? = null
            var faceCount = 0
            var poseCount = 0

            // Find the timestamp index closest to the user's seed playhead so one-click locks on
            // the subject the user is looking at right now, then tracks forward & backward.
            val seedIdx = if (seedCandidate != null) {
                timestamps.indices.minByOrNull { kotlin.math.abs(timestamps[it] - seedOutputMs) } ?: 0
            } else {
                0
            }

            suspend fun decodeAndDetect(outputMs: Long): Triple<SubjectBox?, FloatArray?, List<Pair<SubjectBox, TrackingSubjectSource>>>? {
                val sourceMs = entry.sourceTimeAtOutputOffset(outputMs)
                val decoded = OfflineVideoFrameDecoder.decode(retriever, sourceMs * 1_000L, maxAnalysisDimension)
                    ?: return null
                val prepared = prepareForDetection(decoded.bitmap)
                return try {
                    val (faces, poses) = detectFrame(prepared, faceDetector, poseDetector)
                    val combined = ArrayList<Pair<SubjectBox, TrackingSubjectSource>>(faces.size + poses.size)
                    faces.forEach { combined.add(it.clamped() to TrackingSubjectSource.FACE) }
                    poses.forEach { (b, src) ->
                        val clean = b.clamped()
                        val overlaps = faces.any { it.iou(clean) >= 0.28f }
                        if (!overlaps) combined.add(clean to src)
                    }
                    val pixels = IntArray(decoded.bitmap.width * decoded.bitmap.height)
                    decoded.bitmap.getPixels(pixels, 0, decoded.bitmap.width, 0, 0, decoded.bitmap.width, decoded.bitmap.height)
                    val luma = TemplateTracker.luminanceOf(pixels)
                    // Pack frame dims into a helper? Return via outer vars instead for zero extra allocs.
                    lastDecodedWidth = decoded.bitmap.width
                    lastDecodedHeight = decoded.bitmap.height
                    Triple(null, luma, combined)
                } finally {
                    if (prepared !== decoded.bitmap && !prepared.isRecycled) prepared.recycle()
                    if (!decoded.bitmap.isRecycled) decoded.bitmap.recycle()
                }
            }

            var stepCount = 0
            val totalSteps = timestamps.size.toFloat()

            suspend fun processSample(index: Int, forwardPass: Boolean) {
                cancellation.throwIfCancelled()
                currentCoroutineContext().ensureActive()
                val timeMs = timestamps[index]
                val decoded = decodeAndDetect(timeMs)
                stepCount++
                onProgress((stepCount / totalSteps).coerceIn(0f, 1f))

                if (decoded == null) {
                    missedCount++
                    val prev = activeBox
                    if (prev != null && missedCount <= maxLostGapSamples) {
                        val predCx = (prev.centerX + velocityX * 0.5f).coerceIn(0f, 1f)
                        val predCy = (prev.centerY + velocityY * 0.5f).coerceIn(0f, 1f)
                        rawSamples.add(
                            CameraTrackKeyframe(
                                clipLocalMs = timeMs,
                                centerX = predCx,
                                centerY = predCy,
                                width = prev.width,
                                height = prev.height,
                                confidence = (0.45f - missedCount * 0.05f).coerceAtLeast(0.05f),
                                source = TrackingSubjectSource.INTERPOLATED,
                                subjectId = activeSubjectId,
                            )
                        )
                    }
                    return
                }

                val luma = decoded.second!!
                val fw = lastDecodedWidth
                val fh = lastDecodedHeight
                val combined = decoded.third

                if (activeBox == null) {
                    // Auto-seed on the first frame where ANY real person (face OR side-profile/body) is visible.
                    val facesOnly = combined.filter { it.second == TrackingSubjectSource.FACE }.map { it.first }
                    val posesOnly = combined.filter { it.second != TrackingSubjectSource.FACE }
                    val candidates = CameraTrackingMath.buildCandidates(facesOnly, posesOnly, timeMs)
                    val chosen = CameraTrackingMath.pickDefaultCandidate(candidates) ?: return
                    seedCandidates = candidates
                    activeBox = chosen.box.clamped()
                    activeSubjectId = chosen.subjectId
                    activeSource = chosen.source
                    lastMeasuredIndex = index
                    missedCount = 0
                    velocityX = 0f
                    velocityY = 0f
                    if (chosen.source != TrackingSubjectSource.FACE) {
                        usedPose = true
                        poseCount++
                    } else {
                        faceCount++
                    }
                    template = extractSafeTemplate(luma, fw, fh, activeBox!!)
                    rawSamples.add(
                        CameraTrackKeyframe(
                            clipLocalMs = timeMs,
                            centerX = activeBox!!.centerX,
                            centerY = activeBox!!.centerY,
                            width = activeBox!!.width,
                            height = activeBox!!.height,
                            confidence = chosen.confidence,
                            source = chosen.source,
                            subjectId = activeSubjectId,
                        )
                    )
                    return
                }

                // Track existing subject using detection association (face + side-profile/body).
                val previous = activeBox!!
                val gap = kotlin.math.abs(index - lastMeasuredIndex).coerceAtLeast(1)
                val match = CameraTrackingMath.associateNextSubject(
                    previous = previous,
                    velocityX = if (forwardPass) velocityX else -velocityX,
                    velocityY = if (forwardPass) velocityY else -velocityY,
                    missedFrames = missedCount,
                    candidates = combined,
                )

                if (match != null) {
                    val (box, source) = match
                    val rawVx = (box.centerX - previous.centerX) / gap.toFloat()
                    val rawVy = (box.centerY - previous.centerY) / gap.toFloat()
                    val signedVx = if (forwardPass) rawVx else -rawVx
                    val signedVy = if (forwardPass) rawVy else -rawVy
                    velocityX = (velocityX * 0.5f + signedVx * 0.5f).coerceIn(-0.18f, 0.18f)
                    velocityY = (velocityY * 0.5f + signedVy * 0.5f).coerceIn(-0.18f, 0.18f)
                    activeBox = box
                    activeSource = source
                    lastMeasuredIndex = index
                    missedCount = 0
                    if (source == TrackingSubjectSource.FACE) faceCount++ else {
                        usedPose = true
                        poseCount++
                    }
                    // Refresh template whenever a high-confidence detection confirms the same subject.
                    template = extractSafeTemplate(luma, fw, fh, box) ?: template
                    if (index == seedIdx && seedTemplate == null) seedTemplate = template
                    rawSamples.add(
                        CameraTrackKeyframe(
                            clipLocalMs = timeMs,
                            centerX = box.centerX,
                            centerY = box.centerY,
                            width = box.width,
                            height = box.height,
                            confidence = if (source == TrackingSubjectSource.FACE) 0.96f else 0.84f,
                            source = source,
                            subjectId = activeSubjectId,
                        )
                    )
                } else {
                    // Fallback: NCC template tracker handles very fast motion, blur, or turned heads.
                    val t = template
                    val radiusPx = (kotlin.math.max(fw, fh) * (0.14f + missedCount * 0.03f).coerceAtMost(0.26f)).toInt()
                    val predCxPx = (previous.centerX + (if (forwardPass) velocityX else -velocityX)) * fw
                    val predCyPx = (previous.centerY + (if (forwardPass) velocityY else -velocityY)) * fh
                    val found = t?.search(luma, fw, fh, predCxPx, predCyPx, radiusPx, threshold = 0.58f)
                    if (found != null) {
                        val (centre, ncc) = found
                        val nCx = (centre.first / fw).coerceIn(0f, 1f)
                        val nCy = (centre.second / fh).coerceIn(0f, 1f)
                        val box = SubjectBox.fromCenter(nCx, nCy, previous.width, previous.height)
                        activeBox = box
                        activeSource = TrackingSubjectSource.TEMPLATE
                        lastMeasuredIndex = index
                        missedCount = 0
                        usedTemplate = true
                        rawSamples.add(
                            CameraTrackKeyframe(
                                clipLocalMs = timeMs,
                                centerX = box.centerX,
                                centerY = box.centerY,
                                width = box.width,
                                height = box.height,
                                confidence = ncc.coerceIn(0.45f, 0.85f),
                                source = TrackingSubjectSource.TEMPLATE,
                                subjectId = activeSubjectId,
                            )
                        )
                    } else {
                        missedCount++
                        // Hold gently during brief occlusion; mark low confidence if subject left frame.
                        val holdConf = if (missedCount <= maxLostGapSamples) {
                            (0.42f - missedCount * 0.045f).coerceAtLeast(0.10f)
                        } else {
                            0.0f
                        }
                        rawSamples.add(
                            CameraTrackKeyframe(
                                clipLocalMs = timeMs,
                                centerX = (previous.centerX + velocityX * 0.35f).coerceIn(0f, 1f),
                                centerY = (previous.centerY + velocityY * 0.35f).coerceIn(0f, 1f),
                                width = previous.width,
                                height = previous.height,
                                confidence = holdConf,
                                source = TrackingSubjectSource.INTERPOLATED,
                                subjectId = activeSubjectId,
                            )
                        )
                    }
                }
            }

            // Track forward from seedIdx to end.
            for (i in seedIdx until timestamps.size) {
                processSample(i, forwardPass = true)
            }
            // If user picked a subject mid-clip, track backward from seedIdx - 1 to start too.
            if (seedCandidate != null && seedIdx > 0) {
                activeBox = seedCandidate.box.clamped()
                velocityX = 0f
                velocityY = 0f
                missedCount = 0
                lastMeasuredIndex = seedIdx
                template = seedTemplate ?: template
                for (i in seedIdx - 1 downTo 0) {
                    processSample(i, forwardPass = false)
                }
            }

            val measured = rawSamples.filter { it.source != TrackingSubjectSource.INTERPOLATED }
            if (measured.isEmpty()) {
                return@withContext CameraTrackAnalysisResult(
                    status = CameraTrackAnalysisStatus.NO_SUBJECT_FOUND,
                    sourceWidth = srcW,
                    sourceHeight = srcH,
                    message = "No person detected in this clip. Try a brighter section or add a manual keyframe.",
                )
            }

            val smoothed = CameraTrackingMath.mergeAndSmooth(
                autoKeyframes = rawSamples,
                manualKeyframes = emptyList(),
                smoothing = smoothing,
            )
            val primary = when {
                faceCount >= poseCount && faceCount > 0 -> TrackingSubjectSource.FACE
                usedPose -> TrackingSubjectSource.POSE_PROFILE
                usedTemplate -> TrackingSubjectSource.TEMPLATE
                else -> TrackingSubjectSource.FACE
            }
            val label = when {
                primary == TrackingSubjectSource.FACE && usedPose -> "Tracked (face + side/body fallback)"
                primary == TrackingSubjectSource.POSE_PROFILE -> "Tracked (side profile / body)"
                primary == TrackingSubjectSource.TEMPLATE -> "Tracked (appearance fallback)"
                else -> "Tracked (${measured.size} frames)"
            }
            CameraTrackAnalysisResult(
                status = CameraTrackAnalysisStatus.SUCCESS,
                keyframes = smoothed,
                candidatesAtSeed = seedCandidates,
                selectedSubjectId = activeSubjectId,
                sourceWidth = srcW,
                sourceHeight = srcH,
                usedPoseFallback = usedPose,
                usedTemplateFallback = usedTemplate,
                primarySource = primary,
                message = label,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            CameraTrackAnalysisResult(
                status = CameraTrackAnalysisStatus.CANCELLED,
                message = "Camera tracking cancelled.",
            )
        } catch (e: Exception) {
            CameraTrackAnalysisResult(
                status = CameraTrackAnalysisStatus.FAILED,
                message = e.message?.takeIf { it.isNotBlank() } ?: "Could not analyze this clip.",
            )
        } finally {
            runCatching { faceDetector.close() }
            runCatching { poseDetector?.close() }
            runCatching { retriever.release() }
        }
    }

    private var lastDecodedWidth: Int = 1
    private var lastDecodedHeight: Int = 1

    private fun resolveLocalUri(uriString: String): Uri {
        val parsed = Uri.parse(uriString)
        require(LocalMediaSourcePolicy.accepts(parsed.scheme, parsed.authority)) {
            "Camera tracking supports local videos only."
        }
        return if (parsed.scheme == null) Uri.fromFile(File(uriString)) else parsed
    }

    private fun resolveInterval(rangeMs: Long): Long {
        val desired = (rangeMs - 1L) / sampleIntervalMs + 1L
        if (desired <= maxSamples) return sampleIntervalMs
        return (rangeMs + maxSamples - 2L) / (maxSamples - 1L) + 1L
    }

    private fun createFaceDetector() = FaceDetection.getClient(
        FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_ACCURATE)
            .setMinFaceSize(0.06f)
            .build()
    )

    private suspend fun detectFrame(
        bitmap: Bitmap,
        faceDetector: com.google.mlkit.vision.face.FaceDetector,
        poseDetector: MediaPipeLandmarkers.PoseDetector?,
    ): Pair<List<SubjectBox>, List<Pair<SubjectBox, TrackingSubjectSource>>> {
        val faces = runCatching {
            suspendCancellableCoroutine<List<SubjectBox>> { cont ->
                faceDetector.process(InputImage.fromBitmap(bitmap, 0))
                    .addOnSuccessListener { list ->
                        if (cont.isActive) {
                            val w = bitmap.width.toFloat().coerceAtLeast(1f)
                            val h = bitmap.height.toFloat().coerceAtLeast(1f)
                            cont.resume(
                                list.mapNotNull { f ->
                                    val r = f.boundingBox
                                    if (r.right <= r.left || r.bottom <= r.top) null
                                    else SubjectBox(
                                        (r.left / w).coerceIn(0f, 1f),
                                        (r.top / h).coerceIn(0f, 1f),
                                        (r.right / w).coerceIn(0f, 1f),
                                        (r.bottom / h).coerceIn(0f, 1f),
                                    ).clamped()
                                }
                            )
                        }
                    }
                    .addOnFailureListener { err ->
                        if (cont.isActive) cont.resumeWithException(err)
                    }
            }
        }.getOrDefault(emptyList())

        val poses = if (poseDetector != null) {
            runCatching {
                poseDetector.detectCancellable(bitmap).mapNotNull { detection ->
                    val mapped = detection.landmarks.map { pt ->
                        BodyLandmark(pt.x, pt.y, pt.visibility ?: 0.5f)
                    }
                    CameraTrackingMath.poseToHeadAndBodyBox(mapped)
                }
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        return faces to poses
    }

    /**
     * Gentle gamma/contrast lift ONLY on very dark frames (mean luminance < 0.22) so low-light
     * footage still detects faces and side profiles cleanly without altering rendered video.
     */
    private fun prepareForDetection(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        if (w <= 0 || h <= 0) return src
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        var sum = 0.0
        var count = 0
        var idx = 0
        while (idx < pixels.size) {
            val px = pixels[idx]
            val r = (px shr 16) and 0xFF
            val g = (px shr 8) and 0xFF
            val b = px and 0xFF
            sum += 0.299 * r + 0.587 * g + 0.114 * b
            count++
            idx += 8
        }
        val meanLuma = if (count > 0) (sum / count) / 255.0 else 0.5
        if (meanLuma >= 0.22) return src

        val gain = (0.38 / meanLuma.coerceAtLeast(0.06)).coerceIn(1.25, 2.4).toFloat()
        for (i in pixels.indices) {
            val px = pixels[i]
            val a = px and 0xFF000000.toInt()
            val r = (((px shr 16) and 0xFF) * gain).toInt().coerceIn(0, 255)
            val g = (((px shr 8) and 0xFF) * gain).toInt().coerceIn(0, 255)
            val b = ((px and 0xFF) * gain).toInt().coerceIn(0, 255)
            pixels[i] = a or (r shl 16) or (g shl 8) or b
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun extractSafeTemplate(
        luma: FloatArray,
        fw: Int,
        fh: Int,
        box: SubjectBox,
    ): TemplateTracker? = runCatching {
        val tb = TrackBoxF.fromEdges(box.left, box.top, box.right, box.bottom)
        val t = TemplateTracker.extractTemplate(luma, fw, fh, tb, maxSide = 64)
        if (t.templateStdDev < 0.015f) null else t
    }.getOrNull()
}
