package com.apexstudio.app.presentation.viewmodel

import android.net.Uri
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.audio.AutoEditSilenceCut
import com.apexstudio.app.data.audio.AutoEditSilencePlanner
import com.apexstudio.app.data.audio.AutoEditSilenceSettings
import com.apexstudio.app.data.audio.AutoEditSensitivity
import com.apexstudio.app.data.audio.PcmAudioExtractor
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.domain.model.ClipCategoryIsolation
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ReelsSafeZone
import com.apexstudio.app.domain.model.ReelsSafeZonePlatform
import com.apexstudio.app.domain.model.SpeedCurve
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TimelineMarkerOps
import com.apexstudio.app.domain.model.timeline.BeatZoomDirection
import com.apexstudio.app.presentation.state.AutoEditCutStatus
import com.apexstudio.app.presentation.state.AutoEditCutSuggestion
import com.apexstudio.app.presentation.state.AutoEditUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Half-open [startMs, endMs) output range inside the analysed clip. */
internal data class AutoEditTimeRange(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

/** Removes [cuts] from [durationMs] and returns the kept ranges in ascending order. */
internal fun autoEditKeptRanges(
    durationMs: Long,
    cuts: List<AutoEditTimeRange>
): List<AutoEditTimeRange> {
    if (durationMs <= 0L) return emptyList()
    val clamped = cuts
        .map {
            AutoEditTimeRange(
                it.startMs.coerceIn(0L, durationMs),
                it.endMs.coerceIn(0L, durationMs)
            )
        }
        .filter { it.endMs > it.startMs }
        .sortedBy { it.startMs }
    val merged = ArrayList<AutoEditTimeRange>()
    for (cut in clamped) {
        val last = merged.lastOrNull()
        if (last != null && cut.startMs <= last.endMs) {
            merged[merged.lastIndex] = AutoEditTimeRange(last.startMs, maxOf(last.endMs, cut.endMs))
        } else merged += cut
    }
    val kept = ArrayList<AutoEditTimeRange>()
    var cursor = 0L
    for (cut in merged) {
        if (cut.startMs > cursor) kept += AutoEditTimeRange(cursor, cut.startMs)
        cursor = maxOf(cursor, cut.endMs)
    }
    if (cursor < durationMs) kept += AutoEditTimeRange(cursor, durationMs)
    return kept
}

/**
 * Builds one kept clip segment from [source] for the output range [range].
 * Clip keyframes are absolute project time (they shift by the original segment
 * offset and re-base on the new timeline position); text overlays and stickers
 * are clip-local and are trimmed to the segment, dropped when fully cut.
 */
internal fun autoEditSegmentClip(
    source: MediaClip,
    range: AutoEditTimeRange,
    keptOffsetMs: Long,
    newTimelineStartMs: Long,
    newId: String
): MediaClip {
    // Clip keyframes are absolute project time; the analysed clip starts at newTimelineStartMs.
    val originalKeyframeStart = newTimelineStartMs + range.startMs
    val originalKeyframeEnd = newTimelineStartMs + range.endMs
    val cloned = ClipCategoryIsolation.deepCloneForBranch(source, newId)
    val keyframes = cloned.keyframes.keyframes
        .filter { it.timeMs >= originalKeyframeStart && it.timeMs < originalKeyframeEnd }
        .map { keyframe ->
            keyframe.copy(timeMs = newTimelineStartMs + keptOffsetMs + (keyframe.timeMs - originalKeyframeStart))
        }
        .sortedBy { it.timeMs }
    val overlays = cloned.textOverlays.mapNotNull { overlay: TextOverlay ->
        val start = overlay.startMs.coerceAtLeast(0L)
        val end = overlay.endMs
        val overlaps = start < range.endMs && end > range.startMs
        if (!overlaps) return@mapNotNull null
        val newStart = maxOf(start, range.startMs) - range.startMs
        val newEnd = if (end == Long.MAX_VALUE) Long.MAX_VALUE else minOf(end, range.endMs) - range.startMs
        overlay.copy(
            startMs = newStart,
            endMs = newEnd,
            keyframes = KeyframeTrack(
                overlay.keyframes.keyframes
                    .filter { it.timeMs >= range.startMs && it.timeMs < range.endMs }
                    .map { it.copy(timeMs = it.timeMs - range.startMs) }
                    .sortedBy { it.timeMs }
            )
        )
    }
    val stickers = cloned.stickers.mapNotNull { sticker: StickerOverlay ->
        val start = sticker.startMs.coerceAtLeast(0L)
        val end = sticker.endMs
        val overlaps = start < range.endMs && end > range.startMs
        if (!overlaps) return@mapNotNull null
        val newStart = maxOf(start, range.startMs) - range.startMs
        val newEnd = if (end == Long.MAX_VALUE) Long.MAX_VALUE else minOf(end, range.endMs) - range.startMs
        sticker.copy(
            startMs = newStart,
            endMs = newEnd,
            keyframes = KeyframeTrack(
                sticker.keyframes.keyframes
                    .filter { it.timeMs >= range.startMs && it.timeMs < range.endMs }
                    .map { it.copy(timeMs = it.timeMs - range.startMs) }
                    .sortedBy { it.timeMs }
            )
        )
    }
    return cloned.copy(
        trimStartMs = source.trimStartMs + range.startMs,
        trimEndMs = source.trimStartMs + range.endMs,
        timelineOffsetMs = 0L,
        keyframes = KeyframeTrack(keyframes),
        textOverlays = overlays,
        stickers = stickers
    )
}

internal fun resolveAutoEditClip(project: Project, selectedClipId: String?): MediaClip? {
    val mainVideos = project.clips.filter { it.trackIndex == 0 && it.type == ClipType.VIDEO && it.effectiveDurationMs() > 0L }
    return mainVideos.firstOrNull { it.id == selectedClipId } ?: mainVideos.firstOrNull()
}

private fun EditorViewModel.updateAutoEdit(transform: (AutoEditUiState) -> AutoEditUiState) {
    _state.update { it.copy(autoEdit = transform(it.autoEdit)) }
}

fun EditorViewModel.openAutoEditPanel() {
    val project = _state.value.project
    val vertical = project?.videoAspectRatio?.let { it in 0.1f..0.9f } == true
    _state.update {
        it.copy(
            autoEditPanelOpen = true,
            autoEdit = it.autoEdit.copy(showSafeZoneGuide = it.autoEdit.showSafeZoneGuide || vertical)
        )
    }
}

fun EditorViewModel.closeAutoEditPanel() {
    autoEditJob?.cancel()
    autoEditJob = null
    autoEditBaseState = null
    _state.update {
        it.copy(
            autoEditPanelOpen = false,
            autoEdit = it.autoEdit.copy(
                analyzing = false,
                message = null,
                notice = null,
                suggestions = emptyList(),
                hasAnalyzed = false,
                showSafeZoneGuide = false
            )
        )
    }
}

/** Analyses the imported clip's real audio and replaces the suggestion list. */
fun EditorViewModel.analyzeAutoEdit() {
    val ctx = context
    val currentState = _state.value
    val currentProject = currentState.project
    if (currentProject == null) {
        updateAutoEdit { it.copy(message = "Open a project first.") }
        return
    }
    val baseState = autoEditBaseState ?: currentState
    val baseProject = baseState.project ?: currentProject
    val target = resolveAutoEditClip(baseProject, baseState.selectedClipId ?: currentState.selectedClipId)
    if (target == null) {
        updateAutoEdit { it.copy(message = "Add a video to the main track, then run Auto Edit.", hasAnalyzed = false, suggestions = emptyList()) }
        return
    }
    if (target.speedMultiplier != 1f || target.speedPoints.isNotEmpty() || target.speedCurve != SpeedCurve.LINEAR) {
        updateAutoEdit {
            it.copy(
                message = "Silence cuts need a 1x constant-speed clip. Reset Speed to 1x and run Auto Edit again.",
                hasAnalyzed = false,
                suggestions = emptyList()
            )
        }
        return
    }
    if (ctx == null) {
        updateAutoEdit { it.copy(message = "Open this project in the editor to analyse audio.", hasAnalyzed = false) }
        return
    }
    val clipDurationMs = target.effectiveDurationMs()
    if (clipDurationMs <= 0L) {
        updateAutoEdit { it.copy(message = "This clip has no duration to analyse.", hasAnalyzed = false, suggestions = emptyList()) }
        return
    }
    val ui = currentState.autoEdit
    val settings = AutoEditSilenceSettings(
        sensitivity = ui.sensitivity,
        thresholdDb = ui.customThresholdDb,
        minPauseMs = ui.customMinPauseMs
    )
    autoEditJob?.cancel()
    updateAutoEdit {
        it.copy(
            analyzing = true,
            message = null,
            notice = "Analysing audio…",
            targetClipId = target.id,
            targetClipName = target.name,
            clipDurationMs = clipDurationMs,
            suggestions = emptyList(),
            hasAnalyzed = false
        )
    }
    val projectId = baseProject.id
    autoEditJob = viewModelScope.launch {
        try {
            val pcm = withContext(Dispatchers.IO) {
                val key = "${target.uri}|${target.trimStartMs}|${target.trimEndMs}"
                val cached = autoEditPcmCache
                if (cached != null && cached.first == key) {
                    cached.second
                } else {
                    val decoded = PcmAudioExtractor.extractMono16k(
                        context = ctx.applicationContext ?: ctx,
                        uri = Uri.parse(target.uri)
                    )
                    if (decoded != null && decoded.size <= MAX_AUTO_EDIT_CACHE_SAMPLES) {
                        autoEditPcmCache = key to decoded
                    }
                    decoded
                }
            }
            ensureActive()
            if (_state.value.project?.id != projectId) return@launch
            if (pcm == null) {
                updateAutoEdit {
                    it.copy(
                        analyzing = false,
                        hasAnalyzed = true,
                        notice = null,
                        message = "This clip has no readable audio track, so dead pauses cannot be analysed.",
                        suggestions = emptyList()
                    )
                }
                return@launch
            }
            val cuts: List<AutoEditSilenceCut> = AutoEditSilencePlanner.plan(
                pcm = pcm,
                sampleRateHz = PcmAudioExtractor.TARGET_RATE,
                windowStartMs = target.trimStartMs,
                windowEndMs = target.trimStartMs + clipDurationMs,
                settings = settings
            )
            autoEditBaseState = baseState
            val suggestions = cuts.mapIndexed { index, cut ->
                AutoEditCutSuggestion(id = "autoedit-cut-$index", startMs = cut.startMs, endMs = cut.endMs)
            }
            updateAutoEdit {
                it.copy(
                    analyzing = false,
                    hasAnalyzed = true,
                    suggestions = suggestions,
                    message = if (suggestions.isEmpty()) {
                        "No dead pauses found with these settings. Try High sensitivity or a shorter minimum pause."
                    } else null,
                    notice = if (suggestions.isEmpty()) null else {
                        "Found ${suggestions.size} dead pause${if (suggestions.size == 1) "" else "s"}. Apply or reject each cut."
                    }
                )
            }
            // Re-analysis starts from the pre-cut project: earlier cuts are restored.
            applyAutoEditCuts(pushUndo = false, persist = true)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            updateAutoEdit {
                it.copy(
                    analyzing = false,
                    hasAnalyzed = true,
                    notice = null,
                    suggestions = emptyList(),
                    message = "Auto Edit analysis failed: ${failure.message?.take(80) ?: "unknown error"}"
                )
            }
        }
    }
}

private const val MAX_AUTO_EDIT_CACHE_SAMPLES = 16_000 * 180

private fun EditorViewModel.rerunAnalysisIfReady() {
    val ui = _state.value.autoEdit
    if (_state.value.autoEditPanelOpen && (ui.hasAnalyzed || ui.targetClipId != null) && !ui.analyzing) {
        analyzeAutoEdit()
    }
}

fun EditorViewModel.autoEditSetSensitivity(sensitivity: AutoEditSensitivity) {
    updateAutoEdit {
        it.copy(
            sensitivity = sensitivity,
            customThresholdDb = sensitivity.thresholdDb,
            customMinPauseMs = sensitivity.minPauseMs
        )
    }
    rerunAnalysisIfReady()
}

fun EditorViewModel.autoEditSetThresholdDb(thresholdDb: Float) {
    updateAutoEdit { it.copy(customThresholdDb = thresholdDb.coerceIn(-80f, -5f)) }
    rerunAnalysisIfReady()
}

fun EditorViewModel.autoEditSetMinPauseMs(minPauseMs: Long) {
    updateAutoEdit { it.copy(customMinPauseMs = minPauseMs.coerceIn(100L, 3_000L)) }
    rerunAnalysisIfReady()
}

/** Approve/apply, reject or un-apply one suggestion. Returns false when the cut cannot apply. */
fun EditorViewModel.autoEditSetCutStatus(cutId: String, status: AutoEditCutStatus): Boolean {
    val ui = _state.value.autoEdit
    if (ui.suggestions.none { it.id == cutId }) return false
    val updated = ui.suggestions.map { if (it.id == cutId) it.copy(status = status) else it }
    val base = autoEditBaseState
    if (status == AutoEditCutStatus.APPLIED && base != null) {
        val baseClip = base.project?.clips?.firstOrNull { it.id == ui.targetClipId }
        if (baseClip != null) {
            val cuts = updated.filter { it.status == AutoEditCutStatus.APPLIED }
                .map { AutoEditTimeRange(it.startMs, it.endMs) }
            if (autoEditKeptRanges(baseClip.effectiveDurationMs(), cuts).isEmpty()) {
                updateAutoEdit { it.copy(message = "A cut cannot remove the whole clip.") }
                return false
            }
        }
    }
    updateAutoEdit { it.copy(suggestions = updated, message = null) }
    if (base != null) {
        applyAutoEditCuts(pushUndo = true, persist = true, regenerateCaptions = ui.captions)
    }
    return true
}

/** Reverts every applied cut (one undo step keeps redo working). */
fun EditorViewModel.autoEditUndoAllCuts() {
    val ui = _state.value.autoEdit
    if (ui.suggestions.none { it.status == AutoEditCutStatus.APPLIED }) return
    updateAutoEdit {
        it.copy(
            suggestions = it.suggestions.map { cut -> cut.copy(status = AutoEditCutStatus.PENDING) },
            notice = "All cuts undone."
        )
    }
    if (autoEditBaseState != null) {
        applyAutoEditCuts(pushUndo = true, persist = true, regenerateCaptions = ui.captions)
    }
}

fun EditorViewModel.autoEditSetRemoveSilences(enabled: Boolean) {
    updateAutoEdit { it.copy(removeSilences = enabled) }
    if (autoEditBaseState != null) applyAutoEditCuts(pushUndo = true, persist = true)
}

fun EditorViewModel.autoEditSetBeatZoomPunch(enabled: Boolean) {
    updateAutoEdit { it.copy(beatZoomPunch = enabled) }
    if (autoEditBaseState != null) applyAutoEditCuts(pushUndo = true, persist = true)
}

fun EditorViewModel.autoEditSetBeatZoomAmount(amount: Float) {
    val safe = amount.takeIf { it.isFinite() }?.coerceIn(1.02f, 1.4f) ?: 1.12f
    updateAutoEdit { it.copy(beatZoomAmount = safe) }
    if (autoEditBaseState != null && _state.value.autoEdit.beatZoomPunch) {
        applyAutoEditCuts(pushUndo = true, persist = true)
    }
}

/** Captions reuse the existing Auto Captions (Whisper) engine on the first kept clip. */
fun EditorViewModel.autoEditSetCaptions(enabled: Boolean) {
    updateAutoEdit { it.copy(captions = enabled) }
    if (!enabled) return
    val primary = firstAutoEditSegmentId()
    if (primary != null) {
        generateAutoCaptions(primary)
    } else {
        updateAutoEdit { it.copy(message = "Apply Auto Edit or add a main-track video before generating captions.") }
    }
}

private fun EditorViewModel.firstAutoEditSegmentId(): String? {
    val ui = _state.value.autoEdit
    val base = autoEditBaseState
    if (base != null && ui.targetClipId != null) {
        val baseClip = base.project?.clips?.firstOrNull { it.id == ui.targetClipId }
        if (baseClip != null) {
            val cuts = if (ui.removeSilences) {
                ui.suggestions.filter { it.status == AutoEditCutStatus.APPLIED }
                    .map { AutoEditTimeRange(it.startMs, it.endMs) }
            } else emptyList()
            val kept = autoEditKeptRanges(baseClip.effectiveDurationMs(), cuts)
            if (kept.isNotEmpty()) return autoEditSegmentId(baseClip.id, 0)
        }
    }
    return _state.value.project?.clips?.firstOrNull { it.id == ui.targetClipId }?.id
        ?: resolveAutoEditClip(_state.value.project ?: return null, _state.value.selectedClipId)?.id
}

private fun autoEditSegmentId(baseClipId: String, index: Int): String = "${baseClipId}_autoedit_$index"

fun EditorViewModel.autoEditSetSafeZonePlatform(platform: ReelsSafeZonePlatform) {
    updateAutoEdit { it.copy(safeZonePlatform = platform) }
}

fun EditorViewModel.autoEditToggleSafeZoneGuide() {
    updateAutoEdit { it.copy(showSafeZoneGuide = !it.showSafeZoneGuide) }
}

/** Moves every text/caption overlay that sits under a platform safe zone back inside the safe area. */
fun EditorViewModel.autoEditMoveOverlaysClearOfSafeZones(): Int {
    val project = _state.value.project ?: return 0
    val platform = _state.value.autoEdit.safeZonePlatform
    val targets = project.clips.flatMap { clip ->
        clip.textOverlays.mapNotNull { overlay ->
            if (overlay.text.isBlank()) return@mapNotNull null
            val moved = ReelsSafeZone.clearOfZones(overlay, platform)
            if (moved == null) null else clip.id to overlay.id
        }
    }
    if (targets.isEmpty()) return 0
    pushUndo()
    targets.forEach { (clipId, overlayId) ->
        updateTextOverlay(clipId, overlayId, persist = false) { overlay ->
            ReelsSafeZone.clearOfZones(overlay, platform) ?: overlay
        }
    }
    persistProject(refreshLegacyTextStickerFields = true)
    return targets.size
}

/**
 * Rebuilds the analysed clip from the pre-cut base state with the currently
 * APPLIED cuts removed. Preview and export both read this same Project model,
 * so trimmed keep-segments, keyframes and text overlays are honoured by both.
 */
internal fun EditorViewModel.applyAutoEditCuts(
    pushUndo: Boolean = true,
    persist: Boolean = true,
    regenerateCaptions: Boolean = false
): Boolean {
    val baseState = autoEditBaseState ?: return false
    val baseProject = baseState.project ?: return false
    val ui = _state.value.autoEdit
    val baseClip = baseProject.clips.firstOrNull { it.id == ui.targetClipId } ?: return false
    val clipDurationMs = baseClip.effectiveDurationMs()
    if (clipDurationMs <= 0L) return false
    val baseClipStartMs = SpeedCurveMath.timelineStartMsForClip(baseProject.clips, baseClip).coerceAtLeast(0L)
    val cuts = if (ui.removeSilences) {
        ui.suggestions.filter { it.status == AutoEditCutStatus.APPLIED }
            .map { AutoEditTimeRange(it.startMs, it.endMs) }
    } else emptyList()
    val kept = autoEditKeptRanges(clipDurationMs, cuts)
    if (kept.isEmpty()) return false

    val unchanged = kept.size == 1 && kept[0].startMs == 0L && kept[0].endMs == clipDurationMs
    val segments: List<MediaClip> = if (unchanged) {
        listOf(baseClip)
    } else {
        var keptOffsetMs = 0L
        kept.mapIndexed { index, range ->
            val segment = autoEditSegmentClip(
                source = baseClip,
                range = range,
                keptOffsetMs = keptOffsetMs,
                newTimelineStartMs = baseClipStartMs,
                newId = autoEditSegmentId(baseClip.id, index)
            )
            keptOffsetMs += range.durationMs
            segment
        }
    }
    val replacedClips = baseProject.clips.flatMap { if (it.id == baseClip.id) segments else listOf(it) }
    val newClipDurationMs = segments.sumOf { it.effectiveDurationMs() }
    val deltaMs = newClipDurationMs - clipDurationMs
    val anchorMs = baseClipStartMs + clipDurationMs
    val ripple = baseState.rippleEditing && deltaMs != 0L
    val clips = if (ripple) rippleOverlays(replacedClips, anchorMs, deltaMs) else replacedClips
    val audioTracks = if (ripple) rippleAudioTracks(baseProject.audioTracks, anchorMs, deltaMs) else baseProject.audioTracks
    val markers = if (ripple) TimelineMarkerOps.shiftForRipple(baseProject.markers, anchorMs, deltaMs) else baseProject.markers
    val transitions = ProjectTransitionTimeline.normalizeTransitions(clips, baseProject.transitions)
    val durationMs = computeTimelineDurationMs(clips, audioTracks, transitions)

    if (pushUndo) pushUndo()
    _state.update { current ->
        if (current.project?.id != baseProject.id) return@update current
        current.copy(
            project = baseProject.copy(
                clips = clips,
                audioTracks = audioTracks,
                markers = markers,
                transitions = transitions,
                durationMs = durationMs
            ),
            durationMs = durationMs,
            selectedClipId = segments.first().id,
            selectedClipIds = segments.mapTo(linkedSetOf()) { it.id },
            multiSelectMode = false
        )
    }
    if (ui.beatZoomPunch && !unchanged) {
        segments.forEach { segment ->
            applyBeatZoomToClipWindow(
                clipId = segment.id,
                direction = BeatZoomDirection.ZOOM_IN,
                amount = ui.beatZoomAmount,
                pushUndo = false,
                persist = false
            )
        }
    } else if (ui.beatZoomPunch && unchanged) {
        // The base clip keeps its id; still apply the punch, then persist once.
        applyBeatZoomToClipWindow(
            clipId = baseClip.id,
            direction = BeatZoomDirection.ZOOM_IN,
            amount = ui.beatZoomAmount,
            pushUndo = false,
            persist = false
        )
    }
    if (persist) {
        persistProject(
            importLegacyAnimation = true,
            refreshLegacyClipFields = true,
            refreshLegacyTextStickerFields = true
        )
    }
    if (regenerateCaptions && ui.captions) {
        generateAutoCaptions(segments.first().id)
    }
    return true
}
