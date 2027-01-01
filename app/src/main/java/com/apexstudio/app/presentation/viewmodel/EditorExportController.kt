package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.EightKExportAvailability
import com.apexstudio.app.data.export.Export8kCapability
import com.apexstudio.app.data.export.ExportPreflightRules
import com.apexstudio.app.data.export.ExportRequest
import com.apexstudio.app.data.export.ExportVideoEncoderPlan
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.export.eightKCapabilityRequestForSettings
import com.apexstudio.app.data.export.estimateExportPayloadBytes
import com.apexstudio.app.data.export.projectCompositionUnsupportedReason
import com.apexstudio.app.data.export.readExportResources
import com.apexstudio.app.data.color.ColorStudioGrade
import com.apexstudio.app.data.color.isProjectColorGradeTarget
import com.apexstudio.app.data.photoedit.PhotoEditRenderer
import com.apexstudio.app.data.photoedit.PhotoVideoEncoder
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File


import com.apexstudio.app.domain.model.timeline.sharedVideoClip
fun EditorViewModel.setPlayerError(error: String?) = _state.update { it.copy(playerError = error) }
fun EditorViewModel.setPreviewOnlyError(error: String?) = _state.update { it.copy(previewOnlyError = error) }

fun EditorViewModel.setSelectedResolution(res: String) {
    updateExport { it.copy(resolution = ExportResolution.canonical(res)) }
}

fun EditorViewModel.toggleFullscreenPreview() = _state.update { it.copy(isFullscreenPreview = !it.isFullscreenPreview) }


fun EditorViewModel.updateExport(upd: (ExportSettings) -> ExportSettings) {
    var canonicalResolution = "1080P"
    _export.update { current ->
        val updated = upd(current.settings)
        canonicalResolution = ExportResolution.canonical(updated.resolution)
        current.copy(settings = updated.copy(resolution = canonicalResolution))
    }
    _state.update { state ->
        if (state.selectedResolution == canonicalResolution) state
        else state.copy(selectedResolution = canonicalResolution)
    }
}

/** Canvas selection is not an export source: an overlay remains a composited layer. */
internal fun resolveExportBaseClip(state: EditorState): MediaClip? {
    val mainClips = state.project?.clips?.filter {
        it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
    } ?: return null
    return mainClips.firstOrNull { it.id == state.selectedClipId } ?: mainClips.firstOrNull()
}

/** Global art and this source clip's art only; another clip's drawings never leak into export. */
internal fun selectedExportDrawings(state: EditorState, clipId: String?): List<VideoDrawingLayer> =
    state.project?.videoDrawings.orEmpty().filter { it.clipId == null || it.clipId == clipId }

/** Snapshot every visible image/video overlay for the selected-source Media3 render. */
@androidx.media3.common.util.UnstableApi
internal fun buildPipOverlayExportConfigs(
    clips: List<MediaClip>,
    hiddenVideoLayers: Set<Int>,
    lutPresetsById: Map<String, com.apexstudio.app.data.filter.FilterPreset> = emptyMap()
): List<ExportEngine.PipOverlayConfig> = clips
    .asSequence()
    // isOverlayLayerClip: a VIDEO/IMAGE clip on V2+ is an overlay in
    // the timeline lane, so it must composite in export too — type
    // alone dropped it silently (Prince, 17 Dec 2026).
    .filter { it.isOverlayLayerClip && it.trackIndex !in hiddenVideoLayers }
    // Deterministic stacking order matching preview: ascending trackIndex so
    // later/lower timeline overlay layers render last (on top) in export.
    .sortedBy { it.trackIndex }
    .map { overlay ->
        ExportEngine.PipOverlayConfig(
            uri = overlay.uri,
            offsetMs = overlay.timelineOffsetMs,
            trimStartMs = overlay.trimStartMs,
            trimEndMs = overlay.trimEndMs,
            speedPoints = overlay.speedPoints,
            widthFraction = overlay.pipScale,
            centerX = overlay.pipX,
            centerY = overlay.pipY,
            rotationDeg = overlay.pipRotationDeg,
            opacity = overlay.pipOpacity.coerceIn(0f, 1f),
            mask = overlay.mask,
            aspect = overlay.overlayAspect,
            blendMode = overlay.overlayBlend.glId,
            blendStrength = overlay.overlayBlendStrength.coerceIn(0f, 1f),
            borderWidth = overlay.overlayBorderWidth,
            borderColor = overlay.overlayBorderColor,
            shadow = overlay.overlayShadow,
            flipH = overlay.overlayFlipH,
            flipV = overlay.overlayFlipV,
            keyframes = overlay.keyframes.keyframes,
            videoCrop = overlay.videoCrop,
            // Per-clip grade + clip animation (Prince, 10 Dec 2026):
            // resolved via the SAME helpers the preview uses, so an
            // overlay's filter/effect/animation reaches the export
            // instead of being dropped by this snapshot.
            lutPreset = com.apexstudio.app.data.filter.OverlayGrade.lutPresetId(overlay)
                ?.let { lutPresetsById[it] },
            lutIntensity = com.apexstudio.app.data.filter.OverlayGrade.lutIntensity(overlay),
            gradeMatrix = com.apexstudio.app.data.filter.OverlayGrade.combinedMatrix(overlay),
            clipAnimation = overlay.clipAnimation?.takeIf { it.hasAnyPreset },
            spanMs = overlay.overlayTimelineDurationMs(),
            photoEdit = overlay.photoEdit
        )
    }
    .toList()

/**
 * Public export entry point (single clip or photo). Runs the low-end
 * preflight first; when there are warnings the export waits in
 * [ExportState.pendingExportPreflight] until the user chooses Continue or
 * Cancel in the editor dialog. Nothing starts silently.
 */
@androidx.media3.common.util.UnstableApi
fun EditorViewModel.startExport(
    resolution: String = _export.value.settings.resolution,
    fps: Int = _export.value.settings.frameRate,
    quality: String = _export.value.settings.quality.label.lowercase(),
    aspectRatio: String = _export.value.settings.aspectRatio,
    bitrateMbps: Int = _export.value.settings.bitrateMbps
) {
    beginExport(
        ExportRequest(
            resolution = resolution,
            fps = fps,
            quality = quality,
            aspectRatio = aspectRatio,
            bitrateMbps = bitrateMbps,
            wholeProject = false
        )
    )
}

/**
 * Low-End/RAM/storage preflight for a single-clip export. On warnings the
 * request is stored and returned to the UI; on a hard storage shortage the
 * export is blocked with an explicit message. [confirmExportPreflight]
 * resumes with the stored request.
 */
internal fun EditorViewModel.beginExport(request: ExportRequest) {
    if (_export.value.isExporting) return
    val state = _state.value
    val durationMs = if (request.wholeProject) {
        state.project?.durationMs ?: 0L
    } else {
        resolveExportBaseClip(state)
            ?.let { (it.trimEndMs - it.trimStartMs).coerceAtLeast(0L) }
            ?: 0L
    }
    val payloadBytes = estimateExportPayloadBytes(
        durationMs = durationMs,
        videoBitrateBps = request.bitrateMbps.coerceAtLeast(1) * 1_000_000,
        audioBitrateBps = 128_000,
    )
    val appContext = context ?: run {
        _export.update {
            it.copy(
                error = "Export is unavailable without an application context.",
                outputUri = null
            )
        }
        return
    }
    val resources = readExportResources(
        context = appContext,
        exportPayloadBytes = payloadBytes,
        estimatedDurationMs = durationMs,
        resolution = request.resolution,
    )
    val result = ExportPreflightRules.evaluate(resources)
    if (result.blocked) {
        _export.update {
            it.copy(
                error = result.blockReason,
                outputUri = null,
                pendingExportPreflight = null,
                pendingExportRequest = null
            )
        }
        return
    }
    if (result.warnings.isNotEmpty()) {
        _export.update {
            it.copy(
                pendingExportPreflight = result,
                pendingExportRequest = request,
                error = null,
                outputUri = null
            )
        }
        return
    }
    startExportRequest(
        resolution = request.resolution,
        fps = request.fps,
        quality = request.quality,
        aspectRatio = request.aspectRatio,
        bitrateMbps = request.bitrateMbps,
    )
}

/** Resume the stored export after the user accepted the preflight warnings. */
fun EditorViewModel.confirmExportPreflight() {
    val request = _export.value.pendingExportRequest ?: return
    _export.update { it.copy(pendingExportPreflight = null, pendingExportRequest = null) }
    if (request.wholeProject) {
        startWholeProjectExportRequest()
    } else {
        startExportRequest(
            resolution = request.resolution,
            fps = request.fps,
            quality = request.quality,
            aspectRatio = request.aspectRatio,
            bitrateMbps = request.bitrateMbps,
        )
    }
}

/** Dismiss the preflight dialog without starting the export. */
fun EditorViewModel.cancelExportPreflight() {
    _export.update { it.copy(pendingExportPreflight = null, pendingExportRequest = null) }
}

@androidx.media3.common.util.UnstableApi
private fun EditorViewModel.startExportRequest(
    resolution: String = _export.value.settings.resolution,
    fps: Int = _export.value.settings.frameRate,
    quality: String = _export.value.settings.quality.label.lowercase(),
    // Pro Phase 1: aspect ratio + bitrate flow from ExportSettings
    aspectRatio: String = _export.value.settings.aspectRatio,
    bitrateMbps: Int = _export.value.settings.bitrateMbps
) {
    if (_export.value.isExporting) return
    val resolvedResolution = ExportResolution.canonical(resolution)
    val s = _state.value
    val selected = resolveExportBaseClip(s)
    val selectedColorGradeTarget = selected?.isProjectColorGradeTarget() == true
    val scopeReason = selectedVideoExportUnsupportedReason(s)
    if (scopeReason != null) {
        _export.update { it.copy(error = scopeReason, outputUri = null, warning = null) }
        return
    }
    // Adjustment layers apply to the composite, which a single-clip export
    // cannot represent; block rather than silently drop them.
    s.project?.let { activeAdjustmentLayerExportBlockReason(it) }?.let { reason ->
        _export.update { it.copy(error = reason, outputUri = null, warning = null) }
        return
    }
    selected?.let { com.apexstudio.app.data.export.backgroundReplaceExportIssue(it) }?.let { reason ->
        _export.update { it.copy(error = reason, outputUri = null, warning = null) }
        return
    }
    if (selected?.chromaKeySettings?.enabled == true) {
        _export.update {
            it.copy(
                error = "Chroma key is pending. Apply it in Chroma key + wallpapers before exporting.",
                outputUri = null,
                warning = null
            )
        }
        return
    }
    val eightKRequest = eightKCapabilityRequestForSettings(aspectRatio, fps, quality, bitrateMbps)
    val effectiveHdrMode = if (_export.value.settings.dolbyVisionEnabled) {
        com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
    } else {
        _export.value.settings.hdrOutputMode
    }
    val hdrRequest = com.apexstudio.app.data.export.hdrCapabilityRequestForSettings(
        resolvedResolution, aspectRatio, fps, quality, bitrateMbps
    )
    val hdrSnapshot = if (effectiveHdrMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
        com.apexstudio.app.data.export.DolbyVisionCapability.cached(hdrRequest)
    } else null
    val eightKAvailability = if (resolvedResolution == "8K") Export8kCapability.cached(eightKRequest) else null
    val settingsReason = videoExportSettingsUnsupportedReason(
        resolvedResolution, fps, quality, aspectRatio, bitrateMbps,
        eightKAvailability = eightKAvailability,
        isPhotoExport = selected?.type == com.apexstudio.app.domain.model.ClipType.IMAGE,
        hdrOutputMode = effectiveHdrMode,
        hdrCapability = hdrSnapshot
    )
    if (settingsReason != null) {
        _export.update { it.copy(error = settingsReason, outputUri = null, warning = null) }
        return
    }
    val eightKPlan = (eightKAvailability as? EightKExportAvailability.Supported)?.plan
    val hdrPlan = if (effectiveHdrMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
        hdrSnapshot?.planFor(effectiveHdrMode)
    } else null
    val selectedEncoderPlan = hdrPlan ?: eightKPlan
    if (resolvedResolution == "8K") {
        val memoryFailure = if (context == null) {
            "Device memory status could not be verified for 8K export."
        } else {
            Export8kCapability.currentMemoryFailure(context)
        }
        if (memoryFailure != null) {
            _export.update { it.copy(error = memoryFailure, outputUri = null, warning = null) }
            return
        }
    }
    // Fast UI preflight only; ExportEngine rechecks the pinned digest on IO before rendering.
    if (s.activeFxId != null &&
        com.apexstudio.app.data.fx.FxPreset.byId(s.activeFxId) == null &&
        com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.value.none { it.id == s.activeFxId } &&
        !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(s.activeFxId) &&
        !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(s.activeFxId)
    ) {
        _export.update { it.copy(error = "The selected FX is unavailable. Re-download the effect pack or choose another effect.", outputUri = null, warning = null) }
        return
    }
    // Photo clip (PR F): bake the edits into a bitmap, encode a still
    // video, then run the normal export on it.
    if (selected?.type == com.apexstudio.app.domain.model.ClipType.IMAGE) {
        startPhotoExport(selected, resolvedResolution, fps, quality, aspectRatio, bitrateMbps)
        return
    }
    val inputUri = selected?.uri ?: return
    val engine = exportEngine ?: run {
        _export.update { it.copy(error = "Export engine is not ready.", outputUri = null) }
        return
    }

    val selectedGpuFilterConfig = selected?.gpuFilterConfig
        ?: com.apexstudio.app.data.filter.GpuFilterConfig()
    val usesViralHdrPipeline =
        com.apexstudio.app.data.filter.OneTapLooks.isOneTapId(selectedGpuFilterConfig.activeProfileId)
    val filterPreset = if (!usesViralHdrPipeline && s.activeFilterId != null && context != null) {
        try {
            val lutEngine = com.apexstudio.app.data.filter.LutFilterEngine(context)
            resolveProjectExportFilterPreset(s, lutEngine.manifest.filters)
                ?.takeIf(lutEngine::isCustomLutAvailable)
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Failed to load filter manifest for export", e)
            null
        }
    } else {
        null
    }
    if (s.activeFilterId != null && !usesViralHdrPipeline && filterPreset == null) {
        _export.update {
            it.copy(
                isExporting = false,
                error = "The selected global LUT is unavailable for export. Re-import the custom LUT or choose another filter.",
                outputUri = null,
                warning = null
            )
        }
        return
    }
    _export.update { it.copy(isExporting = true, progress = 0f, stage = ExportProgressStage.PREPARING, error = null, outputUri = null) }
    val fxPreset = com.apexstudio.app.data.fx.FxPreset.byId(s.activeFxId)
    val downloadedFxEffectId = s.activeFxId?.takeIf {
        com.apexstudio.app.data.fx.FxPreset.byId(it) == null &&
            !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it) &&
            !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
    }
    val packFxEffectId = s.activeFxId?.takeIf {
        com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it)
    }
    val aeFxEffectId = s.activeFxId?.takeIf {
        com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
    }
    val speed = selected?.speedMultiplier ?: s.playbackSpeed
    val stickers = (s.project?.stickers ?: emptyList()) + (selected?.stickers ?: emptyList())
    val audioSt = _audio.value
    // Image and video overlay clips share this snapshot; the Media3 GL effect
    // selects a video decoder or still-image texture from each source URI.
    // Overlay LUT presets resolve against the same manifest the global
    // filter used above; without a context the overlays still get
    // their matrix grade + animations (LUT just stays unresolved).
    val overlayLutPresets = if (context != null) {
        try {
            com.apexstudio.app.data.filter.LutFilterEngine(context)
                .manifest.filters.associateBy { it.id }
        } catch (e: Exception) {
            Log.w("EditorViewModel", "Failed to load LUT manifest for overlay export", e)
            emptyMap()
        }
    } else {
        emptyMap()
    }
    val pipOverlays = buildPipOverlayExportConfigs(
        s.project?.clips.orEmpty(), s.hiddenVideoLayers, overlayLutPresets
    )
    // A between-clips transition must never be baked into a
    // single-clip export: there is no second clip to transition
    // to, and the old code turned lastTransitionType into a
    // fade-to-black that stayed black for the whole exported
    // video (Prince, 15 Dec 2026). Whole-project export carries
    // the real per-boundary clip transitions.
    val transitionGlId: String? = null
    val transitionType: com.apexstudio.app.data.gl.TransitionEngine.Companion.TransitionType? = null
    val exportConfig = ExportEngine.ExportConfig(
            resolution = resolvedResolution,
            fps = fps,
            // Ultra Smooth HDR blending is a 60 fps feature; a different
            // fps chosen for this export keeps the legacy repeat cadence.
            ultraSmooth = _export.value.settings.ultraSmooth && fps == 60,
            quality = quality,
            aspectRatio = aspectRatio,
            videoFitMode = selected?.videoFitMode ?: com.apexstudio.app.domain.model.VideoFitMode.COVER,
            bitrateMbps = bitrateMbps,
            videoMimeType = selectedEncoderPlan?.mimeType ?: androidx.media3.common.MimeTypes.VIDEO_H264,
            videoEncoderName = selectedEncoderPlan?.codecName,
            hdrOutputMode = effectiveHdrMode,
            filterPreset = filterPreset,
            filterIntensity = if (usesViralHdrPipeline) 0f else s.filterIntensity,
            adjustments = s.adjustments,
            gpuFilterConfig = selectedGpuFilterConfig,
            beauty = selectedGpuFilterConfig.beauty,
            beautySourceClipId = selected?.id,
            stabilization = selected?.stabilization
                ?: com.apexstudio.app.domain.model.StabilizationSettings(),
            stabilizationSourceClipId = selected?.id,
            projectVideoEffectId = selected?.takeIf { it.type == ClipType.VIDEO }?.projectVideoEffectId,
            workspaceEffects = selected?.workspaceEffects.orEmpty(),
            videoCrop = selected?.videoCrop,
            chromaKeySettings = selected?.chromaKeySettings,
            faceCropConfig = com.apexstudio.app.data.effect.FaceCropRenderConfig.forMainVideo(selected),
            fxPreset = fxPreset,
            downloadedFxEffectId = downloadedFxEffectId,
            packFxEffectId = packFxEffectId,
            aeFxEffectId = aeFxEffectId,
            fxIntensity = s.fxIntensity,
            fxSpeed = s.fxSpeed,
            // AR Face parity: bake the active AR card's graded look +
            // festival banner text so the export matches the preview.
            arFilterId = s.activeArFilterId,
            arFilterIntensity = s.arFilterIntensity,
            arFilterCustomText = s.arFilterCustomText,
            clipSpeed = speed,
            // Variable speed curve (PR-E): the export follows the
            // curve; constant [clipSpeed] is the no-curve fallback.
            speedPoints = selected?.speedPoints ?: emptyList(),
            keyframes = selected?.keyframes ?: KeyframeTrack(),
            sharedVideoClip = selected?.let { clip -> s.project?.sharedVideoClip(clip.id) },
            cropRect = s.cropRect.takeIf { !it.isFullFrame() },
            // Shape mask (Mask tool) on the main clip.
            mask = selected?.mask,
            // Pin & Sway pins (main-track video only, matching the tool).
            pinSway = selected?.takeIf { it.isPinSwayTarget() }?.pinSway,
            cameraTracking = selected?.takeIf { it.isCameraTrackingTarget() }?.cameraTracking,
        sliceReveal = selected?.sliceReveal,
            textOverlays = selected?.textOverlays ?: emptyList(),
            signature = s.project?.signature,
            // Template projects force the ApexStudio watermark ON: it cannot be removed
            // in the template flow. Free-form projects still honour the user's export
            // setting (share-to-remove).
            apexWatermarkEnabled = _export.value.settings.apexWatermarkEnabled || (s.project?.watermarkEnabled == true),
            isProjectColorGradeTarget = selectedColorGradeTarget,
            colorStudioGrade = s.project?.colorStudioGrade.takeIf { selectedColorGradeTarget },
            stickers = stickers,
            videoDrawings = selectedExportDrawings(s, selected?.id),
            videoDrawingClipId = selected?.id,
            trimStartMs = selected?.trimStartMs ?: 0L,
            trimEndMs = selected?.trimEndMs ?: 0L,
            keyframeTimelineStartMs = selected?.let { clip ->
                com.apexstudio.app.domain.model.SpeedCurveMath.timelineStartMsForClip(
                    s.project?.clips.orEmpty(), clip
                )
            } ?: 0L,
            pitchSemitones = audioSt.pitchSemitones,
            // Per-clip Volume tool: the clip's own gain multiplies the
            // global audio volume, so what the user hears in the preview
            // is exactly what bakes into the export.
            volume = (selected?.volume ?: 1f) * (if (audioSt.isMuted) 0f else audioSt.volume),
            globalAudioVolume = if (audioSt.isMuted) 0f else audioSt.volume,
            // Clean Voice: the selected clip's denoise setting rides
            // into the export with the same processor the preview uses.
            denoiseEnabled = selected?.denoiseEnabled ?: false,
            denoiseStrength = selected?.denoiseStrength
                ?: com.apexstudio.app.domain.model.DenoiseStrength.MEDIUM,
            voiceIsolateStrength = selected?.voiceIsolateStrength ?: 0f,
            lowEQ = audioSt.lowEQ,
            midEQ = audioSt.midEQ,
            highEQ = audioSt.highEQ,
            reverbEnabled = audioSt.reverbEnabled,
            reverbPreset = audioSt.reverbPreset,
            echoEnabled = audioSt.echoEnabled,
            bassBoostEnabled = audioSt.bassBoostEnabled,
            bassBoostStrength = audioSt.bassBoostStrength,
            overlayAudioSources = buildOverlayAudioExportSources(
                s.project?.clips.orEmpty(), s.hiddenVideoLayers
            ),
            pipOverlays = pipOverlays,
            transitionType = transitionType,
            transitionGlId = transitionGlId,
            transitionDurationMs = 0L,
            // Royalty-free music library: mix every unmuted timeline audio
            // track (downloaded Jamendo tracks, built-in tracks, device
            // imports) over the exported audio — see MusicExportMixer.
            // project.audioTracks is the same list the live preview plays,
            // so the export matches what the user hears.
            musicMixTracks = (s.project?.audioTracks ?: emptyList()).let { tracks ->
                tracks.filter { com.apexstudio.app.data.engine.AudioPlaybackMix.isEnabled(it, tracks) }
            },
            magicConfig = s.magicConfig
    )
    // Background removal (PR-B): an eligible clip is baked with the
    // matte applied first, then exported through the normal path —
    // see MatteExportBake.kt. Ineligible clips skip the bake.
    val matteClip = com.apexstudio.app.data.segmentation.MatteBakePlanner.clipToBakeForSelected(selected)
    // "HD Video" enhance (export-sheet toggle): ESPCN upscale bake + colour lift,
    // see HdVideoExport.kt. It cannot share one export with the matte bake.
    val hdVideoRequested = _export.value.settings.hdVideoEnabled && selected?.type == ClipType.VIDEO
    if (hdVideoRequested && matteClip != null) {
        _export.update {
            it.copy(
                isExporting = false,
                error = "HD Video can't be combined with the background-removal / body-effect bake in one export. Turn HD Video off, or export the clip without that effect.",
                outputUri = null,
                warning = null
            )
        }
        return
    }
    if (matteClip == null) {
        if (hdVideoRequested) {
            val hdConfig = exportConfig.copy(
                resolution = com.apexstudio.app.data.video.HdVideoPlanner.capResolutionAt1080(exportConfig.resolution),
                projectVideoEffectId = com.apexstudio.app.data.template.ProjectVideoPresets.COLOR_LIFT_EFFECT_ID
            )
            startHdVideoExport(selected!!, hdConfig)
        } else {
            engine.startExport(inputUri, exportConfig)
        }
    } else {
        startMatteBakedSelectedExport(matteClip, exportConfig)
    }
}


fun EditorViewModel.setExportProgress(p: Float) = _export.update {
    it.copy(progress = p, isExporting = p < 1f)
}


fun EditorViewModel.setExportOutputUri(uri: String?) = _export.update { it.copy(outputUri = uri) }

fun EditorViewModel.setExportError(error: String?) = _export.update { it.copy(error = error) }


/** PiP audio is mixed once, independently of the selected V1 clip and added music. */
internal fun buildOverlayAudioExportSources(
    clips: List<MediaClip>,
    hiddenVideoLayers: Set<Int> = emptySet()
): List<ExportEngine.AudioExportSource> = buildAudioExportSources(
    clips.filter { it.type == ClipType.OVERLAY }, emptyList(), hiddenVideoLayers
)

/**
 * Maps canonical project audio to the standalone export timeline. Main video
 * clip audio follows editor clip order; video-backed overlay clips and extra
 * tracks retain their absolute timeline placement. Media3 mixes the resulting
 * parallel source sequences.
 */
internal fun buildAudioExportSources(
    clips: List<MediaClip>,
    audioTracks: List<AudioTrack>,
    hiddenVideoLayers: Set<Int> = emptySet()
): List<ExportEngine.AudioExportSource> = buildList {
    var clipTimelinePositionMs = 0L
    clips.forEach { clip ->
        val mainVisual = clip.trackIndex == 0 &&
            (clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE)
        val audibleOverlay = clip.type == ClipType.OVERLAY &&
            clip.trackIndex !in hiddenVideoLayers && clip.overlayVolume.isFinite() &&
            clip.overlayVolume > 0f
        if (clip.type == ClipType.VIDEO || audibleOverlay) add(
            ExportEngine.AudioExportSource(
                uri = clip.uri,
                trimStartMs = clip.trimStartMs,
                trimEndMs = clip.trimEndMs,
                // Overlay audio is independent of V1 and follows the same
                // project-time offset as its visual layer.
                timelinePositionMs = if (clip.type == ClipType.OVERLAY || clip.trackIndex != 0) {
                    clip.timelineOffsetMs.coerceAtLeast(0L)
                } else {
                    clipTimelinePositionMs
                },
                speedPoints = clip.speedPoints,
                // Visual overlays currently use curves or native 1x playback,
                // not the V1-only legacy constant speed multiplier.
                constantSpeedOverride = if (audibleOverlay) 1f else clip.speedMultiplier,
                sourceGain = if (audibleOverlay) clip.overlayVolume else clip.volume,
                denoiseEnabled = clip.denoiseEnabled,
                denoiseStrength = clip.denoiseStrength,
                voiceIsolateStrength = clip.voiceIsolateStrength
            )
        )
        if (mainVisual) {
            // Still images consume V1 time even though they have no audio.
            // Absolute overlay placement must never advance the V1 cursor.
            val durationMs = clip.effectiveDurationMs().coerceAtLeast(0L)
            clipTimelinePositionMs = if (clipTimelinePositionMs > Long.MAX_VALUE - durationMs) {
                Long.MAX_VALUE
            } else {
                clipTimelinePositionMs + durationMs
            }
        }
    }
    audioTracks.filter {
        com.apexstudio.app.data.engine.AudioPlaybackMix.isEnabled(it, audioTracks)
    }.forEach { track ->
        add(
            ExportEngine.AudioExportSource(
                uri = track.uri,
                trimStartMs = track.trimStartMs,
                trimEndMs = track.trimEndMs,
                timelinePositionMs = track.startTimeMs.coerceAtLeast(0L),
                // Music and voiceover remain at their native playback rate.
                constantSpeedOverride = 1f,
                // Track gain/keyframes are absolute and applied by the final
                // sample-accurate processor; sourceGain remains unity to avoid
                // multiplying the scalar volume twice or distorting keyframes.
                sourceGain = 1f,
                trackVolume = track.volume,
                trackFadeInMs = track.fadeInMs,
                trackFadeOutMs = track.fadeOutMs,
                trackVolumeKeyframes = track.volumeKeyframes
            )
        )
    }
}

/**
 * Exports a standalone AAC timeline mix. Main video clip audio is placed in
 * editor clip order, overlay video audio and unmuted canonical project audio
 * tracks use their timeline offsets; each source keeps its own trim/speed and
 * standalone tracks retain their fade and absolute volume automation settings.
 */
fun EditorViewModel.startAudioExport(
    outputFileName: String = "apex_studio_audio.m4a"
) {
    if (_export.value.isExporting) return
    val s = _state.value
    val engine = exportEngine ?: run {
        _export.update { it.copy(error = "Export engine is not ready.", outputUri = null) }
        return
    }
    _export.update { it.copy(isExporting = true, progress = 0f, stage = ExportProgressStage.AUDIO_MIX, error = null, outputUri = null) }

    val audioSt = _audio.value
    // project.audioTracks is canonical; audio-studio's cached track list can lag.
    val project = s.project
    val sources = buildAudioExportSources(
        project?.clips.orEmpty(),
        project?.audioTracks.orEmpty(),
        s.hiddenVideoLayers
    )
    if (sources.isEmpty()) {
        _export.update {
            it.copy(isExporting = false, progress = 0f, error = "No audio sources are available to export.")
        }
        return
    }
    engine.startAudioExport(
        sources,
        ExportEngine.ExportConfig(
            pitchSemitones = audioSt.pitchSemitones,
            lowEQ = audioSt.lowEQ,
            midEQ = audioSt.midEQ,
            highEQ = audioSt.highEQ,
            reverbEnabled = audioSt.reverbEnabled,
            reverbPreset = audioSt.reverbPreset,
            echoEnabled = audioSt.echoEnabled,
            bassBoostEnabled = audioSt.bassBoostEnabled,
            bassBoostStrength = audioSt.bassBoostStrength,
            volume = if (audioSt.isMuted) 0f else audioSt.volume,
            // Retain the old global fallback for any source created by a
            // legacy caller without a constantSpeedOverride.
            clipSpeed = s.playbackSpeed
        ),
        outputFileName
    )
}

/**
 * Export path for IMAGE clips (PR F).
 *
 * A still image cannot go through Media3 Transformer directly, so:
 *  1. Render the clip's [PhotoEditSettings] (crop / adjust / LUT /
 *     rotate+flip) into a bitmap with [PhotoEditRenderer] — the exact
 *     same pipeline the live preview uses, so export is WYSIWYG.
 *  2. Encode the bitmap as a short H.264 still video with
 *     [PhotoVideoEncoder] (clip duration, honouring trim).
 *  3. Run the standard Transformer export on that video so text
 *     overlays, stickers, FX, transitions and PiP still apply.
 * The temp video is deleted once the export terminates.
 */
fun EditorViewModel.startPhotoExport(
    clip: MediaClip,
    resolution: String,
    fps: Int,
    quality: String,
    aspectRatio: String = _export.value.settings.aspectRatio,
    bitrateMbps: Int = _export.value.settings.bitrateMbps
) {
    if (_export.value.isExporting) return
    if (ExportResolution.canonical(resolution) == "8K") {
        _export.update {
            it.copy(
                error = "8K still-photo export is not available yet; the photo renderer is memory-limited to 4K. Choose 4K or lower.",
                outputUri = null,
                warning = null
            )
        }
        return
    }
    val engine = exportEngine ?: run {
        _export.update { it.copy(error = "Export engine is not ready.", outputUri = null) }
        return
    }
    // Derive the photo still-video resolution from the user-selected export
    // quality. Capped at 4K: 8K intermediates (7680px, ~600MB transient)
    // risk OOM and exceed MediaCodec H.264 limits on most devices.
    val photoMaxDim = when {
        resolution.contains("4320") || resolution.contains("8k", ignoreCase = true) -> 3840
        resolution.contains("4k", ignoreCase = true) || resolution.contains("2160") -> 3840
        resolution.contains("1440") -> 2560
        resolution.contains("720") -> 1280
        else -> 1920 // 1080p and below
    }
    val ctx = context ?: run {
        _export.update { it.copy(error = "Photo export is unavailable without an application context.", outputUri = null) }
        return
    }
    // Freeze project layers and settings before the asynchronous photo encoding.
    val snapshot = _state.value
    val config = buildPhotoExportConfig(
        snapshot, clip, resolution, fps, quality, aspectRatio, bitrateMbps,
        // Template projects force the ApexStudio watermark ON: it cannot be removed
        // in the template flow.
        apexWatermarkEnabled = _export.value.settings.apexWatermarkEnabled || (snapshot.project?.watermarkEnabled == true)
    )
    val run = Any()
    photoExportRun = run
    _export.update { it.copy(isExporting = true, progress = 0f, stage = null, error = null, outputUri = null) }

    photoExportJob = viewModelScope.launch(Dispatchers.IO) {
        var tempVideo: File? = null
        try {
            val trimmedMs = photoExportSourceDurationMs(clip)
            // Same Colour Match resolution as the live preview: the clip's
            // own match wins, else the project-wide match.
            val clipColorMatch = clip.gpuFilterConfig.colorMatch
            val photoColorMatch = clipColorMatch ?: snapshot.adjustments.colorMatch
            val photoColorMatchIntensity = if (clipColorMatch != null) {
                clip.gpuFilterConfig.colorMatchIntensity
            } else {
                snapshot.adjustments.colorMatchIntensity
            }
            val bitmap = PhotoEditRenderer.renderEdited(
                ctx,
                clip.uri,
                clip.photoEdit,
                maxDim = photoMaxDim,
                colorMatch = photoColorMatch,
                colorMatchIntensity = photoColorMatchIntensity
            ) ?: throw IllegalStateException("Could not decode photo: ${clip.name}")
            // Phase 4: Ken Burns motion bakes into the still-video when enabled.
            try {
                tempVideo = PhotoVideoEncoder.encodeStillImage(
                    ctx,
                    bitmap,
                    trimmedMs,
                    kenBurns = clip.photoEdit.kenBurns,
                    frameRate = fps
                ) ?: throw IllegalStateException("Could not encode photo video")
            } finally {
                bitmap.recycle()
            }

            val previousEngineState = engine.exportState.value
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                coroutineContext.ensureActive()
                if (photoExportRun !== run) throw kotlinx.coroutines.CancellationException("Photo export cancelled")
                engine.startExport(android.net.Uri.fromFile(tempVideo).toString(), config)
            }
            // Wait for the export to terminate with a proper timeout (30 min cap
            // so a stuck export can't leak the file or the coroutine).
            // Ignore the preceding export's completion: startExport dispatches
            // asynchronously, so its old output/error can still be visible here.
            val completed = kotlinx.coroutines.withTimeoutOrNull(30L * 60L * 1000L) {
                engine.exportState.first { current ->
                    isNewPhotoExportTerminal(previousEngineState, current)
                }
                true
            }
            if (completed == null) {
                Log.w("EditorViewModel", "Photo export timed out after 30 min; cancelling")
                kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                    engine.cancelExport()
                }
                throw IllegalStateException("Photo export timed out")
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main.immediate) {
                if (photoExportRun === run) engine.cancelExport()
            }
            throw cancelled
        } catch (e: Exception) {
            Log.e("EditorViewModel", "Photo export failed", e)
            if (photoExportRun === run) _export.update { it.copy(isExporting = false, error = e.message) }
        } finally {
            try {
                tempVideo?.delete()
            } catch (_: Exception) {
            }
            if (photoExportRun === run) {
                photoExportRun = null
                photoExportJob = null
            }
        }
    }
}

internal fun isNewPhotoExportTerminal(
    previous: ExportEngine.ExportProgressState,
    current: ExportEngine.ExportProgressState
): Boolean = current !== previous && !current.isExporting

/** Retained source time before the IMAGE variable-speed export processor. */
internal fun photoExportSourceDurationMs(clip: MediaClip): Long {
    require(clip.durationMs > 0L) { "Photo duration must be positive" }
    val start = clip.trimStartMs.coerceAtLeast(0L)
    val end = when (clip.trimEndMs) {
        0L, Long.MAX_VALUE -> clip.durationMs
        else -> minOf(clip.trimEndMs, clip.durationMs)
    }
    require(end > start) { "Photo trim has no retained frames" }
    return end - start
}

/** Pure snapshot mapping shared by photo export and host regressions. */
@androidx.media3.common.util.UnstableApi
internal fun buildPhotoExportConfig(
    s: EditorState,
    clip: MediaClip,
    resolution: String,
    fps: Int,
    quality: String,
    aspectRatio: String,
    bitrateMbps: Int,
    apexWatermarkEnabled: Boolean = true
): ExportEngine.ExportConfig {
    val stickers = (s.project?.stickers ?: emptyList()) + clip.stickers
    val pipOverlays = buildPipOverlayExportConfigs(s.project?.clips.orEmpty(), s.hiddenVideoLayers)
    // Single photo: no between-clips transition (see video path).
    val transitionGlIdPhoto: String? = null
    val transitionType: com.apexstudio.app.data.gl.TransitionEngine.Companion.TransitionType? = null
    return ExportEngine.ExportConfig(
        resolution = resolution,
        fps = fps,
        quality = quality,
        aspectRatio = aspectRatio,
        preserveInputAspectRatio = !clip.photoEdit.canvas.isOriginal,
        bitrateMbps = bitrateMbps,
        isPhotoExport = true,
        // Photo edits are baked into the frames already.
        filterPreset = null,
        filterIntensity = 0f,
        adjustments = VideoAdjustments(),
        cropRect = null,
        // IMAGE timeline ignores legacy constant speed; retain its curve.
        clipSpeed = 1f,
        speedPoints = clip.speedPoints,
        keyframeTimelineStartMs = com.apexstudio.app.domain.model.SpeedCurveMath
            .timelineStartMsForClip(s.project?.clips.orEmpty(), clip),
        // Shape mask (Mask tool) on the photo clip.
        mask = clip.mask,
        keyframes = clip.keyframes,
        fxPreset = com.apexstudio.app.data.fx.FxPreset.byId(s.activeFxId),
        downloadedFxEffectId = s.activeFxId?.takeIf {
            com.apexstudio.app.data.fx.FxPreset.byId(it) == null &&
                !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it) &&
                !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
        },
        packFxEffectId = s.activeFxId?.takeIf {
            com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it)
        },
        aeFxEffectId = s.activeFxId?.takeIf {
            com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
        },
        fxIntensity = s.fxIntensity,
        fxSpeed = s.fxSpeed,
        // AR Face parity on the photo path too.
        arFilterId = s.activeArFilterId,
        arFilterIntensity = s.arFilterIntensity,
        arFilterCustomText = s.arFilterCustomText,
        textOverlays = clip.textOverlays,
        signature = s.project?.signature,
        apexWatermarkEnabled = apexWatermarkEnabled,
        stickers = stickers,
        videoDrawings = selectedExportDrawings(s, clip.id),
        videoDrawingClipId = clip.id,
        // The generated still-video is zero-based, but its duration remains the
        // retained source span used as the speed-curve/keyframe mapping domain.
        trimStartMs = 0L,
        trimEndMs = photoExportSourceDurationMs(clip),
        // Stills carry no audio.
        pitchSemitones = 0f,
        volume = 1f,
        pipOverlays = pipOverlays,
        overlayAudioSources = buildOverlayAudioExportSources(
            s.project?.clips.orEmpty(), s.hiddenVideoLayers
        ),
        musicMixTracks = s.project?.audioTracks.orEmpty().let { tracks ->
            tracks.filter { com.apexstudio.app.data.engine.AudioPlaybackMix.isEnabled(it, tracks) }
        },
        transitionType = transitionType,
        transitionGlId = transitionGlIdPhoto,
        transitionDurationMs = 0L,
        magicConfig = s.magicConfig
    )
}

/** A snapshot-scoped Color Studio grade export; it never mutates or replaces project media. */
fun EditorViewModel.startColorStudioTimelineExport(grade: ColorStudioGrade) {
    if (_export.value.isExporting) return
    val snapshot = try { captureColorTimelineExportSnapshot(grade) } catch (failure: IllegalArgumentException) {
        _export.update { it.copy(error = failure.message, outputUri = null, warning = null) }
        return
    }
    startColorStudioTimelineExport(snapshot)
}

/** Use exactly the plan whose sources were checked, even if controls changed during that check. */
internal fun EditorViewModel.startColorStudioTimelineExport(snapshot: ColorTimelineExportSnapshot) {
    if (_export.value.isExporting) return
    val engine = exportEngine ?: run {
        _export.update { it.copy(error = "Export engine is not ready.", outputUri = null) }
        return
    }
    _export.update { it.copy(isExporting = true, progress = 0f, error = null, outputUri = null, warning = null) }
    engine.startProjectExport(snapshot.clips, snapshot.config,
        "apex_studio_color_graded_timeline_${java.util.UUID.randomUUID()}.mp4")
}

/** Same eligibility explanation used by the action, safe to show before the user starts a render. */
internal fun EditorViewModel.colorStudioTimelineExportBlocker(
    grade: ColorStudioGrade,
    eightKAvailability: EightKExportAvailability? = null
): String? {
    val snapshot = _state.value
    val audioSnapshot = _audio.value
    val settings = _export.value.settings
    val filterPreset = resolveColorGradeGlobalFilter(snapshot)
    return colorStudioTimelineExportBlocker(
        grade, snapshot, audioSnapshot, settings, filterPreset,
        eightKAvailability ?: cachedEightKAvailability(settings)
    )
}

private fun colorStudioTimelineExportBlocker(
    grade: ColorStudioGrade,
    snapshot: EditorState,
    audio: AudioStudioState,
    settings: ExportSettings,
    filterPreset: com.apexstudio.app.data.filter.FilterPreset?,
    eightKAvailability: EightKExportAvailability? = null
): String? {
    projectVisualScopeUnsupportedReason(snapshot)?.let { return it }
    if (snapshot.activeFilterId != null && filterPreset == null) {
        return "The selected global filter is unavailable for export. Reapply the filter or use selected-clip export."
    }
    // This cached membership check only drives the UI blocker; ExportEngine re-verifies the pack digest.
    if (snapshot.activeFxId != null &&
        com.apexstudio.app.data.fx.FxPreset.byId(snapshot.activeFxId) == null &&
        com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.value.none { it.id == snapshot.activeFxId } &&
        !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(snapshot.activeFxId) &&
        !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(snapshot.activeFxId)
    ) {
        return "The selected global FX is unavailable for export. Reapply the effect or use selected-clip export."
    }
    if (ExportResolution.canonical(settings.resolution) == "8K") {
        val reason = videoExportSettingsUnsupportedReason(
            "8K", settings.frameRate, settings.quality.label.lowercase(),
            settings.aspectRatio, settings.bitrateMbps, eightKAvailability
        )
        if (reason != null) return reason
    }
    val encoderPlan = (eightKAvailability as? EightKExportAvailability.Supported)?.plan
    val config = buildProjectExportConfig(
        snapshot, audio, settings, filterPreset, encoderPlan = encoderPlan
    ).copy(colorStudioGrade = grade)
    return projectCompositionUnsupportedReason(projectMainExportClips(snapshot), config)
}

private fun cachedEightKAvailability(settings: ExportSettings): EightKExportAvailability? {
    if (ExportResolution.canonical(settings.resolution) != "8K") return null
    val request = eightKCapabilityRequestForSettings(
        settings.aspectRatio, settings.frameRate, settings.quality.label.lowercase(), settings.bitrateMbps
    )
    return Export8kCapability.cached(request)
}

private fun EditorViewModel.resolveColorGradeGlobalFilter(state: EditorState): com.apexstudio.app.data.filter.FilterPreset? {
    val filterId = state.activeFilterId ?: return null
    val ctx = context ?: return null
    return try {
        com.apexstudio.app.data.filter.LutFilterEngine(ctx).manifest.filters.firstOrNull { it.id == filterId }
    } catch (_: Exception) { null }
}

/** One immutable plan shared by rendered timeline comparison and graded timeline export. */
internal data class ColorTimelineExportSnapshot(
    val clips: List<MediaClip>,
    val config: ExportEngine.ExportConfig
)

/** Capture eligibility and all render inputs together; never re-read a live project after preflight. */
internal fun buildColorTimelineExportSnapshot(
    state: EditorState,
    audio: AudioStudioState,
    settings: ExportSettings,
    grade: ColorStudioGrade,
    filterPreset: com.apexstudio.app.data.filter.FilterPreset? = null,
    eightKAvailability: EightKExportAvailability? = cachedEightKAvailability(settings)
): ColorTimelineExportSnapshot {
    val reason = colorStudioTimelineExportBlocker(
        grade, state, audio, settings, filterPreset, eightKAvailability
    )
    require(reason == null) { reason ?: "Timeline Color rendering is unavailable." }
    val encoderPlan = (eightKAvailability as? EightKExportAvailability.Supported)?.plan
    return ColorTimelineExportSnapshot(
        projectMainExportClips(state).toList(),
        buildProjectExportConfig(state, audio, settings, filterPreset, encoderPlan = encoderPlan)
            .copy(colorStudioGrade = grade)
    )
}

internal fun EditorViewModel.captureColorTimelineExportSnapshot(
    grade: ColorStudioGrade,
    eightKAvailability: EightKExportAvailability? = null
): ColorTimelineExportSnapshot {
    check(!_export.value.isExporting) { "Wait for the current export to finish before rendering a comparison." }
    val state = _state.value
    return buildColorTimelineExportSnapshot(state, _audio.value, _export.value.settings, grade,
        resolveColorGradeGlobalFilter(state), eightKAvailability ?: cachedEightKAvailability(_export.value.settings))
}
