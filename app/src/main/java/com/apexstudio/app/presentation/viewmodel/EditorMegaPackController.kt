package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.ui.screens.editor.AdjustPresetUi
import com.apexstudio.app.ui.screens.editor.toAdjustments
import kotlinx.coroutines.flow.update

/* ================= Mega Pack panel (Beyond-Nova Phase 1) ================= */

fun EditorViewModel.openMegaPackPanel() = _state.update { it.copy(megaPackPanelOpen = true) }

fun EditorViewModel.closeMegaPackPanel() = _state.update { it.copy(megaPackPanelOpen = false) }

/**
 * Applies one [MegaPreset] through the SAME engines the dedicated
 * panels use, so a Mega Pack apply is indistinguishable from applying
 * the pieces by hand (preview == export, undo works, edits persist):
 *
 * - transform keyframes -> clip `keyframes` track (as Animation apply)
 * - grade               -> `applyAdjustPackPreset` (Adjust Pack math)
 * - fx / filter anim    -> `setActiveFx` / `applyFilterAnimation`
 * - transition          -> `applyTransition` on the boundary AFTER the
 *                          selected clip (needs a following clip)
 * - text style          -> `applyTextStyleGallery` on the selected
 *                          text clip's first overlay
 * - frame               -> handled by the panel overlay itself, which
 *                          must read source dimensions first (same as
 *                          the Crop tool); this function ignores it.
 *
 * Returns a short user-facing result string, or null on success.
 * A preset may combine several parts; all applicable parts apply.
 */
fun EditorViewModel.applyMegaPreset(preset: MegaPreset): String? {
    val state = _state.value
    val project = state.project ?: return "Open a project first"
    val clip = project.clips.firstOrNull { it.id == state.selectedClipId }
        ?: project.clips.firstOrNull { it.trackIndex == 0 }
        ?: return "Add a clip first"
    var applied = false
    val notes = mutableListOf<String>()

    // Overlay target (Prince, 10 Dec 2026 audit): Mega transform
    // keyframes are authored around a full-frame clip's identity
    // transform, but an overlay's keyframes hold ABSOLUTE PiP centre /
    // scale — writing a Mega track onto an overlay teleported it and
    // wiped its own keyframes. The grade, meanwhile, used to land in
    // the GLOBAL adjustments (the main clip's path) even when an
    // overlay was selected. Both now behave honestly for overlays:
    // transforms are refused with a note, and the grade is written to
    // the overlay's own gpuFilterConfig, which the overlay preview +
    // export paths render (OverlayGrade).
    val isOverlayTarget = clip.type == ClipType.OVERLAY

    if (preset.hasTransformKeyframes) {
        if (isOverlayTarget) {
            notes += "Motion presets apply to main-track clips, not overlays"
        } else {
            val clipDuration = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
            val playhead = livePlayheadMs()
            val startMs = if (playhead >= clip.timelineOffsetMs && playhead < clip.timelineOffsetMs + clipDuration) {
                playhead
            } else {
                clip.timelineOffsetMs
            }
            val span = minOf(preset.durationMs, clipDuration)
            val track = preset.toKeyframeTrack(startMs, span)
            pushUndo()
            updateClip(clip.id) { it.copy(keyframes = track) }
            _state.update { it.copy(selectedClipId = clip.id) }
            applied = true
        }
    }

    preset.grade?.let { g ->
        val ui = AdjustPresetUi(
            id = preset.id, name = preset.name, category = preset.category.label,
            brightness = g.brightness, contrast = g.contrast, saturation = g.saturation,
            highlights = g.highlights, shadows = g.shadows, warmth = g.warmth, tint = g.tint
        )
        if (isOverlayTarget) {
            val adj = ui.toAdjustments(
                clip.gpuFilterConfig.toVideoAdjustments()
            )
            pushUndo()
            updateClip(clip.id) { c ->
                c.copy(
                    gpuFilterConfig = c.gpuFilterConfig.copy(
                        brightness = adj.brightness,
                        contrast = adj.contrast,
                        saturation = adj.saturation,
                        highlights = adj.highlights + 1f,
                        shadows = adj.shadows,
                        temperature = (5000f + adj.temperature * 3000f).coerceIn(2000f, 8000f),
                        tint = (adj.tint * 100f).coerceIn(-100f, 100f)
                    )
                )
            }
            applied = true
        } else {
            applyAdjustPackPreset(ui.toAdjustments(_state.value.adjustments))
            applied = true
        }
    }

    preset.fxId?.let { fxId ->
        selectFx(fxId, preset.fxIntensity)
        applied = true
    }

    preset.filterAnimationId?.let { animId ->
        applyFilterAnimation(clip.id, animId)
        applied = true
    }

    preset.transitionId?.let { transitionId ->
        // Guard (10 Dec 2026 audit): with an overlay selected, idx was
        // -1 and getOrNull(0) silently produced the FIRST main clip,
        // creating a transition between an overlay and a main clip.
        if (clip.trackIndex != 0) {
            notes += "Transitions apply between main-track clips"
        } else {
            val mainTrack = project.clips.filter { it.trackIndex == 0 }.sortedBy { it.timelineOffsetMs }
            val idx = mainTrack.indexOfFirst { it.id == clip.id }
            val next = mainTrack.getOrNull(idx + 1)
            if (next != null) {
                applyTransition(clip.id, next.id, transitionId, preset.transitionDurationMs)
                applied = true
            } else {
                notes += "Transition needs a clip after the selected one"
            }
        }
    }

    preset.textStyleId?.let { styleId ->
        val style = com.apexstudio.app.data.text.TextStyleGallery.find(styleId)
        val overlayId = clip.textOverlays.firstOrNull()?.id
        if (style != null && overlayId != null) {
            applyTextStyleGallery(clip.id, overlayId, style)
            applied = true
        } else {
            notes += "Select a text clip to apply a text style"
        }
    }

    return when {
        notes.isNotEmpty() -> notes.joinToString(" \u00b7 ")
        applied -> null
        else -> "Nothing to apply"
    }
}
