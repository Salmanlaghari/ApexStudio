package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.ui.screens.editor.AdjustPresetUi
import com.apexstudio.app.ui.screens.editor.toAdjustments
import kotlinx.coroutines.flow.update

internal const val TRANSITION_NEEDS_SPLIT_MESSAGE =
    "Transition do clips ke darmiyan lagta hai. Pehle video ko Split se 2 hisso mein kaato, phir transition lagega."

/* ================= Mega Pack panel (Beyond-Nova Phase 1) ================= */

fun EditorViewModel.openMegaPackPanel(focusPresetId: String? = null) =
    _state.update { it.copy(megaPackPanelOpen = true, megaFocusPresetId = focusPresetId) }

fun EditorViewModel.closeMegaPackPanel() {
    // Leaving the panel ends any live preview and restores the
    // transport to where the user was before previewing.
    cancelMegaPreview()
    _state.update { it.copy(megaPackPanelOpen = false, megaFocusPresetId = null) }
}

/**
 * Loop window (project time) for previewing [preset] on a clip
 * starting at [clipStartMs] with trimmed length [clipDurationMs].
 * Pure so the window math is unit-testable:
 * - transform presets loop their own span (+ a short rest hold);
 * - transitions loop across the boundary at the clip's end;
 * - grade/FX/text/frame loop a short window from the clip start
 *   (the look itself is constant; the footage moves under it).
 */
internal fun megaPreviewWindow(
    preset: MegaPreset,
    clipStartMs: Long,
    clipDurationMs: Long
): Pair<Long, Long> {
    val clipDur = clipDurationMs.coerceAtLeast(1L)
    val start = clipStartMs.coerceAtLeast(0L)
    return when {
        preset.transitionId != null -> {
            val boundary = start + clipDur
            val lead = preset.transitionDurationMs.coerceIn(100L, 2_000L) + 650L
            (boundary - lead).coerceAtLeast(start) to (boundary + 650L)
        }
        preset.hasTransformKeyframes -> {
            val span = minOf(preset.durationMs.coerceAtLeast(1L), clipDur)
            start to (start + span + MEGA_PREVIEW_REST_HOLD_MS)
        }
        else -> start to (start + minOf(MEGA_PREVIEW_LOOK_WINDOW_MS, clipDur))
    }
}

internal const val MEGA_PREVIEW_REST_HOLD_MS = 300L
internal const val MEGA_PREVIEW_LOOK_WINDOW_MS = 3_000L

/**
 * Starts (or replaces) the live preview of [preset] on the
 * selected clip: the animation plays on the real video, looping
 * its window, while the project itself is NOT mutated — no undo
 * entry, no persist, autosave has nothing new to write. The
 * render hooks (EditorScreen / EditorPreviewSection) read
 * [com.apexstudio.app.presentation.state.EditorState.megaPreview]
 * and substitute the preset's payload for the saved values.
 * Returns a user-facing note, or null when previewing.
 */
fun EditorViewModel.previewMegaPreset(preset: MegaPreset): String? {
    val state = _state.value
    val project = state.project ?: return "Open a project first"
    val clip = project.clips.firstOrNull { it.id == state.selectedClipId }
        ?: project.clips.firstOrNull { it.trackIndex == 0 }
        ?: return "Add a clip first"
    // Honest refusals mirror apply: never preview what apply would
    // refuse, or the preview would promise an edit that cannot land.
    if (preset.hasTransformKeyframes && clip.type == ClipType.OVERLAY) {
        return "Motion presets apply to main-track clips, not overlays"
    }
    if (preset.transitionId != null) {
        if (clip.trackIndex != 0) return "Transitions apply between main-track clips"
        val mainTrack = project.clips.filter { it.trackIndex == 0 }
            .sortedBy { it.timelineOffsetMs }
        val idx = mainTrack.indexOfFirst { it.id == clip.id }
        if (mainTrack.getOrNull(idx + 1) == null) {
            return TRANSITION_NEEDS_SPLIT_MESSAGE
        }
    }
    if (preset.textStyleId != null && clip.textOverlays.isEmpty()) {
        return "Select a text clip to preview a text style"
    }
    val clipDuration = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
    val (windowStart, windowEnd) = megaPreviewWindow(preset, clip.timelineOffsetMs, clipDuration)
    val existing = state.megaPreview
    _state.update {
        it.copy(
            megaPreview = com.apexstudio.app.presentation.state.MegaPreviewState(
                preset = preset,
                clipId = clip.id,
                windowStartMs = windowStart,
                windowEndMs = windowEnd,
                // Replacing a preview keeps the ORIGINAL return point,
                // so cancel still lands where the user started.
                returnPlayheadMs = existing?.returnPlayheadMs ?: livePlayheadMs(),
                wasPlaying = existing?.wasPlaying ?: state.isPlaying
            )
        )
    }
    // The EditorScreen loop driver seeks to the window and plays;
    // setPlaying here covers hosts without that driver.
    setPlaying(true)
    return null
}

/**
 * Ends the live preview WITHOUT applying: preview state clears
 * (render hooks fall back to saved values on the next frame) and
 * the transport returns to the pre-preview playhead/playing state.
 * Safe to call when nothing is previewing.
 */
fun EditorViewModel.setMegaWipe(position: Float?) {
    _state.update { s ->
        val p = s.megaPreview ?: return@update s
        s.copy(megaPreview = p.copy(wipePosition = position?.takeIf { it.isFinite() }?.coerceIn(0.1f, 0.9f)))
    }
}

fun EditorViewModel.cancelMegaPreview() {
    val preview = _state.value.megaPreview ?: return
    _state.update { it.copy(megaPreview = null) }
    seekTo(preview.returnPlayheadMs)
    setPlaying(preview.wasPlaying)
}

/**
 * Applies the previewing preset exactly once through the normal
 * apply path, then clears the preview. The playhead stays in the
 * preview window so the user sees the now-real animation play.
 * Returns the apply result note, or null on success.
 */
fun EditorViewModel.applyMegaPreview(): String? {
    val preview = _state.value.megaPreview ?: return "Nothing is previewing"
    _state.update { it.copy(megaPreview = null) }
    // Seek first: transform apply anchors at the playhead, so this
    // lands the keyframes exactly where the preview looped them.
    seekTo(preview.windowStartMs)
    val result = applyMegaPreset(preview.preset)
    // Keep playing from the preview window so the now-real preset
    // (shake/transition/look) is seen applied, not frozen at rest.
    seekTo(preview.windowStartMs)
    setPlaying(true)
    return result
}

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
            // Shake-visibility fix (Prince, 10 Dec 2026: "Applied:
            // Bass Tremor" but no motion): a shake is a sub-second
            // transient starting at rest — applying it while paused,
            // or with the playhead outside its window, shows no
            // motion at all. Seek to the window start and play so
            // the applied animation is seen immediately.
            seekTo(startMs)
            setPlaying(true)
            applied = true
        }
    }

    preset.grade?.let { g ->
        val ui = AdjustPresetUi(
            id = preset.id, name = preset.name, category = preset.category.label,
            brightness = g.brightness, contrast = g.contrast, saturation = g.saturation,
            highlights = g.highlights, shadows = g.shadows, warmth = g.warmth, tint = g.tint,
            clarity = g.clarity, sharpness = g.sharpness, vignette = g.vignette,
            vibrance = g.vibrance, blacks = g.blacks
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
                notes += TRANSITION_NEEDS_SPLIT_MESSAGE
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
