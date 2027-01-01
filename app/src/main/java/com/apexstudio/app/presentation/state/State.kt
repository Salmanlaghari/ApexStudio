package com.apexstudio.app.presentation.state

import com.apexstudio.app.data.export.ExportPreflight
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.export.ExportRequest
import com.apexstudio.app.domain.model.*

enum class ProjectSaveStatus {
    SAVED,
    SAVING,
    ERROR
}

/**
 * Timeline scale bounds (54 dp/s base): min ≈ 0.54 dp/s, max ≈ 540 dp/s.
 * Max zoom reaches frame-level editing: at ≥320 dp/s the ruler's frame
 * ticks render (RU-3); the previous 3.7 cap (~200 dp/s) left them dead code.
 */
const val TIMELINE_MIN_ZOOM: Float = 0.01f
const val TIMELINE_MAX_ZOOM: Float = 6.0f // Cap at 600% so zoom cannot run away to 1000%

data class EditorState(
    val project: Project? = null,
    val isPlaying: Boolean = false,
    val currentTimeMs: Long = 0L,
    val durationMs: Long = 0L,
    val zoomLevel: Float = 1f,
    val selectedTool: EditorTool = EditorTool.TRIM,
    val selectedClipId: String? = null,
    /** Selected adjustment layer on the dedicated lane; mutually exclusive with clip selection. */
    val selectedAdjustmentLayerId: String? = null,
    /**
     * Adjustment inspector sheet visibility, separate from selection:
     * tapping the lane selects the layer AND opens the inspector;
     * closing the inspector keeps the layer selected so its contextual
     * toolbar (Edit grade / LUT / Properties / Duplicate / Delete)
     * stays reachable, like every other item type.
     */
    val adjustmentInspectorOpen: Boolean = false,
    /**
     * Selected Dash Magnifier timeline segment: owning clip id + index into
     * that clip's workspaceEffects. Tapping the purple segment selects it
     * and opens its Adjust inspector; mutually exclusive with other item
     * selections via clearedItemSelection.
     */
    val selectedDashClipId: String? = null,
    val selectedDashEffectIndex: Int = -1,
    val dashInspectorOpen: Boolean = false,
    /**
     * Selected clip junction (transition item). Set when a transition
     * badge / the clip bar's Transition entry opens the picker, and
     * kept after the picker closes so the TRANSITION contextual bar
     * (Edit / Delete) remains. Mutually exclusive with every other
     * selection kind; cleared by clearSelection and by selecting any
     * other item.
     */
    val selectedTransitionFromClipId: String? = null,
    val selectedTransitionToClipId: String? = null,
    /**
     * Grade-editing target: null = project-wide grade; otherwise the id of the
     * adjustment layer whose LUT/adjustments/Color Studio grade the existing
     * panels edit. Mirrors follow the target (see EditorAdjustmentLayerController).
     */
    val gradeTargetLayerId: String? = null,
    val selectedClipIds: Set<String> = emptySet(),
    val multiSelectMode: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val bpm: Int = 128,
    val pickedMedia: List<com.apexstudio.app.data.picker.MediaMetadata> = emptyList(),
    val isMediaPickerOpen: Boolean = false,
    val playerPositionMs: Long = 0L,
    val playerDurationMs: Long = 0L,
    val isPlayerReady: Boolean = false,
    // Multi-layer video tracks (CapCut-style, up to 10):
    // layer 0 = main video (V1), layers 1..9 = overlay layers (V2..V10).
    // A clip's layer is its MediaClip.trackIndex (0..9).
    // hiddenVideoLayers: layers not rendered in preview/export/timeline
    // (eye toggle). lockedVideoLayers: layers whose clips can't be
    // selected, dragged, trimmed or deleted until unlocked.
    val hiddenVideoLayers: Set<Int> = emptySet(),
    val lockedVideoLayers: Set<Int> = emptySet(),
    // Layers explicitly added via "+ Add layer" that have no clips yet.
    // Rendered as empty rows so the user can drop clips onto them.
    val extraVideoLayers: Set<Int> = emptySet(),
    // Set to true while ExoPlayer is in STATE_BUFFERING. Drives the
    // "Loading…" spinner overlay in VideoPreviewSection so the user
    // sees feedback during the 1-3s startup / seek-while-paused gap
    // instead of a black screen. Cleared the moment STATE_READY fires.
    val isBuffering: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val audioWaveform: FloatArray = FloatArray(0),
    // Crop: normalized (0..1) rectangle inside the source video frame.
    // Defaults to the full frame. When cropMode is true, the overlay is
    // drawn and the user can drag the handles / pick an aspect preset.
    val cropMode: Boolean = false,
    val cropAspect: CropAspect = CropAspect.FREE,
    val cropRect: CropRect = CropRect.Full,
    // Filter panel state. activeFilterId == null means "no filter"
    // (i.e. original video). intensity is 0..1 and is exposed as a
    // slider in the panel so the user can dial the look from
    // subtle to full.
    val filterPanelOpen: Boolean = false,
    val activeFilterId: String? = null,
    val filterIntensity: Float = com.apexstudio.app.domain.model.DEFAULT_FILTER_STRENGTH,
    val filterCategory: String = DEFAULT_FILTER_CATEGORY_ID,
    // GPUImage Real-Time Video Filtering Interface state
    val gpuFilterPanelOpen: Boolean = false,
    /** The clip the GPU filter panel is bound to: captured when the panel
     * opens so every apply/remove/reset lands on exactly this clip, never
     * on a different clip the user happens to select while the panel is up. */
    val gpuFilterTargetClipId: String? = null,
    val activeGpuFilterConfig: com.apexstudio.app.data.filter.GpuFilterConfig = com.apexstudio.app.data.filter.GpuFilterConfig(),
    val gpuFilterPreviewBitmap: android.graphics.Bitmap? = null,
    val isGpuFilterProcessing: Boolean = false,
    val gpuFilterCompareMode: Boolean = false,
    val gpuFilterSplitPosition: Float = 0.5f,
    val gpuFilterSelectedTab: Int = 0, // 0: Preset Gallery, 1: Stylistic Effects, 2: Color Grading, 3: LUT Presets
    // Generated 1:1 filter preview thumbnails (filter ID → ImageBitmap).
    // Populated asynchronously when a clip is loaded; the FilterPanel
    // shows these instead of gradient color blocks.
    val filterThumbnails: Map<String?, androidx.compose.ui.graphics.ImageBitmap> = emptyMap(),
    val filterThumbnailsLoading: Boolean = false,
    // Global playback speed applied to the ExoPlayer preview. Mirrors
    // the speed of the currently selected clip; the speed panel also
    // lets the user set it independently for quick time-lapse previews.
    val playbackSpeed: Float = 1f,
    // Set to true while the Audio Mixer bottom sheet is open.
    val audioMixerOpen: Boolean = false,
    // Set to true while the Speed Ramping bottom sheet is open.
    val speedPanelOpen: Boolean = false,
    // Set to true while the Keyframe Animation bottom sheet is open.
    val keyframePanelOpen: Boolean = false,
    // Ephemeral editor UI context: opens the manual keyframe panel at a
    // selected video property. This is intentionally not part of Project.
    val keyframePropertyFilter: String? = null,
    val keyframeSelectedTimeMs: Long? = null,
    val keyframeCurveEditorOpen: Boolean = false,
    // Real-time FX (VHS, Glitch, Grain, …). activeFxId == null means
    // no FX; intensity is the 0..1 slider exposed in the FX panel.
    // fxSpeed (0.1–4x) drives the animation rate of time-based
    // (Snapchat-style) presets like Hue Cycle.
    val fxPanelOpen: Boolean = false,
    // Set to true while the Snap Camera Kit Lenses overlay is open inside
    // the editor (full-screen; editor state is preserved).
    val lensesPanelOpen: Boolean = false,
    val activeFxId: String? = null,
    val fxIntensity: Float = 1f,
    val fxSpeed: Float = 1f,
    // Transition hint applied by the Transmission panel ("One-tap LUT
    // + FX + transition presets"). Currently the project has no
    // per-clip transition model, so this is a project-level hint —
    // future per-clip transition features read it. Persisted on
    // the project alongside [lastTransmissionTemplateId] so the
    // choice survives an app restart.
    val lastTransitionType: String? = null,
    val lastTransitionDurationMs: Long = 500L,
    // Text overlay editing. textPanelOpen is true while the bottom
    // sheet is up; selectedTextOverlayId points at the caption being
    // edited / dragged on the preview.
    val textPanelOpen: Boolean = false,
    val textPanelStartsOnCaptions: Boolean = false,
    // Consolidated Text sheet (Text FX / Add text / Auto Captions /
    // Stickers / Draw) behind the toolbar Text entry.
    val textHubOpen: Boolean = false,
    // TextPanelTab name the text editor should open on (null = default).
    val textPanelInitialTab: String? = null,
    val selectedTextOverlayId: String? = null,
    // Set to true while the Trim & Set Points bottom sheet is open.
    val trimPanelOpen: Boolean = false,
    // Media3 Transformer trimming execution state
    val isTransformerTrimming: Boolean = false,
    val transformerTrimProgress: Float = 0f,
    val transformerTrimMessage: String? = null,
    val transformerTrimError: String? = null,
    // Set to true while the Transmission Templates bottom sheet is open.
    // Selecting a template from the chip strip drives the LUT + FX +
    // intensity state, which the preview GL pipeline re-reads on the
    // next recomposition.
    val transmissionPanelOpen: Boolean = false,
    // TikTok-style auto-template picker bottom sheet. Tapping a
    // template live-previews it (clips rebuilt by slot); Apply
    // commits with one Undo back to the pre-template project,
    // Cancel/close restores it exactly. See
    // EditorAutoTemplateController.
    val autoTemplatePanelOpen: Boolean = false,
    // Phase C: when non-null, the clip action menu ModalBottomSheet is
    // open with this clip as the target. Cleared by closeClipActionMenu
    // (scrim tap, back press, or any menu option). The companion
    // playheadMs field is captured at open time so the menu can show
    // "Split at 00:12" context if needed.
    val clipActionMenuClipId: String? = null,
    val clipActionMenuPlayheadMs: Long = 0L,
    // Phase D: per-overlay-clip transform for the PiP preview. x/y are
    // normalised 0..1 anchor inside the preview rect (0.5 = centred).
    // scale is clamped 0.1..3, opacity 0..1. Survives recompositions so
    // a pinch-zoom on the overlay doesn't get clobbered by unrelated
    // state updates. overlayClipId tracks which clip this transform
    // belongs to so we can clear it when the clip is deleted.
    val overlayTransform: OverlayTransform = OverlayTransform(),
    val overlayClipId: String? = null,
    // PiP overlay canvas selection: id of the overlay clip currently
    // selected on the preview canvas (tap to select). The transform
    // itself lives on the MediaClip (pipX/pipY/pipScale/pipRotationDeg/
    // pipOpacity) so preview and export always agree. Null = none.
    val selectedOverlayClipId: String? = null,
    // Phase D: pending + Add intent. When non-null, the next media
    // picker callback will route the result to the chosen lane.
    // Cleared after the picker returns.
    val pendingAddAsOverlay: Boolean = false,
    // Multi-layer: when non-null, the next media picker result is routed
    // to this video layer (1..9) as an OVERLAY clip. Cleared after the
    // picker returns. Null = default routing (main V1 or overlay flag).
    val pendingAddToLayer: Int? = null,
    // Phase E: same routing flag pattern as pendingAddAsOverlay but
    // for audio picks from the A1 lane "+ Add → Audio" entry. Cleared
    // after onMediaPicked consumes it.
    val pendingAddAsAudio: Boolean = false,
    val playerError: String? = null,
    /** Device-only preview limitation that does not invalidate saved/exportable project effects. */
    val previewOnlyError: String? = null,
    val selectedResolution: String = "1080P",
    val isFullscreenPreview: Boolean = false,
    val adjustments: VideoAdjustments = VideoAdjustments(),
    val adjustmentsPanelOpen: Boolean = false,
    /** Koloro + Wink unified Quality Enhance bottom sheet. */
    val qualityEnhancePanelOpen: Boolean = false,
    /** Preview-only A/B state; never persisted to the project. */
    val adjustmentsCompareMode: Boolean = false,
    /** Colour panel (round-2): 0 Presets, 1 Filters, 2 Adjust, 3 Video quality. The panel itself reuses [adjustmentsPanelOpen]. */
    val colourPanelTab: Int = 2,
    /**
     * Per-clip Colour isolation: the main-track VIDEO clip the Colour panel
     * is bound to. Captured once in [EditorViewModel.openColourPanel] and
     * cleared in [EditorViewModel.closeAdjustmentsPanel]. Selection changes
     * while the panel is open do NOT retarget it — the panel keeps grading
     * the captured clip only, so colour never bleeds to other timeline clips.
     * Null = project-wide / adjustment-layer grade path (existing behavior).
     */
    val colourTargetClipId: String? = null,
    /** True when HSL Area was opened from its own toolbar button: Colour panel lands on the area controls. */
    val colourHslAreaRequested: Boolean = false,
    /** Honest status line for Auto adjust / Auto enhance / Colour match. */
    val colourAutoStatus: String? = null,
    val colourAutoBusy: Boolean = false,
    // Photo-editing tools (PR F): true while the Edit Photo bottom
    // sheet is open for the selected IMAGE clip; photoEditTab selects
    // which tool tab is visible (the Crop tab also arms the drag
    // handles drawn over the preview).
    val photoEditPanelOpen: Boolean = false,
    val photoEditTab: PhotoEditTab = PhotoEditTab.CROP,
    // Photo Properties side panel (Opacity / Scale / Speed / Volume sliders
    // + PiP frame preview) for the selected IMAGE photo clip.
    val photoPropertiesPanelOpen: Boolean = false,
    val stickerPanelOpen: Boolean = false,
    // Sticker whose on-canvas crop editor is open (contextual sticker
    // toolbar -> Crop). Null = crop editor closed.
    val stickerCropTargetId: String? = null,
    val novaLayersOpen: Boolean = false,
    val stockLibraryOpen: Boolean = false,
    // Lyric-aware B-Roll suggestions (caption lines → free stock overlays).
    val lyricBrollPanelOpen: Boolean = false,
    val lyricBrollLines: List<com.apexstudio.app.presentation.state.LyricBrollLineUi> = emptyList(),
    val scriptToVideoOpen: Boolean = false,
    val sadSongOpen: Boolean = false,
    val upscaleSheetOpen: Boolean = false,
    val watermarkPanelOpen: Boolean = false,
    val aeScriptsOpen: Boolean = false,
    val novaToolsOpen: Boolean = false,
    val layoutPickerOpen: Boolean = false,
    val advancedSettingsOpen: Boolean = false,
    val editorLayout: String = "APEX_PRO",
    val voiceRecorderOpen: Boolean = false,
    // TTS voiceover panel (Wave 2): stock device voices only. The text
    // being typed lives in the panel composable, not here.
    val ttsPanelOpen: Boolean = false,
    val ttsGenerating: Boolean = false,
    val ttsErrorMessage: String? = null,
    val ttsInitFailed: Boolean = false,
    val ttsVoices: List<com.apexstudio.app.data.tts.TtsVoice> = emptyList(),
    val ttsSelectedVoiceId: String? = null,
    val ttsAvailability: Map<String, com.apexstudio.app.data.tts.TtsAvailability> = emptyMap(),
    val cameraCaptureOpen: Boolean = false,
    val coverPanelOpen: Boolean = false,
    val coverFrameMs: Long? = null,
    val coverCustomUri: String? = null,
    val helpDialogOpen: Boolean = false,
    val mediaLibraryOpen: Boolean = false,
    val snapToBeat: Boolean = false,
    // Beat-snap sensitivity: maximum distance (ms) from a beat at which a
    // playhead/clip edge will snap. Larger = lazier snapping. Default 180 ms.
    val beatSnapThresholdMs: Long = 180L,
    // Project-time positions for snapping, derived from the imported audio
    // sources below after applying each track's trim and timeline placement.
    val beatMarkersMs: List<Long> = emptyList(),
    val beatSyncPanelOpen: Boolean = false,
    val objectTrackingPanelOpen: Boolean = false,
    // Transient source-relative PCM onset cache keyed by audio URI; multiple
    // clips can reuse one analysis. Derived markers are not project data and
    // are recalculated when the user requests Beats after loading a project.
    val beatMarkersByTrackUri: Map<String, List<Long>> = emptyMap(),
    val magneticSnapping: Boolean = true,
    val opticalFlowMotionBlur: Boolean = false,
    val opticalFlowBlurIntensity: Float = 0.5f,
    val speedRampCurvePreset: String = "CUSTOM",
    val timelineZoom: Float = 1.0f,
    val selectedStickerId: String? = null,
    val coverText: String = "",
    val coverTextStyle: String = "BOLD_TITLE",
    val chromaKeySettings: com.apexstudio.app.domain.model.ChromaKeySettings = com.apexstudio.app.domain.model.ChromaKeySettings(),
    val chromaKeyPanelOpen: Boolean = false,
    // Mask tool bottom sheet (shape mask on the selected video clip).
    val maskPanelOpen: Boolean = false,
    // Mask tool bottom sheet for the selected TEXT overlay (same
    // MaskPanel as the clip mask, bound to the text's mask). Separate
    // flag from maskPanelOpen so both panels can't fight over one.
    val textMaskPanelOpen: Boolean = false,
    // Pin & Sway bottom sheet (pins on the selected main video clip).
    // Selected pin + "move over time" are ephemeral editing state; the
    // pins themselves live on the clip (MediaClip.pinSway).
    val pinSwayPanelOpen: Boolean = false,
    val sliceRevealPanelOpen: Boolean = false,
    val pinSwaySelectedPinId: String? = null,
    val pinSwayMoveOverTime: Boolean = false,
    // One-click Camera Tracking / Face Effect sheet state (ephemeral UI state;
    // persisted track data and effect choice live on MediaClip.cameraTracking).
    val cameraTrackingPanelOpen: Boolean = false,
    val cameraTrackingAnalyzing: Boolean = false,
    val cameraTrackingProgress: Float = 0f,
    val cameraTrackingMessage: String = "",
    val cameraTrackingCandidates: List<com.apexstudio.app.domain.model.CameraSubjectCandidate> = emptyList(),
    val cameraTrackingSelectedCandidateId: Int? = null,
    val cameraTrackingManualAdjustMode: Boolean = false,
    // Overlay (PiP) properties panel: opacity / blend / mask shape /
    // border / shadow / flip / volume / track / keyframes for the
    // selected overlay clip. Opened from the clip bar's "Properties"
    // action while an overlay is selected.
    val overlayPropsOpen: Boolean = false,
    // Free transform panel: X/Y position, zoom %, rotation degrees,
    // centre snap, reset for the selected clip's unified free transform.
    val freeTransformOpen: Boolean = false,
    // Opacity bottom sheet: 0-100% scrub for the selected clip (V1 or V2+ PiP),
    // live preview + keyframe pins at the playhead. Separate from overlayPropsOpen
    // so the PiP Properties panel's own opacity slider is never confused with it.
    val opacityPanelOpen: Boolean = false,
    val ttsPreviewingVoiceId: String? = null,
    val ttsPreviewError: String? = null,
    val royaltyMusicDialogOpen: Boolean = false,
    val arFilterPanelOpen: Boolean = false,
    val activeArFilterId: String? = null,
    val arFilterIntensity: Float = 0.85f,
    val arFilterCustomText: String = "Happy Ganesh Chaturthi",
    // Clip-to-Clip Transitions Bottom Sheet
    val transitionPickerOpen: Boolean = false,
    val transitionPickerFromClipId: String? = null,
    val transitionPickerToClipId: String? = null,
    // Magic Studio (Real HDR, Pixel-to-Pixel Clean, Premium Grades, 120fps target)
    val magicPanelOpen: Boolean = false,
    val magicConfig: com.apexstudio.app.data.magic.MagicEnhanceConfig = com.apexstudio.app.data.magic.MagicEnhanceConfig(),
    val magicCompareMode: Boolean = false,
    val magicCompareSplit: Float = 0.5f,
    // Professional Color Grading LUTs Panel (GPUImage-powered)
    val colorGradingLutPanelOpen: Boolean = false,
    val lutTargetTrack: LutTargetTrack = LutTargetTrack.ALL_TRACKS,
    val lutCompareMode: Boolean = false,
    val lutCompareSplitPosition: Float = 0.5f,
    val lutFavoriteIds: Set<String> = emptySet(),
    val customImportedLuts: List<com.apexstudio.app.data.filter.FilterPreset> = emptyList(),
    val lutGalleryViewMode: LutGalleryViewMode = LutGalleryViewMode.STRIP,
    // ---- Phase 3: Pack panels ----
    val editPackPanelOpen: Boolean = false,
    // Mega Pack panel (Beyond-Nova Phase 1): unified preset browser.
    val megaPackPanelOpen: Boolean = false,
    /** Community download landing: preset to front-and-centre in Mega Pack. */
    val megaFocusPresetId: String? = null,
    /**
     * Mega Pack live-animation preview (round 2): the preset being
     * previewed on the real video, looping, WITHOUT mutating the
     * project. Ephemeral editor state only — never persisted (the
     * 30s autosave writes [project], which preview never touches),
     * never an undo entry. Null = no preview; the preview render
     * hooks read this and fall back to the saved project values.
     */
    val megaPreview: MegaPreviewState? = null,
    /**
     * Text Animations-tab live preview: the candidate intro/outro
     * looping on the actual text over the video WITHOUT mutating
     * the project (same ephemeral contract as [megaPreview] —
     * never persisted, never an undo entry). Null = no preview;
     * the canvas render hook substitutes the candidate only while
     * this is set, and Apply writes it through the normal text
     * overlay update path exactly once.
     */
    val textAnimPreview: TextAnimPreviewState? = null,
    val adjustPackPanelOpen: Boolean = false,
    val colorScopesPanelOpen: Boolean = false,
    val bgRemoverPanelOpen: Boolean = false,
    // Background replace panel (PR-G): per-clip MediaPipe person
    // segmentation (blur / colour / image background).
    val backgroundPanelOpen: Boolean = false,
    // Background removal panel (Workstream E, PR-A): per-clip
    // preview matte. backgroundRemovalPreviewError carries the
    // matte failure line ("unavailable on this device") to the panel.
    val backgroundRemovalPanelOpen: Boolean = false,
    val backgroundRemovalPreviewError: String? = null,
    // ---- Phase 3: Auto Clip / Music / History / Drafts ----
    val autoClipPanelOpen: Boolean = false,
    // AI Auto Edit (Reels/Shorts): one-tap silence cuts, beat zoom, captions, safe zones.
    val autoEditPanelOpen: Boolean = false,
    val autoEdit: com.apexstudio.app.presentation.state.AutoEditUiState =
        com.apexstudio.app.presentation.state.AutoEditUiState(),
    val musicLibraryPanelOpen: Boolean = false,
    val sfxLibraryPanelOpen: Boolean = false,
    val historyDraftsPanelOpen: Boolean = false,
    val historyDraftsTab: HistoryDraftsTab = HistoryDraftsTab.HISTORY,
    // Auto-save bookkeeping: last time the project was auto-persisted.
    val lastAutoSaveMs: Long = 0L,
    val projectSaveStatus: ProjectSaveStatus = ProjectSaveStatus.SAVED,
    val projectSaveError: String? = null,
    // CapCut-style contextual toolbar selection. selectedAudioTrackId
    // tracks the tapped A1 audio lane; it is mutually exclusive with
    // selectedClipId (one selection at a time, like CapCut).
    val selectedAudioTrackId: String? = null,
    // Replace flow: when non-null, the next media-picker result swaps
    // the media of this clip / audio track instead of adding new media.
    val pendingReplaceClipId: String? = null,
    val pendingReplaceAudioTrackId: String? = null,
    // Beats: on-device PCM onset detection is requested from the selected
    // audio track. beatSourceTrackId tracks the last toolbar target.
    val beatsAnalyzing: Boolean = false,
    val beatSourceTrackId: String? = null,
    // Volume / Fade bottom sheets for the contextual toolbar.
    val clipVolumeSheetOpen: Boolean = false,
    val audioFadeSheetOpen: Boolean = false,
    // Isolate Voice panel (per-clip voice isolation). The target clip id
    // is captured on open so Apply always lands on the clip the user
    // selected, even if selection changes while the panel is up.
    val voiceIsolatePanelOpen: Boolean = false,
    val voiceIsolateTargetClipId: String? = null,
    val voiceIsolateDraftStrength: Float = 0.6f,
    /** Before/after preview: true plays the original (unprocessed) audio. */
    val voiceIsolateCompareOriginal: Boolean = false,
    val signaturePanelOpen: Boolean = false,
    // Timeline insert/delete/trim behavior for V1. Default on to preserve the
    // existing linked-layer behavior; turning it off keeps overlays and audio
    // at their current timeline positions when V1 length changes.
    val rippleEditing: Boolean = true,
    // Timeline markers: the markers themselves live on Project (persisted,
    // undoable). These fields are ephemeral UI state only.
    val selectedMarkerId: String? = null,
    // Marker add/edit dialog: non-null while the dialog is open. When
    // markerDialogIsNew is true the marker was just created by the add flow
    // and cancelling the dialog removes it again (net-zero, no history).
    val markerDialogMarkerId: String? = null,
    val markerDialogIsNew: Boolean = false,
    val markerListVisible: Boolean = false,
    // Whether playhead/clip snapping includes marker times. Ephemeral UI
    // preference (not persisted in Project), default on.
    val snapToMarkersEnabled: Boolean = true,
    // True freeze frame: extraction runs off the main thread; the Edit Pack
    // panel disables its freeze entry and shows the message while busy, and
    // surfaces validation/extraction failures instead of swallowing them.
    val freezeFrameInProgress: Boolean = false,
    val freezeFrameMessage: String? = null,
    // Compound clips (flatten-on-nest): rendering runs as a background
    // export job; the timeline shows progress + cancel while busy and
    // surfaces validation/render failures instead of swallowing them.
    // The project is only mutated after the render succeeds.
    val nestInProgress: Boolean = false,
    val nestProgress: Float = 0f,
    val nestMessage: String? = null,
    /**
     * Timeline overhaul T1 (playhead-centric model): when on, the timeline
     * uses the single time↔scroll mapping in TimelineViewportMath — half-
     * viewport leading/trailing padding so t=0 and t=end can sit under the
     * fixed centre playhead, and pinch zoom anchored on the playhead time.
     * Kept as a flag for rollback; T1b completes the model (scrub
     * unification + playback driver) behind the same flag.
     */
    val timelinePlayheadCentric: Boolean = true
) {
    companion object {
        /** Manifest category id selected when a new editor state is created. */
        const val DEFAULT_FILTER_CATEGORY_ID = "creator_essentials"

        // Equality on data classes with FloatArray doesn't compare the
        // array contents; EditorViewModel never updates audioWaveform
        // after init, so this is safe to leave to the default.
    }
}

/**
 * Phase D: per-overlay-clip transform for the PiP preview.
 * - x, y: normalised 0..1 anchor inside the preview rect (0.5 = centred)
 * - scale: clamped 0.1..3, multiplied into PlayerView.graphicsLayer
 * - opacity: 0..1 alpha applied via graphicsLayer
 *
 * Identity is the default (centred, full-size, opaque) so a freshly
 * added overlay renders at a sensible spot until the user touches it.
 */
data class OverlayTransform(
    val x: Float = 0.7f,
    val y: Float = 0.7f,
    val scale: Float = 0.4f,
    val opacity: Float = 1.0f
) {
    companion object {
        val Identity = OverlayTransform()
        val ScaleMin = 0.1f
        val ScaleMax = 3.0f
    }
}

data class CropRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val aspect: Float get() = width / height

    fun isFullFrame(): Boolean =
        left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    companion object {
        val Full = CropRect(0f, 0f, 1f, 1f)
    }
}

enum class CropAspect(val label: String, val ratio: Float?) {
    FREE("Free", null),
    RATIO_16_9("16:9", 16f / 9f),
    RATIO_9_16("9:16", 9f / 16f),
    RATIO_1_1("1:1", 1f),
    RATIO_4_3("4:3", 4f / 3f),
    RATIO_3_4("3:4", 3f / 4f),
    RATIO_21_9("21:9", 21f / 9f)
}

enum class EditorTool(val label: String) {
    SPLIT("Split"), TRIM("Trim"), KEYFRAME("Keyframe"),
    TRANSITION("Transition"), EFFECTS("Effects"), AUDIO("Audio"),
    TEXT("Text"), COLOR("Color")
}

/** Tabs of the Edit Photo bottom sheet (PR F). */
enum class PhotoEditTab(val label: String) {
    CROP("Crop"),
    ADJUST("Adjust"),
    FILTERS("Filters"),
    ROTATE("Rotate"),
    MOTION("Motion"),
    CANVAS("Canvas"),
    AI_ENHANCE("AI Enhance")
}

data class ExportState(
    val isExporting: Boolean = false,
    val progress: Float = 0f,
    val stage: ExportProgressStage? = null,
    val settings: ExportSettings = ExportSettings(),
    val outputUri: String? = null,
    val error: String? = null,
    val isExportEngineReady: Boolean = false,
    val warning: String? = null,
    val actualExportSummary: com.apexstudio.app.data.export.ActualExportSummary? = null,
    /** Warning (low RAM/storage/battery/heat) awaiting the user's Continue/Cancel. */
    val pendingExportPreflight: ExportPreflight? = null,
    /** Export parameters that must run after [pendingExportPreflight] is confirmed. */
    val pendingExportRequest: ExportRequest? = null,
)

data class ColorToolState(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val shadows: Float = 0.17f,
    val midtones: Float = -0.05f,
    val highlights: Float = 0.23f,
    val activeChannel: Channel = Channel.R,
    val curvePoints: List<Pair<Float, Float>> = defaultCurve(),
    val selectedLut: String = "none"
) {
    enum class Channel { R, G, B, Luma }
    companion object {
        fun defaultCurve(): List<Pair<Float, Float>> = listOf(
            0f to 0f, 0.25f to 0.18f, 0.5f to 0.55f, 0.75f to 0.82f, 1f to 1f
        )
    }
}

data class AudioStudioState(
    val bpm: Int = 128,
    val beatSyncActive: Boolean = true,
    val tracks: List<AudioTrack> = emptyList(),
    val originalVideoAudioNotice: String? = null,
    val lowEQ: Short = 0,
    val midEQ: Short = 0,
    val highEQ: Short = 0,
    val volume: Float = 0.75f,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    val noiseReduction: Float = 0f,
    val echoCancellation: Boolean = false,
    val noiseSuppression: Boolean = false,
    val waveformSamples: FloatArray = FloatArray(0),
    val isRecording: Boolean = false,
    // Phase E: per-clip voice-changer + audio effects. semitones is
    // -12..+12; pitch is computed as 2^(semitones/12) and applied via
    // ExoPlayer.PlaybackParameters.pitch. reverbPreset follows
    // android.media.audiofx.PresetReverb.PRESET_* constants (0..6).
    // bassBoostStrength is 0..1000 (mapped from PresetReverb-style
    // bands in AudioEngine).
    val pitchSemitones: Float = 0f,
    val reverbEnabled: Boolean = false,
    val reverbPreset: Short = 0,
    val echoEnabled: Boolean = false,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Short = 0
)

/** Target layer / track to receive color grading LUT application */
enum class LutTargetTrack(val id: String, val label: String, val shortBadge: String) {
    ALL_TRACKS("all", "All Video Tracks", "ALL"),
    TRACK_V1("v1", "Main Video (V1)", "V1"),
    TRACK_V2("v2", "Overlay (V2)", "V2"),
    SELECTED_CLIP("clip", "Active Clip", "CLIP")
}

/** Display mode for the LUTs preview gallery */
enum class LutGalleryViewMode {
    GRID,     // Responsive multi-column thumbnail preview gallery
    STRIP     // Compact horizontal carousel strip
}

/** Phase 3: History / Drafts panel tabs */
enum class HistoryDraftsTab {
    HISTORY,  // Recent edit sessions, tap to reopen
    DRAFTS    // Manually saved + auto-saved drafts
}

/**
 * One in-flight Mega Pack preview. [windowStartMs]..[windowEndMs]
 * is the project-time loop window the preview plays (the shake's
 * span, the transition boundary, or a short clip window for
 * grade/FX/text/frame). [returnPlayheadMs]/[wasPlaying] restore
 * the transport exactly on cancel/close.
 */
data class MegaPreviewState(
    val preset: com.apexstudio.app.data.megapack.MegaPreset,
    val clipId: String,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val returnPlayheadMs: Long,
    val wasPlaying: Boolean,
    /** Before/after wipe: null = full graded frame; else split
     *  position 0.1..0.9, left = original, right = graded. */
    val wipePosition: Float? = null
)

/**
 * One in-flight text-animation preview: [candidate] is what the
 * canvas loops on overlay [overlayId] of clip [clipId]; the saved
 * overlay keeps its own animation until Apply.
 */
data class TextAnimPreviewState(
    val clipId: String,
    val overlayId: String,
    val candidate: com.apexstudio.app.data.text.TextAnimationAssist.Candidate
)
