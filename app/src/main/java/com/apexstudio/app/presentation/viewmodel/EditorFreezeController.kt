package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.frame.FreezeFrameExtractor
import com.apexstudio.app.data.frame.FreezeFrameStorage
import com.apexstudio.app.domain.model.FreezeInsertPlan
import com.apexstudio.app.domain.model.planFreezeInsert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * True freeze frame: split the selected main-track video clip at the
 * playhead and insert an IMAGE clip holding the exact frame displayed at
 * that instant (see [planFreezeInsert]).
 *
 * Mutation happens last, after extraction succeeds — any failure leaves
 * the project untouched and surfaces a user-visible message. The inserted
 * IMAGE clip has no audio, so the source clip's audio is silent during
 * the frozen span; independent audio tracks follow the project's ripple
 * setting, exactly like a ripple insert of the same duration.
 */
fun EditorViewModel.freezeFrameAtPlayhead(
    freezeDurationMs: Long = com.apexstudio.app.domain.model.FreezeFrameDefaults.DEFAULT_DURATION_MS
) {
    val state = _state.value
    val project = state.project ?: return
    val clipId = state.selectedClipId ?: run {
        _state.update { it.copy(freezeFrameMessage = "Select a clip on the timeline first.") }
        return
    }
    if (state.freezeFrameInProgress) return
    val playheadMs = livePlayheadMs()
    // Validate (and resolve the exact source frame) before extracting, so a
    // rejection never writes a file or touches the project.
    val probeId = "clip_${System.currentTimeMillis()}_freeze"
    when (val probe = planFreezeInsert(project.clips, clipId, playheadMs, probeId, frameUri = "", freezeDurationMs = freezeDurationMs)) {
        is FreezeInsertPlan.Rejected -> {
            _state.update { it.copy(freezeFrameMessage = probe.reason) }
            return
        }
        is FreezeInsertPlan.Success -> {
            val ctx = context ?: run {
                _state.update { it.copy(freezeFrameMessage = "Freeze frame is unavailable right now.") }
                return
            }
            val sourceClip = project.clips.first { it.id == clipId }
            _state.update { it.copy(freezeFrameInProgress = true, freezeFrameMessage = null) }
            viewModelScope.launch {
                val file = withContext(Dispatchers.IO) {
                    FreezeFrameExtractor.forProject(ctx, project.id)
                        .extract(sourceClip.uri, probe.sourceTimeMs, probeId)
                }
                if (file == null) {
                    _state.update {
                        it.copy(
                            freezeFrameInProgress = false,
                            freezeFrameMessage = "Could not extract that frame. The project was not changed."
                        )
                    }
                    return@launch
                }
                // The probe's resolved source (uri + timestamp) is the
                // authoritative provenance for the extracted file: it is
                // exactly what was decoded above. applyFreezeInsert uses
                // the live re-plan only for split math and rejects if the
                // live clip no longer resolves to that same frame.
                val applied = applyFreezeInsert(
                    clipId, playheadMs, file.absolutePath, probeId, freezeDurationMs,
                    expectedSourceUri = probe.freezeClip.frozenSourceUri,
                    expectedSourceTimeMs = probe.sourceTimeMs
                )
                if (!applied) {
                    // Nothing references the extracted file; remove it now
                    // instead of leaving it for the next save's orphan GC.
                    withContext(Dispatchers.IO) { file.delete() }
                }
                _state.update {
                    it.copy(
                        freezeFrameInProgress = false,
                        freezeFrameMessage = if (applied) "Freeze frame added — trim it like any clip."
                        else "Could not add the freeze frame. The project was not changed."
                    )
                }
            }
        }
    }
}

/**
 * Applies a planned freeze insert for an already-extracted frame file.
 * Returns false (without mutating anything) if the plan is rejected —
 * e.g. the project changed between extraction and application.
 *
 * When the caller extracted the frame from a previously resolved probe
 * plan, it passes that probe's provenance as [expectedSourceUri] /
 * [expectedSourceTimeMs]. The live re-plan is then used only for split
 * math: if it resolves to a different source frame (the clip's URI or
 * timing changed during extraction), the insert is rejected rather than
 * stamping the extracted file with provenance for a frame it does not
 * hold. Callers that did not extract from a probe may omit both.
 */
internal fun EditorViewModel.applyFreezeInsert(
    clipId: String,
    playheadMs: Long,
    frameUri: String,
    freezeClipId: String,
    freezeDurationMs: Long = com.apexstudio.app.domain.model.FreezeFrameDefaults.DEFAULT_DURATION_MS,
    expectedSourceUri: String? = null,
    expectedSourceTimeMs: Long? = null
): Boolean {
    val project = _state.value.project ?: return false
    val plan = planFreezeInsert(project.clips, clipId, playheadMs, freezeClipId, frameUri, freezeDurationMs)
    if (plan !is FreezeInsertPlan.Success) return false
    // Provenance guard: the inserted clip's frozenSourceUri /
    // frozenAtSourceTimeMs must describe the frame that was actually
    // extracted, never a frame re-resolved from changed live state.
    if (expectedSourceUri != null && plan.freezeClip.frozenSourceUri != expectedSourceUri) return false
    if (expectedSourceTimeMs != null && plan.sourceTimeMs != expectedSourceTimeMs) return false

    pushUndo()
    var changedAudioTracks: List<com.apexstudio.app.domain.model.AudioTrack>? = null
    _state.update { s ->
        val p = s.project ?: return@update s
        // Ripple: with ripple editing on, overlays and independent audio
        // starting at/after the playhead shift by the freeze duration so
        // they stay in sync with the picture; with it off they stay put
        // (the same semantics as the existing ripple delete/insert paths).
        val delta = plan.freezeClip.effectiveDurationMs()
        val rippled = if (s.rippleEditing) rippleOverlays(plan.clips, playheadMs, delta) else plan.clips
        val audioTracks = if (s.rippleEditing) rippleAudioTracks(p.audioTracks, playheadMs, delta) else p.audioTracks
        if (audioTracks != p.audioTracks) changedAudioTracks = audioTracks
        val transitions = com.apexstudio.app.data.export.ProjectTransitionTimeline
            .normalizeTransitions(rippled, p.transitions)
        val newDur = computeTimelineDurationMs(rippled, audioTracks, transitions)
        s.copy(
            project = p.copy(clips = rippled, audioTracks = audioTracks, transitions = transitions, durationMs = newDur),
            durationMs = newDur,
            selectedClipId = plan.freezeClip.id,
            canUndo = true,
            canRedo = redoStack.isNotEmpty()
        )
    }
    changedAudioTracks?.let { tracks -> _audio.update { it.copy(tracks = tracks) } }
    persistProject(
        importLegacyAnimation = true,
        refreshLegacyClipFields = true,
        refreshLegacyAudioFields = changedAudioTracks != null,
        refreshLegacyTextStickerFields = true
    )
    return true
}

/** Dismisses the freeze-frame status message (panel close / user tap). */
fun EditorViewModel.clearFreezeFrameMessage() =
    _state.update { it.copy(freezeFrameMessage = null) }

/**
 * Deletes freeze-frame files in this project's storage that no clip
 * references. Runs on project save; undo/redo snapshots count as
 * references so a redo can still restore its frame file. A frame whose
 * file is missing anyway degrades to the ordinary IMAGE placeholder
 * rendering at load — the segment is never dropped, so timeline
 * durations never change. File I/O runs on Dispatchers.IO; only the
 * in-memory reference snapshot is taken on the caller's thread.
 */
internal fun EditorViewModel.collectFreezeFrameOrphans(project: com.apexstudio.app.domain.model.Project) {
    val ctx = context ?: return
    // Snapshot the referenced file names on the caller's thread: this only
    // walks in-memory clip lists (including the undo/redo stacks, which are
    // not thread-safe) and performs no I/O — File(...).name is pure string
    // handling. The actual directory listing and deletions happen on
    // Dispatchers.IO below, so saving never janks the editor.
    val referenced = mutableSetOf<String>()
    fun collect(clips: List<com.apexstudio.app.domain.model.MediaClip>) {
        clips.filter { it.isFreezeFrame }.forEach { clip ->
            referenced += File(clip.uri).name
        }
    }
    collect(project.clips)
    undoStack.forEach { collect(it.project.clips) }
    redoStack.forEach { collect(it.project.clips) }
    val directory = FreezeFrameStorage.directory(ctx.filesDir, project.id)
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val deleted = FreezeFrameStorage.collectOrphans(directory, referenced)
            if (deleted.isNotEmpty()) {
                Log.i("FreezeFrame", "Collected orphan freeze frames: $deleted")
            }
        } catch (e: Exception) {
            Log.w("FreezeFrame", "Orphan collection failed", e)
        }
    }
}
