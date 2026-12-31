package com.apexstudio.app.domain.model.transform

import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip

/**
 * Persist a [FreeClipTransform] back onto a [MediaClip] using the clip's
 * existing, backwards compatible fields.
 *
 * MAIN track clips: the free transform is applied to the clip's transform at
 * [playheadMs]. Because the typed animation track stores position/scale/
 * rotation as ABSOLUTE values, the persisted values are the free transform's
 * absolute values at that time; when the clip has keyframes the gesture
 * updates the key near the playhead (auto-key semantics), otherwise the
 * base values are written. Both paths keep a single matrix.
 *
 * OVERLAY clips: the free transform is relative to the overlay's persisted
 * pipX/pipY/pipScale/pipRotationDeg, so the result is
 *   scale = pipScale * zoom (clamped to the export PiP range)
 *   rotation = pipRotationDeg + free rotation (wrapped)
 * and x/y replace pipX/pipY.
 *
 * Returns the same clip instance when nothing would change, so callers can
 * cheaply skip writes.
 */
fun persistFreeTransformToClip(
    clip: MediaClip,
    free: FreeClipTransform,
    playheadMs: Long
): MediaClip {
    val clamped = clampFreeTransform(free, 1f, 1f, 1f)
    if (clip.isOverlayLayerClip) {
        val target = freeToPersistedOverlay(
            clamped,
            pipX = clip.pipX,
            pipY = clip.pipY,
            pipScale = clip.pipScale,
            pipRotationDeg = clip.pipRotationDeg
        )
        val next = clip.copy(
            pipX = target.x ?: clip.pipX,
            pipY = target.y ?: clip.pipY,
            pipScale = target.scale ?: clip.pipScale,
            pipRotationDeg = target.rotationDeg ?: clip.pipRotationDeg
        )
        return if (next == clip) clip else next
    }
    // Main clip: keyframe track when present (absolute values at the playhead),
    // otherwise the legacy base values.
    val keyframes = clip.keyframes.keyframes
    val effective: AnimatedTransform =
        if (keyframes.isEmpty()) {
            AnimatedTransform(
                translateX = clamped.centerX,
                translateY = clamped.centerY,
                scale = clamped.zoom,
                rotationDeg = normalizeRotationDeg(clamped.rawRotationDeg),
                opacity = 1f
            )
        } else {
            val current = clip.keyframes.interpolateAt(playheadMs)
            AnimatedTransform(
                translateX = clamped.centerX,
                translateY = clamped.centerY,
                scale = clamped.zoom,
                rotationDeg = normalizeRotationDeg(clamped.rawRotationDeg),
                opacity = current.opacity,
                volume = current.volume,
                effectIntensity = current.effectIntensity,
                filterIntensity = current.filterIntensity,
                saturation = current.saturation
            )
        }
    val next = if (keyframes.isEmpty()) {
        clip.copy(
            // Main clips persist their base transform through the legacy
            // position/scale/rotation fields used by older projects.
            transform = clip.transform.copy(
                position = clip.transform.position.copy(x = effective.translateX, y = effective.translateY),
                scale = effective.scale,
                rotationDeg = effective.rotationDeg
            ),
            keyframes = clip.keyframes
        )
    } else {
        clip.copy(keyframes = clip.keyframes.withTransformAt(playheadMs, effective))
    }
    return if (next == clip) clip else next
}

/**
 * Replace the transform values at [timeMs] on the clip's keyframe track,
 * keeping every other keyframe untouched. The track stores ABSOLUTE values,
 * so the supplied [AnimatedTransform] is written verbatim.
 */
internal fun KeyframeTrack.withTransformAt(
    timeMs: Long,
    transform: AnimatedTransform
): KeyframeTrack {
    val keys = keyframes
    val index = keys.indexOfFirst { it.timeMs == timeMs }
    val updated = if (index >= 0) {
        keys.map { if (it.timeMs == timeMs) it.copy(
            translateX = transform.translateX,
            translateY = transform.translateY,
            scale = transform.scale,
            rotationDeg = transform.rotationDeg,
            opacity = transform.opacity
        ) else it }
    } else {
        (keys + com.apexstudio.app.domain.model.Keyframe(
            id = java.util.UUID.randomUUID().toString(),
            timeMs = timeMs,
            translateX = transform.translateX,
            translateY = transform.translateY,
            scale = transform.scale,
            rotationDeg = transform.rotationDeg,
            opacity = transform.opacity
        )).sortedBy { it.timeMs }
    }
    return KeyframeTrack(updated)
}