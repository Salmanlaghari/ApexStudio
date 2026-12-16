package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.picker.MediaMetadata
import com.apexstudio.app.domain.model.timeline.applyLegacyAudioTrackChanges
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.flow.update

/**
 * CapCut-style contextual toolbar support: single selection across clips
 * and the A1 audio lane, per-clip volume, and the Replace flow.
 *
 * Selection is mutually exclusive — tapping a clip clears the audio-lane
 * selection and vice versa, mirroring CapCut's contextual toolbar.
 */

/**
 * Universal tap-to-edit (Prince, 11 Dec 2026): ONE selection across
 * every item type — main clip, overlay/PiP, text/banner/bubble,
 * sticker, audio/music, transition junction, adjustment layer.
 * Selecting any item clears every other kind, so exactly one
 * contextual toolbar shows and it always belongs to the tapped item.
 *
 * Panel open-flags are deliberately NOT cleared here (except the
 * selection-bound inspector/overlay-props sheets): open panels
 * retarget to the new selection, and panel arbitration
 * (keepOnlyEditorPanel) owns which sheet is up. Clearing them on
 * every tap would close the panel the tap just opened.
 *
 * [clearedItemSelection] is the shared "deselect everything else"
 * transform each select* entry point applies before setting its own
 * id. It also returns grade editing to the project-wide grade
 * (mirrors reset, same contract as selectAdjustmentLayer(null)) so
 * leaving an adjustment layer never leaves the Adjust/LUT panels
 * secretly editing that layer.
 */
internal fun EditorState.clearedItemSelection(): EditorState {
    val project = project
    // Only reset the grade mirrors when actually leaving an
    // adjustment layer: activeFilterId can also carry a template
    // filter that is not in manualLutOverride, and resetting it on
    // every tap would clear the preview look.
    val leavingLayer = gradeTargetLayerId != null && project != null
    return copy(
        selectedClipId = null,
        selectedAudioTrackId = null,
        selectedTextOverlayId = null,
        selectedStickerId = null,
        selectedOverlayClipId = null,
        overlayPropsOpen = false,
        selectedAdjustmentLayerId = null,
        adjustmentInspectorOpen = false,
        selectedDashClipId = null,
        selectedDashEffectIndex = -1,
        dashInspectorOpen = false,
        gradeTargetLayerId = null,
        selectedTransitionFromClipId = null,
        selectedTransitionToClipId = null,
        selectedMarkerId = null,
        // Text-animation preview belongs to one overlay; leaving that
        // selection ends it (selectTextOverlay re-keeps its own).
        textAnimPreview = null,
        // Mega Pack live preview targets one clip; changing the
        // selection ends it (selectClip re-keeps it for its own clip).
        megaPreview = null,
        adjustments = if (leavingLayer) project!!.videoAdjustments else adjustments,
        activeFilterId = if (leavingLayer) project!!.manualLutOverride?.filterId else activeFilterId,
        filterIntensity = if (leavingLayer) {
            project!!.manualLutOverride?.intensity?.coerceIn(0f, 1f) ?: 1f
        } else {
            filterIntensity
        }
    )
}

/** Selects an A1 audio track (clears every other item selection). */
fun EditorViewModel.selectAudioTrack(id: String?) = _state.update { state ->
    if (id == null) {
        state.copy(selectedAudioTrackId = null)
    } else {
        state.clearedItemSelection().copy(selectedAudioTrackId = id)
    }
}

/** Clears every selection — the contextual toolbar returns to global tools. */
fun EditorViewModel.clearSelection() = _state.update {
    // Clear EVERY selection kind (clip, audio, text, sticker, overlay
    // canvas, adjustment layer + inspector, transition junction,
    // marker) and exit multi-select: the contextual bar's visibility
    // is derived from these ids, so leaving any behind (the old code
    // left adjustment + multi-select) kept a bar on screen after a
    // deselect and made the MULTI bar's collapse chevron a dead tap.
    it.clearedItemSelection().copy(
        multiSelectMode = false,
        selectedClipIds = emptySet()
    )
}

fun EditorViewModel.toggleMultiSelectMode() = _state.update { state ->
    val enabled = !state.multiSelectMode
    state.copy(multiSelectMode = enabled, selectedClipIds = if (enabled) state.selectedClipIds else emptySet())
}

fun EditorViewModel.toggleSelectedClip(id: String) = _state.update { state ->
    if (!state.multiSelectMode || state.project?.clips?.none { it.id == id } == true) return@update state
    state.copy(selectedClipIds = if (id in state.selectedClipIds) state.selectedClipIds - id else state.selectedClipIds + id)
}

fun EditorViewModel.clearMultiSelection() = _state.update {
    it.copy(selectedClipIds = emptySet(), multiSelectMode = false)
}

/**
 * Per-clip audio gain, 0 (silent) .. 2 (boosted). Applied live to the
 * ExoPlayer preview of the clip and multiplied into the export volume,
 * so the Volume tool is real in both preview and export.
 */
fun EditorViewModel.setClipVolume(clipId: String, volume: Float) {
    val safe = volume.coerceIn(0f, 2f)
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.clips.map { if (it.id == clipId) it.copy(volume = safe) else it }
        s.copy(project = p.copy(clips = updated))
    }
    persistProject(refreshLegacyClipFields = true)
}

/**
 * Clean Voice (per-clip voice noise cleanup). Same pattern as
 * [setClipVolume]: the clip's fields are the single source of truth,
 * and both the preview (DenoiseRenderersFactory audio sink) and the
 * export (Transformer Effects) read them, so preview == export.
 */
fun EditorViewModel.setClipDenoise(
    clipId: String,
    enabled: Boolean,
    strength: com.apexstudio.app.domain.model.DenoiseStrength
) {
    _state.update { s ->
        val p = s.project ?: return@update s
        val updated = p.clips.map {
            if (it.id == clipId) it.copy(denoiseEnabled = enabled, denoiseStrength = strength) else it
        }
        s.copy(project = p.copy(clips = updated))
    }
    persistProject(refreshLegacyClipFields = true)
}

fun EditorViewModel.openClipVolumeSheet() = _state.update { it.copy(clipVolumeSheetOpen = true) }

fun EditorViewModel.closeClipVolumeSheet() = _state.update { it.copy(clipVolumeSheetOpen = false) }

fun EditorViewModel.openAudioFadeSheet() = _state.update { it.copy(audioFadeSheetOpen = true) }

fun EditorViewModel.closeAudioFadeSheet() = _state.update { it.copy(audioFadeSheetOpen = false) }

/** Arms the Replace flow: the next media-picker result swaps this clip's media. */
fun EditorViewModel.setPendingReplaceClip(clipId: String?) = _state.update {
    it.copy(pendingReplaceClipId = clipId, pendingReplaceAudioTrackId = null)
}

/** Arms the Replace flow for an A1 audio track. */
fun EditorViewModel.setPendingReplaceAudioTrack(trackId: String?) = _state.update {
    it.copy(pendingReplaceAudioTrackId = trackId, pendingReplaceClipId = null)
}

fun EditorViewModel.clearPendingReplace() = _state.update {
    it.copy(pendingReplaceClipId = null, pendingReplaceAudioTrackId = null)
}

/**
 * Replaces a clip's media with newly picked media while keeping its
 * identity, timeline position, speed, keyframes, overlays and type.
 * Trims are clamped to the new source duration.
 */
fun EditorViewModel.replaceClipMedia(clipId: String, meta: MediaMetadata) {
    _state.update { s ->
        val p = s.project ?: return@update s
        val newDur = meta.durationMs.coerceAtLeast(500L)
        val updated = p.clips.map { clip ->
            if (clip.id != clipId) return@map clip
            val trimEnd = clip.trimEndMs.coerceAtMost(newDur).coerceAtLeast(500L)
            val trimStart = clip.trimStartMs.coerceAtMost(trimEnd - 100L).coerceAtLeast(0L)
            clip.copy(
                name = meta.name,
                uri = meta.uri,
                durationMs = newDur,
                trimStartMs = trimStart,
                trimEndMs = trimEnd,
                thumbnail = null
            )
        }
        val maxDuration = computeTimelineDurationMs(updated, s.project?.audioTracks ?: emptyList(), s.project?.transitions ?: emptyList())
        s.copy(
            project = p.copy(clips = updated),
            durationMs = maxDuration,
            pendingReplaceClipId = null
        )
    }
    persistProject(refreshLegacyClipFields = true)
}

/**
 * Replaces an A1 audio track's media, keeping its id, volume, mute/solo
 * and fade settings. Trims reset to the full new source.
 * Updates both the project list and the mixer list (they are kept in sync).
 */
fun EditorViewModel.replaceAudioTrackMedia(trackId: String, meta: MediaMetadata) {
    _state.update { s ->
        val p = s.project ?: return@update s
        val before = p.audioTracks.firstOrNull { it.id == trackId } ?: return@update s
        val newDur = meta.durationMs.coerceAtLeast(500L)
        val updated = p.audioTracks.map { track ->
            if (track.id != trackId) return@map track
            track.copy(
                name = meta.name,
                uri = meta.uri,
                trimStartMs = 0L,
                trimEndMs = newDur,
                sfxEffectId = null,
                sfxIntensity = 1f
            )
        }
        val after = updated.first { it.id == trackId }
        val beatMarkersByTrackUri = if (updated.any { it.id != trackId && it.uri == before.uri }) {
            s.beatMarkersByTrackUri
        } else {
            s.beatMarkersByTrackUri - before.uri
        }
        val typed = p.timeline.tracks.filterIsInstance<com.apexstudio.app.domain.model.timeline.AudioTrack>()
            .firstOrNull { it.id == "shared-audio-$trackId" }
        val updatedTyped = typed?.let { applyLegacyAudioTrackChanges(before, after, it) }
        val timeline = if (updatedTyped == null) p.timeline else p.timeline.copy(
            tracks = p.timeline.tracks.map { if (it.id == updatedTyped.id) updatedTyped else it }
        )
        s.copy(
            project = p.copy(audioTracks = updated, timeline = timeline),
            pendingReplaceAudioTrackId = null,
            beatMarkersByTrackUri = beatMarkersByTrackUri,
            beatMarkersMs = projectBeatMarkers(updated, beatMarkersByTrackUri),
            beatSourceTrackId = if (s.beatSourceTrackId == trackId) null else s.beatSourceTrackId,
            snapToBeat = if (beatMarkersByTrackUri.isEmpty()) false else s.snapToBeat
        )
    }
    _audio.update { s ->
        val newDur = meta.durationMs.coerceAtLeast(500L)
        s.copy(tracks = s.tracks.map { track ->
            if (track.id != trackId) return@map track
            track.copy(
                name = meta.name,
                uri = meta.uri,
                trimStartMs = 0L,
                trimEndMs = newDur,
                sfxEffectId = null,
                sfxIntensity = 1f
            )
        })
    }
    persistProject()
}

/**
 * Audio-track volume that is real everywhere: updates both the project
 * list (timeline preview via AudioPlaybackManager) and the mixer list
 * (audio export), following the toggleAudioTrackMute dual-write pattern.
 *
 * Delegates to [setAudioTrackVolume], the single entry point — the two
 * must never drift apart again (the old split-brain bug: one wrote
 * only the project list, the other only the mixer list).
 */
fun EditorViewModel.setAudioTrackVolumeFull(trackId: String, volume: Float) {
    setAudioTrackVolume(trackId, volume)
}
