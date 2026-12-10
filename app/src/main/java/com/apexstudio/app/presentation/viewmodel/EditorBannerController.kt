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
 * The window starts one intro-duration BEFORE the playhead (clamped to
 * the owning clip's start) so the banner is fully visible the moment it
 * is applied while paused, instead of sitting at intro frame zero
 * (alpha 0 for most entrances) and looking like nothing was added.
 * Scrubbing/playing from the window start shows the full entrance.
 *
 * Returns a short user-facing error string, or null on success.
 */
fun EditorViewModel.applyBannerTemplate(template: BannerTemplate): String? {
    val state = _state.value
    val project = state.project ?: return "Open a project first"
    val playhead = livePlayheadMs()
    // Prefer the main-track clip actually under the playhead so the
    // banner's window and its owner clip agree; fall back to the
    // selected clip, then the first main-track clip.
    val clip = project.clips.firstOrNull { c ->
        c.trackIndex == 0 && c.type != ClipType.OVERLAY &&
            playhead >= c.timelineOffsetMs &&
            playhead < c.timelineOffsetMs + (c.trimEndMs - c.trimStartMs).coerceAtLeast(1L)
    } ?: project.clips.firstOrNull { it.id == state.selectedClipId }
        ?: project.clips.firstOrNull { it.trackIndex == 0 }
        ?: project.clips.firstOrNull()
        ?: return "Add a clip first"

    val startMs = (playhead - template.animationDurationMs)
        .coerceAtLeast(clip.timelineOffsetMs.coerceAtLeast(0L))
    val overlay = template.toOverlay(startMs)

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
