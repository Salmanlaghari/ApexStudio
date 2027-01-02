package com.apexstudio.app.data.export

import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.data.gl.TransitionWindowMath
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

/**
 * The clip's real, usable source range. Older project JSON and a few import
 * paths leave trimEndMs at 0 (or beyond the real media duration); treating
 * that literally made every bounded transition sample null, which showed a
 * black, empty preview panel (Prince, 2 Jan 2027). Same effective-range rule
 * the transition resolver and the live preview already use.
 */
internal fun effectiveSourceRangeMs(clip: MediaClip): Pair<Long, Long> {
    val start = clip.trimStartMs.coerceAtLeast(0L)
    val declaredEnd = when {
        clip.trimEndMs == Long.MAX_VALUE && clip.durationMs > 0L -> clip.durationMs
        clip.trimEndMs > 0L -> clip.trimEndMs
        clip.durationMs > 0L -> clip.durationMs
        else -> clip.trimEndMs
    }
    val end = if (clip.durationMs > 0L) minOf(declaredEnd, clip.durationMs) else declaredEnd
    return start to end.coerceAtLeast(start)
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
    val (fromTrimStart, fromTrimEnd) = effectiveSourceRangeMs(fromClip)
    val (toTrimStart, toTrimEnd) = effectiveSourceRangeMs(toClip)
    val fromAvailable = (fromTrimEnd - fromTrimStart).coerceAtLeast(0L)
    val toAvailable = (toTrimEnd - toTrimStart).coerceAtLeast(0L)
    // Never plan past half of either clip's real footage, and never below the
    // resolver's own floor: the window must contain decodable frames from
    // BOTH clips, otherwise the honest answer is "no real sample" and the
    // picker shows its visible demo pair instead of a black panel.
    val valid = minOf(
        requested,
        fromAvailable / 2L,
        toAvailable / 2L,
        TransitionWindowMath.MAX_DURATION_MS
    )
    if (valid <= 0L) return null
    val boundedFrom = fromClip.copy(trimStartMs = fromTrimStart, trimEndMs = fromTrimEnd)
    val boundedTo = toClip.copy(trimStartMs = toTrimStart, trimEndMs = toTrimEnd)
    val fromStart = (fromTrimEnd - valid * 2L).coerceAtLeast(fromTrimStart)
    val toEnd = (toTrimStart + valid * 2L).coerceAtMost(toTrimEnd)
    val from = boundedFrom.copy(trimStartMs = fromStart)
    val to = boundedTo.copy(trimEndMs = toEnd)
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
    thresholdMs: Long = 1_200L
): Boolean {
    if (!isPlaying || ended) return false
    if (positionMs > lastPositionMs) return false
    return nowMs - lastAdvanceAtMs >= thresholdMs
}


/**
 * What to do when the transition CompositionPlayer stalls mid-playback.
 *
 * The earlier RESEEK policy was the actual hang (19 Dec 2026 regression):
 * it called `player.seekTo(positionMs)` — the SAME position — which Media3
 * treats as a no-op, so the starved multi-input graph never restarted; then
 * it reset `lastAdvanceAtMs`, granting a fresh 2.5s freeze per attempt. Three
 * attempts plus the 4s auto-retry rebuild loop meant ~35s of black/hung
 * video, with the source TextureView hidden (alpha 0) the whole time.
 *
 * Policy now: exactly ONE bounded re-seek attempt (with a forward nudge so
 * the seek is real), while the source surface is revealed immediately so
 * playback never freezes. Anything beyond that fails over and LATCHES the
 * failure for the session — no rebuild/stall/rebuild loop.
 */
internal enum class TransitionStallRecovery { NONE, RESEEK, FAILOVER }

internal const val TRANSITION_RESEEK_NUDGE_MS = 250L
internal const val TRANSITION_RECOVERY_GRACE_MS = 900L
internal const val TRANSITION_RECOVERY_MIN_ADVANCE_MS = 100L
/** A seek jump is not playback; require this much wall time with a moving clock. */
internal const val TRANSITION_RECOVERY_MIN_SUSTAIN_MS = 350L

/** A real seek: same-position seeks do not restart a starved decoder chain. */
internal fun transitionReseekTargetMs(
    positionMs: Long,
    nudgeMs: Long = TRANSITION_RESEEK_NUDGE_MS
): Long = if (positionMs < 0) 0L else (positionMs + nudgeMs).coerceAtLeast(0L)

/**
 * True only once the clock has advanced PAST the re-seek TARGET.
 *
 * 19 Dec 2026 device regression (#534 / 98da9d7a): the watchdog passed
 * `recoveryBaseMs = stalledPositionMs`, then immediately called
 * `player.seekTo(stalled + 250)`. Media3 reports `currentPosition = seek
 * target` on the very next 250ms sample, so the old
 * `positionMs - stalledPositionMs >= 100` returned TRUE on a pure seek jump
 * — no decoded frame, no real playback. It set `transitionPreviewReady =
 * true` again, hid the source TextureView and restored the black
 * CompositionPlayer SurfaceView: the exact "same to same" black/hang loop.
 * Base must be the seek target, and the advance must be sustained.
 */
internal fun transitionRecoverySucceeded(
    seekTargetMs: Long,
    positionMs: Long,
    minAdvanceMs: Long = TRANSITION_RECOVERY_MIN_ADVANCE_MS
): Boolean = positionMs - seekTargetMs >= minAdvanceMs

/** Recovery needs both a real advance past the seek target AND wall-clock dwell. */
internal fun transitionRecoverySustained(
    seekTargetMs: Long,
    positionMs: Long,
    recoveryStartedAtMs: Long,
    nowMs: Long,
    minAdvanceMs: Long = TRANSITION_RECOVERY_MIN_ADVANCE_MS,
    minSustainMs: Long = TRANSITION_RECOVERY_MIN_SUSTAIN_MS,
): Boolean = transitionRecoverySucceeded(seekTargetMs, positionMs, minAdvanceMs) &&
    nowMs - recoveryStartedAtMs >= minSustainMs

/** Bounded grace for the single attempt; no infinite "wait another threshold". */
internal fun transitionRecoveryExpired(
    recoveryStartedAtMs: Long,
    nowMs: Long,
    graceMs: Long = TRANSITION_RECOVERY_GRACE_MS
): Boolean = nowMs - recoveryStartedAtMs >= graceMs

/**
 * Stall-recovery policy for a transition CompositionPlayer stall.
 *
 * A same-position seek is a Media3 no-op: it never restarts a starved
 * multi-input decoder chain, so the old "re-seek to the identical frozen
 * timestamp" policy just granted repeated freezes. This policy allows
 * exactly one bounded re-seek (stall position + 250ms nudge) while the
 * source surface is revealed so playback never freezes; the watchdog
 * confirms forward progress with transitionRecoverySucceeded and bounds
 * the attempt with transitionRecoveryExpired. A second confirmed stall
 * triggers FAILOVER and latches the failure for the session — no
 * rebuild/stall/rebuild loop.
 */
internal fun transitionStallRecovery(
    stalled: Boolean,
    consecutiveStalls: Int,
    maxReseeks: Int = 1,
): TransitionStallRecovery = when {
    !stalled -> TransitionStallRecovery.NONE
    consecutiveStalls <= maxReseeks -> TransitionStallRecovery.RESEEK
    else -> TransitionStallRecovery.FAILOVER
}

/** Once a session latches the failure, do not rebuild the composition again. */
internal fun transitionRetryBudgetExhausted(retryCount: Int, maxRetries: Int = 3): Boolean =
    retryCount >= maxRetries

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
 * - Uses a 1.2s wall-clock threshold so the hang is detected before the
 *   user perceives it.
 * - Requires ≥ half real-time progress (advance*2 ≥ elapsed) to count as
 *   healthy; 1ms creeps every 250ms are correctly classified as stalls.
 * - Only a sustained healthy advance of 3s beyond the stall position clears
 *   the consecutive-stall counter. Tiny advances never reset it.
 * - Default maxReseeks = 1: exactly one bounded forward-nudge reseek
 *   (stall position + 250ms) is attempted on the first confirmed stall;
 *   a second confirmed stall triggers FAILOVER (hard-cut to the source
 *   player, clock keeps moving).
 * - RESEEK targets stallPositionMs + 250ms so the seek is real; a
 *   same-position seek is a Media3 no-op and never restarts a starved
 *   decoder graph.
 */
internal class TransitionStallTracker(
    private val thresholdMs: Long = 1_200L,
    private val healthyResetAdvanceMs: Long = 3_000L,
    private val maxReseeks: Int = 1,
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

    /** Clears the stall-detection window only; preserves consecutiveStalls and the
     * stall episode. Used during source-surface reveal/recovery so the reveal's
     * elapsed time cannot trigger a false second stall, and the first
     * post-recovery sample starts a fresh window. */
    fun resetWindow() {
        windowStartPositionMs = null
        windowStartAtMs = null
    }
}
