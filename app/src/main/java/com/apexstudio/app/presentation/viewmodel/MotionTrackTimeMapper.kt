package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.export.ProjectCompositionTimeline
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.StickerOverlay

/**
 * Pure time/clip resolution for motion tracking. All tracking math happens in the owning
 * clip's output-local clock (ms since the clip starts on the composition timeline); this
 * mapper converts the user's anchor (a project-clock playhead position) and the sticker's
 * window into that clock, and reports the offset that converts output-local sample times
 * back into the sticker's own keyframe clock:
 *  - project stickers: keyframe clock = project clock → offset = clip timeline start.
 *  - clip-attached stickers: keyframe clock = clip-output-local → offset = 0.
 */
object MotionTrackTimeMapper {

    const val MIN_RANGE_MS = 300L

    internal data class Resolved(
        val clip: MediaClip,
        val entry: ProjectCompositionTimeline.Entry,
        val clipTimelineStartMs: Long,
        /** Tracking range in clip-output-local ms; starts at the anchor (tap) time. */
        val rangeStartOutputMs: Long,
        val rangeEndOutputMs: Long,
        /** Add to an output-local sample time to get the sticker-clock keyframe time. */
        val stickerClockOffsetMs: Long,
        val clipAttached: Boolean,
    )

    internal sealed interface Result {
        data class Ok(val resolved: Resolved) : Result
        data class Refused(val reason: String) : Result
    }

    internal fun resolve(project: Project, sticker: StickerOverlay, anchorProjectMs: Long): Result {
        val entries = ProjectCompositionTimeline.build(project.clips).entries
            .filter { it.clip.type == ClipType.VIDEO && it.durationMs > 0L }
        if (entries.isEmpty()) return Result.Refused("Add a video clip first.")

        val ownerClipId = project.clips.firstOrNull { clip ->
            clip.stickers.any { it.id == sticker.id }
        }?.id
        val isProjectSticker = project.stickers.any { it.id == sticker.id }
        if (ownerClipId == null && !isProjectSticker) {
            return Result.Refused("That sticker could not be found.")
        }

        val anchorEntry = entries.firstOrNull { entry ->
            anchorProjectMs >= entry.timelineStartMs && anchorProjectMs < entry.timelineEndMs
        } ?: return Result.Refused("Move the playhead over the video, then tap Track again.")

        if (ownerClipId != null && ownerClipId != anchorEntry.clip.id) {
            return Result.Refused("This sticker belongs to another clip. Move the playhead onto its clip first.")
        }
        val clipAttached = ownerClipId != null

        // Sticker window in project time.
        val entry = anchorEntry
        val stickerStartProject: Long
        val stickerEndProject: Long
        if (clipAttached) {
            stickerStartProject = entry.timelineStartMs + sticker.startMs.coerceAtLeast(0L)
            stickerEndProject = if (sticker.endMs == Long.MAX_VALUE) {
                entry.timelineEndMs
            } else {
                entry.timelineStartMs + sticker.endMs
            }
        } else {
            stickerStartProject = sticker.startMs.coerceAtLeast(0L)
            stickerEndProject = if (sticker.endMs == Long.MAX_VALUE) {
                project.durationMs.coerceAtLeast(entry.timelineEndMs)
            } else {
                sticker.endMs
            }
        }

        val rangeStartProject = maxOf(stickerStartProject, entry.timelineStartMs, anchorProjectMs)
        val rangeEndProject = minOf(stickerEndProject, entry.timelineEndMs)
        if (rangeEndProject - rangeStartProject < MIN_RANGE_MS) {
            return Result.Refused("The sticker needs at least a moment of video after the playhead to track.")
        }

        return Result.Ok(
            Resolved(
                clip = entry.clip,
                entry = entry,
                clipTimelineStartMs = entry.timelineStartMs,
                rangeStartOutputMs = rangeStartProject - entry.timelineStartMs,
                rangeEndOutputMs = rangeEndProject - entry.timelineStartMs,
                stickerClockOffsetMs = if (clipAttached) 0L else entry.timelineStartMs,
                clipAttached = clipAttached,
            )
        )
    }
}
