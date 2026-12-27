package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MaskKeyframe
import com.apexstudio.app.domain.model.MaskModel
import com.apexstudio.app.domain.model.MaskPoint
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.VideoMask
import com.apexstudio.app.domain.model.resolveMaskAt
import kotlinx.coroutines.flow.update
import kotlin.math.abs

// ---------------------------------------------------------------------------
// Mask tool (CapCut-style shape masks on video clips).
// ---------------------------------------------------------------------------

/** Attach [mask] to a clip (replaces any existing mask). */
fun EditorViewModel.setClipMask(clipId: String, mask: VideoMask?) {
    updateClip(clipId) { it.copy(mask = mask) }
}

/** Update the clip's mask, or no-op when the clip has none. */
fun EditorViewModel.updateClipMask(
    clipId: String,
    persist: Boolean = true,
    transform: (VideoMask) -> VideoMask
) {
    updateClip(clipId, persist = persist) { clip ->
        val m = clip.mask ?: return@updateClip clip
        clip.copy(mask = transform(m))
    }
}

/** Remove the clip's mask entirely. */
fun EditorViewModel.clearClipMask(clipId: String) = setClipMask(clipId, null)

/** Drag the mask centre (persist=false during the gesture, true on release). */
fun EditorViewModel.setMaskCenter(
    clipId: String,
    x: Float,
    y: Float,
    persist: Boolean = true,
    atMs: Long? = null
) = updateClipMask(clipId, persist = persist) {
    it.updateMaskGeometryAt(atMs ?: livePlayheadMs()) { mask -> mask.withCenter(x, y) }
}

/** Resize the mask (persist=false during the gesture, true on release). */
fun EditorViewModel.setMaskSize(
    clipId: String,
    sx: Float,
    sy: Float,
    persist: Boolean = true,
    atMs: Long? = null
) = updateClipMask(clipId, persist = persist) {
    it.updateMaskGeometryAt(atMs ?: livePlayheadMs()) { mask -> mask.withSize(sx, sy) }
}

/**
 * Static masks edit their base geometry. An animated mask edits its resolved value
 * at the playhead, preserving surrounding keys and pinning other resolved properties.
 */
private fun VideoMask.updateMaskGeometryAt(
    playheadMs: Long,
    transform: (VideoMask) -> VideoMask
): VideoMask {
    if (maskKeyframes.isEmpty()) return transform(this).copy(presetId = null)
    val timeMs = playheadMs.coerceAtLeast(0L)
    val changed = transform(resolveMaskAt(timeMs))
    val existing = maskKeyframes.firstOrNull { it.timeMs == timeMs }
    val key = MaskKeyframe(
        id = existing?.id ?: "mask-$timeMs",
        timeMs = timeMs,
        centerX = changed.centerX,
        centerY = changed.centerY,
        sizeX = changed.sizeX,
        sizeY = changed.sizeY,
        rotationDeg = changed.rotationDeg,
        feather = changed.feather,
        opacity = changed.opacity,
        invert = changed.invert
    )
    return copy(
        maskKeyframes = (maskKeyframes.filterNot { it.timeMs == timeMs } + key).sortedBy { it.timeMs },
        presetId = null
    )
}

/**
 * Capture a pen region from frame-normalized points. [MaskModel.capturePen]
 * validates and normalizes the path first, so an incomplete gesture fails
 * loudly instead of becoming an empty export polygon.
 */
fun EditorViewModel.captureMaskPen(
    clipId: String,
    framePoints: List<MaskPoint>,
    frameWidth: Float,
    frameHeight: Float,
    persist: Boolean = true
) {
    val capture = MaskModel.capturePen(framePoints, frameWidth, frameHeight)
    updateClip(clipId, persist = persist) { clip ->
        val current = clip.mask ?: MaskModel.defaultForShape(MaskShape.DRAW)
        clip.copy(mask = current.copy(
            shape = MaskShape.DRAW,
            centerX = capture.centerX,
            centerY = capture.centerY,
            sizeX = capture.sizeX,
            sizeY = capture.sizeY,
            drawPoints = capture.points,
            presetId = null
        ))
    }
}

// ---------------------------------------------------------------------------
// Text keyframes — CapCut behaviour.
// ---------------------------------------------------------------------------

/**
 * Move a text overlay to an absolute position, honouring keyframes
 * CapCut-style (see [transformTextOverlayAtPlayhead]). Kept as the
 * position-only entry point for existing callers/tests.
 */
fun EditorViewModel.moveTextOverlayAtPlayhead(
    clipId: String,
    overlayId: String,
    newX: Float,
    newY: Float
) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val overlay = clip.textOverlays.firstOrNull { it.id == overlayId } ?: return
    val kf = overlay.keyframes.interpolateAt(livePlayheadMs())
    transformTextOverlayAtPlayhead(
        clipId = clipId,
        overlayId = overlayId,
        newX = newX,
        newY = newY,
        newSizeScale = overlay.sizeScale * kf.scale,
        newRotationDeg = overlay.rotationDeg + kf.rotationDeg,
        persist = true
    )
}

/**
 * Apply one on-canvas text-box transform (drag / pinch / corner
 * resize / rotate handle) as a single atomic model update.
 *
 * [newX]/[newY]/[newSizeScale]/[newRotationDeg] are the EFFECTIVE
 * values the user sees at the playhead (base fields composed with
 * keyframe interpolation), centre-anchored in frame fractions.
 * With no keyframes the base fields move directly. With keyframes
 * the gesture writes a keyframe at the playhead (updating the
 * nearest one within 150 ms, else adding one) whose offsets compose
 * back to exactly the effective values — so the text animates
 * between keyframes and never pops on release. A brand-new keyframe
 * pins the currently-interpolated opacity, so a position/scale/
 * rotation gesture cannot change how visible the text is.
 *
 * Call with persist=false on every gesture move (live preview, no
 * disk write — persisting per move event was the old drag lag) and
 * once with persist=true when the gesture ends.
 */
fun EditorViewModel.transformTextOverlayAtPlayhead(
    clipId: String,
    overlayId: String,
    newX: Float,
    newY: Float,
    newSizeScale: Float,
    newRotationDeg: Float,
    persist: Boolean
) {
    val math = com.apexstudio.app.data.text.TextBoxTransformMath
    val cx = newX.coerceIn(math.MIN_ANCHOR, math.MAX_ANCHOR)
    val cy = newY.coerceIn(math.MIN_ANCHOR, math.MAX_ANCHOR)
    val scale = math.clampScale(newSizeScale)
    val rotation = math.normalizeDeg(newRotationDeg)
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val overlay = clip.textOverlays.firstOrNull { it.id == overlayId } ?: return
    if (overlay.keyframes.keyframes.isEmpty()) {
        if (overlay.x == cx && overlay.y == cy &&
            overlay.sizeScale == scale && overlay.rotationDeg == rotation
        ) {
            if (persist) {
                if (previewTransformUndoArmed) persistProject()
                disarmPreviewTransformUndo()
            }
            return
        }
        armPreviewTransformUndo()
        updateTextOverlay(clipId, overlayId, persist = persist) {
            it.copy(x = cx, y = cy, sizeScale = scale, rotationDeg = rotation)
        }
        if (persist) disarmPreviewTransformUndo()
        return
    }
    val playheadMs = livePlayheadMs()
    armPreviewTransformUndo()
    updateTextOverlay(clipId, overlayId, persist = persist) { ov ->
        val kfs = ov.keyframes.keyframes
        val near = kfs.minByOrNull { abs(it.timeMs - playheadMs) }
        // Offsets that compose with the base fields back to the
        // effective values the finger produced.
        val translateX = cx - ov.x
        val translateY = cy - ov.y
        val kfScale = if (ov.sizeScale != 0f) scale / ov.sizeScale else 1f
        val kfRotation = math.normalizeDeg(rotation - ov.rotationDeg)
        val updated = if (near != null && abs(near.timeMs - playheadMs) <= 150L) {
            kfs.map {
                if (it.id == near.id) it.copy(
                    translateX = translateX,
                    translateY = translateY,
                    scale = kfScale,
                    rotationDeg = kfRotation
                ) else it
            }
        } else {
            kfs + Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = playheadMs,
                translateX = translateX,
                translateY = translateY,
                scale = kfScale,
                rotationDeg = kfRotation,
                opacity = ov.keyframes.interpolateAt(playheadMs).opacity,
                // Gesture-created keys ease smoothly between positions.
                curve = KeyframeCurve.BEZIER
            )
        }
        ov.copy(keyframes = KeyframeTrack(updated).sorted())
    }
    if (persist) disarmPreviewTransformUndo()
}

private fun clampTextKeyframeTime(
    overlay: com.apexstudio.app.domain.model.TextOverlay,
    projectDurationMs: Long,
    timeMs: Long
): Long {
    val maxDur = projectDurationMs.coerceAtLeast(0L)
    return if (overlay.endMs > overlay.startMs) {
        timeMs.coerceIn(overlay.startMs.coerceAtLeast(0L), overlay.endMs.coerceAtLeast(overlay.startMs))
    } else {
        timeMs.coerceIn(0L, maxDur)
    }
}

/** Add a keyframe at [atMs] capturing the current interpolated transform on [TextOverlay.keyframes]. */
fun EditorViewModel.addTextKeyframeAt(clipId: String, overlayId: String, atMs: Long) {
    val project = _state.value.project ?: return
    val owner = project.clips.firstOrNull { it.id == clipId } ?: return
    val overlay = owner.textOverlays.firstOrNull { it.id == overlayId } ?: return
    val playheadMs = clampTextKeyframeTime(overlay, project.durationMs, atMs)
    val sampled = overlay.keyframes.interpolateAt(playheadMs)
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        // If a keyframe already sits at the clamped time, update it in place
        // instead of appending a duplicate timestamp (Kilo SUGGESTION on #618).
        val existing = ov.keyframes.keyframes.firstOrNull { it.timeMs == playheadMs }
        val keys = if (existing != null) {
            ov.keyframes.keyframes.map { it ->
                if (it.id == existing.id) existing.copy(
                    translateX = sampled.translateX,
                    translateY = sampled.translateY,
                    scale = sampled.scale,
                    rotationDeg = sampled.rotationDeg,
                    opacity = sampled.opacity,
                    curve = KeyframeCurve.LINEAR
                ) else it
            }
        } else {
            ov.keyframes.keyframes + Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = playheadMs,
                translateX = sampled.translateX,
                translateY = sampled.translateY,
                scale = sampled.scale,
                rotationDeg = sampled.rotationDeg,
                opacity = sampled.opacity,
                curve = KeyframeCurve.LINEAR
            )
        }
        ov.copy(keyframes = KeyframeTrack(keys).sorted())
    }
}

/** CapCut auto-key for one text parameter at [timeMs]: update nearest within 150ms, else insert. No-op if empty. */
fun EditorViewModel.upsertTextKeyframeParam(
    clipId: String,
    overlayId: String,
    timeMs: Long,
    param: KeyframeParam,
    value: Float
) {
    if (!value.isFinite()) return
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    val track = overlay.keyframes
    if (track.keyframes.isEmpty()) return
    val playheadMs = clampTextKeyframeTime(overlay, project.durationMs, timeMs)
    val near = track.keyframes.minByOrNull { abs(it.timeMs - playheadMs) }
    val targetTime = if (near != null && abs(near.timeMs - playheadMs) <= 150L) near.timeMs else playheadMs
    val insertNew = targetTime == playheadMs && track.keyframes.none { it.timeMs == playheadMs }
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        val base = ov.keyframes.interpolateAt(playheadMs)
        val withKey = if (insertNew) {
            ov.keyframes.keyframes + Keyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = playheadMs,
                translateX = base.translateX,
                translateY = base.translateY,
                scale = base.scale,
                rotationDeg = base.rotationDeg,
                opacity = base.opacity,
                curve = KeyframeCurve.LINEAR
            )
        } else ov.keyframes.keyframes
        ov.copy(
            keyframes = KeyframeTrack(
                withKey.map { if (it.timeMs == targetTime) KeyframeRuntime.withParam(it, param, value) else it }
            ).sorted()
        )
    }
}

/** Replace [keyframeId] on a text overlay; clamps time to overlay range and preserves sibling keyframes. */
fun EditorViewModel.updateTextKeyframe(
    clipId: String,
    overlayId: String,
    keyframeId: String,
    transform: (Keyframe) -> Keyframe
) {
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    val prior = overlay.keyframes.keyframes.firstOrNull { it.id == keyframeId } ?: return
    val raw = transform(prior)
    val changed = raw.copy(timeMs = clampTextKeyframeTime(overlay, project.durationMs, raw.timeMs))
    if (changed == prior) return
    // Reject a time move that collides with another keyframe at the same
    // timestamp (Kilo SUGGESTION on #618): duplicate timeMs makes
    // KeyframeTrack.interpolateAt resolve ambiguously.
    if (changed.timeMs != prior.timeMs &&
        overlay.keyframes.keyframes.any { it.id != keyframeId && it.timeMs == changed.timeMs }
    ) return
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        ov.copy(
            keyframes = KeyframeTrack(
                ov.keyframes.keyframes.map { if (it.id == keyframeId) changed else it }
            ).sorted()
        )
    }
}

/** Remove [keyframeId] from a text overlay. Deleting the last keyframe leaves static base fields intact. */
fun EditorViewModel.removeTextKeyframe(clipId: String, overlayId: String, keyframeId: String) {
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    if (overlay.keyframes.keyframes.none { it.id == keyframeId }) return
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        ov.copy(
            keyframes = KeyframeTrack(ov.keyframes.keyframes.filter { it.id != keyframeId }).sorted()
        )
    }
}

/** Remove every keyframe from a text overlay (leaves static base values intact). */
fun EditorViewModel.clearTextKeyframes(clipId: String, overlayId: String) {
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    if (overlay.keyframes.keyframes.isEmpty()) return
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        ov.copy(keyframes = KeyframeTrack())
    }
}

/** Paste [source] as a text-overlay keyframe at [timeMs], replacing an exact-time collision. */
fun EditorViewModel.pasteTextKeyframe(
    clipId: String,
    overlayId: String,
    source: Keyframe,
    timeMs: Long
) {
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    val targetTime = clampTextKeyframeTime(overlay, project.durationMs, timeMs)
    val pinned = source.copy(timeMs = targetTime)
    pushUndo()
    updateTextOverlay(clipId, overlayId) { ov ->
        val keys = ov.keyframes.keyframes
        val updated = if (keys.any { it.timeMs == targetTime }) {
            keys.map { if (it.timeMs == targetTime) pinned else it }
        } else keys + pinned
        ov.copy(keyframes = KeyframeTrack(updated).sorted())
    }
}

/** Preview a curve change on a text-overlay keyframe without persisting. */
fun EditorViewModel.previewTextKeyframeCurve(
    clipId: String,
    overlayId: String,
    keyframe: Keyframe
) {
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    val clamped = keyframe.copy(timeMs = clampTextKeyframeTime(overlay, project.durationMs, keyframe.timeMs))
    updateTextOverlay(clipId, overlayId, persist = false) { ov ->
        ov.copy(keyframes = KeyframeTrack(
            ov.keyframes.keyframes.map { if (it.id == clamped.id) clamped else it }
        ).sorted())
    }
}

/**
 * Commit a curve-editor change on a text keyframe as one undoable edit.
 * The live preview is restored to the pre-drag key first, so the undo
 * snapshot holds the original curve instead of the already-previewed one.
 */
fun EditorViewModel.commitTextKeyframeCurve(
    clipId: String,
    overlayId: String,
    originalKeyframe: Keyframe,
    editedKeyframe: Keyframe
) {
    if (originalKeyframe == editedKeyframe) return
    val project = _state.value.project ?: return
    val overlay = project.clips.firstOrNull { it.id == clipId }
        ?.textOverlays?.firstOrNull { it.id == overlayId } ?: return
    val original = originalKeyframe.copy(
        timeMs = clampTextKeyframeTime(overlay, project.durationMs, originalKeyframe.timeMs)
    )
    val edited = editedKeyframe.copy(
        timeMs = clampTextKeyframeTime(overlay, project.durationMs, editedKeyframe.timeMs)
    )
    if (original == edited) return
    previewTextKeyframeCurve(clipId, overlayId, original)
    updateTextKeyframe(clipId, overlayId, original.id) { edited }
}
