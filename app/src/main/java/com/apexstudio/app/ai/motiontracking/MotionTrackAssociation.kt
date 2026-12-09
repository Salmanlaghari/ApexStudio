package com.apexstudio.app.ai.motiontracking

/**
 * Pure detection-to-track association. Each sampled frame's detections are scored against a
 * velocity-predicted box; the best detection wins when it clears both a combined score gate
 * and an absolute IoU/centre-distance gate. [loosened] widens the gates while re-acquiring
 * after a short gap (the caller decides when a sample counts as re-acquisition).
 */
object MotionTrackAssociation {

    /** Per-sample centre velocity, clamped so a single bad detection cannot fling the prediction. */
    fun velocityPerSample(previous: TrackBoxF, current: TrackBoxF, sampleGap: Int): Pair<Float, Float> {
        require(sampleGap >= 1) { "Sample gap must be positive." }
        val maxStep = 0.25f
        val dx = ((current.cx - previous.cx) / sampleGap).coerceIn(-maxStep, maxStep)
        val dy = ((current.cy - previous.cy) / sampleGap).coerceIn(-maxStep, maxStep)
        return dx to dy
    }

    fun predictBox(last: TrackBoxF, velocity: Pair<Float, Float>, sampleGap: Int): TrackBoxF {
        require(sampleGap >= 1) { "Sample gap must be positive." }
        return last.translated(velocity.first * sampleGap, velocity.second * sampleGap)
    }

    fun score(predicted: TrackBoxF, detection: TrackBoxF): Float {
        val iou = predicted.iou(detection)
        val centreDistance = predicted.centreDistanceTo(detection)
        val diag = predicted.diag.coerceAtLeast(0.01f)
        // Rational decay (not exp): exp falls off too fast for re-acquisition at
        // several box-widths of drift, which is exactly the loosened case.
        val proximity = 1f / (1f + centreDistance / diag)
        return 0.6f * iou + 0.4f * proximity
    }

    fun associate(
        predicted: TrackBoxF,
        detections: List<TrackBoxF>,
        loosened: Boolean = false,
    ): TrackBoxF? {
        if (detections.isEmpty()) return null
        val scoreGate = if (loosened) 0.20f else 0.35f
        val iouGate = if (loosened) 0.08f else 0.15f
        // Loosened re-acquisition tolerates drift up to one box diagonal — beyond that the
        // risk of switching to a different nearby object outweighs the recovery benefit
        // (Kilo WARNING on PR #366; the track ends as object-lost instead, which the
        // user can re-track from a later playhead position).
        val distanceGateFactor = if (loosened) 1.0f else 0.75f
        val scored = detections.map { it to score(predicted, it) }
        val (best, bestScore) = scored.maxByOrNull { it.second } ?: return null
        if (bestScore < scoreGate) return null
        val distanceOk = predicted.centreDistanceTo(best) <=
            distanceGateFactor * predicted.diag.coerceAtLeast(0.01f)
        val passes = predicted.iou(best) >= iouGate || distanceOk
        return if (passes) best else null
    }
}
