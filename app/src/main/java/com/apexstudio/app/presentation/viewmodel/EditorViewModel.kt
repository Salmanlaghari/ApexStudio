package com.apexstudio.app.presentation.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import com.apexstudio.app.data.crashlog.CrashMarker
import com.apexstudio.app.data.engine.AudioEngine
import com.apexstudio.app.data.engine.ColorGradingEngine
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.media.MediaAnalyzer
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.repository.MediaRepository
import com.apexstudio.app.data.repository.ProjectRepository
import com.apexstudio.app.data.template.TransmissionTemplate
import com.apexstudio.app.data.template.TimelineTemplateManager
import com.apexstudio.app.ai.AiCancellationToken
import com.apexstudio.app.data.aireport.AiContentReportReason
import com.apexstudio.app.data.aireport.AiContentReportTarget
import com.apexstudio.app.data.aireport.FileAiContentReportStore
import com.apexstudio.app.data.aireport.isCurrentAiContentReportTarget
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** In-memory undo unit: preserve project lanes, editor-only layers, and LUT comparison mode. */
internal data class EditorUndoSnapshot(
    val project: Project,
    val hiddenVideoLayers: Set<Int>,
    val lockedVideoLayers: Set<Int>,
    val extraVideoLayers: Set<Int>,
    val lutCompareMode: Boolean = false,
    /** Captured only for original-video mute edits; transient engine mute stays outside other undo operations. */
    val audioMuteState: Boolean? = null,
) : List<MediaClip> by project.clips


class EditorViewModel(
    internal val repo: MediaRepository = MediaRepository,
    internal val context: android.content.Context? = null,
    internal val projectId: String? = null,
    internal val savedStateHandle: SavedStateHandle? = null
) : ViewModel() {

    internal val _state = MutableStateFlow(
        EditorState(
            selectedClipIds = savedStateHandle?.get<ArrayList<String>>(SELECTED_CLIP_IDS_KEY)?.toSet()
                ?: emptySet(),
            multiSelectMode = savedStateHandle?.get<Boolean>(MULTI_SELECT_MODE_KEY) ?: false,
        )
    )
    val state: StateFlow<EditorState> = _state.asStateFlow()

    /** Serializes project Color commits so concurrent grade applications preserve undo order. */
    internal val projectColorGradeCommitLock = Any()

    private companion object {
        const val SELECTED_CLIP_IDS_KEY = "editor.selectedClipIds"
        const val MULTI_SELECT_MODE_KEY = "editor.multiSelectMode"
    }

    private val aiContentReportController = AiContentReportController(
        store = context?.let { FileAiContentReportStore(java.io.File(it.filesDir, "ai-content-reports")) },
        scope = viewModelScope
    )
    val aiContentReportState: StateFlow<AiContentReportUiState> = aiContentReportController.state

    fun submitAiContentReport(target: AiContentReportTarget?, reason: AiContentReportReason) {
        val expectedProjectId = projectId?.takeIf { it.isNotBlank() } ?: target?.projectId.orEmpty()
        val isCurrent = {
            isCurrentAiContentReportTarget(expectedProjectId, _state.value.project, target)
        }
        if (target == null || target.projectId.isBlank() || target.clipId.isBlank()) {
            aiContentReportController.submit(target, reason, isCurrent)
            return
        }
        if (!isCurrent()) {
            aiContentReportController.rejectStaleTarget()
            return
        }
        aiContentReportController.submit(target, reason, isCurrent)
    }

    fun clearAiContentReportFeedback() = aiContentReportController.clearFeedback()

    /**
     * Auto-caption UI state (Whisper). Instance-scoped so it can't
     * bleed between editors (multi-window / tests).
     */
    internal val _captionUi = MutableStateFlow(CaptionUiState())
    val captionUi: StateFlow<CaptionUiState> = _captionUi.asStateFlow()

    /** Review-before-apply filler candidates, scoped to this editor instance. */
    internal val _captionFillerReviewState = MutableStateFlow(CaptionFillerReviewState())
    val captionFillerReview: StateFlow<CaptionFillerReviewState> = _captionFillerReviewState.asStateFlow()

    /**
     * In-flight auto-caption transcription job (Whisper). Cancelled when
     * the user taps Cancel, switches language, or leaves the editor.
     */
    internal var captionJob: Job? = null

    /** AI Auto Edit analysis job, pre-cut base state and small PCM cache (instance scoped). */
    internal var autoEditJob: Job? = null
    internal var autoEditBaseState: EditorState? = null
    internal var autoEditPcmCache: Pair<String, FloatArray>? = null

    /**
     * Caption-translation UI state (ML Kit Translate, on-device).
     * Instance-scoped for the same reason as [_captionUi].
     */
    internal val _captionTranslateUi = MutableStateFlow(CaptionTranslateUiState())
    val captionTranslateUi: StateFlow<CaptionTranslateUiState> = _captionTranslateUi.asStateFlow()

    /** In-flight caption-translation job; cancelled on Cancel / new request. */
    internal var captionTranslateJob: Job? = null

    /** Engine seam: unit tests substitute a fake translator engine. */
    internal var captionTranslateEngineFactory: () -> com.apexstudio.app.data.captions.CaptionTranslatorEngine =
        { com.apexstudio.app.data.captions.MlKitCaptionTranslatorEngine() }

    /** Offline heuristic scene/trim/crop analysis; never a learned-model result. */
    internal val _localAnalysis = MutableStateFlow(LocalAnalysisUiState())
    val localAnalysis: StateFlow<LocalAnalysisUiState> = _localAnalysis.asStateFlow()
    internal var localAnalysisJob: Job? = null
    internal var localAnalysisToken: AiCancellationToken? = null

    /** Monotonic guard against stale asynchronous verification of downloaded FX selections. */
    internal var activeFxSelectionRequest: Long = 0L

    /**
     * Auto-template live preview: exact editor state before the first
     * preview tap. Apply pushes it as the single Undo entry; Cancel
     * restores it verbatim. Null when no preview session is active.
     */
    internal var autoTemplatePreviewSnapshot: com.apexstudio.app.presentation.state.EditorState? = null
    internal var autoTemplatePreviewTemplateId: String? = null

    /** Sparse offline face-track suggestions are review-only and separate from protected AI actions. */
    internal val _faceTrackReview = MutableStateFlow(FaceTrackReviewUiState())
    val faceTrackReview: StateFlow<FaceTrackReviewUiState> = _faceTrackReview.asStateFlow()
    internal var faceTrackReviewJob: Job? = null
    internal var faceTrackReviewToken: AiCancellationToken? = null

    /** Motion tracking (Wave 3): pick state + cancellable job, keyframes written on completion. */
    internal val _motionTracking = MutableStateFlow(MotionTrackingUiState())
    val motionTracking: StateFlow<MotionTrackingUiState> = _motionTracking.asStateFlow()
    internal var motionTrackJob: Job? = null
    internal var motionTrackToken: AiCancellationToken? = null
    internal var cameraTrackingJob: Job? = null
    internal var cameraTrackingToken: AiCancellationToken? = null

    internal val _gestureEditing = MutableStateFlow(GestureEditingUiState())
    val gestureEditing: StateFlow<GestureEditingUiState> = _gestureEditing.asStateFlow()
    internal var editorGestureSession: EditorGestureSession? = null

    /**
     * Background-replace UI state (MediaPipe person segmentation,
     * PR-G). Instance-scoped so it can't bleed between editors.
     */
    internal val _backgroundUi = MutableStateFlow(BackgroundUiState())
    val backgroundUi: StateFlow<BackgroundUiState> = _backgroundUi.asStateFlow()

    /**
     * In-flight background-replace processing job. Cancelled when
     * the user taps Cancel or leaves the editor.
     */
    internal var backgroundJob: Job? = null

    /** Offline ESPCN render request; scoped to this editor and cancelled with its lifecycle. */
    internal val _videoUpscaleUi = MutableStateFlow(VideoUpscaleUiState())
    val videoUpscaleUi: StateFlow<VideoUpscaleUiState> = _videoUpscaleUi.asStateFlow()
    internal var videoUpscaleJob: Job? = null

    /** Offline still-photo ESPCN and MediaPipe face-crop actions, isolated per editor instance. */
    internal val _photoAiEnhanceUi = MutableStateFlow(PhotoAiEnhanceUiState())
    val photoAiEnhanceUi: StateFlow<PhotoAiEnhanceUiState> = _photoAiEnhanceUi.asStateFlow()
    internal var photoAiEnhanceJob: Job? = null

    /** Captured on opening the recorder, independent of recording-time playback. */
    internal var voiceOverStartMs: Long = 0L

    /**
     * Stock-device TTS engine, created lazily by EditorTtsController and
     * shut down in onCleared(). Held as the interface so tests can inject
     * a fake synthesizer.
     */
    internal var ttsSynthesizer: com.apexstudio.app.data.tts.TtsSynthesizer? = null
    internal var ttsGenerationJob: Job? = null
    internal var ttsPreviewJob: Job? = null
    internal var ttsPreviewPlayer: android.media.MediaPlayer? = null
    internal var ttsPreviewFile: java.io.File? = null

    /** Test seam: when set, used to create the synthesizer instead of the stock engine. */
    internal var ttsSynthesizerFactory: (() -> com.apexstudio.app.data.tts.TtsSynthesizer)? = null

    internal fun requireTtsSynthesizer(): com.apexstudio.app.data.tts.TtsSynthesizer =
        ttsSynthesizer ?: (ttsSynthesizerFactory?.invoke()
            ?: com.apexstudio.app.data.tts.AndroidTtsSynthesizer(context))
            .also { ttsSynthesizer = it }

    /**
     * Live playback position, updated on EVERY position tick (~30/s) by
     * [setPlayerPosition]. This is the 60fps-safe playhead stream: the
     * timeline playhead overlay collects it in a tiny composable, so
     * playback ticks do NOT recompose the whole timeline.
     *
     * Deliberately separate from [_state]: pushing every tick through
     * [EditorState] recomposed the ENTIRE EditorScreen (all panels,
     * preview, transport, toolbar) 30x/s. The state's
     * [EditorState.playerPositionMs] is now a ~10Hz mirror, synced by
     * [setPlayerPosition] (throttled) and forced on every seek / pause /
     * user action. UI that needs the live value reads this flow (or
     * [livePlayheadMs]); UI that reads the state copy gets the 10Hz
     * mirror, which is plenty for timecode text and panel playheads.
     */
    internal val _playerPosition = MutableStateFlow(0L)
    val playerPositionFlow: StateFlow<Long> = _playerPosition.asStateFlow()

    /** Count main-preview frames confirmed rendered by ExoPlayer's listener. */
    private val _previewFrameGeneration = MutableStateFlow(0L)
    internal val previewFrameGeneration: StateFlow<Long> = _previewFrameGeneration.asStateFlow()
    private val _previewFrameSourceId = MutableStateFlow<String?>(null)
    internal val previewFrameSourceId: StateFlow<String?> = _previewFrameSourceId.asStateFlow()
    internal fun recordPreviewFrameRendered(sourceId: String? = null) {
        _previewFrameSourceId.value = sourceId
        _previewFrameGeneration.update { it + 1L }
    }

    /**
     * Source id whose preview effect graph the first-frame stall watchdog
     * disabled after a timeout: the preview renders that source raw (no
     * effects) until the binding moves to another source or the user retries.
     * Null = no fallback active.
     */
    private val _previewRawFallbackSourceId = MutableStateFlow<String?>(null)
    internal val previewRawFallbackSourceId: StateFlow<String?> =
        _previewRawFallbackSourceId.asStateFlow()

    internal fun setPreviewRawFallbackSourceId(sourceId: String?) {
        _previewRawFallbackSourceId.value = sourceId
    }

    /** Current live playhead (ms) — the authoritative "now" for user actions (split / trim / keyframe). */
    internal fun livePlayheadMs(): Long = _playerPosition.value

    /** Wall-clock (uptimeMillis) of the last position mirror sync into [_state]. */
    internal var lastPositionStateSyncAtMs: Long = 0L

    internal val _export = MutableStateFlow(ExportState())
    val export: StateFlow<ExportState> = _export.asStateFlow()

    @Volatile internal var photoExportRun: Any? = null
    internal var photoExportJob: Job? = null
    @Volatile internal var matteExportRun: Any? = null
    internal var matteExportJob: Job? = null
    @Volatile internal var hdVideoExportRun: Any? = null
    internal var hdVideoExportJob: Job? = null

    /** Authoritative "HD Video" enhancement note for the current export; separate from _export, which the engine-state collector owns. */
    internal val _hdVideoNote = MutableStateFlow<String?>(null)
    val hdVideoNote: StateFlow<String?> = _hdVideoNote.asStateFlow()

    internal val _color = MutableStateFlow(ColorToolState())
    val color: StateFlow<ColorToolState> = _color.asStateFlow()

    internal val _audio = MutableStateFlow(AudioStudioState())
    val audio: StateFlow<AudioStudioState> = _audio.asStateFlow()

    internal val _luts = MutableStateFlow<List<LutPreset>>(emptyList())
    val luts: StateFlow<List<LutPreset>> = _luts.asStateFlow()

    internal val _transitions = MutableStateFlow<List<ToolItem>>(emptyList())
    val transitions: StateFlow<List<ToolItem>> = _transitions.asStateFlow()

    internal val _fx = MutableStateFlow<List<ToolItem>>(emptyList())
    val fx: StateFlow<List<ToolItem>> = _fx.asStateFlow()

    /**
     * Transmission templates (LUT + FX + transition combos) loaded
     * from `assets/transmission_templates.json`. Surfaced to the UI
     * via the [TransmissionTemplatesPanel] chip strip. Live-validated
     * at load time by [TimelineTemplateManager.loadTransmissionTemplates]
     * so a renamed LUT or FX surfaces as a warning, not a crash.
     */
    internal val _transmissionTemplates = MutableStateFlow<List<TransmissionTemplate>>(emptyList())
    val transmissionTemplates: StateFlow<List<TransmissionTemplate>> = _transmissionTemplates.asStateFlow()

    // Thumbnail bitmaps keyed by clip ID → list of (timeMs, bitmap)
    internal val _thumbnails = MutableStateFlow<Map<String, List<Pair<Long, android.graphics.Bitmap>>>>(emptyMap())
    val thumbnails: StateFlow<Map<String, List<Pair<Long, android.graphics.Bitmap>>>> = _thumbnails.asStateFlow()

    internal val undoStack = ArrayDeque<EditorUndoSnapshot>()
    internal val redoStack = ArrayDeque<EditorUndoSnapshot>()

    // Overlay editing: one undo entry per gesture / slider drag.
    // Armed by the first live update of an interaction, disarmed when
    // the interaction ends (see EditorPipOverlayController).
    internal var overlayEditUndoArmed: Boolean = false

    // Preview pinch / drag / rotate and text canvas gestures: one undo
    // entry per gesture, armed on the first live mutation and disarmed
    // when the gesture commits (see EditorPreviewKeyframeController).
    internal var previewTransformUndoArmed: Boolean = false

    internal val mediaPicker = context?.let { MediaPickerHelper(it) }
    internal val mediaAnalyzer = context?.let { MediaAnalyzer() }
    private val exportEngineInitialization = context?.let { suppliedContext ->
        runCatching { ExportEngine(suppliedContext.applicationContext) }
    }
    internal val exportEngine = exportEngineInitialization?.getOrNull()
    private val exportEngineInitializationError = exportEngineInitialization
        ?.exceptionOrNull()
        ?.let { "Export engine initialization failed: ${it.message ?: it.javaClass.simpleName}" }
    internal val audioEngine = context?.let { AudioEngine(it) }
    internal val colorGradingEngine = ColorGradingEngine()
    internal val media3VideoTrimmer = context?.let { com.apexstudio.app.data.trim.Media3VideoTrimmer(it) }
    internal val projectRepository: ProjectRepository? = context?.let { ProjectRepository(it) }
    internal val timelineTemplateManager = context?.let { TimelineTemplateManager(it) }
    internal var mainPlayerRef: androidx.media3.exoplayer.ExoPlayer? = null

    init {
        _export.update {
            it.copy(
                isExportEngineReady = exportEngine != null,
                error = exportEngineInitializationError ?: it.error
            )
        }
        savedStateHandle?.let { handle ->
            viewModelScope.launch {
                state.drop(1).collect { current ->
                    handle[SELECTED_CLIP_IDS_KEY] = ArrayList(current.selectedClipIds)
                    handle[MULTI_SELECT_MODE_KEY] = current.multiSelectMode
                }
            }
        }
        runCatching { Log.d("ApexTrace", "EditorViewModel.init start") }
        context?.let { CrashMarker.mark(it, "EditorViewModel.init start") }
        initialiseCatalogs()
        wireExportState()
        runCatching { Log.d("ApexTrace", "EditorViewModel.init end") }
        context?.let { CrashMarker.mark(it, "EditorViewModel.init completed") }
    }

    private fun initialiseCatalogs() {
        // These catalogs are synchronous. Populate them before launching the
        // asynchronous project restore so lastTransmissionTemplateId always
        // resolves, including for the editor-only Shorts looks.
        // Split into independent steps so a failure (e.g. VerifyError) in
        // one catalog load does not abort the others.
        runCatching { loadLuts() }
            .onFailure { runCatching { Log.e("EditorViewModel", "loadLuts failed", it) } }
        runCatching { loadTransmissionTemplates() }
            .onFailure { runCatching { Log.e("EditorViewModel", "loadTransmissionTemplates failed", it) } }
        if (context != null || projectId != null) {
            runCatching { loadProject() }
                .onFailure { runCatching { Log.e("EditorViewModel", "loadProject failed", it) } }
        }
        // NOTE: no loadAudioState() — the audio list is synced from the
        // loaded project inside loadProject() (the old function read
        // the FIRST project from the stub repo, i.e. the wrong project
        // whenever several exist, diverging the mixer list).
    }

    private fun wireExportState() {
        // Mirror the engine's real export progress into the VM state
        // the Export screen renders (progress %, output uri, error).
        exportEngine?.exportState?.let { engineState ->
            viewModelScope.launch {
                engineState.collect { st ->
                    _export.update {
                        it.copy(
                            isExporting = st.isExporting,
                            progress = st.progress,
                            stage = st.stage,
                            outputUri = st.outputUri,
                            error = st.error,
                            warning = st.warning,
                            actualExportSummary = st.actualExportSummary
                        )
                    }
                    // Auto-publish every finished export to Gallery (MediaStore) so it
                    // appears there without tapping Save after export completes.
                    val completedUri = st.outputUri
                    val appContext = context
                    if (appContext != null && completedUri != null &&
                        !st.isExporting && st.error == null
                    ) {
                        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            runCatching {
                                com.apexstudio.app.data.export.ExportGalleryPublisher
                                    .publishCompletedOutputOnce(appContext.applicationContext, completedUri)
                            }
                        }
                    }
                }
            }
        }
    }

    fun setContext(ctx: android.content.Context) {
        // Context already provided via constructor; this is for runtime access
    }


    override fun onCleared() {
        super.onCleared()
        localAnalysisToken?.cancel()
        localAnalysisJob?.cancel()
        faceTrackReviewToken?.cancel()
        faceTrackReviewJob?.cancel()
        motionTrackToken?.cancel()
        motionTrackJob?.cancel()
        cameraTrackingToken?.cancel()
        cameraTrackingJob?.cancel()
        videoUpscaleJob?.cancel()
        hdVideoExportJob?.cancel()
        photoAiEnhanceJob?.cancel()
        ttsGenerationJob?.cancel()
        stopTtsVoicePreview()
        ttsSynthesizer?.shutdown()
        endGestureEditing()
        audioEngine?.stopRecording()
        audioEngine?.release()
        exportEngine?.release()
        colorGradingEngine.release()
    }
}
