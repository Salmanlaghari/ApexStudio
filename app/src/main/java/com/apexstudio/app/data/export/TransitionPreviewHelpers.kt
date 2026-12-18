package com.apexstudio.app.data.export

import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/** Pure, bounded sample used by the picker so only the A tail and B head are decoded. */
internal data class TransitionPreviewSample(
    val plan: ProjectTransitionTimeline.Plan,
    val transitionWindowStartMs: Long,
    val transitionWindowEndMs: Long,
) {
    val transitionDurationMs: Long get() = transitionWindowEndMs - transitionWindowStartMs
}

internal fun buildBoundedTransitionPreviewSample(
    fromClip: MediaClip,
    toClip: MediaClip,
    transitionType: String,
    requestedDurationMs: Long,
): TransitionPreviewSample? {
    if (fromClip.type != ClipType.VIDEO || toClip.type != ClipType.VIDEO) return null
    if (!PackedTransitionGlEffect.supportsTransitionType(transitionType)) return null
    val requested = requestedDurationMs.coerceAtLeast(1L)
    val fromAvailable = (fromClip.trimEndMs - fromClip.trimStartMs).coerceAtLeast(0L)
    val toAvailable = (toClip.trimEndMs - toClip.trimStartMs).coerceAtLeast(0L)
    val valid = minOf(requested, fromAvailable / 2L, toAvailable / 2L)
    if (valid <= 0L) return null
    val fromStart = fromClip.trimEndMs - valid * 2L
    val toEnd = toClip.trimStartMs + valid * 2L
    val from = fromClip.copy(trimStartMs = fromStart.coerceAtLeast(fromClip.trimStartMs))
    val to = toClip.copy(trimEndMs = toEnd.coerceAtMost(toClip.trimEndMs))
    val transition = ClipTransition(
        fromClipId = from.id,
        toClipId = to.id,
        type = transitionType,
        durationMs = valid,
    )
    val plan = ProjectTransitionTimeline.build(listOf(from, to), listOf(transition))
    val window = plan.transitions.singleOrNull() ?: return null
    return TransitionPreviewSample(plan, window.startMs, window.endMs)
}

internal enum class TransitionPreviewBlocker {
    NON_VIDEO_MAIN_TRACK,
    NON_REPRESENTABLE_SPEED_OR_FILTER,
    BEFORE_AFTER_COMPARE,
    AR_FILTER,
    COVER_TITLE,
    GLOBAL_OVERLAYS,
    UNSUPPORTED_TRANSITION_TYPE,
}

internal fun transitionPreviewBlocker(
    plan: ProjectTransitionTimeline.Plan,
    effectsRepresentable: Boolean,
    gpuFilterCompareMode: Boolean,
    lutCompareMode: Boolean,
    activeArFilterId: String?,
    coverText: String,
    hasSignature: Boolean,
    hasGlobalStickers: Boolean,
    hasGlobalDrawings: Boolean,
): TransitionPreviewBlocker? {
    if (plan.entries.any { it.clip.type != ClipType.VIDEO }) return TransitionPreviewBlocker.NON_VIDEO_MAIN_TRACK
    if (!effectsRepresentable) return TransitionPreviewBlocker.NON_REPRESENTABLE_SPEED_OR_FILTER
    if (gpuFilterCompareMode || lutCompareMode) return TransitionPreviewBlocker.BEFORE_AFTER_COMPARE
    // AR filter is NOT a blocker (Prince, 17 Dec 2026): the AR/lens
    // overlay is a Compose Canvas drawn over whichever player surface
    // is showing, so it rides the transition preview player exactly
    // like the source player. [activeArFilterId] stays in the
    // signature for call-site compatibility and is ignored.
    if (coverText.isNotBlank()) return TransitionPreviewBlocker.COVER_TITLE
    if (hasSignature || hasGlobalStickers || hasGlobalDrawings) return TransitionPreviewBlocker.GLOBAL_OVERLAYS
    if (plan.transitions.any { !PackedTransitionGlEffect.supportsTransitionType(it.transition.type) }) {
        return TransitionPreviewBlocker.UNSUPPORTED_TRANSITION_TYPE
    }
    return null
}

/**
 * One short, plain sentence for the preview banner. The limitation is real
 * (the transition does not play in preview in these cases) but the saved
 * transition is still rendered into the exported video, so say exactly that
 * and nothing technical.
 */
internal fun transitionPreviewBlockerMessage(blocker: TransitionPreviewBlocker): String = when (blocker) {
    TransitionPreviewBlocker.NON_VIDEO_MAIN_TRACK ->
        "With a photo in the timeline, the transition won't play in preview. It will still be in your exported video."
    TransitionPreviewBlocker.NON_REPRESENTABLE_SPEED_OR_FILTER ->
        "With this speed or filter, the transition won't play in preview. It will still be in your exported video."
    TransitionPreviewBlocker.BEFORE_AFTER_COMPARE ->
        "Compare is on, so the transition won't play in preview right now."
    TransitionPreviewBlocker.AR_FILTER ->
        "With the AR filter on, the transition won't play in preview. It will still be in your exported video."
    TransitionPreviewBlocker.COVER_TITLE ->
        "With a cover title on, the transition won't play in preview. It will still be in your exported video."
    TransitionPreviewBlocker.GLOBAL_OVERLAYS ->
        "With a signature, sticker or drawing on the video, the transition won't play in preview. It will still be in your exported video."
    TransitionPreviewBlocker.UNSUPPORTED_TRANSITION_TYPE ->
        "This transition can't play in preview. It will still be in your exported video."
}

/**
 * Banner text to show, or null to stay quiet. Before/after compare is a
 * deliberate, temporary user action whose effect is already obvious on
 * screen, so it gets no banner at all.
 */
internal fun transitionPreviewNoticeText(blocker: TransitionPreviewBlocker?): String? = when (blocker) {
    null, TransitionPreviewBlocker.BEFORE_AFTER_COMPARE -> null
    else -> transitionPreviewBlockerMessage(blocker)
}

/**
 * True when a ready transition preview has stopped advancing while the
 * user is playing. The first-frame timeout only guards the build; a
 * CompositionPlayer that stalls AFTER its first frame (long source,
 * second decoder starved at the junction) froze the whole preview
 * because the source player is paused while the transition player is
 * ready (Prince, 17 Dec 2026: DISS add karte hi video stuck).
 * The watchdog fails over to the source player, so playback continues
 * with a hard cut and the saved transition still exports.
 */
internal fun transitionPlaybackStalled(
    lastPositionMs: Long,
    positionMs: Long,
    // SystemClock.uptimeMillis() when positionMs last increased.
    lastAdvanceAtMs: Long,
    nowMs: Long,
    isPlaying: Boolean,
    ended: Boolean,
    thresholdMs: Long = 2_500L
): Boolean {
    if (!isPlaying || ended) return false
    if (positionMs > lastPositionMs) return false
    return nowMs - lastAdvanceAtMs >= thresholdMs
}


/**
 * What to do when the transition CompositionPlayer stalls mid-playback.
 *
 * The old watchdog tore the player down immediately on the first 2.5s stall
 * (transitionPlayer = null), which handed the clock back to the source
 * ExoPlayer. That player re-binds a fresh MediaItem at every junction, so the
 * failover itself produced the exact "black for a few seconds, then fine"
 * behaviour and could look like a stuck transition.
 *
 * RESEEK keeps the SAME multi-input player (and therefore the same GL surface
 * and packed compositor) and restarts its decoders at the current position.
 * Only repeated stalls on the same junction fall back to the source player.
 */
internal enum class TransitionStallRecovery { NONE, RESEEK, FAILOVER }

internal fun transitionStallRecovery(
    stalled: Boolean,
    consecutiveStalls: Int,
    maxReseeks: Int = 0,
): TransitionStallRecovery = when {
    !stalled -> TransitionStallRecovery.NONE
    consecutiveStalls <= maxReseeks -> TransitionStallRecovery.RESEEK
    else -> TransitionStallRecovery.FAILOVER
}

/**
 * Tracks playback stalls for a transition CompositionPlayer with bounded
 * failover semantics.
 *
 * Prince 18 Dec 2026: at a DISS junction the incoming decoder cold-starts,
 * MultipleInputVideoGraph waits for every input, no frame reaches
 * PackedTransitionGlEffect.drawFrame, SurfaceView stays black and the
 * player clock freezes. The old watchdog treated any 1ms creep as "advance",
 * never triggered, or reset its stall counter on tiny advances, causing
 * unbounded RESEEK loops that re-seek to the identical frozen position and
 * re-starve the graph.
 *
 * This tracker:
 * - Uses a 1.5s wall-clock threshold (not 2.5s) so the hang is detected
 *   before the user perceives it.
 * - Requires ≥ half real-time progress (advance*2 ≥ elapsed) to count as
 *   healthy; 1ms creeps every 250ms are correctly classified as stalls.
 * - Only a sustained healthy advance of 3s beyond the stall position clears
 *   the consecutive-stall counter. Tiny advances never reset it.
 * - Default maxReseeks = 0: the first confirmed stall triggers FAILOVER
 *   immediately (hard-cut to source player, clock keeps moving). Callers
 *   may override for explicit reseek policies.
 * - Reseek-to-same-position is removed: RESEEK decisions are treated as
 *   FAILOVER by the watchdog because seeking to the identical frozen
 *   timestamp flushes decoders into the same starved window.
 */
internal class TransitionStallTracker(
    private val thresholdMs: Long = 1_500L,
    private val healthyResetAdvanceMs: Long = 3_000L,
    private val maxReseeks: Int = 0,
) {
    private var windowStartPositionMs: Long? = null
    private var windowStartAtMs: Long? = null
    private var consecutiveStalls = 0
    private var stallPositionMs: Long? = null
    private var inStallEpisode = false

    fun onSample(
        positionMs: Long,
        nowMs: Long,
        isPlaying: Boolean,
        ended: Boolean
    ): TransitionStallRecovery {
        // First sample / after reset: record window start
        if (windowStartPositionMs == null) {
            windowStartPositionMs = positionMs
            windowStartAtMs = nowMs
            return TransitionStallRecovery.NONE
        }

        // Paused or ended: reset window to current sample, return NONE.
        // Do NOT reset consecutive stall count (pause/resume must not
        // forgive a stall episode; the watchdog recreates the tracker on
        // pause→play so the first stall after resume fails over immediately).
        if (!isPlaying || ended) {
            windowStartPositionMs = positionMs
            windowStartAtMs = nowMs
            return TransitionStallRecovery.NONE
        }

        // User seek backwards: reset window AND consecutive stall count.
        if (positionMs < windowStartPositionMs!!) {
            windowStartPositionMs = positionMs
            windowStartAtMs = nowMs
            consecutiveStalls = 0
            inStallEpisode = false
            stallPositionMs = null
            return TransitionStallRecovery.NONE
        }

        val elapsed = nowMs - windowStartAtMs!!
        val advance = positionMs - windowStartPositionMs!!

        if (elapsed < thresholdMs) {
            return TransitionStallRecovery.NONE
        }

        // Healthy: at least half real-time progress.
        if (advance * 2 >= elapsed) {
            // If we were in a stall episode and have made real progress
            // beyond the original stall position, clear the episode.
            if (inStallEpisode && stallPositionMs != null &&
                positionMs >= stallPositionMs!! + healthyResetAdvanceMs) {
                consecutiveStalls = 0
                inStallEpisode = false
                stallPositionMs = null
            }
            // Reset window to current sample.
            windowStartPositionMs = positionMs
            windowStartAtMs = nowMs
            return TransitionStallRecovery.NONE
        }

        // Stall: frozen or creeping below half real-time for ≥ thresholdMs.
        consecutiveStalls++
        if (!inStallEpisode) {
            stallPositionMs = positionMs
            inStallEpisode = true
        }
        // Reset window to current sample.
        windowStartPositionMs = positionMs
        windowStartAtMs = nowMs
        return transitionStallRecovery(
            stalled = true,
            consecutiveStalls = consecutiveStalls,
            maxReseeks = maxReseeks
        )
    }
}
