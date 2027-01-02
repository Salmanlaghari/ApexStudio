package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.text.CapCutTextMotionPreset
import com.apexstudio.app.data.text.CapCutTextMotionStudio
import com.apexstudio.app.data.text.TextTemplateCatalog
import com.apexstudio.app.data.text.TextTemplateItem
import com.apexstudio.app.domain.model.ClipType
import kotlinx.coroutines.flow.update

/**
 * Wiring for the two previously-dead premium text libraries:
 *
 * - [TextTemplateCatalog] — 220 ready-made Templates/Intros/Outros packs
 *   (the "ready-made titles" flow, same interaction contract as the
 *   animated banner pack: a selected text overlay is restyled in place
 *   with the user's words kept; otherwise a new editable text item is
 *   added at the playhead inside the current clip).
 * - [CapCutTextMotionStudio] — 280 style+motion combos applied to the
 *   selected overlay like every other preset path (words/timing/
 *   transform/keyframes untouched, canonical re-resolution by id).
 */

/**
 * Applies a ready-made text template. Restyles the selected (non-blank)
 * text overlay in place, keeping the user's words, position and timing;
 * otherwise adds a new editable text overlay at the playhead window.
 * Returns null on success or a short human-readable error.
 */
fun EditorViewModel.applyTextTemplateItem(item: TextTemplateItem): String? {
    val state = _state.value
    val project = state.project ?: return "Open a project first"

    // Canonical re-resolution: a stale/foreign template object can never
    // apply fabricated values.
    val canonical = TextTemplateCatalog.allPacks.firstOrNull { it.id == item.id }
        ?.takeIf { it == item } ?: return "This template is no longer available"

    val selectedId = state.selectedTextOverlayId
    val selectedOwner = selectedId?.let { id ->
        project.clips.firstOrNull { c -> c.textOverlays.any { it.id == id } }
    }
    val selectedOverlay = selectedOwner?.textOverlays?.firstOrNull { it.id == selectedId }
    if (selectedOwner != null && selectedOverlay != null &&
        selectedOverlay.text.isNotBlank()
    ) {
        val styled = canonical.applyTo(selectedOverlay, preserveText = true)
            .copy(x = selectedOverlay.x, y = selectedOverlay.y)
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
    var startMs = (playhead - canonical.introDurationMs).coerceAtLeast(clipStartMs)
    if (startMs + canonical.defaultDurationMs > clipEndMs) {
        startMs = (clipEndMs - canonical.defaultDurationMs).coerceAtLeast(clipStartMs)
    }
    val endMs = minOf(startMs + canonical.defaultDurationMs, clipEndMs)
    val overlay = canonical.toOverlay(startMs = startMs, endMs = endMs)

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

/**
 * Applies one CapCut-style text style + motion combo to the selected text
 * overlay. The preset is re-resolved from the studio's own catalogue by id
 * so a stale/foreign object can never apply fabricated values; words,
 * timing, position, transform and keyframes stay untouched.
 */
fun EditorViewModel.applyCapCutTextMotion(
    clipId: String,
    overlayId: String,
    preset: CapCutTextMotionPreset
) = updateTextOverlay(clipId, overlayId) { overlay ->
    val canonical = CapCutTextMotionStudio.presets.firstOrNull { it.id == preset.id }
    if (canonical != null && canonical == preset) canonical.applyTo(overlay) else overlay
}
