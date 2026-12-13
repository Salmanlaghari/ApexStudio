package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.text.TextAnimationAssist
import com.apexstudio.app.presentation.state.TextAnimPreviewState
import kotlinx.coroutines.flow.update

/* ================= Text animation live preview + Assist =================
 *
 * Mirror of the Mega Pack preview contract: tapping an animation in
 * the Animations tab loops the candidate on the actual text over
 * the video WITHOUT mutating the project (ephemeral
 * EditorState.textAnimPreview only — never persisted, never an
 * undo entry). Apply writes the candidate through the normal
 * updateTextOverlay path exactly once; Cancel/close just clears
 * the preview and the saved animation reappears.
 */

/** The overlay a preview targets, resolved against the live project. */
private fun EditorViewModel.textAnimTarget(
    clipId: String,
    overlayId: String
): com.apexstudio.app.domain.model.TextOverlay? =
    _state.value.project?.clips
        ?.firstOrNull { it.id == clipId }
        ?.textOverlays
        ?.firstOrNull { it.id == overlayId }

/**
 * Starts (or updates) the live preview with [candidate] on the
 * given overlay. Re-tapping another animation swaps the candidate
 * in place; the saved overlay is never touched here.
 */
fun EditorViewModel.previewTextAnimation(
    clipId: String,
    overlayId: String,
    candidate: TextAnimationAssist.Candidate
) {
    if (textAnimTarget(clipId, overlayId) == null) return
    _state.update {
        it.copy(
            textAnimPreview = TextAnimPreviewState(
                clipId = clipId,
                overlayId = overlayId,
                candidate = candidate.clamped()
            )
        )
    }
}

/** Ends the preview WITHOUT applying. Safe when nothing previews. */
fun EditorViewModel.cancelTextAnimPreview() {
    if (_state.value.textAnimPreview == null) return
    _state.update { it.copy(textAnimPreview = null) }
}

/**
 * Applies the previewing candidate exactly once (intro, outro and
 * both durations in a single overlay update, so one persist / one
 * undo step), then clears the preview. The canvas keeps showing
 * the now-real animation at the playhead.
 */
fun EditorViewModel.applyTextAnimPreview() {
    val preview = _state.value.textAnimPreview ?: return
    updateTextOverlay(preview.clipId, preview.overlayId) { overlay ->
        TextAnimationAssist.appliedTo(overlay, preview.candidate)
    }
    // Keep looping the just-applied animation on the canvas: the
    // saved intro is timed at the overlay start, so without this
    // replay Apply looked like nothing happened whenever the
    // playhead was past the intro. The panel shows a Done state
    // (preview == saved) and Cancel/close ends the replay; the
    // applied animation itself stays either way.
    previewTextAnimation(preview.clipId, preview.overlayId, preview.candidate)
}

/**
 * Animation Assist one-tap: previews the fixed-rule suggestion for
 * the overlay (style category + text length, durations fitted to
 * the segment). Still just a preview — Apply confirms it.
 * [segmentMs] is the overlay's project-range length when the panel
 * knows it; falls back to the overlay window / clip length.
 */
fun EditorViewModel.previewTextAnimationAssist(
    clipId: String,
    overlayId: String,
    segmentMs: Long
): TextAnimationAssist.Suggestion? {
    val overlay = textAnimTarget(clipId, overlayId) ?: return null
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId }
    val clipMs = clip?.let { (it.trimEndMs - it.trimStartMs).coerceAtLeast(1L) } ?: 0L
    val segment = TextAnimationAssist.segmentMs(
        overlay,
        fallbackMs = if (segmentMs > 0L) segmentMs else clipMs
    )
    val suggestion = TextAnimationAssist.suggest(overlay, segment)
    previewTextAnimation(clipId, overlayId, suggestion.candidate)
    return suggestion
}
