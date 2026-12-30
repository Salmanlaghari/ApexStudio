package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.domain.model.timeline.collectAllTimecodes
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.apexstudio.app.ai.audio.AudioIntelligence
import com.apexstudio.app.data.audio.AudioBeatDetector
import com.apexstudio.app.data.audio.PcmAudioExtractor
import com.apexstudio.app.data.audio.AudioAutoDuckTimeline
import com.apexstudio.app.data.export.AudioExportSourceProbe


import com.apexstudio.app.domain.model.timeline.applyLegacyAudioTrackChanges
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
fun EditorViewModel.openAudioMixer() = _state.update { it.copy(audioMixerOpen = true) }

fun EditorViewModel.closeAudioMixer() = _state.update { it.copy(audioMixerOpen = false) }


fun EditorViewModel.setAudioBpm(b: Int) {
    val safeBpm = b.coerceIn(60, 240)
    _audio.update { it.copy(bpm = safeBpm) }
    _state.update { it.copy(bpm = safeBpm) }
}


fun EditorViewModel.toggleSnapToBeat() {
    val next = !_state.value.snapToBeat
    _state.update { it.copy(snapToBeat = next) }
}

fun EditorViewModel.openBeatSyncPanel() {
    _state.update { it.copy(beatSyncPanelOpen = true) }
}

fun EditorViewModel.closeBeatSyncPanel() {
    _state.update { it.copy(beatSyncPanelOpen = false) }
}

fun EditorViewModel.openObjectTrackingPanel() {
    _state.update { it.copy(objectTrackingPanelOpen = true) }
}

fun EditorViewModel.closeObjectTrackingPanel() {
    _state.update { it.copy(objectTrackingPanelOpen = false) }
}


fun EditorViewModel.toggleMagneticSnapping() {
    val next = !_state.value.magneticSnapping
    _state.update { it.copy(magneticSnapping = next) }
}

/** Toggle whether V1 length edits carry downstream overlay and audio placements with them. */
fun EditorViewModel.toggleRippleEditing() {
    val next = !_state.value.rippleEditing
    _state.update { it.copy(rippleEditing = next) }
}

/**
 * Magnetically snaps [timeMs] to adjacent cut points, keyframes, or beat drop markers
 * if within [snapThresholdMs].
 */
fun EditorViewModel.findMagneticSnapPoint(
    timeMs: Long,
    snapThresholdMs: Long = 150L,
    excludeClipId: String? = null
): Long {
    val state = _state.value
    if (!state.magneticSnapping) {
        if (state.snapToBeat) return findNearestBeat(timeMs)
        // Markers remain snap targets even with magnetic snapping off, as
        // long as their own toggle is on.
        val project = state.project
        return if (state.snapToMarkersEnabled && project != null) {
            nearestTimelineSnap(timeMs, snapThresholdMs, project.markers.map { it.timeMs })
        } else timeMs
    }
    val candidates = mutableListOf<Long>()
    val project = state.project
    if (project != null) {
        // Timeline markers are snap targets for scrubbing and clip-edge
        // drag/trim alike — both go through this candidate list.
        if (state.snapToMarkersEnabled) {
            candidates.addAll(project.markers.map { it.timeMs })
        }
        // The typed timeline is canonical for every lane/property. Keep the legacy
        // candidates below as a compatibility safety net while old editors migrate.
        candidates.addAll(project.timeline.collectAllTimecodes())
        var accMs = 0L
        candidates.add(0L)
        for (clip in project.clips) {
            val end = if (clip.trimEndMs == Long.MAX_VALUE) clip.durationMs else clip.trimEndMs
            if (clip.trimStartMs >= 0L && end >= clip.trimStartMs) {
                val duration = SpeedCurveMath.effectiveDurationMs(
                    end - clip.trimStartMs, SpeedCurveMath.sanitize(clip.speedPoints)
                )
                val isMovingClip = clip.id == excludeClipId
                when {
                    clip.type == ClipType.OVERLAY -> {
                        // Overlays are placed independently; they never advance V1.
                        val start = clip.timelineOffsetMs.coerceAtLeast(0L)
                        if (!isMovingClip) {
                            candidates.add(start)
                            candidates.add(saturatedSnapEnd(start, duration))
                        }
                    }
                    clip.trackIndex == 0 && (clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE) -> {
                        accMs = saturatedSnapEnd(accMs, duration)
                        if (!isMovingClip) candidates.add(accMs)
                    }
                }
            }
            // Persisted clip keyframes and timeline diamonds use absolute project time.
            if (clip.id != excludeClipId) candidates.addAll(clip.keyframes.keyframes.map { it.timeMs })
        }
    }
    if (state.snapToBeat) {
        candidates.addAll(state.beatMarkersMs)
    }
    return nearestTimelineSnap(timeMs, snapThresholdMs, candidates)
}

private fun saturatedSnapEnd(startMs: Long, durationMs: Long): Long =
    if (durationMs > Long.MAX_VALUE - startMs) Long.MAX_VALUE else startMs + durationMs

/** Non-negative timeline differences cannot overflow; abs(a - b) for arbitrary Longs can. */
private fun nearestTimelineSnap(timeMs: Long, thresholdMs: Long, candidates: List<Long>): Long {
    if (timeMs < 0L || thresholdMs < 0L) return timeMs
    var closest = timeMs
    var closestDistance = Long.MAX_VALUE
    var found = false
    for (candidate in candidates) {
        if (candidate < 0L) continue
        val distance = if (candidate >= timeMs) candidate - timeMs else timeMs - candidate
        if (distance <= thresholdMs && (!found || distance < closestDistance ||
                (distance == closestDistance && candidate < closest))) {
            closest = candidate
            closestDistance = distance
            found = true
        }
    }
    return closest
}

fun EditorViewModel.findNearestBeat(timeMs: Long): Long {
    val s = _state.value
    if (!s.snapToBeat) return timeMs
    return nearestTimelineSnap(timeMs, s.beatSnapThresholdMs, s.beatMarkersMs)
}

/** Beat-sync sensitivity: larger threshold = snaps from farther away. */
fun EditorViewModel.setBeatSnapThresholdMs(ms: Long) {
    _state.update { it.copy(beatSnapThresholdMs = ms.coerceIn(60L, 1000L)) }
}

// Phase E: voice-changer + audio effects. setPitch translates
// semitones to PlaybackParameters.pitch via 2^(semitones/12) and
// writes it to the main ExoPlayer so the preview reflects the
// change. enableReverb / enableEcho / enableBassBoost gate the
// matching android.media.audiofx classes inside AudioEngine and
// the export pipeline picks them up via the same state fields.
private fun EditorViewModel.persistAudioEffectsFromState() {
    val a = _audio.value
    val project = _state.value.project ?: return
    val fx = com.apexstudio.app.domain.model.ProjectAudioEffects(
        volume = a.volume.coerceIn(0f, 1f),
        lowEQ = a.lowEQ,
        midEQ = a.midEQ,
        highEQ = a.highEQ,
        pitchSemitones = a.pitchSemitones.coerceIn(-12f, 12f),
        reverbEnabled = a.reverbEnabled,
        reverbPreset = a.reverbPreset.coerceIn(0, 6).toShort(),
        echoEnabled = a.echoEnabled,
        bassBoostEnabled = a.bassBoostEnabled,
        bassBoostStrength = a.bassBoostStrength.coerceIn(0, 1000).toShort(),
    )
    if (project.audioEffects == fx) return
    _state.update { it.copy(project = project.copy(audioEffects = fx)) }
    persistProject()
}

fun EditorViewModel.setPitch(semitones: Float) {
    val clamped = semitones.coerceIn(-12f, 12f)
    _audio.update { it.copy(pitchSemitones = clamped) }
    audioEngine?.setPitchSemitones(clamped)
    applyAudioPitchToMainPlayer(clamped)
    persistAudioEffectsFromState()
}


fun EditorViewModel.enableReverb(enabled: Boolean, preset: Short = 0) {
    val safePreset = preset.coerceIn(0, 6).toShort()
    _audio.update { it.copy(reverbEnabled = enabled, reverbPreset = safePreset) }
    audioEngine?.enableReverb(false, safePreset)
    persistAudioEffectsFromState()
}


fun EditorViewModel.enableEcho(enabled: Boolean) {
    _audio.update { it.copy(echoEnabled = enabled) }
    audioEngine?.enableEcho(false)
    persistAudioEffectsFromState()
}


fun EditorViewModel.enableBassBoost(enabled: Boolean, strength: Short = 0) {
    val safeStrength = strength.coerceIn(0, 1000).toShort()
    _audio.update { it.copy(bassBoostEnabled = enabled, bassBoostStrength = safeStrength) }
    audioEngine?.enableBassBoost(false, safeStrength)
    persistAudioEffectsFromState()
}

// Wave 4-F: one-tap voice-changer presets. A preset is just a fixed
// tuple over the same Phase E controls above, applied through the
// same entry points so state, AudioEngine and the preview player all
// stay in sync. Manual tweaks afterwards diverge from the preset and
// the UI chip selection (VoiceEffectPreset.findMatching) clears.
fun EditorViewModel.applyVoiceEffectPreset(preset: com.apexstudio.app.data.audio.VoiceEffectPreset) {
    setPitch(preset.pitchSemitones)
    enableReverb(preset.reverbEnabled, preset.reverbPreset)
    enableEcho(preset.echoEnabled)
    enableBassBoost(preset.bassBoostEnabled, preset.bassBoostStrength)
}

// Phase E: push pitch to the preview ExoPlayer. ExoPlayer exposes
// pitch via PlaybackParameters(speed, pitch). speed stays at 1f
// so we only change the pitch component.

fun EditorViewModel.registerMainPlayerForAudioEffects(p: androidx.media3.exoplayer.ExoPlayer?) {
    mainPlayerRef = p
    // Apply any previously-stored pitch immediately so re-attaching
    // the player preserves the user's setting.
    applyAudioPitchToMainPlayer(_audio.value.pitchSemitones)
}

/** Detach a disposed preview player without clearing a newer registration. */
fun EditorViewModel.unregisterMainPlayerForAudioEffects(p: androidx.media3.exoplayer.ExoPlayer) {
    if (mainPlayerRef === p) registerMainPlayerForAudioEffects(null)
}

internal fun computePlaybackParametersWithPitch(
    currentSpeed: Float,
    semitones: Float,
): androidx.media3.common.PlaybackParameters {
    val safeSpeed = currentSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
    val clampedSemitones = semitones.takeIf { it.isFinite() }?.coerceIn(-12f, 12f) ?: 0f
    val pitch = Math.pow(2.0, (clampedSemitones / 12.0).toDouble()).toFloat()
    return androidx.media3.common.PlaybackParameters(safeSpeed, pitch)
}

internal fun EditorViewModel.applyAudioPitchToMainPlayer(semitones: Float) {
    val p = mainPlayerRef ?: return
    p.playbackParameters = computePlaybackParametersWithPitch(p.playbackParameters.speed, semitones)
}

fun EditorViewModel.toggleMute(trackId: String) = toggleAudioTrackMute(trackId)

fun EditorViewModel.setTrackVolume(trackId: String, vol: Float) = setAudioTrackVolume(trackId, vol)

fun EditorViewModel.setTrackPanning(trackId: String, pan: Float) = setAudioTrackPan(trackId, pan)

fun EditorViewModel.setAudioTrackPan(trackId: String, pan: Float) {
    val safePan = pan.takeIf(Float::isFinite)?.coerceIn(-1f, 1f) ?: 0f
    logAudioTrackMismatch(trackId, "setAudioTrackPan")
    updateAudioTrackBoth(trackId) { it.copy(pan = safePan) }
}

/**
 * Dual-write guard (Kilo): the project list and the mixer list must
 * carry the same track ids. If a setter targets a track missing from
 * either list (diverged / old project), the map would silently do
 * nothing — log a warning so the divergence is visible instead of
 * silently dropping the edit. The lists are re-synced on project
 * load (see loadProject), so a warning here means a genuinely
 * diverged project, not normal operation.
 */
private fun EditorViewModel.logAudioTrackMismatch(trackId: String, where: String) {
    val inProject = _state.value.project?.audioTracks?.any { it.id == trackId } == true
    val inMixer = _audio.value.tracks.any { it.id == trackId }
    if (!inProject || !inMixer) {
        Log.w(
            "EditorViewModel",
            "AudioTrack $trackId missing from ${if (!inProject) "project " else ""}${if (!inMixer) "mixer" else ""} in $where — edit may not apply everywhere"
        )
    }
}


fun EditorViewModel.setLowEQ(gain: Short) {
    val safe = gain.coerceIn(-1500, 1500).toShort()
    // Processed directly by shared VoiceEffectsAudioProcessor (preview == export)
    _audio.update { it.copy(lowEQ = safe) }
    persistAudioEffectsFromState()
}

fun EditorViewModel.setMidEQ(gain: Short) {
    val safe = gain.coerceIn(-1500, 1500).toShort()
    // Processed directly by shared VoiceEffectsAudioProcessor (preview == export)
    _audio.update { it.copy(midEQ = safe) }
    persistAudioEffectsFromState()
}

fun EditorViewModel.setHighEQ(gain: Short) {
    val safe = gain.coerceIn(-1500, 1500).toShort()
    // Processed directly by shared VoiceEffectsAudioProcessor (preview == export)
    _audio.update { it.copy(highEQ = safe) }
    persistAudioEffectsFromState()
}

fun EditorViewModel.setVolume(vol: Float) {
    val safe = vol.coerceIn(0f, 1f)
    audioEngine?.setVolume(safe)
    _audio.update { it.copy(volume = safe) }
    persistAudioEffectsFromState()
}

fun EditorViewModel.toggleMuteEngine() {
    audioEngine?.toggleMute()
    _audio.update { it.copy(isMuted = !it.isMuted) }
}

fun EditorViewModel.toggleSoloEngine() {
    audioEngine?.toggleSolo()
    _audio.update { it.copy(isSolo = !it.isSolo) }
}

fun EditorViewModel.setNoiseReduction(level: Float) {
    audioEngine?.setNoiseReduction(level)
    _audio.update { it.copy(noiseReduction = level) }
}

fun EditorViewModel.toggleEchoCancellation(enabled: Boolean) {
    audioEngine?.toggleEchoCancellation(enabled)
    _audio.update { it.copy(echoCancellation = enabled) }
}

fun EditorViewModel.toggleNoiseSuppression(enabled: Boolean) {
    audioEngine?.toggleNoiseSuppression(enabled)
    _audio.update { it.copy(noiseSuppression = enabled) }
}

fun EditorViewModel.setWaveformSamples(samples: FloatArray) {
    _audio.update { it.copy(waveformSamples = samples) }
}


fun EditorViewModel.setTimelineWaveform(samples: FloatArray) = _state.update {
    it.copy(audioWaveform = samples)
}


fun EditorViewModel.refreshTimelineWaveform(clipId: String) {
    val ctx = context ?: return
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (clip.type != com.apexstudio.app.domain.model.ClipType.VIDEO) {
        setTimelineWaveform(FloatArray(0))
        return
    }
    val analyzer = mediaAnalyzer ?: return
    viewModelScope.launch {
        try {
            val data = analyzer.analyzeAudioWaveform(
                clip.uri, ctx,
                sampleCount = 200,
                trimStartMs = clip.trimStartMs,
                trimEndMs = clip.trimEndMs
            )
            setTimelineWaveform(data.samples)
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Waveform decode failed for ${clip.id}", e)
            setTimelineWaveform(FloatArray(0))
        }
    }
}

fun EditorViewModel.setRecordingState(recording: Boolean) {
    _audio.update { it.copy(isRecording = recording) }
}


fun EditorViewModel.addAudioTrack(
    name: String,
    uri: String,
    kind: AudioTrack.Kind = AudioTrack.Kind.MUSIC,
    sourceDurationMs: Long = 0L,
    startTimeMs: Long = livePlayheadMs(),
    sfxEffectId: String? = null,
    sfxIntensity: Float = 1f
) {
    if (_state.value.project == null) return
    pushUndo()
    val finalDuration = if (sourceDurationMs > 0L) sourceDurationMs else 30000L
    val track = AudioTrack(
        id = java.util.UUID.randomUUID().toString(),
        name = name,
        uri = uri,
        volume = if (kind == AudioTrack.Kind.SFX) 1f else 0.85f,
        kind = kind,
        startTimeMs = startTimeMs.coerceAtLeast(0L),
        sourceDurationMs = finalDuration,
        trimStartMs = 0L,
        trimEndMs = finalDuration,
        sfxEffectId = sfxEffectId.takeIf { kind == AudioTrack.Kind.SFX },
        sfxIntensity = sfxIntensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
    )
    _state.update { s ->
        val p = s.project ?: return@update s
        val updatedTracks = p.audioTracks + track
        val newDuration = computeTimelineDurationMs(p.clips, updatedTracks, p.transitions)
        s.copy(
            project = p.copy(audioTracks = updatedTracks, durationMs = newDuration).syncSharedTimeline(),
            durationMs = newDuration,
            beatMarkersMs = projectBeatMarkers(updatedTracks, s.beatMarkersByTrackUri)
        )
    }
    _audio.update { it.copy(tracks = _state.value.project?.audioTracks.orEmpty()) }
    selectAudioTrack(track.id)
    persistProject()
}


/** Detach the selected V1 clip's embedded audio into one editable A0 waveform track. */
fun EditorViewModel.extractOriginalVideoAudio(clipId: String) {
    val ctx = context
    val initialProject = _state.value.project
    val initialClip = initialProject?.clips?.firstOrNull { it.id == clipId }
    if (ctx == null || initialProject == null || initialClip == null) {
        _audio.update { it.copy(originalVideoAudioNotice = "Select a main-track video clip first.") }
        return
    }
    val sourceUri = initialClip.uri
    val startMs = ClipTimeMapping.projectAtSourceTime(
        initialProject.clips, initialClip, initialClip.trimStartMs
    )
    val preflight = planOriginalVideoAudioExtraction(
        clip = initialClip,
        sourceUri = sourceUri,
        timelineStartMs = startMs,
        existingTracks = initialProject.audioTracks,
        sourceHasAudio = true,
        trackId = "preflight",
    )
    if (preflight is OriginalVideoAudioExtractionPlan.Blocked) {
        _audio.update { it.copy(originalVideoAudioNotice = preflight.reason.userMessage) }
        return
    }

    setPlaying(false)
    _audio.update { it.copy(originalVideoAudioNotice = "Checking source audio…") }
    viewModelScope.launch {
        val hasAudio = withContext(Dispatchers.IO) {
            AudioExportSourceProbe.hasAudio(ctx, sourceUri)
        }
        val latestProject = _state.value.project
        val latestClip = latestProject?.clips?.firstOrNull { it.id == clipId }
        if (latestProject?.id != initialProject.id || latestClip != initialClip) {
            _audio.update { it.copy(originalVideoAudioNotice = "The selected clip changed. Select it again and retry.") }
            return@launch
        }
        val plan = planOriginalVideoAudioExtraction(
            clip = initialClip,
            sourceUri = sourceUri,
            timelineStartMs = startMs,
            existingTracks = latestProject.audioTracks,
            sourceHasAudio = hasAudio,
            trackId = java.util.UUID.randomUUID().toString(),
        )
        if (plan is OriginalVideoAudioExtractionPlan.Blocked) {
            _audio.update { it.copy(originalVideoAudioNotice = plan.reason.userMessage) }
            return@launch
        }

        plan as OriginalVideoAudioExtractionPlan.Ready
        pushUndo()
        var addedTrack: AudioTrack? = null
        var nextDuration: Long? = null
        _state.update { editorState ->
            val project = editorState.project ?: return@update editorState
            val currentClip = project.clips.firstOrNull { it.id == clipId }
            if (project.id != initialProject.id || currentClip != initialClip ||
                project.audioTracks.any { it.sourceVideoClipId == clipId }
            ) return@update editorState

            val tracks = project.audioTracks + plan.track
            val clips = project.clips.map { clip ->
                if (clip.id == clipId) plan.mutedSourceClip else clip
            }
            val duration = computeTimelineDurationMs(clips, tracks, project.transitions)
            addedTrack = plan.track
            nextDuration = duration
            editorState.copy(
                project = project.copy(clips = clips, audioTracks = tracks, durationMs = duration).syncSharedTimeline(),
                durationMs = duration,
                beatMarkersMs = projectBeatMarkers(tracks, editorState.beatMarkersByTrackUri),
                playerPositionMs = editorState.playerPositionMs.coerceAtMost(duration),
                currentTimeMs = editorState.currentTimeMs.coerceAtMost(duration),
            )
        }
        val createdTrack = addedTrack
        val duration = nextDuration
        if (createdTrack == null || duration == null) {
            _audio.update { it.copy(originalVideoAudioNotice = "The project changed before audio could be added. Retry.") }
            return@launch
        }
        _audio.update {
            it.copy(
                tracks = _state.value.project?.audioTracks.orEmpty(),
                originalVideoAudioNotice = "Source audio added to A0 as an editable track; V1 audio is muted.",
            )
        }
        _playerPosition.update { it.coerceAtMost(duration) }
        selectAudioTrack(createdTrack.id)
        persistProject(refreshLegacyClipFields = true)
    }
}

fun EditorViewModel.removeAudioTrack(trackId: String) {
    if (_state.value.project?.audioTracks?.none { it.id == trackId } != false) return
    pushUndo()
    var remainingTracks: List<AudioTrack>? = null
    var remainingDuration: Long? = null
    _state.update { s ->
        val p = s.project ?: return@update s
        val removed = p.audioTracks.firstOrNull { it.id == trackId } ?: return@update s
        val tracks = p.audioTracks.filterNot { it.id == trackId }
        val byUri = if (tracks.any { it.uri == removed.uri }) s.beatMarkersByTrackUri
        else s.beatMarkersByTrackUri - removed.uri
        val restoredClips = if (removed.sourceVideoClipId == null) p.clips else p.clips.map { clip ->
            if (clip.id == removed.sourceVideoClipId && clip.volume <= 0.0001f) {
                clip.copy(volume = if (removed.isMuted) 0f else removed.volume.coerceIn(0f, 1f))
            } else clip
        }
        val duration = computeTimelineDurationMs(restoredClips, tracks, p.transitions)
        remainingTracks = tracks
        remainingDuration = duration
        s.copy(
            project = p.copy(clips = restoredClips, audioTracks = tracks, durationMs = duration).syncSharedTimeline(),
            durationMs = duration,
            beatMarkersByTrackUri = byUri,
            beatMarkersMs = projectBeatMarkers(tracks, byUri),
            beatSourceTrackId = if (s.beatSourceTrackId == trackId) null else s.beatSourceTrackId,
            snapToBeat = if (byUri.isEmpty()) false else s.snapToBeat,
            playerPositionMs = s.playerPositionMs.coerceAtMost(duration),
            currentTimeMs = s.currentTimeMs.coerceAtMost(duration)
        )
    }
    val tracks = remainingTracks ?: return
    val duration = remainingDuration ?: return
    _audio.update { it.copy(tracks = tracks) }
    _playerPosition.update { it.coerceAtMost(duration) }
    persistProject()
}


fun EditorViewModel.setAudioTrackVolume(trackId: String, vol: Float) {
    // Dual-write: preview + video export read project.audioTracks,
    // the mixer UI reads _audio.tracks, and persistence saves the
    // project. Writing only _audio (the old behaviour) made mixer
    // volume edits silently vanish — audible nowhere, lost on
    // reopen, absent from export. See setAudioTrackVolumeFull.
    val safe = vol.coerceIn(0f, 1f)
    logAudioTrackMismatch(trackId, "setAudioTrackVolume")
    updateAudioTrackBoth(trackId) { it.copy(volume = safe) }
}


/**
 * CapCut-style volume animation for music/SFX tracks: per-point
 * volume keyframes over timeline time (distinct from fade in/out,
 * which are envelope ramps at the track edges).
 *
 * - [addAudioVolumeKeyframe]: MANUAL first keyframe at [timeMs],
 *   pinning the current effective volume. Discrete, undoable.
 * - [upsertAudioVolumeKeyframe]: auto-keyframe — a keyframe within
 *   150ms of [timeMs] is updated in place; otherwise a new keyframe
 *   is inserted (one undo entry) when the track already has
 *   keyframes. Returns false (no-op) when the track has no volume
 *   keyframes yet — the first keyframe stays manual.
 * - [setAudioTrackVolumeAuto]: mixer-slider entry point — routes to
 *   the keyframe upsert when the track has volume keyframes, else to
 *   the existing scalar [setAudioTrackVolume] (behaviour unchanged).
 * - [removeAudioVolumeKeyframe]: delete one pin (undoable).
 *
 * All four dual-write (project.audioTracks + _audio.tracks) like
 * every other audio setter, so preview, export and persistence can
 * never disagree about a track's volume keyframes.
 */
fun EditorViewModel.addAudioVolumeKeyframe(trackId: String, timeMs: Long) {
    pushUndo()
    logAudioTrackMismatch(trackId, "addAudioVolumeKeyframe")
    updateAudioTrackBoth(trackId) { track ->
        val without = track.volumeKeyframes.filter { it.timeMs != timeMs }
        track.copy(
            volumeKeyframes = (without + VolumeKeyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = timeMs,
                volume = track.effectiveVolumeAt(timeMs)
            )).sortedBy { it.timeMs }
        )
    }
}

fun EditorViewModel.upsertAudioVolumeKeyframe(
    trackId: String,
    timeMs: Long,
    volume: Float
): Boolean {
    val track = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId } ?: return false
    if (track.volumeKeyframes.isEmpty()) return false
    val safe = volume.coerceIn(0f, 1f)
    logAudioTrackMismatch(trackId, "upsertAudioVolumeKeyframe")
    val near = track.volumeKeyframes.minByOrNull { kotlin.math.abs(it.timeMs - timeMs) }
    if (near != null && kotlin.math.abs(near.timeMs - timeMs) <= 150L) {
        updateAudioTrackBoth(trackId) { t ->
            t.copy(
                volumeKeyframes = t.volumeKeyframes.map {
                    if (it.id == near.id) it.copy(volume = safe) else it
                }
            )
        }
        return true
    }
    // New keyframe at the playhead: one undo entry for the insert;
    // subsequent drag ticks update it via the near-keyframe path.
    pushUndo()
    updateAudioTrackBoth(trackId) { t ->
        t.copy(
            volumeKeyframes = (t.volumeKeyframes + VolumeKeyframe(
                id = java.util.UUID.randomUUID().toString(),
                timeMs = timeMs,
                volume = safe
            )).sortedBy { it.timeMs }
        )
    }
    return true
}

fun EditorViewModel.setAudioTrackVolumeAuto(trackId: String, vol: Float, timeMs: Long) {
    val track = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId }
    if (track != null && track.volumeKeyframes.isNotEmpty()) {
        upsertAudioVolumeKeyframe(trackId, timeMs, vol)
    } else {
        setAudioTrackVolume(trackId, vol)
    }
}

fun EditorViewModel.removeAudioVolumeKeyframe(trackId: String, keyframeId: String) {
    pushUndo()
    logAudioTrackMismatch(trackId, "removeAudioVolumeKeyframe")
    updateAudioTrackBoth(trackId) { track ->
        track.copy(volumeKeyframes = track.volumeKeyframes.filter { it.id != keyframeId })
    }
}

/** Dual-write one [AudioTrack] transform to project + mixer lists, then persist. */
private fun EditorViewModel.updateAudioTrackBoth(
    trackId: String,
    transform: (AudioTrack) -> AudioTrack
) {
    val original = _state.value.project ?: return
    val before = original.audioTracks.firstOrNull { it.id == trackId } ?: return
    val after = transform(before)
    val typed = original.timeline.tracks
        .filterIsInstance<com.apexstudio.app.domain.model.timeline.AudioTrack>()
        .firstOrNull { it.id == "shared-audio-$trackId" }
    val updatedTyped = typed?.let { applyLegacyAudioTrackChanges(before, after, it) }
    val updatedTimeline = if (updatedTyped == null) original.timeline else
        original.timeline.copy(tracks = original.timeline.tracks.map {
            if (it.id == updatedTyped.id) updatedTyped else it
        })
    _state.update { s ->
        if (s.project?.id != original.id) return@update s
        val tracks = original.audioTracks.map { if (it.id == trackId) after else it }
        s.copy(
            project = original.copy(audioTracks = tracks, timeline = updatedTimeline),
            beatMarkersMs = projectBeatMarkers(tracks, s.beatMarkersByTrackUri)
        )
    }
    _audio.update { s ->
        s.copy(tracks = s.tracks.map { if (it.id == trackId) after else it })
    }
    persistProject()
}

fun EditorViewModel.toggleAudioTrackMute(trackId: String) {
    if (_state.value.project?.audioTracks?.none { it.id == trackId } != false) return
    pushUndo()
    logAudioTrackMismatch(trackId, "toggleAudioTrackMute")
    val current = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId } ?: return
    updateAudioTrackBoth(trackId) { it.copy(isMuted = !current.isMuted) }
}


fun EditorViewModel.toggleAudioTrackSolo(trackId: String) {
    if (_state.value.project?.audioTracks?.none { it.id == trackId } != false) return
    pushUndo()
    // Dual-write + persist (same split-brain bug as volume: the old
    // _audio-only write never reached preview/export/persistence).
    logAudioTrackMismatch(trackId, "toggleAudioTrackSolo")
    val current = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId } ?: return
    updateAudioTrackBoth(trackId) { it.copy(isSolo = !current.isSolo) }
}


fun EditorViewModel.setAudioTrackTrim(trackId: String, startMs: Long, endMs: Long) {
    // Dual-write + persist (same split-brain bug as volume: the old
    // _audio-only write never reached preview/export/persistence).
    logAudioTrackMismatch(trackId, "setAudioTrackTrim")
    updateAudioTrackBoth(trackId) {
        it.copy(trimStartMs = startMs.coerceAtLeast(0), trimEndMs = endMs.coerceAtLeast(startMs))
    }
}


fun EditorViewModel.setAudioTrackFadeIn(trackId: String, ms: Long) {
    // Dual-write + persist (same split-brain bug as volume).
    logAudioTrackMismatch(trackId, "setAudioTrackFadeIn")
    updateAudioTrackBoth(trackId) { it.copy(fadeInMs = ms.coerceAtLeast(0)) }
}


fun EditorViewModel.setAudioTrackFadeOut(trackId: String, ms: Long) {
    // Dual-write + persist (same split-brain bug as volume).
    logAudioTrackMismatch(trackId, "setAudioTrackFadeOut")
    updateAudioTrackBoth(trackId) { it.copy(fadeOutMs = ms.coerceAtLeast(0)) }
}


fun EditorViewModel.setMuteOriginalVideo(muted: Boolean) {
    val before = _state.value
    val currentProject = before.project
    if (currentProject != null &&
        (currentProject.originalVideoMuted != muted || _audio.value.isMuted != muted)
    ) {
        pushUndo(before, captureAudioMute = true)
    }
    _audio.update { it.copy(isMuted = muted) }
    var projectChanged = false
    _state.update { state ->
        val project = state.project ?: return@update state
        if (project.originalVideoMuted == muted) return@update state
        projectChanged = true
        state.copy(project = project.copy(originalVideoMuted = muted))
    }
    if (projectChanged) persistProject()
}


fun EditorViewModel.splitAudioTrack(trackId: String, atMs: Long) {
    val original = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId } ?: return
    val elapsed = atMs - original.startTimeMs
    val span = original.trimEndMs - original.trimStartMs
    if (elapsed < 100L || elapsed > span - 100L) return
    pushUndo()
    val part2Id = java.util.UUID.randomUUID().toString()
    _state.update { s ->
        val p = s.project ?: return@update s
        val track = p.audioTracks.firstOrNull { it.id == trackId } ?: return@update s
        val splitPoint = track.trimStartMs + elapsed
        val part1 = track.copy(trimEndMs = splitPoint)
        val part2 = track.copy(
            id = part2Id,
            trimStartMs = splitPoint,
            startTimeMs = atMs
        )
        val updated = p.audioTracks.flatMap {
            if (it.id == trackId) listOf(part1, part2) else listOf(it)
        }
        val ducking = p.timeline.tracks.filterIsInstance<com.apexstudio.app.domain.model.timeline.AudioTrack>()
            .firstOrNull { it.id == "shared-audio-$trackId" }?.ducking
        val updatedProject = p.copy(audioTracks = updated).syncSharedTimeline(
            refreshLegacyAudioTrackIds = setOf(trackId, part2Id),
            preservedAudioDucking = mapOf(trackId to ducking, part2Id to ducking)
        )
        s.copy(
            project = updatedProject,
            beatMarkersMs = projectBeatMarkers(updated, s.beatMarkersByTrackUri)
        )
    }
    _audio.update { it.copy(tracks = _state.value.project?.audioTracks.orEmpty()) }
    selectAudioTrack(part2Id)
    persistProject()
}


/**
 * T3 (TB-11): duplicate an audio track, placing the copy immediately
 * after the original on the timeline (same placement rule as the other
 * clip kinds). One undo step; the copy becomes the selection.
 */
fun EditorViewModel.duplicateAudioTrack(trackId: String) {
    val original = _state.value.project?.audioTracks?.firstOrNull { it.id == trackId } ?: return
    pushUndo()
    val copyId = java.util.UUID.randomUUID().toString()
    val span = (original.trimEndMs - original.trimStartMs).coerceAtLeast(0L)
    _state.update { s ->
        val p = s.project ?: return@update s
        val source = p.audioTracks.firstOrNull { it.id == trackId } ?: return@update s
        val copy = source.copy(
            id = copyId,
            startTimeMs = source.startTimeMs + span
        )
        val updated = p.audioTracks.flatMap {
            if (it.id == trackId) listOf(it, copy) else listOf(it)
        }
        val newDuration = computeTimelineDurationMs(p.clips, updated, p.transitions)
        val updatedProject = p.copy(audioTracks = updated, durationMs = newDuration)
            .syncSharedTimeline(refreshLegacyAudioTrackIds = setOf(copyId))
        s.copy(
            project = updatedProject,
            durationMs = newDuration,
            beatMarkersMs = projectBeatMarkers(updated, s.beatMarkersByTrackUri)
        )
    }
    _audio.update { it.copy(tracks = _state.value.project?.audioTracks.orEmpty()) }
    selectAudioTrack(copyId)
    persistProject()
}


fun EditorViewModel.updateAudioTrackVolume(trackId: String, volume: Float) {
    // Same dual-write as setAudioTrackVolume (single entry point for
    // project + mixer + persistence so the two lists can never diverge).
    setAudioTrackVolume(trackId, volume)
}


/** Decode the selected imported audio file to mono PCM and detect transients on-device. */
fun EditorViewModel.toggleBeatsForTrack(trackId: String) {
    val snapshot = _state.value
    val track = snapshot.project?.audioTracks?.firstOrNull { it.id == trackId }
        ?: _audio.value.tracks.firstOrNull { it.id == trackId }
        ?: return
    val ctx = context ?: return

    if (snapshot.beatMarkersByTrackUri[track.uri].orEmpty().isNotEmpty()) {
        val remaining = snapshot.beatMarkersByTrackUri - track.uri
        _state.update { current ->
            val sourceId = if (current.beatSourceTrackId == trackId) null else current.beatSourceTrackId
            current.copy(
                beatMarkersByTrackUri = remaining,
                beatMarkersMs = projectBeatMarkers(current.project?.audioTracks.orEmpty(), remaining),
                beatSourceTrackId = sourceId,
                snapToBeat = if (remaining.isEmpty()) false else current.snapToBeat
            )
        }
        return
    }

    _state.update { it.copy(beatsAnalyzing = true) }
    viewModelScope.launch(Dispatchers.IO) {
        try {
            val decodeContext = currentCoroutineContext()
            val detector = AudioBeatDetector.Accumulator()
            val decoded = PcmAudioExtractor.forEachMono16kSample(
                context = ctx,
                uri = android.net.Uri.parse(track.uri),
                checkCancelled = { decodeContext.ensureActive() },
                onSample = detector::addSample
            )
            val beats = if (decoded) detector.finish() else emptyList()
            _state.update {
                val currentTracks = it.project?.audioTracks.orEmpty()
                val currentTrack = currentTracks.firstOrNull { current -> current.id == trackId }
                if (currentTrack == null || currentTrack.uri != track.uri) {
                    it.copy(beatsAnalyzing = false)
                } else {
                    val byUri = it.beatMarkersByTrackUri + (track.uri to beats)
                    it.copy(
                        beatMarkersByTrackUri = byUri,
                        beatMarkersMs = projectBeatMarkers(currentTracks, byUri),
                        beatSourceTrackId = trackId,
                        snapToBeat = if (beats.isNotEmpty()) true else it.snapToBeat,
                        beatsAnalyzing = false
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            android.util.Log.w("EditorViewModel", "Beat detection failed: ${e.message}")
            _state.update { it.copy(beatsAnalyzing = false) }
        }
    }
}

/** Project-time snap targets; source-relative markers remain separately keyed by URI for waveform attribution. */
internal fun projectBeatMarkers(
    tracks: List<AudioTrack>,
    sourceMarkersByUri: Map<String, List<Long>>
): List<Long> = tracks.flatMap { track ->
    val sourceStart = track.trimStartMs.coerceAtLeast(0L)
    val sourceEnd = track.trimEndMs.takeIf { it > sourceStart } ?: track.sourceEndMs
    val timelineStart = track.startTimeMs.coerceAtLeast(0L)
    sourceMarkersByUri[track.uri].orEmpty()
        .asSequence()
        // Audio trim ranges are half-open: the end boundary is outside the clip.
        .filter { it >= sourceStart && it < sourceEnd }
        .map { sourceMs ->
            val offset = sourceMs - sourceStart
            if (offset > Long.MAX_VALUE - timelineStart) Long.MAX_VALUE else timelineStart + offset
        }
        .toList()
}.sorted()


// ---------------------------------------------------------------------------
// Audio intelligence — on-device deterministic DSP (ai/audio/AudioIntelligence).
//
// These fill the gap left by the energy-envelope beat grid above: beat
// detection finds *where* the hits are, but nothing in the project measured
// loudness, ducked music under speech, or trimmed a music bed to fit the
// video. All three run on PCM the app already decodes, so they add no model
// bytes, no network call and no licensing surface.
// ---------------------------------------------------------------------------

private const val AUDIO_INTELLIGENCE_TAG = "EditorAudioIntelligence"

/** `PcmAudioExtractor` always resamples to 16 kHz mono; every analysis below is mono. */
private const val AUDIO_INTELLIGENCE_RATE_HZ = PcmAudioExtractor.TARGET_RATE

/** Resolves a track from the project; mixer-only tracks are not analysable (no project copy). */
private fun EditorState.findAudioTrack(trackId: String): AudioTrack? =
    project?.audioTracks?.firstOrNull { it.id == trackId }

private suspend fun decodeTrackPcm(context: android.content.Context, uriString: String): FloatArray? {
    if (uriString.isBlank()) return null
    val uri = android.net.Uri.parse(uriString)
    return withContext(Dispatchers.IO) {
        runCatching { PcmAudioExtractor.extractMono16k(context, uri) }.getOrNull()
    }
}

/**
 * Measures the track's gated loudness and sets its fader so it lands near
 * -16 LUFS. [AudioIntelligence.measureLoudness] returns a gain that is already
 * clamped, and the fader is clamped again to 0..1 so a very quiet source can
 * never push the slider past unity.
 */
fun EditorViewModel.normalizeTrackLoudness(trackId: String) {
    val ctx = context ?: return
    val track = _state.value.findAudioTrack(trackId) ?: return
    viewModelScope.launch {
        val pcm = decodeTrackPcm(ctx, track.uri) ?: return@launch
        val result = withContext(Dispatchers.Default) {
            AudioIntelligence.measureLoudness(pcm, AUDIO_INTELLIGENCE_RATE_HZ)
        }
        val target = (track.volume * result.suggestedGain).coerceIn(0f, 1f)
        setAudioTrackVolume(trackId, target)
        Log.i(
            AUDIO_INTELLIGENCE_TAG,
            "normalize $trackId: ${result.gatedLufs} LUFS, gain ${result.suggestedGain}, fader ${track.volume} -> $target"
        )
    }
}

/**
 * Writes a volume-keyframe envelope on the music track that dips under speech.
 *
 * The envelope is aligned to the retained voice source window and both tracks'
 * project placements, then scaled by the music track's own fader. Existing
 * keyframes are replaced — this is a generated envelope, not a hand-edited one,
 * and it is one undo step.
 */
fun EditorViewModel.autoDuckMusicUnderVoice(musicTrackId: String, voiceTrackId: String) {
    if (musicTrackId == voiceTrackId) return
    val ctx = context ?: return
    val music = _state.value.findAudioTrack(musicTrackId) ?: return
    val voice = _state.value.findAudioTrack(voiceTrackId) ?: return
    viewModelScope.launch {
        val musicPcm = decodeTrackPcm(ctx, music.uri) ?: return@launch
        val voicePcm = decodeTrackPcm(ctx, voice.uri) ?: return@launch
        val points = withContext(Dispatchers.Default) {
            AudioAutoDuckTimeline.plan(music, voice, musicPcm, voicePcm, AUDIO_INTELLIGENCE_RATE_HZ)
        }
        if (points.isEmpty()) return@launch
        pushUndo()
        updateAudioTrackBoth(musicTrackId) { track ->
            track.copy(
                volumeKeyframes = points.map { point ->
                    VolumeKeyframe(
                        id = java.util.UUID.randomUUID().toString(),
                        timeMs = point.timeMs,
                        volume = (point.gain * track.volume).coerceIn(0f, 1f)
                    )
                }.sortedBy { it.timeMs }
            )
        }
        Log.i(AUDIO_INTELLIGENCE_TAG, "auto-duck $musicTrackId under $voiceTrackId: ${points.size} points")
    }
}

/**
 * Trims a music bed so its length matches the project, choosing an offset that
 * starts on a detected onset instead of hard-cutting mid-bar.
 */
fun EditorViewModel.fitMusicToProjectLength(trackId: String) {
    val ctx = context ?: return
    val track = _state.value.findAudioTrack(trackId) ?: return
    val targetMs = _state.value.durationMs
    if (targetMs <= 0L) return
    viewModelScope.launch {
        val pcm = decodeTrackPcm(ctx, track.uri) ?: return@launch
        val window: AudioIntelligence.FitWindow = withContext(Dispatchers.Default) {
            val beats = AudioIntelligence.detectBeats(pcm, AUDIO_INTELLIGENCE_RATE_HZ)
            val targetSamples = (targetMs.toFloat() / 1000f * AUDIO_INTELLIGENCE_RATE_HZ).toInt()
            AudioIntelligence.fitToDuration(pcm, AUDIO_INTELLIGENCE_RATE_HZ, targetSamples, beats.beats)
        }
        if (window.endSampleExclusive <= window.startSample) return@launch
        val startMs = (window.startSample.toFloat() / AUDIO_INTELLIGENCE_RATE_HZ * 1000f).toLong()
        val endMs = (window.endSampleExclusive.toFloat() / AUDIO_INTELLIGENCE_RATE_HZ * 1000f).toLong()
        pushUndo()
        updateAudioTrackBoth(trackId) { t -> t.copy(trimStartMs = startMs, trimEndMs = endMs) }
        Log.i(AUDIO_INTELLIGENCE_TAG, "fit $trackId to ${targetMs}ms: trim ${startMs}..${endMs}ms")
    }
}

/** A source-relative retained range produced by silence removal. */
internal data class RetainedAudioRange(val startMs: Long, val endMs: Long)

/**
 * Convert non-silent source intervals into retained ranges inside a track's existing trim.
 * The ranges remain source-relative; only their project placement is compacted by the caller.
 */
internal fun retainedAudioRanges(
    intervals: List<AudioIntelligence.Interval>,
    sampleRateHz: Int,
    trimStartMs: Long,
    trimEndMs: Long
): List<RetainedAudioRange> {
    if (sampleRateHz <= 0 || trimEndMs <= trimStartMs) return emptyList()
    return intervals.mapNotNull { interval ->
        val start = trimStartMs.coerceAtLeast(
            (interval.startSample.toLong() * 1_000L / sampleRateHz)
        )
        val end = trimEndMs.coerceAtMost(
            (interval.endSampleExclusive.toLong() * 1_000L / sampleRateHz)
        )
        RetainedAudioRange(start, end).takeIf { it.endMs > it.startMs }
    }.fold(mutableListOf()) { result, range ->
        val previous = result.lastOrNull()
        if (previous != null && range.startMs <= previous.endMs) {
            result[result.lastIndex] = RetainedAudioRange(previous.startMs, maxOf(previous.endMs, range.endMs))
        } else {
            result += range
        }
        result
    }
}

/**
 * Removes detected silence without flattening the source: every returned segment keeps its
 * original source trim, while [startTimeMs] is compacted in project time. This is intentionally
 * a split-track representation because one AudioTrack cannot contain discontiguous source ranges.
 */
fun EditorViewModel.removeSilenceFromAudioTrack(trackId: String) {
    val ctx = context ?: return
    val track = _state.value.findAudioTrack(trackId) ?: return
    val sourceEnd = track.sourceEndMs
    if (sourceEnd <= track.trimStartMs) return
    viewModelScope.launch {
        val pcm = decodeTrackPcm(ctx, track.uri) ?: return@launch
        val ranges = withContext(Dispatchers.Default) {
            retainedAudioRanges(
                AudioIntelligence.findSilence(pcm, AUDIO_INTELLIGENCE_RATE_HZ),
                AUDIO_INTELLIGENCE_RATE_HZ,
                track.trimStartMs,
                track.trimEndMs.coerceIn(track.trimStartMs, sourceEnd)
            )
        }
        if (ranges.size <= 1) return@launch
        pushUndo()
        val segments = ranges.mapIndexed { index, range ->
            val projectStart = track.startTimeMs + ranges.take(index).sumOf { it.endMs - it.startMs }
            val translatedKeys = track.volumeKeyframes.mapNotNull { keyframe ->
                val sourceOffset = keyframe.timeMs - track.startTimeMs + track.trimStartMs
                if (sourceOffset in range.startMs..range.endMs) {
                    keyframe.copy(timeMs = projectStart + (sourceOffset - range.startMs))
                } else null
            }
            val translatedPanKeys = track.panKeyframes.mapNotNull { keyframe ->
                val sourceOffset = keyframe.timeMs - track.startTimeMs + track.trimStartMs
                if (sourceOffset in range.startMs..range.endMs) {
                    keyframe.copy(timeMs = projectStart + (sourceOffset - range.startMs))
                } else null
            }
            track.copy(
                id = if (index == 0) track.id else java.util.UUID.randomUUID().toString(),
                name = if (index == 0) track.name else "${track.name} · ${index + 1}",
                trimStartMs = range.startMs,
                trimEndMs = range.endMs,
                startTimeMs = projectStart,
                fadeInMs = if (index == 0) track.fadeInMs else 0L,
                fadeOutMs = if (index == ranges.lastIndex) track.fadeOutMs else 0L,
                volumeKeyframes = translatedKeys,
                panKeyframes = translatedPanKeys
            )
        }
        _state.update { state ->
            val project = state.project ?: return@update state
            val updatedTracks = project.audioTracks.flatMap { if (it.id == trackId) segments else listOf(it) }
            val ducking = project.timeline.tracks
                .filterIsInstance<com.apexstudio.app.domain.model.timeline.AudioTrack>()
                .firstOrNull { it.id == "shared-audio-$trackId" }
                ?.ducking
            val updatedProject = project.copy(audioTracks = updatedTracks).syncSharedTimeline(
                refreshLegacyAudioTrackIds = segments.map(com.apexstudio.app.domain.model.AudioTrack::id).toSet(),
                preservedAudioDucking = segments.associate { it.id to ducking }
            )
            state.copy(project = updatedProject)
        }
        _audio.update { it.copy(tracks = _state.value.project?.audioTracks.orEmpty()) }
        selectAudioTrack(segments.first().id)
        persistProject()
        Log.i(AUDIO_INTELLIGENCE_TAG, "remove silence $trackId: ${ranges.size} retained source ranges")
    }
}
