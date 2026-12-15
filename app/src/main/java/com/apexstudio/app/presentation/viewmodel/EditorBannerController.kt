package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.banner.BannerTemplate
import com.apexstudio.app.domain.model.ClipType
import kotlinx.coroutines.flow.update

/* ================= Animated Banners pack (round-2 feedback) ================= */

/**
 * Applies one [BannerTemplate] as a brand-new editable text-lane item at
 * the playhead — the same construction the Text Reveal template uses, so
 * the banner previews (AnimatedTextOverlayView) and exports
 * (TextSpriteRenderer via TextOverlayGlEffect) through the ordinary text
 * path, with [com.apexstudio.app.data.text.TextAnimEngine] sampling the
 * intro/outro identically on both sides. Afterwards it is plain text:
 * edit the words, drag it, restyle it, trim its window on the timeline.
 *
 * Owner clip: the main-track clip actually under the playhead, so the
 * banner's window and its owner always agree. If the playhead is not on
 * any main-track clip the apply is refused with a message instead of
 * silently attaching the banner to an unrelated clip.
 *
 * Window: starts one intro-duration BEFORE the playhead so the banner is
 * fully visible the moment it is applied while paused, instead of
 * sitting at intro frame zero (alpha 0 for most entrances) and looking
 * like nothing was added. The whole window is clamped inside the owner
 * clip: near the clip end the start shifts earlier so the full display
 * duration fits, and on a clip shorter than the display duration the
 * banner spans the clip. Scrubbing/playing from the window start shows
 * the full entrance.
 *
 * Returns a short user-facing error string, or null on success.
 */
fun EditorViewModel.applyBannerTemplate(template: BannerTemplate): String? {
    val state = _state.value
    val project = state.project ?: return "Open a project first"
    if (project.clips.none { it.trackIndex == 0 }) return "Add a clip first"
    // Selected text first (Prince, 14 Dec 2026): banner choose karne
    // par likha hua text banner ke andar aaye — alag banner item
    // nahi. Restyle the selected overlay in place, words editable
    // rehte hain (tap-to-edit panel).
    val selectedId = state.selectedTextOverlayId
    val selectedOwner = selectedId?.let { id ->
        project.clips.firstOrNull { c -> c.textOverlays.any { it.id == id } }
    }
    val selectedOverlay = selectedOwner?.textOverlays?.firstOrNull { it.id == selectedId }
    if (selectedOwner != null && selectedOverlay != null &&
        selectedOverlay.text.isNotBlank()
    ) {
        val styled = template.styleOverlay(selectedOverlay)
        pushUndo()
        _state.update { s ->
            val p = s.project ?: return@update s
            s.copy(
                project = p.copy(
                    clips = p.clips.map { c ->
                        if (c.id == selectedOwner.id) c.copy(
                            textOverlays = c.textOverlays.map {
                                if (it.id == styled.id) styled else it
                            }
                        ) else c
                    }
                ),
                selectedClipId = selectedOwner.id,
                selectedTextOverlayId = styled.id,
                selectedStickerId = null
            )
        }
        persistProject(refreshLegacyTextStickerFields = true)
        return null
    }
    val playhead = livePlayheadMs()
    val clip = project.clips.firstOrNull { c ->
        c.trackIndex == 0 && c.type != ClipType.OVERLAY &&
            playhead >= c.timelineOffsetMs &&
            playhead < c.timelineOffsetMs + c.effectiveDurationMs().coerceAtLeast(1L)
    } ?: return "Move the playhead onto a clip first"

    val clipStartMs = clip.timelineOffsetMs.coerceAtLeast(0L)
    val clipEndMs = clipStartMs + clip.effectiveDurationMs().coerceAtLeast(1L)
    // Ideal start: intro already finished at the playhead. Then shift
    // the window back inside the clip if it would run past the end.
    var startMs = (playhead - template.animationDurationMs).coerceAtLeast(clipStartMs)
    if (startMs + template.displayDurationMs > clipEndMs) {
        startMs = (clipEndMs - template.displayDurationMs).coerceAtLeast(clipStartMs)
    }
    val endMs = minOf(startMs + template.displayDurationMs, clipEndMs)
    val overlay = template.toOverlay(startMs).copy(endMs = endMs)

    pushUndo()
    _state.update { s ->
        val p = s.project ?: return@update s
        s.copy(
            project = p.copy(
                clips = p.clips.map {
                    if (it.id == clip.id) it.copy(textOverlays = it.textOverlays + overlay) else it
                }
            ),
            selectedClipId = clip.id,
            selectedTextOverlayId = overlay.id,
            selectedStickerId = null
        )
    }
    persistProject(refreshLegacyTextStickerFields = true)
    return null
}
