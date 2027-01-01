package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.engine.AudioPlaybackMix
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.EightKExportAvailability
import com.apexstudio.app.data.export.Export8kCapability
import com.apexstudio.app.data.export.ExportRequest
import com.apexstudio.app.data.export.ExportVideoEncoderPlan
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.export.eightKCapabilityRequestForSettings
import com.apexstudio.app.data.export.projectCompositionUnsupportedReason
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.OneTapLooks
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ExportResolution
import com.apexstudio.app.domain.model.ExportSettings
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.state.AudioStudioState
import com.apexstudio.app.presentation.state.EditorState
import kotlinx.coroutines.flow.update

import com.apexstudio.app.domain.model.timeline.sharedVideoClip
internal fun resolveProjectExportFilterPreset(
    state: EditorState,
    manifestFilters: List<FilterPreset>
): FilterPreset? {
    val filterId = state.activeFilterId ?: return null
    return manifestFilters.firstOrNull { it.id == filterId }
        ?: state.customImportedLuts.firstOrNull { it.id == filterId }
}

internal fun projectMainExportClips(state: EditorState): List<MediaClip> =
    state.project?.clips.orEmpty().filter {
        it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
    }

/**
 * The legacy project exporter accepts one source/placement per AudioTrack.
 * A typed lane can contain several AudioClips, so exporting its legacy
 * projection would silently omit every clip after the first. Stop before
 * creating output until the composition exporter consumes typed audio lanes.
 */
internal fun projectTypedAudioExportUnsupportedReason(state: EditorState): String? {
    val lane = state.project?.timeline?.tracks
        ?.filterIsInstance<com.apexstudio.app.domain.model.timeline.AudioTrack>()
        ?.firstOrNull { it.clips.size > 1 }
        ?: return null
    return "One sound row has several clips, which exporting the whole project can't include yet. Export stopped so no sound is left out."
}

internal fun buildProjectExportConfig(
    state: EditorState,
    audio: AudioStudioState,
    settings: ExportSettings,
    filterPreset: FilterPreset? = null,
    includeSharedVideoClips: Boolean = true,
    encoderPlan: ExportVideoEncoderPlan? = null
): ExportEngine.ExportConfig = ExportEngine.ExportConfig(
    resolution = ExportResolution.canonical(settings.resolution),
    fps = settings.frameRate,
    // Ultra Smooth HDR blending is a 60 fps feature only (see ColourPanel).
    ultraSmooth = settings.ultraSmooth && settings.frameRate == 60,
    quality = settings.quality.label.lowercase(),
    aspectRatio = settings.aspectRatio,
    bitrateMbps = settings.bitrateMbps,
    videoMimeType = encoderPlan?.mimeType ?: androidx.media3.common.MimeTypes.VIDEO_H264,
    videoEncoderName = encoderPlan?.codecName,
    hdrOutputMode = if (settings.dolbyVisionEnabled) com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION else settings.hdrOutputMode,
    filterPreset = filterPreset,
    filterIntensity = state.filterIntensity,
    signature = state.project?.signature,
    // Template projects force the ApexStudio watermark ON: it cannot be removed
    // in the template flow. Free-form projects still honour the user's export
    // setting (share-to-remove).
    apexWatermarkEnabled = settings.apexWatermarkEnabled || (state.project?.watermarkEnabled == true),
    watermark = state.project?.watermark ?: com.apexstudio.app.domain.model.WatermarkSettings(),
    clipTransitions = state.project?.transitions.orEmpty(),
    videoDrawings = state.project?.videoDrawings.orEmpty(),
    stickers = state.project?.stickers.orEmpty(),
    colorStudioGrade = state.project?.colorStudioGrade,
    adjustmentLayers = state.project?.adjustmentLayers.orEmpty(),
    hiddenAdjustmentLayers = state.project?.hiddenAdjustmentLayers.orEmpty(),
    sharedVideoClips = if (includeSharedVideoClips) {
        state.project?.let { project ->
            project.clips.mapNotNull { clip ->
                project.sharedVideoClip(clip.id)?.let { clip.id to it }
            }.toMap()
        }.orEmpty()
    } else emptyMap(),
    adjustments = state.adjustments,
    fxPreset = FxPreset.byId(state.activeFxId),
    downloadedFxEffectId = state.activeFxId?.takeIf {
        FxPreset.byId(it) == null &&
            !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it) &&
            !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
    },
    packFxEffectId = state.activeFxId?.takeIf {
        com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(it)
    },
    aeFxEffectId = state.activeFxId?.takeIf {
        com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(it)
    },
    fxIntensity = state.fxIntensity,
    fxSpeed = state.fxSpeed,
    pitchSemitones = audio.pitchSemitones,
    volume = if (audio.isMuted) 0f else audio.volume,
    globalAudioVolume = if (audio.isMuted) 0f else audio.volume,
    lowEQ = audio.lowEQ,
    midEQ = audio.midEQ,
    highEQ = audio.highEQ,
    reverbEnabled = audio.reverbEnabled,
    reverbPreset = audio.reverbPreset,
    echoEnabled = audio.echoEnabled,
    bassBoostEnabled = audio.bassBoostEnabled,
    bassBoostStrength = audio.bassBoostStrength,
    musicMixTracks = state.project?.audioTracks.orEmpty().let { tracks ->
        tracks.filter { AudioPlaybackMix.isEnabled(it, tracks) }
    },
    // Poori timeline duration: music/overlay tail V1 se aage ho to
    // export utna hi lamba hoga, V1 par kat nahi jayega.
    timelineDurationMs = computeTimelineDurationMs(
        state.project?.clips.orEmpty().filter {
            it.trackIndex == 0 || it.trackIndex !in state.hiddenVideoLayers
        },
        state.project?.audioTracks.orEmpty().let { tracks ->
            tracks.filter { AudioPlaybackMix.isEnabled(it, tracks) }
        },
        state.project?.transitions.orEmpty()
    )
)

internal fun wholeProjectExportUnsupportedReason(
    state: EditorState,
    audio: AudioStudioState,
    settings: ExportSettings,
    filterPreset: FilterPreset? = null,
    eightKAvailability: EightKExportAvailability? = null,
    hdrCapability: com.apexstudio.app.data.export.HdrExportCapabilitySnapshot? = null
): String? {
    val effectiveHdrMode = if (settings.dolbyVisionEnabled) {
        com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
    } else settings.hdrOutputMode
    if (ExportResolution.canonical(settings.resolution) == "8K" ||
        effectiveHdrMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR
    ) {
        val settingsReason = videoExportSettingsUnsupportedReason(
            ExportResolution.canonical(settings.resolution), settings.frameRate,
            settings.quality.label.lowercase(), settings.aspectRatio, settings.bitrateMbps,
            eightKAvailability = eightKAvailability,
            hdrOutputMode = effectiveHdrMode,
            hdrCapability = hdrCapability
        )
        if (settingsReason != null) return settingsReason
    }
    val activeFilterMirrorsViralHdr =
        OneTapLooks.isValidRenderConfig(state.activeGpuFilterConfig) &&
            state.activeFilterId == state.activeGpuFilterConfig.filterPresetId
    return projectVisualScopeUnsupportedReason(state)
    ?: projectTypedAudioExportUnsupportedReason(state)
    ?: if (state.activeFilterId != null && !activeFilterMirrorsViralHdr && filterPreset == null) {
        "The colour filter you picked couldn't be found. Add it again or choose another filter."
    } else if (state.activeFxId != null && FxPreset.byId(state.activeFxId) == null &&
        com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.value.none { it.id == state.activeFxId } &&
        !com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(state.activeFxId) &&
        !com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(state.activeFxId)
    ) {
        "The effect you picked couldn't be found. Apply it again or choose another effect."
    } else {
        projectCompositionUnsupportedReason(
            projectMainExportClips(state),
            buildProjectExportConfig(
                state, audio, settings, filterPreset, includeSharedVideoClips = false,
                encoderPlan = hdrCapability?.planFor(effectiveHdrMode)
                    ?: (eightKAvailability as? EightKExportAvailability.Supported)?.plan
            )
        )
    }
}

/** Explicit opt-in; the selected-clip route and its visuals remain unchanged. */
fun EditorViewModel.startWholeProjectExport() {
    val settings = _export.value.settings
    beginExport(
        ExportRequest(
            resolution = settings.resolution,
            fps = settings.frameRate,
            quality = settings.quality.label.lowercase(),
            aspectRatio = settings.aspectRatio,
            bitrateMbps = settings.bitrateMbps,
            wholeProject = true,
        )
    )
}

internal fun EditorViewModel.startWholeProjectExportRequest() {
    if (_export.value.isExporting) return
    val snapshot = _state.value
    val audioSnapshot = _audio.value
    val settings = _export.value.settings
    val eightKRequest = eightKCapabilityRequestForSettings(
        settings.aspectRatio, settings.frameRate, settings.quality.label.lowercase(), settings.bitrateMbps
    )
    val effectiveHdrMode = if (settings.dolbyVisionEnabled) {
        com.apexstudio.app.domain.model.HdrOutputMode.DOLBY_VISION
    } else settings.hdrOutputMode
    val hdrRequest = com.apexstudio.app.data.export.hdrCapabilityRequestForSettings(
        settings.resolution, settings.aspectRatio, settings.frameRate,
        settings.quality.label.lowercase(), settings.bitrateMbps
    )
    val hdrSnapshot = if (effectiveHdrMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
        com.apexstudio.app.data.export.DolbyVisionCapability.cached(hdrRequest)
    } else null
    val eightKAvailability = if (ExportResolution.canonical(settings.resolution) == "8K") {
        Export8kCapability.cached(eightKRequest)
    } else null
    val activeFilterMirrorsViralHdr =
        OneTapLooks.isValidRenderConfig(snapshot.activeGpuFilterConfig) &&
            snapshot.activeFilterId == snapshot.activeGpuFilterConfig.filterPresetId
    val filterPreset = if (!activeFilterMirrorsViralHdr && snapshot.activeFilterId != null && context != null) {
        try {
            val lutEngine = com.apexstudio.app.data.filter.LutFilterEngine(context)
            resolveProjectExportFilterPreset(snapshot, lutEngine.manifest.filters)
                ?.takeIf(lutEngine::isCustomLutAvailable)
        } catch (_: Exception) {
            null
        }
    } else null
    val reason = wholeProjectExportUnsupportedReason(
        snapshot, audioSnapshot, settings, filterPreset, eightKAvailability, hdrSnapshot
    )
    if (reason != null) {
        _export.update { it.copy(error = reason, outputUri = null, warning = null) }
        return
    }
    val encoderPlan = hdrSnapshot?.planFor(effectiveHdrMode)
        ?: (eightKAvailability as? EightKExportAvailability.Supported)?.plan
    if (ExportResolution.canonical(settings.resolution) == "8K") {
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
    val engine = exportEngine ?: run {
        _export.update { it.copy(error = "Export engine is not ready.", outputUri = null) }
        return
    }
    val clips = projectMainExportClips(snapshot)
    val config = buildProjectExportConfig(snapshot, audioSnapshot, settings, filterPreset, encoderPlan = encoderPlan)
    val projectId = snapshot.project?.id ?: "project"
    val exportFileName = com.apexstudio.app.data.export.ExportFileNames.projectExport(projectId, System.currentTimeMillis())
    _export.update { it.copy(isExporting = true, progress = 0f, stage = ExportProgressStage.PREPARING, error = null, outputUri = null, warning = null) }
    // Background removal (PR-B): bake eligible clips with the matte
    // applied first, then export — see MatteExportBake.kt.
    val bakeClips = com.apexstudio.app.data.segmentation.MatteBakePlanner
        .clipsToBakeForProject(clips, snapshot.hiddenVideoLayers)
    if (bakeClips.isEmpty()) {
        engine.startProjectExport(clips, config, exportFileName)
    } else {
        startMatteBakedProjectExport(clips, bakeClips, config, exportFileName)
    }
}
