package com.apexstudio.app.ai.motiontracking

import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.Keyframe
import com.apexstudio.app.domain.model.timeline.XY
import kotlin.math.abs
import kotlin.math.sqrt

/** One measured, smoothed point ready for thinning/emission. */
data class SmoothedPoint(
    val outputTimeMs: Long,
    val box: TrackBoxF,
    val fromDetection: Boolean,
)

/**
 * Turns raw measured samples into ordinary sticker keyframes:
 *  1. drop missed samples (the renderer's interpolation bridges short gaps honestly),
 *  2. smooth with an EMA (centre α=0.35, size α=0.25) followed by a symmetric 3-tap
 *     moving average that re-centres the EMA lag,
 *  3. thin: emit only when the centre moved ≥1.2% of frame, the scale ratio changed ≥6%,
 *     or 1s elapsed since the last emitted point; first/last points always emit.
 * Scale keyframes are emitted only when at least one point came from a real detection
 * (ML Kit / face) — a fixed-size template carries no scale information, and inventing
 * scale from it would be fiction.
 */
object MotionTrackPathProcessor {

    const val MIN_CENTRE_MOVE = 0.012f
    const val MIN_SCALE_CHANGE = 0.06f
    const val MAX_KEYFRAME_GAP_MS = 1_000L

    fun smooth(samples: List<TrackSample>): List<SmoothedPoint> {
        val measured = samples.filter { it.box != null }
        if (measured.isEmpty()) return emptyList()
        val ema = ArrayList<TrackBoxF>(measured.size)
        var current: TrackBoxF? = null
        for (sample in measured) {
            val box = sample.box!!
            current = if (current == null) {
                box
            } else {
                val prev = current
                TrackBoxF(
                    cx = prev.cx + 0.35f * (box.cx - prev.cx),
                    cy = prev.cy + 0.35f * (box.cy - prev.cy),
                    w = prev.w + 0.25f * (box.w - prev.w),
                    h = prev.h + 0.25f * (box.h - prev.h),
                )
            }
            ema += current
        }
        return measured.mapIndexed { index, sample ->
            val prev = ema.getOrNull(index - 1) ?: ema[index]
            val next = ema.getOrNull(index + 1) ?: ema[index]
            val mid = ema[index]
            SmoothedPoint(
                outputTimeMs = sample.outputTimeMs,
                box = TrackBoxF(
                    cx = 0.25f * prev.cx + 0.5f * mid.cx + 0.25f * next.cx,
                    cy = 0.25f * prev.cy + 0.5f * mid.cy + 0.25f * next.cy,
                    w = 0.25f * prev.w + 0.5f * mid.w + 0.25f * next.w,
                    h = 0.25f * prev.h + 0.5f * mid.h + 0.25f * next.h,
                ),
                fromDetection = sample.source != SampleSource.TEMPLATE,
            )
        }
    }

    fun thin(points: List<SmoothedPoint>): List<SmoothedPoint> {
        if (points.size <= 2) return points
        val out = ArrayList<SmoothedPoint>()
        out += points.first()
        var last = points.first()
        for (point in points.subList(1, points.size - 1)) {
            val centreMove = maxOf(abs(point.box.cx - last.box.cx), abs(point.box.cy - last.box.cy))
            val scaleChange = abs(scaleRatio(point.box, points.first().box) - scaleRatio(last.box, points.first().box))
            val elapsed = point.outputTimeMs - last.outputTimeMs
            // The elapsed rule bridges slow drift with sparse keys; it must not fire for a
            // perfectly stationary target (that would pin a redundant key every second).
            val drifting = centreMove >= 0.004f || scaleChange >= 0.02f
            if (centreMove >= MIN_CENTRE_MOVE || scaleChange >= MIN_SCALE_CHANGE ||
                (drifting && elapsed >= MAX_KEYFRAME_GAP_MS)
            ) {
                out += point
                last = point
            }
        }
        if (out.last() != points.last()) out += points.last()
        return out
    }

    private fun scaleRatio(box: TrackBoxF, reference: TrackBoxF): Float =
        sqrt((box.area / reference.area).coerceAtLeast(0f))

    fun scaleFor(box: TrackBoxF, reference: TrackBoxF, baseScale: Float): Float {
        val scaled = baseScale * scaleRatio(box, reference)
        return scaled
            .coerceIn(baseScale * 0.4f, baseScale * 2.5f)
            .coerceIn(0.1f, 4f)
    }

    data class EmittedKeyframes(
        val position: List<Keyframe<XY>>,
        val scale: List<Keyframe<Float>>,
    )

    /**
     * Emit keyframes from smoothed+thinned points. Times are shifted by [stickerClockOffsetMs]
     * (0 for project stickers whose clock is the project clock; negative clip start for
     * clip-attached stickers whose clock is clip-output-local).
     */
    fun emit(points: List<SmoothedPoint>, baseScale: Float, stickerClockOffsetMs: Long): EmittedKeyframes {
        if (points.isEmpty()) return EmittedKeyframes(emptyList(), emptyList())
        // A zero/NaN base scale (uninitialised sticker at the range start) must not poison
        // the deviation math below; fall back to the neutral scale (Kilo WARNING, PR #366).
        val safeBaseScale = baseScale.takeIf { it.isFinite() && it > 0f } ?: 1f
        val reference = points.first().box
        val position = points.map { point ->
            Keyframe(
                timeMs = point.outputTimeMs + stickerClockOffsetMs,
                value = XY(
                    point.box.cx.coerceIn(0f, 1f),
                    point.box.cy.coerceIn(0f, 1f),
                ),
                curve = Curve.SMOOTH,
            )
        }
        // The scale reference is the first point's box, so scale keys are only meaningful
        // when that first point is itself a detection; a template-seeded run keeps position
        // benefits from later detections but must not derive scale from mixed box types.
        val anyDetection = points.first().fromDetection
        val scale = if (!anyDetection) {
            emptyList()
        } else {
            val keys = ArrayList<Keyframe<Float>>()
            var lastEmittedScale: Float? = null
            for (point in points) {
                val value = scaleFor(point.box, reference, safeBaseScale)
                val last = lastEmittedScale
                if (last == null) {
                    // Pin the first point only if scale actually departs from base later;
                    // decided after the loop by checking the final deviation.
                    keys += Keyframe(point.outputTimeMs + stickerClockOffsetMs, value, Curve.SMOOTH)
                    lastEmittedScale = value
                } else if (abs(value - last) / last >= MIN_SCALE_CHANGE) {
                    keys += Keyframe(point.outputTimeMs + stickerClockOffsetMs, value, Curve.SMOOTH)
                    lastEmittedScale = value
                }
            }
            val maxDeviation = keys.maxOfOrNull { abs(it.value - safeBaseScale) / safeBaseScale } ?: 0f
            if (maxDeviation < MIN_SCALE_CHANGE) emptyList() else keys
        }
        return EmittedKeyframes(position, scale)
    }

    /** Remove keyframes whose time falls in [rangeStartMs, rangeEndMs], insert [incoming], keep sorted. */
    fun <T> mergeKeyframesInRange(
        existing: List<Keyframe<T>>,
        incoming: List<Keyframe<T>>,
        rangeStartMs: Long,
        rangeEndMs: Long,
    ): List<Keyframe<T>> {
        val kept = existing.filterNot { it.timeMs in rangeStartMs..rangeEndMs }
        return (kept + incoming).sortedBy { it.timeMs }
    }
}
