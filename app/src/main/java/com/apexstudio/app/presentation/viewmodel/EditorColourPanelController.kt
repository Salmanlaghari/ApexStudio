package com.apexstudio.app.presentation.viewmodel

import android.graphics.Bitmap
import com.apexstudio.app.domain.color.AutoAdjust
import com.apexstudio.app.domain.color.FrameColourStats
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.HslAreaMask
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.mergeVideoAdjustments
import com.apexstudio.app.domain.model.toRawVideoAdjustments
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.presentation.state.EditorState
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/* ================= Colour panel (round-2, 10 Dec 2026) =================
 * One panel, four tabs: Presets / Filters / Adjust / Video quality.
 * It reuses the adjustments sheet's open flag (so panel exclusivity,
 * back handling and the timeline lane's single entry keep working)
 * and routes every scattered colour entry point into the right tab:
 *   Adjust button        -> Adjust tab
 *   Filters / LUT entry  -> Filters tab
 *   Adjust Pack entry    -> Presets tab
 * The old GpuVideoFilterPanel / ColorGradingLutPanel / AdjustPackPanel
 * composables stay in the tree (beauty/stabilisation live in the GPU
 * panel) but colour entry points no longer open them.
 */

const val COLOUR_TAB_PRESETS = 0
const val COLOUR_TAB_FILTERS = 1
const val COLOUR_TAB_ADJUST = 2
const val COLOUR_TAB_VIDEO_QUALITY = 3

fun EditorViewModel.openColourPanel(tab: Int) {
    val state = _state.value
    val clips = state.project?.clips.orEmpty()
    // Live One-Tap preview: panel khula ho to preview
    // activeGpuFilterConfig dikhata hai, is liye khulte hi target
    // VIDEO clip ka config sync karo (stale look na dikhe).
    val targetConfig = resolveGpuFilterTargetClip(clips, state.selectedClipId)?.gpuFilterConfig
    // Per-clip Colour isolation: bind the panel to a captured main-track
    // VIDEO clip id. Selection changes while the panel is open do NOT
    // retarget it — colour is applied to this clip only.
    val colourTarget = state.selectedClipId?.let { id ->
        clips.firstOrNull { it.id == id && it.type == ClipType.VIDEO && it.trackIndex == 0 }
    }?.id
    _state.update {
        it.copy(
            activeGpuFilterConfig = targetConfig ?: GpuFilterConfig(),
            adjustmentsPanelOpen = true,
            adjustmentsCompareMode = false,
            lutCompareMode = false,
            colourPanelTab = tab.coerceIn(0, 3),
            colourHslAreaRequested = false,
            colourAutoStatus = null,
            colourTargetClipId = colourTarget
        )
    }
    if (tab == COLOUR_TAB_FILTERS || tab == COLOUR_TAB_PRESETS) ensureFilterThumbnails()
}

/** HSL Area apna button (Prince, 14 Dec 2026): seedha area controls par kholo. */
fun EditorViewModel.openHslAreaPanel() {
    val targetConfig = resolveGpuFilterTargetClip(
        _state.value.project?.clips.orEmpty(),
        _state.value.selectedClipId
    )?.gpuFilterConfig
    _state.update {
        it.copy(
            activeGpuFilterConfig = targetConfig ?: GpuFilterConfig(),
            adjustmentsPanelOpen = true,
            adjustmentsCompareMode = false,
            lutCompareMode = false,
            colourPanelTab = COLOUR_TAB_ADJUST,
            colourHslAreaRequested = true,
            colourAutoStatus = null
        )
    }
}

fun EditorViewModel.setColourPanelTab(tab: Int) {
    _state.update { it.copy(colourPanelTab = tab.coerceIn(0, 3), colourHslAreaRequested = false) }
    if (tab == COLOUR_TAB_FILTERS) ensureFilterThumbnails()
}

/** The clip the colour panel is grading, or null for project/layer grade. */
internal fun EditorState.colourOverlayTarget(): MediaClip? {
    if (gradeTargetLayerId != null) return null
    val clip = project?.clips?.firstOrNull { it.id == selectedClipId } ?: return null
    return clip.takeIf { it.type == ClipType.OVERLAY }
}

/**
 * Adjustments the panel should display: the captured per-clip colour
 * target's own grade (its gpuFilterConfig), otherwise an overlay clip's
 * grade, otherwise the project / adjustment-layer grade mirror.
 * The captured target is ignored while an adjustment layer is the grade
 * target, and is never allowed to go stale (a deleted/removed clip
 * falls through to the overlay/project path instead of bleeding colour
 * to the whole timeline).
 */
fun EditorState.effectiveColourAdjustments(): VideoAdjustments {
    // Adjustment layer always wins over a captured per-clip target.
    if (gradeTargetLayerId != null) {
        return colourOverlayTarget()?.gpuFilterConfig?.toVideoAdjustments() ?: adjustments
    }
    // Per-clip colour target: only while the captured clip is still a
    // main-track VIDEO clip in the current project.
    val colourTarget = colourTargetClipId?.let { id ->
        project?.clips?.firstOrNull { it.id == id }
    }
    if (colourTarget != null && colourTarget.type == ClipType.VIDEO && colourTarget.trackIndex == 0) {
        return colourTarget.gpuFilterConfig.toVideoAdjustments()
    }
    return colourOverlayTarget()?.gpuFilterConfig?.toVideoAdjustments() ?: adjustments
}

/**
 * Write a panel adjustment change to the right home: colour-target clip ->
 * its gpuFilterConfig (per-clip Colour isolation, bound to the captured
 * [EditorState.colourTargetClipId]); overlay clip -> its gpuFilterConfig;
 * otherwise the existing project / adjustment-layer path.
 */
fun EditorViewModel.updateColourAdjustments(
    transform: (VideoAdjustments) -> VideoAdjustments
) {
    val state = _state.value
    // Per-clip Colour isolation: write ONLY to the captured target clip's
    // gpuFilterConfig. Other timeline clips are untouched. Ignored while an
    // adjustment layer is the grade target, and when the captured clip is
    // no longer a valid main-track VIDEO clip (no stale id, no bleed).
    if (state.gradeTargetLayerId == null) {
        val colourTarget = state.colourTargetClipId?.let { id ->
            state.project?.clips?.firstOrNull { it.id == id }
        }
        if (colourTarget != null && colourTarget.type == ClipType.VIDEO && colourTarget.trackIndex == 0) {
            pushUndo()
            // Read the RAW grade (no stylistic fold) so writing it back
            // never re-bakes stylistic effects (no double-apply).
            val updated = transform(colourTarget.gpuFilterConfig.toRawVideoAdjustments())
            updateClip(colourTarget.id, persist = true) { clip ->
                clip.copy(gpuFilterConfig = clip.gpuFilterConfig.mergeVideoAdjustments(updated))
            }
            return
        }
    }
    val overlay = state.colourOverlayTarget()
    if (overlay == null) {
        updateAdjustments(transform)
        return
    }
    pushUndo()
    val updated = transform(overlay.gpuFilterConfig.toVideoAdjustments())
    updateClip(overlay.id) { clip ->
        clip.copy(
            gpuFilterConfig = clip.gpuFilterConfig.copy(
                brightness = updated.brightness,
                contrast = updated.contrast,
                saturation = updated.saturation,
                exposure = updated.exposure,
                temperature = (5000f + updated.temperature * 3000f).coerceIn(2000f, 8000f),
                tint = (updated.tint * 100f).coerceIn(-100f, 100f),
                highlights = updated.highlights + 1f,
                shadows = updated.shadows,
                vibrance = updated.vibrance,
                lightness = updated.lightness,
                whites = updated.whites,
                blacks = updated.blacks,
                hue = updated.hue,
                clarity = updated.clarity,
                denoise = updated.denoise,
                sharpness = updated.sharpness,
                vignette = updated.vignette,
                grain = updated.grain
            )
        )
    }
    persistProject()
}

/** HSL area drag on the video: live state only, no disk save per
 * drag event (Kilo #492). Area hamesha project/adjustment-layer
 * grade par likha jata hai — overlay clip ke paas hslArea carrier
 * nahi, wahan drag chup-chaap gir jata tha. Drag end par
 * [commitHslAreaDrag] ek hi save karta hai. */
fun EditorViewModel.updateHslAreaLive(area: HslAreaMask) {
    _state.update { state ->
        val updated = state.adjustments.copy(hslArea = area.sanitized())
        val project = state.project ?: return@update state.copy(adjustments = updated)
        val targetId = state.gradeTargetLayerId
        val updatedProject = if (targetId != null && project.adjustmentLayers.any { it.id == targetId }) {
            project.copy(
                adjustmentLayers = project.adjustmentLayers.map { layer ->
                    if (layer.id == targetId) layer.copy(adjustments = updated) else layer
                }
            )
        } else {
            project.copy(videoAdjustments = updated)
        }
        state.copy(adjustments = updated, project = updatedProject)
    }
}

fun EditorViewModel.commitHslAreaDrag() = flushProject()

enum class ColourAutoMode { AUTO_ADJUST, AUTO_ENHANCE, COLOUR_MATCH }

/**
 * Last auto correction session: sampled stats + the adjustments as
 * they were BEFORE applying. The strength slider re-derives from
 * [baseBefore] with cached stats, so dragging it updates the preview
 * live and never stacks correction on correction.
 */
private object ColourAutoSession {
    var projectId: String? = null
    var clipId: String? = null
    var mode: ColourAutoMode? = null
    var targetStats: FrameColourStats? = null
    var referenceStats: FrameColourStats? = null
    var baseBefore: VideoAdjustments? = null
}

/** Live strength change after an apply; no-op before the first apply. */
fun EditorViewModel.applyColourAutoLive(mode: ColourAutoMode, strength: Float) {
    val s = _state.value
    if (ColourAutoSession.projectId != s.project?.id ||
        ColourAutoSession.mode != mode
    ) return
    val stats = ColourAutoSession.targetStats ?: return
    val base = ColourAutoSession.baseBefore ?: return
    val corrected = when (mode) {
        ColourAutoMode.AUTO_ADJUST -> AutoAdjust.correction(base, stats, strength)
        ColourAutoMode.AUTO_ENHANCE -> AutoAdjust.autoEnhance(base, stats, strength)
        ColourAutoMode.COLOUR_MATCH -> ColourAutoSession.referenceStats?.let {
            AutoAdjust.colourMatch(base, stats, it, strength)
        } ?: return
    }
    updateColourAdjustments { corrected }
}

/**
 * One-tap deterministic correction: sample up to three frames from the
 * target clip (start/middle/end of its trimmed span), reduce them to
 * histogram statistics, and write the correction into the ordinary
 * adjustment values via [updateColourAdjustments] — tweakable in
 * Customize, rendered by the shared preview/export grade chain.
 * Colour match additionally samples [referenceClipId]'s frames.
 * Failures are reported honestly in [EditorState.colourAutoStatus];
 * nothing is applied when no frame could be read.
 */
fun EditorViewModel.applyColourAuto(
    mode: ColourAutoMode,
    strength: Float = 1f,
    referenceClipId: String? = null
) {
    val ctx = context?.applicationContext
    val snapshot = _state.value
    val project = snapshot.project
    val target = snapshot.colourOverlayTarget()
        ?: project?.clips?.firstOrNull { it.id == snapshot.selectedClipId }
        ?: project?.clips?.firstOrNull { it.trackIndex == 0 }
    if (ctx == null || project == null || target == null || target.uri.isBlank()) {
        _state.update { it.copy(colourAutoStatus = "Select a video clip first.") }
        return
    }
    val reference = referenceClipId?.let { id ->
        project.clips.firstOrNull { it.id == id && it.id != target.id }
    }
    if (mode == ColourAutoMode.COLOUR_MATCH && reference == null) {
        _state.update { it.copy(colourAutoStatus = "Pick another clip to match colours from.") }
        return
    }
    if (snapshot.colourAutoBusy) return
    _state.update { it.copy(colourAutoBusy = true, colourAutoStatus = "Reading frames…") }
    viewModelScope.launch {
        val targetStats = sampleClipStats(ctx, target)
        val referenceStats = reference?.let { sampleClipStats(ctx, it) }
        // The project/clip may have changed while frames were read;
        // never grade a different clip than the one sampled.
        val now = _state.value
        val stillThere = now.project?.id == project.id &&
            now.project.clips.any { it.id == target.id }
        if (!stillThere) {
            _state.update {
                it.copy(colourAutoBusy = false, colourAutoStatus = "Project changed — try again.")
            }
            return@launch
        }
        if (targetStats == null || (mode == ColourAutoMode.COLOUR_MATCH && referenceStats == null)) {
            _state.update {
                it.copy(
                    colourAutoBusy = false,
                    colourAutoStatus = "Couldn't read this clip's frames — nothing changed."
                )
            }
            return@launch
        }
        // Re-applying the same mode to the same clip re-derives from
        // the pre-auto base instead of stacking corrections. [updateColourAdjustments]
        // records the undo entry for the write.
        val baseBefore = if (ColourAutoSession.projectId == project.id &&
            ColourAutoSession.clipId == target.id &&
            ColourAutoSession.mode == mode &&
            ColourAutoSession.baseBefore != null
        ) {
            ColourAutoSession.baseBefore!!
        } else {
            _state.value.effectiveColourAdjustments()
        }
        ColourAutoSession.projectId = project.id
        ColourAutoSession.clipId = target.id
        ColourAutoSession.mode = mode
        ColourAutoSession.targetStats = targetStats
        ColourAutoSession.referenceStats = referenceStats
        ColourAutoSession.baseBefore = baseBefore
        updateColourAdjustments {
            when (mode) {
                ColourAutoMode.AUTO_ADJUST ->
                    AutoAdjust.correction(baseBefore, targetStats, strength)
                ColourAutoMode.AUTO_ENHANCE ->
                    AutoAdjust.autoEnhance(baseBefore, targetStats, strength)
                ColourAutoMode.COLOUR_MATCH ->
                    AutoAdjust.colourMatch(baseBefore, targetStats, referenceStats!!, strength)
            }
        }
        _state.update {
            it.copy(
                colourAutoBusy = false,
                colourAutoStatus = when (mode) {
                    ColourAutoMode.AUTO_ADJUST ->
                        "Auto adjust applied — fine-tune any value in Customize."
                    ColourAutoMode.AUTO_ENHANCE ->
                        "Auto enhance applied — fine-tune any value in Adjust."
                    ColourAutoMode.COLOUR_MATCH ->
                        "Colours matched to the reference clip — fine-tune in Customize."
                }
            )
        }
    }
}

private suspend fun sampleClipStats(
    ctx: android.content.Context,
    clip: MediaClip
): FrameColourStats? = withContext(Dispatchers.IO) {
    val playable = runCatching {
        com.apexstudio.app.data.media.MediaUriResolver.resolvePlayableUri(ctx, clip.uri).toString()
    }.getOrNull() ?: return@withContext null
    val span = (clip.trimEndMs - clip.trimStartMs).coerceAtLeast(1L)
    val times = listOf(
        clip.trimStartMs + span / 4,
        clip.trimStartMs + span / 2,
        clip.trimStartMs + span * 3 / 4
    ).distinct()
    val stats = times.mapNotNull { timeMs ->
        val bitmap = runCatching {
            com.apexstudio.app.data.media.VideoThumbnailExtractor.extractFrame(ctx, playable, timeMs)
        }.getOrNull() ?: return@mapNotNull null
        try {
            bitmapStats(bitmap)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }
    AutoAdjust.mergeStats(stats)
}

private fun bitmapStats(bitmap: Bitmap): FrameColourStats? {
    // Downscale first: statistics do not need full resolution, and a
    // 96px-wide sample keeps this instant on low-end hardware.
    val scaled = if (bitmap.width > 96) {
        val height = (bitmap.height * 96 / bitmap.width).coerceAtLeast(1)
        Bitmap.createScaledBitmap(bitmap, 96, height, true)
    } else bitmap
    try {
        val pixels = IntArray(scaled.width * scaled.height)
        scaled.getPixels(pixels, 0, scaled.width, 0, 0, scaled.width, scaled.height)
        return AutoAdjust.statsFromPixels(pixels)
    } finally {
        if (scaled !== bitmap && !scaled.isRecycled) scaled.recycle()
    }
}
