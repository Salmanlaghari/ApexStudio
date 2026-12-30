package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.data.picker.projectAspectRatioFromMedia
import com.apexstudio.app.data.template.ShortsTemplateCatalog
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


import com.apexstudio.app.domain.model.timeline.syncSharedTimeline

internal fun EditorViewModel.applyDetectedProjectVideoAspectRatio(ratio: Float) {
    if (!ratio.isFinite() || ratio !in 0.1f..10f) return
    val needsInitialAspect = _state.value.project?.videoAspectRatio
        ?.takeIf { it.isFinite() && it in 0.1f..10f } == null
    _state.update { state ->
        val project = state.project ?: return@update state
        if (project.videoAspectRatio?.let { it.isFinite() && it in 0.1f..10f } != true) {
            state.copy(project = project.copy(videoAspectRatio = ratio))
        } else state
    }
    if (needsInitialAspect) {
        _state.value.project?.videoAspectRatio
            ?.let { aspect -> ProjectAspectRatio.exportPreset(aspect) }
            ?.let { preset ->
                _export.update { current -> current.copy(settings = current.settings.copy(aspectRatio = preset)) }
            }
    }
}

/**
 * Legacy overlay repair (Bug B): OVERLAY clips created before the
 * overlay-track system (or by a buggy build) can carry trackIndex 0
 * (or outside 1..9) — such a clip renders NOWHERE (the V1 lane only
 * shows VIDEO/IMAGE, the OVL rows only show their own layer), which
 * reads as "overlay missing from the timeline" even though the clip
 * exists. On load, move those clips to the first free overlay layer.
 * The mirror image also happens: a VIDEO/IMAGE clip left on an
 * overlay track (1..9) by legacy/template/import/restore paths
 * shows in the timeline overlay lane but preview/export filtered on
 * type == OVERLAY, so it was invisible on screen and in the export
 * (Prince, 17 Dec 2026) — promote it to OVERLAY, keeping its PiP
 * transform. In-memory only until the next persist; idempotent.
 */
internal fun normalizeOverlayTrackIndices(clips: List<MediaClip>): List<MediaClip> {
    val used = clips.filter { it.type == ClipType.OVERLAY && it.trackIndex in 1..9 }
        .map { it.trackIndex }.toMutableSet()
    var changed = false
    val out = clips.map { clip ->
        when {
            clip.type == ClipType.OVERLAY && clip.trackIndex !in 1..9 -> {
                val layer = (1..9).firstOrNull { it !in used } ?: 1
                used += layer
                changed = true
                clip.copy(trackIndex = layer)
            }
            clip.isOverlayLayerClip && clip.type != ClipType.OVERLAY -> {
                // Register the layer as occupied so a later
                // invalid-track OVERLAY is not assigned onto it.
                used += clip.trackIndex
                changed = true
                clip.copy(type = ClipType.OVERLAY)
            }
            else -> clip
        }
    }
    if (changed) {
        runCatching { Log.w("EditorViewModel", "Normalized legacy overlay trackIndex values to free overlay layers") }
    }
    return out
}

/**
 * New main-track imports (video OR still photo) start edge-to-edge with
 * crop-to-fill so stock media never lands as a small centred thumbnail.
 * Overlay lanes keep their PiP transform; legacy saved clips keep FIT.
 */
internal fun withImportedMainVideoFitDefault(clip: MediaClip): MediaClip =
    if (clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE) {
        clip.copy(videoFitMode = VideoFitMode.COVER)
    } else clip

/**
 * The app-generated preview clip ("apex_sample_cinematic.mp4", content
 * "APEX STUDIO Media3 Transformer Video Clip") is test media. It must never
 * be part of a real project, so every import/load path filters it out.
 */
internal fun isGeneratedSampleUri(uri: String?): Boolean =
    uri != null && (uri == "apex_sample_cinematic.mp4" || uri.endsWith("/apex_sample_cinematic.mp4"))

internal fun isGeneratedSampleClip(clip: MediaClip): Boolean = isGeneratedSampleUri(clip.uri)

/** Default PiP imports share V2; explicit layer requests remain clamped to V2..V10. */
internal fun overlayImportLayer(targetLayer: Int?): Int =
    targetLayer?.coerceIn(1, MAX_VIDEO_LAYERS - 1) ?: 1

/**
 * Pick the next overlay track index below existing overlays (ascending
 * trackIndex = lower timeline row = rendered on top in preview & export).
 */
internal fun nextOverlayTrackIndex(occupiedLayers: Collection<Int>): Int {
    val used = occupiedLayers.filter { it in 1 until MAX_VIDEO_LAYERS }.toSet()
    val nextAfterMax = (used.maxOrNull() ?: 0) + 1
    if (nextAfterMax in 1 until MAX_VIDEO_LAYERS) return nextAfterMax
    return (1 until MAX_VIDEO_LAYERS).firstOrNull { it !in used } ?: (MAX_VIDEO_LAYERS - 1)
}

/** Resolve target overlay layer for import: explicit target wins, else stack onto a new layer. */
internal fun nextOverlayImportLayer(targetLayer: Int?, occupiedLayers: Collection<Int>): Int =
    targetLayer?.coerceIn(1, MAX_VIDEO_LAYERS - 1) ?: nextOverlayTrackIndex(occupiedLayers)

/** Recreates a cached procedural SFX source when a saved audio track is loaded. */
internal fun recoverCachedSfxTrack(context: android.content.Context, track: AudioTrack): AudioTrack {
    val effectId = track.sfxEffectId ?: return track
    val effect = com.apexstudio.app.data.audio.sfx.SfxLibrary.find(effectId) ?: return track
    return try {
        val durationMs = track.sourceDurationMs.takeIf { it > 0L } ?: effect.defaultDurationMs
        val source = com.apexstudio.app.data.audio.sfx.SfxWavCache.getOrCreate(
            context, effectId, durationMs, track.sfxIntensity
        )
        track.copy(
            uri = source.absolutePath,
            sourceDurationMs = durationMs,
            trimEndMs = track.trimEndMs.takeIf { it > 0L } ?: durationMs
        )
    } catch (error: Exception) {
        Log.w("EditorViewModel", "Could not restore cached SFX '${track.name}'", error)
        track
    }
}


internal fun EditorViewModel.loadProject() {
    viewModelScope.launch {
        activeFxSelectionRequest++
        // Prefer the persistent DataStore copy over the in-memory
        // MediaRepository stub. The two stay in sync because every
        // mutation auto-saves back to DataStore.
        val projects = projectRepository?.loadAll()?.first() ?: repo.loadProjects()
        val p = resolveEditorProject(projects, projectId)
        if (p == null) {
            _state.update {
                it.copy(
                    project = null,
                    durationMs = 0L,
                    beatMarkersMs = emptyList(),
                    beatMarkersByTrackUri = emptyMap(),
                    beatSourceTrackId = null,
                    beatsAnalyzing = false
                )
            }
            return@launch
        }

        val ctx = context
        val recoveredAudioTracks = if (ctx == null) {
            p.audioTracks
        } else {
            withContext(Dispatchers.IO) {
                p.audioTracks.map { track -> recoverCachedSfxTrack(ctx, track) }
            }
        }
        // The generated preview clip is test media: drop it from real projects
        // instead of seeding an empty project with it or keeping it under new stock.
        val validClips = p.clips.map { clip ->
            if (ctx != null) {
                val resolvedUri = com.apexstudio.app.data.media.MediaUriResolver.resolvePlayableUri(ctx, clip.uri).toString()
                // Resolution can fall back to the generated sample for placeholder
                // URIs. Never let a real clip silently become that test media: keep
                // the original (missing) URI instead of substituting fake footage.
                // Never transfer measured face coordinates to different media either;
                // a changed alias safely requires re-analysis.
                val safeUri = if (isGeneratedSampleUri(resolvedUri) && !isGeneratedSampleUri(clip.uri)) {
                    clip.uri
                } else {
                    resolvedUri
                }
                clip.copy(uri = safeUri, faceCropTrack = clip.faceCropTrack.takeIf { safeUri == clip.uri })
            } else clip
        }.filterNot { isGeneratedSampleClip(it) }
        val effectiveClips = normalizeOverlayTrackIndices(validClips)
        val updatedP = p.copy(
            clips = effectiveClips,
            audioTracks = recoveredAudioTracks,
            durationMs = computeTimelineDurationMs(effectiveClips, recoveredAudioTracks, p.transitions),
            hiddenVideoLayers = p.hiddenVideoLayers.filter { it in 0 until MAX_VIDEO_LAYERS }.toSet(),
            lockedVideoLayers = p.lockedVideoLayers.filter { it in 0 until MAX_VIDEO_LAYERS }.toSet()
        ).syncSharedTimeline(
            importLegacyAnimation = true,
            refreshLegacyClipFields = true,
            refreshLegacyAudioFields = true
        )

        ProjectAspectRatio.exportPreset(updatedP.videoAspectRatio)?.let { preset ->
            _export.update { current ->
                current.copy(settings = current.settings.copy(aspectRatio = preset))
            }
        }

        val firstClipId = updatedP.clips.firstOrNull { it.type == ClipType.VIDEO }?.id
            ?: updatedP.clips.firstOrNull()?.id
        activeFxSelectionRequest++
        // Publish the separate mixer mirror before exposing this project snapshot. StateFlow
        // observers may treat the project id as loaded and edit immediately (notably with an
        // unconfined dispatcher), so the project and audio flows must be coherent at that point.
        val mixerIds = _audio.value.tracks.map { it.id }.toSet()
        val projectIds = updatedP.audioTracks.map { it.id }.toSet()
        if (mixerIds != projectIds) {
            Log.w(
                "EditorViewModel",
                "Audio track lists diverged on load (mixer=${mixerIds.size}, project=${projectIds.size}) — syncing mixer from project"
            )
        }
        val fx = updatedP.audioEffects
        _audio.update {
            it.copy(
                tracks = updatedP.audioTracks,
                isMuted = updatedP.originalVideoMuted,
                volume = fx.volume.coerceIn(0f, 1f),
                lowEQ = fx.lowEQ.coerceIn(-1500, 1500).toShort(),
                midEQ = fx.midEQ.coerceIn(-1500, 1500).toShort(),
                highEQ = fx.highEQ.coerceIn(-1500, 1500).toShort(),
                pitchSemitones = fx.pitchSemitones.coerceIn(-12f, 12f),
                reverbEnabled = fx.reverbEnabled,
                reverbPreset = fx.reverbPreset.coerceIn(0, 6).toShort(),
                echoEnabled = fx.echoEnabled,
                bassBoostEnabled = fx.bassBoostEnabled,
                bassBoostStrength = fx.bassBoostStrength.coerceIn(0, 1000).toShort(),
            )
        }
        applyAudioPitchToMainPlayer(fx.pitchSemitones.coerceIn(-12f, 12f))

        val loadedPlayheadMs = _state.value.playerPositionMs.coerceIn(0L, updatedP.durationMs)
        _state.update {
            val validSelectedClipIds = it.selectedClipIds.intersect(updatedP.clips.map { clip -> clip.id }.toSet())
            it.copy(
                project = updatedP,
                adjustments = updatedP.videoAdjustments,
                selectedAdjustmentLayerId = null,
                gradeTargetLayerId = null,
                activeFilterId = null,
                filterIntensity = 1f,
                activeFxId = null,
                fxIntensity = 1f,
                fxSpeed = 1f,
                durationMs = updatedP.durationMs,
                playerPositionMs = loadedPlayheadMs,
                currentTimeMs = loadedPlayheadMs,
                magicConfig = updatedP.magicConfig.sanitized(),
                hiddenVideoLayers = updatedP.hiddenVideoLayers,
                lockedVideoLayers = updatedP.lockedVideoLayers,
                canUndo = false, canRedo = false,
                selectedClipId = it.selectedClipId ?: firstClipId,
                selectedClipIds = validSelectedClipIds,
                multiSelectMode = it.multiSelectMode && validSelectedClipIds.isNotEmpty(),
                // Beat detections are transient and URI-specific; the loaded project can resolve media differently.
                // Clear stale results and let the user rerun Beats for tracks they want analyzed.
                beatMarkersMs = emptyList(),
                beatMarkersByTrackUri = emptyMap(),
                beatSourceTrackId = null,
                beatsAnalyzing = false,
                snapToBeat = false,
                // Loading a project establishes its initial playhead; it
                // must not start playback before the user presses Play.
                isPlaying = false
            )
        }
        // Clamp the live playhead into the freshly loaded real duration (a
        // stale/missing value must never render past the last frame).
        setPlayerPosition(loadedPlayheadMs, forceStateSync = true)

        // Reclaim orphaned project_media copies (Kilo): files in
        // filesDir/project_media/ not referenced by any saved
        // project (deleted projects, failed persists, pre-cleanup
        // builds). URIs are the SAVED ones (pre-resolution), so
        // persisted copies match.
        if (ctx != null) {
            val activeUris = projects.flatMap { proj ->
                proj.clips.map { it.uri } + proj.audioTracks.map { it.uri }
            }
            withContext(Dispatchers.IO) {
                com.apexstudio.app.data.picker.cleanupStalePersistedMedia(ctx, activeUris)
            }
        }

        // Auto-apply the project's last transmission template so
        // the user opens to the look they had last time. Runs
        // after [loadTransmissionTemplates] because we need the
        // catalog to be in the StateFlow before we can resolve
        // the template by id. Falls back silently if the saved
        // id no longer matches a live template (e.g. the
        // template was removed from the catalog). Manual FX and LUT
        // overrides are restored afterward so the user's edits remain.
        val savedTemplateId = updatedP.lastTransmissionTemplateId
        if (savedTemplateId != null) {
            val template = _transmissionTemplates.value.firstOrNull { it.id == savedTemplateId }
            if (template != null) {
                applyTransmissionTemplateInternal(template, persistTemplateMetadata = false)
            } else {
                Log.w("EditorViewModel", "Saved transmission template '$savedTemplateId' not found in catalog — skipping auto-apply")
            }
        }

        // A manual FX choice overrides only the template's FX, retaining its
        // filter and transition. Non-null with a null effect id is an explicit clear.
        updatedP.manualFxOverride?.let { savedFx ->
            activeFxSelectionRequest++
            val normalizedFx = savedFx.copy(
                intensity = savedFx.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f,
                speed = savedFx.speed.takeIf { it.isFinite() }?.coerceIn(0.1f, 4f) ?: 1f
            )
            _state.update { state ->
                state.copy(
                    project = state.project?.copy(manualFxOverride = normalizedFx),
                    activeFxId = normalizedFx.effectId,
                    fxIntensity = normalizedFx.intensity,
                    fxSpeed = normalizedFx.speed
                )
            }
        }

        // A saved manual LUT choice supersedes only the template filter.
        // A non-null override with filterId=null is an explicit Original.
        updatedP.manualLutOverride?.let { savedLut ->
            val normalizedLut = savedLut.copy(
                intensity = savedLut.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            )
            _state.update { state ->
                state.copy(
                    project = state.project?.copy(manualLutOverride = normalizedLut),
                    activeFilterId = normalizedLut.filterId,
                    filterIntensity = normalizedLut.intensity
                )
            }
        }
    }
}


internal fun EditorViewModel.loadLuts() {
    _luts.value = repo.loadLutPresets()
    _transitions.value = repo.loadTransitionPresets()
    _fx.value = repo.loadFxPresets()
    context?.let { ctx ->
        viewModelScope.launch(Dispatchers.IO) {
            val imported = com.apexstudio.app.data.filter.GpuImageLutEngine(ctx).loadCustomPresets()
            _state.update { state ->
                state.copy(customImportedLuts = (imported + state.customImportedLuts).distinctBy { it.id })
            }
        }
    }
}


internal fun EditorViewModel.loadTransmissionTemplates() {
    val mgr = timelineTemplateManager ?: run {
        Log.w("EditorViewModel", "TimelineTemplateManager unavailable — transmission catalog empty")
        _transmissionTemplates.value = ShortsTemplateCatalog.asTransmissionTemplates()
        return
    }
    try {
        val raw = mgr.loadTransmissionTemplatesRaw()
        val stats = mgr.parseTransmissionTemplatesWithStats(raw)
        _transmissionTemplates.value = stats.templates + ShortsTemplateCatalog.asTransmissionTemplates()
        if (stats.skippedCount > 0) {
            Log.w(
                "EditorViewModel",
                "transmission_templates.json: ${stats.skippedCount} entries skipped " +
                    "(unknown LUT or FX id) — ids: ${stats.skippedIds.joinToString()}"
            )
        }
    } catch (e: Exception) {
        Log.w("EditorViewModel", "loadTransmissionTemplates failed", e)
        _transmissionTemplates.value = ShortsTemplateCatalog.asTransmissionTemplates()
    }
}


fun EditorViewModel.onMediaPicked(mediaList: List<com.apexstudio.app.data.picker.MediaMetadata>, replace: Boolean = false) {
    viewModelScope.launch {
        val s = _state.value
        // Phase D: read the pendingAddAsOverlay flag from state so
        // the picker's callback can route the result through either
        // the regular video path or the overlay path. Audio picks
        // (pendingAddAsAudio) are routed into project.audioTracks so
        // they land on the A1 lane — previously the flag was consumed
        // by nothing and audio became invisible ClipType.AUDIO clips
        // that no timeline lane renders.
        val asOverlay = s.pendingAddAsOverlay
        val asAudio = s.pendingAddAsAudio
        val targetLayer = s.pendingAddToLayer?.coerceIn(1, MAX_VIDEO_LAYERS - 1)
        val routedToOverlay = asOverlay || targetLayer != null
        if (asAudio && !replace) {
            mediaList.forEach { meta ->
                val uri = if (context != null) {
                    com.apexstudio.app.data.media.MediaUriResolver.resolvePlayableUri(context!!, meta.uri).toString()
                } else meta.uri
                addAudioTrack(
                    name = meta.name.ifBlank { "Imported Audio" },
                    uri = uri,
                    kind = com.apexstudio.app.domain.model.AudioTrack.Kind.MUSIC,
                    sourceDurationMs = meta.durationMs
                )
            }
            _state.update {
                it.copy(
                    pickedMedia = mediaList,
                    isMediaPickerOpen = false,
                    pendingAddAsOverlay = false,
                    pendingAddAsAudio = false
                )
            }
            return@launch
        }
        val playheadMs = s.playerPositionMs.coerceAtLeast(0L)
        val newClips = mutableListOf<com.apexstudio.app.domain.model.MediaClip>()
        val occupiedOverlayLayers = s.project?.clips.orEmpty()
            .filter { it.isOverlayLayerClip }
            .map { it.trackIndex }
            .toMutableSet()
        for (meta in mediaList) {
            val resolvedMeta = if (context != null) {
                meta.copy(uri = com.apexstudio.app.data.media.MediaUriResolver.resolvePlayableUri(context!!, meta.uri).toString())
            } else meta
            // Overlay (PiP) add path: the picked media becomes an
            // OVERLAY clip on a dedicated overlay track at the
            // playhead — NOT at 00:00 (the old behaviour, which made
            // new overlays invisible whenever the playhead was past
            // their span). Images get a 5s default (CapCut-style);
            // videos keep their source length. The intrinsic aspect
            // is stored so the preview box and the export PiP box
            // never stretch the media into the legacy 16:9 box.
            // Video overlays are audible at unity gain; image
            // overlays have no audio (volume ignored).
            val isOverlayPick = targetLayer != null || asOverlay
            // Overlay media is persisted into app-private storage
            // BEFORE the clip is created: a picked content:// URI
            // carries only a grant-scoped read permission, so a saved
            // project referencing the original URI can go unreadable
            // after process death — the preview then shows a black
            // box and the overlay is uneditable. The copy is
            // best-effort (falls back to the original URI) and runs
            // on IO so the add path never blocks the UI thread.
            val effectiveMeta = if (isOverlayPick && context != null) {
                val persisted = com.apexstudio.app.data.picker.persistPickedMediaToAppStorage(
                    context!!, resolvedMeta.uri, resolvedMeta.name
                )
                resolvedMeta.copy(uri = persisted)
            } else resolvedMeta
            val created = mediaPicker?.toMediaClip(effectiveMeta, s.project?.clips?.size ?: 0)
            if (isOverlayPick && created != null) {
                val isImage = resolvedMeta.type == ClipType.IMAGE
                val overlayDurationMs = if (isImage) 5_000L else created.durationMs.coerceAtLeast(500L)
                val aspect = effectiveMeta.sourceDisplayAspectRatio ?: (16f / 9f)
                // Each newly added overlay gets its own track below earlier
                // overlays (ascending trackIndex) so it stacks on top in
                // preview and export; explicit layer callers still win.
                val layer = nextOverlayImportLayer(targetLayer, occupiedOverlayLayers)
                occupiedOverlayLayers += layer
                newClips += created.copy(
                    type = ClipType.OVERLAY,
                    trackIndex = layer,
                    timelineOffsetMs = playheadMs,
                    durationMs = overlayDurationMs,
                    trimStartMs = 0L,
                    trimEndMs = overlayDurationMs,
                    overlayAspect = aspect,
                    overlayVolume = if (isImage) 0f else 1f,
                    // New overlays land centred in the frame (CapCut
                    // behaviour) instead of the legacy bottom-right
                    // PiP corner, where a tall preview could push the
                    // box under the transport/timeline chrome and the
                    // user saw no overlay at all.
                    pipX = 0.5f,
                    pipY = 0.5f,
                    // Readable default size, not the legacy 25% corner
                    // thumbnail (Prince, 17 Dec 2026: overlay chhota
                    // cyan box corner mein dikh raha tha).
                    pipScale = DEFAULT_OVERLAY_SCALE
                )
            } else if (created != null) {
                // Main-track videos start edge-to-edge in the composition frame.
                // Overlay media keeps its own aspect/box behavior; saved projects
                // retain their FIT default unless the user changes it.
                newClips += withImportedMainVideoFitDefault(created)
            }
        }
        val clipsBeforeImport = s.project?.clips.orEmpty()
        // The generated preview clip is test media: it must never survive a real
        // import (main or overlay), or it would sit under the new stock clip.
        val existingClips = if (replace) emptyList() else clipsBeforeImport.filterNot { isGeneratedSampleClip(it) }

        // T3 (LN-6/LN-7): main-track media inserts AT THE PLAYHEAD instead
        // of always appending. The insertion index is the main clip at /
        // under the playhead (compound units insert after the whole unit —
        // see TimelineInsertMath); when ripple editing is on, downstream
        // overlays / audio tracks / markers shift by the inserted duration
        // using the same ripple machinery as trim / delete / duplicate.
        // Adjustment layers are NOT in that ripple set (trim/delete leave
        // them time-anchored too), so they are deliberately untouched here.
        // Overlay picks keep their at-playhead placement above; replace
        // and empty-project imports keep the plain append.
        // Classify the picks by intent: on the non-overlay route, VIDEO /
        // IMAGE picks are main-track media (their stored trackIndex is
        // only normalized on project load, so isMainTrack would misread
        // a fresh pick whose picker-assigned index is not 0).
        val mainNewClips = newClips.filter {
            it.type == ClipType.VIDEO || it.type == ClipType.IMAGE
        }
        val otherNewClips = newClips.filterNot {
            it.type == ClipType.VIDEO || it.type == ClipType.IMAGE
        }
        var rippledAudioTracks: List<com.apexstudio.app.domain.model.AudioTrack>? = null
        var rippledMarkers: List<com.apexstudio.app.domain.model.TimelineMarker>? = null
        val updatedClips: List<com.apexstudio.app.domain.model.MediaClip> =
            if (!routedToOverlay && !replace && mainNewClips.isNotEmpty() && existingClips.isNotEmpty()) {
                val existingMain = existingClips.filter(::isMainTrack)
                val plan = com.apexstudio.app.ui.components.mainInsertPlanAtPlayhead(
                    existingMain, playheadMs
                )
                val insertedDuration = mainNewClips.sumOf { it.effectiveDurationMs() }
                val rippledExisting = if (s.rippleEditing && insertedDuration > 0L &&
                    plan.mainIndex < existingMain.size
                ) {
                    rippledAudioTracks = rippleAudioTracks(
                        s.project?.audioTracks.orEmpty(), plan.anchorMs, insertedDuration
                    )
                    rippledMarkers = com.apexstudio.app.domain.model.TimelineMarkerOps
                        .shiftForRipple(s.project?.markers.orEmpty(), plan.anchorMs, insertedDuration)
                    rippleOverlays(existingClips, plan.anchorMs, insertedDuration)
                } else existingClips
                // Position in the full clip list: just before the main clip
                // the plan points at (or the end when appending).
                val targetMainId = existingMain.getOrNull(plan.mainIndex)?.id
                val fullIndex = if (targetMainId == null) rippledExisting.size
                    else rippledExisting.indexOfFirst { it.id == targetMainId }
                        .takeIf { it >= 0 } ?: rippledExisting.size
                rippledExisting.toMutableList().apply {
                    addAll(fullIndex, mainNewClips)
                    addAll(otherNewClips)
                }
            } else {
                existingClips + newClips
            }
        val hasExistingMainVideo = existingClips.any {
            it.type == ClipType.VIDEO && it.trackIndex == 0
        }
        val importedMainAspect = if (!routedToOverlay && (replace || !hasExistingMainVideo)) {
            projectAspectRatioFromMedia(mediaList)
        } else null
        val projectAspect = when {
            routedToOverlay -> s.project?.videoAspectRatio
            replace -> importedMainAspect
            else -> s.project?.videoAspectRatio ?: importedMainAspect
        }
        val updatedProject = s.project?.copy(
            clips = updatedClips,
            videoAspectRatio = projectAspect,
            audioTracks = rippledAudioTracks ?: s.project?.audioTracks.orEmpty(),
            markers = rippledMarkers ?: s.project?.markers.orEmpty()
        )
        // Unified duration (was MAX of raw durations -> playhead raced
        // on multi-clip timelines). A fresh clip always plays at 1x, so
        // drop any stale global speed left over from another clip.
        val maxDuration = computeTimelineDurationMs(updatedClips, rippledAudioTracks ?: s.project?.audioTracks ?: emptyList(), s.project?.transitions ?: emptyList())
        // A stale playhead from a longer previous project must not survive a
        // shorter import: the transport/timeline would render past the last frame.
        val safePlayheadMs = playheadMs.coerceAtMost(maxDuration)

        // Immediate state update so video preview loads in 0ms without delay
        // Undo: adding clips is undoable — snapshot BEFORE the mutation.
        if (newClips.isNotEmpty()) pushUndo()
        _state.update {
            it.copy(
                project = updatedProject,
                durationMs = maxDuration,
                playerPositionMs = safePlayheadMs,
                currentTimeMs = safePlayheadMs,
                pickedMedia = mediaList,
                isMediaPickerOpen = false,
                selectedClipId = when {
                    // Overlay picks select the new overlay (so the clip
                    // bar + properties panel target it, not the old clip).
                    asOverlay || targetLayer != null -> newClips.firstOrNull()?.id
                    replace -> newClips.firstOrNull()?.id
                    it.selectedClipId != null -> it.selectedClipId
                    else -> newClips.firstOrNull()?.id
                },
                // Overlay adds pause on the overlay's first frame so
                // it is visible in the preview immediately for
                // positioning; auto-playing ran the playhead past a
                // short image overlay's 5s window before the user
                // could see it. Main-track adds keep auto-playing.
                isPlaying = !(asOverlay || targetLayer != null),
                // Phase D: register the freshly added overlay so the
                // preview layer starts rendering it immediately, and
                // select it on the PiP canvas so its edit handles show.
                // Multi-layer: a clip routed to a specific layer also
                // registers as the active overlay for instant preview.
                overlayClipId = if (asOverlay || targetLayer != null) {
                    newClips.firstOrNull()?.id ?: it.overlayClipId
                } else it.overlayClipId,
                selectedOverlayClipId = if (asOverlay || targetLayer != null) {
                    newClips.firstOrNull()?.id ?: it.selectedOverlayClipId
                } else it.selectedOverlayClipId,
                overlayTransform = if (asOverlay || targetLayer != null) {
                    com.apexstudio.app.presentation.state.OverlayTransform.Identity
                } else it.overlayTransform,
                pendingAddAsOverlay = false,
                pendingAddAsAudio = false,
                pendingAddToLayer = null,
                playbackSpeed = 1f,
                // The layer now holds clips: drop it from the empty-layer set.
                extraVideoLayers = if (targetLayer != null) it.extraVideoLayers - targetLayer else it.extraVideoLayers
            )
        }
        if (importedMainAspect != null) {
            ProjectAspectRatio.exportPreset(projectAspect)?.let { preset ->
                _export.update { current ->
                    current.copy(settings = current.settings.copy(aspectRatio = preset))
                }
            }
        }
        if (rippledAudioTracks != null) {
            _audio.update { it.copy(tracks = _state.value.project?.audioTracks.orEmpty()) }
        }
        persistProject()

        // Adding an image/audio clip does not change the main video's waveform;
        // avoid starting a redundant MediaCodec decode for the existing video.
        val mainVideoWasAdded = newClips.any { it.type == ClipType.VIDEO }
        val firstVideo = updatedClips.firstOrNull { it.type == ClipType.VIDEO }
        // Asynchronously analyze audio waveform in background without blocking video preview
        if (mainVideoWasAdded && firstVideo != null && context != null) {
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val wf = mediaAnalyzer?.analyzeAudioWaveform(
                        firstVideo.uri, context,
                        sampleCount = 200,
                        trimStartMs = firstVideo.trimStartMs,
                        trimEndMs = firstVideo.trimEndMs
                    )?.samples ?: FloatArray(0)
                    if (wf.isNotEmpty()) {
                        _state.update { it.copy(audioWaveform = wf) }
                    }
                } catch (e: Exception) {
                    Log.w("EditorViewModel", "Waveform analysis failed", e)
                }
            }
            // Picker metadata already includes the source ratio for normal imports.
            // Probe only when the persisted/import metadata is absent or invalid.
            val hasValidImportedAspect = projectAspect
                ?.let { it.isFinite() && it in 0.1f..10f } == true
            if (!hasValidImportedAspect) viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                try {
                    val ratio = detectVideoAspectRatio(context!!, firstVideo.uri)
                    if (ratio != null && ratio > 0) {
                        applyDetectedProjectVideoAspectRatio(ratio)
                        persistProject()
                        Log.d("EditorViewModel", "Auto-detected video aspect ratio: $ratio")
                    }
                } catch (e: Exception) {
                    Log.w("EditorViewModel", "Aspect ratio detection failed", e)
                }
            }
        }

        for (clip in newClips) {
            if (clip.type == ClipType.VIDEO && context != null) {
                loadClipThumbnails(clip)
            }
        }
    }
}


/**
 * One resident decoded strip: the frames themselves plus the key they
 * were decoded for, so re-trimming a clip is detected and re-decoded
 * instead of serving frames from the old trim window.
 */
private class ClipThumbStrip(
    val storeKey: String,
    val frames: List<Pair<Long, android.graphics.Bitmap>>
)

/**
 * Bounded LRU of decoded per-clip thumbnail strips (Bug 1).
 *
 * Replaces an unbounded `Map` on `_thumbnails` that a new clip was only
 * ever ADDED to, so bitmaps of deleted clips stayed pinned for the life
 * of the process. Eviction order here is by last update (entries are
 * written from `Dispatchers.IO` on load, never read through `get`);
 * 40 clips is far past a realistic project while still guaranteeing the
 * map cannot grow without limit.
 */
private val clipThumbStrips =
        com.apexstudio.editor.thumbnail.ThumbnailStripLru<String, ClipThumbStrip>(40)

private val clipThumbJobs = java.util.WeakHashMap<EditorViewModel, MutableMap<String, Job>>()

/**
 * Extract the thumbnail strip for [clip] off the main thread and mirror
 * it into `_thumbnails` for the UI.
 *
 * Bug 1 (timeline filmstrip blank after the first few seconds):
 * the frame count is now derived from THIS CLIP'S OWN DURATION —
 * A small fixed strip (at most 24 frames) is sampled across the full clip
 * duration, so long imports do not eagerly decode hundreds of frames while
 * the video layer still stays covered end-to-end.
 *
 * Nothing here blocks the UI: the decode runs on `Dispatchers.IO`, the
 * result is served from the LRU when the same trim is loaded again, and
 * strips belonging to clips that have left the project are pruned on
 * every publish so state cannot grow without bound.
 */
internal fun EditorViewModel.loadClipThumbnails(clip: MediaClip) {
    val ctx = context ?: return
    val owner = this
    val job = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO, start = CoroutineStart.LAZY) {
        try {
            val playableUri = com.apexstudio.app.data.media.MediaUriResolver
                .resolvePlayableUri(ctx, clip.uri).toString()
            val durationMs = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1000L)
            val frameCount = VideoThumbnailExtractor.MAX_EAGER_THUMBS_PER_CLIP
            val storeKey = "${clip.id}|${clip.trimStartMs}|${clip.trimEndMs}|$frameCount"
            val cached = clipThumbStrips.peek(clip.id)
            if (cached == null || cached.storeKey != storeKey) {
                val decoded = VideoThumbnailExtractor.extractStrip(
                    context = ctx,
                    videoUri = playableUri,
                    durationMs = durationMs,
                    count = frameCount
                )
                clipThumbStrips.put(clip.id, ClipThumbStrip(storeKey, decoded))
            }
            // Drop strips for clips the user has deleted — this, not the
            // cap, is what an unbounded map could never do.
            val liveIds = _state.value.project?.clips?.mapTo(HashSet<String>()) { it.id }
                ?: HashSet<String>()
            if (liveIds.isNotEmpty()) {
                clipThumbStrips.keys().filter { it !in liveIds }
                    .forEach { clipThumbStrips.remove(it) }
            }
            _thumbnails.update {
                clipThumbStrips.snapshot().mapValues { (_, entry) -> entry.frames }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("EditorViewModel", "Thumbnail extraction failed for ${clip.id}", e)
        } finally {
            val finishedJob = kotlinx.coroutines.currentCoroutineContext()[Job]
            synchronized(clipThumbJobs) {
                clipThumbJobs[owner]?.let { jobs ->
                    if (jobs[clip.id] === finishedJob) {
                        jobs.remove(clip.id)
                    }
                    if (jobs.isEmpty()) clipThumbJobs.remove(owner)
                }
            }
        }
    }
    synchronized(clipThumbJobs) {
        val jobs = clipThumbJobs.getOrPut(owner) { mutableMapOf() }
        jobs.remove(clip.id)?.cancel()
        jobs[clip.id] = job
        job.start()
    }
}


fun EditorViewModel.flushProject() = persistProject()


internal fun EditorViewModel.persistProject(
    importLegacyAnimation: Boolean = false,
    refreshLegacyClipFields: Boolean = false,
    refreshLegacyAudioFields: Boolean = false,
    refreshLegacyTextStickerFields: Boolean = false,
    refreshLegacyDrawingClipIds: Set<String> = emptySet()
) {
    val snapshot = _state.value.project ?: return
    val repo = projectRepository ?: return
    // Phase 3: stamp edit time so History sorts correctly.
    val stamped = snapshot.syncSharedTimeline(
        importLegacyAnimation = importLegacyAnimation,
        refreshLegacyClipFields = refreshLegacyClipFields,
        refreshLegacyAudioFields = refreshLegacyAudioFields,
        refreshLegacyTextStickerFields = refreshLegacyTextStickerFields,
        refreshLegacyDrawingClipIds = refreshLegacyDrawingClipIds
    ).copy(lastEditedMs = System.currentTimeMillis())
    _state.update {
        it.copy(project = stamped, projectSaveStatus = ProjectSaveStatus.SAVING, projectSaveError = null)
    }
    // Freeze-frame orphan GC on save (undo/redo snapshots keep their files).
    collectFreezeFrameOrphans(stamped)
    // Nested-clip orphan GC on save (same undo/redo reference rule).
    collectNestedClipOrphans(stamped)
    viewModelScope.launch {
        try {
            repo.saveProject(stamped)
            markAutoSaved()
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Auto-save failed", e)
            _state.update {
                it.copy(projectSaveStatus = ProjectSaveStatus.ERROR, projectSaveError = "Tap to retry saving.")
            }
        }
    }
}

/**
 * Phase 3: saves the current project as a named draft.
 * Drafts appear in the Drafts tab and can be resumed/deleted.
 */
fun EditorViewModel.saveDraft(name: String? = null) {
    val snapshot = _state.value.project ?: return
    val repo = projectRepository ?: return
    val draft = snapshot.syncSharedTimeline().copy(
        name = name?.takeIf { it.isNotBlank() } ?: snapshot.name,
        isDraft = true,
        lastEditedMs = System.currentTimeMillis()
    )
    _state.update {
        it.copy(project = draft, projectSaveStatus = ProjectSaveStatus.SAVING, projectSaveError = null)
    }
    viewModelScope.launch {
        try {
            repo.saveProject(draft)
            markAutoSaved()
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Draft save failed", e)
            _state.update {
                it.copy(projectSaveStatus = ProjectSaveStatus.ERROR, projectSaveError = "Tap to retry saving.")
            }
        }
    }
}

/** Phase 3: deletes a project/draft by id. */
fun EditorViewModel.deleteSavedProject(projectId: String) {
    val repo = projectRepository ?: return
    viewModelScope.launch {
        try {
            // Snapshot the deleted project's URIs BEFORE deleting it,
            // minus URIs still referenced by other projects (shared
            // media must survive), so its persisted project_media
            // copies can be reclaimed (Kilo) without breaking others.
            var ownedUris: List<String> = emptyList()
            val ctx = context
            if (ctx != null) {
                try {
                    val all = repo.loadAll().first()
                    val deleted = all.firstOrNull { it.id == projectId }
                    if (deleted != null) {
                        val others = all.filter { it.id != projectId }
                            .flatMap { it.clips.map { c -> c.uri } + it.audioTracks.map { t -> t.uri } }
                            .toSet()
                        ownedUris = (deleted.clips.map { it.uri } + deleted.audioTracks.map { it.uri })
                            .filter { it !in others }
                    }
                } catch (e: Exception) {
                    Log.w("EditorViewModel", "Persisted-media snapshot on delete failed", e)
                }
            }
            repo.deleteProject(projectId)
            if (ctx != null && ownedUris.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    com.apexstudio.app.data.picker.deletePersistedMediaForUris(ctx, ownedUris)
                }
            }
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Delete failed", e)
        }
    }
}

/** Phase 3: opens a saved project/draft in the editor. */
fun EditorViewModel.openSavedProject(project: com.apexstudio.app.domain.model.Project) {
    flushProject()
    val (normalizedProject, playheadMs) = sanitizeProjectForOpen(
        project,
        _state.value.playerPositionMs.coerceAtLeast(0L)
    )
    val fx = normalizedProject.audioEffects
    _audio.update {
        it.copy(
            tracks = normalizedProject.audioTracks,
            isMuted = normalizedProject.originalVideoMuted,
            volume = fx.volume.coerceIn(0f, 1f),
            lowEQ = fx.lowEQ.coerceIn(-1500, 1500).toShort(),
            midEQ = fx.midEQ.coerceIn(-1500, 1500).toShort(),
            highEQ = fx.highEQ.coerceIn(-1500, 1500).toShort(),
            pitchSemitones = fx.pitchSemitones.coerceIn(-12f, 12f),
            reverbEnabled = fx.reverbEnabled,
            reverbPreset = fx.reverbPreset.coerceIn(0, 6).toShort(),
            echoEnabled = fx.echoEnabled,
            bassBoostEnabled = fx.bassBoostEnabled,
            bassBoostStrength = fx.bassBoostStrength.coerceIn(0, 1000).toShort(),
        )
    }
    applyAudioPitchToMainPlayer(fx.pitchSemitones.coerceIn(-12f, 12f))
    _state.update {
        it.copy(
            project = normalizedProject,
            adjustments = normalizedProject.videoAdjustments,
            durationMs = normalizedProject.durationMs,
            playerPositionMs = playheadMs,
            currentTimeMs = playheadMs
        )
    }
    persistProject()
}

/**
 * Normalize a project before it becomes the editor state (saved-project
 * open path): drop the synthetic preview clip, rebuild the shared typed
 * timeline, recompute the real total duration and clamp the playhead.
 * A stale persisted `durationMs` (e.g. 05:00 for a ~5s project) or a
 * playhead past the last frame must never resurface on open.
 */
internal fun sanitizeProjectForOpen(
    project: com.apexstudio.app.domain.model.Project,
    playheadMs: Long
): Pair<com.apexstudio.app.domain.model.Project, Long> {
    val cleanClips = project.clips.filterNot { isGeneratedSampleClip(it) }
    val normalized = project.copy(
        clips = normalizeOverlayTrackIndices(cleanClips)
    ).syncSharedTimeline(
        importLegacyAnimation = true,
        refreshLegacyClipFields = true
    )
    val duration = computeTimelineDurationMs(
        normalized.clips,
        project.audioTracks,
        project.transitions
    )
    val playhead = playheadMs.coerceIn(0L, duration)
    return normalized.copy(durationMs = duration) to playhead
}


fun EditorViewModel.analyzeAudio(uri: String) {
    viewModelScope.launch {
        val data = mediaAnalyzer?.analyzeAudioWaveform(uri, context ?: return@launch)
        data?.samples?.let { setWaveformSamples(it) }
    }
}


/**
 * Detects the source video's aspect ratio (width / height) using
 * MediaMetadataRetriever. Returns null if detection fails.
 * Handles rotation metadata (90/270° swaps width/height).
 */
internal fun detectVideoAspectRatio(context: android.content.Context, uri: String): Float? {
    val retriever = android.media.MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, android.net.Uri.parse(uri))
        val w = retriever.extractMetadata(
            android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
        )?.toIntOrNull() ?: 0
        val h = retriever.extractMetadata(
            android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
        )?.toIntOrNull() ?: 0
        val rotation = retriever.extractMetadata(
            android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
        )?.toIntOrNull() ?: 0
        if (w > 0 && h > 0) {
            // 90° or 270° rotation swaps dimensions.
            val (ew, eh) = if (rotation == 90 || rotation == 270) h to w else w to h
            ew.toFloat() / eh.toFloat()
        } else null
    } catch (e: Exception) {
        android.util.Log.w("EditorViewModel", "detectVideoAspectRatio failed for $uri", e)
        null
    } finally {
        try { retriever.release() } catch (_: Exception) {}
    }
}
