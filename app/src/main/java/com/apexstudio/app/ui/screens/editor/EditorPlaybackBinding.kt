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
    val startPositionMs = previewSourcePosition(clip, clips, projectPositionMs, transitionPlan)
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
) {
    val clip = transitionPlan?.entryAt(projectPositionMs)?.clip ?: timelinePreviewClip(clips, projectPositionMs)
    if (clip?.type != ClipType.VIDEO || player.currentMediaItem?.mediaId != clip.id) {
        player.pause()
        return
    }
    if (player.playbackState == Player.STATE_ENDED) {
        player.seekTo(previewSourcePosition(clip, clips, projectPositionMs, transitionPlan))
    }
    player.play()
}
