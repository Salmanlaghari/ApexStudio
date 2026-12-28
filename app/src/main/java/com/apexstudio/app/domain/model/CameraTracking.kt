package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Effect styles rendered synchronously around the tracked subject (face, side profile,
 * or upper-body fallback) in BOTH live preview and exported video via the shared
 * [com.apexstudio.app.data.effect.CameraTrackingGlEffect] shader.
 */
@Serializable
enum class FaceEffectStyle(
    val id: String,
    val label: String,
    val shaderIndex: Int,
) {
    FACE_TRACKING("face_tracking", "Face Tracking", 0),
    STUDIO_FLASH("studio_flash", "Studio Flash", 1),
    ELECTRIC_SCAN("electric_scan", "Electric Scan", 2),
    SOUND_WAVE("sound_wave", "Sound Wave", 3),
    GLOW_BLUR("glow_blur", "Glow Blur", 4),
    ELECTRICITY("electricity", "Electricity", 5),
    LIGHTNING("lightening", "Lightening", 6),
    ELECTRIC_FLAME("electric_flame", "Electric Flame", 7);

    companion object {
        fun fromId(id: String?): FaceEffectStyle =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: FACE_TRACKING
    }
}

/** Provenance of a camera-tracking sample so the UI and tests stay honest. */
@Serializable
enum class TrackingSubjectSource {
    /** Real ML Kit face detection (front or angled). */
    FACE,
    /** MediaPipe Pose head/ear/shoulder fallback (side profile, turned head, frame edge). */
    POSE_PROFILE,
    /** MediaPipe Pose upper-body/torso fallback (back of head, occluded face). */
    POSE_BODY,
    /** Normalized cross-correlation appearance tracker (fast motion / brief occlusion). */
    TEMPLATE,
    /** Explicit manual user keyframe correction. */
    MANUAL,
    /** Interpolated hold while the subject is briefly occluded or leaving the frame. */
    INTERPOLATED,
}

/** Normalized top-left-origin subject rectangle in source-frame space (0..1). */
@Serializable
data class SubjectBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
    val area: Float get() = width * height

    fun clamped(): SubjectBox {
        val l = left.takeIf { it.isFinite() }?.coerceIn(0f, 0.98f) ?: 0.3f
        val t = top.takeIf { it.isFinite() }?.coerceIn(0f, 0.98f) ?: 0.2f
        val r = right.takeIf { it.isFinite() }?.coerceIn(l + 0.02f, 1f) ?: (l + 0.2f).coerceAtMost(1f)
        val b = bottom.takeIf { it.isFinite() }?.coerceIn(t + 0.02f, 1f) ?: (t + 0.2f).coerceAtMost(1f)
        return SubjectBox(l, t, r, b)
    }

    fun iou(other: SubjectBox): Float {
        val ix0 = max(left, other.left)
        val iy0 = max(top, other.top)
        val ix1 = min(right, other.right)
        val iy1 = min(bottom, other.bottom)
        val inter = (ix1 - ix0).coerceAtLeast(0f) * (iy1 - iy0).coerceAtLeast(0f)
        if (inter <= 0f) return 0f
        val union = area + other.area - inter
        return if (union > 0f) inter / union else 0f
    }

    fun contains(x: Float, y: Float, pad: Float = 0.02f): Boolean =
        x in (left - pad)..(right + pad) && y in (top - pad)..(bottom + pad)

    companion object {
        fun fromCenter(cx: Float, cy: Float, w: Float, h: Float): SubjectBox {
            val safeW = w.takeIf { it.isFinite() && it > 0.02f }?.coerceAtMost(1f) ?: 0.22f
            val safeH = h.takeIf { it.isFinite() && it > 0.02f }?.coerceAtMost(1f) ?: 0.28f
            val halfW = safeW * 0.5f
            val halfH = safeH * 0.5f
            val safeCx = cx.takeIf { it.isFinite() }?.coerceIn(halfW, 1f - halfW) ?: 0.5f
            val safeCy = cy.takeIf { it.isFinite() }?.coerceIn(halfH, 1f - halfH) ?: 0.45f
            return SubjectBox(safeCx - halfW, safeCy - halfH, safeCx + halfW, safeCy + halfH).clamped()
        }
    }
}

/** One persisted camera-tracking sample in clip-output-local milliseconds. */
@Serializable
data class CameraTrackKeyframe(
    val clipLocalMs: Long,
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
    val confidence: Float = 1f,
    val source: TrackingSubjectSource = TrackingSubjectSource.FACE,
    val subjectId: Int = 0,
) {
    fun box(): SubjectBox = SubjectBox.fromCenter(centerX, centerY, width, height)

    fun sanitized(): CameraTrackKeyframe {
        val safeW = width.takeIf { it.isFinite() }?.coerceIn(0.05f, 0.95f) ?: 0.24f
        val safeH = height.takeIf { it.isFinite() }?.coerceIn(0.05f, 0.95f) ?: 0.30f
        return copy(
            clipLocalMs = clipLocalMs.coerceAtLeast(0L),
            centerX = centerX.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f,
            centerY = centerY.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.45f,
            width = safeW,
            height = safeH,
            confidence = confidence.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f,
        )
    }
}

/** A real person candidate detected on a seed frame (frontal face, side profile, or body). */
@Serializable
data class CameraSubjectCandidate(
    val subjectId: Int,
    val box: SubjectBox,
    val source: TrackingSubjectSource,
    val confidence: Float,
    val label: String,
    val frameTimeMs: Long = 0L,
)

/** Persistable per-clip settings for Camera Tracking & synchronized Face Effects. */
@Serializable
data class CameraTrackingSettings(
    val enabled: Boolean = false,
    val selectedSubjectId: Int = 0,
    /** 0 = crisp/direct follow, 1 = heavily damped cinematic tripod pan. */
    val smoothing: Float = 0.68f,
    /** 0 = no virtual zoom (1.0x, effect follows subject), 1 = strong zoom (up to 1.65x). */
    val zoomAmount: Float = 0.32f,
    val effectStyle: FaceEffectStyle = FaceEffectStyle.FACE_TRACKING,
    val effectIntensity: Float = 0.85f,
    /** Smoothed auto-tracked path in clip-output-local ms. */
    val keyframes: List<CameraTrackKeyframe> = emptyList(),
    /** Explicit user correction keyframes that override auto-tracking cleanly. */
    val manualKeyframes: List<CameraTrackKeyframe> = emptyList(),
    val subjectFound: Boolean = false,
    val usedPoseFallback: Boolean = false,
    val usedTemplateFallback: Boolean = false,
    val sourceWidth: Int = 0,
    val sourceHeight: Int = 0,
    /** Primary source description for honest status UI (e.g. "Face", "Side Profile", "Body"). */
    val primarySource: TrackingSubjectSource = TrackingSubjectSource.FACE,
) {
    val hasTrackData: Boolean
        get() = keyframes.isNotEmpty() || manualKeyframes.isNotEmpty()

    /** True only when the GL stage would actually pan/zoom or draw an effect. */
    val isActive: Boolean
        get() = enabled && hasTrackData && (zoomAmount > 0.005f || effectIntensity > 0.005f)

    fun sanitized(): CameraTrackingSettings {
        val cleanKeyframes = keyframes
            .map { it.sanitized() }
            .sortedBy { it.clipLocalMs }
            .distinctBy { it.clipLocalMs }
        val cleanManual = manualKeyframes
            .map { it.sanitized().copy(source = TrackingSubjectSource.MANUAL) }
            .sortedBy { it.clipLocalMs }
            .distinctBy { it.clipLocalMs }
        return copy(
            smoothing = smoothing.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.68f,
            zoomAmount = zoomAmount.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.32f,
            effectIntensity = effectIntensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.85f,
            keyframes = cleanKeyframes,
            manualKeyframes = cleanManual,
            sourceWidth = sourceWidth.coerceAtLeast(0),
            sourceHeight = sourceHeight.coerceAtLeast(0),
        )
    }

    companion object {
        const val MAX_ZOOM_FACTOR = 1.65f
        const val MIN_ZOOM_FACTOR = 1.0f
    }
}

/** Normalized virtual camera crop rectangle (top-left origin, always strictly inside 0..1). */
data class CameraCropWindow(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/** Evaluated camera + subject state at a single clip-local timestamp (preview == export). */
data class CameraTrackFrame(
    val clipLocalMs: Long,
    /** Subject center in original source-frame space (0..1, top-left origin). */
    val subjectCenterX: Float,
    val subjectCenterY: Float,
    val subjectWidth: Float,
    val subjectHeight: Float,
    /** Virtual camera center and zoom factor (1.0 .. MAX_ZOOM_FACTOR). */
    val cameraCenterX: Float,
    val cameraCenterY: Float,
    val cameraZoom: Float,
    val cropWindow: CameraCropWindow,
    /** Subject center remapped into the zoomed virtual-camera output UV space (0..1, top-left). */
    val outputSubjectCenterX: Float,
    val outputSubjectCenterY: Float,
    val outputSubjectHalfW: Float,
    val outputSubjectHalfH: Float,
    val subjectVisible: Boolean,
    val source: TrackingSubjectSource,
)

/** Simple normalized landmark point passed from MediaPipe Pose without coupling domain to SDK. */
data class BodyLandmark(
    val x: Float,
    val y: Float,
    val visibility: Float = 1f,
)

/** Pure math shared by the analyzer, preview overlay, GL shader, export path, and unit tests. */
object CameraTrackingMath {

    /**
     * Converts a zoom slider (0..1) to a safe virtual-camera magnification factor.
     * Capped at [CameraTrackingSettings.MAX_ZOOM_FACTOR] so footage is never over-cropped.
     */
    fun zoomFactorFor(zoomAmount: Float): Float {
        val clamped = zoomAmount.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
        return CameraTrackingSettings.MIN_ZOOM_FACTOR +
            clamped * (CameraTrackingSettings.MAX_ZOOM_FACTOR - CameraTrackingSettings.MIN_ZOOM_FACTOR)
    }

    /**
     * Computes a safe, black-bar-free virtual-camera crop window centered near ([centerX], [centerY])
     * at the given [zoomFactor]. Clamps smoothly at frame edges.
     */
    fun cropWindowFor(centerX: Float, centerY: Float, zoomFactor: Float): CameraCropWindow {
        val safeZoom = zoomFactor.takeIf { it.isFinite() && it >= 1f }
            ?.coerceAtMost(CameraTrackingSettings.MAX_ZOOM_FACTOR) ?: 1f
        val halfW = (0.5f / safeZoom).coerceIn(0.05f, 0.5f)
        val halfH = (0.5f / safeZoom).coerceIn(0.05f, 0.5f)
        val cx = (centerX.takeIf { it.isFinite() } ?: 0.5f).coerceIn(halfW, 1f - halfW)
        val cy = (centerY.takeIf { it.isFinite() } ?: 0.5f).coerceIn(halfH, 1f - halfH)
        return CameraCropWindow(
            left = (cx - halfW).coerceIn(0f, 1f),
            top = (cy - halfH).coerceIn(0f, 1f),
            right = (cx + halfW).coerceIn(0f, 1f),
            bottom = (cy + halfH).coerceIn(0f, 1f),
        )
    }

    /**
     * Merges raw detected samples with explicit manual user correction keyframes,
     * applies adaptive low-pass EMA + symmetric 3-tap zero-phase smoothing to auto samples
     * while preserving manual keyframes accurately.
     */
    fun mergeAndSmooth(
        autoKeyframes: List<CameraTrackKeyframe>,
        manualKeyframes: List<CameraTrackKeyframe> = emptyList(),
        smoothing: Float = 0.68f,
    ): List<CameraTrackKeyframe> {
        val cleanAuto = autoKeyframes
            .map { it.sanitized() }
            .sortedBy { it.clipLocalMs }
            .distinctBy { it.clipLocalMs }
        val cleanManual = manualKeyframes
            .map { it.sanitized().copy(source = TrackingSubjectSource.MANUAL) }
            .sortedBy { it.clipLocalMs }
            .distinctBy { it.clipLocalMs }

        if (cleanAuto.isEmpty()) return cleanManual

        val s = smoothing.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.68f
        // Map smoothing 0..1 -> EMA alpha 0.82 (snappy) .. 0.18 (cinematic tripod).
        val baseAlpha = 0.82f - s * 0.64f
        val sizeAlpha = (baseAlpha * 0.65f).coerceIn(0.10f, 0.65f)

        val forward = ArrayList<CameraTrackKeyframe>(cleanAuto.size)
        for (k in cleanAuto) {
            val prev = forward.lastOrNull()
            if (prev == null) {
                forward.add(k)
            } else {
                // Slightly raise responsiveness on large genuine displacements so fast motion keeps up.
                val jump = hypot(k.centerX - prev.centerX, k.centerY - prev.centerY)
                val adaptiveAlpha = (baseAlpha + (jump * 1.1f).coerceIn(0f, 0.35f)).coerceIn(0.12f, 0.92f)
                forward.add(
                    k.copy(
                        centerX = prev.centerX + adaptiveAlpha * (k.centerX - prev.centerX),
                        centerY = prev.centerY + adaptiveAlpha * (k.centerY - prev.centerY),
                        width = prev.width + sizeAlpha * (k.width - prev.width),
                        height = prev.height + sizeAlpha * (k.height - prev.height),
                    )
                )
            }
        }

        // Backward/centered symmetric smoothing pass removes EMA phase lag.
        val smoothedAuto = if (forward.size >= 3 && s > 0.05f) {
            forward.mapIndexed { idx, cur ->
                val p = forward.getOrNull(idx - 1) ?: cur
                val n = forward.getOrNull(idx + 1) ?: cur
                val w = 0.25f * s
                val cw = 1f - 2f * w
                cur.copy(
                    centerX = (w * p.centerX + cw * cur.centerX + w * n.centerX).coerceIn(0f, 1f),
                    centerY = (w * p.centerY + cw * cur.centerY + w * n.centerY).coerceIn(0f, 1f),
                    width = (w * p.width + cw * cur.width + w * n.width).coerceIn(0.05f, 0.95f),
                    height = (w * p.height + cw * cur.height + w * n.height).coerceIn(0.05f, 0.95f),
                )
            }
        } else {
            forward
        }

        if (cleanManual.isEmpty()) return smoothedAuto

        // Manual overrides take precedence within a ±40 ms window and stay exact.
        val manualTimes = cleanManual.map { it.clipLocalMs }
        val filteredAuto = smoothedAuto.filter { auto ->
            manualTimes.none { abs(it - auto.clipLocalMs) <= 40L }
        }
        return (filteredAuto + cleanManual).sortedBy { it.clipLocalMs }
    }

    /** Inserts or replaces a manual correction keyframe at [clipLocalMs] (within ±40 ms). */
    fun upsertManualKeyframe(
        existing: List<CameraTrackKeyframe>,
        clipLocalMs: Long,
        centerX: Float,
        centerY: Float,
        width: Float,
        height: Float,
        subjectId: Int,
    ): List<CameraTrackKeyframe> {
        val safeMs = clipLocalMs.coerceAtLeast(0L)
        val entry = CameraTrackKeyframe(
            clipLocalMs = safeMs,
            centerX = centerX,
            centerY = centerY,
            width = width,
            height = height,
            confidence = 1f,
            source = TrackingSubjectSource.MANUAL,
            subjectId = subjectId,
        ).sanitized()
        val kept = existing.filter { abs(it.clipLocalMs - safeMs) > 40L }
        return (kept + entry).sortedBy { it.clipLocalMs }
    }

    /**
     * Single source of truth evaluator used by BOTH live preview AND exported video GL shader.
     * Uses smoothstep easing between consecutive samples for jitter-free motion.
     */
    fun interpolateAt(settings: CameraTrackingSettings, clipLocalMs: Long): CameraTrackFrame {
        val safeMs = clipLocalMs.coerceAtLeast(0L)
        val clean = settings.sanitized()
        val effectiveTrack = if (clean.manualKeyframes.isEmpty()) {
            clean.keyframes
        } else {
            mergeAndSmooth(clean.keyframes, clean.manualKeyframes, clean.smoothing)
        }
        if (effectiveTrack.isEmpty()) {
            val crop = cropWindowFor(0.5f, 0.5f, 1f)
            return CameraTrackFrame(
                clipLocalMs = safeMs,
                subjectCenterX = 0.5f,
                subjectCenterY = 0.5f,
                subjectWidth = 0.24f,
                subjectHeight = 0.30f,
                cameraCenterX = 0.5f,
                cameraCenterY = 0.5f,
                cameraZoom = 1f,
                cropWindow = crop,
                outputSubjectCenterX = 0.5f,
                outputSubjectCenterY = 0.5f,
                outputSubjectHalfW = 0.12f,
                outputSubjectHalfH = 0.15f,
                subjectVisible = false,
                source = TrackingSubjectSource.INTERPOLATED,
            )
        }

        val sample = sampleLinearOrSmoothstep(effectiveTrack, safeMs)
        val zoom = zoomFactorFor(clean.zoomAmount)
        val crop = cropWindowFor(sample.centerX, sample.centerY, zoom)
        val cropW = crop.width.coerceAtLeast(0.0001f)
        val cropH = crop.height.coerceAtLeast(0.0001f)
        val outCx = ((sample.centerX - crop.left) / cropW).coerceIn(-0.5f, 1.5f)
        val outCy = ((sample.centerY - crop.top) / cropH).coerceIn(-0.5f, 1.5f)
        val outHalfW = ((sample.width * 0.5f) / cropW).coerceIn(0.03f, 0.85f)
        val outHalfH = ((sample.height * 0.5f) / cropH).coerceIn(0.04f, 0.85f)

        return CameraTrackFrame(
            clipLocalMs = safeMs,
            subjectCenterX = sample.centerX,
            subjectCenterY = sample.centerY,
            subjectWidth = sample.width,
            subjectHeight = sample.height,
            cameraCenterX = (crop.left + crop.right) * 0.5f,
            cameraCenterY = (crop.top + crop.bottom) * 0.5f,
            cameraZoom = zoom,
            cropWindow = crop,
            outputSubjectCenterX = outCx,
            outputSubjectCenterY = outCy,
            outputSubjectHalfW = outHalfW,
            outputSubjectHalfH = outHalfH,
            subjectVisible = sample.confidence >= 0.08f,
            source = sample.source,
        )
    }

    private fun sampleLinearOrSmoothstep(
        track: List<CameraTrackKeyframe>,
        timeMs: Long,
    ): CameraTrackKeyframe {
        if (track.size == 1 || timeMs <= track.first().clipLocalMs) return track.first()
        if (timeMs >= track.last().clipLocalMs) return track.last()
        var low = 0
        var high = track.lastIndex
        while (low < high) {
            val mid = (low + high) ushr 1
            if (track[mid].clipLocalMs < timeMs) low = mid + 1 else high = mid
        }
        val after = track[low]
        if (after.clipLocalMs == timeMs) return after
        val before = track[low - 1]
        val span = (after.clipLocalMs - before.clipLocalMs).coerceAtLeast(1L).toFloat()
        val t = ((timeMs - before.clipLocalMs).toFloat() / span).coerceIn(0f, 1f)
        // Smoothstep easing prevents harsh velocity kinks between sparse keyframes.
        val e = t * t * (3f - 2f * t)
        val chosenSource = if (t < 0.5f) before.source else after.source
        return CameraTrackKeyframe(
            clipLocalMs = timeMs,
            centerX = before.centerX + (after.centerX - before.centerX) * e,
            centerY = before.centerY + (after.centerY - before.centerY) * e,
            width = before.width + (after.width - before.width) * e,
            height = before.height + (after.height - before.height) * e,
            confidence = before.confidence + (after.confidence - before.confidence) * e,
            source = chosenSource,
            subjectId = before.subjectId,
        )
    }

    /**
     * Converts MediaPipe BlazePose 33 landmarks into a head/upper-body [SubjectBox] that works
     * reliably for **side profiles, turned heads, back-of-head, occluded faces, and frame-edge
     * people**. Uses head landmarks (0..10) when visible; falls back to ears + shoulders (7,8,11,12)
     * and upper torso (23,24) when the face is turned away or hidden.
     */
    fun poseToHeadAndBodyBox(
        landmarks: List<BodyLandmark>,
        minVisibility: Float = 0.25f,
    ): Pair<SubjectBox, TrackingSubjectSource>? {
        if (landmarks.size < 13) return null
        fun visible(idx: Int): BodyLandmark? =
            landmarks.getOrNull(idx)?.takeIf {
                it.x.isFinite() && it.y.isFinite() &&
                    it.x in -0.15f..1.15f && it.y in -0.15f..1.15f &&
                    it.visibility >= minVisibility
            }

        val nose = visible(0)
        val leftEye = visible(2)
        val rightEye = visible(5)
        val leftEar = visible(7)
        val rightEar = visible(8)
        val leftShoulder = visible(11)
        val rightShoulder = visible(12)
        val leftHip = visible(23)
        val rightHip = visible(24)

        val headPoints = listOfNotNull(nose, leftEye, rightEye, leftEar, rightEar)
        val shoulderPoints = listOfNotNull(leftShoulder, rightShoulder)
        val hasFrontalFace = nose != null && leftEye != null && rightEye != null

        // Case 1: Head landmarks visible (frontal OR 90-degree side profile with 1 ear/eye/nose)
        if (headPoints.isNotEmpty()) {
            val minX = headPoints.minOf { it.x }
            val maxX = headPoints.maxOf { it.x }
            val minY = headPoints.minOf { it.y }
            val maxY = headPoints.maxOf { it.y }
            val spanX = (maxX - minX).coerceAtLeast(0f)
            val spanY = (maxY - minY).coerceAtLeast(0f)

            // Estimate head size from shoulders when in side profile (ear-to-nose span can be narrow).
            val shoulderSpan = if (leftShoulder != null && rightShoulder != null) {
                hypot(leftShoulder.x - rightShoulder.x, leftShoulder.y - rightShoulder.y)
            } else {
                0f
            }
            val headW = maxOf(spanX * 1.9f, shoulderSpan * 0.62f, 0.14f).coerceIn(0.10f, 0.65f)
            val headH = maxOf(spanY * 2.4f, headW * 1.18f, 0.16f).coerceIn(0.12f, 0.72f)
            val cx = ((minX + maxX) * 0.5f).coerceIn(0f, 1f)
            val cy = ((minY + maxY) * 0.5f + headH * 0.04f).coerceIn(0f, 1f)

            // Only mark as POSE_PROFILE when ears/eyes/nose confirm head orientation; if nose+eyes
            // are missing (back of head showing only ears), classify as POSE_BODY.
            val source = if (hasFrontalFace || nose != null || leftEye != null || rightEye != null) {
                TrackingSubjectSource.POSE_PROFILE
            } else {
                TrackingSubjectSource.POSE_BODY
            }
            return SubjectBox.fromCenter(cx, cy, headW, headH) to source
        }

        // Case 2: Back-of-head / fully occluded face — infer head center above visible shoulders.
        if (shoulderPoints.isNotEmpty()) {
            val sx = shoulderPoints.map { it.x }.average().toFloat()
            val sy = shoulderPoints.map { it.y }.average().toFloat()
            val hipY = listOfNotNull(leftHip, rightHip).map { it.y }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            val shoulderW = if (leftShoulder != null && rightShoulder != null) {
                abs(leftShoulder.x - rightShoulder.x).coerceAtLeast(0.12f)
            } else {
                hipY?.let { abs(it - sy) * 0.6f } ?: 0.24f
            }
            val boxW = (shoulderW * 0.95f).coerceIn(0.14f, 0.65f)
            val boxH = (shoulderW * 1.05f).coerceIn(0.16f, 0.70f)
            // Head sits roughly 0.48x shoulder width above the shoulder midpoint.
            val headCy = (sy - shoulderW * 0.42f).coerceIn(0.05f, 0.95f)
            return SubjectBox.fromCenter(sx.coerceIn(0f, 1f), headCy, boxW, boxH) to TrackingSubjectSource.POSE_BODY
        }

        return null
    }

    /**
     * Fuses ML Kit face boxes with MediaPipe Pose head/body boxes into a single deduplicated list
     * of real selectable people. Frontal faces get refined accuracy, while side-profile, edge,
     * turned, and back-of-head people are ALL kept as first-class candidates!
     */
    fun buildCandidates(
        faceBoxes: List<SubjectBox>,
        poseCandidates: List<Pair<SubjectBox, TrackingSubjectSource>>,
        frameTimeMs: Long = 0L,
    ): List<CameraSubjectCandidate> {
        val merged = ArrayList<Pair<SubjectBox, TrackingSubjectSource>>()
        // Start with crisp ML Kit faces.
        faceBoxes.map { it.clamped() }.forEach { merged.add(it to TrackingSubjectSource.FACE) }
        // Add every pose detection that does not heavily overlap an already-added face.
        for ((poseBox, poseSource) in poseCandidates) {
            val clean = poseBox.clamped()
            val alreadyMatched = merged.any { (existing, _) ->
                existing.iou(clean) >= 0.28f ||
                    (hypot(existing.centerX - clean.centerX, existing.centerY - clean.centerY) <=
                        max(existing.width, clean.width) * 0.55f)
            }
            if (!alreadyMatched) merged.add(clean to poseSource)
        }
        // Sort left-to-right (stable predictable numbering for multi-person selection).
        val ordered = merged.sortedBy { it.first.centerX }
        return ordered.mapIndexed { idx, (box, source) ->
            val kindLabel = when (source) {
                TrackingSubjectSource.FACE -> "Face"
                TrackingSubjectSource.POSE_PROFILE -> "Side Profile"
                TrackingSubjectSource.POSE_BODY -> "Body"
                else -> "Subject"
            }
            val confidence = when (source) {
                TrackingSubjectSource.FACE -> 0.95f
                TrackingSubjectSource.POSE_PROFILE -> 0.85f
                TrackingSubjectSource.POSE_BODY -> 0.72f
                else -> 0.6f
            }
            CameraSubjectCandidate(
                subjectId = idx + 1,
                box = box,
                source = source,
                confidence = confidence,
                label = "Person ${idx + 1} · $kindLabel",
                frameTimeMs = frameTimeMs,
            )
        }
    }

    /**
     * Picks the best matching detection for the currently tracked subject using velocity-predicted
     * position, IoU, size similarity, and a strict re-acquisition gate so tracking NEVER jumps
     * onto a different person across the frame during occlusions or multi-person crossings.
     */
    fun associateNextSubject(
        previous: SubjectBox,
        velocityX: Float,
        velocityY: Float,
        missedFrames: Int,
        candidates: List<Pair<SubjectBox, TrackingSubjectSource>>,
    ): Pair<SubjectBox, TrackingSubjectSource>? {
        if (candidates.isEmpty()) return null
        val predCx = (previous.centerX + velocityX * (missedFrames + 1).coerceAtMost(4)).coerceIn(0f, 1f)
        val predCy = (previous.centerY + velocityY * (missedFrames + 1).coerceAtMost(4)).coerceIn(0f, 1f)
        val predBox = SubjectBox.fromCenter(predCx, predCy, previous.width, previous.height)

        // Allow slightly wider search radius only during short occlusions, capped to avoid jumping.
        val maxDistance = (0.18f + missedFrames.coerceAtMost(6) * 0.025f).coerceAtMost(0.32f)

        var best: Pair<SubjectBox, TrackingSubjectSource>? = null
        var bestScore = Float.NEGATIVE_INFINITY
        for ((box, source) in candidates) {
            val clean = box.clamped()
            val dist = hypot(clean.centerX - predCx, clean.centerY - predCy)
            if (dist > maxDistance && predBox.iou(clean) < 0.08f) continue
            val iou = predBox.iou(clean)
            val sizeRatio = (min(clean.area, previous.area) / max(clean.area, previous.area).coerceAtLeast(1e-5f))
                .coerceIn(0f, 1f)
            // Strict size gate when another candidate is far away or wildly different scale.
            if (sizeRatio < 0.20f && iou < 0.15f) continue
            val sourceBonus = when (source) {
                TrackingSubjectSource.FACE -> 0.08f
                TrackingSubjectSource.POSE_PROFILE -> 0.05f
                TrackingSubjectSource.POSE_BODY -> 0.02f
                else -> 0f
            }
            val score = iou * 2.2f + (1f - dist / maxDistance) * 1.4f + sizeRatio * 0.45f + sourceBonus
            if (score > bestScore) {
                bestScore = score
                best = clean to source
            }
        }
        return best
    }

    /** Picks the default person for one-click tracking (favors prominent, well-framed subjects). */
    fun pickDefaultCandidate(candidates: List<CameraSubjectCandidate>): CameraSubjectCandidate? {
        if (candidates.isEmpty()) return null
        return candidates.maxByOrNull { c ->
            val centerBias = 1f - hypot(c.box.centerX - 0.5f, c.box.centerY - 0.45f).coerceAtMost(0.7f)
            c.box.area * 2.0f + c.confidence * 0.35f + centerBias * 0.25f
        }
    }
}
