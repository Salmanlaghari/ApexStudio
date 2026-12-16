package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.DashMagnifier
import com.apexstudio.app.domain.model.WorkspaceEffect
import kotlinx.coroutines.flow.update

/**
 * Dash Magnifier timeline-segment editing: tap-to-edit selection, lane
 * trim/move, and the Adjust inspector's manual controls.
 *
 * The segment is a ranged [WorkspaceEffect] row on its clip (see
 * [DashMagnifier]); every write here goes through the same clip model the
 * shared preview/export shader reads, so preview and export stay equal.
 * Slider drags call [beginDashMagnifierEdit] once (one undo step per
 * gesture) and [updateDashMagnifier] per tick (live preview, autosave).
 */

/** Tap on the purple segment: select it and open its Adjust inspector. */
fun EditorViewModel.selectDashMagnifier(clipId: String, effectIndex: Int) {
    _state.update { state ->
        val clip = state.project?.clips?.firstOrNull { it.id == clipId }
        val effect = clip?.workspaceEffects?.getOrNull(effectIndex)
        if (clip == null || effect == null || !DashMagnifier.isDash(effect)) {
            state
        } else {
            state.clearedItemSelection().copy(
                selectedClipId = clipId,
                selectedDashClipId = clipId,
                selectedDashEffectIndex = effectIndex,
                dashInspectorOpen = true
            )
        }
    }
}

/** Close the inspector sheet; the segment stays selected on the lane. */
fun EditorViewModel.closeDashMagnifierInspector() = _state.update {
    it.copy(dashInspectorOpen = false)
}

/** One undo snapshot for a whole slider/trim gesture. */
fun EditorViewModel.beginDashMagnifierEdit() = pushUndo()

/**
 * Apply [transform] to one dash row. Invalid results (wrong id, range
 * outside the clip, non-finite controls) are rejected by clamping the
 * range and the four controls instead of being stored.
 */
fun EditorViewModel.updateDashMagnifier(
    clipId: String,
    effectIndex: Int,
    transform: (WorkspaceEffect) -> WorkspaceEffect
) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val current = clip.workspaceEffects.getOrNull(effectIndex) ?: return
    if (!DashMagnifier.isDash(current)) return
    val next = transform(current)
    if (!DashMagnifier.isDash(next)) return
    val (startMs, endMs) = DashMagnifier.clampRange(clip, next.startMs, next.endMs)
    val sanitized = next.copy(
        startMs = startMs,
        endMs = endMs,
        intensity = next.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
        dashFactor = next.dashFactor.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: DashMagnifier.DEFAULT_FACTOR,
        dashVertical = next.dashVertical.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: DashMagnifier.DEFAULT_VERTICAL,
        dashHorizontal = next.dashHorizontal.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: DashMagnifier.DEFAULT_HORIZONTAL,
        dashBlur = next.dashBlur.takeIf { it.isFinite() }?.coerceIn(0f, 1f)
            ?: DashMagnifier.DEFAULT_BLUR
    )
    if (sanitized == current) return
    updateClip(clipId) { owner ->
        owner.copy(
            workspaceEffects = owner.workspaceEffects.mapIndexed { index, effect ->
                if (index == effectIndex) sanitized else effect
            }
        )
    }
}

/** Lane edge-trim: new source-clock range, clamped inside the clip trim. */
fun EditorViewModel.trimDashMagnifier(
    clipId: String,
    effectIndex: Int,
    startMs: Long,
    endMs: Long
) {
    beginDashMagnifierEdit()
    updateDashMagnifier(clipId, effectIndex) { it.copy(startMs = startMs, endMs = endMs) }
}

/** Lane body-drag: shift the segment, keeping its length. */
fun EditorViewModel.moveDashMagnifier(
    clipId: String,
    effectIndex: Int,
    deltaSourceMs: Long
) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val effect = clip.workspaceEffects.getOrNull(effectIndex) ?: return
    if (!DashMagnifier.isDash(effect) || deltaSourceMs == 0L) return
    val (startMs, endMs) = DashMagnifier.movedRange(clip, effect, deltaSourceMs)
    beginDashMagnifierEdit()
    updateDashMagnifier(clipId, effectIndex) { it.copy(startMs = startMs, endMs = endMs) }
}

/** Remove the segment row; selection/inspector close with it. */
fun EditorViewModel.deleteDashMagnifier(clipId: String, effectIndex: Int) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val effect = clip.workspaceEffects.getOrNull(effectIndex) ?: return
    if (!DashMagnifier.isDash(effect)) return
    beginDashMagnifierEdit()
    _state.update { state ->
        if (state.selectedDashClipId == clipId) {
            state.copy(
                selectedDashClipId = null,
                selectedDashEffectIndex = -1,
                dashInspectorOpen = false
            )
        } else {
            state
        }
    }
    updateClip(clipId) { owner ->
        owner.copy(
            workspaceEffects = owner.workspaceEffects.filterIndexed { index, _ ->
                index != effectIndex
            }
        )
    }
}
