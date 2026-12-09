package com.apexstudio.app.data.segmentation

/**
 * Per-clip temporal smoothing state for matte export (PR-B).
 *
 * Wraps [MattePostProcessor]'s pure EMA math with the sequencing
 * rules the export bake must follow:
 * - one sequencer per clip bake; state never crosses a clip boundary;
 * - a timestamp gap (seek-like jump, VFR hole, or backwards step, per
 *   [MattePostProcessor.shouldResetTemporal]) drops the history so a
 *   stale mask never bleeds into a new shot;
 * - a mask-size change (resolution switch mid-stream) also resets,
 *   via [MattePostProcessor.smoothTemporal]'s size-mismatch rule.
 *
 * Pure Kotlin — no Android types — so the sequencing is JVM-tested.
 */
class MatteTemporalSequencer {

    private var previousMask: FloatArray? = null
    private var previousTimestampMs: Long? = null

    /**
     * Feeds one frame's confidence mask (model resolution) and
     * returns the temporally smoothed mask to composite with. The
     * returned array is owned by this sequencer's history: callers
     * must consume it before the next [accept] call and must not
     * mutate it.
     */
    fun accept(confidence: FloatArray, sourceTimestampMs: Long): FloatArray {
        val reset = MattePostProcessor.shouldResetTemporal(previousTimestampMs, sourceTimestampMs)
        val smoothed = MattePostProcessor.smoothTemporal(
            previous = if (reset) null else previousMask,
            current = confidence
        )
        previousMask = smoothed
        previousTimestampMs = sourceTimestampMs
        return smoothed
    }

    /** Drops all history; the next [accept] is a first frame again. */
    fun reset() {
        previousMask = null
        previousTimestampMs = null
    }
}
