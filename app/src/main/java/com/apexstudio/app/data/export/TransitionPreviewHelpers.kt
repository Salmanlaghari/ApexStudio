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
    maxReseeks: Int = 2,
): TransitionStallRecovery = when {
    !stalled -> TransitionStallRecovery.NONE
    consecutiveStalls <= maxReseeks -> TransitionStallRecovery.RESEEK
    else -> TransitionStallRecovery.FAILOVER
}
