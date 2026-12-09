package com.apexstudio.app.data.segmentation

/** What the matte bake should do after a per-frame segmentation failure. */
enum class MatteFrameFailureAction {
    /** Encode the raw decoded frame for this frame and keep baking. */
    FALLBACK_TO_RAW_FRAME,

    /** The provider looks genuinely broken: abort the bake, fail closed. */
    ABORT_BAKE
}

/**
 * Failure policy for the matte export bake (PR-B).
 *
 * The [MatteProvider] contract says callers fall back to the
 * unprocessed frame when inference fails, and a single transient
 * failure must not destroy a long export — so isolated failures fall
 * back to the raw frame. But a provider that fails on every frame
 * (broken model, dead native session) would silently export an
 * unprocessed video, which is exactly the silent-loss failure mode
 * the old preflight block existed to prevent: after
 * [MAX_CONSECUTIVE_FAILURES] failures in a row the bake aborts and
 * the export fails closed with a clear message.
 *
 * Pure Kotlin — JVM-tested.
 */
class MatteBakeFailurePolicy(
    private val maxConsecutiveFailures: Int = MAX_CONSECUTIVE_FAILURES
) {
    private var consecutiveFailures = 0

    /** Records a successful segmentation; returns the action to take (always fallback-free success). */
    fun onSegmentSuccess() {
        consecutiveFailures = 0
    }

    /** Records a failed segmentation and returns how the bake should proceed. */
    fun onSegmentFailure(): MatteFrameFailureAction {
        consecutiveFailures++
        return if (consecutiveFailures >= maxConsecutiveFailures) {
            MatteFrameFailureAction.ABORT_BAKE
        } else {
            MatteFrameFailureAction.FALLBACK_TO_RAW_FRAME
        }
    }

    companion object {
        const val MAX_CONSECUTIVE_FAILURES = 10
    }
}
