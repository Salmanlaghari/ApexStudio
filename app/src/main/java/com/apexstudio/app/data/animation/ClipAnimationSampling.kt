package com.apexstudio.app.data.animation

import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.ClipAnimationSettings

/**
 * Pure sampler for fixed-preset clip animations on OVERLAY (PiP) clips.
 *
 * The main-track render path samples presets through
 * `KeyframeAnimationEffect`'s shader program, which needs a
 * `SharedVideoClip`. PiP overlays never pass through that path — the
 * preview resolves their transform in Compose
 * (`PipOverlayCanvas.effectiveOverlayTransform`) and the export in
 * `PipOverlayGlEffect.effectiveOverlayTransformAt` — so before this
 * helper existed, a clip animation applied to an overlay was persisted
 * but silently never rendered on either side.
 *
 * This sampler mirrors `KeyframeShaderProgram.sampleClipAnimation`
 * exactly: it materialises the same sub-tracks via
 * [ClipAnimationPresets.createSubTracks] and returns the interpolated
 * transform when [timeMs] is inside a preset window, else null (the
 * preset contributes identity outside its windows). Both PiP paths
 * compose the result over the keyframe/static transform with the same
 * rules as `KeyframeShaderProgram.composeClipAnimation` (translations
 * add, scale multiplies, rotation adds, opacity multiplies), so
 * preview and export stay in lockstep.
 *
 * Window: [clipStartMs]..[clipEndMs] are the overlay's timeline edges
 * (project-global time, the same clock the sub-tracks are built on).
 */
object ClipAnimationSampling {

    fun sample(
        settings: ClipAnimationSettings?,
        clipStartMs: Long,
        clipEndMs: Long,
        timeMs: Long
    ): AnimatedTransform? {
        val s = settings?.takeIf { it.hasAnyPreset } ?: return null
        val subTracks = ClipAnimationPresets.createSubTracks(s, clipStartMs, clipEndMs)
        for ((track, window) in subTracks) {
            if (timeMs in window) return track.interpolateAt(timeMs)
        }
        return null
    }
}
