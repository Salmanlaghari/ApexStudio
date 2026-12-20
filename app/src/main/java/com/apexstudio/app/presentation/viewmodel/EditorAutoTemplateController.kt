package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.data.gl.PackedTransitionGlEffect
import com.apexstudio.app.data.template.AutoTemplateCatalog
import com.apexstudio.app.data.template.AutoTemplatePlanner
import com.apexstudio.app.data.template.AutoTemplateSource
import com.apexstudio.app.data.template.PlannedAutoClip
import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.SpeedCurve
import com.apexstudio.app.domain.model.TimelineMarkerOps
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.hasValidParameters
import kotlinx.coroutines.flow.update
import java.util.UUID

/**
 * TikTok-style auto-template apply with REAL live preview.
 *
 * Tapping a template in the panel immediately rebuilds the main-track clips (split by template slots,
 * per-clip speed/effect/animation, transitions between clips) so the editor player previews exactly what
 * export will produce. [previewAutoTemplate] mutates the live editor state without touching the undo stack
 * or persisting; [commitAutoTemplate] pushes one undo snapshot (one Undo restores the pre-template project)
 * and persists; [cancelAutoTemplatePreview] / [closeAutoTemplatePanel] restore the exact pre-preview project
 * and do not persist.
 *
 * Honest limits: slot-duration cutting only, no beat detection; the slot pattern repeats until the source ends
 * and long videos scale slots; attached text/stickers move to the first generated clip; manual keyframes on
 * source clips are cleared because their absolute times no longer map after re-cutting; generated main-track
 * clips use timelineOffsetMs = 0 because V1 clips are sequential (same as auto-cut; offset only applies to
 * overlay lanes); source speedPoints/speed curve are cleared because the template slot speed replaces them;
 * preview is not persisted until Apply.
 */

data class AutoTemplateSummary(
    val templateId: String,
    val clipCount: Int,
    val totalOutputMs: Long,
    val sourceClipCount: Int,
    val slotScale: Int,
    val transitionCount: Int
)

fun EditorViewModel.openAutoTemplatePanel() {
    _state.update { it.copy(autoTemplatePanelOpen = true) }
}

fun EditorViewModel.autoTemplateSourceClips(project: Project, selectedClipId: String?): List<MediaClip> {
    val mainVideos = project.clips.filter { it.trackIndex == 0 && it.type == ClipType.VIDEO }
    return if (selectedClipId != null && mainVideos.any { it.id == selectedClipId }) {
        mainVideos.filter { it.id == selectedClipId }
    } else {
        mainVideos
    }
}

fun EditorViewModel.autoTemplateSummary(templateId: String): AutoTemplateSummary? {
    val base = autoTemplatePreviewSnapshot ?: _state.value
    val project = base.project ?: return null
    val sources = autoTemplateSourceClips(project, base.selectedClipId)
    if (sources.isEmpty()) return null
    val template = AutoTemplateCatalog.byId(templateId) ?: return null
    val plan = AutoTemplatePlanner.plan(template, sources.map { AutoTemplateSource(it.id, it.trimStartMs, it.trimEndMs) }) ?: return null
    return AutoTemplateSummary(
        templateId = templateId,
        clipCount = plan.clips.size,
        totalOutputMs = plan.totalOutputMs,
        sourceClipCount = sources.size,
        slotScale = plan.slotScale,
        transitionCount = plan.clips.count { it.transitionToNextType != null }
    )
}

private fun animationDurationMs(planned: PlannedAutoClip): Long =
    minOf(600L, (planned.outputDurationMs / 2).coerceAtLeast(100L))

fun EditorViewModel.previewAutoTemplate(templateId: String): Boolean {
    val template = AutoTemplateCatalog.byId(templateId) ?: return false

    // The base project/selection always comes from the pre-preview snapshot (or current state when no
    // preview is active) so tapping template B after previewing A re-plans from the original edit.
    val base = autoTemplatePreviewSnapshot ?: _state.value
    val project = base.project ?: return false
    val sources = autoTemplateSourceClips(project, base.selectedClipId)
    if (sources.isEmpty()) return false
    val plan = AutoTemplatePlanner.plan(template, sources.map { AutoTemplateSource(it.id, it.trimStartMs, it.trimEndMs) }) ?: return false

    // Only snapshot once we know the preview can run; a failed first attempt leaves snapshot null.
    if (autoTemplatePreviewSnapshot == null) {
        autoTemplatePreviewSnapshot = _state.value
    }
    val snapshot = autoTemplatePreviewSnapshot ?: return false
    val snapshotProject = snapshot.project ?: return false

    val sourceById = sources.associateBy { it.id }
    val sourceIdSet = sources.map { it.id }.toSet()

    val generatedPairs = plan.clips.mapIndexed { index, planned ->
        val source = sourceById[planned.sourceClipId] ?: return@mapIndexed null
        val effects = planned.effectId?.let { effectId ->
            val effect = WorkspaceEffect(
                id = effectId,
                startMs = planned.trimStartMs,
                endMs = planned.trimEndMs,
                intensity = planned.effectIntensity
            )
            // Effect range is absolute source-media time, so validity is checked against the full source
            // durationMs (endMs <= durationMs), not the segment span.
            if (effect.hasValidParameters(source.durationMs)) listOf(effect) else emptyList()
        } ?: emptyList()
        planned to source.copy(
            id = "clip_${UUID.randomUUID()}_autotemplate",
            trimStartMs = planned.trimStartMs,
            trimEndMs = planned.trimEndMs,
            trackIndex = 0,
            type = ClipType.VIDEO,
            timelineOffsetMs = 0L,
            groupId = null,
            speedMultiplier = planned.speed,
            speedCurve = SpeedCurve.LINEAR,
            rampStartSpeed = planned.speed,
            rampEndSpeed = planned.speed,
            speedPoints = emptyList(),
            keyframes = KeyframeTrack(),
            clipAnimation = when {
                planned.animationComboId != null ->
                    ClipAnimationSettings(
                        comboPreset = planned.animationComboId,
                        durationMs = animationDurationMs(planned),
                        intensity = 1f
                    )
                planned.animationInId != null ->
                    ClipAnimationSettings(
                        inPreset = planned.animationInId,
                        durationMs = animationDurationMs(planned),
                        intensity = 1f
                    )
                else -> null
            },
            workspaceEffects = effects,
            textOverlays = if (index == 0) source.textOverlays else emptyList(),
            stickers = if (index == 0) source.stickers else emptyList()
        )
    }.filterNotNull()

    val generated = generatedPairs.map { it.second }
    if (generated.isEmpty()) return false
    val plannedForGenerated = generatedPairs.map { it.first }

    // Remove every source clip, then insert the generated block where the first source clip was.
    val remaining = snapshotProject.clips.filterNot { sourceIdSet.contains(it.id) }
    val insertAt = snapshotProject.clips.indexOfFirst { sourceIdSet.contains(it.id) }.coerceIn(0, remaining.size)
    var newClips: List<MediaClip> = remaining.toMutableList().apply { addAll(insertAt, generated) }

    var newMarkers = snapshotProject.markers
    if (snapshot.rippleEditing) {
        val firstSourcePos = snapshotProject.clips.indexOfFirst { sourceIdSet.contains(it.id) }
        val prefix = if (firstSourcePos >= 0) snapshotProject.clips.take(firstSourcePos) else emptyList()
        val anchorMs = prefix
            .filter { it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) }
            .sumOf { it.effectiveDurationMs() }
        val deltaMs = generated.sumOf { it.effectiveDurationMs() } - sources.sumOf { it.effectiveDurationMs() }
        newClips = rippleOverlays(newClips, anchorMs, deltaMs)
        newMarkers = TimelineMarkerOps.shiftForRipple(snapshotProject.markers, anchorMs, deltaMs)
    }

    val generatedIdSet = generated.map { it.id }.toSet()
    val kept = snapshotProject.transitions.filter { transition ->
        transition.fromClipId !in sourceIdSet &&
        transition.toClipId !in sourceIdSet &&
        transition.fromClipId !in generatedIdSet &&
        transition.toClipId !in generatedIdSet
    }

    val added = mutableListOf<ClipTransition>()
    for (i in generated.indices) {
        val next = i + 1
        if (next >= generated.size) break
        val planned = plannedForGenerated[i]
        val type = planned.transitionToNextType ?: continue
        // A transition must not eat the clips it joins (400ms on an
        // 800ms Slomo slot left almost no clean clip): clamp to 40% of
        // the shorter adjacent output, skip below the 100ms floor.
        val shorterOutputMs = minOf(planned.outputDurationMs, plannedForGenerated[next].outputDurationMs)
        val durationMs = minOf(planned.transitionDurationMs, shorterOutputMs * 2L / 5L)
        if (durationMs < 100 || durationMs > 2000) continue
        if (!PackedTransitionGlEffect.supportsTransitionType(type)) continue
        added.add(
            ClipTransition(
                fromClipId = generated[i].id,
                toClipId = generated[next].id,
                type = type,
                durationMs = durationMs
            )
        )
    }

    val survived = ProjectTransitionTimeline.build(newClips, kept + added).transitions.map { it.transition }
    val survivingAdded = added.filter { candidate ->
        survived.any { t ->
            t.fromClipId == candidate.fromClipId && t.toClipId == candidate.toClipId && t.type == candidate.type
        }
    }
    val finalTransitions = kept + survivingAdded

    val duration = computeTimelineDurationMs(newClips, snapshotProject.audioTracks, finalTransitions)

    _state.update {
        it.copy(
            project = snapshotProject.copy(
                clips = newClips,
                transitions = finalTransitions,
                markers = newMarkers,
                durationMs = duration
            ),
            durationMs = duration,
            selectedClipId = generated.first().id,
            selectedClipIds = generated.mapTo(linkedSetOf()) { it.id },
            multiSelectMode = false,
            autoTemplatePanelOpen = true
        )
    }
    autoTemplatePreviewTemplateId = templateId
    // Live preview must actually play (Prince, 20 Dec 2026: Cinematic
    // selected, preview black). Templates like Cinematic start with a
    // zoom-fade at opacity 0, so a paused playhead is a black still.
    // Same seek + play pattern as the MegaPack preview.
    // Play from the generated block, not project 0: with a mid-project
    // selected clip, seeking to 0 showed unrelated footage and the
    // template looked like it never applied.
    val anchorMs = ProjectTransitionTimeline.build(newClips, finalTransitions)
        .entries.firstOrNull { it.clip.id == generated.first().id }
        ?.timelineStartMs ?: 0L
    seekTo(anchorMs)
    setPlaying(true)
    return true
}

fun EditorViewModel.commitAutoTemplate(): Boolean {
    val snapshot = autoTemplatePreviewSnapshot ?: return false
    pushUndo(snapshot)
    persistProject(importLegacyAnimation = true, refreshLegacyClipFields = true, refreshLegacyTextStickerFields = true)
    autoTemplatePreviewSnapshot = null
    autoTemplatePreviewTemplateId = null
    _state.update { it.copy(autoTemplatePanelOpen = false) }
    return true
}

fun EditorViewModel.cancelAutoTemplatePreview() {
    val snapshot = autoTemplatePreviewSnapshot
    autoTemplatePreviewSnapshot = null
    autoTemplatePreviewTemplateId = null
    if (snapshot == null) {
        _state.update { it.copy(autoTemplatePanelOpen = false) }
        return
    }
    _state.update {
        it.copy(
            project = snapshot.project,
            durationMs = snapshot.durationMs,
            selectedClipId = snapshot.selectedClipId,
            selectedClipIds = snapshot.selectedClipIds,
            multiSelectMode = snapshot.multiSelectMode,
            autoTemplatePanelOpen = false
        )
    }
    // Preview seeked to 0 and played; Cancel restores the exact
    // pre-preview playhead and playing state.
    seekTo(snapshot.playerPositionMs)
    setPlaying(snapshot.isPlaying)
}

fun EditorViewModel.closeAutoTemplatePanel() = cancelAutoTemplatePreview()
