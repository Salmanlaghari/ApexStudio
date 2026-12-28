package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.media.VideoThumbnailExtractor
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.updateSharedKeyframeTrack
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch


fun EditorViewModel.openFilterPanel() {
    // Round-2 colour panel: Filters tab (GPU panel stays for beauty/
    // stabilisation via openGpuFilterPanel's own entry points).
    openColourPanel(COLOUR_TAB_FILTERS)
}

fun EditorViewModel.closeFilterPanel() = closeGpuFilterPanel()


/**
 * The clip GPU filter / beauty edits land on: the selected VIDEO clip,
 * else the first main-track video. A selected adjustment/photo/overlay
 * layer must never swallow beauty edits — the preview renders the main
 * video clip's config, so writing beauty anywhere else left the
 * Glow/Lips/Teeth/Warmth sliders stuck at 0% with no visible effect
 * (Prince, 14 Dec 2026).
 */
internal fun resolveGpuFilterTargetClip(
    clips: List<com.apexstudio.app.domain.model.MediaClip>,
    selectedClipId: String?
): com.apexstudio.app.domain.model.MediaClip? =
    clips.firstOrNull {
        it.id == selectedClipId &&
            it.type == com.apexstudio.app.domain.model.ClipType.VIDEO
    } ?: clips.firstOrNull {
        it.trackIndex == 0 && it.type == com.apexstudio.app.domain.model.ClipType.VIDEO
    } // No VIDEO clip = no target; photo/adjustment par beauty
      // likhna swallowed edit tha (Kilo #490).

// Real-Time GPUImage Video Filtering Studio
fun EditorViewModel.openGpuFilterPanel() {
    val selectedClip = resolveGpuFilterTargetClip(
        _state.value.project?.clips.orEmpty(),
        _state.value.selectedClipId
    )
    val targetId = selectedClip?.id
    val clipConfig = selectedClip?.gpuFilterConfig ?: com.apexstudio.app.data.filter.GpuFilterConfig()
    _state.update {
        it.copy(
            gpuFilterPanelOpen = true,
            gpuFilterTargetClipId = targetId,
            activeGpuFilterConfig = clipConfig,
            filterPanelOpen = false,
            colorGradingLutPanelOpen = false
        )
    }
    ensureFilterThumbnails()
}


fun EditorViewModel.openLaghariPack() {
    openGpuFilterPanel()
    setGpuFilterSelectedTab(4)
}

fun EditorViewModel.closeGpuFilterPanel() = _state.update {
    it.copy(gpuFilterPanelOpen = false, gpuFilterTargetClipId = null)
}


fun EditorViewModel.setGpuFilterConfig(config: com.apexstudio.app.data.filter.GpuFilterConfig) {
    _state.update { state ->
        // Write to the panel's captured target clip so the grade lands on
        // exactly the clip the user opened the panel on — never on a
        // different clip the user may have selected while the panel is up.
        val targetId = state.gpuFilterTargetClipId
            ?: resolveGpuFilterTargetClip(
                state.project?.clips.orEmpty(),
                state.selectedClipId
            )?.id
        val updatedClips = state.project?.clips?.map { clip ->
            if (clip.id == targetId) {
                clip.copy(gpuFilterConfig = config)
            } else clip
        } ?: emptyList()

        state.copy(
            activeGpuFilterConfig = config,
            project = state.project?.copy(clips = updatedClips)
        )
    }
}


fun EditorViewModel.applyColorProfilePreset(profileId: String, intensity: Float = com.apexstudio.app.domain.model.DEFAULT_FILTER_STRENGTH) {
    val profile = com.apexstudio.app.data.filter.GpuColorProfiles.findById(profileId)
    if (profile != null) {
        setGpuFilterConfig(profile.applyWithIntensity(intensity))
    }
}

/** Apply a featured profile to the active clip as one project-history transaction. */
fun EditorViewModel.applyGpuFilterProfilePreset(profileId: String) {
    val profile = com.apexstudio.app.data.filter.GpuColorProfiles.findById(profileId) ?: return
    val snapshot = _state.value
    // Bound to the panel's captured target clip when the GPU filter panel is
    // open; otherwise resolve from the selected clip (Colour panel Filters tab
    // and one-tap looks entry points). Never writes to a different clip.
    val targetId = snapshot.gpuFilterTargetClipId
        ?: resolveGpuFilterTargetClip(
            snapshot.project?.clips.orEmpty(),
            snapshot.selectedClipId
        )?.id
    // Default halka 50% (Prince, 14 Dec 2026): Laghari Vivid full
    // par skin red/yellow ho jati thi; slider se user badha sakta hai.
    val nextConfig = profile.applyWithIntensity(com.apexstudio.app.domain.model.DEFAULT_FILTER_STRENGTH)
    val currentConfig = snapshot.project?.clips?.firstOrNull { it.id == targetId }?.gpuFilterConfig
    if (currentConfig == nextConfig) {
        setGpuFilterConfig(nextConfig)
        return
    }

    if (targetId != null) pushUndo()
    _state.update { state ->
        val clips = state.project?.clips?.map { clip ->
            if (clip.id == targetId) clip.copy(gpuFilterConfig = nextConfig) else clip
        } ?: emptyList()
        state.copy(
            activeGpuFilterConfig = nextConfig,
            project = state.project?.copy(clips = clips)
        )
    }
    if (targetId != null) persistProject()
}



/**
 * Applies a deterministic filter-animation template to a clip (Wave 4 D).
 *
 * The template generates REAL keyframes on the clip's filterKeyframes
 * track via the shared-timeline update (which also rebuilds the legacy
 * keyframe track), so the animation is editable afterwards and preview /
 * export sample it identically. NONE and FULL clear the generated
 * keyframes; FULL is the constant-intensity template. Unknown ids and a
 * missing target clip are silent no-ops (no undo entry, no persist).
 */
fun EditorViewModel.applyFilterAnimation(clipId: String?, templateId: String?) {
    val template = com.apexstudio.app.data.animation.FilterAnimationTemplate.byId(templateId) ?: return
    val project = _state.value.project ?: return
    val targetId = clipId?.takeIf { it.isNotBlank() }
        ?: _state.value.selectedClipId
        ?: project.clips.firstOrNull {
            it.trackIndex == 0 && it.type == com.apexstudio.app.domain.model.ClipType.VIDEO
        }?.id
        ?: return
    if (project.clips.none { it.id == targetId }) return
    val shared = project.sharedVideoClip(targetId) ?: return
    val generated = com.apexstudio.app.data.animation.FilterAnimationTemplates.keyframesFor(
        template, shared.inMs, shared.outMs, shared.filterIntensity
    )
    if (shared.filterKeyframes == generated && shared.filterAnimationId == template.id) return
    pushUndo()
    val updated = project.updateSharedKeyframeTrack(targetId) { clip ->
        clip.copy(
            filterKeyframes = com.apexstudio.app.data.animation.FilterAnimationTemplates.keyframesFor(
                template, clip.inMs, clip.outMs, clip.filterIntensity
            ),
            filterAnimationId = if (template == com.apexstudio.app.data.animation.FilterAnimationTemplate.NONE) null else template.id
        )
    }
    _state.update { current ->
        if (current.project?.id == project.id) current.copy(project = updated) else current
    }
    persistProject()
}


fun EditorViewModel.toggleGpuFilterCompareMode() = _state.update { it.copy(gpuFilterCompareMode = !it.gpuFilterCompareMode) }


fun EditorViewModel.setGpuFilterSplitPosition(split: Float) = _state.update {
    it.copy(gpuFilterSplitPosition = split.coerceIn(0.05f, 0.95f))
}


fun EditorViewModel.setGpuFilterSelectedTab(tab: Int) = _state.update { it.copy(gpuFilterSelectedTab = tab) }


fun EditorViewModel.applyGpuFilterToSelectedClip() {
    val activeConfig = _state.value.activeGpuFilterConfig
    // Apply Grade saves onto the panel's captured target clip — exactly the
    // clip the user opened the filter panel on — never on a different clip
    // the user may have selected while the panel is up.
    val selectedId = _state.value.gpuFilterTargetClipId
        ?: resolveGpuFilterTargetClip(
            _state.value.project?.clips.orEmpty(),
            _state.value.selectedClipId
        )?.id
    if (selectedId != null) {
        _state.update { state ->
            val updatedClips = state.project?.clips?.map { clip ->
                if (clip.id == selectedId) clip.copy(gpuFilterConfig = activeConfig) else clip
            } ?: emptyList()
            state.copy(
                project = state.project?.copy(clips = updatedClips),
                gpuFilterPanelOpen = false,
                gpuFilterTargetClipId = null
            )
        }
        // updateClip already persists with legacy refresh
    } else {
        closeGpuFilterPanel()
    }
}


fun EditorViewModel.applyGpuFilterToAllClips() {
    val activeConfig = _state.value.activeGpuFilterConfig
    _state.update { state ->
        val updatedClips = state.project?.clips?.map { clip ->
            clip.copy(gpuFilterConfig = activeConfig)
        } ?: emptyList()
        state.copy(
            project = state.project?.copy(clips = updatedClips),
            gpuFilterPanelOpen = false
        )
    }
    // updateClip already persists with legacy refresh
}


fun EditorViewModel.resetGpuFilter() {
    val targetId = _state.value.gpuFilterTargetClipId
        ?: resolveGpuFilterTargetClip(
            _state.value.project?.clips.orEmpty(),
            _state.value.selectedClipId
        )?.id
    if (targetId == null) return
    pushUndo()
    val defaultConfig = com.apexstudio.app.data.filter.GpuFilterConfig()
    setGpuFilterConfig(defaultConfig)
}


/** Sets the beauty settings of one clip, keeping the rest of its filter config. */
fun EditorViewModel.updateBeauty(
    clipId: String,
    beauty: com.apexstudio.app.domain.model.BeautySettings
) {
    val targetClip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (targetClip.gpuFilterConfig.beauty == beauty) return
    val previousConfig = targetClip.gpuFilterConfig
    val nextConfig = previousConfig.copy(beauty = beauty)
    _state.update { state ->
        val updatedClips = state.project?.clips?.map { clip ->
            if (clip.id == clipId) clip.copy(gpuFilterConfig = nextConfig) else clip
        } ?: emptyList()
        state.copy(
            // Always sync the panel's beauty values. The old
            // equality gate (active == previousConfig) silently
            // stopped syncing once the panel config diverged from
            // the clip (e.g. a Laghari filter tap while an
            // adjustment layer was selected), leaving the
            // Glow/Lips/Teeth/Warmth sliders stuck at 0% while the
            // clip value changed underneath (Prince, 14 Dec 2026).
            activeGpuFilterConfig = state.activeGpuFilterConfig.copy(beauty = beauty),
            project = state.project?.copy(clips = updatedClips)
        )
    }
    prepareBeautyFaceGeometry(targetClip)
}


/** Clears the beauty settings of one clip back to the all-zero default. */
fun EditorViewModel.resetBeauty(clipId: String) =
    updateBeauty(clipId, com.apexstudio.app.domain.model.BeautySettings())


/** Applies one beauty configuration to every clip, preserving other filter settings. */
fun EditorViewModel.applyBeautyToAllClips(beauty: com.apexstudio.app.domain.model.BeautySettings) {
    _state.update { state ->
        val updatedClips = state.project?.clips?.map { clip ->
            clip.copy(gpuFilterConfig = clip.gpuFilterConfig.copy(beauty = beauty))
        } ?: emptyList()
        state.copy(
            activeGpuFilterConfig = state.activeGpuFilterConfig.copy(beauty = beauty),
            project = state.project?.copy(clips = updatedClips)
        )
    }
    _state.value.project?.clips?.forEach { prepareBeautyFaceGeometry(it) }
    // updateClip already persists with legacy refresh
}


/**
 * Resolves face geometry for the beauty effect from one representative frame
 * of [clip] (mid-trim). Runs at most once per clip source; any failure leaves
 * the cache without uniforms and the effect simply contributes no node.
 */
private fun EditorViewModel.prepareBeautyFaceGeometry(
    clip: com.apexstudio.app.domain.model.MediaClip,
    force: Boolean = false
) {
    val ctx = context ?: return
    if (!force && clip.gpuFilterConfig.beauty.isDefault) return
    if (com.apexstudio.app.data.ar.BeautyFaceCache.isPrepared(clip.id, clip.uri)) return
    viewModelScope.launch {
        com.apexstudio.app.data.ar.BeautyFaceCache.prepare(clip.id, clip.uri) {
            val playableUri = com.apexstudio.app.data.media.MediaUriResolver
                .resolvePlayableUri(ctx, clip.uri).toString()
            val midMs = clip.trimStartMs +
                ((clip.trimEndMs - clip.trimStartMs) / 2L).coerceAtLeast(0L)
            com.apexstudio.app.data.media.VideoThumbnailExtractor
                .extractFrame(ctx, playableUri, midMs)
        }
    }
}


fun EditorViewModel.setFilterCategory(id: String) = _state.update { it.copy(filterCategory = id) }

fun EditorViewModel.setActiveFilter(id: String?) = _state.update { it.copy(activeFilterId = id) }

fun EditorViewModel.setFilterIntensity(v: Float) = _state.update { it.copy(filterIntensity = v.coerceIn(0f, 1f)) }

/** Applies a bundled, downloaded, or imported LUT as a project edit. */
fun EditorViewModel.applyManualLutFilter(id: String?) {
    _state.update { it.copy(activeFilterId = id) }
    commitManualLutSettings()
}

/** Commits the live LUT selection/intensity once, e.g. when an intensity slider gesture ends. */
fun EditorViewModel.commitManualLutSettings() = commitManualLutSettings(recordUndo = true)

private fun EditorViewModel.commitManualLutSettings(recordUndo: Boolean) {
    val snapshot = _state.value
    val filterId = snapshot.activeFilterId
    val project = snapshot.project ?: return
    val intensity = snapshot.filterIntensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
    val next = com.apexstudio.app.domain.model.ProjectLutSettings(filterId, intensity)

    // Grade target: a layer stores its LUT directly; "Original" (null filter)
    // clears the layer LUT instead of persisting an explicit-original snapshot.
    val targetId = snapshot.gradeTargetLayerId
    val targetLayer = targetId?.let { id -> project.adjustmentLayers.firstOrNull { it.id == id } }
    if (targetLayer != null) {
        val nextLayerLut = next.takeIf { it.filterId != null }
        if (targetLayer.lut == nextLayerLut) return
        if (recordUndo) pushUndo()
        _state.update { state ->
            val currentProject = state.project ?: return@update state
            state.copy(
                project = currentProject.copy(
                    adjustmentLayers = currentProject.adjustmentLayers.map { layer ->
                        if (layer.id == targetId) layer.copy(lut = nextLayerLut) else layer
                    }
                )
            )
        }
        persistProject()
        return
    }

    val effectiveBefore = effectiveProjectLutSettings(project)
    if (effectiveBefore == next) return

    if (recordUndo) pushUndo()
    _state.update { state ->
        val currentProject = state.project ?: return@update state
        state.copy(project = currentProject.copy(manualLutOverride = next))
    }
    persistProject()
}

private fun EditorViewModel.effectiveProjectLutSettings(
    project: com.apexstudio.app.domain.model.Project
): com.apexstudio.app.domain.model.ProjectLutSettings {
    val template = project.lastTransmissionTemplateId?.let { templateId ->
        _transmissionTemplates.value.firstOrNull { it.id == templateId }
    }
    return project.manualLutOverride?.let { saved ->
        com.apexstudio.app.domain.model.ProjectLutSettings(
            saved.filterId,
            saved.intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        )
    } ?: template?.let { applied ->
        com.apexstudio.app.domain.model.ProjectLutSettings(
            applied.filterId,
            applied.filterIntensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
        )
    } ?: com.apexstudio.app.domain.model.ProjectLutSettings()
}


// Professional Color Grading LUTs Panel (GPUImage-powered)
fun EditorViewModel.openColorGradingLutPanel() {
    openColourPanel(COLOUR_TAB_FILTERS)
}

fun EditorViewModel.closeColorGradingLutPanel() = _state.update { it.copy(colorGradingLutPanelOpen = false) }

fun EditorViewModel.setLutTargetTrack(target: LutTargetTrack) = _state.update { it.copy(lutTargetTrack = target) }

fun EditorViewModel.toggleLutFavorite(lutId: String) = _state.update {
    val current = it.lutFavoriteIds
    val updated = if (current.contains(lutId)) current - lutId else current + lutId
    it.copy(lutFavoriteIds = updated)
}

fun EditorViewModel.toggleLutCompareMode() = _state.update { it.copy(lutCompareMode = !it.lutCompareMode) }

fun EditorViewModel.setLutCompareSplitPosition(split: Float) = _state.update {
    it.copy(lutCompareSplitPosition = split.coerceIn(0f, 1f))
}

fun EditorViewModel.resetLutGrading() {
    val before = _state.value
    val resetSettings = com.apexstudio.app.domain.model.ProjectLutSettings()
    val projectNeedsReset = before.project?.let { effectiveProjectLutSettings(it) != resetSettings } == true
    val panelNeedsReset = before.activeFilterId != null || before.filterIntensity != 1f || before.lutCompareMode
    if (!projectNeedsReset && !panelNeedsReset) return
    pushUndo()
    _state.update {
        it.copy(
            activeFilterId = null,
            filterIntensity = com.apexstudio.app.domain.model.DEFAULT_FILTER_STRENGTH,
            lutCompareMode = false
        )
    }
    commitManualLutSettings(recordUndo = false)
}

fun EditorViewModel.importCustomCubeLut(name: String, inputStream: java.io.InputStream): com.apexstudio.app.data.filter.FilterPreset? {
    val ctx = context ?: return null
    val engine = com.apexstudio.app.data.filter.GpuImageLutEngine(ctx)
    // .zip pack: har .cube andar se import, pehla lag jata hai.
    if (name.endsWith(".zip", ignoreCase = true)) {
        var first: com.apexstudio.app.data.filter.FilterPreset? = null
        var count = 0
        runCatching {
            java.util.zip.ZipInputStream(inputStream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null && count < 50) {
                    val entryName = entry.name.substringAfterLast('/')
                    if (!entry.isDirectory && entryName.endsWith(".cube", ignoreCase = true)) {
                        val bytes = zip.readBytes()
                        if (bytes.size in 1..16_000_000) {
                            val p = engine.importCustomCube(entryName, bytes.inputStream())
                            if (p != null) {
                                count++
                                if (first == null) first = p
                                _state.update { it.copy(customImportedLuts = it.customImportedLuts + p) }
                            }
                        }
                    }
                    entry = zip.nextEntry
                }
            }
        }
        if (first != null) {
            com.apexstudio.app.data.filter.FilterThumbnailGenerator.invalidateDynamicCache()
            applyManualLutFilter(first!!.id)
        }
        return first
    }
    val preset = engine.importCustomCube(name, inputStream)
    if (preset != null) {
        _state.update { it.copy(customImportedLuts = it.customImportedLuts + preset) }
        // New LUT added: drop cached thumbnails so they regenerate with it.
        com.apexstudio.app.data.filter.FilterThumbnailGenerator.invalidateDynamicCache()
        applyManualLutFilter(preset.id)
    }
    return preset
}


fun EditorViewModel.setLutGalleryViewMode(mode: com.apexstudio.app.presentation.state.LutGalleryViewMode) = _state.update {
    it.copy(lutGalleryViewMode = mode)
}


fun EditorViewModel.openArFilterPanel() = _state.update { it.copy(arFilterPanelOpen = true) }

fun EditorViewModel.closeArFilterPanel() = _state.update { it.copy(arFilterPanelOpen = false) }

fun EditorViewModel.selectArFilter(id: String?, intensity: Float = 0.85f) {
    _state.update {
        it.copy(activeArFilterId = id, arFilterIntensity = intensity.coerceIn(0f, 1f))
    }
    // Sunglasses and the AI/AR 644 pack pin to the detected face:
    // resolve face geometry for the main clip now so preview + export
    // share one anchor.
    if (id == "ar_sunglasses" ||
        com.apexstudio.app.data.ar.AiArEffectsRegistry.isPackEffectId(id)
    ) {
        val clip = _state.value.project?.clips
            ?.firstOrNull { it.id == _state.value.selectedClipId }
            ?: _state.value.project?.clips?.firstOrNull { it.trackIndex == 0 }
        if (clip != null) prepareBeautyFaceGeometry(clip, force = true)
    }
}

fun EditorViewModel.setArFilterIntensity(v: Float) = _state.update { it.copy(arFilterIntensity = v.coerceIn(0f, 1f)) }

fun EditorViewModel.setArFilterCustomText(text: String) = _state.update { it.copy(arFilterCustomText = text) }


fun EditorViewModel.ensureFilterThumbnails() {
    refreshFilterThumbnailsFromVideo(force = false)
}


fun EditorViewModel.refreshFilterThumbnailsFromVideo(force: Boolean = true) {
    val ctx = context ?: return
    if (!force && (_state.value.filterThumbnails.isNotEmpty() || _state.value.filterThumbnailsLoading)) return
    val manifest = try {
        com.apexstudio.app.data.filter.LutFilterEngine(ctx).manifest
    } catch (e: Exception) {
        Log.w("EditorViewModel", "Failed to load filter manifest", e)
        return
    }
    _state.update { it.copy(filterThumbnailsLoading = true) }
    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val currentTime = _state.value.currentTimeMs
            val activeClip = _state.value.selectedClipId?.let { id ->
                _state.value.project?.clips?.firstOrNull { it.id == id }
            } ?: _state.value.project?.clips?.firstOrNull()

            var frameBitmap: android.graphics.Bitmap? = null
            var frameTimeMs: Long = 0L
            if (activeClip != null && activeClip.uri.isNotBlank()) {
                try {
                    val playableUri = com.apexstudio.app.data.media.MediaUriResolver
                        .resolvePlayableUri(ctx, activeClip.uri).toString()
                    val clipRelativeTime = (currentTime - activeClip.timelineOffsetMs + activeClip.trimStartMs)
                        .coerceIn(activeClip.trimStartMs, activeClip.trimEndMs)
                    frameTimeMs = clipRelativeTime
                    frameBitmap = com.apexstudio.app.data.media.VideoThumbnailExtractor
                        .extractFrame(ctx, playableUri, clipRelativeTime)
                } catch (e: Exception) {
                    Log.w("EditorViewModel", "Failed to extract active video frame at playhead", e)
                }
            }

            if (frameBitmap == null && activeClip != null) {
                frameBitmap = _thumbnails.value[activeClip.id]?.firstOrNull()?.second
            }

            val baseFrame = frameBitmap ?: com.apexstudio.app.data.filter.FilterThumbnailGenerator.createGenericPreviewBitmap(ctx)

            // Cache key: same clip + same second -> reuse real-LUT thumbnails instantly
            val cacheKey = if (frameBitmap != null && activeClip != null) {
                "${activeClip.id}@${frameTimeMs / 1000}"
            } else null
            val composeMap = com.apexstudio.app.data.filter.FilterThumbnailGenerator
                .generateDynamicThumbnails(ctx, baseFrame, manifest, _state.value.customImportedLuts, cacheKey)

            _state.update {
                it.copy(
                    filterThumbnails = composeMap,
                    filterThumbnailsLoading = false
                )
            }
            Log.d("EditorViewModel", "Generated ${composeMap.size} video-frame filter thumbnails")
        } catch (e: Exception) {
            Log.e("EditorViewModel", "Video frame filter thumbnail generation failed", e)
            _state.update { it.copy(filterThumbnailsLoading = false) }
        }
    }
}


fun EditorViewModel.generateFilterThumbnails(sourceFrame: android.graphics.Bitmap) {
    val ctx = context ?: return
    val manifest = try {
        com.apexstudio.app.data.filter.LutFilterEngine(ctx).manifest
    } catch (e: Exception) {
        Log.w("EditorViewModel", "Failed to load filter manifest", e)
        return
    }
    _state.update { it.copy(filterThumbnailsLoading = true) }
    viewModelScope.launch {
        try {
            val composeMap = com.apexstudio.app.data.filter.FilterThumbnailGenerator
                .generateDynamicThumbnails(ctx, sourceFrame, manifest)
            _state.update {
                it.copy(
                    filterThumbnails = composeMap,
                    filterThumbnailsLoading = false
                )
            }
            Log.d("EditorViewModel", "Generated ${composeMap.size} dynamic filter thumbnails")
        } catch (e: Exception) {
            Log.e("EditorViewModel", "Filter thumbnail generation failed", e)
            _state.update { it.copy(filterThumbnailsLoading = false) }
        }
    }
}


fun EditorViewModel.openFxPanel() = _state.update { it.copy(fxPanelOpen = true) }

fun EditorViewModel.closeFxPanel() = _state.update { it.copy(fxPanelOpen = false) }

fun EditorViewModel.openLensesPanel() = _state.update { it.copy(lensesPanelOpen = true) }

fun EditorViewModel.closeLensesPanel() = _state.update { it.copy(lensesPanelOpen = false) }

private fun EditorState.withManualFxOverride(): EditorState = copy(
    project = project?.copy(
        manualFxOverride = ProjectFxSettings(
            effectId = activeFxId,
            intensity = fxIntensity.coerceIn(0f, 1f),
            speed = fxSpeed.coerceIn(0.1f, 4f)
        )
    )
)

private fun EditorViewModel.commitFxSelection(
    id: String?,
    downloaded: com.apexstudio.app.data.fx.DownloadedFxEffect?,
    intensity: Float?
) {
    val preset = FxPreset.byId(id)
    _state.update { state ->
        val selected = state.copy(
            activeFxId = id,
            fxSpeed = preset?.defaultSpeed ?: downloaded?.defaultSpeed ?: state.fxSpeed
        )
        (intensity?.let { selected.copy(fxIntensity = it.coerceIn(0f, 1f)) } ?: selected)
            .withManualFxOverride()
    }
    persistProject()
}

private fun EditorViewModel.selectFxAfterVerification(id: String?, intensity: Float?) {
    val request = ++activeFxSelectionRequest
    val projectId = _state.value.project?.id
    val preset = FxPreset.byId(id)
    if (id == null || preset != null ||
        com.apexstudio.app.data.effects.PackEffectsRegistry.isPackEffectId(id) ||
        com.apexstudio.app.data.aelaghari.AeLaghariPack.isAePresetId(id)
    ) {
        // 1632-library ids resolve from the bundled manifest in the
        // preview/export GL chain; no download gate on selection
        // (theme download happens on the browser card tap).
        commitFxSelection(id, downloaded = null, intensity = intensity)
        return
    }

    viewModelScope.launch {
        val downloaded = com.apexstudio.app.data.fx.DownloadedEffectRepository.findVerified(id)
            ?: return@launch
        if (request != activeFxSelectionRequest || _state.value.project?.id != projectId) return@launch
        commitFxSelection(id, downloaded, intensity)
    }
}

fun EditorViewModel.setActiveFx(id: String?) = selectFxAfterVerification(id, intensity = null)

fun EditorViewModel.setFxIntensity(v: Float) = _state.update {
    it.copy(fxIntensity = v.coerceIn(0f, 1f)).withManualFxOverride()
}

fun EditorViewModel.setFxSpeed(v: Float) = _state.update {
    it.copy(fxSpeed = v.coerceIn(0.1f, 4f)).withManualFxOverride()
}

fun EditorViewModel.selectFx(id: String?, intensity: Float = 0.85f) =
    selectFxAfterVerification(id, intensity)

fun EditorViewModel.selectFilter(id: String?, intensity: Float = 0.85f) = _state.update {
    it.copy(activeFilterId = id, filterIntensity = intensity.coerceIn(0f, 1f))
}


fun EditorViewModel.updateColorBrightness(v: Float) = _color.update { it.copy(brightness = v) }

fun EditorViewModel.updateColorContrast(v: Float) = _color.update { it.copy(contrast = v.coerceIn(0f, 3f)) }

fun EditorViewModel.updateColorSaturation(v: Float) = _color.update { it.copy(saturation = v.coerceIn(0f, 3f)) }

fun EditorViewModel.updateColorShadows(v: Float) = _color.update { it.copy(shadows = v) }

fun EditorViewModel.updateColorMidtones(v: Float) = _color.update { it.copy(midtones = v) }

fun EditorViewModel.updateColorHighlights(v: Float) = _color.update { it.copy(highlights = v) }

fun EditorViewModel.setColorChannel(c: ColorToolState.Channel) = _color.update { it.copy(activeChannel = c) }

fun EditorViewModel.selectLut(id: String) = _color.update { it.copy(selectedLut = id) }


fun EditorViewModel.applyBrightness(v: Float) { colorGradingEngine.applyBrightness(v) }

fun EditorViewModel.applyContrast(v: Float) { colorGradingEngine.applyContrast(v) }

fun EditorViewModel.applySaturation(v: Float) { colorGradingEngine.applySaturation(v) }

fun EditorViewModel.applyShadows(v: Float) { colorGradingEngine.applyShadows(v) }

fun EditorViewModel.applyMidtones(v: Float) { colorGradingEngine.applyMidtones(v) }

fun EditorViewModel.applyHighlights(v: Float) { colorGradingEngine.applyHighlights(v) }

fun EditorViewModel.applyLut(lutId: String) { colorGradingEngine.applyLut(lutId) }

fun EditorViewModel.setClipColorAdjustments(targetClipId: String, color: ClipColorAdjustments) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.writeColorAdjustments(it, color) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.clearClipColorAdjustments(targetClipId: String) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.clearColorAdjustments(it) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.setClipFilterSelection(targetClipId: String, filter: ClipFilterSelection) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.writeFilter(it, filter) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.clearClipFilterSelection(targetClipId: String) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.clearFilter(it) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.setClipEffectsSelection(targetClipId: String, effects: ClipEffectsSelection) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.writeEffects(it, effects) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.clearClipEffectsSelection(targetClipId: String) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.clearEffects(it) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.setClipAnimationSelection(targetClipId: String, animation: ClipAnimationSelection) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.writeAnimation(it, animation) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.clearClipAnimationSelection(targetClipId: String) {
    pushUndo()
    updateClip(targetClipId) { ClipCategoryIsolation.clearAnimation(it) }
    // updateClip already persists with legacy refresh
}

fun EditorViewModel.setGpuFilterConfigForClip(targetClipId: String, config: GpuFilterConfig) {
    pushUndo()
    updateClip(targetClipId) { it.copy(gpuFilterConfig = config) }
    // updateClip already persists with legacy refresh
}
