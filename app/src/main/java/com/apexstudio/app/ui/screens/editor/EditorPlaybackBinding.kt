package com.apexstudio.app.ui.screens.editor

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SpeedCurveMath

/** The source position that keeps the project clock continuous across a rebind. */
internal fun previewSourcePosition(
    clip: MediaClip,
    clips: List<MediaClip>,
    projectPositionMs: Long,
    transitionPlan: ProjectTransitionTimeline.Plan? = null,
): Long = transitionPlan?.sourceTimeAt(projectPositionMs)
    ?: ClipTimeMapping.sourceAtProjectTime(clips, clip, projectPositionMs)

/**
 * One atomic bind. The old sequence was
 *   setMediaItem -> prepare -> playbackParameters -> seekTo -> playWhenReady
 * i.e. the decoder was prepared at position 0 and only then seeked, which
 * produced an extra decoder restart / ~seconds-long black gap exactly at the
 * junction whenever the transition preview failed over to the source player.
 * Player.setMediaItem(item, startPositionMs) carries the start position into
 * prepare(), so there is exactly one decoder start and no intermediate black
 * frame at the cut point.
 *
 * "A new item must not inherit the preceding item's instantaneous speed-curve
 * rate" is preserved: playbackParameters is set after setMediaItem/prepare
 * (a media-item swap can reset player parameters), still with no seek.
 */
internal fun bindEditorPreviewItem(
    player: Player,
    item: MediaItem,
    clip: MediaClip,
    clips: List<MediaClip>,
    projectPositionMs: Long,
    playing: Boolean,
    transitionPlan: ProjectTransitionTimeline.Plan? = null,
) {
    // Never prepare past the clip's last presentable frame: ExoPlayer would
    // start in STATE_ENDED, render no frame and leave the preview black.
    val mediaEndMs = clip.durationMs.takeIf { it > 0L } ?: clip.trimEndMs
    val lastFrameMs = (minOf(clip.trimEndMs, mediaEndMs) - 1L).coerceAtLeast(0L)
    val startPositionMs = previewSourcePosition(clip, clips, projectPositionMs, transitionPlan)
        .coerceIn(0L, lastFrameMs)
    player.setMediaItem(item, startPositionMs)
    player.prepare()
    player.playbackParameters = PlaybackParameters(SpeedCurveMath.sanitizeConstantSpeed(clip.speedMultiplier))
    player.playWhenReady = playing
}

/** Never replay the previous source while a project seek is waiting for its new item binding. */
internal fun resumeEditorPreview(
    player: Player,
    clips: List<MediaClip>,
    projectPositionMs: Long,
    transitionPlan: ProjectTransitionTimeline.Plan? = null,
    alignToProjectPosition: Boolean = false,
) {
    val clip = transitionPlan?.entryAt(projectPositionMs)?.clip ?: timelinePreviewClip(clips, projectPositionMs)
    if (clip?.type != ClipType.VIDEO || player.currentMediaItem?.mediaId != clip.id) {
        player.pause()
        return
    }
    val target = previewSourcePosition(clip, clips, projectPositionMs, transitionPlan)
    if (alignToProjectPosition) {
        // ENDED must seek even inside tolerance: play() alone does not
        // restart an ended player (Kilo review, PR #536).
        if (kotlin.math.abs(player.currentPosition - target) > SOURCE_POSITION_RECONCILE_TOLERANCE_MS ||
            player.playbackState == Player.STATE_ENDED
        ) {
            player.seekTo(target)
        }
    } else if (player.playbackState == Player.STATE_ENDED) {
        player.seekTo(target)
    }
    player.play()
}

internal const val SOURCE_POSITION_RECONCILE_TOLERANCE_MS = 250L

/**
 * Bring the SOURCE player back to the LIVE project clock when the transition
 * CompositionPlayer is revealed (stall re-seek or failover).
 *
 * 19 Dec 2026 device regression (#534 / 98da9d7a): while
 * `transitionPreviewReady` was true the source ExoPlayer sat PAUSED at the
 * position where the composition took over. On reveal,
 * [resumeEditorPreview] only called `player.play()` when the media item
 * already matched — it never seeked. The main playback loop reads
 * `player.currentPosition` as the project clock, so the playhead jumped back
 * to that stale source position (or froze inside the junction) and the user
 * saw "video hung" right after the black frame. Returns false when a genuine
 * rebind is needed — LaunchedEffect(binding) owns that path.
 */
internal fun reconcileSourcePreviewPosition(
    player: Player,
    clips: List<MediaClip>,
    projectPositionMs: Long,
    playing: Boolean,
    transitionPlan: ProjectTransitionTimeline.Plan? = null,
): Boolean {
    val clip = transitionPlan?.entryAt(projectPositionMs)?.clip
        ?: timelinePreviewClip(clips, projectPositionMs)
    if (clip?.type != ClipType.VIDEO) return false
    if (player.currentMediaItem?.mediaId != clip.id) return false
    val target = previewSourcePosition(clip, clips, projectPositionMs, transitionPlan)
    if (kotlin.math.abs(player.currentPosition - target) >
        SOURCE_POSITION_RECONCILE_TOLERANCE_MS || player.playbackState == Player.STATE_ENDED
    ) {
        player.seekTo(target)
    }
    player.playWhenReady = playing
    return true
}
