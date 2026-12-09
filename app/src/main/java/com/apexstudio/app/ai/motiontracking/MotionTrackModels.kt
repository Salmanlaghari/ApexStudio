package com.apexstudio.app.ai.motiontracking

import kotlin.math.sqrt

/**
 * A tracked region in normalised frame space (centre + size, all 0..1, top-left origin).
 * Pure value type: no Android dependencies so association/smoothing stay unit-testable.
 */
data class TrackBoxF(
    val cx: Float,
    val cy: Float,
    val w: Float,
    val h: Float,
) {
    init {
        require(listOf(cx, cy, w, h).all { it.isFinite() }) { "Track box values must be finite." }
        require(w > 0f && h > 0f) { "Track box must have positive size." }
    }

    val left: Float get() = cx - w / 2f
    val top: Float get() = cy - h / 2f
    val right: Float get() = cx + w / 2f
    val bottom: Float get() = cy + h / 2f
    val area: Float get() = w * h
    val diag: Float get() = sqrt(w * w + h * h)

    fun iou(other: TrackBoxF): Float {
        val interLeft = maxOf(left, other.left)
        val interTop = maxOf(top, other.top)
        val interRight = minOf(right, other.right)
        val interBottom = minOf(bottom, other.bottom)
        val interW = interRight - interLeft
        val interH = interBottom - interTop
        if (interW <= 0f || interH <= 0f) return 0f
        val intersection = interW * interH
        val union = area + other.area - intersection
        return if (union > 0f) intersection / union else 0f
    }

    fun centreDistanceTo(other: TrackBoxF): Float {
        val dx = cx - other.cx
        val dy = cy - other.cy
        return sqrt(dx * dx + dy * dy)
    }

    fun contains(x: Float, y: Float): Boolean = x in left..right && y in top..bottom

    fun translated(dx: Float, dy: Float): TrackBoxF = copy(cx = cx + dx, cy = cy + dy)

    companion object {
        fun fromEdges(left: Float, top: Float, right: Float, bottom: Float): TrackBoxF = TrackBoxF(
            cx = (left + right) / 2f,
            cy = (top + bottom) / 2f,
            w = right - left,
            h = bottom - top,
        )
    }
}

/** How a sample's box was produced. A null box on a [TrackSample] means the sample was missed. */
enum class SampleSource { MLKIT, TEMPLATE, MISS }

data class TrackSample(
    /** Clip-output-clock milliseconds (the clock the emitted keyframes live in). */
    val outputTimeMs: Long,
    val box: TrackBoxF?,
    val source: SampleSource,
) {
    init {
        require((box == null) == (source == SampleSource.MISS)) {
            "A sample has a box exactly when it was measured."
        }
    }
}

enum class TrackEndReason { COMPLETED, OBJECT_LOST, CANCELLED, SEED_FAILED }

/** Which mechanism seeded the track; drives honest result copy in the UI. */
enum class TrackSeedKind { MLKIT_BOX, FACE_BOX, TEMPLATE_ONLY }

data class MotionTrackResult(
    val samples: List<TrackSample>,
    val endReason: TrackEndReason,
    val lostAtOutputMs: Long?,
    val seedKind: TrackSeedKind?,
    /** True when at least one measured sample came from the template tracker. */
    val usedTemplate: Boolean,
) {
    val measuredCount: Int get() = samples.count { it.box != null }
}

/**
 * Tunables for one tracking run. Sampling is uniform in clip-output time; the interval is
 * stretched (never the range truncated) when a long clip would exceed [maxSamples].
 */
data class MotionTrackConfig(
    val sampleIntervalMs: Long = 150L,
    val maxDimension: Int = 384,
    val maxSamples: Int = 360,
    val lostGapMs: Long = 1_000L,
    val templateNccThreshold: Float = 0.65f,
) {
    init {
        require(sampleIntervalMs in 50L..1_000L) { "Sample interval out of range." }
        require(maxDimension in 64..1_024) { "Analysis dimension out of range." }
        require(maxSamples in 2..360) { "Sample cap out of range (sampling helper bound)." }
        require(lostGapMs in 200L..10_000L) { "Lost gap out of range." }
        require(templateNccThreshold.isFinite() && templateNccThreshold in 0f..1f) {
            "Template threshold out of range."
        }
    }

    /** Effective interval for a range: base interval, stretched so the sample cap is respected. */
    fun resolveInterval(rangeMs: Long): Long {
        require(rangeMs > 0L) { "Tracking range must be positive." }
        val desired = (rangeMs - 1L) / sampleIntervalMs + 1L
        if (desired <= maxSamples) return sampleIntervalMs
        // Smallest interval whose end-exclusive sample count fits the cap.
        return (rangeMs + maxSamples - 2L) / (maxSamples - 1L) + 1L
    }
}
