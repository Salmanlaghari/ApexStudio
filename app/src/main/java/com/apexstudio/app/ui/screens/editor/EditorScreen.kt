package com.apexstudio.app.ui.screens.editor

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.apexstudio.app.BuildConfig
import com.apexstudio.app.data.crashlog.CrashMarker
import com.apexstudio.app.data.aireport.resolveAiContentReportTarget
import com.apexstudio.app.data.color.isProjectColorGradeTarget
import com.apexstudio.app.data.color.projectColorGradeEffectsByClipId
import com.apexstudio.app.data.color.safeProjectColorStudioPreviewEffects
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.data.export.toProjectExportAdjustments
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.media.MediaUriResolver
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import com.apexstudio.app.ui.screens.picker.CapCutMediaPickerDialog
import com.apexstudio.app.data.picker.PreviewStartupLatency
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.domain.model.resolveMaskAt
import com.apexstudio.app.domain.model.toVideoAdjustments
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.state.ProjectSaveStatus
import com.apexstudio.app.presentation.viewmodel.*
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.closeSadSongModal
import com.apexstudio.app.ui.screens.editor.premium.PremiumChromeActions
import com.apexstudio.app.ui.screens.editor.premium.PremiumChromeState
import com.apexstudio.app.ui.screens.editor.premium.PremiumDockAction
import com.apexstudio.app.ui.screens.editor.premium.PremiumDockChrome
import com.apexstudio.app.ui.screens.editor.premium.PremiumDockTool
import com.apexstudio.app.ui.screens.editor.premium.PremiumHeaderChrome
import com.apexstudio.app.ui.screens.editor.premium.PremiumStatusChrome
import com.apexstudio.app.ui.screens.editor.premium.PremiumTransportChrome
import com.apexstudio.app.ui.screens.editor.premium.PremiumViewIntent
import com.apexstudio.app.ui.screens.editor.premium.PremiumViewMode
import com.apexstudio.app.ui.screens.editor.premium.premiumViewIntent
import com.apexstudio.app.presentation.viewmodel.EditorViewModelFactory
import com.apexstudio.app.ui.components.compactTimelineHeight
import com.apexstudio.app.ui.screens.settings.SettingsPreferences
import com.apexstudio.app.ui.screens.settings.VideoSettingsPrefs
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.util.TimeFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.apexstudio.app.domain.model.timeline.sharedVideoClip
/** Editing target may be any layer; do not confuse it with the V1 media source. */
internal fun resolveEditorSelectionClip(clips: List<MediaClip>, selectedClipId: String?): MediaClip? =
    if (selectedClipId != null) clips.firstOrNull { it.id == selectedClipId } else clips.firstOrNull()

/** Resolve the clip feeding the main preview; OVERLAY/AUDIO selections never replace V1. */
internal fun resolveMainPreviewClip(clips: List<MediaClip>, selectedClipId: String?): MediaClip? {
    val selected = selectedClipId?.let { id -> clips.firstOrNull { it.id == id } }
    return selected?.takeIf { it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) }
        ?: clips.firstOrNull { it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE) }
}

/** Whether the editor chrome should remain visible around the expanded preview. */
internal fun editorChromeVisible(isFullscreenPreview: Boolean): Boolean = !isFullscreenPreview

/** The compact preview sizing control cycles between its two supported player modes. */
internal fun toggleCoverFitMode(isCoverMode: Boolean): Boolean = !isCoverMode

/** Original-video mute applies to the V1 source player; extracted A0 tracks keep their own mute state. */
internal fun sourceVideoPreviewVolume(clipVolume: Float, originalVideoMuted: Boolean): Float =
    if (originalVideoMuted) 0f else clipVolume.coerceIn(0f, 2f)

/** Playback tick period in ms. 16ms ≈ 60Hz so the playhead (and text
 *  animation time) tracks per-frame instead of the old 30Hz (33ms) poll
 *  that stepped Pop-spring/Fade-out previews. Keep >=16 to stay <=60Hz. */
private const val FRAME_TICK_MS = 16L

@Composable
fun EditorScreen(
    projectId: String,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onColor: () -> Unit,
    onAudio: () -> Unit,
    entryWorkspace: String = "edit",
    focusPresetId: String? = null,
    onCloseWorkspace: () -> Unit = {},
    vm: EditorViewModel = viewModel(
        key = projectId,
        factory = EditorViewModelFactory(
            context = LocalContext.current.applicationContext,
            projectId = projectId
        )
    )
) {
    EditorPortraitOrientationEffect()
    // Community download focus is applied here, not via a Content
    // parameter: adding a parameter to the huge EditorScreenContent
    // triggered a dex VerifyError (register type mismatch) on device.
    androidx.compose.runtime.LaunchedEffect(entryWorkspace, focusPresetId) {
        if (entryWorkspace == "community-download") vm.openMegaPackPanel(focusPresetId)
    }
    EditorOpeningAnimation {
        EditorScreenContent(projectId, onBack, onExport, onColor, onAudio, vm, entryWorkspace, onCloseWorkspace)
    }
}

@Composable
private fun EditorScreenContent(
    projectId: String,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onColor: () -> Unit,
    onAudio: () -> Unit,
    vm: EditorViewModel,
    entryWorkspace: String,
    onCloseWorkspace: () -> Unit
) {
    fun workspaceDiagnostic(message: String) {
        if (BuildConfig.DEBUG) println("PR300_WORKSPACE_DIAG $message")
    }
    var showLocalChallenge by remember(projectId) { mutableStateOf(false) }
    val savedState by vm.state.collectAsStateWithLifecycle()
    var workspaceIsFilters by remember(projectId) { mutableStateOf(false) }
    var workspaceTarget by remember(projectId) { mutableStateOf<MediaClip?>(null) }
    var workspacePreview by remember(projectId) { mutableStateOf<MediaClip?>(null) }
    var workspaceOpenTimeActions by remember(projectId) { mutableStateOf(false) }
    var initialReferenceWorkspaceOpened by remember(projectId) { mutableStateOf(false) }
    val state = workspacePreviewState(savedState, workspacePreview)
    val isColorWorkspace = entryWorkspace == "color"
    val isExportWorkspace = entryWorkspace == "export"
    val previewPlaybackSuspended = isColorWorkspace || isExportWorkspace
    // CapCut-style export settings sheet, opened from the editor's
    // resolution pill (1080P) or Export button. Uses the real
    // EditorViewModel's export controller and encoder capability probe.
    var showExportSheet by rememberSaveable(projectId) { mutableStateOf(false) }
    // Opt-in premium chrome (Settings → Premium editor layout). The flag only
    // swaps header / transport / dock visuals; every callback below is the
    // same real EditorViewModel action used by the shipped chrome, and the
    // real EditorPreviewSection + VideoTimeline + transition watchdog are
    // never replaced.
    var colorExportRequest by remember(projectId, isColorWorkspace) { mutableIntStateOf(0) }
    val colorSaveableState = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val workspacePreviewActive by rememberUpdatedState(workspaceTarget != null)
    val dismissWorkspace: () -> Unit = {
        workspaceDiagnostic(
            "dismiss_entry project=$projectId target=${workspaceTarget?.id} " +
                "preview=${workspacePreview?.id} filters=$workspaceIsFilters"
        )
        vm.setPlaying(false)
        workspaceTarget = null
        workspacePreview = null
        workspaceIsFilters = false
        workspaceOpenTimeActions = false
        workspaceDiagnostic("dismiss_requested project=$projectId")
    }
    BackHandler(enabled = workspaceTarget != null, onBack = dismissWorkspace)
    LaunchedEffect(entryWorkspace) {
        if (entryWorkspace != "edit") {
            initialReferenceWorkspaceOpened = true
            dismissWorkspace()
            if (vm.state.value.isFullscreenPreview) vm.toggleFullscreenPreview()
        }
        if (entryWorkspace == "audio") vm.openAudioMixer()
        // Script to Video must always show the script paste sheet first,
        // even before the freshly created project finishes loading.
        if (entryWorkspace == "script-to-video") vm.openScriptToVideo()
    }
    var showVideoPresets by remember(projectId) { mutableStateOf(false) }
    var showVideoUpscale by remember(projectId) { mutableStateOf(false) }
    val closeEntryWorkspace: () -> Unit = {
        // Leaving a Home-tool entry workspace closes its panel too, so the
        // plain editor underneath is not left with a stale sheet open.
        when (entryWorkspace) {
            "text-styles", "captions" -> vm.closeTextPanel()
            "bg-removal" -> vm.closeBackgroundRemovalPanel()
            "mega-pack", "community-download" -> vm.closeMegaPackPanel()
            "voiceover" -> vm.closeTtsPanel()
            "script-to-video" -> vm.closeScriptToVideo()
            "music" -> vm.closeMusicLibraryPanel()
            "beauty" -> vm.closeGpuFilterPanel()
            "photo-edit" -> vm.closePhotoEditPanel()
            "clean-hd" -> showVideoPresets = false
            "hd-enhance" -> showVideoUpscale = false
        }
        onCloseWorkspace()
    }
    BackHandler(enabled = entryWorkspace != "edit" && entryWorkspace != "ai") {
        if (entryWorkspace == "audio") vm.closeAudioMixer()
        closeEntryWorkspace()
    }
    val aiContentReportState by vm.aiContentReportState.collectAsStateWithLifecycle()
    val audioState by vm.audio.collectAsStateWithLifecycle()
    val transmissionTemplates by vm.transmissionTemplates.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentProjectId by rememberUpdatedState(projectId)
    val scope = rememberCoroutineScope()
    // Video settings (Settings > Video): autosave cadence and preview
    // quality read this live; export defaults + the Ultra Smooth HDR
    // default look are applied once per editor entry below.
    val videoSettingsFlow = remember(context) { SettingsPreferences.videoSettings(context) }
    val premiumChromeFlow = remember(context) { SettingsPreferences.premiumChrome(context) }
    val premiumChrome by premiumChromeFlow.collectAsState(initial = false)
    val premiumWatermarkFlow = remember(context) { SettingsPreferences.premiumEditorWatermark(context) }
    val premiumWatermark by premiumWatermarkFlow.collectAsState(initial = true)
    val premiumAiUpscaleFlow = remember(context) { SettingsPreferences.premiumEditorAiUpscale(context) }
    val premiumAiUpscale by premiumAiUpscaleFlow.collectAsState(initial = true)
    val premiumBeatSyncFlow = remember(context) { SettingsPreferences.premiumEditorBeatSync(context) }
    val premiumBeatSync by premiumBeatSyncFlow.collectAsState(initial = true)
    val premiumObjectTrackingFlow = remember(context) { SettingsPreferences.premiumEditorObjectTracking(context) }
    val premiumObjectTracking by premiumObjectTrackingFlow.collectAsState(initial = true)
    val videoSettingsPrefs by videoSettingsFlow.collectAsStateWithLifecycle(
        initialValue = VideoSettingsPrefs()
    )
    // Low-End Performance Mode (Kamzor Phone Mode): user-selected in
    // Settings > Premium Editor Options, persisted. Never auto-enabled.
    val lowEndModeFlow = remember(context) { SettingsPreferences.lowEndPerformanceMode(context) }
    val lowEndMode by lowEndModeFlow.collectAsStateWithLifecycle(initialValue = false)
    LaunchedEffect(lowEndMode, projectId) {
        if (lowEndMode) {
            // Enforce the smaller preview cache ceiling whenever the mode is
            // on (fresh install, restored preference, or a later toggle).
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.apexstudio.app.data.cache.PerformanceCacheManager.enforceLowEndLimit(context.applicationContext)
            }
        }
    }
    // Editor layout choices (Prince, 12 Dec 2026): divider height +
    // Move & size box toggle, persisted per user, box default OFF.
    val editorLayoutFlow = remember(context) { SettingsPreferences.editorLayout(context) }
    val editorLayoutPrefs by editorLayoutFlow.collectAsStateWithLifecycle(
        initialValue = com.apexstudio.app.ui.screens.settings.EditorLayoutPrefs()
    )
    CrashMarker.mark(context, "EditorScreen: composable start")
    val mediaPicker = remember { MediaPickerHelper(context) }
    val mediaImportProgress by mediaPicker.importProgress.collectAsStateWithLifecycle()
    val filterEngine = remember { LutFilterEngine(context) }
    val downloadedFilterRegistryVersion by com.apexstudio.app.data.filter.FilterManifest.downloadedRegistryVersion.collectAsStateWithLifecycle()
    val downloadedFxProfiles by com.apexstudio.app.data.fx.DownloadedEffectRepository.effects.collectAsStateWithLifecycle()
    var exoPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    // Wave 3 smoothness controller — declared before the player-creation
    // effects below, which feed it dropped-frame deltas.
    val previewQuality = remember { com.apexstudio.app.data.preview.PreviewQualityController() }
    val previewQualityRevision by previewQuality.revision.collectAsStateWithLifecycle()
    var previewScrubbing by remember { mutableStateOf(false) }
    var previewTierSize by remember {
        mutableStateOf(
            com.apexstudio.app.data.preview.PreviewVideoSize(1280, 720, null, com.apexstudio.app.data.preview.PreviewTier.TIER_720)
        )
    }
    // Single ExoPlayer over a segment playlist (source heads + cached
    // bridge MP4s), NOT a CompositionPlayer: the old N-sequence
    // MultipleInputVideoGraph starved on long timelines and the
    // junction went black/hung (Prince, 19 Dec 2026). See
    // TransitionSegmentCache / docs/TRANSITION_SEGMENT_CACHE.md.
    var transitionPreviewPlayer by remember(projectId) { mutableStateOf<ExoPlayer?>(null) }
    var transitionSegments by remember(projectId) {
        mutableStateOf<List<com.apexstudio.app.data.export.TransitionPreviewSegment>>(emptyList())
    }
    val transitionSegmentCache = remember {
        com.apexstudio.app.data.export.TransitionSegmentCache(context.applicationContext)
    }
    var transitionPreviewReady by remember(projectId) { mutableStateOf(false) }
    var transitionPreviewFailed by remember(projectId) { mutableStateOf(false) }
    var transitionPreviewRetryCount by remember(projectId) { mutableStateOf(0) }
    val editorExportState by vm.export.collectAsStateWithLifecycle()
    val sourceAspectForLayout = previewContentAspect(
        videoWidth = state.videoWidth.takeIf { it > 0 } ?: exoPlayer?.videoSize?.width ?: 0,
        videoHeight = state.videoHeight.takeIf { it > 0 } ?: exoPlayer?.videoSize?.height ?: 0,
        pixelAspect = exoPlayer?.videoSize?.pixelWidthHeightRatio ?: 1f,
        rotationDegrees = exoPlayer?.videoSize?.unappliedRotationDegrees ?: 0
    )
    val editorLayoutAspectRatio = editorPreviewStageAspectRatio(
        sourceAspectRatio = sourceAspectForLayout,
        projectAspectRatio = state.project?.videoAspectRatio,
        fallbackAspectRatio = previewCompositionAspect(editorExportState.settings.aspectRatio),
    )
    val horizontalProjectLayout = usesHorizontalProjectLayout(editorLayoutAspectRatio)
    val windowConfiguration = LocalConfiguration.current
    // Media aspect always chooses the preview/timeline arrangement. A wide
    // window only gets a properties action; it must not replace a portrait
    // source-first preview with a side-by-side inspector.
    val showWideWindowPropertiesAction = windowConfiguration.screenWidthDp > windowConfiguration.screenHeightDp &&
        !horizontalProjectLayout
    // Keep the timeline in composition while changing only its available height;
    // this retains its remembered scroll position, selection and media bindings.
    var isTimelineFocusMode by remember(projectId) { mutableStateOf(false) }
    var manualTimelinePaneHeightDp by rememberSaveable(projectId) { mutableStateOf<Float?>(null) }
    var layoutPrefsSeeded by rememberSaveable(projectId) { mutableStateOf(false) }
    LaunchedEffect(editorLayoutPrefs.timelinePaneHeightDp, layoutPrefsSeeded) {
        // Seed once from DataStore, but never overwrite a drag the
        // user already made before the first emission arrived.
        if (!layoutPrefsSeeded && manualTimelinePaneHeightDp == null &&
            editorLayoutPrefs.timelinePaneHeightDp != null
        ) {
            manualTimelinePaneHeightDp = editorLayoutPrefs.timelinePaneHeightDp
            layoutPrefsSeeded = true
        }
    }
    val manualTimelinePaneHeight = manualTimelinePaneHeightDp?.dp
    // The fixed timeline-host slack accommodates the empty grouped V2 add row.
    // Premium transport + transition status chip are taller than the
    // classic playback bar; budget the difference or the timeline lanes
    // clip at the bottom of the pane.
    val compactTimelinePaneHeight = EditorLayoutMetrics.PlaybackBarHeight +
        (if (premiumChrome) 34.dp else 0.dp) +
        compactTimelineHeight(state) + EditorLayoutMetrics.TimelineHostExtraHeight + 2.dp

    // Clean Voice preview: ONE shared DenoiseAudioProcessor for the life
    // of the editor. The player's audio sink (DenoiseRenderersFactory)
    // runs this instance, and the toggle effect below just flips its
    // runtime fields — no player rebuild, no seek. Starts disabled;
    // the effect syncs it to the selected clip's settings.
    val denoiseProcessor = remember {
        com.apexstudio.app.data.audio.DenoiseAudioProcessor(enabled = false)
    }
    // Shared Audio Studio DSP chain (3-band EQ, bass boost, echo, reverb):
    // same processor class ExportEngine uses so preview == export.
    val voiceEffectsProcessor = remember {
        com.apexstudio.app.data.audio.VoiceEffectsAudioProcessor()
    }
    // Dedicated muted player for the live video PiP overlay preview.
    // Bound to the active V2 video overlay clip by EditorPreviewSection.
    var overlayPlayer by remember { mutableStateOf<ExoPlayer?>(null) }
    var activeMediaPickerRequest by remember { mutableStateOf<MediaPickerRequest?>(null) }
    var pendingBgReplaceImagePick by remember { mutableStateOf(false) }
    var pendingCoverImagePick by remember { mutableStateOf(false) }
    val openMediaPicker: (MediaPickerRequest) -> Unit = { req ->
        activeMediaPickerRequest = req
    }
    var showRoyaltyFreeSheet by remember { mutableStateOf(false) }
    var showEffectsBottomSheet by remember(projectId) { mutableStateOf(false) }
    var activeEditorPanel by remember(projectId) { mutableStateOf<EditorPanelKey?>(null) }
    val activateLocalEditorPanel: (EditorPanelKey) -> Unit = { panel ->
        activeEditorPanel = panel
        vm.keepOnlyEditorPanel(null)
    }
    // Main-video framing belongs to the clip, not a transient preview-only switch.
    // Existing photo controls keep their prior preview behavior.
    var nonVideoCoverMode by remember(projectId) { mutableStateOf(DEFAULT_PREVIEW_COVER_MODE) }
    // Mega Pack live preview: a previewing transition feeds a
    // SYNTHETIC plan (candidate transition on the target boundary)
    // into the exact same transition-preview machinery as saved
    // transitions. The project itself is never mutated; clearing
    // the preview restores the saved plan on the next composition.
    val megaPreview = state.megaPreview
    val projectTransitionPlan = remember(
        state.project?.clips, state.project?.transitions, megaPreview
    ) {
        val clips = state.project?.clips.orEmpty()
        val saved = state.project?.transitions.orEmpty()
        val previewPreset = megaPreview?.preset
        val candidate = if (previewPreset?.transitionId != null) {
            val mainTrack = clips.filter { it.trackIndex == 0 }
                .sortedBy { it.timelineOffsetMs }
            val idx = mainTrack.indexOfFirst { it.id == megaPreview.clipId }
            val from = mainTrack.getOrNull(idx)
            val to = mainTrack.getOrNull(idx + 1)
            if (from != null && to != null &&
                com.apexstudio.app.data.gl.PackedTransitionGlEffect
                    .supportsTransitionType(previewPreset.transitionId)
            ) {
                com.apexstudio.app.domain.model.ClipTransition(
                    fromClipId = from.id,
                    toClipId = to.id,
                    type = previewPreset.transitionId,
                    durationMs = previewPreset.transitionDurationMs
                        .coerceIn(100L, 2_000L)
                )
            } else null
        } else null
        val transitions = if (candidate == null) saved else {
            saved.filterNot {
                it.fromClipId == candidate.fromClipId && it.toClipId == candidate.toClipId
            } + candidate
        }
        com.apexstudio.app.data.export.ProjectTransitionTimeline.build(clips, transitions)
    }
    val framingVideo = framingClipForPreview(
        projectTransitionPlan,
        state.project?.clips.orEmpty(),
        state.playerPositionMs
    )
    val isCoverMode = framingVideo?.let { it.videoFitMode == VideoFitMode.COVER } ?: nonVideoCoverMode
    var showAiPanel by remember { mutableStateOf(false) }
    var aiPanelTargetClipId by remember(projectId) { mutableStateOf<String?>(null) }
    val captureAiPanelTarget: () -> Unit = {
        val latestState = vm.state.value
        val latestProject = latestState.project?.takeIf { it.id == projectId }
        if (latestProject == null) {
            aiPanelTargetClipId = null
        } else {
            val livePlan = if (
                latestProject.clips == state.project?.clips &&
                latestProject.transitions == state.project?.transitions
            ) {
                projectTransitionPlan
            } else {
                ProjectTransitionTimeline.build(latestProject.clips, latestProject.transitions)
            }
            val target = resolveCurrentAiVideoTarget(
                projectId, latestState, vm.livePlayheadMs(), livePlan
            )
            aiPanelTargetClipId = target?.id
            target?.let { vm.selectClip(it.id) }
        }
    }
    LaunchedEffect(entryWorkspace, savedState.project?.id) {
        if (entryWorkspace == "text-styles" && savedState.project != null) {
            activateLocalEditorPanel(EditorPanelKey.TEXT)
            vm.openTextPanel()
        }
    }
    LaunchedEffect(entryWorkspace, state.project?.id) {
        if (entryWorkspace == "ai") {
            captureAiPanelTarget()
            showAiPanel = true
            activateLocalEditorPanel(EditorPanelKey.AI_TOOLS)
        }
    }
    val closeAiPanel: () -> Unit = {
        showAiPanel = false
        aiPanelTargetClipId = null
        if (entryWorkspace == "ai") onCloseWorkspace()
    }
    BackHandler(
        enabled = entryWorkspace == "ai" && showAiPanel && activeEditorPanel == EditorPanelKey.AI_TOOLS,
        onBack = closeAiPanel
    )
    // Home dashboard tool entries: land directly in the tool's real panel
    // on the main-track video clip (or the photo clip for Edit Photo).
    // Handled once per editor session so returning from Color/Audio does
    // not reopen a panel the user already closed.
    var handledHomeEntry by remember(projectId) { mutableStateOf<String?>(null) }
    LaunchedEffect(entryWorkspace, savedState.project?.id) {
        val project = savedState.project ?: return@LaunchedEffect
        if (project.id != projectId || handledHomeEntry == entryWorkspace) return@LaunchedEffect
        fun selectMainVideoClip() {
            val clip = project.clips.firstOrNull { it.trackIndex == 0 && it.type == ClipType.VIDEO }
                ?: project.clips.firstOrNull { it.type == ClipType.VIDEO }
            if (clip != null && vm.state.value.selectedClipId != clip.id) vm.selectClip(clip.id)
        }
        when (entryWorkspace) {
            "auto-cut" -> { selectMainVideoClip(); vm.openAutoClipPanel() }
            "magic" -> { selectMainVideoClip(); vm.openMagicPanel() }
            "captions" -> { selectMainVideoClip(); vm.openCaptionsPanel() }
            "bg-removal" -> { selectMainVideoClip(); vm.openBackgroundRemovalPanel() }
            "mega-pack" -> { selectMainVideoClip(); vm.openMegaPackPanel() }
            "community-download" -> { selectMainVideoClip() }
            "clean-hd" -> {
                selectMainVideoClip()
                showVideoPresets = true
                activateLocalEditorPanel(EditorPanelKey.VIDEO_PRESETS)
            }
            "hd-enhance" -> {
                selectMainVideoClip()
                showVideoUpscale = true
                activateLocalEditorPanel(EditorPanelKey.VIDEO_UPSCALE)
            }
            "stock" -> vm.openStockLibrary()
            "script-to-video" -> vm.openScriptToVideo()
            "voiceover" -> vm.openTtsPanel()
            "music" -> vm.openMusicLibraryPanel()
            "beauty" -> {
                selectMainVideoClip()
                vm.openGpuFilterPanel()
                // Tab 2 (Color Grading) hosts the Beauty section.
                vm.setGpuFilterSelectedTab(2)
            }
            "photo-edit" -> {
                val photo = project.clips.firstOrNull { it.trackIndex == 0 && it.type == ClipType.IMAGE }
                    ?: project.clips.firstOrNull { it.type == ClipType.IMAGE }
                if (photo != null && vm.state.value.selectedClipId != photo.id) vm.selectClip(photo.id)
                vm.openPhotoEditPanel()
            }
            else -> return@LaunchedEffect
        }
        handledHomeEntry = entryWorkspace
    }
    var showLocalAnalysis by remember { mutableStateOf(false) }
    var showCropPanel by remember { mutableStateOf(false) }
    var isDrawingMode by remember(projectId) { mutableStateOf(false) }
    var showVideoDrawingTools by remember(projectId) { mutableStateOf(false) }
    var drawingTool by remember(projectId) { mutableStateOf(com.apexstudio.app.domain.model.VideoDrawingTool.BRUSH) }
    var drawingColorArgb by remember(projectId) { mutableLongStateOf(0xFFFF3B82L) }
    var drawingBrushWidth by remember(projectId) { mutableFloatStateOf(com.apexstudio.app.domain.model.VideoDrawingStroke.DEFAULT_WIDTH) }
    // Phase 3: mood filter passed from Auto Clip -> Music Library.
    var musicMoodFilter by remember { mutableStateOf<String?>(null) }
    // Phase 3: saved projects for History/Drafts panel.
    var savedProjects by remember { mutableStateOf<List<com.apexstudio.app.domain.model.Project>>(emptyList()) }

    val stateEditorPanels = state.openEditorPanelKeys()
    var previousStateEditorPanels by remember(projectId) { mutableStateOf(emptySet<EditorPanelKey>()) }
    LaunchedEffect(stateEditorPanels) {
        val newlyOpened = stateEditorPanels - previousStateEditorPanels
        val selectedPanel = activeEditorPanelAfterStateChange(
            previous = previousStateEditorPanels,
            current = stateEditorPanels,
            active = activeEditorPanel
        )
        activeEditorPanel = selectedPanel
        if (newlyOpened.isNotEmpty() && selectedPanel != null) {
            vm.keepOnlyEditorPanel(selectedPanel)
        }
        previousStateEditorPanels = stateEditorPanels
    }

    // Auto-save while a project is open, at the cadence chosen in
    // Settings > Video (default every 30s; can be turned off there).
    // Keyed on the preference so changing it restarts the loop with
    // the new interval. LaunchedEffect is cancelled automatically
    // when this composable leaves the composition; `isActive` +
    // rethrowing CancellationException keep the loop cooperative (a
    // blanket `catch (Exception)` would swallow cancellation and spin
    // forever), and the flush itself runs on IO off the main thread.
    LaunchedEffect(videoSettingsPrefs.autosaveEnabled, videoSettingsPrefs.autosaveIntervalSec) {
        if (!videoSettingsPrefs.autosaveEnabled) return@LaunchedEffect
        val intervalMs = videoSettingsPrefs.autosaveIntervalSec.coerceAtLeast(1) * 1_000L
        while (isActive) {
            delay(intervalMs)
            try {
                withContext(Dispatchers.IO) { vm.flushProject() }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
    }

    // Seed the export settings from Settings > Video once per editor
    // entry. Reads the stored preference directly (not the collected
    // state, whose first value is the built-in default) so a saved
    // choice is never briefly overwritten by defaults. The user can
    // still change quality/frame rate before exporting; this only
    // sets the starting point. Ultra Smooth HDR defaults exports to
    // 60 fps for the smooth part of the look.
    LaunchedEffect(projectId) {
        val prefs = try {
            videoSettingsFlow.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ApexEditor", "Video settings read failed; export defaults not seeded", e)
            return@LaunchedEffect
        }
        vm.updateExport {
            it.copy(
                resolution = prefs.defaultExportResolution,
                frameRate = if (prefs.ultraHdrDefault) 60 else prefs.defaultExportFps,
                ultraSmooth = prefs.ultraHdrDefault
            )
        }
    }

    // Ultra Smooth HDR look by default: when the project has no
    // colour grade yet, apply the HDR-style recipe once as it opens.
    // Every guard is re-checked against live state after the
    // preference read, and the effect is keyed on the project id, so
    // a grade the user made (or resets to later in this session) is
    // never overwritten.
    LaunchedEffect(state.project?.id) {
        if (state.project == null) return@LaunchedEffect
        val prefs = try {
            videoSettingsFlow.first()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ApexEditor", "Video settings read failed; Ultra HDR default not applied", e)
            return@LaunchedEffect
        }
        if (!prefs.ultraHdrDefault) return@LaunchedEffect
        val live = vm.state.value
        if (live.project?.id != state.project?.id) return@LaunchedEffect
        if (live.gradeTargetLayerId != null) return@LaunchedEffect
        if (live.colourOverlayTarget() != null) return@LaunchedEffect
        if (live.project?.videoAdjustments?.isDefault != true) return@LaunchedEffect
        if (!live.adjustments.isDefault) return@LaunchedEffect
        vm.updateColourAdjustments { ultraSmoothHdrAdjustments(it, 1f) }
    }

    // Phase 3: refresh saved projects when History/Drafts opens.
    // Reads DataStore on IO via a proper suspend call instead of runBlocking,
    // so the main thread never blocks while the read completes.
    LaunchedEffect(state.historyDraftsPanelOpen) {
        if (state.historyDraftsPanelOpen) {
            try {
                savedProjects = withContext(Dispatchers.IO) {
                    vm.projectRepository?.loadAll()?.first() ?: emptyList()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
    }

    var localAudioImporting by remember { mutableStateOf(false) }
    var audioImportStartMs by remember { mutableLongStateOf(0L) }
    val audioPickerLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null && !localAudioImporting) {
            val insertionTime = audioImportStartMs
            scope.launch {
                localAudioImporting = true
                try {
                    val imported = com.apexstudio.app.data.audio.importLocalAudio(context, uri)
                    vm.addAudioTrack(name = imported.displayName, uri = imported.uri,
                        kind = AudioTrack.Kind.MUSIC, sourceDurationMs = imported.durationMs,
                        startTimeMs = insertionTime)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    android.widget.Toast.makeText(context, error.message ?: "Audio import failed", android.widget.Toast.LENGTH_LONG).show()
                } finally {
                    localAudioImporting = false
                }
            }
        }
    }
    val importPhoneMusic: () -> Unit = {
        if (!localAudioImporting) {
            vm.setPlaying(false)
            vm.setPendingAddAsAudio(false)
            vm.setPendingAddAsOverlay(false)
            vm.setPendingAddToLayer(null)
            audioImportStartMs = vm.playerPositionFlow.value
            audioPickerLauncher.launch("audio/*")
        }
    }

    mediaPicker.registerLaunchers(onCancelled = { vm.clearPendingReplace() })

    // Make bundled OFL text fonts available to the preview + export renderers.
    LaunchedEffect(Unit) {
        com.apexstudio.app.data.text.TextFontRegistry.init(context)
    }

    // One pick = one batch = one add. The generation guard drops a
    // StateFlow replay if this effect restarts after recomposition;
    // the old combine(pickedMedia, pickGeneration) delivered every
    // pick twice (one emission per source update) and created two
    // identical overlay layers from a single add.
    var lastHandledPickGeneration by rememberSaveable { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        mediaPicker.pickedMediaBatch.collect { batch ->
            if (com.apexstudio.app.data.picker.shouldHandlePickedBatch(
                    batch, lastHandledPickGeneration
                )
            ) {
                lastHandledPickGeneration = batch.generation
                val metadataList = batch.media
                run {
                    val s = vm.state.value
                    if (s.signaturePanelOpen) {
                        vm.updateSignature { signature ->
                            signature.copy(logoUri = Uri.parse(metadataList.first().uri))
                        }
                        return@collect
                    }
                    when {
                        pendingBgReplaceImagePick -> {
                            pendingBgReplaceImagePick = false
                            vm.setBackgroundReplaceImageUri(metadataList.first().uri)
                        }
                        pendingCoverImagePick -> {
                            pendingCoverImagePick = false
                            vm.setCoverCustomUri(metadataList.first().uri)
                        }
                        // CapCut-style Replace flow: swap the selected clip/track
                        // media instead of adding new media to the timeline.
                        s.pendingReplaceClipId != null ->
                            vm.replaceClipMedia(s.pendingReplaceClipId!!, metadataList.first())
                        s.pendingReplaceAudioTrackId != null ->
                            vm.replaceAudioTrackMedia(s.pendingReplaceAudioTrackId!!, metadataList.first())
                        else -> vm.onMediaPicked(metadataList, replace = false)
                    }
                }
            }
        }
    }

    LaunchedEffect(previewPlaybackSuspended) {
        if (previewPlaybackSuspended) {
            vm.setPlaying(false)
            exoPlayer?.let { vm.unregisterMainPlayerForAudioEffects(it); it.release() }
            exoPlayer = null
            overlayPlayer?.release()
            overlayPlayer = null
            return@LaunchedEffect
        }
        try {
            // The RenderersFactory wires the shared denoise processor
            // into the player's audio sink (the supported hook for custom
            // AudioProcessor instances; Player has no setAudioEffects API).
            val renderersFactory =
                com.apexstudio.app.data.audio.DenoiseRenderersFactory(
                    context = context,
                    processorProvider = { denoiseProcessor },
                    extraProcessorsProvider = { listOf(voiceEffectsProcessor) },
                )
            val player = ExoPlayer.Builder(context, renderersFactory).build()
            // Wave 3: dropped-frame deltas feed the adaptive preview
            // downgrader (gap report §3).
            player.addAnalyticsListener(object : androidx.media3.exoplayer.analytics.AnalyticsListener {
                override fun onDroppedVideoFrames(
                    eventTime: androidx.media3.exoplayer.analytics.AnalyticsListener.EventTime,
                    droppedFrames: Int,
                    elapsedMs: Long
                ) {
                    previewQuality.onDroppedVideoFrames(droppedFrames)
                }
            })
            player.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    val ready = playbackState == Player.STATE_READY
                    if (ready) vm.setPlayerError(null)
                    vm.setPlayerReady(ready)
                    vm.setBuffering(playbackState == Player.STATE_BUFFERING)
                    if (playbackState == Player.STATE_ENDED) {
                        // A source ending is not the end of a multi-clip project.
                        // Advance the project clock; the timeline resolver binds the next item.
                        val live = vm.state.value
                        val clips = live.project?.clips.orEmpty()
                        val ended = clips.firstOrNull { it.id == player.currentMediaItem?.mediaId }
                        if (!workspacePreviewActive && ended != null) {
                            val end = com.apexstudio.app.domain.model.SpeedCurveMath.timelineStartMsForClip(clips, ended) + ended.effectiveDurationMs()
                            val next = timelinePreviewClip(clips, end)
                            if (next != null && next.id != ended.id) vm.setPlayerPosition(end, forceStateSync = true)
                            else {
                                vm.setPlayerPosition(end, forceStateSync = true)
                                if (end >= live.durationMs) vm.setPlaying(false)
                            }
                        } else vm.setPlaying(false)
                    }
                }
                override fun onRenderedFirstFrame() {
                    PreviewStartupLatency.recordFirstFrame(
                        projectId = currentProjectId,
                        mediaId = player.currentMediaItem?.mediaId,
                        renderedAtElapsedRealtimeMs = SystemClock.elapsedRealtime()
                    )?.let { latencyMs ->
                        Log.i("PreviewStartupLatency", "selection_to_first_rendered_video_frame_ms=$latencyMs")
                    }
                    vm.setPlayerError(null)
                    vm.recordPreviewFrameRendered(player.currentMediaItem?.mediaId)
                }
                override fun onPlayerError(error: PlaybackException) {
                    // Frame-processing failures (the GL grade/effect
                    // chain, Prince 11 Dec 2026) and decoder failures
                    // (MediaCodec init on the paused filter-tap
                    // re-prepare, Prince 14 Dec 2026: 640x368 @
                    // 59.97fps, format_supported=YES) must not surface
                    // as a raw technical dead preview. Fall back to the
                    // plain video: edits stay saved, still render in
                    // the exported video, and the overlay auto-retry
                    // re-installs the full chain. If the raw source
                    // itself already failed, show a plain-language
                    // error instead of looping re-prepares. The raw
                    // MediaCodec/format dump goes to Logcat only.
                    val clipId = player.currentMediaItem?.mediaId
                    val alreadyRawFallback = clipId != null &&
                        vm.previewRawFallbackSourceId.value == clipId
                    val errorMsg = previewPlainErrorMessage(error.errorCode)
                    Log.e(
                        "EditorScreen",
                        "ExoPlayer preview error ${error.errorCodeName}: " +
                            "${error.localizedMessage}",
                        error
                    )
                    if (clipId != null &&
                        previewErrorAction(error.errorCode, alreadyRawFallback) ==
                        PreviewErrorAction.RAW_FALLBACK
                    ) {
                        // No banner: overlays auto-retry the full
                        // chain so preview returns to export parity.
                        vm.setPreviewRawFallbackSourceId(clipId)
                        vm.setPreviewOnlyError(null)
                        vm.setPlayerError(null)
                        try {
                            player.setVideoEffects(emptyList())
                            // Give MediaCodec a beat to release the
                            // failed instance before re-init; an
                            // immediate prepare after a decoder-init
                            // failure can fail the same way.
                            android.os.Handler(android.os.Looper.getMainLooper())
                                .postDelayed({
                                    // Gate on identity/state (Kilo
                                    // #490): skip if the player was
                                    // released/replaced, a new clip is
                                    // bound, or the raw-fallback
                                    // installer already prepared it.
                                    if (exoPlayer !== player ||
                                        player.currentMediaItem?.mediaId != clipId ||
                                        player.playbackState != Player.STATE_IDLE
                                    ) return@postDelayed
                                    runCatching {
                                        player.prepare()
                                        if (vm.state.value.isPlaying) player.play()
                                    }.onFailure { ex ->
                                        Log.e(
                                            "EditorScreen",
                                            "Raw preview fallback failed: ${ex.message}"
                                        )
                                        vm.setPlayerError(errorMsg)
                                    }
                                }, 250L)
                        } catch (ex: Exception) {
                            Log.e("EditorScreen", "Raw preview fallback failed: ${ex.message}")
                            vm.setPlayerError(errorMsg)
                        }
                        return
                    }
                    vm.setPlayerError(errorMsg)
                    if (workspacePreviewActive) vm.setPlaying(false)
                    // No auto re-prepare here (Kilo #490): plain
                    // errors (file not found, raw source already
                    // failed) would loop error -> prepare -> error.
                    // The Retry button reloads explicitly.
                }
                override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                    vm.setVideoSize(videoSize.width, videoSize.height)
                }
            })
            if (player.playbackState == Player.STATE_READY) {
                vm.setPlayerReady(true)
            }
            exoPlayer = player
            vm.registerMainPlayerForAudioEffects(player)
        } catch (e: Exception) {
            exoPlayer = null
        }
    }

    DisposableEffect(projectId) {
        onDispose { PreviewStartupLatency.clear(projectId) }
    }

    DisposableEffect(Unit) {
        onDispose {
            val player = exoPlayer
            // Clear only this player's registration before release. An older
            // disposal must not unregister a newer player attached to the VM.
            if (player != null) vm.unregisterMainPlayerForAudioEffects(player)
            player?.release()
            exoPlayer = null
            overlayPlayer?.release()
            overlayPlayer = null
        }
    }

    // Overlay PiP player: muted, no controller — the preview section binds
    // it to the active video overlay clip (trimmed range, looping).
    LaunchedEffect(previewPlaybackSuspended) {
        if (previewPlaybackSuspended) return@LaunchedEffect
        try {
            // Decoder fallback here too: a second live decoder is
            // exactly where hardware codec instances run out.
            val player = ExoPlayer.Builder(
                context,
                androidx.media3.exoplayer.DefaultRenderersFactory(context)
                    .setEnableDecoderFallback(true)
            ).build()
            player.volume = 0f
            player.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            overlayPlayer = player
        } catch (e: Exception) {
            Log.e("EditorScreen", "Overlay player init failed: ${e.message}")
            overlayPlayer = null
        }
    }

    val currentSelectedClip = remember(state.project?.clips, state.selectedClipId) {
        resolveEditorSelectionClip(state.project?.clips.orEmpty(), state.selectedClipId)
    }
    // Overlay selection is an editing target, not a new source for the
    // background/V1 preview player (which has its own dedicated PiP player).
    val mainPreviewClip = projectTransitionPlan.entryAt(state.playerPositionMs)?.clip
        ?: timelinePreviewClip(state.project?.clips.orEmpty(), state.playerPositionMs)
    val aiTargetVideo = resolveAiTargetClip(currentSelectedClip, state.selectedClipId, mainPreviewClip)

    // Overlay media-kind probe — SINGLE source of truth for every
    // consumer (the player binding below, photoClip + PiP canvas in
    // EditorPreviewSection, which receives this map as a param). The
    // map is tri-state: true = video, false = image (positive
    // evidence), ABSENT = pending OR unanswerable (never defaulted
    // to image). One shared map means the binding and the preview
    // section can never disagree about a clip's kind (no lag, no
    // wrong-path flash): both read the same map value from the same
    // composition snapshot. Probes ALL overlay clips (hidden
    // layers included) so a selected clip always resolves.
    var overlayIsVideo by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    val allOverlayClips = remember(state.project?.clips) {
        state.project?.clips?.filter { it.isOverlayLayerClip } ?: emptyList()
    }
    LaunchedEffect(allOverlayClips.map { Triple(it.id, it.uri, it.name) }) {
        allOverlayClips.forEach { clip ->
            if (!overlayIsVideo.containsKey(clip.id)) {
                // Retry a few times for transient provider/permission timing.
                // The probe still stores only positive evidence, with the
                // picker display name as a final fallback for known file types.
                val retryDelaysMs = longArrayOf(250L, 750L, 1_500L)
                var isVideo: Boolean? = null
                for (attempt in 0..retryDelaysMs.size) {
                    isVideo = com.apexstudio.app.data.media.OverlayMediaProbe.isVideo(
                        context, clip.uri, clip.name
                    )
                    if (isVideo != null) break
                    if (attempt < retryDelaysMs.size) delay(retryDelaysMs[attempt])
                }
                // Store only definite answers; unresolved files remain unknown,
                // never silently routed to the image decoder.
                if (isVideo != null) {
                    overlayIsVideo = overlayIsVideo + (clip.id to isVideo)
                }
            }
        }
    }
    // The probe is authoritative, but a plain file URI with a known
    // extension must not wait for (or fail because) a retriever cannot
    // answer: fill the gap so the PiP player binding and canvas render
    // the real media immediately. Definite probe results still win.
    val effectiveOverlayIsVideo = remember(allOverlayClips, overlayIsVideo) {
        effectiveOverlayVideoHints(allOverlayClips, overlayIsVideo)
    }
    LaunchedEffect(
        exoPlayer, mainPreviewClip?.id, mainPreviewClip?.uri, mainPreviewClip?.trimStartMs,
        mainPreviewClip?.trimEndMs, projectTransitionPlan, transitionPreviewReady
    ) {
        val player = exoPlayer ?: return@LaunchedEffect
        val clip = mainPreviewClip
        if (clip == null) {
            vm.setVideoSize(0, 0)
            try {
                player.stop()
                player.clearMediaItems()
            } catch (_: Exception) {}
            vm.setPlayerReady(true)
            return@LaunchedEffect
        }
        // Still-image clips are rendered by PhotoClipPreview (Compose),
        // not ExoPlayer — feeding a JPEG to the player would just error.
        val isPhotoClip = clip.type == ClipType.IMAGE
        if (isPhotoClip) {
            vm.setVideoSize(0, 0)
            try {
                player.stop()
                player.clearMediaItems()
            } catch (_: Exception) {}
            vm.setPlayerReady(true)
            vm.setPlayerDuration(clip.durationMs)
            return@LaunchedEffect
        }
        val playableUri = MediaUriResolver.resolvePlayableUri(context, clip.uri)
        // MediaItem.fromUri leaves mediaId at the shared default, so
        // comparing mediaIds can never distinguish two clips — after
        // the first clip, selecting/adding a different clip NEVER
        // replaced the player's media (playhead kept following the old
        // clip). Compare the resolved URIs instead, and tag the item
        // with the clip id so future comparisons are exact.
        val mediaItem = androidx.media3.common.MediaItem.Builder()
            .setUri(playableUri)
            .setMediaId(clip.id)
            .build()
        val currentUri = player.currentMediaItem?.localConfiguration?.uri
        if (currentUri != playableUri || player.currentMediaItem?.mediaId != clip.id) {
            try {
                vm.setPlayerReady(false)
                // Dimensions belong to the previously decoded item until the
                // new player's onVideoSizeChanged callback arrives.
                vm.setVideoSize(0, 0)
                // Rebinding after a cross-clip seek must retain the requested
                // project position, not jump back to the source trim head.
                bindEditorPreviewItem(player, mediaItem, clip, state.project?.clips.orEmpty(),
                    vm.playerPositionFlow.value, state.isPlaying && !transitionPreviewReady,
                    projectTransitionPlan)
            } catch (e: Exception) {
                Log.e("EditorScreen", "player.prepare() failed", e)
            }
            vm.setPlayerDuration(clip.durationMs)
        }
    }

    LaunchedEffect(exoPlayer, state.playbackSpeed, mainPreviewClip?.id, mainPreviewClip?.speedMultiplier) {
        val player = exoPlayer ?: return@LaunchedEffect
        try {
            val speed = com.apexstudio.app.domain.model.SpeedCurveMath.sanitizeConstantSpeed(
                mainPreviewClip?.speedMultiplier ?: state.playbackSpeed
            )
            player.playbackParameters = androidx.media3.common.PlaybackParameters(speed)
        } catch (e: Exception) {
            Log.e("EditorScreen", "Failed to set playback speed", e)
        }
    }

    // Editing a PiP layer must not change the background video's audio gain.
    // The original-video mute flag affects only this V1 source player; extracted A0 tracks
    // are rendered by AudioPlaybackManager and retain their independent track mute state.
    LaunchedEffect(exoPlayer, mainPreviewClip?.id, mainPreviewClip?.volume, audioState.isMuted) {
        val player = exoPlayer ?: return@LaunchedEffect
        try {
            player.volume = sourceVideoPreviewVolume(mainPreviewClip?.volume ?: 1f, audioState.isMuted)
        } catch (e: Exception) {
            Log.e("EditorScreen", "Failed to set clip volume", e)
        }
    }

    // Clean Voice + Isolate Voice (per-clip voice cleanup): the preview
    // runs the SAME DenoiseAudioProcessor class the export uses, so what
    // you hear is exactly what bakes into the MP4. The shared processor
    // already sits in the player's audio chain (DenoiseRenderersFactory),
    // so toggling/sliding just flips its runtime fields — it takes effect
    // on the next queued audio buffer, no player rebuild, no seek.
    // Sync global Audio Studio DSP settings live to the preview audio sink.
    LaunchedEffect(
        audioState.lowEQ,
        audioState.midEQ,
        audioState.highEQ,
        audioState.reverbEnabled,
        audioState.reverbPreset,
        audioState.echoEnabled,
        audioState.bassBoostEnabled,
        audioState.bassBoostStrength,
    ) {
        voiceEffectsProcessor.settings =
            com.apexstudio.app.data.audio.VoiceEffectsAudioProcessor.Settings(
                lowEQ = audioState.lowEQ,
                midEQ = audioState.midEQ,
                highEQ = audioState.highEQ,
                reverbEnabled = audioState.reverbEnabled,
                reverbPreset = audioState.reverbPreset,
                echoEnabled = audioState.echoEnabled,
                bassBoostEnabled = audioState.bassBoostEnabled,
                bassBoostStrength = audioState.bassBoostStrength,
            )
    }

    LaunchedEffect(
        mainPreviewClip?.id,
        mainPreviewClip?.denoiseEnabled,
        mainPreviewClip?.denoiseStrength,
        mainPreviewClip?.voiceIsolateStrength,
        state.voiceIsolatePanelOpen,
        state.voiceIsolateTargetClipId,
        state.voiceIsolateDraftStrength,
        state.voiceIsolateCompareOriginal
    ) {
        val clip = mainPreviewClip ?: return@LaunchedEffect
        val isolatingThisClip = state.voiceIsolatePanelOpen &&
            state.voiceIsolateTargetClipId == clip.id
        val compareOriginal = isolatingThisClip && state.voiceIsolateCompareOriginal
        val isolateStrength = when {
            compareOriginal -> 0f
            isolatingThisClip -> state.voiceIsolateDraftStrength
            else -> clip.voiceIsolateStrength
        }
        val denoiseEnabled = if (compareOriginal) false else clip.denoiseEnabled
        denoiseProcessor.denoiseSettings =
            com.apexstudio.app.data.audio.DenoiseSettings(
                enabled = denoiseEnabled || isolateStrength > 0f,
                strength = clip.denoiseStrength,
                isolateStrength = isolateStrength
            )
    }

    val activePreset: com.apexstudio.app.data.filter.FilterPreset? = remember(state.activeFilterId, state.customImportedLuts, downloadedFilterRegistryVersion) {
        state.activeFilterId?.let { id ->
            filterEngine.manifest.filters.firstOrNull { it.id == id }
                ?: state.customImportedLuts.firstOrNull { it.id == id }
        }
    }
    val activeDownloadedFx by produceState<com.apexstudio.app.data.fx.DownloadedFxEffect?>(
        initialValue = null,
        key1 = state.activeFxId,
        key2 = downloadedFxProfiles
    ) {
        // Explicit verified lookup: findVerified re-checks the installed
        // entry's digest on the IO dispatcher and invalidates stale packs;
        // composition itself never touches disk.
        value = null
        value = com.apexstudio.app.data.fx.DownloadedEffectRepository.findVerified(state.activeFxId)
    }
    val previewGpuFilterConfig = mainPreviewClip
        ?.takeIf { it.type == ClipType.VIDEO }
        ?.gpuFilterConfig
        ?: com.apexstudio.app.domain.model.GpuFilterConfig()
    val previewGpuFilterIntensity = remember {
        java.util.concurrent.atomic.AtomicReference(previewGpuFilterConfig.filterIntensity)
    }
    // Live beauty slider values, read per frame by BeautyGlEffect so
    // Glow/Lips/Teeth/Warmth drags show immediately without a GL
    // chain reinstall (see gpuFilterConfigPreviewKey).
    val liveBeautySettings = remember {
        java.util.concurrent.atomic.AtomicReference(previewGpuFilterConfig.beauty)
    }
    SideEffect { liveBeautySettings.set(previewGpuFilterConfig.beauty) }
    // Live grade slider values (Temperature/Tint/Exposure/Contrast/
    // Saturation/...), read per frame by AdjustmentsGlEffect providers
    // so dragging a Colour slider changes the preview immediately
    // without a GL chain reinstall (Prince, 19 Dec 2026: sliders
    // looked dead). The adjustments mapping is cached by config
    // instance so providers do not allocate per frame.
    val liveGpuFilterConfig = remember {
        java.util.concurrent.atomic.AtomicReference(previewGpuFilterConfig)
    }
    SideEffect { liveGpuFilterConfig.set(previewGpuFilterConfig) }
    val liveGpuAdjustments = remember { LiveGpuAdjustments(liveGpuFilterConfig) }
    // Live Magic Studio values for the preview GL stage (see
    // LiveMagicPreview): sliders change uniforms per frame, the
    // chain reinstalls only when the stage appears/disappears.
    val liveMagicPreview = remember { LiveMagicPreview() }
    SideEffect {
        liveMagicPreview.update(state.magicConfig, state.magicCompareMode, state.magicCompareSplit)
    }
    val magicStageActive = magicPreviewStageActive(state.magicConfig)
    // Stabilization analysis finishing (gyro or software) must rebuild
    // the preview chain so the correction node appears without the
    // user touching another control.
    val stabilizationCacheVersion by
        com.apexstudio.app.data.stabilization.StabilizationCache.version.collectAsState()
    val globalFilterIntensity = remember {
        java.util.concurrent.atomic.AtomicReference(state.filterIntensity)
    }
    SideEffect {
        previewGpuFilterIntensity.set(previewGpuFilterConfig.filterIntensity)
        globalFilterIntensity.set(state.filterIntensity)
    }
    val previewGpuFilterStageConfig = gpuFilterConfigPreviewKey(previewGpuFilterConfig)
    val sharedPreviewClip = mainPreviewClip?.let { clip -> state.project?.sharedVideoClip(clip.id) }
    val selectedKeyframes = mainPreviewClip?.keyframes
    // Mega preview grade/FX substitution (main-track target): the
    // preview preset's payload replaces the saved grade/FX in the
    // effect chain only. state.adjustments / state.activeFxId —
    // the persisted values autosave writes — are never touched.
    val megaPreviewOnMain = megaPreview?.takeIf {
        it.clipId == mainPreviewClip?.id && mainPreviewClip?.trackIndex == 0
    }
    val effectiveAdjustments = remember(state.adjustments, megaPreviewOnMain) {
        val grade = megaPreviewOnMain?.preset?.grade
        if (grade == null) state.adjustments else {
            val graded =
            AdjustPresetUi(
                id = megaPreviewOnMain.preset.id, name = megaPreviewOnMain.preset.name,
                category = megaPreviewOnMain.preset.category.label,
                brightness = grade.brightness, contrast = grade.contrast,
                saturation = grade.saturation, highlights = grade.highlights,
                shadows = grade.shadows, warmth = grade.warmth, tint = grade.tint,
                clarity = grade.clarity, sharpness = grade.sharpness,
                vignette = grade.vignette, vibrance = grade.vibrance, blacks = grade.blacks
            ).toAdjustments(state.adjustments)
            val wipe = megaPreviewOnMain.wipePosition
            if (wipe == null) graded else graded.copy(
                splitMode = 2, splitPosition = wipe, splitFeather = 0.01f
            )
        }
    }
    val effectiveAdjustmentsCompareMode =
        state.adjustmentsCompareMode && megaPreviewOnMain?.preset?.grade == null
    // Live grade values for the preview GL chain (Prince, 11 Dec 2026:
    // "yeh dono feature kaam nahi kar rahe" — Colour Adjust sliders and
    // Auto enhance). The matrix/shader stages read this ref every frame,
    // so dragging a slider only changes uniforms. Previously the whole
    // effect list was rebuilt (and reinstalled via setVideoEffects) on
    // EVERY slider tick: on mid-range hardware the GL pipeline never
    // settled, the picture looked unchanged while playing, and the
    // churn could kill the preview with a frame-processing error when
    // Auto enhance flipped the shader stage on. Same AtomicReference
    // pattern as previewGpuFilterIntensity above.
    val liveAdjustments = remember {
        java.util.concurrent.atomic.AtomicReference(effectiveAdjustments)
    }
    SideEffect { liveAdjustments.set(effectiveAdjustments) }
    // Structural shape of the grade chain: the effect list only needs a
    // rebuild when a stage appears/disappears, not when values move.
    val adjustmentsStageActive = !effectiveAdjustments.isDefault
    val adjustmentsShaderStageActive = effectiveAdjustments.hasNonMatrixAdjustments
    val effectiveFxId = megaPreview?.preset?.fxId ?: state.activeFxId
    val effectiveFxIntensity = megaPreview?.preset?.fxId
        ?.let { megaPreview.preset.fxIntensity } ?: state.fxIntensity
    val activePackFx by produceState<com.apexstudio.app.data.effects.PackEffectSpec?>(
        initialValue = null,
        key1 = effectiveFxId
    ) {
        value = null
        if (com.apexstudio.app.data.effects.PackEffectsRegistry
                .isPackEffectId(effectiveFxId)
        ) {
            value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.apexstudio.app.data.effects.PackEffectsRegistry
                    .byId(context, effectiveFxId)
            }
        }
    }
    val activeAeFx by produceState<com.apexstudio.app.data.aelaghari.AePreset?>(
        initialValue = null,
        key1 = effectiveFxId
    ) {
        value = com.apexstudio.app.data.aelaghari.AeLaghariPack.find(effectiveFxId)
    }
    val globalFxBinding = remember(
        effectiveFxId, activeDownloadedFx, activePackFx, activeAeFx,
        effectiveFxIntensity, state.fxSpeed
    ) {
        globalFxPreviewBinding(
            effectiveFxId, activeDownloadedFx, effectiveFxIntensity,
            state.fxSpeed, activePackFx, activeAeFx
        )
    }
    val projectColorGrade = state.project?.colorStudioGrade
    var colorPreviewFailureNotified by rememberSaveable(projectId, projectColorGrade) { mutableStateOf(false) }
    fun reportColorPreviewFailure(message: String) {
        scope.launch {
            if (!colorPreviewFailureNotified) {
                try {
                    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_LONG).show()
                    colorPreviewFailureNotified = true
                } catch (failure: Exception) {
                    Log.w("EditorScreen", "Project Color preview warning could not be shown", failure)
                }
            }
        }
    }
    val shouldGradeMainPreview = mainPreviewClip?.isProjectColorGradeTarget() == true
    // Adjustment layers: resolve the stack at the playhead (project-timeline
    // time). The resolver is stateless, so scrubbing across a boundary in
    // either direction restores the correct stack; the effect list is only
    // rebuilt when the stack key (active layer ids) changes.
    val adjustmentProject = state.project
    val adjustmentStack = remember(adjustmentProject, state.playerPositionMs) {
        adjustmentProject?.let {
            com.apexstudio.app.domain.color.AdjustmentStackResolver.resolve(it, state.playerPositionMs)
        }
    }
    val adjustmentStackKey = adjustmentStack?.stackKey ?: ""
    val projectColorEffects by produceState<List<androidx.media3.common.Effect>>(
        initialValue = emptyList(), projectColorGrade, shouldGradeMainPreview,
        adjustmentStackKey, adjustmentProject?.adjustmentLayers
    ) {
        value = emptyList()
        if (!shouldGradeMainPreview) return@produceState
        val project = adjustmentProject ?: return@produceState
        val grade = projectColorGrade
        if (grade == null && adjustmentStack?.isLegacyPath != false) return@produceState
        value = withContext(Dispatchers.Default) {
            if (adjustmentStack?.isLegacyPath != false) {
                // Legacy path: no active layers -> exactly the pre-feature behaviour.
                val legacyGrade = grade ?: return@withContext emptyList()
                safeProjectColorStudioPreviewEffects(
                    legacyGrade,
                    createEffects = {
                        com.apexstudio.app.data.color.createColorStudioVideoEffects(context.applicationContext, legacyGrade)
                    },
                    onInvalidGrade = { failure ->
                        Log.w("EditorScreen", "Invalid persisted Color grade; main preview effect was skipped", failure)
                        reportColorPreviewFailure("Your saved colour look couldn't be loaded. Open Colour Studio and apply it again.")
                    },
                    onFailure = { failure ->
                        Log.e("EditorScreen", "Project Color grade preview could not be prepared", failure)
                        reportColorPreviewFailure("The colour look couldn't be shown in preview. Your saved look is unchanged.")
                    }
                )
            } else {
                try {
                    com.apexstudio.app.data.color.createAdjustmentStackVideoEffects(
                        context.applicationContext, project, state.playerPositionMs
                    )
                } catch (cancelled: java.util.concurrent.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    Log.e("EditorScreen", "Adjustment layer preview could not be prepared", failure)
                    reportColorPreviewFailure("The colour layer couldn't be shown in preview. Your edits are saved.")
                    emptyList()
                }
            }
        }
    }
    val transitionColorGradeTargetClips = remember(projectTransitionPlan) {
        projectTransitionPlan.entries.map { it.clip }.distinctBy { it.id }
    }
    val transitionProjectColorEffectsByClipId by produceState<
        Map<String, List<androidx.media3.common.Effect>>
    >(initialValue = emptyMap(), projectColorGrade, transitionColorGradeTargetClips, adjustmentProject?.adjustmentLayers) {
        value = emptyMap()
        val project = adjustmentProject ?: return@produceState
        val grade = projectColorGrade
        val hasLayers = com.apexstudio.app.domain.color.AdjustmentStackResolver.hasActiveLayers(project)
        if (grade == null && !hasLayers) return@produceState
        if (transitionColorGradeTargetClips.isEmpty()) return@produceState
        value = withContext(Dispatchers.Default) {
            projectColorGradeEffectsByClipId(transitionColorGradeTargetClips) { clip ->
                // Transition preview resolves the stack at the clip's timeline
                // midpoint (the segment-constant approximation export will use).
                val entry = projectTransitionPlan.entries.firstOrNull { it.clip.id == clip.id }
                val midMs = entry?.let { it.timelineStartMs + it.durationMs / 2 } ?: 0L
                val stack = com.apexstudio.app.domain.color.AdjustmentStackResolver.resolve(project, midMs)
                if (!stack.isLegacyPath) {
                    try {
                        com.apexstudio.app.data.color.createAdjustmentStackVideoEffects(
                            context.applicationContext, project, midMs
                        )
                    } catch (failure: Exception) {
                        Log.e("EditorScreen", "Adjustment layer transition preview failed for ${clip.id}", failure)
                        emptyList()
                    }
                } else if (grade != null) {
                    safeProjectColorStudioPreviewEffects(
                        grade,
                        createEffects = {
                            com.apexstudio.app.data.color.createColorStudioVideoEffects(context.applicationContext, grade)
                        },
                        onInvalidGrade = { failure ->
                            Log.w("EditorScreen", "Invalid persisted Color grade; transition preview effect was skipped for ${clip.id}", failure)
                            reportColorPreviewFailure("Your saved colour look couldn't be loaded. Open Colour Studio and apply it again.")
                        },
                        onFailure = { failure ->
                            Log.e("EditorScreen", "Project Color grade preview failed for ${clip.id}", failure)
                            reportColorPreviewFailure("The colour look couldn't be shown in preview. Your saved look is unchanged.")
                        }
                    )
                } else {
                    emptyList()
                }
            }
        }
    }

    // Pin & Sway preview: the effect reads the latest clip/settings
    // through this ref every frame, so dragging a pin or tapping a
    // style updates the warp live without rebuilding the effect chain.
    // The chain only rebuilds when the clip or "has movement" flips.
    val pinSwayPreviewClip by rememberUpdatedState(
        mainPreviewClip?.takeIf { it.isPinSwayTarget() }
    )
    val pinSwayHasMovement = pinSwayPreviewClip?.pinSway?.hasMovement == true
    val cameraTrackingPreviewClip by rememberUpdatedState(
        mainPreviewClip?.takeIf { it.isCameraTrackingTarget() }
    )
    val cameraTrackingActive = cameraTrackingPreviewClip?.cameraTracking?.isActive == true
    val currentEffects = remember(
        pinSwayPreviewClip?.id,
        pinSwayHasMovement,
        cameraTrackingPreviewClip?.id,
        cameraTrackingActive,
        activePreset,
        downloadedFilterRegistryVersion,
        previewGpuFilterStageConfig,
        mainPreviewClip?.stabilization,
        stabilizationCacheVersion,
        state.gpuFilterCompareMode,
        state.lutCompareMode,
        globalFxBinding,
        adjustmentsStageActive,
        adjustmentsShaderStageActive,
        effectiveAdjustmentsCompareMode,
        selectedKeyframes,
        sharedPreviewClip,
        projectColorEffects,
        megaPreviewOnMain,
        magicStageActive,
        lowEndMode
    ) {
        buildList<androidx.media3.common.Effect> {
            // Match project export's per-clip LUT/adjustment stages when the
            // config is entirely representable by Media3. Keep profile-only
            // and GPU-only stylists on their explicit Compose fallback path.
            // Grade/beauty/stabilization stages install for every
            // non-default config, profile configs included: export
            // renders them regardless of activeProfileId, and gating
            // preview on gpuFilterConfigUsesMedia3 left Colour and
            // Beauty Glow sliders with no live preview after any
            // one-tap look (Prince, 19 Dec 2026). Stabilization-only
            // clips (default grade) still get their node.
            if (!state.gpuFilterCompareMode &&
                (!previewGpuFilterConfig.isDefault ||
                    mainPreviewClip?.stabilization?.enabled == true)
            ) {
                // OneTap viral looks render LUT+grade in
                // EditorPreviewArea's viral pipeline; adding them here
                // too would double-apply. Beauty/stabilization below
                // are not in that pipeline and always install here.
                val viralOwnsGrade = com.apexstudio.app.data.filter.OneTapLooks
                    .isOneTapId(previewGpuFilterConfig.activeProfileId)
                if (!viralOwnsGrade) previewGpuFilterConfig.filterPresetId
                    ?.let { com.apexstudio.app.data.filter.FilterManifest.presetById(it) }
                    ?.let { preset ->
                        add(com.apexstudio.app.data.filter.LutFilterGlEffect(
                            context, preset,
                            intensityProvider = { previewGpuFilterIntensity.get() },
                            // Filter animations (Wave 4 D): same ratio formula
                            // + keyframe sampling as export, so preview and
                            // export render identical intensity-over-time.
                            presentationTimeIntensityProvider = sharedPreviewClip?.let { typed ->
                                { timeUs ->
                                    val projectMs = mainPreviewClip?.let { clip ->
                                        com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                                            state.project?.clips.orEmpty(), clip, timeUs / 1_000L
                                        )
                                    } ?: timeUs / 1_000L
                                    com.apexstudio.app.data.animation.FilterAnimationTemplates.effectiveGpuFilterIntensity(
                                        gpuBase = previewGpuFilterConfig.filterIntensity,
                                        clipBase = typed.filterIntensity,
                                        absoluteAt = typed.filterIntensityAt(projectMs),
                                        hasKeyframes = typed.filterKeyframes.isNotEmpty()
                                    )
                                }
                            }
                        ))
                    }
                val perClipAdjustments = previewGpuFilterConfig.toProjectExportAdjustments()
                if (!viralOwnsGrade && !perClipAdjustments.isDefault) {
                    // Live providers: slider ticks only change uniforms,
                    // never reinstall the chain (stage key is normalized
                    // to an on/off marker in gpuFilterConfigPreviewKey).
                    add(liveAdjustmentsGlEffect(perClipAdjustments, liveGpuAdjustments))
                }
                // Stabilization: same factory call as export (parity by
                // construction); contributes no node unless an analyzed
                // gyro track is cached for this clip.
                com.apexstudio.app.data.effect.StabilizationGlEffectFactory
                    .createForPreview(mainPreviewClip)?.let { add(it) }
                // Beauty: same factory call as export (parity by construction),
                // with the same source-checked cache lookup as export.
                com.apexstudio.app.data.filter.BeautyGlEffectFactory.create(
                    previewGpuFilterConfig.beauty,
                    mainPreviewClip?.let {
                        com.apexstudio.app.data.ar.BeautyFaceCache.get(it.id, it.uri)
                    },
                    settingsProvider = { liveBeautySettings.get() }
                )?.let { add(it) }
            }
            if (!state.lutCompareMode && activePreset != null) {
                add(
                    com.apexstudio.app.data.filter.LutFilterGlEffect(
                        context, activePreset, intensityProvider = { globalFilterIntensity.get() },
                        splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() },
                        presentationTimeIntensityProvider = sharedPreviewClip?.let { typed ->
                            { timeUs ->
                                val projectMs = mainPreviewClip?.let { clip ->
                                    com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                                        state.project?.clips.orEmpty(), clip, timeUs / 1_000L
                                    )
                                } ?: timeUs / 1_000L
                                globalFilterIntensity.get() * typed.filterIntensityAt(projectMs) * typed.lutIntensityAt(projectMs)
                            }
                        }
                    )
                )
            }
            if (!state.lutCompareMode && !effectiveAdjustmentsCompareMode && adjustmentsStageActive) {
                // Live matrix: recomputed from the latest slider values
                // each frame (cached by adjustments instance), so the
                // grade moves with the slider instead of reinstalling
                // the whole GL chain per tick.
                var cachedFor: com.apexstudio.app.domain.model.VideoAdjustments? = null
                var cachedMatrix: FloatArray? = null
                add(com.apexstudio.app.data.filter.ColorMatrixGlEffect(splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() }) {
                    val current = liveAdjustments.get()
                    if (current !== cachedFor) {
                        cachedFor = current
                        cachedMatrix = com.apexstudio.app.data.filter.FilterColorMatrix
                            .getCombinedMatrix(
                                filterId = null,
                                intensity = 0f,
                                adjustments = current
                            )
                    }
                    cachedMatrix ?: com.apexstudio.app.data.filter.FilterColorMatrix
                        .getCombinedMatrix(filterId = null, intensity = 0f, adjustments = current)
                })
            }
            // Video Adjustments v2: the non-matrix adjustments
            // (highlights/shadows/sharpness/fade/vignette/grain/lightness/
            // whites/blacks/hue/vibrance/clarity/denoise/selective HSL) can't be expressed
            // as a color matrix, so they run in the live GL shader below.
            // Base = all-default VideoAdjustments so the matrix-covered
            // knobs don't double-apply; only the v2 providers are live.
            if (!state.lutCompareMode && !effectiveAdjustmentsCompareMode &&
                adjustmentsShaderStageActive
            ) {
                // Providers read the live ref, never a captured snapshot:
                // a snapshot froze the shader stage at rebuild time and
                // forced a chain reinstall for every slider move.
                add(
                    com.apexstudio.app.data.adjust.AdjustmentsGlEffect(
                        adjustments = com.apexstudio.app.domain.model.VideoAdjustments(),
                        highlightsProvider = { liveAdjustments.get().highlights },
                        shadowsProvider = { liveAdjustments.get().shadows },
                        sharpnessProvider = { liveAdjustments.get().sharpness },
                        fadeProvider = { liveAdjustments.get().fade },
                        vignetteProvider = { liveAdjustments.get().vignette },
                        grainProvider = { liveAdjustments.get().grain },
                        lightnessProvider = { liveAdjustments.get().lightness },
                        whitesProvider = { liveAdjustments.get().whites },
                        blacksProvider = { liveAdjustments.get().blacks },
                        hueProvider = { liveAdjustments.get().hue },
                        vibranceProvider = { liveAdjustments.get().vibrance },
                        clarityProvider = { liveAdjustments.get().clarity },
                        denoiseProvider = { liveAdjustments.get().denoise },
                        selectiveHslProvider = { liveAdjustments.get().selectiveHsl },
                            hslAreaProvider = { liveAdjustments.get().hslArea },
                        // Project-wide Colour Match, live; a per-clip match wins
                        // so the two never stack on the same frame.
                        colorMatchProvider = {
                            if (liveGpuAdjustments.get().colorMatch != null) null
                            else liveAdjustments.get().colorMatch
                        },
                        colorMatchIntensityProvider = { liveAdjustments.get().colorMatchIntensity },
                        splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() }
                    )
                )
            }
            globalFxBinding?.createEffect()?.let(::add)
            addAll(projectColorEffects)
            // Magic Studio on decoded pixels, same shader as export.
            // Before this the preview was a Compose blend overlay
            // over the video surface and Apply changed nothing
            // (Prince, 20 Dec 2026).
            if (magicStageActive && !lowEndMode) add(liveMagicGlEffect(liveMagicPreview))
            // Pin & Sway warp on the footage, before the keyframe
            // transform moves the whole picture — the same position
            // and effect both export paths use. Presentation time in
            // the preview is source time; map it to clip-local output
            // time, the clock pin spots are stored in.
            if (pinSwayHasMovement) {
                add(com.apexstudio.app.data.effect.PinSwayGlEffect(
                    settingsProvider = {
                        pinSwayPreviewClip?.pinSway
                            ?: com.apexstudio.app.domain.model.PinSwaySettings()
                    },
                    clipLocalMsAtPresentationTimeUs = { timeUs ->
                        pinSwayPreviewClip?.let { clip ->
                            com.apexstudio.app.domain.model.ClipTimeMapping
                                .outputOffsetAtSourceTime(clip, timeUs / 1_000L)
                        } ?: timeUs / 1_000L
                    }
                ))
            }
            // Camera Tracking & synchronized Face Effect (same GL stage & clock as export).
            if (cameraTrackingActive && !lowEndMode) {
                add(com.apexstudio.app.data.effect.CameraTrackingGlEffect(
                    settingsProvider = {
                        cameraTrackingPreviewClip?.cameraTracking
                            ?: com.apexstudio.app.domain.model.CameraTrackingSettings()
                    },
                    clipLocalMsAtPresentationTimeUs = { timeUs ->
                        cameraTrackingPreviewClip?.let { clip ->
                            com.apexstudio.app.domain.model.ClipTimeMapping
                                .outputOffsetAtSourceTime(clip, timeUs / 1_000L)
                        } ?: timeUs / 1_000L
                    }
                ))
            }
            val hasSharedAnimation = sharedPreviewClip?.let {
                it.animationKeyframeTimes().isNotEmpty() || it.hasClipAnimation()
            } == true
            // Mega preview transform: sample the preset's own track
            // looping over its window, through the same GL effect
            // apply uses. The shared typed clip is withheld during
            // preview so its saved animation cannot override the
            // preset track (apply replaces the track, so preview
            // replacing it is the honest picture).
            val megaTransformPreview = megaPreviewOnMain?.takeIf {
                it.preset.hasTransformKeyframes
            }
            if (megaTransformPreview != null ||
                (selectedKeyframes != null && !selectedKeyframes.isEmpty()) || hasSharedAnimation
            ) {
                val previewTrack = megaTransformPreview?.preset
                    ?.toKeyframeTrack(0L, megaTransformPreview.preset.durationMs)
                val trackRef = arrayOf(previewTrack ?: selectedKeyframes)
                add(
                    com.apexstudio.app.data.animation.KeyframeAnimationEffect(
                        trackProvider = { trackRef[0] ?: com.apexstudio.app.domain.model.KeyframeTrack() },
                        timeMsAtPresentationTimeUs = { timeUs ->
                            val projectMs = mainPreviewClip?.let { clip ->
                                com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                                    state.project?.clips.orEmpty(), clip, timeUs / 1_000L)
                            } ?: timeUs / 1_000L
                            if (megaTransformPreview == null) projectMs else {
                                val span = megaTransformPreview.preset.durationMs
                                    .coerceAtLeast(1L)
                                val cycle = span +
                                    com.apexstudio.app.presentation.viewmodel.MEGA_PREVIEW_REST_HOLD_MS
                                val rel = (projectMs - megaTransformPreview.windowStartMs)
                                    .coerceAtLeast(0L)
                                (rel % cycle).coerceAtMost(span)
                            }
                        },
                        sharedVideoClipProvider = {
                            if (megaTransformPreview != null) null else sharedPreviewClip
                        }
                    ).buildEffects().first()
                )
            }
        }
    }

    // ── Wave 3 smoothness: preview resolution scaling (gap report §3) ──
    // The preview is capped independently of export size: 720p single
    // track, 540p with 2+ video tracks or any GL effect/transition,
    // 360p under thermal throttling, with adaptive step-down on dropped
    // frames. See data/preview/PreviewResolutionPolicy.
    DisposableEffect(previewQuality) {
        previewQuality.start(context)
        onDispose { previewQuality.release() }
    }
    LaunchedEffect(previewQuality) {
        // Thermal status is polled while the editor is open (see
        // PreviewQualityController for why polling, not a listener).
        while (true) {
            previewQuality.pollThermal()
            kotlinx.coroutines.delay(5_000L)
        }
    }
    val previewVideoTrackCount = remember(state.project?.clips, effectiveOverlayIsVideo) {
        val clips = state.project?.clips.orEmpty()
        val mainTracks = clips.filter { it.type == ClipType.VIDEO }.map { it.trackIndex }.distinct().size
        val overlayTracks = if (effectiveOverlayIsVideo.values.any { it }) 1 else 0
        mainTracks + overlayTracks
    }
    val previewHasGlWork = currentEffects.isNotEmpty() || projectTransitionPlan.transitions.isNotEmpty()
    LaunchedEffect(previewVideoTrackCount, previewHasGlWork) {
        previewQuality.onBaseInputsChanged()
    }
    LaunchedEffect(
        exoPlayer, overlayPlayer, transitionPreviewPlayer,
        previewQualityRevision, previewScrubbing,
        previewVideoTrackCount, previewHasGlWork,
        state.videoWidth, state.videoHeight,
        videoSettingsPrefs.previewQuality,
        lowEndMode,
    ) {
        // Settings > Premium Editor Options / Video preview quality biases
        // the policy inputs: High asks for the top (720p) tier even with
        // layered/GL work, Balanced caps at the 540p tier for smoothness,
        // Auto leaves the policy untouched. Low-End Performance Mode adds
        // the explicit 720P/540P choices and a 540p Auto baseline. Thermal
        // throttling and the dropped-frame downgrader still apply on top,
        // so High/720P can still step down on a hot/struggling phone rather
        // than stutter. Preview resolution never writes export settings.
        val previewQualityPref = com.apexstudio.app.data.preview.PreviewQualityOptions
            .canonical(videoSettingsPrefs.previewQuality, lowEndMode)
        val size = com.apexstudio.app.data.preview.PreviewResolutionPolicy.resolve(
            // Preview resolution never writes export settings: export keeps
            // its own resolution/fps/quality.
            com.apexstudio.app.data.preview.PreviewPolicyInputs(
                videoTrackCount = if (previewQualityPref == "High") 1 else previewVideoTrackCount,
                hasActiveGlEffectOrTransition = when (previewQualityPref) {
                    "High" -> false
                    "Balanced" -> true
                    else -> previewHasGlWork
                },
                isThermalThrottling = false,
                isScrubbing = previewScrubbing,
                sourceWidth = state.videoWidth,
                sourceHeight = state.videoHeight,
                sourceFps = exoPlayer?.videoFormat?.frameRate?.takeIf { it > 0f },
                previewQuality = previewQualityPref,
                lowEndMode = lowEndMode,
            )
        )
        previewTierSize = size
        // TrackSelectionParameters is a selection constraint, not a
        // scaler: for adaptive/multi-rendition sources it keeps decode
        // at or below the cap, and the frame-rate cap is honoured by
        // the renderer. Bridge segments render at the capped size.
        // (True decode downscale for
        // single-rendition files is a documented follow-up.)
        val seekParams = if (previewScrubbing) {
            androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC
        } else {
            androidx.media3.exoplayer.SeekParameters.EXACT
        }
        // Typed as ExoPlayer: track-selection and seek-parameter
        // setters exist on the ExoPlayer interface, not on Player.
        // The transition segment player is an ExoPlayer too, so it
        // gets the same tier cap and scrub seek mode.
        listOfNotNull(exoPlayer, overlayPlayer, transitionPreviewPlayer).forEach { player ->
            val params = player.trackSelectionParameters.buildUpon()
                .setMaxVideoSize(size.width, size.height)
                .setMaxVideoFrameRate((size.maxFrameRate ?: Float.MAX_VALUE).toInt())
                .build()
            if (params != player.trackSelectionParameters) {
                player.setTrackSelectionParameters(params)
            }
            if (player.seekParameters != seekParams) {
                player.setSeekParameters(seekParams)
            }
        }
    }

    // [presentationOriginMs] is the project time that presentation
    // time zero corresponds to: 0 for the segment playlist's source
    // heads, the transition start for a bridge render (its mini
    // composition clock starts at the junction). Animated effects
    // (keyframes/mask/pin-sway/intensity) sample through this origin,
    // so a baked bridge matches export timing instead of freezing at
    // the clip head.
    fun buildTransitionPreviewEffects(
        presentationOriginMs: Long,
        onlyClipIds: Set<String>? = null
    ): Map<String, List<androidx.media3.common.Effect>> {
        val clips = state.project?.clips.orEmpty()
        val aspect = state.project?.videoAspectRatio?.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
        return projectTransitionPlan.entries
            .filter { onlyClipIds == null || it.clip.id in onlyClipIds }
            .associate { entry ->
            val clip = entry.clip
            val shared = state.project?.sharedVideoClip(clip.id)
            val clipGpuConfig = clip.gpuFilterConfig
            val projectTimeAtPresentationTimeUs: (Long) -> Long = { presentationTimeUs ->
                val originUs = presentationOriginMs.coerceAtLeast(0L) * 1_000L
                val itemLocalUs = com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                    presentationTimeUs + originUs, entry.timelineStartMs
                )
                val localOutputMs = (itemLocalUs / 1_000L).coerceIn(0L, entry.durationMs)
                val sourceTimeMs = entry.sourceTimeAtOutputOffset(localOutputMs)
                projectTransitionPlan.projectTimeAtSourceTime(clips, clip, sourceTimeMs)
                    ?: (entry.timelineStartMs + localOutputMs)
            }
            val effects = buildList<androidx.media3.common.Effect> {
                clip.faceCropTrack?.let { track ->
                    val config = com.apexstudio.app.data.effect.FaceCropRenderConfig(
                        track = track,
                        trimStartMs = entry.sourceStartMs,
                        trimEndMs = entry.sourceEndMs
                    )
                    add(com.apexstudio.app.data.effect.FaceCropGlEffect.forPreview(config.previewConfig()))
                }
                clip.videoCrop.takeUnless { it.isFullFrame }
                    ?.let { com.apexstudio.app.data.effect.VideoCropGlEffect.fromSettings(it) }
                    ?.let(::add)
                com.apexstudio.app.data.template.ProjectVideoPresets.colorEffect(clip.projectVideoEffectId)
                    ?.let(::add)
                addAll(com.apexstudio.app.data.effect.WorkspaceEffectGlEffect.createEffects(
                    clip.workspaceEffects,
                    entry.sourceStartMs,
                    shared?.takeIf { it.effectIntensityKeyframes.isNotEmpty() }?.let { typed ->
                        { timeUs -> typed.effectIntensityAt(projectTimeAtPresentationTimeUs(timeUs)) }
                    }
                ))
                if (!state.gpuFilterCompareMode &&
                    (!clipGpuConfig.isDefault || clip.stabilization.enabled)
                ) {
                    clipGpuConfig.filterPresetId
                        ?.let { com.apexstudio.app.data.filter.FilterManifest.presetById(it) }
                        ?.let { preset ->
                            add(com.apexstudio.app.data.filter.LutFilterGlEffect(
                                context, preset, clipGpuConfig.filterIntensity,
                                presentationTimeIntensityProvider = shared?.let { typed ->
                                    { timeUs ->
                                        com.apexstudio.app.data.animation.FilterAnimationTemplates.effectiveGpuFilterIntensity(
                                            gpuBase = clipGpuConfig.filterIntensity,
                                            clipBase = typed.filterIntensity,
                                            absoluteAt = typed.filterIntensityAt(projectTimeAtPresentationTimeUs(timeUs)),
                                            hasKeyframes = typed.filterKeyframes.isNotEmpty()
                                        )
                                    }
                                }
                            ))
                        }
                    val perClipAdjustments = clipGpuConfig.toProjectExportAdjustments()
                    if (!perClipAdjustments.isDefault) {
                        add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(perClipAdjustments))
                    }
                    com.apexstudio.app.data.effect.StabilizationGlEffectFactory
                        .createForPreview(clip)?.let(::add)
                    com.apexstudio.app.data.filter.BeautyGlEffectFactory.create(
                        clipGpuConfig.beauty,
                        com.apexstudio.app.data.ar.BeautyFaceCache.get(clip.id, clip.uri)
                    )?.let(::add)
                }
                if (!state.lutCompareMode && activePreset != null) {
                    add(com.apexstudio.app.data.filter.LutFilterGlEffect(
                        context,
                        activePreset,
                        intensityProvider = { globalFilterIntensity.get() },
                        splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() },
                        presentationTimeIntensityProvider = shared?.let { typed ->
                            { timeUs ->
                                globalFilterIntensity.get() * typed.filterIntensityAt(
                                    projectTimeAtPresentationTimeUs(timeUs)
                                ) * typed.lutIntensityAt(projectTimeAtPresentationTimeUs(timeUs))
                            }
                        }
                    ))
                }
                if (!state.lutCompareMode && !effectiveAdjustmentsCompareMode && adjustmentsStageActive) {
                    // Same live-value pattern as the main preview: the
                    // transition composition is expensive to rebuild,
                    // so slider moves only change uniforms.
                    var cachedFor: com.apexstudio.app.domain.model.VideoAdjustments? = null
                    var cachedMatrix: FloatArray? = null
                    add(com.apexstudio.app.data.filter.ColorMatrixGlEffect(splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() }) {
                        val current = liveAdjustments.get()
                        if (current !== cachedFor) {
                            cachedFor = current
                            cachedMatrix = com.apexstudio.app.data.filter.FilterColorMatrix
                                .getCombinedMatrix(
                                    filterId = null, intensity = 0f, adjustments = current
                                )
                        }
                        cachedMatrix ?: com.apexstudio.app.data.filter.FilterColorMatrix
                            .getCombinedMatrix(
                                filterId = null, intensity = 0f, adjustments = current
                            )
                    })
                    if (adjustmentsShaderStageActive) {
                        add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(
                            adjustments = com.apexstudio.app.domain.model.VideoAdjustments(),
                            highlightsProvider = { liveAdjustments.get().highlights },
                            shadowsProvider = { liveAdjustments.get().shadows },
                            sharpnessProvider = { liveAdjustments.get().sharpness },
                            fadeProvider = { liveAdjustments.get().fade },
                            vignetteProvider = { liveAdjustments.get().vignette },
                            grainProvider = { liveAdjustments.get().grain },
                            lightnessProvider = { liveAdjustments.get().lightness },
                            whitesProvider = { liveAdjustments.get().whites },
                            blacksProvider = { liveAdjustments.get().blacks },
                            hueProvider = { liveAdjustments.get().hue },
                            vibranceProvider = { liveAdjustments.get().vibrance },
                            clarityProvider = { liveAdjustments.get().clarity },
                            denoiseProvider = { liveAdjustments.get().denoise },
                            selectiveHslProvider = { liveAdjustments.get().selectiveHsl },
                            hslAreaProvider = { liveAdjustments.get().hslArea },
                            colorMatchProvider = {
                                if (clipGpuConfig.colorMatch != null) null
                                else liveAdjustments.get().colorMatch
                            },
                            colorMatchIntensityProvider = { liveAdjustments.get().colorMatchIntensity },
                        splitProvider = { com.apexstudio.app.data.filter.SplitApply(liveAdjustments.get().splitMode, liveAdjustments.get().splitPosition, liveAdjustments.get().splitFeather).sanitized() }
                        ))
                    }
                }
                globalFxBinding?.createEffect()?.let(::add)
                // Pin & Sway: same warp + clip-local clock as export.
                if (clip.isPinSwayTarget()) {
                    com.apexstudio.app.data.effect.PinSwayGlEffect.fromSettings(
                        clip.pinSway
                    ) { timeUs ->
                        (projectTimeAtPresentationTimeUs(timeUs) - entry.timelineStartMs)
                            .coerceAtLeast(0L)
                    }?.let(::add)
                }
                // Camera Tracking & synchronized Face Effect (same GL stage & clock as export).
                if (clip.isCameraTrackingTarget() && !lowEndMode) {
                    com.apexstudio.app.data.effect.CameraTrackingGlEffect.fromSettings(
                        clip.cameraTracking
                    ) { timeUs ->
                        (projectTimeAtPresentationTimeUs(timeUs) - entry.timelineStartMs)
                            .coerceAtLeast(0L)
                    }?.let(::add)
                }
                if (!clip.keyframes.isEmpty() || shared?.animationKeyframeTimes()?.isNotEmpty() == true ||
                    shared?.hasClipAnimation() == true
                ) {
                    add(com.apexstudio.app.data.animation.KeyframeAnimationEffect(
                        trackProvider = { clip.keyframes },
                        timeMsAtPresentationTimeUs = projectTimeAtPresentationTimeUs,
                        sharedVideoClipProvider = { shared }
                    ).buildEffects().first())
                }
                com.apexstudio.app.data.effect.MaskGlEffect.fromMask(
                    clip.mask,
                    clip.mask?.let { mask ->
                        { timeUs ->
                            val projectMs = projectTimeAtPresentationTimeUs(timeUs)
                            mask.resolveMaskAt((projectMs - entry.timelineStartMs).coerceAtLeast(0L))
                        }
                    }
                )?.let(::add)
                addAll(transitionProjectColorEffectsByClipId[clip.id].orEmpty())
                // Magic Studio baked into bridge segments and live on
                // source heads, same shader/provider as main preview.
                if (magicStageActive && !lowEndMode) add(liveMagicGlEffect(liveMagicPreview))
                val captions = clip.textOverlays.filter { it.text.isNotBlank() }
                if (captions.isNotEmpty()) {
                    add(com.apexstudio.app.data.effect.TextOverlayGlEffect(context, captions, aspect))
                }
                clip.stickers.forEach { sticker ->
                    if (sticker.isPngSticker()) {
                        add(com.apexstudio.app.data.effect.StickerGlEffect(context, sticker, aspect))
                    } else {
                        add(com.apexstudio.app.data.effect.TextOverlayGlEffect(
                            context,
                            com.apexstudio.app.data.export.projectEmojiStickerAsTextOverlay(sticker),
                            aspect
                        ))
                    }
                }
            }
            clip.id to effects
        }
    }
    val transitionPreviewEffectsByClipId = remember(
        projectTransitionPlan,
        state.project?.clips,
        state.project?.videoAspectRatio,
        activePreset,
        globalFxBinding,
        transitionProjectColorEffectsByClipId,
        state.filterIntensity,
        adjustmentsStageActive,
        adjustmentsShaderStageActive,
        effectiveAdjustmentsCompareMode,
        state.gpuFilterCompareMode,
        state.lutCompareMode,
        magicStageActive
    ) { buildTransitionPreviewEffects(0L) }

    val transitionPreviewEffectsRepresentable = projectTransitionPlan.entries.all { entry ->
        val clip = entry.clip
        clip.speedMultiplier == 1f && clip.speedPoints.isEmpty() &&
            gpuFilterConfigTransitionRepresentable(clip.gpuFilterConfig)
    }
    val transitionPreviewEligible = projectTransitionPlan.transitions.isNotEmpty() &&
        projectTransitionPlan.entries.all { it.clip.type == ClipType.VIDEO } &&
        transitionPreviewEffectsRepresentable &&
        !state.gpuFilterCompareMode && !state.lutCompareMode &&
        // AR/lens overlay draws over the transition player too, so it
        // never blocks transition preview (no false banner).
        state.coverText.isBlank() &&
        state.project?.signature == null && state.project?.stickers.orEmpty().isEmpty() &&
        state.project?.videoDrawings.orEmpty().isEmpty() &&
        projectTransitionPlan.transitions.all {
            com.apexstudio.app.data.gl.PackedTransitionGlEffect.supportsTransitionType(it.transition.type)
        }
    // While the Auto Templates panel is open the panel itself says
    // transitions bake into the export; the speed-blocker banner on
    // top of the playing preview only scares (Prince, 20 Dec 2026).
    val transitionPreviewNotice = if (projectTransitionPlan.transitions.isNotEmpty() && !transitionPreviewEligible && !state.autoTemplatePanelOpen) {
        com.apexstudio.app.data.export.transitionPreviewBlocker(
            plan = projectTransitionPlan,
            effectsRepresentable = transitionPreviewEffectsRepresentable,
            gpuFilterCompareMode = state.gpuFilterCompareMode,
            lutCompareMode = state.lutCompareMode,
            activeArFilterId = state.activeArFilterId,
            coverText = state.coverText,
            hasSignature = state.project?.signature != null,
            hasGlobalStickers = state.project?.stickers.orEmpty().isNotEmpty(),
            hasGlobalDrawings = state.project?.videoDrawings.orEmpty().isNotEmpty(),
        ).let { com.apexstudio.app.data.export.transitionPreviewNoticeText(it) }
            ?: if (state.gpuFilterCompareMode || state.lutCompareMode) null
            else "The transition won't play in preview. It will still be in your exported video."
    } else null
    // Prince, 17 Dec 2026: transition Apply ke baad junction par wahi
    // black screen. Ek first-frame timeout/error par failed flag latch
    // ho jata tha aur poori session source player har junction par naya
    // MediaItem bind karke black gap deta tha — transition dobara Apply
    // karne par bhi retry nahi hota tha. Ab: transition signature
    // badle to retry, aur failure ke baad limited auto-retry.
    val transitionSignature = projectTransitionPlan.transitions.map {
        Triple(it.from.clip.id, it.to.clip.id, it.transition.type + it.durationMs)
    }
    LaunchedEffect(transitionSignature) {
        transitionPreviewRetryCount = 0
        if (transitionPreviewPlayer == null) transitionPreviewFailed = false
    }
    // 19 Dec 2026: the timed auto-retry was the hang amplifier. Failover ->
    // 4s wait -> fresh player -> stall -> failover -> ... repeated
    // the black junction three times while the user was just trying to play.
    // A stalled preview graph is a device capability limit, not a
    // transient: latch it for this transition signature. Retry is explicit —
    // change/re-apply the transition (transitionSignature effect above) or
    // reopen the editor.
    // [transitionPreviewFailed] is cleared only by the signature-change
    // effect above and the eligibility reset below; no timed rebuild loop.
    LaunchedEffect(transitionPreviewFailed) {
        if (transitionPreviewFailed) transitionPreviewRetryCount = 3
    }
    val transitionSegmentsRef = rememberUpdatedState(transitionSegments)
    val transitionEffectsRef = rememberUpdatedState(transitionPreviewEffectsByClipId)
    val transitionMutedRef = rememberUpdatedState(audioState.isMuted)
    var lastAppliedSegmentEffects by remember(projectId) {
        mutableStateOf<List<androidx.media3.common.Effect>?>(null)
    }
    // Per-segment presentation: source heads carry the clip's live
    // preview effects; bridge MP4s already have both clips' effects
    // and the transition shader baked in, so they play graph-free.
    // Volume follows the same split (bridge audio is baked with the
    // midpoint hard cut + per-clip gain; only mute is live).
    fun applyTransitionSegmentPresentation(player: ExoPlayer, segmentIndex: Int) {
        val segment = transitionSegmentsRef.value.getOrNull(segmentIndex) ?: return
        val effects = when (segment) {
            is com.apexstudio.app.data.export.TransitionPreviewSegment.Source ->
                transitionEffectsRef.value[segment.entry.clip.id].orEmpty()
            is com.apexstudio.app.data.export.TransitionPreviewSegment.Bridge -> emptyList()
        }
        if (effects !== lastAppliedSegmentEffects) {
            runCatching { player.setVideoEffects(effects) }
                .onSuccess { lastAppliedSegmentEffects = effects }
                .onFailure {
                    // Leave the guard unset so the next segment
                    // presentation retries the install.
                    lastAppliedSegmentEffects = null
                    Log.w("EditorScreen", "Segment effects install failed", it)
                }
        }
        player.volume = when (segment) {
            is com.apexstudio.app.data.export.TransitionPreviewSegment.Source ->
                sourceVideoPreviewVolume(segment.entry.clip.volume, transitionMutedRef.value)
            is com.apexstudio.app.data.export.TransitionPreviewSegment.Bridge ->
                if (transitionMutedRef.value) 0f else 1f
        }
    }
    fun seekTransitionPlayerToProjectMs(player: ExoPlayer, projectMs: Long) {
        val position = com.apexstudio.app.data.export.TransitionSegmentPlanner
            .projectToPlaylist(transitionSegmentsRef.value, projectMs) ?: return
        player.seekTo(position.index, position.offsetMs)
        applyTransitionSegmentPresentation(player, position.index)
    }
    fun transitionPlayerProjectMs(player: ExoPlayer): Long =
        com.apexstudio.app.data.export.TransitionSegmentPlanner.playlistToProjectMs(
            transitionSegmentsRef.value, player.currentMediaItemIndex, player.currentPosition
        )

    LaunchedEffect(
        projectId, previewPlaybackSuspended, transitionPreviewEligible,
        transitionPreviewFailed
    ) {
        if (previewPlaybackSuspended || !transitionPreviewEligible) {
            vm.setPreviewOnlyError(null)
            transitionPreviewPlayer = null
            transitionPreviewReady = false
            transitionPreviewFailed = false
        } else if (transitionPreviewPlayer == null && !transitionPreviewFailed &&
            !com.apexstudio.app.data.export.transitionRetryBudgetExhausted(transitionPreviewRetryCount)
        ) {
            vm.setPreviewOnlyError(null)
            try {
                val player = ExoPlayer.Builder(context).build()
                player.addListener(object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (transitionPreviewPlayer !== player) return
                        if (playbackState == Player.STATE_ENDED &&
                            vm.state.value.durationMs <= projectTransitionPlan.durationMs
                        ) vm.setPlaying(false)
                    }

                    override fun onRenderedFirstFrame() {
                        if (transitionPreviewPlayer === player) {
                            transitionPreviewReady = true
                            vm.setPreviewOnlyError(null)
                        }
                    }
                    override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                        if (transitionPreviewPlayer === player) vm.setVideoSize(videoSize.width, videoSize.height)
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        if (transitionPreviewPlayer === player) {
                            applyTransitionSegmentPresentation(player, player.currentMediaItemIndex)
                        }
                    }

                    override fun onPlayerError(error: PlaybackException) {
                        if (transitionPreviewPlayer !== player) return
                        Log.e("EditorScreen", "Transition preview failed; using source player", error)
                        transitionPreviewReady = false
                        transitionPreviewFailed = true
                        transitionPreviewPlayer = null
                        vm.setPreviewOnlyError("The transition couldn't play in preview. It will still be in your exported video.")
                    }
                })
                transitionPreviewPlayer = player
                transitionPreviewReady = false
                transitionPreviewFailed = false
            } catch (error: Exception) {
                Log.e("EditorScreen", "Transition preview player init failed", error)
                transitionPreviewPlayer = null
                transitionPreviewReady = false
                transitionPreviewFailed = true
                vm.setPreviewOnlyError("The transition couldn't play in preview. It will still be in your exported video.")
            }
        }
    }

    LaunchedEffect(
        transitionPreviewPlayer,
        transitionPreviewEligible,
        projectTransitionPlan,
        state.project?.clips,
        state.project?.videoAspectRatio,
        transitionPreviewEffectsByClipId,
        previewTierSize,
        effectiveAdjustments,
        state.activeFilterId,
        effectiveFxId,
        effectiveFxIntensity,
        state.fxSpeed,
        projectColorGrade,
        state.magicConfig
    ) {
        val player = transitionPreviewPlayer ?: return@LaunchedEffect
        if (!transitionPreviewEligible || previewPlaybackSuspended) return@LaunchedEffect
        // Coalesce rapid effect edits (filter/effect taps, slider
        // drags): bridge renders are debounced, and the OLD playlist
        // keeps playing while a new bridge renders — no black gap.
        kotlinx.coroutines.delay(350L)
        fun failOverToSource(message: String) {
            if (transitionPreviewPlayer !== player) return
            runCatching { player.release() }
            transitionPreviewReady = false
            transitionPreviewFailed = true
            transitionPreviewPlayer = null
            vm.setPreviewOnlyError(message)
        }
        try {
            val wasReady = transitionPreviewReady
            val aspect = state.project?.videoAspectRatio?.takeIf { it.isFinite() && it > 0f } ?: (16f / 9f)
            // Bridge renders at the policy tier size, never above the
            // previous 640-wide cap: it is a ~0.5s junction segment,
            // and a smaller bridge renders faster on Helio G200-class
            // hardware. Source heads play at source resolution.
            val outputWidth = minOf(640, previewTierSize.width)
            val outputHeight = minOf(
                (outputWidth / aspect).toInt().coerceIn(240, 2_160),
                previewTierSize.height
            ).coerceAtLeast(240)
            // Everything baked into a bridge that is not already in
            // the clips themselves (cache key hashes both clips).
            // Quantize slider floats so minor drags do not thrash the
            // bridge cache with a fresh fingerprint per tick.
            fun q(v: Float) = kotlin.math.round(v * 20f) / 20f
            val effectsFingerprint = listOf(
                state.activeFilterId, q(state.filterIntensity), effectiveFxId,
                q(effectiveFxIntensity), q(state.fxSpeed), effectiveAdjustments,
                projectColorGrade, aspect, state.project?.adjustmentLayers,
                magicBridgeFingerprint(state.magicConfig)
            ).joinToString("|")
            val segments = com.apexstudio.app.data.export.TransitionSegmentPlanner
                .partition(projectTransitionPlan)
            val items = ArrayList<MediaItem>(segments.size)
            for (segment in segments) {
                when (segment) {
                    is com.apexstudio.app.data.export.TransitionPreviewSegment.Source -> {
                        items += MediaItem.Builder()
                            .setUri(MediaUriResolver.resolvePlayableUri(context, segment.entry.clip.uri))
                            .setMediaId(
                                "segment_source_${segment.entry.clip.id}_" +
                                    "${segment.projectStartMs}_${segment.sourceStartMs}_${segment.sourceEndMs}"
                            )
                            .setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(segment.sourceStartMs)
                                    .setEndPositionMs(segment.sourceEndMs)
                                    .build()
                            )
                            .build()
                    }
                    is com.apexstudio.app.data.export.TransitionPreviewSegment.Bridge -> {
                        val transition = segment.transition
                        val file = transitionSegmentCache.cachedBridgeFile(
                            transition, outputWidth, outputHeight, effectsFingerprint
                        ) ?: transitionSegmentCache.bridgeFile(
                            transition = transition,
                            outputWidth = outputWidth,
                            outputHeight = outputHeight,
                            previewEffectsByClipId = buildTransitionPreviewEffects(
                                transition.startMs,
                                onlyClipIds = setOf(transition.from.clip.id, transition.to.clip.id)
                            ),
                            effectsFingerprint = effectsFingerprint
                        )
                        if (file == null) {
                            // Honest fallback: hard-cut source preview,
                            // export still renders the transition.
                            // Never black, never hung. A failed REBUILD
                            // keeps the working playlist instead.
                            Log.e("EditorScreen", "Transition bridge render failed; " +
                                if (wasReady) "keeping current segment playlist" else "using source player")
                            if (!wasReady) {
                                failOverToSource(
                                    "The transition couldn't play in preview. It will still be in your exported video."
                                )
                            }
                            return@LaunchedEffect
                        }
                        items += MediaItem.Builder()
                            .setUri(Uri.fromFile(file))
                            .setMediaId("segment_bridge_${file.name}")
                            .build()
                    }
                }
            }
            if (items.isEmpty()) {
                if (!wasReady) {
                    failOverToSource(
                        "The transition couldn't play in preview. It will still be in your exported video."
                    )
                }
                return@LaunchedEffect
            }
            transitionSegments = segments
            val currentIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
            if (currentIds != items.map { it.mediaId }) {
                val seekTargetMs = vm.livePlayheadMs()
                    .coerceIn(0L, (projectTransitionPlan.durationMs - 1L).coerceAtLeast(0L))
                val position = com.apexstudio.app.data.export.TransitionSegmentPlanner
                    .projectToPlaylist(segments, seekTargetMs)
                if (position != null) {
                    player.setMediaItems(items, position.index, position.offsetMs)
                    player.prepare()
                    lastAppliedSegmentEffects = null
                    applyTransitionSegmentPresentation(player, position.index)
                }
            } else {
                // Playlist unchanged (effects-only edit): refresh the
                // current segment's live effects, keep position.
                applyTransitionSegmentPresentation(player, player.currentMediaItemIndex)
            }
            // Single ExoPlayer: a paused seek renders its frame, so
            // there is no play-until-first-frame race anymore.
            if (vm.state.value.isPlaying) player.play() else player.pause()
            if (!wasReady) {
                val rendered = kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                    snapshotFlow { transitionPreviewReady }.first { it }
                }
                if (rendered == null) {
                    Log.e("EditorScreen", "Transition segment preview timed out waiting for first frame; using source player")
                    failOverToSource(
                        "The transition couldn't play in preview. It will still be in your exported video."
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            // Effect restarts (plan/effects changed) must not run the
            // failure failover below on their way out. A bridge render
            // in flight is cancelled with the effect.
            throw cancelled
        } catch (error: Exception) {
            Log.e("EditorScreen", "Transition segment preview failed; using source player", error)
            failOverToSource(
                "The transition couldn't play in preview. It will still be in your exported video."
            )
        }
    }

    // The preview section's main PlayerView is TextureView-backed, so
    // previewPlayer is ALWAYS the source ExoPlayer. The transition
    // segment player gets its own SurfaceView underneath
    // (transitionPlayer below) and is revealed by hiding the source
    // once its first frame renders.

    DisposableEffect(transitionPreviewPlayer) {
        val player = transitionPreviewPlayer
        onDispose {
            if (player != null) runCatching {
                player.pause()
                player.release()
            }
        }
    }

    val audioPlaybackManager = remember { com.apexstudio.app.data.engine.AudioPlaybackManager(context) }
    DisposableEffect(Unit) {
        onDispose {
            audioPlaybackManager.release()
        }
    }

    LaunchedEffect(exoPlayer, state.isPlaying, state.project?.audioTracks, mainPreviewClip?.id,
        transitionPreviewReady, projectTransitionPlan) {
        val tracks = state.project?.audioTracks ?: emptyList()
        audioPlaybackManager.sync(state.isPlaying, vm.playerPositionFlow.value, tracks)
        val player = exoPlayer ?: return@LaunchedEffect
        if (transitionPreviewReady) {
            player.pause()
            return@LaunchedEffect
        }
        if (state.isPlaying) {
            resumeEditorPreview(
                player,
                state.project?.clips.orEmpty(),
                vm.playerPositionFlow.value,
                projectTransitionPlan,
                // Reveal after transition preview: source sat paused at a
                // stale position; align to the live project clock or the
                // playhead jumps back ("video hung", 19 Dec device report).
                alignToProjectPosition = true
            )
        } else {
            player.pause()
        }
    }

    LaunchedEffect(transitionPreviewPlayer, transitionPreviewReady, state.isPlaying) {
        val player = transitionPreviewPlayer ?: return@LaunchedEffect
        // Plain play/pause sync: the segment player is a single
        // ExoPlayer, so paused seeks render frames without the old
        // CompositionPlayer play-until-first-frame race.
        if (state.isPlaying) {
            player.play()
        } else {
            player.pause()
        }
    }

    // Stall watchdog (19 Dec 2026 regression fix: "add karte hi black aur
    // video hung"). Pehla timeout sirf build ko guard karta tha; ready hone
    // ke baad segment player ruk jaye to source TextureView alpha=0 par
    // chhupa rehta tha aur clock bhi frozen position par — black + hang.
    // Ab 1.2s stall par: source surface foran reveal (playback kabhi nahi
    // rukti), EK bounded re-seek with forward nudge, 900ms grace; na chale
    // to latched failover. Koi auto-rebuild loop nahi. Saved transition
    // export mein phir bhi jata hai, preview hard-cut se chalta rahega.
    val watchdogIsPlaying by rememberUpdatedState(state.isPlaying)
    val watchdogReady by rememberUpdatedState(transitionPreviewReady)
    LaunchedEffect(transitionPreviewPlayer, state.isPlaying) {
        val player = transitionPreviewPlayer ?: return@LaunchedEffect
        if (!watchdogIsPlaying) return@LaunchedEffect
        val tracker = com.apexstudio.app.data.export.TransitionStallTracker(maxReseeks = 1)
        var recoveryStartedAtMs = 0L
        var recoverySeekTargetMs = 0L
        var recoveryStalledAtMs = 0L
        var recovering = false
        // Both reveal paths must put the SOURCE player on the LIVE project
        // clock. Without this, resumeEditorPreview only calls play() and the
        // project clock jumps back to the stale paused source position —
        // the "video hung" half of the 19 Dec device regression.
        fun revealSourceAtLiveClock() {
            exoPlayer?.let { source ->
                reconcileSourcePreviewPosition(
                    player = source,
                    clips = state.project?.clips.orEmpty(),
                    projectPositionMs = vm.playerPositionFlow.value,
                    playing = watchdogIsPlaying,
                    transitionPlan = projectTransitionPlan
                )
            }
        }
        while (true) {
            kotlinx.coroutines.delay(250L)
            if (transitionPreviewPlayer !== player || !watchdogIsPlaying) return@LaunchedEffect
            val positionMs = transitionPlayerProjectMs(player).coerceAtLeast(0L)
            val nowMs = android.os.SystemClock.uptimeMillis()
            if (recovering) {
                if (com.apexstudio.app.data.export.transitionRecoverySustained(
                        seekTargetMs = recoverySeekTargetMs,
                        positionMs = positionMs,
                        recoveryStartedAtMs = recoveryStartedAtMs,
                        nowMs = nowMs
                    )
                ) {
                    // Real playback past the seek target, sustained: show the dissolve again.
                    Log.i("EditorScreen", "Transition preview recovered at $positionMs ms")
                    recovering = false
                    tracker.resetWindow()
                    transitionPreviewReady = true
                } else if (com.apexstudio.app.data.export.transitionRecoveryExpired(recoveryStartedAtMs, nowMs)) {
                    // Bounded: one attempt only. Latched failover, no rebuild loop.
                    Log.e("EditorScreen", "Transition preview stalled at $recoveryStalledAtMs ms; using source player")
                    recovering = false
                    transitionPreviewReady = false
                    transitionPreviewFailed = true
                    transitionPreviewPlayer = null
                    vm.setPreviewOnlyError("The transition couldn't play in preview. It will still be in your exported video.")
                    revealSourceAtLiveClock()
                    return@LaunchedEffect
                }
                continue
            }
            if (!watchdogReady) {
                // Source surface owns the screen (paused first build etc.).
                tracker.resetWindow()
                continue
            }
            val recovery = tracker.onSample(
                positionMs = positionMs,
                nowMs = nowMs,
                isPlaying = watchdogIsPlaying,
                ended = player.playbackState == Player.STATE_ENDED
            )
            when (recovery) {
                com.apexstudio.app.data.export.TransitionStallRecovery.FAILOVER -> {
                    Log.e("EditorScreen", "Transition preview stalled at $positionMs ms; using source player")
                    transitionPreviewReady = false
                    transitionPreviewFailed = true
                    transitionPreviewPlayer = null
                    vm.setPreviewOnlyError("The transition couldn't play in preview. It will still be in your exported video.")
                    revealSourceAtLiveClock()
                    return@LaunchedEffect
                }
                com.apexstudio.app.data.export.TransitionStallRecovery.RESEEK -> {
                    // Step one: reveal the source TextureView FIRST and align
                    // the source clock, so the screen never sits on a frozen
                    // black GL surface and the playhead never jumps back.
                    Log.w("EditorScreen", "Transition preview stalled at $positionMs ms; revealing source, one bounded re-seek")
                    transitionPreviewReady = false
                    revealSourceAtLiveClock()
                    // Step two: A REAL seek (forward nudge), not seekTo(same).
                    val target = com.apexstudio.app.data.export.transitionReseekTargetMs(positionMs)
                    seekTransitionPlayerToProjectMs(player, target)
                    recoverySeekTargetMs = target
                    recoveryStalledAtMs = positionMs
                    recoveryStartedAtMs = nowMs
                    recovering = true
                }
                com.apexstudio.app.data.export.TransitionStallRecovery.NONE -> Unit
            }
        }
    }

    // Single source of truth for playback position: player.currentPosition.
    // The old fallback extrapolated playerPositionMs + delta * speed
    // whenever player.isPlaying was momentarily false (buffering/seek) —
    // a second clock that drifted from the player and hid starvation.
    // Now: a player always reports its own position (frozen = honestly
    // stuck); extrapolation survives ONLY for player-less playback
    // (photo clips, where ExoPlayer holds no media item).
    // Audio sync is throttled to drift-correction cadence (250ms): the
    // old per-tick sync() did MediaPlayer IPC + conditional seekTo 30x/s
    // on the main thread — a real contributor to the Edit Pack stall
    // (counter crawling, TextureView frame frozen, isPlaying still true).
    // Play/pause/seek transitions still sync immediately (see the
    // isPlaying LaunchedEffect above + seekPlayerAndState).
    LaunchedEffect(
        state.isPlaying,
        state.durationMs,
        state.playbackSpeed,
        transitionPreviewPlayer,
        transitionPreviewReady,
        projectTransitionPlan,
        // Restart when the selected clip's curve changes so the loop
        // always reads the current points (not a stale snapshot).
        mainPreviewClip?.speedPoints,
        mainPreviewClip?.speedMultiplier,
        mainPreviewClip?.id
    ) {
        val totalDur = state.durationMs.coerceAtLeast(1000L)
        var lastTime = android.os.SystemClock.uptimeMillis()
        var lastAudioSyncAt = 0L
        var lastAudioSyncPos = -1L
        // Last curve speed pushed to ExoPlayer (null = constant-speed
        // mode, owned by the playbackSpeed LaunchedEffect above).
        var lastCurveSpeedApplied: Float? = null
        while (isActive) {
            if (state.isPlaying) {
                val now = android.os.SystemClock.uptimeMillis()
                val delta = now - lastTime
                lastTime = now

                val player = exoPlayer
                val timedClip = mainPreviewClip
                    ?.takeIf { it.type == com.apexstudio.app.domain.model.ClipType.VIDEO }
                val curveClip = timedClip
                    ?.takeIf { it.hasSpeedCurve() }
                // A cross-clip seek updates the project clock before the new
                // media item is bound. Never overwrite it with the old source.
                if (!transitionPreviewReady && timedClip != null &&
                    (player?.currentMediaItem?.mediaId != timedClip.id ||
                        (projectTransitionPlan.entryAt(vm.playerPositionFlow.value)?.clip
                            ?: timelinePreviewClip(state.project?.clips.orEmpty(), vm.playerPositionFlow.value))?.id != timedClip.id)) {
                    delay(FRAME_TICK_MS)
                    continue
                }
                val mainEnd = projectTransitionPlan.durationMs
                val inProjectTail = vm.playerPositionFlow.value >= mainEnd && totalDur > mainEnd
                val newPos = if (transitionPreviewReady && transitionPreviewPlayer != null && !inProjectTail) {
                    transitionPlayerProjectMs(transitionPreviewPlayer!!).coerceAtLeast(0L)
                } else if (inProjectTail) {
                    // V1 is finished, but placed audio/overlays can keep the
                    // project alive. Do not read a frozen/ended source clock.
                    transitionPreviewPlayer?.pause()
                    if (player?.playWhenReady == true) {
                        player.pause()
                        timedClip?.let { player.seekTo((it.trimEndMs - 1L).coerceAtLeast(it.trimStartMs)) }
                    }
                    vm.playerPositionFlow.value + delta
                } else if (player != null && timedClip != null) {
                    val rawPos = player.currentPosition
                    if (curveClip != null) {
                        // Variable speed (PR-E): the player reports SOURCE
                        // time; the playhead shows OUTPUT (timeline) time.
                        // Also push the curve's instantaneous rate to
                        // ExoPlayer so the preview itself ramps.
                        val span = (curveClip.trimEndMs - curveClip.trimStartMs)
                            .coerceAtLeast(1L)
                        val srcInClip = (rawPos - curveClip.trimStartMs)
                            .coerceIn(0L, span)
                        val frac = srcInClip.toFloat() / span.toFloat()
                        val curveSpeed =
                            com.apexstudio.app.domain.model.SpeedCurveMath.speedAt(
                                curveClip.speedPoints, frac
                            )
                        if (lastCurveSpeedApplied == null ||
                            kotlin.math.abs(curveSpeed - lastCurveSpeedApplied!!) > 0.02f
                        ) {
                            try {
                                player.playbackParameters =
                                    androidx.media3.common.PlaybackParameters(curveSpeed)
                                lastCurveSpeedApplied = curveSpeed
                            } catch (e: Exception) {
                                Log.w("EditorScreen", "Playback parameter update failed", e)
                            }
                        }
                        val clips = state.project?.clips ?: emptyList()
                        projectTransitionPlan.projectTimeAtSourceTime(clips, curveClip, rawPos)
                            ?: com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(clips, curveClip, rawPos)
                    } else {
                        // Curve cleared mid-playback: hand the rate back
                        // to the constant-speed LaunchedEffect.
                        if (lastCurveSpeedApplied != null) {
                            try {
                                player.playbackParameters =
                                    androidx.media3.common.PlaybackParameters(
                                        com.apexstudio.app.domain.model.SpeedCurveMath.sanitizeConstantSpeed(
                                            timedClip?.speedMultiplier ?: state.playbackSpeed
                                        )
                                    )
                            } catch (e: Exception) {
                                Log.w("EditorScreen", "Playback parameter update failed", e)
                            }
                            lastCurveSpeedApplied = null
                        }
                        projectTransitionPlan.projectTimeAtSourceTime(
                            state.project?.clips ?: emptyList(), timedClip, rawPos
                        ) ?: com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                            state.project?.clips ?: emptyList(), timedClip, rawPos
                        )
                    }
                } else {
                    // Player-less playback (photo clips): extrapolate from
                    // the LIVE position, not the ~10Hz state mirror.
                    vm.playerPositionFlow.value + (delta * state.playbackSpeed).toLong()
                }

                if (newPos >= totalDur) {
                    vm.setPlayerPosition(totalDur, forceStateSync = true)
                    vm.setPlaying(false)
                    val tracks = state.project?.audioTracks ?: emptyList()
                    audioPlaybackManager.sync(false, totalDur, tracks)
                    lastAudioSyncAt = now
                    lastAudioSyncPos = totalDur
                } else {
                    val crossedBoundary = (projectTransitionPlan.entryAt(newPos)?.clip
                        ?: timelinePreviewClip(state.project?.clips.orEmpty(), newPos))?.id != mainPreviewClip?.id
                    vm.setPlayerPosition(newPos, forceStateSync = crossedBoundary)
                    // Drift-correction only: sync audio when 250ms elapsed
                    // or the position jumped (seek/loop), never every tick.
                    val tracks = state.project?.audioTracks ?: emptyList()
                    if (now - lastAudioSyncAt >= 250L || kotlin.math.abs(newPos - lastAudioSyncPos) > 500L) {
                        audioPlaybackManager.sync(true, newPos, tracks)
                        lastAudioSyncAt = now
                        lastAudioSyncPos = newPos
                    }
                }
            } else {
                lastTime = android.os.SystemClock.uptimeMillis()
            }
            delay(FRAME_TICK_MS)
        }
    }

    val seekPlayerAndState: (Long) -> Unit = remember(
        exoPlayer, transitionPreviewPlayer, transitionPreviewReady, state.durationMs, audioPlaybackManager,
        mainPreviewClip?.id, mainPreviewClip?.speedPoints,
        mainPreviewClip?.speedMultiplier,
        state.project?.clips, projectTransitionPlan
    ) {
        { targetMs ->
            val clamped = targetMs.coerceIn(0L, state.durationMs.coerceAtLeast(1L))
            val clips = state.project?.clips.orEmpty()
            val targetClip = projectTransitionPlan.entryAt(clamped)?.clip ?: timelinePreviewClip(clips, clamped)
            // Same-source seek is immediate; cross-source seeks are completed
            // by the binding effect using the exact requested project time.
            if (transitionPreviewReady) {
                transitionPreviewPlayer?.let { seekTransitionPlayerToProjectMs(it, clamped) }
            } else if (targetClip?.type == ClipType.VIDEO && exoPlayer?.currentMediaItem?.mediaId == targetClip.id) {
                exoPlayer?.seekTo(
                    projectTransitionPlan.sourceTimeAt(clamped)
                        ?: com.apexstudio.app.domain.model.ClipTimeMapping.sourceAtProjectTime(clips, targetClip, clamped)
                )
            }
            audioPlaybackManager.seekTo(clamped)
            vm.seekTo(clamped)
        }
    }

    // Mega Pack live-preview loop driver: seek into the preview
    // window, play, and wrap back to the window start until the
    // preview is applied/cancelled/replaced. This is also the
    // shake-visibility fix: a shake is a sub-second transient that
    // starts at rest, so applying/previewing it while paused (the
    // old behaviour) showed literally no motion.
    val seekForMegaPreview by rememberUpdatedState(seekPlayerAndState)
    LaunchedEffect(megaPreview) {
        val preview = megaPreview ?: return@LaunchedEffect
        seekForMegaPreview(preview.windowStartMs)
        vm.setPlaying(true)
        while (true) {
            delay(90L)
            if (vm.state.value.megaPreview != preview) break
            val pos = vm.playerPositionFlow.value
            if (pos >= preview.windowEndMs || pos < preview.windowStartMs - 250L) {
                seekForMegaPreview(preview.windowStartMs)
                vm.setPlaying(true)
            }
        }
    }

    BackHandler(enabled = isTimelineFocusMode && !state.isFullscreenPreview) {
        isTimelineFocusMode = false
    }

    BackHandler(enabled = state.musicLibraryPanelOpen || state.sfxLibraryPanelOpen) {
        if (state.sfxLibraryPanelOpen) vm.closeSfxLibraryPanel() else vm.closeMusicLibraryPanel()
    }

    val openEffectsWorkspace: (Boolean) -> Unit = { openTimeActions ->
        val liveState = vm.state.value
        val project = liveState.project ?: savedState.project
        val clip = selectedWorkspaceVideo(project, liveState.selectedClipId ?: savedState.selectedClipId)
            ?: project?.clips?.firstOrNull {
                it.type == ClipType.VIDEO && it.trackIndex == 0 && it.uri.isNotBlank() &&
                    it.trimStartMs >= 0L && it.trimEndMs > it.trimStartMs && it.trimEndMs <= it.durationMs
            }
        workspaceDiagnostic(
            "open_effects project=$projectId selected=${liveState.selectedClipId} resolved=${clip?.id} " +
                "filters=$workspaceIsFilters actions=$openTimeActions"
        )
        if (clip != null) {
            vm.setPlaying(false)
            vm.selectClip(clip.id)
            workspaceTarget = clip
            workspacePreview = clip
            workspaceOpenTimeActions = openTimeActions
        } else {
            android.widget.Toast.makeText(context, "Select a video on the main timeline first", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    // ---------------- Premium chrome = REAL EditorScreenContent actions ----------------
    // No design-only callbacks. Every entry calls the exact same ViewModel /
    // picker / workspace route already used by TopAppBarSection,
    // EditorTransportSection and EditorBottomToolbarSection.
    var premiumActiveDockTool by remember(projectId) { mutableStateOf(PremiumDockTool.MEDIA) }
    // Premium dock More opens the real contextual More-tools bar
    // (Magic/Colour/Adjust/Audio Mix/BG Remove/...), never Advanced
    // Settings; a clip/audio/text selection likewise swaps the dock
    // for that item's real clip bar (Split/Trim/Volume/Delete/...).
    // Before this, premium hid every contextual tool (Prince,
    // 21 Dec 2026: "Magic button kahan hai premium mein?").
    var premiumMoreOpen by remember(projectId) { mutableStateOf(false) }
    val premiumChromeActions = PremiumChromeActions(
        onBack = { if (entryWorkspace == "edit") onBack() else onCloseWorkspace() },
        onExport = { if (isColorWorkspace) colorExportRequest++ else showExportSheet = true },
        onSelectResolution = { resolution -> vm.setSelectedResolution(resolution) },
        onResolutionClick = { if (!previewPlaybackSuspended) showExportSheet = true },
        onViewMode = { mode ->
            when (premiumViewIntent(mode)) {
                PremiumViewIntent.FIT, PremiumViewIntent.COVER -> {
                    val clip = framingVideo
                    if (clip != null) {
                        vm.setVideoFitMode(
                            clip.id,
                            if (mode == PremiumViewMode.COVER) VideoFitMode.COVER else VideoFitMode.FIT
                        )
                    } else {
                        nonVideoCoverMode = toggleCoverFitMode(nonVideoCoverMode)
                    }
                }
                PremiumViewIntent.COMPARE -> vm.toggleGpuFilterCompareMode()
                PremiumViewIntent.FULLSCREEN -> vm.toggleFullscreenPreview()
            }
        },
        onTogglePlay = { vm.togglePlay() },
        onStepFrame = { forward -> vm.stepFrame(forward) },
        onUndo = { vm.undo() },
        onRedo = { vm.redo() },
        onFullscreen = { vm.toggleFullscreenPreview() },
        onKeyframe = { vm.toggleKeyframeAtPlayhead() },
        onDockAction = { action ->
            premiumActiveDockTool = when (action) {
                PremiumDockAction.MEDIA -> PremiumDockTool.MEDIA
                PremiumDockAction.AUDIO -> PremiumDockTool.AUDIO
                PremiumDockAction.AUDIO_MIX -> PremiumDockTool.AUDIO_MIX
                PremiumDockAction.TEXT -> PremiumDockTool.TEXT
                PremiumDockAction.CAPTIONS -> PremiumDockTool.CAPTIONS
                PremiumDockAction.OVERLAY -> PremiumDockTool.OVERLAY
                PremiumDockAction.STICKERS -> PremiumDockTool.STICKERS
                PremiumDockAction.FX -> PremiumDockTool.FX
                PremiumDockAction.AUTO_TEMPLATE -> PremiumDockTool.AUTO_TEMPLATE
                PremiumDockAction.FILTERS -> PremiumDockTool.FILTERS
                PremiumDockAction.MAGIC -> PremiumDockTool.MAGIC
                PremiumDockAction.COLOUR -> PremiumDockTool.COLOUR
                PremiumDockAction.ADJUST -> PremiumDockTool.ADJUST
                PremiumDockAction.TRANSITION -> PremiumDockTool.TRANSITION
                PremiumDockAction.BACKGROUND -> PremiumDockTool.BACKGROUND
                PremiumDockAction.MORE -> PremiumDockTool.MORE
            }
            when (action) {
                PremiumDockAction.MEDIA -> {
                    prepareMainMediaPickerLaunch(vm)
                    openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                }
                PremiumDockAction.AUDIO -> importPhoneMusic()
                PremiumDockAction.AUDIO_MIX -> vm.openAudioMixer()
                PremiumDockAction.TEXT -> vm.openTextHub()
                PremiumDockAction.OVERLAY -> {
                    if (state.project?.clips?.any {
                            it.type == ClipType.VIDEO || it.type == ClipType.IMAGE
                        } == true) {
                        vm.setPendingAddAsOverlay(true)
                        vm.setPendingAddAsAudio(false)
                        prepareMainMediaPickerLaunch(vm)
                        openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Overlay: add a video/image first, then add overlay on top",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                PremiumDockAction.STICKERS -> vm.openStickerPanel()
                PremiumDockAction.FX -> {
                    vm.openFxPanel()
                    activeEditorPanel = EditorPanelKey.FX
                }
                PremiumDockAction.AUTO_TEMPLATE -> {
                    // Same real route as the classic toolbar Auto Template.
                    vm.openAutoTemplatePanel()
                    activeEditorPanel = EditorPanelKey.AUTO_TEMPLATES
                }
                PremiumDockAction.FILTERS -> {
                    workspaceIsFilters = true
                    workspaceDiagnostic("premium_filters project=$projectId")
                    openEffectsWorkspace(false)
                }
                PremiumDockAction.MAGIC -> vm.openMagicPanel()
                PremiumDockAction.COLOUR -> onColor()
                PremiumDockAction.ADJUST -> vm.openAdjustmentsPanel()
                PremiumDockAction.CAPTIONS -> vm.openCaptionsPanel()
                PremiumDockAction.BACKGROUND -> vm.openBackgroundPanel()
                PremiumDockAction.TRANSITION -> {
                    // CapCut-style: transition between the selected
                    // main clip and the next one; honest toast when
                    // there is no junction yet.
                    val mainClips = state.project?.clips.orEmpty()
                        .filter { it.trackIndex == 0 }
                        .sortedBy { it.timelineOffsetMs }
                    val selectedIndex = mainClips.indexOfFirst {
                        it.id == state.selectedClipId
                    }
                    val from = if (selectedIndex < 0) null
                        else mainClips.getOrNull(selectedIndex)
                    val to = mainClips.getOrNull(selectedIndex + 1)
                        ?: mainClips.getOrNull(selectedIndex - 1)
                    if (from != null && to != null && from.id != to.id) {
                        if (mainClips.indexOf(to) > selectedIndex) {
                            vm.openTransitionPicker(from.id, to.id)
                        } else {
                            vm.openTransitionPicker(to.id, from.id)
                        }
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Transition: pehle 2 clips lagao, phir darmiyan transition lagega",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                PremiumDockAction.MORE -> premiumMoreOpen = true
            }
        }
    )
    val premiumChromeState = PremiumChromeState(
        timecode = TimeFormat.msToTimecode(
            state.playerPositionMs, includeFrames = true, fps = state.project?.fps ?: 60
        ),
        resolutionLabel = "${state.selectedResolution} · ${state.project?.fps ?: 60}",
        resolutionOptions = listOf("720P", "1080P", "1440P", "4K"),
        saved = state.projectSaveStatus == ProjectSaveStatus.SAVED,
        viewMode = when {
            state.gpuFilterCompareMode || state.lutCompareMode -> PremiumViewMode.COMPARE
            state.isFullscreenPreview -> PremiumViewMode.FULLSCREEN
            isCoverMode -> PremiumViewMode.COVER
            else -> PremiumViewMode.FIT
        },
        activeDockTool = premiumActiveDockTool,
        isPlaying = state.isPlaying,
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        transitionCount = projectTransitionPlan.transitions.size,
        transitionPreviewEligible = transitionPreviewEligible,
        transitionPreviewReady = transitionPreviewReady,
        transitionPreviewFailed = transitionPreviewFailed,
        hasKeyframeAtPlayhead = com.apexstudio.app.presentation.viewmodel
            .hasKeyframeAtPlayheadForSelection(state, state.playerPositionMs)
    )

    LaunchedEffect(projectId, savedState.project?.clips, entryWorkspace, horizontalProjectLayout) {
        workspaceDiagnostic(
            "opening_effect project=$projectId entry=$entryWorkspace horizontal=$horizontalProjectLayout " +
                "initialOpened=$initialReferenceWorkspaceOpened target=${workspaceTarget?.id}"
        )
        if (initialReferenceWorkspaceOpened || entryWorkspace != "edit") {
            workspaceDiagnostic("opening_effect_skip project=$projectId reason=guard")
            return@LaunchedEffect
        }
        if (horizontalProjectLayout) {
            // Landscape projects open directly into the dedicated editing shell;
            // the legacy reference filter workspace would hide its two tool rows.
            initialReferenceWorkspaceOpened = true
            workspaceDiagnostic("opening_effect_skip project=$projectId reason=horizontal")
            return@LaunchedEffect
        }
        val project = savedState.project ?: run {
            workspaceDiagnostic("opening_effect_skip project=$projectId reason=no_project")
            return@LaunchedEffect
        }
        val clip = selectedWorkspaceVideo(project, savedState.selectedClipId)
            ?: project.clips.firstOrNull {
                it.type == ClipType.VIDEO && it.trackIndex == 0 && it.uri.isNotBlank() &&
                    it.trimStartMs >= 0L && it.trimEndMs > it.trimStartMs && it.trimEndMs <= it.durationMs
            }
        if (clip != null) {
            vm.selectClip(clip.id)
            workspaceTarget = clip
            workspacePreview = clip
            workspaceIsFilters = true
            workspaceOpenTimeActions = false
            initialReferenceWorkspaceOpened = true
            workspaceDiagnostic("opening_effect_open project=$projectId clip=${clip.id}")
        } else {
            workspaceDiagnostic("opening_effect_skip project=$projectId reason=no_clip")
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .background(ApexPalette.BgBase)
            .background(com.apexstudio.app.ui.screens.editor.premium.PremiumTokens.AuroraGlow)
    ) {
    Column(Modifier.fillMaxSize()) {
        if (editorChromeVisible(state.isFullscreenPreview)) {
            if (premiumChrome) {
                PremiumHeaderChrome(premiumChromeState, premiumChromeActions)
            } else {
            TopAppBarSection(
                title = state.project?.name ?: "Untitled project",
                projectId = projectId,
                canUndo = state.canUndo,
                canRedo = state.canRedo,
                resolution = state.selectedResolution,
                onSelectResolution = { vm.setSelectedResolution(it) },
                onResolutionClick = { if (!previewPlaybackSuspended) showExportSheet = true },
                isCoverMode = isCoverMode,
                onToggleCoverMode = {
                    val clip = framingVideo
                    if (clip != null) vm.setVideoFitMode(clip.id,
                        if (isCoverMode) VideoFitMode.FIT else VideoFitMode.COVER)
                    else nonVideoCoverMode = toggleCoverFitMode(nonVideoCoverMode)
                },
                onFullscreenToggle = { vm.toggleFullscreenPreview() },
                onBack = if (entryWorkspace == "edit") onBack else onCloseWorkspace,
                onUndo = { vm.undo() },
                onRedo = { vm.redo() },
                onHelp = { vm.openHelpDialog() },
                onExport = { if (isColorWorkspace) colorExportRequest++ else showExportSheet = true },
                exportEnabled = !isExportWorkspace,
                resolutionEnabled = !previewPlaybackSuspended,
                projectSaveStatus = state.projectSaveStatus,
                projectSaveError = state.projectSaveError,
                onRetrySave = { vm.flushProject() }
            )
            }

        }

        if (editorChromeVisible(state.isFullscreenPreview) && workspaceTarget == null &&
            state.project?.hasLegacyAbsolutePlacementTimingRisk() == true
        ) {
            androidx.compose.material3.Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = Color(0xFF382A12),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    "Legacy timing project: non-1x main clips now determine output duration. " +
                        "Overlay and music placements remain at their saved timeline positions and may no longer align with the main video. " +
                        "Review the timeline before export; nothing has been retimed.",
                    color = Color(0xFFFFD98A),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
        }

        if (isColorWorkspace) {
            colorSaveableState.SaveableStateProvider("color:$projectId") {
            com.apexstudio.app.ui.screens.colortools.ColorStudioScreen(
                projectId = projectId, onBack = onCloseWorkspace, onExport = onExport,
                embedded = true, modifier = Modifier.weight(1f), vm = vm,
                exportRequest = colorExportRequest
            )
            }
        } else if (isExportWorkspace) {
            EditorPausedSourcePreview(state.project?.clips.orEmpty(), mainPreviewClip, state.playerPositionMs)
        } else {
            EditorWorkspace(
                EditorWorkspaceProps(
                    projectId = projectId,
                    state = state,
                    vm = vm,
                    seekPlayerAndState = seekPlayerAndState,
                    isFullscreenPreview = state.isFullscreenPreview,
                    isTimelineFocusMode = isTimelineFocusMode,
                    onTimelineFocusModeChange = { isTimelineFocusMode = it },
                    horizontalProjectLayout = horizontalProjectLayout,
                    previewAspectRatio = editorLayoutAspectRatio,
                    compactTimelinePaneHeight = compactTimelinePaneHeight,
                    manualTimelinePaneHeight = manualTimelinePaneHeight,
                    onManualTimelinePaneHeightChange = {
                        layoutPrefsSeeded = true
                        manualTimelinePaneHeightDp = it?.value
                    },
                    onManualTimelinePaneHeightFinished = { height ->
                        scope.launch {
                            SettingsPreferences.setTimelinePaneHeightDp(context, height?.value)
                        }
                    },
                    showVideoPropertiesAction = showWideWindowPropertiesAction,
                    currentSelectedClip = currentSelectedClip,
                    exoPlayer = exoPlayer,
                    transitionPreviewPlayer = transitionPreviewPlayer,
                    transitionPreviewReady = transitionPreviewReady,
                    transitionPreviewEligible = transitionPreviewEligible,
                    transitionPreviewFailed = transitionPreviewFailed,
                    transitionPreviewNotice = transitionPreviewNotice,
                    isCoverMode = isCoverMode,
                    previewTierSize = previewTierSize,
                    lowEndMode = lowEndMode,
                    onOpenPreviewAddMediaMenu = {
                        prepareMainMediaPickerLaunch(vm)
                        openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                    },
                    overlayPlayer = overlayPlayer,
                    effectiveOverlayIsVideo = effectiveOverlayIsVideo,
                    mediaImportProgress = mediaImportProgress,
                    onCancelMediaImport = mediaPicker::cancelImport,
                    showTransformBox = editorLayoutPrefs.showTransformBox,
                    lockPreviewGeometry = workspaceTarget != null && !state.isFullscreenPreview,
                    drawingEnabled = isDrawingMode,
                    drawingTool = drawingTool,
                    drawingColorArgb = drawingColorArgb,
                    drawingBrushWidth = drawingBrushWidth,
                    currentEffects = currentEffects,
                    showEffectsBottomSheet = showEffectsBottomSheet,
                    onShowEffectsBottomSheet = { showEffectsBottomSheet = true },
                    onConfirmEffects = { updatedClip ->
                        currentSelectedClip?.let { originalClip ->
                            vm.applyWorkspaceEffects(
                                projectId,
                                originalClip,
                                updatedClip.workspaceEffects
                            )
                        }
                        showEffectsBottomSheet = false
                    },
                    onCancelEffects = { showEffectsBottomSheet = false },
                    previewPlaybackSuspended = previewPlaybackSuspended,
                    premiumChrome = premiumChrome,
                    premiumChromeState = premiumChromeState,
                    premiumChromeActions = premiumChromeActions,
                    onScrubActiveChange = { active -> previewScrubbing = active },
                    onOpenTimelineAddMediaMenu = { type ->
                        if (type == ClipType.OVERLAY) {
                            vm.setPendingAddAsOverlay(true)
                            vm.setPendingAddAsAudio(false)
                            openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                        } else if (type == ClipType.AUDIO) {
                            vm.setPendingAddAsOverlay(false)
                            vm.setPendingAddAsAudio(true)
                            importPhoneMusic()
                        } else {
                            vm.setPendingAddAsOverlay(false)
                            vm.setPendingAddAsAudio(false)
                            prepareMainMediaPickerLaunch(vm)
                            openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                        }
                    }
                )
            )
        }

        if (isExportWorkspace) {
            com.apexstudio.app.ui.screens.export.ExportScreen(
                projectId = projectId, onBack = onCloseWorkspace, onExport = onCloseWorkspace,
                vm = vm, embedded = true,
                onOpenChromaKey = onCloseWorkspace
            )
        }
        if (showExportSheet && !isExportWorkspace) {
            com.apexstudio.app.ui.screens.export.ExportSettingsSheet(
                vm = vm,
                projectId = projectId,
                onDismiss = { showExportSheet = false }
            )
        }
        if (editorChromeVisible(state.isFullscreenPreview)) {
            if (premiumChrome && !premiumMoreOpen &&
                resolveToolbarSelection(state) == ToolbarSelectionKind.NONE
            ) {
                PremiumDockChrome(
                    premiumChromeState,
                    premiumChromeActions,
                    Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                )
            } else {
            // New contextual bottom toolbar — extracted to EditorBottomToolbarSection
            // to keep this composable under the JVM 64KB method limit.
            EditorBottomToolbarSection(
                state = state,
                vm = vm,
                mediaPicker = mediaPicker,
                horizontalProjectLayout = horizontalProjectLayout,
                        onFaceTrack = { showLocalAnalysis = true; activateLocalEditorPanel(EditorPanelKey.LOCAL_ANALYSIS) },
                // Grouped Effects sheet (Video/Body/Photo/Smart); the
                // per-clip workspace stays reachable from its Video group.
                onEffectsWorkspace = {
                    vm.openFxPanel()
                    // Own the panel slot directly: onBeforeToolAction
                    // just cleared it, and the state-sync effect alone
                    // does not reliably re-activate the FX sheet.
                    activeEditorPanel = EditorPanelKey.FX
                },
                onQualityEnhance = {
                    vm.openQualityEnhancePanel()
                    activeEditorPanel = EditorPanelKey.QUALITY_ENHANCE
                },
                onProjectVideoTools = {
                    showVideoPresets = true
                    activateLocalEditorPanel(EditorPanelKey.VIDEO_PRESETS)
                },
                onQuickFilters = {
                    workspaceIsFilters = true
                    workspaceDiagnostic("filters_action project=$projectId selected=${vm.state.value.selectedClipId}")
                    openEffectsWorkspace(false)
                },
                onChallenge = {
                    showLocalChallenge = true
                    activateLocalEditorPanel(EditorPanelKey.LOCAL_CHALLENGE)
                },
                onNext = onExport,
                onColorWorkspace = onColor,
                // Keep the landscape dock's measured height stable while its workspace is overlaid.
                referenceToolMode = workspaceTarget != null && !horizontalProjectLayout,
                referenceActiveTool = if (workspaceTarget != null && !horizontalProjectLayout) {
                    when {
                        workspaceIsFilters -> "Filters"
                        workspaceOpenTimeActions -> "Actions"
                        else -> "Effects"
                    }
                } else null,
                onReferenceTrim = {
                    val clip = mainPreviewClip ?: selectedWorkspaceVideo(state.project, state.selectedClipId)
                    if (clip != null) {
                        vm.selectClip(clip.id)
                        vm.openTrimPanel()
                    } else {
                        android.widget.Toast.makeText(context, "Select a video on the main timeline before trimming", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                onBeforeToolAction = {
                    activeEditorPanel = null
                    vm.keepOnlyEditorPanel(null)
                    if (workspaceTarget != null) dismissWorkspace()
                    if (entryWorkspace != "edit" && entryWorkspace != "ai") closeEntryWorkspace()
                },
                onAi = {
                    captureAiPanelTarget()
                    showAiPanel = true
                    activateLocalEditorPanel(EditorPanelKey.AI_TOOLS)
                },
                onDraw = {
                    if (mainPreviewClip != null) {
                        isDrawingMode = !isDrawingMode
                        showVideoDrawingTools = isDrawingMode
                        if (isDrawingMode) activateLocalEditorPanel(EditorPanelKey.VIDEO_DRAWING)
                    } else {
                        // Before: this did nothing silently when no clip was selected,
                        // which is exactly the "button doesn't work" users reported.
                        android.widget.Toast.makeText(
                            context,
                            "Draw: select a video clip on the timeline first",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onOverlay = {
                    if ((state.project?.clips?.any {
                        it.type == ClipType.VIDEO || it.type == ClipType.IMAGE
                    } == true)) {
                        vm.setPendingAddAsOverlay(true)
                        vm.setPendingAddAsAudio(false)
                        prepareMainMediaPickerLaunch(vm)
                        openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Overlay: add a video/image first, then add overlay on top",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                },
                onMedia = {
                    prepareMainMediaPickerLaunch(vm)
                    openMediaPicker(MediaPickerRequest(PickerMediaFilter.ALL, PickerMediaTab.VIDEOS))
                },
                onOpenVisualPicker = openMediaPicker,
                onCrop = {
                    showCropPanel = true
                    activateLocalEditorPanel(EditorPanelKey.CROP)
                },
                onDeviceAudio = importPhoneMusic,
                onSignature = { vm.openSignaturePanel() },
                onWatermark = { vm.openWatermarkPanel() },
                onBeatSync = { vm.openBeatSyncPanel() },
                onObjectTracking = { vm.openObjectTrackingPanel() },
                premiumWatermark = premiumWatermark,
                premiumAiUpscale = premiumAiUpscale,
                premiumBeatSync = premiumBeatSync,
                premiumObjectTracking = premiumObjectTracking,
                // Move & size toggle in bottom options next to Text
                // (Prince, 12 Dec 2026); not auto-shown on preview.
                showTransformBox = editorLayoutPrefs.showTransformBox,
                showMoreToolsOverride = if (premiumChrome) premiumMoreOpen else null,
                onMoreToolsChange = { premiumMoreOpen = it },
                onToggleTransformBox = {
                    scope.launch { SettingsPreferences.toggleShowTransformBox(context) }
                }
            )
            }
            if (localAudioImporting) {
                androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text("Importing phone music…", color = ApexPalette.TextSecondary, modifier = Modifier.padding(6.dp))
            }
        }
    }
    // Export preflight (low RAM / low storage / long-export battery + heat).
    // The viewmodel stores the exact request; Continue resumes it, Cancel
    // discards it. Nothing is exported while this dialog is open.
    // If the export sheet was the trigger, close it so the dialog is the
    // only thing on screen.
    LaunchedEffect(editorExportState.pendingExportPreflight) {
        if (editorExportState.pendingExportPreflight != null) showExportSheet = false
    }
    editorExportState.pendingExportPreflight?.let { preflight ->
        AlertDialog(
            modifier = Modifier.testTag("export-preflight-dialog"),
            onDismissRequest = { vm.cancelExportPreflight() },
            title = { Text("Before you export") },
            text = {
                        Column(
                            modifier = Modifier
                                .heightIn(max = 260.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                    Text(
                        "Check these before starting the export. You can continue or cancel.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    preflight.warnings.forEach { warning ->
                        Text("• $warning", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { vm.confirmExportPreflight() }) {
                    Text("Continue export")
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.cancelExportPreflight() }) { Text("Cancel") }
            }
        )
    }
    // Keep the workspace over timeline space so it does not resize the locked preview;
    // in portrait, leave the reference toolbar reachable below the panel.
    workspaceTarget?.let { captured ->
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(
                    bottom = if (editorChromeVisible(state.isFullscreenPreview) && !horizontalProjectLayout) {
                        EditorLayoutMetrics.ReferenceToolbarHeight
                    } else 0.dp
                )
        ) {
            ClipEffectWorkspaceHost(
                filters = workspaceIsFilters,
                projectId = projectId,
                originalClip = captured,
                vm = vm,
                isPlaying = savedState.isPlaying,
                onPreviewClip = {
                    workspaceDiagnostic(
                        "preview_callback project=$projectId clip=${it.id} effects=${it.workspaceEffects.size} " +
                            "target=${workspaceTarget?.id}"
                    )
                    workspacePreview = it
                },
                onSeekSource = { sourceMs ->
                    val clip = workspacePreview ?: captured
                    exoPlayer?.seekTo(sourceMs)
                    val outputMs = com.apexstudio.app.domain.model.ClipTimeMapping.projectAtSourceTime(
                        state.project?.clips.orEmpty(), clip, sourceMs
                    )
                    vm.setPlayerPosition(outputMs, forceStateSync = true)
                },
                onTogglePlayback = { vm.togglePlay() },
                onDismiss = dismissWorkspace,
                onReopenFilters = {
                    val restarted = restartFilterWorkspace(projectId, vm.state.value, dismissWorkspace) { clip ->
                        workspaceIsFilters = true
                        workspaceTarget = clip
                        workspacePreview = clip
                    }
                    if (!restarted) {
                        android.widget.Toast.makeText(context, "Select a video on the main timeline first", android.widget.Toast.LENGTH_SHORT).show()
                    }
                },
                openTimeActions = workspaceOpenTimeActions
            )
        }
    }
    }

    val aiPanelTarget = resolveLockedAiVideoTarget(projectId, state, aiPanelTargetClipId)
    val prepareAiVideoTarget: () -> Boolean = {
        val validClip = resolveLockedAiVideoTarget(projectId, vm.state.value, aiPanelTargetClipId)
        if (validClip != null) {
            vm.selectClip(validClip.id)
            true
        } else {
            android.widget.Toast.makeText(context,
                "That video is no longer selected. Close and reopen AI tools, then pick a video on the main timeline.",
                android.widget.Toast.LENGTH_SHORT).show()
            false
        }
    }
    val aiReportTarget = remember(projectId, state.project, aiPanelTarget?.id, state.selectedTextOverlayId) {
        resolveAiVideoReportTarget(projectId, state.project, aiPanelTarget, state.selectedTextOverlayId)
    }
    if (showLocalChallenge && activeEditorPanel == EditorPanelKey.LOCAL_CHALLENGE) {
        LocalChallengeOverlay(vm, onClose = { showLocalChallenge = false })
    }
    if (showAiPanel && activeEditorPanel == EditorPanelKey.AI_TOOLS) AiToolsOverlay(
        onClose = closeAiPanel,
        targetVideoName = aiPanelTarget?.name?.takeIf { it.isNotBlank() } ?: aiPanelTarget?.id,
        onOpenLocalAnalysis = {
            if (prepareAiVideoTarget()) {
                closeAiPanel()
                showLocalAnalysis = true
                activateLocalEditorPanel(EditorPanelKey.LOCAL_ANALYSIS)
            }
        },
        onOpenVideoUpscale = {
            if (prepareAiVideoTarget()) {
                closeAiPanel()
                showVideoUpscale = true
                activateLocalEditorPanel(EditorPanelKey.VIDEO_UPSCALE)
            }
        },
        onOpenBackgroundReplace = {
            if (prepareAiVideoTarget()) {
                closeAiPanel()
                vm.openBackgroundPanel()
            }
        },
        onOpenCaptions = {
            if (prepareAiVideoTarget()) {
                closeAiPanel()
                vm.openCaptionsPanel()
            }
        },
        reportTarget = aiReportTarget, reportState = aiContentReportState,
        onSubmitReport = { target, reason -> vm.submitAiContentReport(target, reason) },
        isReportTargetCurrent = { target ->
            isAiReportTargetCurrent(projectId, vm.state.value.project, target)
        },
        onClearReportFeedback = vm::clearAiContentReportFeedback)
    if (showVideoPresets && activeEditorPanel == EditorPanelKey.VIDEO_PRESETS) {
        ProjectVideoPresetsOverlay(vm, onClose = { showVideoPresets = false })
    }
    if (showVideoUpscale && activeEditorPanel == EditorPanelKey.VIDEO_UPSCALE) {
        VideoUpscaleOverlay(vm, onClose = { showVideoUpscale = false })
    }
    if (showLocalAnalysis && activeEditorPanel == EditorPanelKey.LOCAL_ANALYSIS) LocalAnalysisOverlay(vm = vm, onClose = { showLocalAnalysis = false },
        onPreviewSourceTime = { analyzedClipId, sourceMs ->
            val clips = vm.state.value.project?.clips.orEmpty()
            val analyzedClip = clips.firstOrNull { it.id == analyzedClipId }
            if (analyzedClip != null) {
                val projectMs = com.apexstudio.app.domain.model.ClipTimeMapping
                    .projectAtSourceTime(clips, analyzedClip, sourceMs)
                seekPlayerAndState(projectMs)
            }
        })
    if (showCropPanel && activeEditorPanel == EditorPanelKey.CROP) {
        Box(Modifier.fillMaxSize().clickable { showCropPanel = false }, contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.fillMaxWidth().clickable(enabled = false) {}) {
                CropToolsOverlay(state, vm, onClose = { showCropPanel = false })
            }
        }
    }

    // Modal overlays — each extracted to its own composable (see
    // EditorScreenOverlays.kt) to keep EditorScreen under the JVM 64KB
    // method limit. Pure extraction, behavior unchanged.
    if (activeEditorPanel == EditorPanelKey.TRIM) {
        TrimPanelOverlay(state = state, vm = vm, exoPlayer = exoPlayer, onExport = onExport)
    }
    if (activeEditorPanel == EditorPanelKey.VIDEO_DRAWING) VideoDrawingToolsOverlay(
        isOpen = showVideoDrawingTools,
        tool = drawingTool,
        colorArgb = drawingColorArgb,
        brushWidth = drawingBrushWidth,
        strokeCount = state.project?.videoDrawings.orEmpty()
            .filter { it.clipId == mainPreviewClip?.id }.sumOf { it.strokes.size },
        onToolChange = { drawingTool = it },
        onColorChange = { drawingColorArgb = it },
        onBrushWidthChange = { drawingBrushWidth = it },
        onUndo = { vm.undoVideoDrawingStroke(mainPreviewClip?.id) },
        onClear = { vm.clearVideoDrawings(mainPreviewClip?.id) },
        onClose = { showVideoDrawingTools = false }
    )
    if (activeEditorPanel == EditorPanelKey.GPU_FILTER) {
        GpuFilterPanelOverlay(state = state, vm = vm, filterEngine = filterEngine)
    }
    if (activeEditorPanel == EditorPanelKey.COLOR_GRADING) {
        ColorGradingPanelOverlay(state = state, vm = vm, filterEngine = filterEngine)
    }
    if (activeEditorPanel == EditorPanelKey.ADJUSTMENTS) AdjustmentsPanelOverlay(state = state, vm = vm, filterEngine = filterEngine)
    if (activeEditorPanel == EditorPanelKey.QUALITY_ENHANCE) QualityEnhanceSheetOverlay(
        state = state,
        vm = vm,
        filterEngine = filterEngine,
        onOpenExport = { showExportSheet = true }
    )
    MagicPanelOverlay(state = state, vm = vm)
    AdjustmentLayerInspectorOverlay(state = state, vm = vm)

    // Photo-editing sheet: main-track images and probed still-image overlays
    // share the same per-clip PhotoEditSettings pipeline.
    val photoEditClip = currentSelectedClip?.takeIf {
        it.type == ClipType.IMAGE ||
            (it.type == ClipType.OVERLAY && effectiveOverlayIsVideo[it.id] == false)
    }
    if (activeEditorPanel == EditorPanelKey.PHOTO_EDIT && state.photoEditPanelOpen && photoEditClip != null) {
        PhotoEditSheet(
            photoEditClip = photoEditClip,
            tab = state.photoEditTab,
            vm = vm
        )
    }

    if (activeEditorPanel == EditorPanelKey.FX) FxPanelOverlay(
        state = state,
        vm = vm,
        overlayIsVideo = effectiveOverlayIsVideo,
        onOpenClipWorkspace = { workspaceIsFilters = false; openEffectsWorkspace(false) }
    )

    // The compact per-clip Effects grid is hosted inside the preview
    // pane (see the `preview = { ... }` lambda above) so it never covers
    // the timeline or dock. `showEffectsBottomSheet` is its visibility
    // state; the trigger lives in the preview as well.
    if (activeEditorPanel == EditorPanelKey.TRANSMISSION) {
        TransmissionTemplatesOverlay(state = state, vm = vm, templates = transmissionTemplates)
    }
    // Auto Templates (TikTok-style): strip panel rendered here, not
    // in EditorScreenOverlays.kt. Scrim tap = Cancel (restores the
    // pre-preview edit); the panel itself handles Apply/Cancel and
    // then calls onClose. Preview stays visible above the sheet.
    if (activeEditorPanel == EditorPanelKey.AUTO_TEMPLATES && state.autoTemplatePanelOpen) {
        Box(
            modifier = Modifier.fillMaxSize().clickable { vm.cancelAutoTemplatePreview() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
                AutoTemplatesPanel(state = state, vm = vm, onClose = { activeEditorPanel = null })
            }
        }
    }
    if (activeEditorPanel == EditorPanelKey.TRANSITION) TransitionPickerOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.TEXT) TextPanelOverlay(
        state = state,
        vm = vm,
        initialTab = if (entryWorkspace == "text-styles") TextPanelTab.PRESETS
            else TextPanelTab.entries.firstOrNull { it.name == state.textPanelInitialTab }
                ?: TextPanelTab.EDIT,
        initialShowBanners = state.textPanelInitialTab == "BANNERS",
        onCloseWorkspace = { if (entryWorkspace == "text-styles") onCloseWorkspace() }
    )
    // Consolidated Text sheet behind the toolbar Text entry: every
    // entry routes to its real existing flow (see TextHubEntry).
    if (activeEditorPanel == EditorPanelKey.TEXT_HUB) TextHubSheet(
        onClose = {
            vm.closeTextHub()
            activeEditorPanel = null
        },
        onEntry = { entry ->
            when (entry) {
                TextHubEntry.TEXT_FX -> vm.openTextPanel("PRESETS")
                TextHubEntry.BANNERS -> vm.openTextPanel("BANNERS")
                TextHubEntry.ADD_TEXT -> {
                    val clip = mainPreviewClip
                        ?: state.project?.clips?.firstOrNull {
                            it.trackIndex == 0 && (it.type == ClipType.VIDEO || it.type == ClipType.IMAGE)
                        }
                        ?: state.project?.clips?.firstOrNull()
                    if (clip != null) {
                        // Prince, 21 Dec 2026: "Add text par text box
                        // na khule, direct editor screen par likhna
                        // start" — no panel; the fresh text mounts
                        // selected on canvas and the inline keyboard
                        // opens there (AnimatedTextOverlayView).
                        vm.addTextOverlay(clip.id)
                        vm.closeTextHub()
                        activeEditorPanel = null
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Add a video clip first, then add text",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                TextHubEntry.AUTO_CAPTIONS -> vm.openCaptionsPanel()
                TextHubEntry.STICKERS -> vm.openStickerPanel()
                TextHubEntry.DRAW -> {
                    if (mainPreviewClip != null) {
                        isDrawingMode = true
                        showVideoDrawingTools = true
                        activateLocalEditorPanel(EditorPanelKey.VIDEO_DRAWING)
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Draw: select a video clip on the timeline first",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
    )
    if (activeEditorPanel == EditorPanelKey.AUDIO_MIXER) AudioMixerPanelOverlay(
        state = state,
        audioState = audioState,
        vm = vm,
        onImportLocalAudio = importPhoneMusic,
        onOpenRoyaltyFreeSheet = {
            showRoyaltyFreeSheet = true
            activateLocalEditorPanel(EditorPanelKey.ROYALTY_MUSIC_SHEET)
        },
        // Phase 4: live visualizer needs the player audio session.
        audioSessionId = exoPlayer?.audioSessionId ?: 0
    )

    // Volume + Fade sheets — extracted to overlay composables to keep this
    // composable under the JVM 64KB method limit.
    if (activeEditorPanel == EditorPanelKey.CLIP_VOLUME) ClipVolumeSheetOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.AUDIO_FADE) AudioFadeSheetOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.VOICE_ISOLATE) VoiceIsolateSheetOverlay(state = state, vm = vm)

    if (activeEditorPanel == EditorPanelKey.ROYALTY_MUSIC_SHEET ||
        activeEditorPanel == EditorPanelKey.ROYALTY_MUSIC_DIALOG) {
        RoyaltyMusicSheetOverlay(
            showRoyaltyFreeSheet = showRoyaltyFreeSheet && activeEditorPanel == EditorPanelKey.ROYALTY_MUSIC_SHEET,
            onCloseRoyaltyFreeSheet = { showRoyaltyFreeSheet = false },
            state = state,
            vm = vm,
            onImportLocalAudio = importPhoneMusic
        )
    }
    EditorCoreToolOverlays(state = state, vm = vm, activeEditorPanel = activeEditorPanel)
    if (activeEditorPanel == EditorPanelKey.SIGNATURE) SignaturePanelOverlay(
        state = state,
        vm = vm,
        mediaPicker = mediaPicker,
        onOpenImagePicker = {
            openMediaPicker(
                MediaPickerRequest(
                    filter = PickerMediaFilter.PHOTO_ONLY,
                    initialTab = PickerMediaTab.PHOTOS,
                    maxSelection = 1,
                    allowStock = false
                )
            )
        }
    )
    EditorVoiceToolOverlays(state = state, vm = vm, activeEditorPanel = activeEditorPanel)
    if (activeEditorPanel == EditorPanelKey.COVER) CoverPanelOverlay(
        state = state,
        vm = vm,
        mediaPicker = mediaPicker,
        onOpenImagePicker = {
            pendingCoverImagePick = true
            openMediaPicker(
                MediaPickerRequest(
                    filter = PickerMediaFilter.PHOTO_ONLY,
                    initialTab = PickerMediaTab.PHOTOS,
                    maxSelection = 1
                )
            )
        }
    )
    EditorClipToolOverlays(state = state, vm = vm, activeEditorPanel = activeEditorPanel)
    if (activeEditorPanel == EditorPanelKey.MARKER_LIST) MarkerListPanelOverlay(
        state = state,
        vm = vm,
        onSeekToMarker = { targetMs -> seekPlayerAndState(targetMs) }
    )
    EditorMarkerToolOverlays(state = state, vm = vm, activeEditorPanel = activeEditorPanel)

    // ---- Phase 3 overlays ----
    // Compound clips: nest render progress (with cancel) + result message.
    NestProgressOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.EDIT_PACK) EditPackPanelOverlay(state = state, vm = vm, onOpenTimeActions = {
        vm.closeEditPackPanel()
        activeEditorPanel = null
        workspaceIsFilters = false
        openEffectsWorkspace(true)
    })
    if (activeEditorPanel == EditorPanelKey.ADJUST_PACK) AdjustPackPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.MEGA_PACK) MegaPackPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.COLOR_SCOPES) ColorScopesPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.BG_REMOVER) BgRemoverPanelOverlay(state = state, vm = vm)
    // Workstream E (PR-A): per-clip Background removal preview matte.
    if (activeEditorPanel == EditorPanelKey.BACKGROUND_REMOVAL) BackgroundRemovalPanelOverlay(state = state, vm = vm)
    // PR-G: per-clip Background replace (MediaPipe segmentation).
    if (activeEditorPanel == EditorPanelKey.BACKGROUND_REPLACE) BackgroundReplacePanelOverlay(
        state = state,
        vm = vm,
        onPickBackgroundImage = {
            pendingBgReplaceImagePick = true
            openMediaPicker(
                MediaPickerRequest(
                    filter = PickerMediaFilter.PHOTO_ONLY,
                    initialTab = PickerMediaTab.PHOTOS,
                    maxSelection = 1
                )
            )
        }
    )
    if (activeEditorPanel == EditorPanelKey.LYRIC_BROLL && state.lyricBrollPanelOpen) {
        LyricBrollPanel(state = state, vm = vm)
    }
    if (activeEditorPanel == EditorPanelKey.AUTO_EDIT && state.autoEditPanelOpen) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { vm.closeAutoEditPanel() },
            contentAlignment = Alignment.BottomCenter
        ) {
            Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
                AutoEditPanel(state = state, vm = vm)
            }
        }
    }
    if (activeEditorPanel == EditorPanelKey.AUTO_CLIP) AutoClipPanelOverlay(
        state = state,
        vm = vm,
        onOpenMusicForMood = { mood ->
            musicMoodFilter = mood
            vm.openMusicLibraryPanel()
        }
    )
    if (activeEditorPanel == EditorPanelKey.MUSIC_LIBRARY) MusicLibraryPanelOverlay(
        state = state,
        vm = vm,
        initialMood = musicMoodFilter,
        onAddTrack = { title, filePath, durationMs ->
            vm.addAudioTrack(
                name = title,
                uri = filePath,
                kind = AudioTrack.Kind.MUSIC,
                sourceDurationMs = durationMs
            )
            musicMoodFilter = null
        }
    )
    if (activeEditorPanel == EditorPanelKey.SFX_LIBRARY) SfxLibraryPanelOverlay(
        state = state,
        vm = vm,
        onAddEffect = { effect, filePath, durationMs, intensity ->
            vm.addAudioTrack(
                name = effect.displayName,
                uri = filePath,
                kind = AudioTrack.Kind.SFX,
                sourceDurationMs = durationMs,
                sfxEffectId = effect.id,
                sfxIntensity = intensity
            )
        }
    )
    if (activeEditorPanel == EditorPanelKey.HISTORY_DRAFTS) HistoryDraftsPanelOverlay(
        state = state,
        vm = vm,
        projects = savedProjects
    )
    CapCutMediaPickerDialog(
        request = activeMediaPickerRequest,
        onDismiss = {
            activeMediaPickerRequest = null
            pendingBgReplaceImagePick = false
            pendingCoverImagePick = false
            vm.clearPendingReplace()
        },
        onConfirm = { uris, originalQuality ->
            val req = activeMediaPickerRequest ?: return@CapCutMediaPickerDialog
            activeMediaPickerRequest = null
            mediaPicker.importSelectedUris(
                ownerScope = scope,
                uris = uris,
                originalQuality = originalQuality,
                filter = req.filter
            )
        },
        onStockFilePicked = { file, _, _ ->
            val req = activeMediaPickerRequest ?: return@CapCutMediaPickerDialog
            activeMediaPickerRequest = null
            mediaPicker.importSelectedUris(
                ownerScope = scope,
                uris = listOf(Uri.fromFile(file)),
                originalQuality = true,
                filter = req.filter
            )
        }
    )
}


private data class EditorWorkspaceProps(
    val projectId: String,
    val state: EditorState,
    val vm: EditorViewModel,
    val seekPlayerAndState: (Long) -> Unit,
    val isFullscreenPreview: Boolean,
    val isTimelineFocusMode: Boolean,
    val onTimelineFocusModeChange: (Boolean) -> Unit,
    val horizontalProjectLayout: Boolean,
    val previewAspectRatio: Float?,
    val compactTimelinePaneHeight: androidx.compose.ui.unit.Dp,
    val manualTimelinePaneHeight: androidx.compose.ui.unit.Dp?,
    val onManualTimelinePaneHeightChange: (androidx.compose.ui.unit.Dp?) -> Unit,
    val onManualTimelinePaneHeightFinished: (androidx.compose.ui.unit.Dp?) -> Unit,
    val showVideoPropertiesAction: Boolean,
    val currentSelectedClip: MediaClip?,
    val exoPlayer: ExoPlayer?,
    val transitionPreviewPlayer: ExoPlayer?,
    val transitionPreviewReady: Boolean,
    val transitionPreviewEligible: Boolean,
    val transitionPreviewFailed: Boolean,
    val transitionPreviewNotice: String?,
    val isCoverMode: Boolean,
    val previewTierSize: com.apexstudio.app.data.preview.PreviewVideoSize,
    val lowEndMode: Boolean,
    val onOpenPreviewAddMediaMenu: () -> Unit,
    val overlayPlayer: ExoPlayer?,
    val effectiveOverlayIsVideo: Map<String, Boolean>,
    val mediaImportProgress: com.apexstudio.app.data.picker.MediaImportProgress,
    val onCancelMediaImport: () -> Unit,
    val showTransformBox: Boolean,
    val lockPreviewGeometry: Boolean,
    val drawingEnabled: Boolean,
    val drawingTool: com.apexstudio.app.domain.model.VideoDrawingTool,
    val drawingColorArgb: Long,
    val drawingBrushWidth: Float,
    val currentEffects: List<androidx.media3.common.Effect>,
    val showEffectsBottomSheet: Boolean,
    val onShowEffectsBottomSheet: () -> Unit,
    val onConfirmEffects: (MediaClip) -> Unit,
    val onCancelEffects: () -> Unit,
    val previewPlaybackSuspended: Boolean,
    val premiumChrome: Boolean,
    val premiumChromeState: PremiumChromeState,
    val premiumChromeActions: PremiumChromeActions,
    val onScrubActiveChange: (Boolean) -> Unit,
    val onOpenTimelineAddMediaMenu: (ClipType) -> Unit,
)

@Composable
private fun ColumnScope.EditorWorkspace(props: EditorWorkspaceProps) {
    // The editor follows the actual media aspect on every window size.
    // The explicit side-inspector layout remains available to other hosts.
    AdaptiveEditorWorkspace(
        landscape = false,
        horizontalProjectMode = props.horizontalProjectLayout,
        previewAspectRatio = props.previewAspectRatio,
        focused = props.isTimelineFocusMode,
        fullscreen = props.isFullscreenPreview,
        compactTimelinePaneHeight = props.compactTimelinePaneHeight,
        manualTimelinePaneHeight = props.manualTimelinePaneHeight,
        onManualTimelinePaneHeightChange = props.onManualTimelinePaneHeightChange,
        onManualTimelinePaneHeightFinished = props.onManualTimelinePaneHeightFinished,
        showVideoPropertiesAction = props.showVideoPropertiesAction,
        preview = {
            val previewColumnScope = this
            Box(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalEditorPreviewEffects provides props.currentEffects) {
                    previewColumnScope.EditorPreviewSection(
                        state = props.state,
                        vm = props.vm,
                        exoPlayer = props.exoPlayer,
                        previewPlayer = props.exoPlayer,
                        isTransitionPreview = props.transitionPreviewReady,
                        transitionPlayer = props.transitionPreviewPlayer.takeIf {
                            com.apexstudio.app.ui.screens.editor.shouldAttachTransitionSurface(
                                eligible = props.transitionPreviewEligible,
                                failed = props.transitionPreviewFailed,
                                hasPlayer = it != null
                            )
                        },
                        transitionPlayerVisible = props.transitionPreviewReady,
                        transitionPreviewNotice = props.transitionPreviewNotice,
                        isCoverMode = props.isCoverMode,
                        isTimelineFocusMode = props.isTimelineFocusMode,
                        isFullscreenPreview = props.isFullscreenPreview,
                        onFullscreenToggle = { props.vm.toggleFullscreenPreview() },
                        currentSelectedClip = props.currentSelectedClip,
                        previewTierWidth = props.previewTierSize.width,
                        previewTierHeight = props.previewTierSize.height,
                        lowEndPerformanceMode = props.lowEndMode,
                        seekPlayerAndState = props.seekPlayerAndState,
                        onOpenAddMediaMenu = props.onOpenPreviewAddMediaMenu,
                        overlayPlayer = props.overlayPlayer,
                        overlayIsVideo = props.effectiveOverlayIsVideo,
                        mediaImportProgress = props.mediaImportProgress,
                        onCancelMediaImport = props.onCancelMediaImport,
                        fitAvailableHeight = true,
                        showTransformBox = props.showTransformBox,
                        lockPreviewGeometry = props.lockPreviewGeometry,
                        drawingEnabled = props.drawingEnabled,
                        drawingTool = props.drawingTool,
                        drawingColorArgb = props.drawingColorArgb,
                        drawingBrushWidth = props.drawingBrushWidth
                    )
                }

                // Compact per-clip Effects grid stays anchored to the preview pane.
                if (props.showEffectsBottomSheet && props.currentSelectedClip != null) {
                    EffectsBottomSheet(
                        originalClip = props.currentSelectedClip,
                        onConfirm = props.onConfirmEffects,
                        onCancel = props.onCancelEffects,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .testTag("open-effects-bottom-sheet")
                ) {
                    IconButton(
                        onClick = props.onShowEffectsBottomSheet,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(ApexPalette.BgElevated.copy(alpha = 0.9f))
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterList,
                            contentDescription = "Open effects grid",
                            tint = ApexPalette.NeonPurple
                        )
                    }
                }
            }
        },
        timeline = { timelinePaneResized ->
            if (editorChromeVisible(props.isFullscreenPreview) && !props.previewPlaybackSuspended) {
                if (props.premiumChrome) {
                    PremiumStatusChrome(props.premiumChromeState, Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
                    PremiumTransportChrome(props.premiumChromeState, props.premiumChromeActions)
                }
                // Premium chrome replaces playback controls only; the real timeline remains visible.
                EditorTransportSection(
                    showPlaybackBar = !props.premiumChrome,
                    compactLandscape = false,
                    state = props.state,
                    vm = props.vm,
                    seekPlayerAndState = props.seekPlayerAndState,
                    isTimelineFocusMode = props.isTimelineFocusMode,
                    onTimelineFocusModeChange = props.onTimelineFocusModeChange,
                    isFullscreenPreview = props.isFullscreenPreview,
                    horizontalProjectLayout = props.horizontalProjectLayout,
                    timelinePaneResized = timelinePaneResized && props.manualTimelinePaneHeight != null,
                    fillTimelineViewport = timelinePaneResized,
                    onScrubActiveChange = props.onScrubActiveChange,
                    onOpenAddMediaMenu = props.onOpenTimelineAddMediaMenu
                )
            }
        },
        inspector = { LandscapeVideoInspector(props.state, props.vm) }
    )
}

/**
 * Keep editor overlay call trees outside the oversized content composable.
 * EditorScreenContent is close to ART's DEX verifier register limit on device.
 */
@Composable
private fun EditorCoreToolOverlays(
    state: EditorState,
    vm: EditorViewModel,
    activeEditorPanel: EditorPanelKey?,
) {
    if (activeEditorPanel == EditorPanelKey.SPEED) SpeedPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.STICKER) StickerPanelOverlay(state = state, vm = vm)
    NovaLayersOverlay(state = state, vm = vm)
    StockLibraryOverlay(state = state, vm = vm)
    ScriptToVideoOverlay(state = state, vm = vm)
    if (state.sadSongOpen) SadSongOverlay(vm = vm, onDismiss = { vm.closeSadSongModal() })
    UpscaleSheetOverlay(state = state, vm = vm)
    AeScriptsOverlay(state = state, vm = vm)
    NovaToolsOverlay(state = state, vm = vm)
    LayoutPickerOverlay(state = state, vm = vm)
    AdvancedSettingsOverlay(state = state, vm = vm)
}

@Composable
private fun EditorVoiceToolOverlays(
    state: EditorState,
    vm: EditorViewModel,
    activeEditorPanel: EditorPanelKey?,
) {
    if (activeEditorPanel == EditorPanelKey.VOICE_RECORDER) VoiceRecorderOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.TTS_VOICEOVER) TtsVoiceoverOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.AR_FILTER) ArFilterPanelOverlay(state = state, vm = vm)
}

@Composable
private fun EditorClipToolOverlays(
    state: EditorState,
    vm: EditorViewModel,
    activeEditorPanel: EditorPanelKey?,
) {
    if (activeEditorPanel == EditorPanelKey.CHROMA_KEY) ChromaKeyPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.MASK) MaskPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.PIN_SWAY) PinSwayPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.CAMERA_TRACKING) CameraTrackingPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.WATERMARK) WatermarkPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.BEAT_SYNC) BeatSyncPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.OBJECT_TRACKING) ObjectTrackingPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.SLICE_REVEAL) SliceRevealPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.TEXT_MASK) TextMaskPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.OVERLAY_PROPERTIES) OverlayPropertiesPanelOverlay(state = state, vm = vm)
    if (state.freeTransformOpen) FreeTransformPanelOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.HELP) HelpDialogOverlay(state = state, vm = vm)
}

@Composable
private fun EditorMarkerToolOverlays(
    state: EditorState,
    vm: EditorViewModel,
    activeEditorPanel: EditorPanelKey?,
) {
    if (activeEditorPanel == EditorPanelKey.MARKER_DIALOG) MarkerDialogOverlay(state = state, vm = vm)
    if (activeEditorPanel == EditorPanelKey.KEYFRAME) KeyframePanelOverlay(state = state, vm = vm)
}


/**
 * Photo-editing bottom sheet (PR F). Extracted from [EditorScreen] as a
 * top-level composable to keep EditorScreen under the 64KB JVM method limit.
 */
@Composable
private fun PhotoEditSheet(
    photoEditClip: com.apexstudio.app.domain.model.MediaClip,
    tab: com.apexstudio.app.presentation.state.PhotoEditTab,
    vm: com.apexstudio.app.presentation.viewmodel.EditorViewModel
) {
    val photoAiState by vm.photoAiEnhanceUi.collectAsStateWithLifecycle()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Transparent) // Pro Phase 1: locked preview stays visible
            .clickable { vm.closePhotoEditPanel() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {}
        ) {
            PhotoEditPanel(
                photoUri = photoEditClip.uri,
                settings = photoEditClip.photoEdit,
                tab = tab,
                onTabChange = { vm.setPhotoEditTab(it) },
                onCropAspectPreset = { vm.setPhotoCropAspectPreset(photoEditClip.id, it) },
                onAdjust = { transform -> vm.updatePhotoAdjustments(photoEditClip.id, transform) },
                onResetAdjust = { vm.resetPhotoAdjustments(photoEditClip.id) },
                onFilterSelect = { vm.setPhotoFilter(photoEditClip.id, it) },
                onFilterIntensity = { vm.setPhotoFilterIntensity(photoEditClip.id, it) },
                onRotate90 = { vm.rotatePhotoClockwise(photoEditClip.id) },
                onFlipH = { vm.togglePhotoFlipHorizontal(photoEditClip.id) },
                onFlipV = { vm.togglePhotoFlipVertical(photoEditClip.id) },
                onKenBurns = { vm.setPhotoKenBurns(photoEditClip.id, it) },
                onCanvasChange = { canvas -> vm.setPhotoCanvas(photoEditClip.id, canvas) },
                onAutoEnhance = { vm.applyPhotoAutoEnhance(photoEditClip.id) },
                onDenoise = { vm.applyPhotoDenoise(photoEditClip.id) },
                onSharpen = { vm.applyPhotoSharpen(photoEditClip.id) },
                onPhotoUpscale = { vm.applyPhotoAiUpscale(photoEditClip.id) },
                onFaceCrop = { vm.applyPhotoFaceCrop(photoEditClip.id) },
                onStabilize = { enabled -> vm.setPhotoStabilize(photoEditClip.id, enabled) },
                photoAiState = photoAiState,
                onCancelPhotoAi = { vm.cancelPhotoAiEnhance() },
                onResetAll = { vm.resetPhotoEdits(photoEditClip.id) },
                onClose = { vm.closePhotoEditPanel() }
            )
        }
    }
}
