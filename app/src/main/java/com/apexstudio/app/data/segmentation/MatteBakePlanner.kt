package com.apexstudio.app.data.segmentation

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/**
 * Decides which clips the matte export bake (PR-B) must process.
 *
 * Scope is exactly the preview's scope (PR-A): background removal
 * exists only for main-track VIDEO clips. IMAGE and overlay clips
 * with a stale enabled flag are ignored here just as the preview
 * ignores them, and a hidden main track needs no bake because
 * whole-project export blocks on it separately.
 *
 * Pure Kotlin — JVM-tested.
 */
object MatteBakePlanner {

    /**
     * True when [clip] needs the matte bake at all: background
     * removal OR a body effect (same matte, same scope — main-track
     * VIDEO only, exactly the preview overlay's scope).
     */
    fun isEligible(clip: MediaClip): Boolean =
        (clip.backgroundRemoval.enabled || clip.bodyEffect.isEnabled) &&
            clip.type == ClipType.VIDEO &&
            clip.trackIndex == 0

    /**
     * Clips to bake before a whole-project export, in timeline
     * order. [hiddenVideoLayers] mirrors the preflight's visibility
     * rule: clips on a hidden layer are not visible in the export.
     */
    fun clipsToBakeForProject(
        clips: List<MediaClip>,
        hiddenVideoLayers: Set<Int> = emptySet()
    ): List<MediaClip> = clips.filter { isEligible(it) && it.trackIndex !in hiddenVideoLayers }

    /** The single clip to bake before a selected-clip export, or null. */
    fun clipToBakeForSelected(selected: MediaClip?): MediaClip? =
        selected?.takeIf { isEligible(it) }
}
