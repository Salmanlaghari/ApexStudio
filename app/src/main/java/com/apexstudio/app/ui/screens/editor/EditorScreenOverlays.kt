package com.apexstudio.app.ui.screens.editor
import androidx.compose.foundation.layout.widthIn

import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.apexstudio.app.data.captions.CaptionStyles
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.media.MediaUriResolver
import com.apexstudio.app.data.picker.MediaImportProgress
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.template.TransmissionTemplate
import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.presentation.state.AudioStudioState
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.state.clipLayerAnchor
import com.apexstudio.app.presentation.state.isKeyframeTarget
import com.apexstudio.app.presentation.state.keyframeAnchor
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.*
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.ui.screens.settings.VideoSettingsPrefs
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.components.compactTimelineHeight
import com.apexstudio.app.presentation.viewmodel.generateAutoCaptions
import com.apexstudio.app.presentation.viewmodel.clearAutoCaptions
import com.apexstudio.app.presentation.viewmodel.importSubtitleFile
import com.apexstudio.app.presentation.viewmodel.subtitleExportText
import com.apexstudio.app.presentation.viewmodel.subtitleFileError
import com.apexstudio.app.presentation.viewmodel.resetCaptionUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.apexstudio.app.domain.model.timeline.sharedKeyframeTrackFor
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.domain.model.timeline.animationTransformAt
/**
 * Modal overlay sections extracted from [EditorScreen] to keep it under the
 * JVM 64KB method limit. Pure extraction — no behavior changes.
 */

/** Trim bottom-sheet overlay. */
@Composable
fun TrimPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    exoPlayer: ExoPlayer?,
    onExport: () -> Unit
) {
    if (!state.trimPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            // WindowInsets: keep the panel clear of the status bar
            // (title) and the navigation bar (bottom buttons).
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeTrimPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            val audioToTrim = state.project?.audioTracks?.firstOrNull { it.id == state.selectedAudioTrackId }
            if (audioToTrim != null) {
                AudioTrimPanel(audioToTrim, vm, onClose = { vm.closeTrimPanel() })
                return@Box
            }
            val clipToTrim = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
            val sourcePlayhead = clipToTrim?.let {
                com.apexstudio.app.domain.model.ClipTimeMapping.sourceAtProjectTime(
                    state.project?.clips.orEmpty(), it, state.playerPositionMs
                )
            } ?: 0L
            val seekSource: (Long) -> Unit = { sourceMs ->
                val clips = vm.state.value.project?.clips.orEmpty()
                val target = clips.firstOrNull { it.id == clipToTrim?.id }
                if (target != null) {
                    vm.seekTo(com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(clips, target, sourceMs))
                    // Only the V1 player may be directly sought here. Overlay
                    // playback follows project time through its own binding.
                    if (target.trackIndex == 0 && target.type == ClipType.VIDEO) exoPlayer?.seekTo(sourceMs)
                }
            }
            TrimPanel(
                clip = clipToTrim,
                currentPlayheadMs = sourcePlayhead,
                isTransformerTrimming = state.isTransformerTrimming,
                transformerTrimProgress = state.transformerTrimProgress,
                transformerTrimMessage = state.transformerTrimMessage,
                transformerTrimError = state.transformerTrimError,
                onTrimChange = { start, end ->
                    clipToTrim?.let {
                        vm.trimClip(it.id, start, end)
                        seekSource(start)
                    }
                },
                onSetStartAtPlayhead = {
                    clipToTrim?.let {
                        vm.setTrimStartAtPlayhead(it.id)
                        seekSource(sourcePlayhead)
                    }
                },
                onSetEndAtPlayhead = {
                    clipToTrim?.let {
                        vm.setTrimEndAtPlayhead(it.id)
                        seekSource(sourcePlayhead)
                    }
                },
                onResetTrim = { clipToTrim?.let { vm.resetTrim(it.id) } },
                onPreviewTrimmed = {
                    clipToTrim?.let {
                        seekSource(it.trimStartMs)
                        if (!state.isPlaying) vm.togglePlay()
                    }
                },
                onTrimWithTransformer = { clipId, startMs, endMs, replaceInTimeline ->
                    vm.trimClipWithMedia3Transformer(clipId, startMs, endMs, replaceInTimeline) { _ ->
                        exoPlayer?.seekTo(0L)
                    }
                },
                onCancelTransformerTrim = { vm.cancelMedia3Trim() },
                onClearTransformerStatus = { vm.clearTransformerTrimStatus() },
                onExport = onExport,
                onClose = { vm.closeTrimPanel() }
            )
        }
    }
}

/** GPU video filter bottom-sheet overlay. */
@Composable
fun GpuFilterPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine
) {
    if (!state.gpuFilterPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            // WindowInsets: keep the panel clear of the status bar
            // (title) and the navigation bar (bottom buttons).
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeGpuFilterPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            // Same target resolution as the ViewModel: beauty/filter
            // edits must land on a VIDEO clip (the one preview
            // renders), never on a selected adjustment layer.
            val activeClip = state.gpuFilterTargetClipId?.let { id ->
                state.project?.clips?.firstOrNull { it.id == id }
            } ?: com.apexstudio.app.presentation.viewmodel
                .resolveGpuFilterTargetClip(
                    state.project?.clips.orEmpty(),
                    state.selectedClipId
                )

            GpuVideoFilterPanel(
                selectedClip = activeClip,
                config = state.activeGpuFilterConfig,
                manifest = filterEngine.manifest,
                selectedTab = state.gpuFilterSelectedTab,
                compareMode = state.gpuFilterCompareMode,
                splitPosition = state.gpuFilterSplitPosition,
                lutThumbnails = state.filterThumbnails,
                onTabSelected = { vm.setGpuFilterSelectedTab(it) },
                onConfigChange = { vm.setGpuFilterConfig(it) },
                onBeautyChange = { beauty ->
                    activeClip?.let { vm.updateBeauty(it.id, beauty) }
                },
                onApplyBeautyToAll = {
                    vm.applyBeautyToAllClips(state.activeGpuFilterConfig.beauty)
                },
                stabilization = activeClip?.stabilization
                    ?: com.apexstudio.app.domain.model.StabilizationSettings(),
                onStabilizationChange = { stab ->
                    activeClip?.let { vm.updateStabilization(it.id, stab) }
                },
                onToggleCompare = { vm.toggleGpuFilterCompareMode() },
                onSplitPositionChange = { vm.setGpuFilterSplitPosition(it) },
                onApplyToClip = { vm.applyGpuFilterToSelectedClip() },
                onApplyToAllClips = { vm.applyGpuFilterToAllClips() },
                onReset = { vm.resetGpuFilter() },
                onClose = { vm.closeGpuFilterPanel() },
                onApplyOneTapLook = { vm.applyGpuFilterProfilePreset(it) },
                onImportCubeLut = { name, stream -> vm.importCustomCubeLut(name, stream) != null },
                filterAnimationId = activeClip?.let { clip -> state.project?.sharedVideoClip(clip.id)?.filterAnimationId },
                onFilterAnimationSelected = { templateId -> vm.applyFilterAnimation(activeClip?.id, templateId) },
                onRefreshLutThumbnails = { vm.refreshFilterThumbnailsFromVideo(force = true) }
            )
        }
    }
}

/** Color grading / LUT bottom-sheet overlay. */
@Composable
fun ColorGradingPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine
) {
    if (!(state.filterPanelOpen || state.colorGradingLutPanelOpen)) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            // WindowInsets: keep the panel clear of the status bar
            // (title) and the navigation bar (bottom buttons).
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable {
                vm.closeFilterPanel()
                vm.closeColorGradingLutPanel()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            ColorGradingLutPanel(
                manifest = filterEngine.manifest,
                activeFilterId = state.activeFilterId,
                intensity = state.filterIntensity,
                targetTrack = state.lutTargetTrack,
                compareMode = state.lutCompareMode,
                splitPosition = state.lutCompareSplitPosition,
                favoriteIds = state.lutFavoriteIds,
                customLuts = state.customImportedLuts,
                thumbnails = state.filterThumbnails,
                galleryViewMode = state.lutGalleryViewMode,
                isLoadingThumbnails = state.filterThumbnailsLoading,
                onGalleryViewModeChange = { vm.setLutGalleryViewMode(it) },
                onRefreshThumbnails = { vm.refreshFilterThumbnailsFromVideo(force = true) },
                onSelectFilter = { vm.applyManualLutFilter(it) },
                onIntensityChange = { vm.setFilterIntensity(it) },
                onIntensityChangeFinished = { vm.commitManualLutSettings() },
                onTargetTrackChange = { vm.setLutTargetTrack(it) },
                onToggleFavorite = { vm.toggleLutFavorite(it) },
                onToggleCompare = { vm.toggleLutCompareMode() },
                onSplitPositionChange = { vm.setLutCompareSplitPosition(it) },
                onReset = { vm.resetLutGrading() },
                onClose = {
                    vm.closeFilterPanel()
                    vm.closeColorGradingLutPanel()
                }
            )
        }
    }
}

/** Adjustments bottom-sheet overlay (Prince screenshot: round icon row + ruler slider). */
@Composable
fun AdjustmentsPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    filterEngine: LutFilterEngine
) {
    if (!state.adjustmentsPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeAdjustmentsPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            // Round-2: the one colour panel replaces the old Adjust sheet.
            ColourPanel(state = state, vm = vm, filterEngine = filterEngine)
        }
    }
}

/** Animated FX bottom-sheet overlay. */
@Composable
fun FxPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
    onOpenClipWorkspace: () -> Unit = {}
) {
    if (!state.fxPanelOpen) return
    val context = LocalContext.current
    val downloadedFxProfiles by com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.collectAsStateWithLifecycle()
    val packItems by com.apexstudio.app.data.packs.download.PackManager.packsState.collectAsStateWithLifecycle()
    val effectsPackState = packItems.firstOrNull {
        it.pack.id == com.apexstudio.app.data.fx.DownloadedEffectRepository.PACK_ID
    }?.state
    LaunchedEffect(Unit) {
        runCatching {
            com.apexstudio.app.data.packs.download.PackManager.refreshSync(context)
            com.apexstudio.app.data.packs.download.DownloadedPacks
                .ensureDownloadedEffectPacksRegistered(context)
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            // WindowInsets: keep the panel clear of the status bar
            // (title) and the navigation bar (bottom buttons).
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeFxPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Capture in BoxWithConstraints scope: nested Box lambda loses it.
        val effectsPanelCap = effectsPanelMaxHeightDp(maxHeight.value).dp
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
          GroupedEffectsSheet(
            state = state,
            vm = vm,
            overlayIsVideo = overlayIsVideo,
            onOpenClipWorkspace = onOpenClipWorkspace,
            // Partial height: preview frame live above panel (Prince, 19 Dec).
            panelMaxHeight = effectsPanelCap
          ) {
            FxPanel(
                activeFxId = state.activeFxId,
                intensity = state.fxIntensity,
                onFxSelected = { vm.setActiveFx(it) },
                onIntensityChange = { vm.setFxIntensity(it) },
                onIntensityChangeFinished = { vm.flushProject() },
                speed = state.fxSpeed,
                onSpeedChange = { vm.setFxSpeed(it) },
                onSpeedChangeFinished = { vm.flushProject() },
                downloadedEffects = downloadedFxProfiles,
                effectsPackState = effectsPackState,
                onDownloadEffectsPack = {
                    val packId = com.apexstudio.app.data.fx.DownloadedEffectRepository.PACK_ID
                    if (effectsPackState == com.apexstudio.app.data.packs.download.PackManager.PackState.Downloaded &&
                        downloadedFxProfiles.isEmpty()
                    ) {
                        com.apexstudio.app.data.packs.download.PackManager.reinstall(context, packId)
                    } else com.apexstudio.app.data.packs.download.PackManager.download(context, packId)
                },
                onKeyframesClick = {
                    vm.setKeyframePanelOpen(true)
                    vm.closeFxPanel()
                },
                onClose = { vm.closeFxPanel() }
            )
          }
        }
    }
}

/** Snap Camera Kit Lenses overlay (full-screen inside the editor). */
@Composable
fun LensesPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.lensesPanelOpen) return
    // Request the Play-delivered feature from the base app; the editor stays
    // alive underneath and the feature Activity returns here on Back.
    com.apexstudio.app.camerakit.CameraKitDeliveryRoute(onBack = { vm.closeLensesPanel() })
}

/** Transmission templates bottom-sheet overlay. */
@Composable
fun TransmissionTemplatesOverlay(
    state: EditorState,
    vm: EditorViewModel,
    templates: List<TransmissionTemplate>
) {
    if (!state.transmissionPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeTransmissionTemplatesPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            TransmissionTemplatesPanel(
                templates = templates,
                activeTemplateId = state.project?.lastTransmissionTemplateId,
                onTemplateApplied = { vm.applyTransmissionTemplate(it) },
                onClose = { vm.closeTransmissionTemplatesPanel() }
            )
        }
    }
}

/** Transition picker bottom-sheet overlay. */
@Composable
fun TransitionPickerOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.transitionPickerOpen) return
    val project = state.project
    val mainClips = project?.clips?.filter {
        it.trackIndex == 0 && (it.type == com.apexstudio.app.domain.model.ClipType.VIDEO ||
            it.type == com.apexstudio.app.domain.model.ClipType.IMAGE)
    } ?: emptyList()
    val fromClip = state.transitionPickerFromClipId
        ?.let { id -> mainClips.firstOrNull { it.id == id } }
    val toClip = state.transitionPickerToClipId
        ?.let { id -> mainClips.firstOrNull { it.id == id } }
    // The selected clip owns both tabs: Start = incoming boundary,
    // Finish = outgoing boundary. Fall back to the junction the picker
    // was opened from when no clip is selected.
    val anchor = state.selectedClipId?.let { id -> mainClips.firstOrNull { it.id == id } } ?: fromClip
    val anchorIndex = anchor?.let { clip -> mainClips.indexOfFirst { it.id == clip.id } } ?: -1
    val previousClip = if (anchorIndex > 0) mainClips.getOrNull(anchorIndex - 1) else null
    val nextClip = if (anchorIndex >= 0) mainClips.getOrNull(anchorIndex + 1) else null
    val side: com.apexstudio.app.data.transition.TransitionSide =
        if (anchor != null && state.transitionPickerToClipId == anchor.id &&
            state.transitionPickerFromClipId != anchor.id
        ) com.apexstudio.app.data.transition.TransitionSide.START
        else com.apexstudio.app.data.transition.TransitionSide.FINISH
    val boundaryFrom: com.apexstudio.app.domain.model.MediaClip? =
        if (side == com.apexstudio.app.data.transition.TransitionSide.START) previousClip ?: anchor
        else anchor ?: fromClip
    val boundaryTo: com.apexstudio.app.domain.model.MediaClip? =
        if (side == com.apexstudio.app.data.transition.TransitionSide.START) anchor ?: toClip
        else nextClip ?: toClip

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeTransitionPicker() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // Partial-height bottom sheet: video preview stays visible above.
                // Sheet scrolls its body internally while keeping Apply / Apply to All pinned.
                .heightIn(
                    max = with(LocalDensity.current) {
                        (maxHeight.toPx() * 0.60f).toDp()
                    }
                )
                .clickable(enabled = false) {}
        ) {
            TransitionPickerSheet(
                clip = anchor,
                side = side,
                previousClip = previousClip,
                nextClip = nextClip,
                allTransitions = project?.transitions.orEmpty(),
                customPresets = project?.customTransitions.orEmpty(),
                onApply = { fromId, toId, options ->
                    vm.applyTransition(fromId, toId, options)
                },
                onApplyToAll = { options ->
                    vm.applyTransitionToAll(options)
                },
                onRemove = { fromId, toId ->
                    vm.removeTransition(fromId, toId)
                },
                onSaveCustomPreset = { name, baseId, durMs, intensity, direction ->
                    vm.saveCustomTransitionPreset(
                        name = name,
                        basePresetId = baseId,
                        durationMs = durMs,
                        intensity = intensity,
                        direction = direction
                    )
                },
                onDeleteCustomPreset = { id -> vm.deleteCustomTransitionPreset(id) },
                onClose = { vm.closeTransitionPicker() }
            )
        }
    }
}

/** Text tools bottom-sheet overlay. */
@Composable
fun TextPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    initialTab: TextPanelTab = TextPanelTab.EDIT,
    initialShowBanners: Boolean = false,
    onCloseWorkspace: () -> Unit = {}
) {
    if (!state.textPanelOpen) return
    val activeOverlayId = state.selectedTextOverlayId
    val selectedTextClip = state.project?.clips?.firstOrNull { owner -> owner.id == state.selectedClipId && owner.textOverlays.any { it.id == activeOverlayId } }
        ?: state.project?.clips?.firstOrNull { owner -> owner.textOverlays.any { it.id == activeOverlayId } }
        ?: state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?: state.project?.clips?.firstOrNull()
    val rangeOwnerClipId = activeOverlayId?.let { vm.textOverlayProjectOwnerClipId(it) }
    val mainVisualClip = state.project?.clips.orEmpty().firstOrNull {
        it.id == state.selectedClipId && it.trackIndex == 0 &&
            (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
    } ?: state.project?.clips.orEmpty().firstOrNull {
        it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
    }
    val textClip = rangeOwnerClipId?.let { ownerId -> state.project?.clips?.firstOrNull { it.id == ownerId } }
        ?: if (activeOverlayId != null) selectedTextClip else mainVisualClip ?: selectedTextClip
    val textOverlays = textClip?.textOverlays ?: emptyList()
    val activeRange = activeOverlayId?.let { vm.textOverlayProjectRange(it) }
    val textTimeline = com.apexstudio.app.data.export.ProjectCompositionTimeline.build(state.project?.clips.orEmpty())
    val panelOverlays = textOverlays.map { overlay ->
        if (overlay.id == activeOverlayId && activeRange != null)
            overlay.copy(startMs = activeRange.startMs, endMs = activeRange.endMs) else overlay
    }
    fun ensureStyleTargetOverlayId(): String? {
        val clip = textClip ?: return null
        activeOverlayId?.takeIf { id -> clip.textOverlays.any { it.id == id } }?.let { return it }
        vm.addTextOverlay(clip.id, "Your title")
        return vm.state.value.selectedTextOverlayId
    }
    val captionUiState by vm.captionUi.collectAsState()
    val captionTranslateUiState by vm.captionTranslateUi.collectAsState()
    val captionFillerReview by vm.captionFillerReview.collectAsState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable {
                vm.closeTextPanel()
                onCloseWorkspace()
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            TextPanel(
                overlays = panelOverlays,
                initialTab = if (state.textPanelStartsOnCaptions) TextPanelTab.CAPTIONS else initialTab,
                initialShowBanners = initialShowBanners,
                selectedId = activeOverlayId,
                timelineDurationMs = textTimeline.durationMs,
                playheadMs = state.playerPositionMs,
                clipEnds = textTimeline.entries.map { it.clip.name to it.timelineEndMs },
                onRangeChange = if (activeOverlayId != null && activeRange != null) ({ start, end ->
                    vm.updateTextOverlayProjectRange(activeOverlayId, start, end, ownerClipId = textClip?.id)
                }) else null,
                onAdd = { textClip?.let { vm.addTextOverlay(it.id); vm.closeTextPanel() } },
                onSelect = { vm.selectTextOverlay(it) },
                onTextChange = { text ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.commitTextOverlayText(textClip.id, activeOverlayId, text)
                    }
                },
                onCommitText = { overlayId, text ->
                    textClip?.let { vm.commitTextOverlayText(it.id, overlayId, text) }
                },
                onColorChange = { argb ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayColor(textClip.id, activeOverlayId, argb)
                    }
                },
                onBgChange = { argb ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayBg(textClip.id, activeOverlayId, argb)
                    }
                },
                onSizeChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlaySize(textClip.id, activeOverlayId, scale)
                    }
                },
                onFontFamilyChange = { font ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayFont(textClip.id, activeOverlayId, font)
                    }
                },
                onStyleChange = { bold, italic ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayStyle(textClip.id, activeOverlayId, bold, italic)
                    }
                },
                onShadowChange = { shadow ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayShadow(textClip.id, activeOverlayId, shadow)
                    }
                },
                onAlignChange = { align ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayAlign(textClip.id, activeOverlayId, align)
                    }
                },
                onLineHeightChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayLineHeight(textClip.id, activeOverlayId, scale)
                    }
                },
                onCurveChange = { amount ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayCurve(textClip.id, activeOverlayId, amount)
                    }
                },
                onCaseChange = { textCase ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayCase(textClip.id, activeOverlayId, textCase)
                    }
                },
                onLetterSpacingChange = { spacing ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayLetterSpacing(textClip.id, activeOverlayId, spacing)
                    }
                },
                onGradientChange = { gradient ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayGradient(textClip.id, activeOverlayId, gradient)
                    }
                },
                onWaveChange = { settings, enabled ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayWave(
                            textClip.id, activeOverlayId, settings.amplitudePx,
                            settings.frequency, settings.phase, settings.speed, enabled
                        )
                    }
                },
                // Animations tab: candidate previews on the canvas,
                // project untouched until Apply (Mega Pack pattern).
                animPreview = state.textAnimPreview
                    ?.takeIf { it.overlayId == activeOverlayId }
                    ?.candidate,
                onPreviewAnimation = { candidate ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.previewTextAnimation(textClip.id, activeOverlayId, candidate)
                    }
                },
                onApplyAnimPreview = { vm.applyTextAnimPreview() },
                onCancelAnimPreview = { vm.cancelTextAnimPreview() },
                onAnimationAssist = {
                    if (textClip != null && activeOverlayId != null) {
                        val segmentMs = activeRange?.let { it.endMs - it.startMs } ?: 0L
                        vm.previewTextAnimationAssist(textClip.id, activeOverlayId, segmentMs)
                    }
                },
                onDuplicate = { overlayId ->
                    textClip?.let { vm.duplicateTextOverlay(it.id, overlayId) }
                },
                onDelete = { overlayId ->
                    textClip?.let { vm.removeTextOverlay(it.id, overlayId) }
                },
                onApplyPreset = { preset ->
                    val targetOverlayId = ensureStyleTargetOverlayId()
                    if (textClip != null && targetOverlayId != null) {
                        vm.applyTextPreset(textClip.id, targetOverlayId, preset)
                    }
                },
                onApplyBubble = { template ->
                    val targetOverlayId = ensureStyleTargetOverlayId()
                    if (textClip != null && targetOverlayId != null) {
                        vm.applyTextBubble(textClip.id, targetOverlayId, template)
                    }
                },
                onBubbleTail = { tailId ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextBubbleTail(textClip.id, activeOverlayId, tailId)
                    }
                },
                onClearBubble = {
                    if (textClip != null && activeOverlayId != null) {
                        vm.clearTextBubble(textClip.id, activeOverlayId)
                    }
                },
                onApplySavedPreset = { preset ->
                    val targetOverlayId = ensureStyleTargetOverlayId()
                    if (textClip != null && targetOverlayId != null) {
                        vm.applySavedTextPreset(textClip.id, targetOverlayId, preset)
                    }
                },
                onApplyStyleGallery = { style ->
                    val targetOverlayId = ensureStyleTargetOverlayId()
                    if (textClip != null && targetOverlayId != null) {
                        vm.applyTextStyleGallery(textClip.id, targetOverlayId, style)
                    }
                },
                onStrokeChange = { argb ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayStroke(textClip.id, activeOverlayId, argb)
                    }
                },
                onStrokeWidthChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayStrokeWidth(textClip.id, activeOverlayId, scale)
                    }
                },
                onShadowAngleChange = { angle ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayShadowAngle(textClip.id, activeOverlayId, angle)
                    }
                },
                onShadowDistanceChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayShadowDistance(textClip.id, activeOverlayId, scale)
                    }
                },
                onShadowBlurChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayShadowBlur(textClip.id, activeOverlayId, scale)
                    }
                },
                onShadowOpacityChange = { opacity ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayShadowOpacity(textClip.id, activeOverlayId, opacity)
                    }
                },
                onGlowChange = { argb ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayGlow(textClip.id, activeOverlayId, argb)
                    }
                },
                onGlowBlurChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayGlowBlur(textClip.id, activeOverlayId, scale)
                    }
                },
                onBgPaddingChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayBgPadding(textClip.id, activeOverlayId, scale)
                    }
                },
                onBgRadiusChange = { scale ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayBgCornerRadius(textClip.id, activeOverlayId, scale)
                    }
                },
                onBgOpacityChange = { opacity ->
                    if (textClip != null && activeOverlayId != null) {
                        vm.setTextOverlayBgOpacity(textClip.id, activeOverlayId, opacity)
                    }
                },
                onApplyDesignMotion = { preset ->
                    val targetOverlayId = ensureStyleTargetOverlayId()
                    if (textClip != null && targetOverlayId != null) {
                        vm.applyTextDesignMotion(textClip.id, targetOverlayId, preset)
                    }
                },
                onClose = {
                    vm.closeTextPanel()
                    onCloseWorkspace()
                },
                // One-tap Text Reveal template: needs a clip to attach
                // the text to; applies at the playhead, then closes
                // the panel so the result is visible immediately.
                canApplyTemplate = textClip != null,
                onApplyTextReveal = {
                    vm.applyTextRevealTemplate()
                    vm.closeTextPanel()
                },
                // Animated Banners: adds the banner as an editable
                // text-lane item at the playhead (panel closes itself
                // on success so the result is visible).
                onApplyBanner = { template -> vm.applyBannerTemplate(template) },
                canAddTextPackItem = state.project?.clips?.any {
                    it.type == ClipType.VIDEO && it.trackIndex == 0
                } == true,
                onAddTextPackItem = { assetPath, category, name ->
                    val hasMainVideo = state.project?.clips?.any {
                        it.type == ClipType.VIDEO && it.trackIndex == 0
                    } == true
                    if (hasMainVideo) {
                        vm.addStickerAsset(assetPath = assetPath, name = name, category = category)
                        vm.closeTextPanel()
                    }
                },
                onOpenTextMask = { vm.openTextMaskPanel() },
                onToggleTextKeyframe = {
                    if (textClip != null && activeOverlayId != null) {
                        vm.toggleTextKeyframeAtPlayhead(textClip.id, activeOverlayId)
                    }
                },
                captionUiState = captionUiState,
                onAutoCaptions = {
                    textClip?.let {
                        vm.generateAutoCaptions(it.id)
                    }
                },
                onClearCaptions = { textClip?.let { vm.clearAutoCaptions(it.id) } },
                onImportSubtitles = { fileText -> textClip?.let { vm.importSubtitleFile(it.id, fileText) } },
                onExportSubtitles = { format -> textClip?.let { vm.subtitleExportText(it.id, format) } },
                onSubtitleError = { message -> vm.subtitleFileError(message) },
                onCaptionLanguageChange = { vm.setCaptionLanguage(it) },
                onCaptionTimingChange = { vm.setCaptionTimingMode(it) },
                captionStyleId = textOverlays.firstOrNull { it.presetId == "caption_auto" }?.captionStyleId
                    ?: CaptionStyles.CLASSIC_ID,
                onCaptionStyleChange = { styleId -> textClip?.let { vm.setCaptionStyle(it.id, styleId) } },
                onCaptionStyleApply = { styleId, applyAll ->
                    textClip?.let {
                        vm.setCaptionStyle(
                            clipId = it.id,
                            styleId = styleId,
                            applyToAll = applyAll,
                            targetOverlayId = if (applyAll) null else state.selectedTextOverlayId,
                        )
                    }
                },
                onCancelCaptions = { vm.cancelAutoCaptions() },
                hasAutoCaptions = textOverlays.any { it.presetId == "caption_auto" },
                fillerReviewState = captionFillerReview,
                onReviewFillers = { vm.openCaptionFillerReview(it) },
                onFillerSelected = { id, selected -> vm.setCaptionFillerSelected(id, selected) },
                onApplyFillerRemoval = { vm.applyCaptionFillerRemoval() },
                onCloseFillerReview = { vm.closeCaptionFillerReview() },
                captionTranslateUiState = captionTranslateUiState,
                onCaptionTranslateSourceChange = { vm.setCaptionTranslateSource(it) },
                onCaptionTranslateTargetChange = { vm.setCaptionTranslateTarget(it) },
                onTranslateCaptions = {
                    textClip?.let { vm.requestCaptionTranslation(it.id) }
                },
                onConfirmCaptionDownload = { vm.confirmCaptionTranslationDownload() },
                onCancelCaptionTranslation = { vm.cancelCaptionTranslation() },
                onClearTranslatedCaptions = {
                    textClip?.let { vm.clearTranslatedCaptions(it.id) }
                },
                translatedCaptionLanguage = textOverlays
                    .firstOrNull { it.presetId == "caption_translated" }?.captionLanguage,
                onToggleRomanUrdu = { enabled ->
                    textClip?.let { vm.toggleCaptionRomanUrdu(it.id, enabled) }
                },
                onUrduFontSizeChange = { scale ->
                    textClip?.let { vm.setCaptionUrduFontSize(it.id, scale) }
                },
                onUrduTextColorChange = { colorArgb ->
                    textClip?.let { vm.setCaptionUrduTextColor(it.id, colorArgb) }
                },
                onUrduHighlightColorChange = { highlightColorArgb ->
                    textClip?.let { vm.setCaptionUrduHighlightColor(it.id, highlightColorArgb) }
                },
                onUrduPositionChange = { y ->
                    textClip?.let { vm.setCaptionUrduPosition(it.id, y) }
                },
                onOpenManualLyrics = { vm.openManualLyricsDialog() },
                onCloseManualLyrics = { vm.closeManualLyricsDialog() },
                onApplyManualLyrics = { rawLyrics ->
                    textClip?.let { vm.applyManualLyrics(it.id, rawLyrics) }
                }
            )
        }
    }
}

/** Audio mixer bottom-sheet overlay. */
@Composable
fun AudioMixerPanelOverlay(
    state: EditorState,
    audioState: AudioStudioState,
    vm: EditorViewModel,
    onImportLocalAudio: () -> Unit,
    onOpenRoyaltyFreeSheet: () -> Unit,
    audioSessionId: Int = 0
) {
    if (!state.audioMixerOpen) return
    val selectedOriginalVideo = state.project?.clips?.firstOrNull { clip ->
        clip.id == state.selectedClipId && clip.trackIndex == 0 &&
            clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO
    }
    val originalAudioAlreadyExtracted = selectedOriginalVideo?.let { clip ->
        state.project?.audioTracks.orEmpty().any { it.sourceVideoClipId == clip.id }
    } == true
    val extractAudioUnavailableMessage = when {
        selectedOriginalVideo == null -> "Select a main-track V1 video clip first."
        originalAudioAlreadyExtracted -> "This clip already has an editable A0 audio track."
        else -> null
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeAudioMixer() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            AudioMixerPanel(
                state = audioState,
                muteOriginalVideo = audioState.isMuted,
                onMuteOriginal = { vm.setMuteOriginalVideo(it) },
                onAddTrack = { name, uri, kind -> vm.addAudioTrack(name, uri, kind) },
                onImportLocalAudio = onImportLocalAudio,
                onOpenRoyaltyFreeMusic = onOpenRoyaltyFreeSheet,
                canExtractOriginalVideoAudio = selectedOriginalVideo != null && !originalAudioAlreadyExtracted,
                originalVideoAudioUnavailableMessage = extractAudioUnavailableMessage,
                onExtractOriginalVideoAudio = {
                    selectedOriginalVideo?.let { vm.extractOriginalVideoAudio(it.id) }
                },
                onRemoveTrack = { vm.removeAudioTrack(it) },
                // Volume fader: routes to the volume-keyframe upsert
                // when the track has volume keyframes, else to the
                // scalar volume (behaviour unchanged). Writes use
                // the LIVE playhead — the ~10Hz state mirror can lag
                // by up to 100ms and would misplace the pin.
                onVolume = { trackId, vol ->
                    vm.setAudioTrackVolumeAuto(trackId, vol, vm.livePlayheadMs())
                },
                onMute = { trackId -> vm.toggleAudioTrackMute(trackId) },
                onSolo = { trackId -> vm.toggleAudioTrackSolo(trackId) },
                onTrim = { trackId, start, end ->
                    audioState.tracks.firstOrNull { it.id == trackId }?.let { track ->
                        vm.trimAudioTrackPlacement(
                            trackId,
                            start,
                            end,
                            AudioTrackPlacement.timelineStartAfterHeadTrim(track, start)
                        )
                    }
                },
                onSplit = { trackId -> vm.splitAudioTrack(trackId, vm.playerPositionFlow.value) },
                onFadeIn = { trackId, ms -> vm.setAudioTrackFadeIn(trackId, ms) },
                onFadeOut = { trackId, ms -> vm.setAudioTrackFadeOut(trackId, ms) },
                onClose = { vm.closeAudioMixer() },
                audioSessionId = audioSessionId,
                playheadMs = state.playerPositionMs,
                onAddVolumeKeyframe = { trackId ->
                    vm.addAudioVolumeKeyframe(trackId, vm.livePlayheadMs())
                },
                onRemoveVolumeKeyframe = { trackId, kfId ->
                    vm.removeAudioVolumeKeyframe(trackId, kfId)
                },
                onSeekTo = { targetMs -> vm.seekTo(targetMs) },
                onNormalizeTrack = { trackId -> vm.normalizeTrackLoudness(trackId) },
                onAutoDuckMusic = { musicTrackId, voiceTrackId ->
                    vm.autoDuckMusicUnderVoice(musicTrackId, voiceTrackId)
                },
                onFitMusicToProject = { trackId -> vm.fitMusicToProjectLength(trackId) },
                onRemoveSilence = { trackId -> vm.removeSilenceFromAudioTrack(trackId) }
            )
        }
    }
}

/** Royalty-free music sheets (both the audio-mixer entry sheet and the dialog). */
@Composable
fun RoyaltyMusicSheetOverlay(
    showRoyaltyFreeSheet: Boolean,
    onCloseRoyaltyFreeSheet: () -> Unit,
    state: EditorState,
    vm: EditorViewModel,
    onImportLocalAudio: () -> Unit
) {
    if (showRoyaltyFreeSheet) {
        // Bottom-aligned overlay: the sheet was composed bare (top-aligned
        // in the parent Box), so its title drew under the status bar.
        // No scrim/clickable here — the sheet has its own close control
        // and touches outside it keep passing through to the editor.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                RoyaltyFreeMusicSheet(
                    onClose = onCloseRoyaltyFreeSheet,
                    onSelectSong = { title, filePath, durationMs ->
                        vm.addAudioTrack(
                            name = title,
                            uri = filePath,
                            kind = AudioTrack.Kind.MUSIC,
                            sourceDurationMs = durationMs
                        )
                        onCloseRoyaltyFreeSheet()
                    }
                )
            }
        }
    }

    if (state.royaltyMusicDialogOpen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                RoyaltyFreeMusicSheet(
                    onClose = { vm.closeRoyaltyMusicDialog() },
                    onSelectSong = { title, filePath, durationMs ->
                        vm.addRoyaltyTrack(title, filePath, durationMs)
                        vm.closeRoyaltyMusicDialog()
                    },
                    // Device import: reuse the existing MediaStore audio picker; the
                    // picked file lands on the audio track via audioPickerLauncher.
                    onImportAudio = {
                        vm.closeRoyaltyMusicDialog()
                        onImportLocalAudio()
                    }
                )
            }
        }
    }
}

/** Speed ramp bottom-sheet overlay. */
@Composable
fun SpeedPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.speedPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeSpeedPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            val currentClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId } ?: state.project?.clips?.firstOrNull()
            SpeedRampPanel(
                selectedClipId = state.selectedClipId,
                currentSpeed = state.playbackSpeed,
                activeClipSpeed = currentClip?.speedMultiplier ?: state.playbackSpeed,
                opticalFlowEnabled = state.opticalFlowMotionBlur,
                opticalFlowIntensity = state.opticalFlowBlurIntensity,
                onSelectPreset = { preset ->
                    vm.setPlaybackSpeed(preset.multiplier)
                    state.selectedClipId?.let { cid -> vm.setClipSpeed(cid, preset.multiplier) }
                },
                onCustomSpeed = { speed ->
                    vm.setPlaybackSpeed(speed)
                    state.selectedClipId?.let { cid -> vm.setClipSpeed(cid, speed) }
                },
                onToggleOpticalFlow = { enabled ->
                    vm.setOpticalFlowMotionBlur(enabled)
                },
                onChangeOpticalFlowIntensity = { intensity ->
                    vm.setOpticalFlowMotionBlur(state.opticalFlowMotionBlur, intensity)
                },
                // Variable speed curve (PR-E): commits on gesture end.
                speedPoints = currentClip?.speedPoints ?: emptyList(),
                clipIsVideo = (currentClip?.type
                    ?: com.apexstudio.app.domain.model.ClipType.VIDEO) ==
                    com.apexstudio.app.domain.model.ClipType.VIDEO,
                clipSourceDurationMs = (currentClip?.trimEndMs ?: 0L) -
                    (currentClip?.trimStartMs ?: 0L),
                onCurveChanged = { pts ->
                    state.selectedClipId?.let { cid -> vm.setClipSpeedPoints(cid, pts) }
                },
                onClearCurve = {
                    state.selectedClipId?.let { cid -> vm.setClipSpeedPoints(cid, emptyList()) }
                },
                onClose = { vm.closeSpeedPanel() }
            )
        }
    }
}

/** Sticker picker bottom-sheet overlay. */
@Composable
fun StickerPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.stickerPanelOpen) return
    val targetVideoClip = state.project?.let { project ->
        project.clips.firstOrNull {
            it.id == state.selectedClipId && it.type == ClipType.VIDEO && it.trackIndex == 0
        } ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 }
    }
    val selectedSticker = state.project?.let { project ->
        (project.stickers + project.clips.flatMap { it.stickers })
            .firstOrNull { it.id == state.selectedStickerId }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeStickerPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            StickerPanel(
                onAddSticker = { assetPath, cat, name -> vm.addStickerAsset(assetPath = assetPath, category = cat, name = name) },
                onClose = { vm.closeStickerPanel() },
                selectedSticker = selectedSticker,
                totalTimelineMs = targetVideoClip?.let {
                    com.apexstudio.app.domain.model.ClipTimeMapping.mainClipDurationMs(it)
                } ?: state.durationMs,
                canAddStickers = targetVideoClip != null,
                onUpdateSticker = { updated -> vm.updateStickerProperties(updated.id) { updated } },
                onDuplicate = { id -> vm.duplicateSticker(id) },
                onDelete = { id -> vm.removeSticker(id) },
                onTrackSticker = { id ->
                    vm.closeStickerPanel()
                    vm.beginMotionTrackingPick(id)
                }
            )
        }
    }
}

/** Voice recorder bottom-sheet overlay. */
@Composable
fun VoiceRecorderOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.voiceRecorderOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeVoiceRecorder() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            VoiceRecorderPanel(
                onAddRecording = { uri, dur, name -> vm.addVoiceOverTrack(uri, dur, name) },
                onClose = { vm.closeVoiceRecorder() }
            )
        }
    }
}

/** TTS voiceover bottom-sheet overlay. */
@Composable
fun TtsVoiceoverOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.ttsPanelOpen) return
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeTtsPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            TtsVoiceoverPanel(
                voices = state.ttsVoices,
                selectedVoiceId = state.ttsSelectedVoiceId,
                availability = state.ttsAvailability,
                generating = state.ttsGenerating,
                errorMessage = state.ttsErrorMessage,
                initFailed = state.ttsInitFailed,
                onVoiceSelected = { vm.selectTtsVoice(it) },
                onGenerate = { vm.generateTtsVoiceover(it) },
                onInstallVoiceData = {
                    val intents = listOf(
                        android.content.Intent("android.settings.TTS_SETTINGS"),
                        android.content.Intent("android.intent.action.INSTALL_TTS_DATA"),
                        android.content.Intent(android.provider.Settings.ACTION_SETTINGS)
                    )
                    for (intent in intents) {
                        try {
                            context.startActivity(intent)
                            break
                        } catch (e: Exception) {
                            // Try the next settings entry point.
                        }
                    }
                },
                onClose = { vm.closeTtsPanel() }
            )
        }
    }
}

/** Camera capture bottom-sheet overlay. */
@Composable
fun CameraCaptureOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.cameraCaptureOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeCameraCapture() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            CameraCapturePanel(
                onCapturePicked = { meta -> vm.onMediaPicked(meta) },
                selectedArFilterId = state.activeArFilterId,
                onSelectArFilter = { vm.selectArFilter(it) },
                onClose = { vm.closeCameraCapture() }
            )
        }
    }
}

/** AR face filter bottom-sheet overlay. */
@Composable
fun ArFilterPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.arFilterPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeArFilterPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            ArFilterPanel(
                activeFilterId = state.activeArFilterId,
                intensity = state.arFilterIntensity,
                customText = state.arFilterCustomText,
                onFilterSelected = { vm.selectArFilter(it) },
                onIntensityChange = { vm.setArFilterIntensity(it) },
                onCustomTextChange = { vm.setArFilterCustomText(it) },
                onClose = { vm.closeArFilterPanel() }
            )
        }
    }
}

/** Cover frame bottom-sheet overlay. */
@Composable
fun CoverPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    mediaPicker: MediaPickerHelper,
    onOpenImagePicker: (() -> Unit)? = null
) {
    if (!state.coverPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeCoverPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            CoverPanel(
                currentPlayheadMs = state.playerPositionMs,
                coverFrameMs = state.project?.coverFrameMs,
                customCoverUri = state.project?.coverCustomUri,
                onSelectFrameAtPlayhead = { vm.setCoverFrame(it) },
                onSelectCustomCover = {
                    if (onOpenImagePicker != null) {
                        onOpenImagePicker()
                    } else {
                        mediaPicker.pickSingleMedia.launch("image/*")
                    }
                    vm.closeCoverPanel()
                },
                onClose = { vm.closeCoverPanel() }
            )
        }
    }
}

/** Chroma key bottom-sheet overlay. */
@Composable
fun ChromaKeyPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.chromaKeyPanelOpen) return
    val context = LocalContext.current.applicationContext
    val backgroundUi by vm.backgroundUi.collectAsState()
    val packs by com.apexstudio.app.data.packs.download.PackManager.packsState.collectAsState()
    val packLoading by com.apexstudio.app.data.packs.download.PackManager.isLoading.collectAsState()
    val packError by com.apexstudio.app.data.packs.download.PackManager.manifestError.collectAsState()
    val packItem = packs.firstOrNull {
        it.pack.id == com.apexstudio.app.data.background.WallpaperCatalogRepository.PACK_ID
    }
    var installedWallpapers by remember {
        mutableStateOf(emptyList<com.apexstudio.app.data.background.InstalledWallpaper>())
    }
    var wallpaperLoadGeneration by remember { mutableStateOf(0) }
    val catalogItemCount = remember(context) {
        runCatching { com.apexstudio.app.data.background.WallpaperCatalogRepository.bundledCatalog(context).wallpapers.size }
            .getOrDefault(0)
    }
    LaunchedEffect(Unit) {
        com.apexstudio.app.data.packs.download.PackManager.refreshSync(context)
    }
    val wallpaperPackAvailable =
        packItem?.state is com.apexstudio.app.data.packs.download.PackManager.PackState.Downloaded ||
            packItem?.state is com.apexstudio.app.data.packs.download.PackManager.PackState.UpdateAvailable
    LaunchedEffect(wallpaperPackAvailable) {
        val requestGeneration = ++wallpaperLoadGeneration
        val loaded = if (wallpaperPackAvailable) {
            withContext(Dispatchers.IO) {
                com.apexstudio.app.data.background.WallpaperCatalogRepository.installedWallpapers(context)
            }
        } else emptyList()
        if (requestGeneration == wallpaperLoadGeneration) installedWallpapers = loaded
    }
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    val selectedSettings = selectedClip?.chromaKeySettings
        ?: selectedClip?.backgroundReplace?.chromaKeySettings
        ?: state.chromaKeySettings
    val isApplied = selectedClip?.backgroundReplace?.chromaKeySettings?.enabled == true
    val targetAvailable = selectedClip?.type == ClipType.VIDEO
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeChromaKeyPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            WallpaperChromaPanel(
                settings = selectedSettings,
                onUpdate = { vm.updateChromaKeySettings(it) },
                wallpapers = installedWallpapers,
                packState = packItem?.state,
                packLoading = packLoading,
                packError = packError,
                packSizeBytes = packItem?.pack?.sizeBytes ?: 0L,
                catalogItemCount = catalogItemCount,
                ui = backgroundUi,
                isApplied = isApplied,
                onDownloadPack = {
                    com.apexstudio.app.data.packs.download.PackManager.download(
                        context,
                        com.apexstudio.app.data.background.WallpaperCatalogRepository.PACK_ID
                    )
                },
                onRefreshPack = {
                    com.apexstudio.app.data.packs.download.PackManager.refresh(context)
                },
                onRepairPack = {
                    com.apexstudio.app.data.packs.download.PackManager.reinstall(
                        context,
                        com.apexstudio.app.data.background.WallpaperCatalogRepository.PACK_ID
                    )
                },
                onApply = { settings -> selectedClip?.let { vm.applyChromaKeyBackground(it.id, settings) } },
                onRestoreOriginal = { selectedClip?.let { vm.restoreOriginalBackground(it.id) } },
                onClose = { vm.closeChromaKeyPanel() },
                targetAvailable = targetAvailable
            )
        }
    }
}

/** Mask tool bottom-sheet overlay. */
@Composable
fun MaskPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.maskPanelOpen) return
    // Bug 4: the mask may edit ONLY the selected video/image layer. The
    // old `?: clips.firstOrNull()` fallback silently retargeted it to the
    // project's first clip, and openMaskPanelTopLevel() already guarantees
    // a target whenever the sheet is called for without a selection.
    val selectedClip = state.clipLayerAnchor() ?: return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent)
            .clickable { vm.closeMaskPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            MaskPanel(
                mask = selectedClip?.mask,
                keyframeTimeMs = com.apexstudio.app.domain.model.ClipTimeMapping.outputAtProjectTime(
                    state.project?.clips.orEmpty(), selectedClip, state.playerPositionMs
                ).coerceAtLeast(0L),
                onUpdate = { mask ->
                    val clipId = selectedClip?.id ?: return@MaskPanel
                    if (mask == null) vm.clearClipMask(clipId) else vm.setClipMask(clipId, mask)
                },
                onClose = { vm.closeMaskPanel() }
            )
        }
    }
}

/**
 * Pin & Sway bottom-sheet overlay. Edits only the selected main-track
 * video clip (openPinSwayPanelTopLevel guarantees that selection when
 * one exists); with no such clip the panel explains what to add first
 * instead of silently retargeting another layer.
 */
@Composable
fun PinSwayPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.pinSwayPanelOpen) return
    val clip = state.project?.clips
        ?.firstOrNull { it.id == state.selectedClipId }
        ?.takeIf { it.isPinSwayTarget() }
    // One-tap live preview: make sure the playhead is inside the clip,
    // then play so the sway is visible right away.
    fun playPreview() {
        if (clip != null) {
            val clips = state.project?.clips.orEmpty()
            val startMs = com.apexstudio.app.domain.model.SpeedCurveMath
                .timelineStartMsForClip(clips, clip)
            val endMs = startMs +
                com.apexstudio.app.domain.model.ClipTimeMapping.mainClipDurationMs(clip)
            if (vm.livePlayheadMs() !in startMs until endMs.coerceAtLeast(startMs + 1L)) {
                vm.seekTo(startMs)
            }
        }
        vm.setPlaying(true)
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent)
            .clickable { vm.closePinSwayPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            PinSwayPanel(
                settings = clip?.pinSway,
                selectedPinId = state.pinSwaySelectedPinId,
                moveOverTime = state.pinSwayMoveOverTime,
                isPlaying = state.isPlaying,
                onSelectPin = { vm.selectSwayPin(it) },
                onStyle = { style ->
                    clip?.id?.let { vm.setSwayPinStyle(it, state.pinSwaySelectedPinId, style) }
                    if (!state.isPlaying) playPreview()
                },
                onAmount = { amount, persist ->
                    clip?.id?.let { vm.setPinSwayAmount(it, amount, persist) }
                },
                onSpeed = { speed, persist ->
                    clip?.id?.let { vm.setPinSwaySpeed(it, speed, persist) }
                },
                onMoveOverTime = { vm.setPinSwayMoveOverTime(it) },
                onRemovePin = {
                    val pinId = state.pinSwaySelectedPinId
                    if (clip != null && pinId != null) vm.removeSwayPin(clip.id, pinId)
                },
                onClearPins = { clip?.id?.let { vm.clearSwayPins(it) } },
                onClearSpots = {
                    val pinId = state.pinSwaySelectedPinId
                    if (clip != null && pinId != null) vm.clearSwayPinSpots(clip.id, pinId)
                },
                onPreviewToggle = {
                    if (state.isPlaying) vm.setPlaying(false) else playPreview()
                },
                onClose = { vm.closePinSwayPanel() }
            )
        }
    }
}

/** One-click Camera Tracking & Face Effect bottom-sheet overlay. */
@Composable
fun CameraTrackingPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.cameraTrackingPanelOpen) return
    val clip = state.project?.clips
        ?.firstOrNull { it.id == state.selectedClipId }
        ?.takeIf { it.isCameraTrackingTarget() }
    val settings = clip?.cameraTracking ?: com.apexstudio.app.domain.model.CameraTrackingSettings()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent)
            .clickable { vm.closeCameraTrackingPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            CameraTrackingPanel(
                clipId = clip?.id,
                settings = settings,
                analyzing = state.cameraTrackingAnalyzing,
                progress = state.cameraTrackingProgress,
                message = state.cameraTrackingMessage,
                candidates = state.cameraTrackingCandidates,
                selectedCandidateId = state.cameraTrackingSelectedCandidateId,
                manualAdjustMode = state.cameraTrackingManualAdjustMode,
                onTrackOneClick = { vm.startOneClickCameraTracking() },
                onCancelTracking = { vm.cancelCameraTrackingAnalysis() },
                onRescanSubjects = { vm.detectCameraTrackingSubjectsAtPlayhead() },
                onSelectCandidate = { vm.selectCameraTrackingSubject(it) },
                onEnabledChange = { enabled -> clip?.id?.let { vm.setCameraTrackingEnabled(it, enabled) } },
                onSmoothingChange = { v, persist -> clip?.id?.let { vm.setCameraTrackingSmoothing(it, v, persist) } },
                onZoomChange = { v, persist -> clip?.id?.let { vm.setCameraTrackingZoom(it, v, persist) } },
                onEffectStyleChange = { style -> clip?.id?.let { vm.setCameraTrackingEffectStyle(it, style) } },
                onEffectIntensityChange = { v, persist -> clip?.id?.let { vm.setCameraTrackingEffectIntensity(it, v, persist) } },
                onToggleManualAdjust = { vm.toggleCameraTrackingManualAdjust() },
                onReset = { clip?.id?.let { vm.resetCameraTracking(it) } },
                onClose = { vm.closeCameraTrackingPanel() },
            )
        }
    }
}

/** Slice Reveal bottom-sheet overlay for the selected main video clip. */
@Composable
fun SliceRevealPanelOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.sliceRevealPanelOpen) return
    val clip = state.project?.clips
        ?.firstOrNull { it.id == state.selectedClipId }
        ?.takeIf { it.isSliceRevealTarget() }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeSliceRevealPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            if (clip == null) {
                SliceRevealPanel(
                    settings = com.apexstudio.app.domain.model.SliceRevealSettings(),
                    onChange = {},
                    onClose = { vm.closeSliceRevealPanel() }
                )
            } else {
                SliceRevealPanel(
                    settings = clip.sliceReveal,
                    onChange = { settings ->
                        vm.setSliceReveal(clip.id, settings)
                        if (settings.enabled && !state.isPlaying) {
                            val clips = state.project?.clips.orEmpty()
                            vm.seekTo(
                                com.apexstudio.app.domain.model.SpeedCurveMath
                                    .timelineStartMsForClip(clips, clip)
                            )
                            vm.setPlaying(true)
                        }
                    },
                    onClose = { vm.closeSliceRevealPanel() }
                )
            }
        }
    }
}

/**
 * Mask tool bottom-sheet overlay for the selected TEXT overlay —
 * the same MaskPanel as the clip mask (shape / feather / opacity /
 * invert), bound to the text's mask via [updateTextMask]. Mask
 * keyframes are edited on the timeline's gold mask strip; removing
 * the mask here also drops its keyframes.
 */
@Composable
fun TextMaskPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.textMaskPanelOpen) return
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
        ?: state.project?.clips?.firstOrNull()
    val overlayId = state.selectedTextOverlayId
    val overlay = selectedClip?.textOverlays?.firstOrNull { it.id == overlayId }
    if (selectedClip == null || overlay == null) {
        LaunchedEffect(Unit) { vm.closeTextMaskPanel() }
        return
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(Color.Transparent)
            .clickable { vm.closeTextMaskPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            MaskPanel(
                mask = overlay.mask,
                onUpdate = { mask -> vm.updateTextMask(selectedClip.id, overlay.id, mask) },
                onClose = { vm.closeTextMaskPanel() }
            )
        }
    }
}

/** Overlay (PiP) properties panel overlay. */
@Composable
fun OverlayPropertiesPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.overlayPropsOpen) return
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    // Only overlays have a properties panel; if the selection moved to
    // a non-overlay while the panel was open, close it.
    if (selectedClip == null || selectedClip.type != ClipType.OVERLAY) {
        LaunchedEffect(Unit) { vm.closeOverlayPropsPanel() }
        return
    }
    // Probe result for this clip is owned by the preview section; the
    // panel re-probes cheaply (cached) to decide whether to show volume.
    val context = LocalContext.current
    var isVideo by remember(selectedClip.id, selectedClip.uri, selectedClip.name) {
        mutableStateOf<Boolean?>(null)
    }
    LaunchedEffect(selectedClip.id, selectedClip.uri, selectedClip.name) {
        isVideo = com.apexstudio.app.data.media.OverlayMediaProbe.isVideo(
            context, selectedClip.uri, selectedClip.name
        )
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeOverlayPropsPanel() },
        contentAlignment = Alignment.BottomEnd
    ) {
        Box(
            modifier = Modifier
                .padding(end = 10.dp, bottom = 150.dp)
                .widthIn(max = 224.dp)
                .clickable(enabled = false) {}
        ) {
            OverlayPropertiesPanel(
                clip = selectedClip,
                isVideo = isVideo == true,
                playheadMs = state.playerPositionMs,
                onOpacity = { vm.setOverlayClipOpacity(selectedClip.id, it) },
                // Bug 3: explicit layout mirroring the canvas gestures,
                // plus the overlay's own source trim.
                onLayout = { x, y, scale, rotation ->
                    vm.setOverlayLayout(selectedClip.id, x, y, scale, rotation)
                },
                onTrim = { s, e ->
                    vm.trimOverlayClip(selectedClip.id, s, e)
                },
                onBlend = { vm.setOverlayBlend(selectedClip.id, it) },
                onHdrGradeOverlay = { vm.applyHdrSmoothGradeOverlay(selectedClip.id) },
                onBeforeAfterScan = { vm.applyBeforeAfterScanOverlay(selectedClip.id) },
                onBlendStrength = { vm.setOverlayBlendStrength(selectedClip.id, it) },
                onMaskShape = { shape ->
                    // Undo: one entry per panel session (armed flag).
                    vm.armOverlayUndo()
                    val mask = shape.toVideoMask()
                    if (mask == null) vm.clearClipMask(selectedClip.id)
                    else vm.setClipMask(selectedClip.id, mask)
                },
                onBorder = { width, color ->
                    vm.setOverlayBorder(selectedClip.id, width, color)
                },
                onShadow = { vm.setOverlayShadow(selectedClip.id, it) },
                onFlip = { h, v -> vm.setOverlayFlip(selectedClip.id, h, v) },
                onPhotoEdit = {
                    vm.openPhotoEditPanel(com.apexstudio.app.presentation.state.PhotoEditTab.CROP)
                },
                onManualCutout = { uri, settings ->
                    vm.applyManualCutout(selectedClip.id, uri, settings)
                },
                onReplacePhoto = { uri -> vm.replaceOverlayPhoto(selectedClip.id, uri) },
                onRotate = { deg -> vm.setOverlayRotation(selectedClip.id, deg) },
                onVolume = { vm.setOverlayVolume(selectedClip.id, it) },
                onTrack = { layer -> vm.moveClipToVideoLayer(selectedClip.id, layer) },
                onAddKeyframe = {
                    vm.captureOverlayKeyframe(selectedClip.id, state.playerPositionMs)
                },
                onSeekKeyframe = { vm.seekTo(it) },
                onRemoveKeyframe = { kfId ->
                    vm.removeOverlayKeyframe(selectedClip.id, kfId)
                },
                onSpeed = { vm.setClipSpeed(selectedClip.id, it) },
                onClose = { vm.closeOverlayPropsPanel() }
            )
        }
    }
}

/** Free transform panel overlay — X/Y position, zoom %, rotation degrees,
 * centre snap, and reset for the selected clip's unified free transform. */
@Composable
fun FreeTransformPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.freeTransformOpen) return
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId } ?: return
    val isOverlay = selectedClip.isOverlayLayerClip
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ApexPalette.BgSurface.copy(alpha = 0.9f))
            .clickable { vm.closeFreeTransformPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            FreeTransformPanel(
                clip = selectedClip,
                vm = vm,
                isOverlay = isOverlay,
                modifier = Modifier.padding(16.dp)
            )
        }
    }
}

/** Help dialog overlay. */
@Composable
fun HelpDialogOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.helpDialogOpen) return
    HelpDialog(onDismiss = { vm.closeHelpDialog() })
}

/** Timeline marker list panel overlay. */
@Composable
fun MarkerListPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onSeekToMarker: (Long) -> Unit
) {
    if (!state.markerListVisible) return
    val project = state.project ?: return
    MarkerListPanel(
        markers = project.markers,
        durationMs = state.durationMs,
        selectedMarkerId = state.selectedMarkerId,
        snapToMarkersEnabled = state.snapToMarkersEnabled,
        onToggleSnapToMarkers = { vm.toggleSnapToMarkers() },
        onMarkerClick = { id ->
            vm.seekToMarker(id)
            project.markers.firstOrNull { it.id == id }?.let { marker ->
                onSeekToMarker(marker.timeMs)
            }
            vm.setMarkerListVisible(false)
        },
        onEditMarker = { id -> vm.openMarkerDialog(id, isNew = false) },
        onDeleteMarker = { id -> vm.deleteMarker(id) },
        onClose = { vm.setMarkerListVisible(false) }
    )
}

/** Timeline marker add/edit dialog overlay. */
@Composable
fun MarkerDialogOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    val dialogId = state.markerDialogMarkerId ?: return
    val marker = state.project?.markers?.firstOrNull { it.id == dialogId } ?: return
    MarkerDialog(
        marker = marker,
        isNew = state.markerDialogIsNew,
        onSave = { name, colorArgb -> vm.saveMarkerDialog(dialogId, name, colorArgb) },
        onCancel = { vm.cancelMarkerDialog() },
        onDelete = {
            vm.deleteMarker(dialogId)
        }
    )
}

/** Keyframe editor bottom-sheet overlay.
 *
 * Opens the visually-designed Animation CARDS grid first (Prince: "manual
 * sliders ki jagah ready-made animation CARDS banao"). The manual slider
 * panel (Keyframe Studio) is reachable ONLY through the "Customized" card.
 */
@Composable
fun KeyframePanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.keyframePanelOpen) return
    // The panel edits ONLY the selected layer — a video clip OR a text
    // overlay on the shared [TextOverlay.keyframes] track that preview
    // and export both sample.
    val project = state.project
    // Bound to the clip under selection when the Animation panel opened: the
    // panel edits (presets, animation cards and manual clip keyframes) target
    // THIS captured clip only, even if the timeline selection changes while
    // the panel stays open. That keeps presets and manual edits on the same
    // clip and preserves per-clip animation isolation.
    var targetClipId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(state.keyframePanelOpen) {
        if (state.keyframePanelOpen) {
            targetClipId = state.keyframeAnchor()?.id
        } else {
            targetClipId = null
        }
    }
    val targetClip = targetClipId?.let { id ->
        state.project?.clips?.firstOrNull { it.id == id }?.takeIf { it.isKeyframeTarget() }
    }
    val textTarget = state.selectedTextOverlayId?.let { ovId ->
        project?.clips?.asSequence()?.flatMap { clip ->
            clip.textOverlays.asSequence().map { clip to it }
        }?.firstOrNull { (_, ov) -> ov.id == ovId }
    }
    val textClip = textTarget?.first
    val textOverlay = textTarget?.second
    val editingText = textOverlay != null
    val track = when {
        textOverlay != null -> textOverlay.keyframes
        targetClip != null -> project?.sharedKeyframeTrackFor(targetClip.id, targetClip.keyframes)
            ?: com.apexstudio.app.domain.model.KeyframeTrack()
        else -> com.apexstudio.app.domain.model.KeyframeTrack()
    }
    val sharedClip = (textClip ?: targetClip)?.let { project?.sharedVideoClip(it.id) }
    val sharedPlayheadValue = sharedClip?.animationTransformAt(state.playerPositionMs)
    val textAtPlayheadTransform = textOverlay?.keyframes?.interpolateAt(state.playerPositionMs)
    val initialPropertyFilter = state.keyframePropertyFilter?.let {
        runCatching { KeyframePropertyFilter.valueOf(it) }.getOrNull()
    }
    var showManualPanel by remember(state.keyframePropertyFilter) { mutableStateOf(initialPropertyFilter != null) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.setKeyframePanelOpen(false) },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            if (showManualPanel) {
                val textOverlayId = textOverlay?.id
                val textClipId = textClip?.id
                KeyframePanel(
                    track = track,
                    playheadMs = state.playerPositionMs,
                    clipDurationMs = state.durationMs,
                    canAdd = targetClip != null || editingText,
                    onAdd = { atMs ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.addTextKeyframeAt(textClipId, textOverlayId, atMs)
                        } else {
                            targetClip?.let { clip ->
                                val sampled = state.project?.sharedVideoClip(clip.id)?.animationTransformAt(atMs)
                                    ?: track.interpolateAt(atMs)
                                vm.addKeyframe(clip.id, atMs, sampled)
                            }
                        }
                    },
                    onPaste = { pin, atMs ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.pasteTextKeyframe(textClipId, textOverlayId, pin, atMs)
                        } else {
                            targetClip?.let { vm.pasteKeyframe(it.id, pin, atMs) }
                        }
                    },
                    atPlayheadTransform = textAtPlayheadTransform ?: sharedPlayheadValue,
                    selectedKeyframeTimeMs = state.keyframeSelectedTimeMs,
                    openCurveEditorOnOpen = state.keyframeCurveEditorOpen,
                    onCurveEditorDismiss = { vm.dismissKeyframeCurveEditor() },
                    onUpdate = { kf ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.updateTextKeyframe(textClipId, textOverlayId, kf.id) { _ -> kf }
                        } else {
                            targetClip?.let {
                                vm.updateKeyframe(it.id, kf.id) { _ -> kf }
                            }
                        }
                    },
                    onDragStart = {
                        targetClip?.let { vm.beginKeyframeDrag(it.id) }
                    },
                    onSeek = { vm.seekTo(it) },
                    onPreviewCurve = { kf ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.previewTextKeyframeCurve(textClipId, textOverlayId, kf)
                        } else {
                            targetClip?.let { vm.previewKeyframeCurve(it.id, kf) }
                        }
                    },
                    onCommitCurve = { original, edited ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.commitTextKeyframeCurve(textClipId, textOverlayId, original, edited)
                        } else {
                            targetClip?.let { vm.commitKeyframeCurve(it.id, original, edited) }
                        }
                    },
                    onBeatZoom = { direction -> vm.applyBeatSyncZoom(direction) },
                    onUpsertParam = { param, value ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.upsertTextKeyframeParam(textClipId, textOverlayId, vm.livePlayheadMs(), param, value)
                        } else {
                            targetClip?.let {
                                vm.upsertKeyframeParam(it.id, vm.livePlayheadMs(), param, value)
                            }
                        }
                    },
                    initialPropertyFilter = initialPropertyFilter ?: KeyframePropertyFilter.ALL,
                    // Yellow dot signal: which properties carry keyframes on the edited clip.
                    propertyHasKeyframes = { filter ->
                        val clip = sharedClip ?: return@propertyHasKeyframes false
                        when (filter) {
                            KeyframePropertyFilter.ALL ->
                                clip.transform.positionKeyframes.isNotEmpty() ||
                                    clip.transform.scaleKeyframes.isNotEmpty() ||
                                    clip.transform.rotationKeyframes.isNotEmpty() ||
                                    clip.opacityKeyframes.isNotEmpty() ||
                                    clip.volumeKeyframes.isNotEmpty() ||
                                    clip.panKeyframes.isNotEmpty() ||
                                    clip.filterKeyframes.isNotEmpty() ||
                                    clip.effectIntensityKeyframes.isNotEmpty() ||
                                    clip.lutKeyframes.isNotEmpty() ||
                                    clip.saturationKeyframes.isNotEmpty()
                            KeyframePropertyFilter.POSITION -> clip.transform.positionKeyframes.isNotEmpty()
                            KeyframePropertyFilter.SCALE -> clip.transform.scaleKeyframes.isNotEmpty()
                            KeyframePropertyFilter.ROTATION -> clip.transform.rotationKeyframes.isNotEmpty()
                            KeyframePropertyFilter.OPACITY -> clip.opacityKeyframes.isNotEmpty()
                            KeyframePropertyFilter.VOLUME -> clip.volumeKeyframes.isNotEmpty()
                            KeyframePropertyFilter.EFFECT ->
                                clip.effectIntensityKeyframes.isNotEmpty() || clip.filterKeyframes.isNotEmpty()
                            KeyframePropertyFilter.SATURATION -> clip.saturationKeyframes.isNotEmpty()
                        }
                    },
                    onRemove = { kfId ->
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.removeTextKeyframe(textClipId, textOverlayId, kfId)
                        } else {
                            targetClip?.let {
                                vm.removeKeyframe(it.id, kfId)
                            }
                        }
                    },
                    onClear = {
                        if (editingText && textClipId != null && textOverlayId != null) {
                            vm.clearTextKeyframes(textClipId, textOverlayId)
                        } else {
                            targetClip?.let {
                                vm.clearKeyframes(it.id)
                            }
                        }
                    },
                    // Back to the cards grid (manual panel lives only behind "Customized").
                    onClose = {
                        if (state.keyframePropertyFilter != null) vm.setKeyframePanelOpen(false)
                        else showManualPanel = false
                    }
                )
            } else {
                KeyframePresetCards(
                    onApplyPreset = { preset ->
                        vm.applyAnimationPreset(preset, targetClipId)
                    },
                    canApply = targetClip != null,
                    initialSettings = targetClip?.clipAnimation,
                    onApplyClipAnimation = { category, presetId, duration, intensity ->
                        vm.applyClipAnimation(category, presetId, duration, intensity, targetClipId)
                    },
                    onClearClipAnimation = { vm.clearClipAnimation(targetClipId) },
                    onOpenCustomized = { showManualPanel = true },
                    onClose = { vm.setKeyframePanelOpen(false) }
                )
            }
        }
    }
}

/** Opacity panel overlay (Prince mockup 1): large 0-100% slider, live value,
 * live preview, tick confirm, yellow keyframe-dot signal. */
@Composable
fun OpacityPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit
) {
    if (!state.opacityPanelOpen) return
    val clipId = state.selectedClipId ?: return
    val clip = state.project?.clips?.firstOrNull { it.id == clipId }
        ?: state.project?.sharedVideoClip(clipId)?.let { shared ->
            com.apexstudio.app.domain.model.MediaClip(
                id = shared.id,
                name = shared.sourceName.ifBlank { "Overlay" },
                uri = shared.uri,
                type = com.apexstudio.app.domain.model.ClipType.VIDEO,
                inMs = shared.inMs,
                outMs = shared.outMs,
                speed = shared.speed,
                trimStartMs = shared.trimStartMs,
                trimEndMs = shared.trimEndMs,
                opacity = shared.opacity,
                volume = shared.volume,
                isOverlay = shared.isOverlayLayerClip,
                trackIndex = shared.trackIndex,
                keyframes = com.apexstudio.app.domain.model.KeyframeTrack()
            )
        } ?: return
    val effectiveOpacity = vm.clipOpacityAtPlayhead(clipId)
    val hasKeys = vm.clipHasOpacityKeyframe(clipId)
    val keyCount = state.project?.syncSharedTimeline()
        ?.sharedVideoClip(clipId)?.opacityKeyframes?.size ?: 0
    val playheadMs = state.playerPositionMs
    var dragging by remember { mutableStateOf(false) }
    var draft by remember(clipId, playheadMs) { mutableStateOf(effectiveOpacity) }
    LaunchedEffect(clipId, playheadMs, dragging) {
        if (!dragging) draft = effectiveOpacity
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { onClose() }
            .testTag("opacity-panel-overlay"),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Capture band outside the sheet so taps outside close it; the sheet
        // itself never covers the timeline/dock.
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            OpacityPanel(
                opacity = draft,
                onChange = { value ->
                    draft = value
                    dragging = true
                    vm.setClipOpacityLive(clipId, value)
                },
                onConfirm = {
                    vm.commitClipOpacityLive(clipId)
                    dragging = false
                    draft = effectiveOpacity
                    onClose()
                },
                hasKeyframes = hasKeys,
                keyframeCount = keyCount,
                onAddKeyframe = {
                    vm.addClipOpacityKeyframeAt(clipId, playheadMs)
                    dragging = false
                    draft = vm.clipOpacityAtPlayhead(clipId)
                },
                onRemoveKeyframe = {
                    vm.removeClipOpacityKeyframeAtPlayhead(clipId)
                    dragging = false
                    draft = vm.clipOpacityAtPlayhead(clipId)
                },
                onClose = onClose
            )
        }
    }
}

/** Add-media bottom-sheet overlay. */
@Composable
fun AddMediaMenuSheetOverlay(
    show: Boolean,
    vm: EditorViewModel,
    mediaPicker: MediaPickerHelper,
    onImportLocalAudio: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!show) return
    val libraryState by vm.state.collectAsStateWithLifecycle()
    androidx.activity.compose.BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
    Box(Modifier.fillMaxWidth().clickable(enabled = false) {}) {
    ProjectMediaLibraryPanel(
        project = libraryState.project,
        onImportMedia = { media ->
            vm.setPendingAddAsOverlay(false)
            vm.setPendingAddAsAudio(false)
            vm.setPendingAddToLayer(null)
            val audio = media.filter { it.type == ClipType.AUDIO || it.type == ClipType.SFX }
            audio.forEach { item ->
                vm.addAudioTrack(name = item.name, uri = item.uri,
                    kind = if (item.type == ClipType.SFX) AudioTrack.Kind.SFX else AudioTrack.Kind.MUSIC,
                    sourceDurationMs = item.durationMs, startTimeMs = vm.livePlayheadMs())
            }
            val visual = media.filterNot { it.type == ClipType.AUDIO || it.type == ClipType.SFX }
            if (visual.isNotEmpty()) {
                vm.setPendingAddAsOverlay(visual.all { it.type == ClipType.OVERLAY })
                vm.onMediaPicked(visual, replace = false)
            }
        },
        onBrowseVideo = {
            vm.setPendingAddAsOverlay(false)
            vm.setPendingAddAsAudio(false)
            vm.setPendingAddToLayer(null)
            onDismiss()
            mediaPicker.pickMultipleMedia.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
            )
        },
        onBrowsePhotos = {
            vm.setPendingAddAsOverlay(false)
            vm.setPendingAddAsAudio(false)
            vm.setPendingAddToLayer(null)
            onDismiss()
            mediaPicker.pickMultipleMedia.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onBrowseOverlay = {
            vm.setPendingAddAsOverlay(true)
            vm.setPendingAddAsAudio(false)
            onDismiss()
            mediaPicker.pickMultipleMedia.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
            )
        },
        onBrowseAudio = {
            vm.setPendingAddAsOverlay(false)
            vm.setPendingAddAsAudio(false)
            onDismiss()
            onImportLocalAudio()
        },
        onClose = onDismiss
    )
    }
    }
}

/**
 * Main video preview area. ColumnScope extension so the preview can consume
 * the remaining editor height, or the whole safe window area in fullscreen.
 */
internal fun isPreviewFrameReadyForSource(
    sourceId: String?,
    renderedSourceId: String?,
    generation: Long,
    generationAtBind: Long,
    isImage: Boolean,
    hasPlayer: Boolean,
    isTransitionFrameRendered: Boolean = false,
    playerReadyForSource: Boolean = false,
): Boolean = isTransitionFrameRendered || isImage ||
    (hasPlayer && sourceId != null && renderedSourceId == sourceId &&
        (generation > generationAtBind || playerReadyForSource))
// playerReadyForSource: a frame WAS rendered for this exact source and
// the player is still bound to it in STATE_READY. The generation
// baseline is captured in remember{} at bind time; when the
// onRenderedFirstFrame callback beat that capture, generation could
// never exceed the baseline, so "Loading preview..." latched forever
// and the stall watchdog eventually showed "Video Load Error" over a
// preview that was actually fine (Prince, 16 Dec 2026).

internal const val PREVIEW_FIRST_FRAME_STALL_TIMEOUT_MS = 12_000L

/**
 * First-frame budget for the multi-input transition composition.
 * Every timeline entry adds a decoder + effect graph to prepare, so
 * the budget scales with entry count instead of one flat timeout
 * that mid-range SoCs (Helio G200 class) miss on multi-clip projects.
 */
internal fun transitionPreviewFirstFrameTimeoutMs(entryCount: Int): Long =
    (PREVIEW_FIRST_FRAME_STALL_TIMEOUT_MS + entryCount.coerceAtLeast(0) * 2_000L)
        .coerceAtMost(30_000L)

/**
 * The transition CompositionPlayer must own a video surface BEFORE its
 * first frame can render: Media3 only fires onRenderedFirstFrame for a
 * frame actually presented to a surface, and the multi-input graph does
 * not process frames without an output surface. Gating the surface on
 * that callback (the old activePreviewPlayer switch) was a deadlock —
 * no surface, no first frame, timeout, fallback to the source player,
 * which then rebinds at the junction and shows black after Apply
 * (Prince, 17 Dec 2026). Attach the surface (invisibly, under the
 * source preview) as soon as the player exists; reveal it only once
 * the first frame has rendered.
 */
internal fun shouldAttachTransitionSurface(
    eligible: Boolean,
    failed: Boolean,
    hasPlayer: Boolean
): Boolean = eligible && !failed && hasPlayer

/**
 * The "Rendering preview…" scrim is shown only for the genuine
 * first-ever bind of a preview. Once any frame has been rendered
 * ([everRenderedFrame] == true) the scrim must stay hidden, playing
 * or paused: ExoPlayer does not re-fire onRenderedFirstFrame after a
 * same-item seek, so [firstFrameRendered] can remain false on a
 * paused seek/scrub while a frame is already on screen, and covering
 * it with the black scrim latches "Loading preview…" over the video.
 * [isPlaying] is retained in the signature for call-site stability;
 * the rule no longer depends on it.
 */
@Suppress("UNUSED_PARAMETER")
internal fun shouldShowRenderingPreviewOverlay(
    firstFrameRendered: Boolean,
    isPlaying: Boolean,
    everRenderedFrame: Boolean
): Boolean = !firstFrameRendered && !everRenderedFrame

/**
 * The [firstFrameRendered] value to pass to [shouldWatchForPreviewFrameStall].
 *
 * The watchdog is decoupled from scrim visibility
 * ([shouldShowRenderingPreviewOverlay]): a hidden scrim — e.g. after a
 * paused seek, where a frame was already rendered — must not disable
 * stall recovery, so paused and first-ever-bind cases watch the RAW
 * [firstFrameRendered] state.
 *
 * The one suppression kept from the old coupled rule is playback across
 * a clip boundary ([isPlaying] && [everRenderedFrame]): the last frame
 * stays up and the player is progressing, so arming the watchdog there
 * could only fire fallback/reprepare/error recovery mid-playback. With
 * [PREVIEW_FIRST_FRAME_STALL_TIMEOUT_MS] at 12s, the watchdog then only
 * ever acts on a genuine stall.
 */
internal fun previewStallWatchdogFirstFrameRendered(
    firstFrameRendered: Boolean,
    isPlaying: Boolean,
    everRenderedFrame: Boolean,
): Boolean = if (isPlaying && everRenderedFrame) true else firstFrameRendered

/**
 * Whether the first-frame stall watchdog applies to the current binding.
 * Deliberately NOT gated on the player being READY or not buffering: a
 * stalled player sits in BUFFERING (or IDLE after a failed bind) precisely
 * because no frame is coming, so requiring READY made the watchdog unable to
 * ever observe the hang it exists to catch and the "Rendering preview…"
 * spinner latched forever with no error and no fallback.
 */
internal fun shouldWatchForPreviewFrameStall(
    clipType: ClipType?,
    hasPlayer: Boolean,
    isMainPlayer: Boolean,
    firstFrameRendered: Boolean,
    isTransitionPreview: Boolean,
    playerError: String?,
): Boolean = clipType == ClipType.VIDEO && hasPlayer && isMainPlayer &&
    !firstFrameRendered && !isTransitionPreview && playerError == null

internal enum class PreviewStallAction { NONE, FALLBACK_TO_RAW, REPREPARE, SHOW_ERROR }

internal enum class PreviewErrorAction { RAW_FALLBACK, SHOW_PLAIN_ERROR }

/**
 * Auto-retry of the full effect chain after a raw fallback only happens
 * while paused. While playing, reinstalling the chain that just failed
 * repeats the black frame / Video Load Error cycle (Ultra Smooth HDR,
 * Prince 19 Dec 2026); the raw original frame keeps playing instead and
 * the effect still renders in export. A grade change also retries via
 * the signature effect, and pausing re-arms this retry.
 */
internal fun shouldAutoRetryRawFallback(
    rawActive: Boolean,
    retries: Int,
    isPlaying: Boolean
): Boolean = rawActive && retries < 2 && !isPlaying

/**
 * What the main preview does when ExoPlayer reports an error.
 *
 * Frame-processing failures (the GL grade/effect chain) and decoder
 * failures (MediaCodec init/decode/query — Prince, 14 Dec 2026:
 * "MediaCodecVideoRenderer error … 640x368 @ 59.97fps,
 * format_supported=YES" on tapping a Laghari Pack filter, which
 * stop/re-prepares the paused preview) are both recoverable by
 * stripping the effect graph and re-preparing the raw source; the
 * overlay auto-retry then restores the full chain. Only when the raw
 * source itself already failed ([alreadyRawFallback]) — or for any
 * other error — do we surface an error, and always in plain language,
 * never the raw MediaCodec/format dump.
 */
internal fun previewErrorAction(
    errorCode: Int,
    alreadyRawFallback: Boolean,
): PreviewErrorAction {
    val recoverableByRawFallback = errorCode ==
        androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED ||
        errorCode ==
        androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED ||
        errorCode ==
        androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
        errorCode ==
        androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED ||
        errorCode ==
        androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED
    return if (recoverableByRawFallback && !alreadyRawFallback) {
        PreviewErrorAction.RAW_FALLBACK
    } else {
        PreviewErrorAction.SHOW_PLAIN_ERROR
    }
}

/** Plain-language preview error; technical detail goes to Logcat only. */
internal fun previewPlainErrorMessage(errorCode: Int): String =
    if (previewErrorAction(errorCode, alreadyRawFallback = false) ==
        PreviewErrorAction.RAW_FALLBACK
    ) {
        "This video couldn't be shown in preview on this phone. " +
            "Tap Retry — your edits are saved and will be in the exported video."
    } else {
        "The video couldn't be played in preview. Tap Retry."
    }

/**
 * Pure two-stage stall policy for the main preview. Stage one strips the
 * preview effect graph (raw fallback): a broken GL/effect chain is the most
 * likely reason a prepared player never presents a frame. If the raw source
 * still produces nothing within another timeout, stage two gives up to the
 * error/retry UI. Time is injected so the policy is JVM-testable.
 */
internal class PreviewStallTracker(
    private val timeoutMs: Long = PREVIEW_FIRST_FRAME_STALL_TIMEOUT_MS
) {
    private var sourceId: String? = null
    private var waitStartedAtMs: Long = 0L
    private var fallbackUsed: Boolean = false
    private var reprepareUsed: Boolean = false

    /** Starts (or keeps) waiting on [sourceId]; a new source resets the stage. */
    fun begin(sourceId: String, nowMs: Long) {
        if (this.sourceId != sourceId) {
            this.sourceId = sourceId
            waitStartedAtMs = nowMs
            fallbackUsed = false
            reprepareUsed = false
        }
    }

    fun frameRendered(sourceId: String?) {
        if (sourceId != null && sourceId == this.sourceId) this.sourceId = null
    }

    fun evaluate(nowMs: Long, effectsActive: Boolean): PreviewStallAction {
        if (sourceId == null) return PreviewStallAction.NONE
        if (nowMs - waitStartedAtMs < timeoutMs) return PreviewStallAction.NONE
        return when {
            effectsActive && !fallbackUsed -> PreviewStallAction.FALLBACK_TO_RAW
            // One genuine re-prepare/seek retry before any error UI:
            // the user must not be forced to tap Retry for a preview
            // the app can restart itself (Prince, 16 Dec 2026).
            !reprepareUsed -> PreviewStallAction.REPREPARE
            else -> PreviewStallAction.SHOW_ERROR
        }
    }

    /** Restarts the clock for the post-fallback wait on the same source. */
    fun onFallbackApplied(nowMs: Long) {
        fallbackUsed = true
        waitStartedAtMs = nowMs
    }

    /** Restarts the clock for the post-reprepare wait on the same source. */
    fun onReprepareApplied(nowMs: Long) {
        reprepareUsed = true
        waitStartedAtMs = nowMs
    }
}

@Composable
fun androidx.compose.foundation.layout.ColumnScope.EditorPreviewSection(
    state: EditorState,
    vm: EditorViewModel,
    exoPlayer: ExoPlayer?,
    previewPlayer: Player? = exoPlayer,
    isTransitionPreview: Boolean = false,
    transitionPlayer: Player? = null,
    transitionPlayerVisible: Boolean = false,
    transitionPreviewNotice: String? = null,
    isCoverMode: Boolean,
    isTimelineFocusMode: Boolean = false,
    isFullscreenPreview: Boolean = false,
    onFullscreenToggle: () -> Unit = {},
    currentSelectedClip: MediaClip?,
    previewTierWidth: Int = 0,
    previewTierHeight: Int = 0,
    seekPlayerAndState: (Long) -> Unit,
    onOpenAddMediaMenu: () -> Unit,
    // Dedicated muted player for the live video PiP overlay. Created and
    // released by the screen; bound to the active video overlay clip below.
    overlayPlayer: ExoPlayer? = null,
    // Overlay media-kind probe results, owned by EditorScreen (single
    // source of truth shared with the player binding): true = video,
    // false = image (positive evidence), ABSENT = pending or
    // unanswerable (never defaulted to image).
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
    drawingEnabled: Boolean = false,
    drawingTool: com.apexstudio.app.domain.model.VideoDrawingTool = com.apexstudio.app.domain.model.VideoDrawingTool.BRUSH,
    drawingColorArgb: Long = 0xFFFF3B82L,
    drawingBrushWidth: Float = com.apexstudio.app.domain.model.VideoDrawingStroke.DEFAULT_WIDTH,
    fitAvailableHeight: Boolean = false,
    mediaImportProgress: MediaImportProgress = MediaImportProgress.IDLE,
    onCancelMediaImport: (() -> Unit)? = null,
    lockPreviewGeometry: Boolean = false,
    showTransformBox: Boolean = false,
    // Low-End Performance Mode: background removal/body-effect mattes are
    // not composited in preview (export still bakes them). Heavy ML
    // stages are also skipped by the effect builder in EditorScreen.
    lowEndPerformanceMode: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Tap-on-video quick controls (restored, Prince 10 Dec 2026): each
    // tap on the video bumps the tick; the rail stays visible ~2.5s.
    var quickControlsRevealTick by remember { mutableStateOf(0) }
    LaunchedEffect(quickControlsRevealTick) {
        if (quickControlsRevealTick > 0) {
            delay(2_500L)
            quickControlsRevealTick = 0
        }
    }
    val downloadedFxProfiles by com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.collectAsStateWithLifecycle()
    val activeDownloadedFx by produceState<com.apexstudio.app.data.fx.DownloadedFxEffect?>(
        initialValue = null,
        key1 = state.activeFxId,
        key2 = downloadedFxProfiles
    ) {
        // Explicit verified lookup: findVerified re-checks the installed
        // entry's digest on the IO dispatcher and invalidates stale packs;
        // composition itself never touches disk.
        value = com.apexstudio.app.data.fx.DownloadedEffectRepository.findVerified(state.activeFxId)
    }
    val exportState by vm.export.collectAsStateWithLifecycle()
    val videoUpscaleProgress by vm.videoUpscaleUi.collectAsStateWithLifecycle()
    val localAnalysisProgress by vm.localAnalysis.collectAsStateWithLifecycle()
    val faceReviewProgress by vm.faceTrackReview.collectAsStateWithLifecycle()
    val motionTrackingState by vm.motionTracking.collectAsStateWithLifecycle()
    val previewFrameGeneration by vm.previewFrameGeneration.collectAsStateWithLifecycle()
    val previewFrameSourceId by vm.previewFrameSourceId.collectAsStateWithLifecycle()
    val compositionAspectRatio = previewCompositionAspect(exportState.settings.aspectRatio)
    val transitionPlan = remember(state.project?.clips, state.project?.transitions) {
        com.apexstudio.app.data.export.ProjectTransitionTimeline.build(
            state.project?.clips.orEmpty(), state.project?.transitions.orEmpty()
        )
    }
    val mainPreviewClip = transitionPlan.entryAt(state.playerPositionMs)?.clip
        ?: timelinePreviewClip(state.project?.clips.orEmpty(), state.playerPositionMs)
    val sourceVideoWidth = state.videoWidth.takeIf { it > 0 }
        ?: previewPlayer?.videoSize?.width?.takeIf { it > 0 }
        ?: exoPlayer?.videoSize?.width?.takeIf { it > 0 }
        ?: 0
    val sourceVideoHeight = state.videoHeight.takeIf { it > 0 }
        ?: previewPlayer?.videoSize?.height?.takeIf { it > 0 }
        ?: exoPlayer?.videoSize?.height?.takeIf { it > 0 }
        ?: 0
    val sourcePixelAspect = previewPlayer?.videoSize?.pixelWidthHeightRatio
        ?.takeIf { it.isFinite() && it > 0f }
        ?: exoPlayer?.videoSize?.pixelWidthHeightRatio
        ?.takeIf { it.isFinite() && it > 0f }
        ?: 1f
    val sourceRotationDegrees = previewPlayer?.videoSize?.unappliedRotationDegrees
        ?: exoPlayer?.videoSize?.unappliedRotationDegrees ?: 0
    val sourceVideoAspectRatio = if (isTransitionPreview) {
        state.project?.videoAspectRatio?.takeIf { it.isFinite() && it > 0f }
    } else mainPreviewClip?.takeIf { it.type == ClipType.VIDEO }?.let { clip ->
        previewContentAspect(
            videoWidth = sourceVideoWidth,
            videoHeight = sourceVideoHeight,
            pixelAspect = sourcePixelAspect,
            rotationDegrees = sourceRotationDegrees,
            effectOutputAspect = clip.faceCropTrack?.outputAspectRatio
                ?: videoCropOutputAspect(
                    sourceVideoWidth, sourceVideoHeight, sourcePixelAspect, clip.videoCrop,
                    sourceRotationDegrees
                )
        )
    }
    val projectAspectRatio = state.project?.videoAspectRatio
    val previewStageAspectRatio = editorPreviewStageAspectRatio(
        sourceAspectRatio = sourceVideoAspectRatio,
        projectAspectRatio = projectAspectRatio,
        fallbackAspectRatio = compositionAspectRatio
    )
    // STATE_READY only means the decoder is prepared; it does not guarantee a
    // visible frame. Establish a fresh generation baseline for each clip so a
    // previous clip's rendered frame can never make a newly bound PlayerView
    // look falsely ready.
    val frameGenerationAtBind = remember(mainPreviewClip?.id, previewPlayer) {
        previewFrameGeneration
    }
    val firstFrameRendered = isPreviewFrameReadyForSource(
        sourceId = mainPreviewClip?.id,
        renderedSourceId = previewFrameSourceId,
        generation = previewFrameGeneration,
        generationAtBind = frameGenerationAtBind,
        isImage = mainPreviewClip?.type == ClipType.IMAGE,
        hasPlayer = previewPlayer != null,
        // EditorScreen sets this only from the transition player's
        // onRenderedFirstFrame callback, never from STATE_READY.
        isTransitionFrameRendered = isTransitionPreview,
        playerReadyForSource = previewPlayer?.currentMediaItem?.mediaId == mainPreviewClip?.id &&
            previewPlayer?.playbackState == Player.STATE_READY,
    )
    val previewRawFallbackSourceId by vm.previewRawFallbackSourceId.collectAsStateWithLifecycle()
    val rawPreviewFallbackActive = previewRawFallbackSourceId != null &&
        previewRawFallbackSourceId == mainPreviewClip?.id
    // Raw fallback must not stick forever: once the user changes the
    // filter/beauty/adjustments, retry the full effect chain. Previously
    // the flag only cleared via Retry, so every later filter tap showed
    // the plain video and looked like filters never apply (Prince,
    // 14 Dec 2026).
    val gradeSignature = listOf(
        mainPreviewClip?.gpuFilterConfig,
        // Workspace/Drive shader filters live on the clip; include
        // them so a filter tap retries the full GL chain even when
        // activeFilterId is unchanged (Prince, 26 Dec 2026: filter
        // selected, frame unchanged).
        mainPreviewClip?.workspaceEffects?.map { effect ->
            listOf(effect.id, effect.enabled, effect.intensity, effect.startMs, effect.endMs)
        },
        // One-Tap target clip playhead wale clip se alag ho sakta
        // hai; uski change par bhi raw fallback retry lazmi hai.
        state.activeGpuFilterConfig,
        state.activeFilterId,
        state.adjustments,
        state.activeFxId,
    )
    var lastGradeSignature by remember(mainPreviewClip?.id) {
        mutableStateOf<List<Any?>?>(null)
    }
    LaunchedEffect(gradeSignature, rawPreviewFallbackActive) {
        val previous = lastGradeSignature
        lastGradeSignature = gradeSignature
        if (rawPreviewFallbackActive && previous != null && previous != gradeSignature) {
            vm.setPreviewRawFallbackSourceId(null)
            vm.setPreviewOnlyError(null)
        }
    }
    // Preview must equal export (Prince, 14 Dec 2026): no plain-video
    // banner. If the effect chain stalls/fails, raw fallback is only a
    // brief bridge — automatically retry the full chain (max 2 retries
    // per grade signature) instead of leaving effects export-only.
    var fallbackRetries by remember(mainPreviewClip?.id, gradeSignature) {
        mutableStateOf(0)
    }
    LaunchedEffect(rawPreviewFallbackActive, gradeSignature, state.isPlaying) {
        if (shouldAutoRetryRawFallback(
                rawPreviewFallbackActive, fallbackRetries, state.isPlaying
            )
        ) {
            kotlinx.coroutines.delay(2_500L)
            fallbackRetries++
            vm.setPreviewRawFallbackSourceId(null)
            vm.setPreviewOnlyError(null)
        } else if (rawPreviewFallbackActive && state.isPlaying) {
            // Graceful fallback while playing: raw original frame, no
            // black/error cycle; effect still renders in export.
            vm.setPreviewOnlyError(
                "Effect preview is paused while playing on this phone. " +
                    "It will still be in your exported video."
            )
        }
    }
    LaunchedEffect(
        mainPreviewClip?.id,
        previewPlayer,
        firstFrameRendered,
        isTransitionPreview,
        state.playerError,
        // Play/pause toggles re-evaluate the watchdog: a playing
        // boundary crossing suppresses it, pausing re-arms it on the
        // raw first-frame state (paused-seek stall recovery).
        state.isPlaying,
    ) {
        if (!shouldWatchForPreviewFrameStall(
                clipType = mainPreviewClip?.type,
                hasPlayer = previewPlayer != null,
                isMainPlayer = previewPlayer === exoPlayer,
                // The stall watchdog is decoupled from scrim
                // visibility: paused seeks and first-ever binds watch
                // the RAW first-frame state, so hiding the scrim never
                // disables fallback/reprepare/error recovery. Only a
                // playing boundary crossing (last frame up, player
                // progressing) suppresses it — see
                // previewStallWatchdogFirstFrameRendered.
                firstFrameRendered = previewStallWatchdogFirstFrameRendered(
                    firstFrameRendered = firstFrameRendered,
                    isPlaying = state.isPlaying,
                    everRenderedFrame = previewFrameGeneration > 0L || isTransitionPreview,
                ),
                isTransitionPreview = isTransitionPreview,
                playerError = state.playerError,
            )
        ) return@LaunchedEffect

        val player = previewPlayer ?: return@LaunchedEffect
        val waitingForSourceId = mainPreviewClip?.id ?: return@LaunchedEffect
        val generationAtStart = frameGenerationAtBind
        val tracker = PreviewStallTracker()
        tracker.begin(waitingForSourceId, android.os.SystemClock.uptimeMillis())
        while (true) {
            kotlinx.coroutines.delay(500L)
            val latestState = vm.state.value
            // Resolve the clip on the same overlap-aware timeline the player
            // binding used; the hard-cut lookup disagrees inside transition
            // windows and silently abandoned the watch there.
            val latestPlan = com.apexstudio.app.data.export.ProjectTransitionTimeline.build(
                latestState.project?.clips.orEmpty(),
                latestState.project?.transitions.orEmpty(),
            )
            val latestMainClip = latestPlan.entryAt(vm.playerPositionFlow.value)?.clip
                ?: timelinePreviewClip(
                    latestState.project?.clips.orEmpty(),
                    vm.playerPositionFlow.value,
                )
            if (latestMainClip?.id != waitingForSourceId) break
            if (latestState.playerError != null) break
            val frameReadyNow = isPreviewFrameReadyForSource(
                sourceId = waitingForSourceId,
                renderedSourceId = vm.previewFrameSourceId.value,
                generation = vm.previewFrameGeneration.value,
                generationAtBind = generationAtStart,
                isImage = false,
                hasPlayer = true,
                playerReadyForSource = player.currentMediaItem?.mediaId == waitingForSourceId &&
                    player.playbackState == Player.STATE_READY,
            )
            if (frameReadyNow) {
                tracker.frameRendered(waitingForSourceId)
                break
            }
            val effectsActive = latestMainClip.videoCrop?.isFullFrame == false ||
                latestMainClip.faceCropTrack != null ||
                latestMainClip.projectVideoEffectId != null ||
                latestMainClip.workspaceEffects.isNotEmpty() ||
                !latestMainClip.gpuFilterConfig.isDefault ||
                !latestState.adjustments.isDefault ||
                latestState.activeFilterId != null ||
                latestState.activeFxId != null ||
                latestState.megaPreview != null
            when (tracker.evaluate(android.os.SystemClock.uptimeMillis(), effectsActive)) {
                PreviewStallAction.FALLBACK_TO_RAW -> {
                    // Strip the effect graph and keep playing the raw source.
                    // The VM flag also makes the effect installer stand down
                    // for this source until the binding changes or the user
                    // retries, and surfaces the notice banner.
                    vm.setPreviewRawFallbackSourceId(waitingForSourceId)
                    vm.setPreviewOnlyError(null)
                    (player as? ExoPlayer)?.let { exo ->
                        runCatching {
                            exo.setVideoEffects(emptyList())
                            if (exo.playbackState == Player.STATE_IDLE && exo.mediaItemCount > 0) {
                                exo.prepare()
                            }
                        }
                    }
                    tracker.onFallbackApplied(android.os.SystemClock.uptimeMillis())
                }
                PreviewStallAction.REPREPARE -> {
                    // Restart the preview ourselves instead of showing
                    // "Video Load Error" and forcing a Retry tap.
                    runCatching {
                        val positionMs = player.currentPosition.coerceAtLeast(0L)
                        if (player.playbackState == Player.STATE_IDLE &&
                            player.mediaItemCount > 0
                        ) {
                            player.prepare()
                        } else {
                            player.seekTo(positionMs)
                        }
                        if (latestState.isPlaying) player.play()
                    }
                    tracker.onReprepareApplied(android.os.SystemClock.uptimeMillis())
                }
                PreviewStallAction.SHOW_ERROR -> {
                    vm.setPlayerError("The preview didn't start. Tap Retry.")
                    break
                }
                PreviewStallAction.NONE -> Unit
            }
        }
    }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            // When the parent already reserves timeline space, use this pane's
            // full remaining height. Standalone preview hosts can keep the
            // source-ratio budget below without subtracting timeline chrome twice.
            .then(when {
                isFullscreenPreview -> Modifier.weight(1f)
                fitAvailableHeight && !isTimelineFocusMode -> Modifier.weight(1f)
                else -> Modifier
            })
            .background(ApexPalette.BgBase)
            .semantics { contentDescription = "Editor preview stage" },
        // Top-aligned in the allocated pane (Prince, 11 Dec: frame
        // small with dead space below — move it up and make it
        // bigger, CapCut-style). The stage itself is sized below.
        contentAlignment = Alignment.Center
    ) {
        // The compact timeline host's fixed extra slack accommodates an empty add-only V2 row.
        val reservedTimelineChrome = EditorLayoutMetrics.PlaybackBarHeight +
            compactTimelineHeight(state) + EditorLayoutMetrics.TimelineHostExtraHeight + 2.dp
        val stageHeightLimit = if (isFullscreenPreview || fitAvailableHeight) {
            maxHeight.value
        } else {
            previewStageHeightBudget(maxHeight.value, reservedTimelineChrome.value).coerceAtLeast(1f)
        }
        // Full-bleed width (Prince 14 Dec); dead gap removed by hug pane
        // in AdaptiveEditorWorkspace. Aspect-fit containment still
        // applies on every ratio.
        val stageSize = if (isFullscreenPreview) PreviewStageSize(maxWidth.value, maxHeight.value)
            else containedPreviewStageSize(
                maxWidth.value, stageHeightLimit, previewStageAspectRatio,
                horizontalInset = 0f, verticalInset = 0f
            ) ?: PreviewStageSize(
                (maxWidth.value - 4f).coerceAtLeast(1f),
                (stageHeightLimit - 4f).coerceAtLeast(1f)
            )
        // A viewport or media-aspect change should recompute, not reuse stale geometry.
        var lastUnlockedStageSize by remember(state.project?.id, maxWidth, previewStageAspectRatio) {
            mutableStateOf<PreviewStageSize?>(null)
        }
        val displayedStageSize = if (lockPreviewGeometry) {
            lastUnlockedStageSize ?: stageSize
        } else {
            stageSize
        }
        SideEffect {
            if (!lockPreviewGeometry && !isFullscreenPreview && lastUnlockedStageSize != stageSize) {
                lastUnlockedStageSize = stageSize
            }
        }
        Box(
            Modifier
                .size(displayedStageSize.width.dp, displayedStageSize.height.dp)
                .testTag("editor-preview-frame")
                .background(Color.Black),
            contentAlignment = Alignment.TopCenter
        ) {
        // Keep player, overlays, and gesture coordinates on the same source-ratio canvas.
        PreviewContentCanvas(
            mediaAspectRatio = previewStageAspectRatio,
            isCoverMode = false,
            // No enlargement transform: the old 1.05x portrait scale
            // drew the frame 2.5% past the stage on every side,
            // unclipped, over the header and transport rows.
            modifier = Modifier.fillMaxSize(),
            frameModifier = Modifier.background(Color.Black)
        ) {
        // Selecting a V2+ overlay must not make its media/keyframes the
        // background preview source; PipOverlayCanvas owns that layer.
        val selectedClip = resolveEditorSelectionClip(
            state.project?.clips.orEmpty(), state.selectedClipId
        )
        // Mega Pack live preview substitutions for this section:
        // grade (Compose/photo fallback), FX, frame crop, text style
        // and overlay grade render the previewing preset while the
        // saved project values stay untouched.
        val megaPreview = state.megaPreview
        val megaOnMain = megaPreview?.takeIf { it.clipId == mainPreviewClip?.id }
        val megaEffectiveAdjustments = remember(state.adjustments, megaOnMain) {
            val grade = megaOnMain?.preset?.grade
            if (grade == null) state.adjustments else AdjustPresetUi(
                id = megaOnMain.preset.id, name = megaOnMain.preset.name,
                category = megaOnMain.preset.category.label,
                brightness = grade.brightness, contrast = grade.contrast,
                saturation = grade.saturation, highlights = grade.highlights,
                shadows = grade.shadows, warmth = grade.warmth, tint = grade.tint,
                clarity = grade.clarity, sharpness = grade.sharpness,
                vignette = grade.vignette, vibrance = grade.vibrance, blacks = grade.blacks
            ).toAdjustments(state.adjustments)
        }
        val animatedTransform = remember(mainPreviewClip, state.playerPositionMs, megaOnMain) {
            val preview = megaOnMain?.takeIf { it.preset.hasTransformKeyframes }
            if (preview != null) {
                val span = preview.preset.durationMs.coerceAtLeast(1L)
                val cycle = span +
                    com.apexstudio.app.presentation.viewmodel.MEGA_PREVIEW_REST_HOLD_MS
                val rel = (state.playerPositionMs - preview.windowStartMs)
                    .coerceAtLeast(0L)
                preview.preset.toKeyframeTrack(0L, span)
                    .interpolateAt((rel % cycle).coerceAtMost(span))
            } else {
                mainPreviewClip?.keyframes?.interpolateAt(state.playerPositionMs)
                    ?: AnimatedTransform.Identity
            }
        }
        // All overlay clips across video layers V2..V10 — the interactive
        // canvas shows the ones active at the playhead and lets the user
        // edit them. Hidden layers are skipped.
        val overlayClips = remember(state.project?.clips, state.hiddenVideoLayers, megaPreview) {
            val overlays = state.project?.clips
                ?.filter {
                    // isOverlayLayerClip, not type alone: a VIDEO/IMAGE clip
                    // on V2+ shows in the timeline overlay lane and must
                    // show in preview too (Prince, 17 Dec 2026).
                    it.isOverlayLayerClip && it.trackIndex !in state.hiddenVideoLayers
                }
                // Deterministic stacking order matching export: ascending
                // trackIndex so lower timeline rows paint last (on top).
                ?.sortedBy { it.trackIndex }
                ?: emptyList()
            // Overlay-target grade preview: same gpuFilterConfig math
            // apply uses for overlays, on a copy — saved clip untouched.
            val grade = megaPreview?.preset?.grade
            if (grade == null) overlays else overlays.map { clip ->
                if (clip.id != megaPreview.clipId) clip else {
                    val adj = AdjustPresetUi(
                        id = megaPreview.preset.id, name = megaPreview.preset.name,
                        category = megaPreview.preset.category.label,
                        brightness = grade.brightness, contrast = grade.contrast,
                        saturation = grade.saturation, highlights = grade.highlights,
                        shadows = grade.shadows, warmth = grade.warmth, tint = grade.tint,
                clarity = grade.clarity, sharpness = grade.sharpness,
                vignette = grade.vignette, vibrance = grade.vibrance, blacks = grade.blacks
                    ).toAdjustments(clip.gpuFilterConfig.toVideoAdjustments())
                    clip.copy(
                        gpuFilterConfig = clip.gpuFilterConfig.copy(
                            brightness = adj.brightness,
                            contrast = adj.contrast,
                            saturation = adj.saturation,
                            highlights = adj.highlights + 1f,
                            shadows = adj.shadows,
                            temperature = (5000f + adj.temperature * 3000f)
                                .coerceIn(2000f, 8000f),
                            tint = (adj.tint * 100f).coerceIn(-100f, 100f)
                        )
                    )
                }
            }
        }
        // Media kind per overlay clip comes from the `overlayIsVideo`
        // param (owned by EditorScreen, shared with the player
        // binding — one probe, no lag, no disagreement). The clip
        // type is always OVERLAY, so the media itself must answer
        // (OverlayMediaProbe, cached per URI). The old code branched
        // on `it.type == ClipType.VIDEO` over this OVERLAY-only list,
        // so the player was never bound and video overlays rendered
        // as an empty black box (Coil cannot decode video).
        // The video overlay clip the shared muted player is bound to:
        // the first VIDEO overlay active at the playhead.
        // Binding priority (Prince, 17 Dec 2026): the SELECTED video
        // overlay gets the one live player first — it was binding the
        // first clip in list order, so the overlay Prince had just
        // tapped/added (V5) sat black with a clapper icon while an
        // older overlay played underneath. No selection: frontmost
        // (highest trackIndex) wins. Unbound video overlays render a
        // still frame at the playhead (PipOverlayCanvas), never black.
        val activeVideoOverlays = overlayClips.filter {
            overlayIsVideo[it.id] == true && it.isOverlayActiveAt(state.playerPositionMs)
        }
        val activeOverlayVideoClip =
            activeVideoOverlays.firstOrNull { it.id == state.selectedOverlayClipId }
                ?: activeVideoOverlays.maxByOrNull { it.trackIndex }

        // Bind the overlay player to the active video overlay clip
        // (trimmed range, looping, muted). Re-binds when the active
        // clip changes (including entering/leaving its window).
        LaunchedEffect(
            overlayPlayer, activeOverlayVideoClip?.id, activeOverlayVideoClip?.uri,
            activeOverlayVideoClip?.trimStartMs, activeOverlayVideoClip?.trimEndMs,
            activeOverlayVideoClip?.speedPoints, activeOverlayVideoClip?.timelineOffsetMs
        ) {
            val player = overlayPlayer ?: return@LaunchedEffect
            val clip = activeOverlayVideoClip
            if (clip == null) {
                player.stop()
                player.clearMediaItems()
                return@LaunchedEffect
            }
            val endMs = clip.trimEndMs.takeIf { it > clip.trimStartMs && it != Long.MAX_VALUE }
            val item = androidx.media3.common.MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(
                    androidx.media3.common.MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(clip.trimStartMs.coerceAtLeast(0L))
                        .apply { if (endMs != null) setEndPositionMs(endMs) }
                        .build()
                )
                .build()
            player.setMediaItem(item)
            player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            // Overlay volume (properties panel): video overlays are
            // audible at their own gain alongside V1 — NOT forced
            // muted (the old `volume = 0f` made the volume control
            // meaningless and video overlays silently voiceless).
            player.volume = clip.overlayVolume.coerceIn(0f, 2f)
            player.prepare()
            player.pause()
            val relOutput = (state.playerPositionMs - clip.timelineOffsetMs).coerceAtLeast(0L)
            player.playbackParameters = androidx.media3.common.PlaybackParameters(
                clip.overlaySpeedAtOutputMs(relOutput)
            )
            player.seekTo(clip.overlaySourceOffsetMs(relOutput))
            if (state.isPlaying) player.play()
        }
        // Volume follows the properties-panel slider without rebinding.
        LaunchedEffect(overlayPlayer, activeOverlayVideoClip?.id, activeOverlayVideoClip?.overlayVolume) {
            val player = overlayPlayer ?: return@LaunchedEffect
            player.volume = (activeOverlayVideoClip?.overlayVolume ?: 0f).coerceIn(0f, 2f)
        }
        // Play/pause the overlay in sync with the main timeline.
        LaunchedEffect(overlayPlayer, state.isPlaying, activeOverlayVideoClip?.id) {
            val player = overlayPlayer ?: return@LaunchedEffect
            if (activeOverlayVideoClip == null) return@LaunchedEffect
            if (state.isPlaying) player.play() else player.pause()
        }
        // Drift correction: after a scrub (or clock drift) the overlay
        // player is re-seeked to the overlay-relative playhead position.
        // Cheap long comparisons; only seeks past a deadband.
        LaunchedEffect(
            overlayPlayer, state.playerPositionMs, activeOverlayVideoClip?.id,
            activeOverlayVideoClip?.speedPoints, state.isPlaying
        ) {
            val player = overlayPlayer ?: return@LaunchedEffect
            val clip = activeOverlayVideoClip ?: return@LaunchedEffect
            if (player.playbackState != androidx.media3.common.Player.STATE_READY) return@LaunchedEffect
            val relOutput = (state.playerPositionMs - clip.timelineOffsetMs).coerceAtLeast(0L)
            val relSource = clip.overlaySourceOffsetMs(relOutput)
            val desiredSpeed = clip.overlaySpeedAtOutputMs(relOutput)
            if (kotlin.math.abs(player.playbackParameters.speed - desiredSpeed) > 0.02f) {
                player.playbackParameters = androidx.media3.common.PlaybackParameters(desiredSpeed)
            }
            val deadband = if (state.isPlaying) 450L else 120L
            if (kotlin.math.abs(player.currentPosition - relSource) > deadband) {
                player.seekTo(relSource)
            }
        }

    val stickerOwnerClip = if (isTransitionPreview) null else
        selectedClip?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
            ?: state.project?.clips?.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 }
    // Keep project-wide stickers above clip-attached stickers, matching the export composition layer.
    val stickers = if (isTransitionPreview) emptyList() else
        stickerOwnerClip?.stickers.orEmpty() + state.project?.stickers.orEmpty()
    val stickerTimeMsById = buildMap {
        stickerOwnerClip?.let { owner ->
            val previewTimeMs = com.apexstudio.app.domain.model.ClipTimeMapping.stickerOutputTimeAtProjectTime(
                state.project?.clips.orEmpty(), owner, state.currentTimeMs
            ) ?: -1L
            owner.stickers.forEach { put(it.id, previewTimeMs) }
        }
    }
    val textOwners = previewTextOwners(mainPreviewClip, overlayClips, state.playerPositionMs)
        .let { owners -> if (isTransitionPreview) owners.filter { it?.type == ClipType.OVERLAY } else owners }
    val faceCropConfig = if (isTransitionPreview) null else
        com.apexstudio.app.data.effect.FaceCropRenderConfig.forMainVideo(mainPreviewClip)
    val workspaceEffectIntensityProvider = remember(state.project, mainPreviewClip?.id, isTransitionPreview) {
        if (isTransitionPreview) return@remember null
        val clip = mainPreviewClip
            val typed = clip?.let { state.project?.sharedVideoClip(it.id) }
                ?.takeIf { it.effectIntensityKeyframes.isNotEmpty() }
            if (clip == null || typed == null) null else { presentationTimeUs: Long ->
                val projectTimeMs = com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                    state.project?.clips.orEmpty(), clip, presentationTimeUs / 1_000L
                )
                typed.effectIntensityAt(projectTimeMs)
            }
        }

        // Layer names belong on their timeline clips, not in a HUD over media.

        // No plain-video banner (Prince, 14 Dec 2026): raw fallback is
        // a brief auto-retry bridge, preview must equal export.
        val displayedPreviewNotice = transitionPreviewNotice
        // Preview pinch/drag/rotate auto-keys the selected main clip only
        // after its first (manual) keyframe exists.
        val previewAutoKeyClip = mainPreviewClip?.takeIf { mainClip ->
            !isTransitionPreview && megaOnMain == null &&
                mainClip.id == state.selectedClipId &&
                !mainClip.isOverlayLayerClip &&
                state.selectedTextOverlayId == null &&
                state.selectedStickerId == null &&
                state.selectedAudioTrackId == null &&
                mainClip.keyframes.keyframes.isNotEmpty()
        }

        Box(modifier = Modifier.fillMaxSize()) {
        VideoPreviewArea(
            selectionFileLabel = null,
            showFrame = false,
            exoPlayer = exoPlayer,
            previewPlayer = previewPlayer,
            transitionPlayer = transitionPlayer,
            transitionPlayerVisible = transitionPlayerVisible,
            videoWidth = sourceVideoWidth,
            videoHeight = sourceVideoHeight,
            rotationDegrees = sourceRotationDegrees,
            previewTierWidth = previewTierWidth,
            previewTierHeight = previewTierHeight,
            drawingLayers = state.project?.videoDrawings.orEmpty(),
            drawingClipId = mainPreviewClip?.id,
            drawingEnabled = drawingEnabled,
            drawingTool = drawingTool,
            drawingColorArgb = drawingColorArgb,
            drawingBrushWidth = drawingBrushWidth,
            onDrawingLayerChange = vm::updateVideoDrawingLayer,
            onHslAreaChange = { area -> vm.updateHslAreaLive(area) },
            onHslAreaDragEnd = { vm.commitHslAreaDrag() },
            hslAreaEditMode = state.adjustmentsPanelOpen,
            backgroundRemovalClip = if (isTransitionPreview) null else
                mainPreviewClip?.takeIf {
                    it.type == ClipType.VIDEO &&
                        (it.backgroundRemoval.enabled || it.bodyEffect.isEnabled)
                },
            backgroundRemovalClips = state.project?.clips.orEmpty(),
            lowEndPerformanceMode = lowEndPerformanceMode,
            onBackgroundRemovalError = { vm.setBackgroundRemovalPreviewError(it) },
            videoCrop = if (isTransitionPreview) null else {
                // Frame preview: the candidate aspect window on the
                // real video, computed exactly like apply does.
                val framePreset = megaOnMain?.preset?.framePresetId
                    ?.let { com.apexstudio.app.data.effect.VideoCropPreset.byId(it) }
                if (framePreset != null && sourceVideoWidth > 0 && sourceVideoHeight > 0) {
                    framePreset.centeredWindow(
                        sourceVideoWidth.toFloat() / sourceVideoHeight.toFloat()
                    )
                } else mainPreviewClip?.videoCrop
            },
            faceCropConfig = faceCropConfig,
            projectVideoEffectId = if (isTransitionPreview) null else
                mainPreviewClip?.takeIf { it.type == ClipType.VIDEO }?.projectVideoEffectId,
            workspaceEffects = if (isTransitionPreview) emptyList() else mainPreviewClip?.workspaceEffects.orEmpty(),
            workspaceEffectIntensityProvider = workspaceEffectIntensityProvider,
            onEffectPreviewFailure = { vm.setPlayerError(it); vm.setPlaying(false) },
            compositionAspectRatio = previewStageAspectRatio,
            // Boundary crossing during playback keeps the last frame
            // up instead of the black "Rendering preview…" scrim.
            firstFrameRendered = !shouldShowRenderingPreviewOverlay(
                firstFrameRendered = firstFrameRendered,
                isPlaying = state.isPlaying,
                everRenderedFrame = previewFrameGeneration > 0L || isTransitionPreview
            ),
            rawPreviewFallback = rawPreviewFallbackActive,
            overlayClips = overlayClips,
            selectedOverlayClipId = state.selectedOverlayClipId,
            overlayPlayer = overlayPlayer,
            overlayPlayerClipId = activeOverlayVideoClip?.id,
            overlayIsVideo = overlayIsVideo,
            onSelectOverlayClip = { vm.selectOverlayClip(it) },
            onMoveOverlayClip = { id, dx, dy, persist ->
                vm.moveOverlayClip(id, dx, dy, persist)
            },
            onScaleOverlayClip = { id, scale, persist ->
                vm.scaleOverlayClip(id, scale, persist)
            },
            onRotateOverlayClip = { id, deltaDeg, persist ->
                vm.rotateOverlayClip(id, deltaDeg, persist)
            },
            // FREE TRANSFORM (pinch zoom / two-finger rotate / drag) for
            // overlays: one unified matrix per gesture, anchored at the
            // finger focal point, zoom up to ZOOM_MAX and rotation past
            // 180 degrees. The VM persists pipX/pipY/pipScale/pipRotationDeg
            // so preview and the export PiP effect agree.
            onFreeTransformOverlayClip = { id, free, persist ->
                vm.applyOverlayClipFreeTransform(id, free, persist)
            },
            onOverlayGestureEnd = { vm.persistOverlayClipGesture(it) },
            onRemoveOverlayClip = { vm.removeOverlayClip(it) },
            onDuplicateOverlayClip = { vm.duplicateOverlayClip(it) },
            onUpsertOverlayKeyframe = { id, timeMs, x, y, scale, rotation, opacity, persist ->
                vm.upsertOverlayKeyframe(id, timeMs, x, y, scale, rotation, opacity, persist)
            },
            isCoverMode = isCoverMode,
            adjustments = if (isTransitionPreview || state.adjustmentsCompareMode) {
                com.apexstudio.app.domain.model.VideoAdjustments()
            } else megaEffectiveAdjustments,
            activeFilterId = if (isTransitionPreview) null else state.activeFilterId,
            filterIntensity = if (isTransitionPreview) 0f else state.filterIntensity,
            // Live preview lazmi (Prince, 15 Dec 2026): panel khula
            // ho to preview active config dikhaye — One-Tap tap
            // karte hi look video par nazar aaye, chahe target clip
            // playhead wale clip se alag ho. Panel band = clip ka
            // apna config (export parity).
            gpuFilterConfig = if (isTransitionPreview) com.apexstudio.app.domain.model.GpuFilterConfig()
                else if ((state.gpuFilterPanelOpen || state.adjustmentsPanelOpen) &&
                    (!state.isPlaying || state.selectedClipId == mainPreviewClip?.id)
                ) state.activeGpuFilterConfig
                else mainPreviewClip?.gpuFilterConfig ?: com.apexstudio.app.data.filter.GpuFilterConfig(),
            gpuFilterCompareMode = if (isTransitionPreview) false else state.gpuFilterCompareMode,
            gpuFilterSplitPosition = state.gpuFilterSplitPosition,
            lutCompareMode = if (isTransitionPreview) false else state.lutCompareMode,
            lutCompareSplitPosition = state.lutCompareSplitPosition,
            magicConfig = state.magicConfig,
            magicCompareMode = state.magicCompareMode,
            magicCompareSplit = state.magicCompareSplit,
            onMagicCompareSplitChange = { vm.setMagicCompareSplit(it) },
            // AR/lens Canvas rides over the transition preview player
            // as well — passing it through keeps preview = export and
            // lets the transition actually play with AR on.
            activeArFilterId = state.activeArFilterId,
            arFilterIntensity = state.arFilterIntensity,
            arFaceClipId = mainPreviewClip?.id,
            arFaceClipUri = mainPreviewClip?.uri,
            arFilterCustomText = state.arFilterCustomText,
            playerError = state.playerError,
            transitionPreviewNotice = displayedPreviewNotice,
            activeFxId = if (isTransitionPreview) null else (megaPreview?.preset?.fxId ?: state.activeFxId),
            downloadedFxEffect = if (isTransitionPreview) null else activeDownloadedFx,
            fxIntensity = if (isTransitionPreview) 0f else
                (megaPreview?.preset?.fxId?.let { megaPreview.preset.fxIntensity }
                    ?: state.fxIntensity),
            fxSpeed = state.fxSpeed,
            isPlaying = state.isPlaying,
            animatedTransform = if (isTransitionPreview) AnimatedTransform.Identity else animatedTransform,
            // Preview auto-keyframe gestures on the selected keyframed main clip
            // (stable lambdas: the VM reads the live selection + playhead).
            previewTransformAutoKey = previewAutoKeyClip != null,
            onPreviewTransformStart = remember(vm) { { vm.beginPreviewTransformGesture() } },
            onPreviewTransform = remember(vm) { { panX, panY, zoom, rotation, persist ->
                vm.transformSelectedClipAtPlayhead(panX, panY, zoom, rotation, persist)
            } },
            // Per-clip saturation keyframes: factor from the
            // selected clip's track at the playhead (1f = no pins).
            keyframedSaturationFactor = if (isTransitionPreview) 1f else animatedTransform.saturation ?: 1f,
            currentTimeMs = mainPreviewClip?.let { clip ->
                com.apexstudio.app.domain.model.ClipTimeMapping.outputAtProjectTime(
                    state.project?.clips.orEmpty(), clip, state.playerPositionMs
                ).coerceAtLeast(0L)
            } ?: 0L,
            projectTimeMs = state.playerPositionMs,
            durationMs = state.durationMs,
            // Shape mask (Mask tool) on the selected main clip, with
            // drag-to-move/resize while the mask panel is open.
            // Overlay (V2 PiP) clips preview their mask as a hard clip on
            // the PiP box itself, so the main-frame scrim is restricted to
            // non-overlay clips.
            mask = if (isTransitionPreview) null else mainPreviewClip?.mask,
            maskEditMode = !isTransitionPreview && state.maskPanelOpen && currentSelectedClip?.id == mainPreviewClip?.id,
            onMaskCenterLive = { x, y ->
                currentSelectedClip?.id?.let { vm.setMaskCenter(it, x, y, persist = false) }
            },
            onMaskCenterFinished = { x, y ->
                currentSelectedClip?.id?.let { vm.setMaskCenter(it, x, y, persist = true) }
            },
            onMaskSizeLive = { sx, sy ->
                currentSelectedClip?.id?.let { vm.setMaskSize(it, sx, sy, persist = false) }
            },
            onMaskSizeFinished = { sx, sy ->
                currentSelectedClip?.id?.let { vm.setMaskSize(it, sx, sy, persist = true) }
            },
            // Pin & Sway markers/gestures while its sheet is open on the
            // clip under the playhead (same restriction as mask editing).
            pinSwaySettings = if (!isTransitionPreview && state.pinSwayPanelOpen &&
                currentSelectedClip?.id == mainPreviewClip?.id &&
                currentSelectedClip?.isPinSwayTarget() == true
            ) currentSelectedClip.pinSway else null,
            sliceRevealSettings = if (isTransitionPreview) null else mainPreviewClip?.sliceReveal,
            sliceLocalMs = mainPreviewClip?.let { clip ->
                (state.playerPositionMs - com.apexstudio.app.domain.model.SpeedCurveMath
                    .timelineStartMsForClip(state.project?.clips.orEmpty(), clip))
                    .coerceAtLeast(0L)
            } ?: 0L,
            pinSwaySelectedPinId = state.pinSwaySelectedPinId,
            onPinSwayAddPin = { x, y ->
                currentSelectedClip?.id?.let { vm.addSwayPin(it, x, y) }
            },
            onPinSwaySelectPin = { vm.selectSwayPin(it) },
            onPinSwayDragStart = { vm.beginPinSwayGesture() },
            onPinSwayDragPin = { pinId, x, y, persist ->
                currentSelectedClip?.id?.let { vm.moveSwayPin(it, pinId, x, y, persist) }
            },
            cameraTrackingSettings = if (!isTransitionPreview && state.cameraTrackingPanelOpen &&
                currentSelectedClip?.id == mainPreviewClip?.id &&
                currentSelectedClip?.isCameraTrackingTarget() == true
            ) currentSelectedClip.cameraTracking else null,
            cameraTrackingCandidates = state.cameraTrackingCandidates,
            cameraTrackingSelectedCandidateId = state.cameraTrackingSelectedCandidateId,
            cameraTrackingManualAdjustMode = state.cameraTrackingManualAdjustMode,
            onCameraTrackingSelectCandidate = { vm.selectCameraTrackingSubject(it) },
            onCameraTrackingManualKeyframeTap = { x, y ->
                currentSelectedClip?.id?.let { vm.setCameraTrackingManualKeyframeAtPlayhead(it, x, y) }
            },
            // Only V1 images replace the background preview. Image overlays
            // are rendered independently in PipOverlayCanvas via Coil.
            photoClip = mainPreviewClip?.takeIf { it.type == ClipType.IMAGE },
            photoCropActive = state.photoEditPanelOpen &&
                    state.photoEditTab == com.apexstudio.app.presentation.state.PhotoEditTab.CROP,
            onPhotoCropRectChange = { rect ->
                mainPreviewClip?.id?.let { vm.setPhotoCrop(it, rect) }
            },
            onTapVideo = {
                // Prince, 10 Dec 2026: restore tap-on-video behaviour.
                // A tap selects the clip under the playhead (CapCut-style
                // tap-to-select, which arms its selection overlay and the
                // contextual dock) and reveals the quick-action rail for
                // a few seconds. Previously the tap ONLY toggled
                // play/pause, so none of the tap features ever appeared;
                // play/pause lives on the transport bar's play button.
                // Overlay/text taps are consumed by their own items and
                // never reach this handler, so their selection behaviour
                // is unchanged.
                // Only when a clip is actually under the playhead:
                // revealing the rail over an empty stage would offer
                // actions with nothing to act on (Kilo, #393).
                mainPreviewClip?.let { clip ->
                    vm.selectClip(clip.id)
                    quickControlsRevealTick++
                }
            },
            lookaheadVideoUri = mainPreviewClip?.uri,
            onSeekToLookahead = { targetMs -> seekPlayerAndState(targetMs) },
            onPlayPreviewSnippet = {
                val startMs = vm.livePlayheadMs().coerceIn(0L, state.durationMs)
                seekPlayerAndState(startMs)
                vm.setPlaying(true)
                scope.launch {
                    delay(3_000L)
                    vm.setPlaying(false)
                }
            },
            onRetryLoad = {
                exoPlayer?.let { player ->
                    vm.setPreviewRawFallbackSourceId(null)
                    vm.setPlayerError(null)
                    try {
                        val clip = mainPreviewClip ?: error("No project video is available")
                        val sourceUri = MediaUriResolver.resolvePlayableUri(context, clip.uri)
                        // Atomic bind: start position travels into
                        // prepare(), no decoder start at 0 followed by a
                        // seek restart (black/error on Retry).
                        val startMs = com.apexstudio.app.domain.model.ClipTimeMapping
                            .sourceAtProjectTime(
                                state.project?.clips.orEmpty(), clip,
                                vm.playerPositionFlow.value
                            )
                        player.setMediaItem(
                            MediaItem.Builder().setUri(sourceUri).setMediaId(clip.id).build(),
                            startMs
                        )
                        player.prepare()
                        player.playWhenReady = state.isPlaying
                    } catch (e: Exception) {
                        vm.setPlayerError("The video couldn't be reloaded. Tap Retry.")
                    }
                }
            },
            modifier = Modifier.fillMaxSize()
        )
        if (state.project != null && state.project.clips.isEmpty()) {
            CanvasEmptyState(
                onImportMedia = { vm.openMediaLibrary() },
                onAddText = { vm.openTextPanel() },
                modifier = Modifier.align(Alignment.Center).padding(20.dp)
            )
        }
        }

        // Tap-on-video quick-action rail (restored, Prince 10 Dec 2026).
        // The old floating rail was removed because it intercepted PiP
        // drag/resize touches and covered the picture. This version is
        // safe: it renders ONLY for ~2.5s after a tap on the video, and
        // every chip is an independent clickable — there is deliberately
        // NO full-area pointerInput on the container, so PiP/text
        // gestures pass through everywhere except on the chips
        // themselves. All actions also remain in the bottom dock.
        if (quickControlsRevealTick > 0 && !isCoverMode && !isTransitionPreview) {
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "Magic" to { vm.openMagicPanel() },
                    "Filters" to { vm.openFilterPanel() },
                    "Effects" to { vm.openFxPanel() },
                    "Adjust" to { vm.openAdjustPackPanel() },
                    "Text" to { vm.openTextHub() }
                ).forEach { (label, action) ->
                    Box(
                        modifier = Modifier
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                            .background(ApexPalette.BgSurface.copy(alpha = 0.92f))
                            .clickable {
                                quickControlsRevealTick = 0
                                action()
                            }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(label, color = ApexPalette.TextPrimary, fontSize = 12.sp)
                    }
                }
            }
        }

        // Text-animation live preview clock: while a candidate is
        // previewing (Animations tab), tick per frame so the
        // candidate loops on the actual text even with the video
        // paused. Idle (no preview) = no ticking, no recomposition.
        val textAnimPreview = state.textAnimPreview
        var textAnimPreviewPhaseMs by remember { mutableLongStateOf(0L) }
        // Keyed on the preview TARGET only: retiming/re-picking a
        // candidate mid-preview must not restart the loop clock
        // (slider drags would jump the phase back to 0 every tick).
        LaunchedEffect(textAnimPreview?.clipId, textAnimPreview?.overlayId) {
            if (textAnimPreview == null) return@LaunchedEffect
            var startFrameMs = -1L
            while (true) {
                withFrameMillis { frameMs ->
                    if (startFrameMs < 0L) startFrameMs = frameMs
                    textAnimPreviewPhaseMs = frameMs - startFrameMs
                }
            }
        }

        // Screen-Level Wording & Object Overlays (Positioned relative to Screen, NOT clipped by video view)
        PreviewContentCanvas(
            mediaAspectRatio = previewStageAspectRatio,
            isCoverMode = false,
            modifier = Modifier.fillMaxSize()
        ) {
            // Main and PiP titles retain their own clip-relative clocks. Selecting
            // PiP must not replace the main video's template text layer.
            val wordingOwners: List<MediaClip?> = textOwners.ifEmpty { listOf(null) }
            wordingOwners.forEachIndexed { index, textOwner ->
            ScreenWordingObjects(
                stickers = if (index == 0) stickers else emptyList(),
                textOverlays = run {
                    val overlays = textOwner?.textOverlays.orEmpty()
                    val style = megaPreview?.takeIf { it.clipId == textOwner?.id }
                        ?.preset?.textStyleId
                        ?.let { com.apexstudio.app.data.text.TextStyleGallery.find(it) }
                    val styled = if (style == null || overlays.isEmpty()) overlays
                        else overlays.mapIndexed { i, ov -> if (i == 0) style.applyTo(ov) else ov }
                    // Animations-tab live preview: substitute the
                    // candidate on its target overlay only. The
                    // copy's window is phase-shifted so the shared
                    // TextAnimEngine samples intro → hold → outro
                    // looping at the real playhead (preview = export
                    // math); the saved overlay is untouched.
                    val preview = textAnimPreview?.takeIf { it.clipId == textOwner?.id }
                    if (preview == null) styled
                    else {
                        val anchorMs = textOwner?.let { clip ->
                            com.apexstudio.app.domain.model.ClipTimeMapping.outputAtProjectTime(
                                state.project?.clips.orEmpty(), clip, state.playerPositionMs)
                        } ?: state.playerPositionMs
                        styled.map { ov ->
                            if (ov.id != preview.overlayId) ov
                            else com.apexstudio.app.data.text.TextAnimationAssist.previewOverlayAt(
                                ov, preview.candidate, textAnimPreviewPhaseMs, anchorMs
                            )
                        }
                    }
                },
                coverText = if (index == 0) state.coverText else "",
                coverTextStyle = state.coverTextStyle,
                selectedTextOverlayId = state.selectedTextOverlayId,
                currentTimeMs = state.playerPositionMs,
                captionTimeMs = textOwner?.let { clip ->
                    com.apexstudio.app.domain.model.ClipTimeMapping.outputAtProjectTime(
                        state.project?.clips.orEmpty(), clip, state.playerPositionMs)
                } ?: state.playerPositionMs,
                isPlaying = state.isPlaying,
                // Canvas tap/drag on the words: select ONLY. The tap
                // itself opens the inline keyboard in
                // AnimatedTextOverlayView (CapCut flow); opening
                // the big Text panel here covered the video and
                // blocked drag/pinch/rotate. Panel entry stays on
                // the Text toolbar + timeline layer tap.
                onSelectTextOverlay = { id -> vm.selectTextOverlay(id) },
                // On-canvas text box: drag/pinch/corner/rotate write the
                // effective transform live (persist=false) and persist
                // once on release; words edit inline on the canvas.
                onTransformTextOverlay = { id, x, y, scale, rotation, persist ->
                    textOwner?.id?.let { clipId ->
                        vm.transformTextOverlayAtPlayhead(
                            clipId, id, x, y, scale, rotation, persist
                        )
                    }
                },
                onTextOverlayTextChange = { id, text ->
                    textOwner?.id?.let { clipId -> vm.commitTextOverlayText(clipId, id, text) }
                },
                onDeleteTextOverlay = { id ->
                    textOwner?.id?.let { clipId -> vm.removeTextOverlay(clipId, id) }
                },
                // Sticker canvas editing (feature/sticker-library)
                selectedStickerId = state.selectedStickerId,
                onSelectSticker = { vm.selectSticker(it) },
                onMoveSticker = { id, dx, dy, persist -> vm.moveSticker(id, dx, dy, persist) },
                onScaleSticker = { id, scale, persist -> vm.setStickerSizeScale(id, scale, persist) },
                onRotateSticker = { id, dDeg, persist -> vm.rotateSticker(id, dDeg, persist) },
                onStickerGestureEnd = { id -> vm.updateSticker(id) { it } },
                onRemoveSticker = { vm.removeSticker(it) },
                onCropSticker = { id, l, t, r, b -> vm.setStickerCrop(id, l, t, r, b) },
                onCutoutSticker = { id, shape -> vm.setStickerCutout(id, shape) },
                stickerCropTargetId = state.stickerCropTargetId,
                onStickerCropTargetChange = { vm.setStickerCropTarget(it) },
                trackingPickMode = motionTrackingState.isPicking && index == 0,
                onTrackingTap = { x, y ->
                    vm.onMotionTrackingTap(
                        com.apexstudio.app.domain.model.timeline.XY(x, y)
                    )
                },
                modifier = Modifier.fillMaxSize(),
                stickerTimeMsById = stickerTimeMsById
            )
            }
            SignaturePreviewOverlay(
                signature = state.project?.signature,
                modifier = Modifier.fillMaxSize(),
                onTap = { vm.openSignaturePanel() }
            )
            // Export parity: the ApexStudio corner watermark that the export
            // engine bakes in is visible in the live editor preview too.
            // Default copy is "ApexStudio" (see APEX_WATERMARK_DEFAULT_TEXT).
            if (exportState.settings.apexWatermarkEnabled) {
                com.apexstudio.app.ui.screens.export.ApexWatermarkPreviewOverlay(Modifier.fillMaxSize())
            }
            // User watermark layer (Watermark tool): live preview matches export.
            UserWatermarkPreviewOverlay(state = state, modifier = Modifier.fillMaxSize())
        }

        when {
            mediaImportProgress.message.isNotBlank() -> PreviewProcessingOverlay(
                title = "Video nahi mili",
                status = mediaImportProgress.message,
                progress = null,
                onCancel = onCancelMediaImport,
            )
            mediaImportProgress.running -> PreviewProcessingOverlay(
                title = "Preparing your media",
                status = mediaImportProgress.text + if (mediaImportProgress.elapsedMs >= 1_000L) {
                    " · ${mediaImportProgress.elapsedMs / 1_000L}s"
                } else "",
                progress = mediaImportProgress.total.takeIf { it > 0 }?.let { total ->
                    mediaImportProgress.completed.toFloat() / total
                }?.takeIf { mediaImportProgress.completed > 0 },
                onCancel = onCancelMediaImport,
            )
            videoUpscaleProgress.processing -> PreviewProcessingOverlay(
                title = "Enhancing video",
                status = videoUpscaleProgress.message.ifBlank { "Preparing your video" },
                progress = videoUpscaleProgress.progress01,
                onCancel = vm::cancelExistingVideoUpscale,
            )
            motionTrackingState.isRunning -> PreviewProcessingOverlay(
                title = "Tracking object",
                status = "Following the tapped object through the clip",
                progress = motionTrackingState.progress,
                onCancel = vm::cancelMotionTracking,
            )
            faceReviewProgress.isRunning -> PreviewProcessingOverlay(
                title = "Finding face framing suggestions",
                status = "Reviewing video frames",
                progress = faceReviewProgress.progress,
                onCancel = vm::cancelLocalFaceTrackReview,
            )
            localAnalysisProgress.isRunning -> PreviewProcessingOverlay(
                title = "Finding edit suggestions",
                status = "Reviewing video",
                progress = localAnalysisProgress.progress,
                onCancel = vm::cancelLocalAnalysis,
            )
        }

        if (motionTrackingState.status == com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus.DONE ||
            motionTrackingState.status == com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus.OBJECT_LOST ||
            motionTrackingState.status == com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus.FAILED
        ) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { vm.dismissMotionTrackingMessage() },
                title = {
                    androidx.compose.material3.Text(
                        when (motionTrackingState.status) {
                            com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus.DONE -> "Tracking complete"
                            com.apexstudio.app.presentation.viewmodel.MotionTrackingStatus.OBJECT_LOST -> "Object lost"
                            else -> "Tracking"
                        }
                    )
                },
                text = { androidx.compose.material3.Text(motionTrackingState.message) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { vm.dismissMotionTrackingMessage() }) {
                        androidx.compose.material3.Text("OK")
                    }
                }
            )
        }

        val activeTrayStickers = stickers.filter {
            it.isActiveAt(stickerTimeMsById[it.id] ?: state.currentTimeMs)
        }
        var stickerTrayDismissed by remember(state.project?.id, state.selectedStickerId, stickers.map { it.id }) {
            mutableStateOf(false)
        }
        // Single-sticker projects: the tray thumb + black X over the
        // preview reads as the sticker itself trapped in a small dark
        // box and overlaps the selection (Prince, 16 Dec). It only
        // earns its place switching between 2+ stickers, and never
        // while the Sticker Library sheet is open.
        if (!isFullscreenPreview && !stickerTrayDismissed &&
            activeTrayStickers.size > 1 && !state.stickerPanelOpen
        ) {
            ProjectStickerQuickTray(
                stickers = activeTrayStickers,
                selectedStickerId = state.selectedStickerId,
                onSelectSticker = { vm.selectSticker(it) },
                onClose = { stickerTrayDismissed = true },
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)
            )
        }

        if (isFullscreenPreview) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
                    .clickable(onClick = onFullscreenToggle, role = Role.Button)
                    .semantics { contentDescription = "Exit fullscreen preview" }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
            ) {
                Text(
                    text = "Exit fullscreen",
                    color = ApexPalette.TextPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        }
        // Move & size box: MANUAL only (Prince, 12 Dec 2026 — box auto
        // nahi banna chahiye, user choice). Rendered LAST in the stage
        // so no wording/sticker/player layer can eat its touches, and
        // it works playing or paused, main/photo/overlay alike.
        val transformBoxClip = resolveEditorSelectionClip(
            state.project?.clips.orEmpty(), state.selectedClipId
        )
        if (showTransformBox && transformBoxClip != null &&
            transformBoxClip.type in setOf(ClipType.VIDEO, ClipType.IMAGE, ClipType.OVERLAY) &&
            state.project?.clips?.isNotEmpty() == true
        ) {
          PreviewContentCanvas(
            mediaAspectRatio = previewStageAspectRatio,
            isCoverMode = false,
            modifier = Modifier.fillMaxSize()
          ) {
            // Functional 10-dot box (Prince 12 Dec: box centre par tha
            // lekin ungli se move/set nahi hota tha). Drag inside =
            // move, corner/edge dots = size, upar wala dot = ghumao.
            // Overlay clips write pip layout; main clips write the
            // keyframe transform at the playhead.
            val boxClip = transformBoxClip
            if (boxClip.type == ClipType.OVERLAY) {
                InteractiveSelectionBox(
                    centerX = boxClip.pipX,
                    centerY = boxClip.pipY,
                    widthFraction = boxClip.pipScale,
                    aspect = boxClip.overlayAspect.coerceIn(0.2f, 5f),
                    rotationDeg = boxClip.pipRotationDeg,
                    label = boxClip.name,
                    onTransform = { x, y, scale, rotation ->
                        vm.setOverlayLayout(boxClip.id, x, y, scale, rotation)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                val transform = boxClip.keyframes.interpolateAt(state.playerPositionMs)
                InteractiveSelectionBox(
                    centerX = 0.5f + transform.translateX * 0.5f,
                    centerY = 0.5f + transform.translateY * 0.5f,
                    widthFraction = (transform.scale * 0.92f).coerceIn(0.1f, 1.5f),
                    aspect = previewStageAspectRatio.coerceIn(0.2f, 5f),
                    rotationDeg = transform.rotationDeg,
                    label = boxClip.name,
                    onTransform = { x, y, scale, rotation ->
                        // Grabbing the box pauses playback so every drag
                        // event writes the SAME frame's keyframe instead
                        // of smearing keyframes across advancing time.
                        if (state.isPlaying) vm.setPlaying(false)
                        val playhead = vm.livePlayheadMs()
                        vm.upsertFrameKeyframeParam(
                            boxClip.id, playhead,
                            com.apexstudio.app.domain.model.KeyframeParam.TRANSLATE_X,
                            ((x - 0.5f) * 2f).coerceIn(-1f, 1f)
                        )
                        vm.upsertFrameKeyframeParam(
                            boxClip.id, playhead,
                            com.apexstudio.app.domain.model.KeyframeParam.TRANSLATE_Y,
                            ((y - 0.5f) * 2f).coerceIn(-1f, 1f)
                        )
                        vm.upsertFrameKeyframeParam(
                            boxClip.id, playhead,
                            com.apexstudio.app.domain.model.KeyframeParam.SCALE,
                            (scale / 0.92f).coerceIn(0.1f, 4f)
                        )
                        vm.upsertFrameKeyframeParam(
                            boxClip.id, playhead,
                            com.apexstudio.app.domain.model.KeyframeParam.ROTATION,
                            rotation
                        )
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
          }
        }

        // AI Auto Edit 9:16 safe-zone guide (guide only, never exported).
        if (state.autoEdit.showSafeZoneGuide) {
            PreviewContentCanvas(
                mediaAspectRatio = previewStageAspectRatio,
                isCoverMode = false,
                modifier = Modifier.fillMaxSize()
            ) {
                ReelsSafeZoneGuideCanvas(
                    platform = state.autoEdit.safeZonePlatform,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Move & size toggle moved to bottom options next to Text
        // (Prince, 12 Dec 2026) - never auto-shown on the preview.
        }
    }
}

/**
* Transport row + timeline track area.
 * ColumnScope extension so the weight(1f) layout behaves exactly as before
 * extraction.
 */
@Composable
fun androidx.compose.foundation.layout.ColumnScope.EditorTransportSection(
    state: EditorState,
    vm: EditorViewModel,
    seekPlayerAndState: (Long) -> Unit,
    onOpenAddMediaMenu: (ClipType) -> Unit,
    isTimelineFocusMode: Boolean = false,
    onTimelineFocusModeChange: (Boolean) -> Unit = {},
    compactLandscape: Boolean = false,
    isFullscreenPreview: Boolean = false,
    horizontalProjectLayout: Boolean = false,
    timelinePaneResized: Boolean = false,
    fillTimelineViewport: Boolean = false,
    onScrubActiveChange: (Boolean) -> Unit = {},
    // Premium chrome supplies its own transport row; the timeline below
    // must still render, so only the classic playback bar is optional.
    showPlaybackBar: Boolean = true,
) {
    val context = LocalContext.current
    // Frame-step buttons follow the Settings toggle (default on).
    val videoSettingsPrefs by remember(context) {
        SettingsPreferences.videoSettings(context)
    }.collectAsState(initial = VideoSettingsPrefs())
    // Compact transport frees vertical room for the layered timeline.
    // Existing edit and playback handlers remain the source of truth.
    val livePlayheadMs = vm.livePlayheadMs()
    val project = state.project
    val selectedTextPair = state.selectedTextOverlayId?.let { tid ->
        project?.clips?.firstNotNullOfOrNull { clip ->
            clip.textOverlays.firstOrNull { it.id == tid }?.let { ov -> clip to ov }
        }
    }
    val selectedSticker = state.selectedStickerId?.let { sid ->
        project?.stickers?.firstOrNull { it.id == sid }
    }
    val keyframeTarget = selectedVideoKeyframeTarget(state, livePlayheadMs)
    val kfClip = keyframeTarget?.takeIf { it.canEdit }?.clip
    val hasKeyframeAtPlayhead = hasKeyframeAtPlayheadForSelection(state, livePlayheadMs)
    val canEditAnyKeyframe = selectedTextPair != null || selectedSticker != null || keyframeTarget?.canEdit == true

    if (!compactLandscape && showPlaybackBar) {
    PlaybackControlBar(
        isPlaying = state.isPlaying,
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        hasKeyframeAtPlayhead = hasKeyframeAtPlayhead,
        canEditKeyframe = canEditAnyKeyframe,
        onTogglePlay = { vm.togglePlay() },
        onUndo = { vm.undo() },
        onRedo = { vm.redo() },
        onToggleKeyframe = { vm.toggleKeyframeAtPlayheadForSelection() },
        onOpenKeyframePanel = { vm.openKeyframeAnimationPanel() },
        onFullscreenToggle = { vm.toggleFullscreenPreview() },
        currentTimeMs = state.playerPositionMs,
        durationMs = state.durationMs,
        canNavigate = state.durationMs > 0L,
        onPrevious = {
            seekPlayerAndState(editorClipBoundary(state.project?.clips.orEmpty(), vm.playerPositionFlow.value, state.durationMs, false))
        },
        onNext = {
            seekPlayerAndState(editorClipBoundary(state.project?.clips.orEmpty(), vm.playerPositionFlow.value, state.durationMs, true))
        },
        showInlineKeyframe = keyframeTarget != null || selectedTextPair != null || selectedSticker != null,
        keyframeUnavailableDescription = "Move the playhead inside the selected clip to add a keyframe",
        fps = state.project?.fps?.takeIf { it > 0 } ?: 60,
        showFrameStepButtons = videoSettingsPrefs.showFrameStepButtons,
        onStepFrame = { forward ->
            vm.stepFrame(forward)
            seekPlayerAndState(vm.livePlayheadMs())
        }
    )
    }

    // The keyframe toggle occupies the existing fixed-height playback row;
    // Animation stays in selected-clip tools, without a variable-height
    // property strip that would shift the preview or timeline.
    val compactPhoneTimeline = !compactLandscape &&
        !isTimelineFocusMode && !timelinePaneResized
    val compactTimelineHostHeight = if (isTimelineFocusMode || fillTimelineViewport) null else {
        // Keep the empty grouped V2 add row within the existing host slack; reserve a new row only once populated.
        compactTimelineHeight(state, compactWaveform = compactPhoneTimeline) +
            (if (compactLandscape) EditorLayoutMetrics.TimelineLayerControlsHeight else EditorLayoutMetrics.TimelineHostExtraHeight) + 2.dp
    }
    CenteredTimelineWorkspace(
        layoutWeight = if (fillTimelineViewport) 1f else timelineTrackLayoutWeight(isTimelineFocusMode),
        compactHeight = compactTimelineHostHeight
    ) {
        if (compactLandscape && !horizontalProjectLayout) {
            Row(
                Modifier.fillMaxWidth().height(44.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LandscapeTimelineControls(state, vm, seekPlayerAndState, Modifier.weight(1f))
                Row(
                    modifier = Modifier.height(34.dp)
                        .clickable(role = Role.Button) { onTimelineFocusModeChange(!isTimelineFocusMode) }
                        .semantics {
                            contentDescription = if (isTimelineFocusMode) {
                                "Restore preview and normal timeline layout"
                            } else {
                                "Expand timeline to full height"
                            }
                        }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(if (isTimelineFocusMode) "Show preview" else "Timeline", fontSize = 11.sp, color = ApexPalette.TextSecondary)
                    Icon(if (isTimelineFocusMode) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null,
                        tint = ApexPalette.TextSecondary, modifier = Modifier.padding(start = 2.dp).size(14.dp))
                }
            }
        }


    // The timeline area is just the timeline: the Adjust chips row
    // and the duplicate tool rows were removed (their functions live
    // in the bottom bars — see ContextualBottomToolbar). The timeline
    // gets all the vertical space they used to take.

    TimelineTrackArea(
        state = state,
        compactTimeline = compactPhoneTimeline,
        showLayerControls = !(compactLandscape && !horizontalProjectLayout),
        focused = isTimelineFocusMode,
        onToggleFocus = { onTimelineFocusModeChange(!isTimelineFocusMode) },
        onToggleRippleEditing = { vm.toggleRippleEditing() },
        onMarkerTap = { id -> vm.openMarkerDialog(id, isNew = false) },
        onRulerLongPress = { timeMs ->
            // Land the playhead where the user pressed, then add there.
            seekPlayerAndState(timeMs)
            vm.addMarkerAtTime(timeMs)
        },
        onOpenMarkerList = { vm.setMarkerListVisible(true) },
        onScrub = { targetMs ->
            val snapped = vm.findMagneticSnapPoint(targetMs)
            seekPlayerAndState(snapped)
        },
        onScrubActiveChange = onScrubActiveChange,
        onSelectClip = { id ->
            // T2a (PH-11 / Invariant 3): selection NEVER seeks. Tapping a
            // clip only selects it — the playhead and preview stay put.
            // Explicit seeks survive only for keyframe-diamond taps and
            // marker taps.
            vm.selectClip(id)
        },
        // Tapping empty timeline space clears the selection (hides the
        // clip action bar again).
        onDeselect = { vm.clearSelection() },
        onAddMedia = onOpenAddMediaMenu,
        onAddText = { vm.openTextPanel() },
        onToggleMuteClip = {
            vm.setMuteOriginalVideo(!(state.project?.originalVideoMuted ?: false))
        },
        onOpenCover = { vm.openCoverPanel() },
        onSplitClip = { clipId, atMs -> vm.splitClip(clipId, atMs) },
        onDuplicateClip = { clipId -> vm.duplicateClip(clipId) },
        onDeleteClip = { clipId -> vm.deleteClip(clipId) },
        onDeleteClips = { ids -> vm.deleteClips(ids) },
        onDuplicateSelectedClips = { vm.duplicateSelectedClips() },
        onGroupSelectedClips = { vm.groupSelectedClips() },
        onNestSelectedClips = { vm.nestSelectedClips() },
        onAutoCutSelected = {
            if (!vm.autoCutSelectedClips()) {
                android.widget.Toast.makeText(
                    context,
                    "AutoCut couldn't fit the selected clips to beats after the current sequence.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        },
        onApplySpeedToSelectedClips = { speed -> vm.applySpeedToSelectedClips(speed) },
        onApplyFilterToSelectedClips = { config -> vm.applyFilterToSelectedClips(config) },
        onApplyLutToSelectedClips = { profileId, intensity -> vm.applyLutToSelectedClips(profileId, intensity) },
        onToggleMultiSelect = { vm.toggleMultiSelectMode() },
        onToggleSelectedClip = { id -> vm.toggleSelectedClip(id) },
        onClearMultiSelection = { vm.clearMultiSelection() },
        onReorderClips = { orderedIds -> vm.reorderMainVideoClips(orderedIds) },
        onSetClipOffset = { clipId, offsetMs -> vm.setClipTimelineOffset(clipId, offsetMs) },
        onTrimClip = { clipId, startMs, endMs -> vm.trimClip(clipId, startMs, endMs) },
        onToggleKeyframeAtPlayhead = { clipId -> vm.toggleKeyframeAtPlayheadFor(clipId) },
        onMoveKeyframe = { clipId, kfId, newTimeMs -> vm.moveKeyframe(clipId, kfId, newTimeMs) },
        onSelectKeyframe = { clipId, timeMs ->
            seekPlayerAndState(timeMs)
            vm.openKeyframeCurveEditor(clipId, timeMs)
        },
        onToggleTextKeyframeAtPlayhead = { clipId, overlayId ->
            vm.toggleTextKeyframeAtPlayhead(clipId, overlayId)
        },
        onMoveTextKeyframe = { clipId, overlayId, kfId, newTimeMs ->
            vm.moveTextKeyframe(clipId, overlayId, kfId, newTimeMs)
        },
        onToggleStickerKeyframeAtPlayhead = { stickerId ->
            vm.toggleStickerKeyframeAtPlayhead(stickerId)
        },
        onMoveStickerKeyframe = { stickerId, kfId, newTimeMs ->
            vm.moveStickerKeyframe(stickerId, kfId, newTimeMs)
        },
        onToggleClipStickerKeyframeAtPlayhead = { ownerClipId, stickerId ->
            vm.toggleClipStickerKeyframeAtPlayhead(ownerClipId, stickerId)
        },
        onMoveClipStickerKeyframe = { ownerClipId, stickerId, kfId, projectTimeMs ->
            vm.moveClipStickerKeyframe(ownerClipId, stickerId, kfId, projectTimeMs)
        },
        onToggleTextMaskKeyframeAtPlayhead = { clipId, overlayId ->
            vm.toggleTextMaskKeyframeAtPlayhead(clipId, overlayId)
        },
        onMoveTextMaskKeyframe = { clipId, overlayId, kfId, newTimeMs ->
            vm.moveTextMaskKeyframe(clipId, overlayId, kfId, newTimeMs)
        },
        onSetZoom = { zoom -> vm.setTimelineZoom(zoom) },
        onAddAdjustmentLayer = { vm.addAdjustmentLayer() },
        onSelectAdjustmentLayer = { id -> vm.selectAdjustmentLayer(id) },
        onMoveAdjustmentLayer = { id, offsetMs -> vm.moveAdjustmentLayer(id, offsetMs) },
        onTrimAdjustmentLayer = { id, offsetMs, durationMs -> vm.setAdjustmentLayerRange(id, offsetMs, durationMs) },
        onSelectDashMagnifier = { clipId, effectIndex ->
            vm.selectDashMagnifier(clipId, effectIndex)
        },
        onMoveDashMagnifier = { clipId, effectIndex, deltaSourceMs ->
            vm.moveDashMagnifier(clipId, effectIndex, deltaSourceMs)
        },
        onTrimDashMagnifier = { clipId, effectIndex, startMs, endMs ->
            vm.trimDashMagnifier(clipId, effectIndex, startMs, endMs)
        },
        playerPositionFlow = vm.playerPositionFlow,
        onOpenSpeed = { vm.openSpeedPanel() },
        onOpenTrim = { vm.openTrimPanel() },
        onOpenFx = { vm.openFxPanel() },
        onOpenFilter = { vm.openFilterPanel() },
        onOpenAdjust = { vm.openAdjustmentsPanel() },
        onSelectTextOverlay = { ownerId, overlayId ->
            // Tap-to-edit (Prince, 14 Dec 2026): timeline text/banner
            // layer tap par edit panel khule, sirf select nahi.
            vm.selectClip(ownerId)
            vm.openTextOverlayEditor(overlayId)
        },
        onReorderTextOverlay = { ownerId, overlayId, direction ->
            vm.reorderTextOverlay(ownerId, overlayId, direction)
        },
        onDragSelectTextOverlay = { ownerId, overlayId ->
            vm.selectClip(ownerId)
            vm.selectTextOverlay(overlayId)
        },
        onSetTextOverlayRange = { ownerId, overlayId, start, end ->
            vm.updateTextOverlayProjectRange(overlayId, start, end, ownerClipId = ownerId)
        },
        onSetStickerRange = { id, start, end -> vm.setStickerPropertyRange(id, start, end) },
        onSetClipStickerRange = { ownerClipId, id, start, end ->
            vm.setClipStickerPropertyRange(ownerClipId, id, start, end)
        },
        // Editing-assist modes use the current project timeline.
        onToggleMagneticSnapping = { vm.toggleMagneticSnapping() },
        onToggleSnapToBeat = { vm.toggleSnapToBeat() },
        onSelectSticker = { vm.selectSticker(it) },
        // Round-2: the FX lane's clear-all "x" chip is gone; clearing
        // lives in the panels (FX/Filters "Original", Adjust reset).
        onOpenClipTransition = { fromId, toId ->
            vm.openTransitionPicker(fromId, toId)
        },
        onSelectAudioTrack = { vm.selectAudioTrack(it) },
        onMoveAudioTrack = { id, start -> vm.moveAudioTrack(id, start) },
        onTrimAudioTrack = { id, sourceStart, sourceEnd, timelineStart ->
            vm.trimAudioTrackPlacement(id, sourceStart, sourceEnd, timelineStart)
        },
        modifier = Modifier
            .fillMaxWidth()
            .weight(1f)
    )
    }

}

/* ================= Phase 3 overlays ================= */

/** Edit Pack bottom-sheet overlay (20 presets). */
@Composable
fun EditPackPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onOpenTimeActions: () -> Unit = {},
) {
    if (!state.editPackPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closeEditPackPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            // The ACTUAL selected clip — never a silent fallback to the
            // first clip. With no selection the panel disables its
            // presets and says so: its header promises "applies to the
            // selected clip", so it must not apply to anything else.
            val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
            val clipId = selectedClip?.id
            // Stable callbacks (remembered on clipId) so the panel skips
            // recomposition on every 33ms playback tick — the old inline
            // lambdas were new instances each tick, dragging the whole
            // preset grid into the playback recomposition storm.
            val onApplySpeedRamp: (String, Float, Float, Float?) -> Unit = remember(clipId) {
                { _, start, end, fixed -> clipId?.let { vm.applyEditPackSpeed(it, start, end, fixed) } }
            }
            val onApplyFreeze: (String) -> Unit = remember(clipId) {
                { presetId ->
                    if (clipId != null) {
                        // True freeze at the live playhead; each preset's
                        // hold_duration is honored (frz_flash 1.5s,
                        // frz_dramatic 3s, everything else the 2s default).
                        val durationMs = when (presetId) {
                            "frz_flash" -> 1_500L
                            "frz_dramatic" -> 3_000L
                            else -> com.apexstudio.app.domain.model.FreezeFrameDefaults.DEFAULT_DURATION_MS
                        }
                        vm.freezeFrameAtPlayhead(durationMs)
                    }
                }
            }
            val onApplySplitScreen: (String, SplitLayout) -> Unit = remember(clipId) {
                { _, layout -> clipId?.let { vm.applyEditPackSplit(it, layout) } }
            }
            val onApplyZoom: (String, Boolean) -> Unit = remember(clipId) {
                { _, zoomIn -> clipId?.let { vm.applyEditPackZoom(it, zoomIn) } }
            }
            val onOpenTimeActionsForClip: () -> Unit = remember(clipId, onOpenTimeActions) {
                { if (clipId != null) onOpenTimeActions() }
            }
            val onClose: () -> Unit = remember { { vm.closeEditPackPanel() } }
            EditPackPanel(
                selectedClipName = selectedClip?.name,
                onApplySpeedRamp = onApplySpeedRamp,
                onApplyFreeze = onApplyFreeze,
                onApplySplitScreen = onApplySplitScreen,
                onApplyZoom = onApplyZoom,
                onClose = onClose,
                onOpenTimeActions = onOpenTimeActionsForClip,
                freezeInProgress = state.freezeFrameInProgress,
                freezeMessage = state.freezeFrameMessage,
                onProTool = { tool ->
                    vm.closeEditPackPanel()
                    when (tool) {
                        "keyframes" -> clipId?.let { vm.openKeyframeCurveEditor(it, state.currentTimeMs) }
                        "speed" -> vm.openSpeedPanel()
                        "freeze" -> vm.freezeFrameAtPlayhead()
                        "reverse" -> if (clipId != null) onOpenTimeActions()
                        "stabilise" -> vm.openGpuFilterPanel()
                        "camera_tracking" -> vm.openCameraTrackingPanelTopLevel()
                        "tracking" -> vm.openPinSwayPanelTopLevel()
                        "slice" -> vm.openSliceRevealPanelTopLevel()
                        "mask" -> vm.openMaskPanelTopLevel()
                        "chroma" -> vm.openChromaKeyPanel()
                        "colour" -> vm.openColourPanel(0)
                        "effects" -> vm.openFxPanel()
                        "ducking", "mixer", "beats" -> vm.openAudioMixer()
                        "fades" -> vm.openAudioFadeSheet()
                    }
                },
            )
        }
    }
}

/** Adjust Pack bottom-sheet overlay (30 presets + sliders). */
@Composable
fun AdjustPackPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.adjustPackPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeAdjustPackPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            AdjustPackPanel(
                adjustments = state.adjustments,
                onApplyPreset = { vm.applyAdjustPackPreset(it) },
                onUpdate = { vm.updateAdjustments(it) },
                onReset = { vm.resetAdjustments() },
                onClose = { vm.closeAdjustPackPanel() }
            )
        }
    }
}

/** Color Scopes bottom-sheet overlay. */
@Composable
fun ColorScopesPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.colorScopesPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeColorScopesPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            ColorScopesPanel(
                previewBitmap = state.gpuFilterPreviewBitmap,
                onApplyRecovery = { vm.applyAdjustPackPreset(it) },
                onClose = { vm.closeColorScopesPanel() }
            )
        }
    }
}

/** BG Remover bottom-sheet overlay. */
@Composable
fun BgRemoverPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.bgRemoverPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeBgRemoverPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            BackgroundToolsLauncherPanel(
                onOpenAiBackground = {
                    vm.closeBgRemoverPanel()
                    vm.openBackgroundPanel()
                },
                onOpenBackgroundRemoval = {
                    vm.closeBgRemoverPanel()
                    vm.openBackgroundRemovalPanel()
                },
                onOpenChromaWallpaper = {
                    vm.closeBgRemoverPanel()
                    vm.openChromaKeyPanel()
                },
                onClose = { vm.closeBgRemoverPanel() }
            )
        }
    }
}

/** Background Removal (preview matte) bottom-sheet overlay. */
@Composable
fun BackgroundRemovalPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.backgroundRemovalPanelOpen) return
    // Exact selection match, like the Background replace overlay:
    // never act on a clip the user did not choose.
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeBackgroundRemovalPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            BackgroundRemovalPanel(
                clip = selectedClip,
                previewError = state.backgroundRemovalPreviewError,
                onToggle = { enabled ->
                    val clipId = selectedClip?.id ?: return@BackgroundRemovalPanel
                    vm.setBackgroundRemovalEnabled(clipId, enabled)
                },
                onFeatherChange = { featherPx ->
                    val clipId = selectedClip?.id ?: return@BackgroundRemovalPanel
                    vm.setBackgroundRemovalFeather(clipId, featherPx)
                },
                onSpillSuppressionChange = { spillSuppression ->
                    val clipId = selectedClip?.id ?: return@BackgroundRemovalPanel
                    vm.setBackgroundRemovalSpillSuppression(clipId, spillSuppression)
                },
                onClose = { vm.closeBackgroundRemovalPanel() }
            )
        }
    }
}

/** Auto Clip bottom-sheet overlay. */
@Composable
fun AutoClipPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onOpenMusicForMood: (String) -> Unit
) {
    if (!state.autoClipPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeAutoClipPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            AutoClipPanel(
                clips = state.project?.clips ?: emptyList(),
                onApplyPlan = { plan ->
                    vm.applyAutoClipPlan(plan)
                    vm.closeAutoClipPanel()
                },
                onApplyPlanWithMusic = { plan ->
                    vm.applyAutoClipPlan(plan)
                    vm.closeAutoClipPanel()
                    onOpenMusicForMood(plan.style.musicMood)
                },
                onClose = { vm.closeAutoClipPanel() }
            )
        }
    }
}

/** Music Library bottom-sheet overlay. */
@Composable
fun MusicLibraryPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    initialMood: String?,
    onAddTrack: (String, String, Long) -> Unit
) {
    if (!state.musicLibraryPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeMusicLibraryPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            MusicLibraryPanel(
                onAddTrack = { title, path, dur ->
                    onAddTrack(title, path, dur)
                    vm.closeMusicLibraryPanel()
                },
                onClose = { vm.closeMusicLibraryPanel() },
                initialMood = initialMood
            )
        }
    }
}

/** Built-in procedural SFX browser bottom-sheet overlay. */
@Composable
fun SfxLibraryPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onAddEffect: (com.apexstudio.app.data.audio.sfx.SfxEffect, String, Long, Float) -> Unit
) {
    if (!state.sfxLibraryPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeSfxLibraryPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Consume taps inside the sheet so they do not reach the dismissing backdrop.
        Box(modifier = Modifier.fillMaxWidth().clickable { }) {
            SfxLibraryPanel(
                onAddEffect = { effect, path, durationMs, intensity ->
                    onAddEffect(effect, path, durationMs, intensity)
                    vm.closeSfxLibraryPanel()
                },
                onClose = { vm.closeSfxLibraryPanel() }
            )
        }
    }
}

/** History & Drafts bottom-sheet overlay. */
@Composable
fun HistoryDraftsPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    projects: List<com.apexstudio.app.domain.model.Project>
) {
    if (!state.historyDraftsPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeHistoryDraftsPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            HistoryDraftsPanel(
                projects = projects,
                currentTab = state.historyDraftsTab,
                onTabChange = { vm.setHistoryDraftsTab(it) },
                lastAutoSaveMs = state.lastAutoSaveMs,
                onOpenProject = { project ->
                    vm.openSavedProject(project)
                    vm.closeHistoryDraftsPanel()
                },
                onDeleteProject = { id -> vm.deleteSavedProject(id) },
                onSaveDraft = { vm.saveDraft() },
                onClose = { vm.closeHistoryDraftsPanel() }
            )
        }
    }
}

/** Background replace bottom-sheet overlay (PR-G). */
@Composable
fun BackgroundReplacePanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onPickBackgroundImage: () -> Unit
) {
    if (!state.backgroundPanelOpen) return
    val bgUi by vm.backgroundUi.collectAsState()
    // Exact match only (Kilo review): falling back to the first clip
    // when nothing is selected would apply the treatment to a clip
    // the user never chose. Null → the panel says "select a clip".
    val selectedClip = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .clickable { vm.closeBackgroundPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            BackgroundReplacePanel(
                clip = selectedClip,
                ui = bgUi,
                onApply = { settings ->
                    val clipId = selectedClip?.id ?: return@BackgroundReplacePanel
                    vm.applyBackgroundReplace(clipId, settings)
                },
                onRestoreOriginal = {
                    val clipId = selectedClip?.id ?: return@BackgroundReplacePanel
                    vm.restoreOriginalBackground(clipId)
                },
                onCancel = { vm.cancelBackgroundReplace() },
                onPickImage = onPickBackgroundImage,
                onOpenChromaKey = {
                    vm.closeBackgroundPanel()
                    vm.openChromaKeyPanel()
                },
                onClose = { vm.closeBackgroundPanel() }
            )
        }
    }
}

/** Drawing-tool sheet host; state and persistence remain owned by EditorViewModel. */
@Composable
fun VideoDrawingToolsOverlay(
    isOpen: Boolean,
    tool: com.apexstudio.app.domain.model.VideoDrawingTool,
    colorArgb: Long,
    brushWidth: Float,
    strokeCount: Int,
    onToolChange: (com.apexstudio.app.domain.model.VideoDrawingTool) -> Unit,
    onColorChange: (Long) -> Unit,
    onBrushWidthChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit
) {
    if (!isOpen) return
    VideoDrawingControlsSheet(
        tool = tool,
        colorArgb = colorArgb,
        brushWidth = brushWidth,
        strokeCount = strokeCount,
        onToolChange = onToolChange,
        onColorChange = onColorChange,
        onBrushWidthChange = onBrushWidthChange,
        onUndo = onUndo,
        onClear = onClear,
        onClose = onClose
    )
}

/**
 * Compound clips (flatten-on-nest): while a nest render runs, shows its
 * progress with a Cancel action; afterwards shows the result/rejection
 * message until dismissed. Rendering is flatten-only in v1 — a nested
 * clip is an ordinary clip and cannot be re-opened as a sub-timeline.
 */
@Composable
fun NestProgressOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.nestInProgress && state.nestMessage == null) return
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .padding(24.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ApexPalette.DialogSurface)
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (state.nestInProgress) {
                Text("Nesting clips…", color = ApexPalette.TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    "Rendering the selected span into one clip. This flattens the clips — the nested clip cannot be re-opened for editing.",
                    color = ApexPalette.TextSecondary, fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(12.dp))
                LinearProgressIndicator(progress = { state.nestProgress }, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { vm.cancelNest() }) {
                    Text("Cancel", color = ApexPalette.Accent)
                }
            } else {
                Text(state.nestMessage ?: "", color = ApexPalette.TextPrimary, fontSize = 13.sp)
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = { vm.clearNestMessage() }) {
                    Text("OK", color = ApexPalette.Accent)
                }
            }
        }
    }
}


/** Magic Studio bottom-sheet overlay (Real HDR, pixel-clean denoise, 14 grades, 120fps target). */
@Composable
fun MagicPanelOverlay(
    state: EditorState,
    vm: EditorViewModel
) {
    if (!state.magicPanelOpen) return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val designFlow = remember(context) { SettingsPreferences.magicStudioDesign(context) }
    val design by designFlow.collectAsState(initial = com.apexstudio.app.data.magic.MagicStudioDesign.TABLE)
    var sheetHeight by remember { mutableStateOf(520f) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.12f))
            .clickable { vm.closeMagicPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    modifier = Modifier
                        .width(40.dp)
                        .height(20.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures { _, dragAmount ->
                                sheetHeight = (sheetHeight - dragAmount).coerceIn(260f, 700f)
                            }
                        }
                        .testTag("magic_drag_handle"),
                    contentAlignment = Alignment.Center
                ) {
                    Box(Modifier.width(40.dp).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color.White.copy(alpha = 0.4f)))
                }
                MagicPanel(
                config = state.magicConfig,
                compareMode = state.magicCompareMode,
                design = design,
                onDesignChange = { newDesign ->
                    scope.launch { SettingsPreferences.setMagicStudioDesign(context, newDesign) }
                },
                onSelectPreset = { vm.applyMagicPreset(it) },
                onUpdateConfig = { vm.updateMagicConfigPreview(it) },
                onUpdateConfigFinished = { vm.updateMagicConfig(it) },
                onSelectTargetFps = { vm.setMagicTargetFps(it) },
                onToggleCompare = { vm.toggleMagicCompare() },
                onReset = { vm.resetMagicConfig() },
                onClose = { vm.closeMagicPanel() }
            )
            }
        }
    }
}
