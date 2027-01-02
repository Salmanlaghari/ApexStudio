package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalContext
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.Player
import androidx.media3.ui.PlayerView
import androidx.media3.transformer.CompositionPlayer
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoCropSettings
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.data.effect.VideoCropGlEffect
import com.apexstudio.app.data.effect.FaceCropGlEffect
import com.apexstudio.app.data.effect.FaceCropRenderConfig
import com.apexstudio.app.data.filter.toVideoAdjustments
import com.apexstudio.app.domain.model.StickerOverlay
import com.apexstudio.app.domain.model.VideoDrawingLayer
import com.apexstudio.app.domain.model.VideoDrawingTool
import com.apexstudio.app.domain.model.VideoDrawingStroke
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.util.TimeFormat
import com.apexstudio.app.data.ar.toDetectedFaceData

// === 2. VIDEO PREVIEW AREA ===
internal const val DEFAULT_PREVIEW_COVER_MODE = false
internal const val LOCKED_EDITOR_PREVIEW_ASPECT = 16f / 9f

/**
 * Transition preview surface factory.
 *
 * 17 Dec 2026: the transition preview used to be a Media3 CompositionPlayer,
 * which REJECTS TextureView (UnsupportedOperationException "class
 * android.view.TextureView. Use CompositionPlayer.setVideoSurface() for
 * Surface output"), so this inflated the SurfaceView-backed layout.
 *
 * 2 Jan 2027 (Prince: "transition black screen par aa gaya hai, transition
 * effects gayab hain"): the transition preview player is no longer a
 * CompositionPlayer at all — [EditorScreen] builds a plain ExoPlayer that
 * plays source heads + baked bridge MP4s. A SurfaceView is composited BEHIND
 * the app window and only shows through a transparent "hole" punched into the
 * window surface; inside a Compose hierarchy (whose preview Box paints an
 * opaque black background) that hole is not reliably punched, so the moment
 * the source TextureView was hidden to "reveal" the transition surface the
 * user saw pure BLACK — the transition was playing, invisible.
 *
 * An ExoPlayer renders perfectly into a TextureView (the main source preview
 * has done exactly that, with setVideoEffects, since day one), and a
 * TextureView honours Compose alpha, so the transition frame is now composited
 * IN the window, above the source, and faded in by alpha. The SurfaceView
 * layout is kept ONLY for a real CompositionPlayer, which still cannot take a
 * TextureView.
 */
internal fun createTransitionPlayerView(
    context: android.content.Context,
    player: Player?,
    bindPlayer: Boolean = true
): PlayerView {
    val layout = if (player is CompositionPlayer) {
        com.apexstudio.app.R.layout.view_player_surface
    } else {
        com.apexstudio.app.R.layout.view_player
    }
    return (android.view.LayoutInflater.from(context)
        .inflate(layout, null) as PlayerView).apply {
        useController = false
        resizeMode = androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
        if (bindPlayer) this.player = player
    }
}

/**
 * The main preview PlayerView is TextureView-backed (matte capture
 * reads its TextureView), so a CompositionPlayer must never be bound
 * to it — that is the 17 Dec 2026 crash. If a caller ever passes the
 * transition CompositionPlayer as the preview player again, fall back
 * to the source ExoPlayer instead of crashing.
 */
internal fun sourcePreviewPlayerForTextureView(
    previewPlayer: Player?,
    exoPlayer: Player?
): Player? = previewPlayer?.takeUnless { it is CompositionPlayer } ?: exoPlayer

@Composable
internal fun VideoPreviewArea(
    exoPlayer: ExoPlayer? = null,
    previewPlayer: Player? = exoPlayer,
    // Transition CompositionPlayer surface, attached (invisible) before
    // its first frame so Media3 can actually render one; see
    // shouldAttachTransitionSurface. Null when no transition preview.
    transitionPlayer: Player? = null,
    transitionPlayerVisible: Boolean = false,
    // Live junction blend (Prince order, 2 Jan 2027): when the playhead is
    // inside a saved transition window but the transition player surface is
    // not visible (ineligible / failed / bridge still rendering), the real
    // export-math blend of the two clips' boundary frames is drawn on top so
    // the transition is genuinely visible in preview — never a black
    // junction, never a fake animation.
    junctionBlend: com.apexstudio.app.data.export.ProjectTransitionTimeline.Transition? = null,
    junctionPositionMs: Long = 0L,
    // PiP overlay clips (V2 track). Rendered by the interactive
    // PipOverlayCanvas: tap to select, drag to move, pinch to
    // scale/rotate, with delete + resize handles on the selection.
    // [overlayPlayer] plays the bound video overlay live (muted);
    // image overlays render via Coil.
    overlayClips: List<MediaClip> = emptyList(),
    selectedOverlayClipId: String? = null,
    overlayPlayer: ExoPlayer? = null,
    overlayPlayerClipId: String? = null,
    // Per-clip probe result: is this overlay's media a video?
    // (OverlayMediaProbe — the clip type is always OVERLAY, so the
    // media itself answers. Missing entry = probe still running.)
    overlayIsVideo: Map<String, Boolean> = emptyMap(),
    onSelectOverlayClip: ((String?) -> Unit)? = null,
    onMoveOverlayClip: ((id: String, dx: Float, dy: Float, persist: Boolean) -> Unit)? = null,
    onScaleOverlayClip: ((id: String, scale: Float, persist: Boolean) -> Unit)? = null,
    onRotateOverlayClip: ((id: String, deltaDeg: Float, persist: Boolean) -> Unit)? = null,
    onOverlayGestureEnd: ((String) -> Unit)? = null,
    onRemoveOverlayClip: ((String) -> Unit)? = null,
    onDuplicateOverlayClip: ((String) -> Unit)? = null,
    // Keyframe upsert for canvas gestures while the selected overlay
    // has keyframes (gesture edits the keyframe, not pip base values).
    onUpsertOverlayKeyframe: ((id: String, timeMs: Long, x: Float, y: Float, scale: Float, rotationDeg: Float, opacity: Float, persist: Boolean) -> Unit)? = null,
    // Free transform (pinch zoom / two-finger rotate / drag) for overlays.
    onFreeTransformOverlayClip: ((id: String, free: com.apexstudio.app.domain.model.transform.FreeClipTransform, persist: Boolean) -> Unit)? = null,
    isCoverMode: Boolean = DEFAULT_PREVIEW_COVER_MODE,
    adjustments: com.apexstudio.app.domain.model.VideoAdjustments = com.apexstudio.app.domain.model.VideoAdjustments(),
    activeFilterId: String? = null,
    filterIntensity: Float = 1.0f,
    gpuFilterConfig: com.apexstudio.app.data.filter.GpuFilterConfig = com.apexstudio.app.data.filter.GpuFilterConfig(),
    gpuFilterCompareMode: Boolean = false,
    gpuFilterSplitPosition: Float = 0.5f,
    lutCompareMode: Boolean = false,
    lutCompareSplitPosition: Float = 0.5f,
    magicConfig: com.apexstudio.app.data.magic.MagicEnhanceConfig = com.apexstudio.app.data.magic.MagicEnhanceConfig(),
    magicCompareMode: Boolean = false,
    magicCompareSplit: Float = 0.5f,
    onMagicCompareSplitChange: (Float) -> Unit = {},
    activeArFilterId: String? = null,
    arFilterIntensity: Float = 0.85f,
    // Main clip identity for the AR face-geometry cache (Sunglasses
    // anchor); null = overlay falls back to its centred default.
    arFaceClipId: String? = null,
    arFaceClipUri: String? = null,
    arFilterCustomText: String = "",
    playerError: String? = null,
    transitionPreviewNotice: String? = null,
    stickers: List<StickerOverlay> = emptyList(),
    activeFxId: String? = null,
    downloadedFxEffect: com.apexstudio.app.data.fx.DownloadedFxEffect? = null,
    fxIntensity: Float = 0f,
    fxSpeed: Float = 1f,
    isPlaying: Boolean = false,
    animatedTransform: com.apexstudio.app.domain.model.AnimatedTransform = com.apexstudio.app.domain.model.AnimatedTransform.Identity,
    textOverlays: List<com.apexstudio.app.domain.model.TextOverlay> = emptyList(),
    selectedTextOverlayId: String? = null,
    currentTimeMs: Long = 0L,
    // Main-clip effects use a clip-local clock; PiP placement is project-global.
    // Keep both domains explicit so later V1 clips do not hide/mis-time overlays.
    projectTimeMs: Long = currentTimeMs,
    durationMs: Long = 0L,
    onSelectTextOverlay: ((String) -> Unit)? = null,
    onMoveTextOverlay: ((id: String, dx: Float, dy: Float) -> Unit)? = null,
    onDeleteTextOverlay: ((String) -> Unit)? = null,
    onDuplicateTextOverlay: ((String) -> Unit)? = null,
    onEditTextOverlay: ((String) -> Unit)? = null,
    onSizeScaleChange: ((String, Float) -> Unit)? = null,
    onRetryLoad: (() -> Unit)? = null,
    onTapVideo: () -> Unit = {},
    // CapCut-style lookahead surface. The button is intentionally separate
    // from the video tap gesture so tapping the preview keeps play/pause.
    lookaheadVideoUri: String? = null,
    onSeekToLookahead: (Long) -> Unit = {},
    onPlayPreviewSnippet: () -> Unit = {},
    // Small filename chip (bottom-left inside the preview): the
    // selected clip/track name, moved here from the clip bar, where
    // it crowded the clip bar's actions. Null = nothing selected.
    // Hidden while playing (same rule as the clip bar).
    selectionFileLabel: String? = null,
    // Shape mask (Mask tool) on the main video clip. Rendered as a
    // scrim-with-hole overlay so the user sees the kept region;
    // [maskEditMode] enables drag-to-move/resize directly on the preview.
    mask: com.apexstudio.app.domain.model.VideoMask? = null,
    maskEditMode: Boolean = false,
    onMaskCenterLive: (x: Float, y: Float) -> Unit = { _, _ -> },
    onMaskCenterFinished: (x: Float, y: Float) -> Unit = { _, _ -> },
    onMaskSizeLive: (sx: Float, sy: Float) -> Unit = { _, _ -> },
    onMaskSizeFinished: (sx: Float, sy: Float) -> Unit = { _, _ -> },
    // Pin & Sway editing on the main video clip: pin markers + tap/drag
    // directly on the picture while the sheet is open. The warp itself
    // is a GL effect on the player (same one export uses); this canvas
    // only draws markers and takes gestures. Null = not editing pins.
    pinSwaySettings: com.apexstudio.app.domain.model.PinSwaySettings? = null,
    sliceRevealSettings: com.apexstudio.app.domain.model.SliceRevealSettings? = null,
    sliceLocalMs: Long = 0L,
    pinSwaySelectedPinId: String? = null,
    onPinSwayAddPin: (x: Float, y: Float) -> Unit = { _, _ -> },
    onPinSwaySelectPin: (String?) -> Unit = {},
    onPinSwayDragStart: () -> Unit = {},
    onPinSwayDragPin: (pinId: String, x: Float, y: Float, persist: Boolean) -> Unit =
        { _, _, _, _ -> },
    cameraTrackingSettings: com.apexstudio.app.domain.model.CameraTrackingSettings? = null,
    cameraTrackingCandidates: List<com.apexstudio.app.domain.model.CameraSubjectCandidate> = emptyList(),
    cameraTrackingSelectedCandidateId: Int? = null,
    cameraTrackingManualAdjustMode: Boolean = false,
    onCameraTrackingSelectCandidate: (com.apexstudio.app.domain.model.CameraSubjectCandidate) -> Unit = {},
    onCameraTrackingManualKeyframeTap: (Float, Float) -> Unit = { _, _ -> },
    // CapCut-style pinch-to-zoom on the V1 video/photo layer: a
    // two-finger pinch multiplies the selected clip's keyframed scale
    // at the playhead (auto-keyframe; no-op with no keyframes yet).
    // Attached to the INNER video box (below), so gestures starting
    // on an overlay/sticker are consumed by their own canvases first
    // and never reach this handler.
    onPinchZoom: ((Float) -> Unit)? = null,
    // Preview auto-keyframe gestures on the selected keyframed clip: pinch
    // zooms, drag moves position, two-finger rotate rotates. Live moves
    // stream with persist=false; the final persist=true call commits.
    previewTransformAutoKey: Boolean = false,
    onPreviewTransformStart: (() -> Unit)? = null,
    onPreviewTransform: ((panXFraction: Float, panYFraction: Float, zoomFactor: Float, rotationDeltaDeg: Float, persist: Boolean) -> Unit)? = null,
    // Per-clip saturation keyframes: factor multiplying the global
    // saturation in the preview grade (1f = global grade unchanged).
    keyframedSaturationFactor: Float = 1f,
    // Photo-clip editing (PR F). When non-null the selected clip is a
    // still image: it is rendered by PhotoClipPreview with its
    // PhotoEditSettings instead of the ExoPlayer surface.
    photoClip: MediaClip? = null,
    // Background removal (Workstream E, PR-A): the active main VIDEO
    // clip when its per-clip toggle is on, plus the project clips for
    // timeline→source time mapping. The matte is a Compose layer over
    // the player (see BackgroundRemovalMatteOverlay); the source frame
    // is the ungraded original, grades still apply to the player
    // underneath.
    backgroundRemovalClip: MediaClip? = null,
    backgroundRemovalClips: List<MediaClip> = emptyList(),
    // When ON (Low-End Performance Mode) the preview omits the background
    // removal/body-effect matte compositing: preview is lightened, export
    // still bakes the user's saved settings. The saved clip settings are
    // never modified.
    lowEndPerformanceMode: Boolean = false,
    onBackgroundRemovalError: (String) -> Unit = {},
    photoCropActive: Boolean = false,
    onPhotoCropRectChange: ((com.apexstudio.app.domain.model.PhotoCropRect) -> Unit)? = null,
    videoWidth: Int = 0,
    videoHeight: Int = 0,
    rotationDegrees: Int = 0,
    // Preview tier cap (PreviewResolutionPolicy): the GL effect graph is
    // downscaled to this size before any grade stage runs, so Ultra
    // Smooth HDR / LUT / beauty never process full-res frames in preview.
    previewTierWidth: Int = 0,
    previewTierHeight: Int = 0,
    drawingLayers: List<VideoDrawingLayer> = emptyList(),
    drawingClipId: String? = null,
    drawingEnabled: Boolean = false,
    drawingTool: VideoDrawingTool = VideoDrawingTool.BRUSH,
    drawingColorArgb: Long = 0xFFFF3B82L,
    drawingBrushWidth: Float = VideoDrawingStroke.DEFAULT_WIDTH,
    onDrawingLayerChange: (VideoDrawingLayer) -> Unit = {},
    // HSL manual area drag on the video itself (Prince, 15 Dec
    // 2026): drag inside the outline to move it, drag the corner
    // handle to resize. Null = outline is display-only.
    onHslAreaChange: ((com.apexstudio.app.domain.model.HslAreaMask) -> Unit)? = null,
    onHslAreaDragEnd: (() -> Unit)? = null,
    // HSL area outline + drag handles show ONLY while the Colour/
    // Adjust panel (where the HSL Area tool lives) is open. The
    // colour effect itself stays applied when the panel closes, but
    // the editing ellipse must not sit on the preview forever
    // (Prince, 17 Dec 2026).
    hslAreaEditMode: Boolean = false,
    // Main-track video crop; IMAGE clips use photoClip.photoEdit.crop instead.
    videoCrop: VideoCropSettings? = null,
    faceCropConfig: FaceCropRenderConfig? = null,
    projectVideoEffectId: String? = null,
    workspaceEffects: List<com.apexstudio.app.domain.model.WorkspaceEffect> = emptyList(),
    workspaceEffectIntensityProvider: ((Long) -> Float)? = null,
    onEffectPreviewFailure: (String) -> Unit = {},
    compositionAspectRatio: Float = LOCKED_EDITOR_PREVIEW_ASPECT,
    firstFrameRendered: Boolean = true,
    // Stall watchdog fallback: when true, the preview installs no video
    // effects for this source (raw playback) because the full effect graph
    // failed to present a first frame in time.
    rawPreviewFallback: Boolean = false,
    showFrame: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // Background-removal preview captures the frame this player is
    // already displaying while playing (no second decoder — see
    // MattePreviewFrameSource). The PlayerView below registers its
    // TextureView here; the matte overlay reads it.
    val matteFrameSource = remember {
        com.apexstudio.app.data.segmentation.MattePreviewFrameSource()
    }
    val usesViralHdrPipeline =
        com.apexstudio.app.data.filter.OneTapLooks.isOneTapId(gpuFilterConfig.activeProfileId)
    val gpuFilterStageKey = gpuFilterConfigPreviewKey(gpuFilterConfig)
    val liveGpuFilterIntensity = remember {
        java.util.concurrent.atomic.AtomicReference(gpuFilterConfig.filterIntensity)
    }
    SideEffect { liveGpuFilterIntensity.set(gpuFilterConfig.filterIntensity) }
    val gpuFilterPreset = remember(context, gpuFilterConfig.filterPresetId, usesViralHdrPipeline) {
        if (usesViralHdrPipeline && gpuFilterConfig.filterPresetId != null) {
            com.apexstudio.app.data.filter.LutFilterEngine(context).manifest.filters
                .firstOrNull { it.id == gpuFilterConfig.filterPresetId }
        } else null
    }
    val gpuVideoAdjustments = remember(gpuFilterStageKey) { gpuFilterConfig.toVideoAdjustments() }
    // Live grade values for the viral OneTap pipeline: the stage key
    // is normalized to an on/off marker, so slider ticks must flow
    // through providers instead of the snapshot above (Prince,
    // 19 Dec 2026: Colour sliders dead after a one-tap look).
    val liveGpuConfig = remember {
        java.util.concurrent.atomic.AtomicReference(gpuFilterConfig)
    }
    SideEffect { liveGpuConfig.set(gpuFilterConfig) }
    val liveGpuAdjustments = remember {
        object {
            @Volatile var cachedFor: com.apexstudio.app.data.filter.GpuFilterConfig? = null
            @Volatile var cached: com.apexstudio.app.domain.model.VideoAdjustments =
                com.apexstudio.app.domain.model.VideoAdjustments()
            fun get(): com.apexstudio.app.domain.model.VideoAdjustments {
                val config = liveGpuConfig.get()
                if (config !== cachedFor) {
                    cachedFor = config
                    cached = config.toVideoAdjustments()
                }
                return cached
            }
        }
    }
    // Fixed project-video effects run on decoded pixels with the same matrix and
    // shader as export, not the approximate legacy Compose filter overlay.
    val liveWorkspaceEffects = remember {
        java.util.concurrent.atomic.AtomicReference<List<WorkspaceEffect>>(emptyList())
    }
    SideEffect { liveWorkspaceEffects.set(workspaceEffects.toList()) }
    val workspaceEffectStageIds = workspaceEffects.filter { it.hasValidParameters() }.map { it.id }
    val workspaceEffectBinding = remember(workspaceEffectStageIds, workspaceEffectIntensityProvider) {
        workspaceEffectPreviewBinding(
            effects = workspaceEffects,
            frameIntensityProvider = workspaceEffectIntensityProvider,
            frameEffectProvider = { index, _ -> liveWorkspaceEffects.get().getOrNull(index) }
        )
    }
    val pausedWorkspaceEffectSnapshot = workspaceEffectPausedRefreshSnapshot(workspaceEffects, isPlaying)
    val editorGradeEffects = LocalEditorPreviewEffects.current
    LaunchedEffect(
        exoPlayer, videoCrop, faceCropConfig, projectVideoEffectId,
        workspaceEffectBinding.renderStageIds, pausedWorkspaceEffectSnapshot, editorGradeEffects, photoClip?.id,
        previewTierWidth, previewTierHeight,
        gpuFilterStageKey, gpuFilterPreset, rawPreviewFallback
    ) {
        val player = exoPlayer ?: return@LaunchedEffect
        try {
            // Live uniforms update each frame while playing. When paused, debounce slider drags
            // and reinstall once so Media3 decodes a fresh frame instead of retaining the old surface.
            // The paused reinstall below stop()s and re-prepare()s the
            // player; without a coalescing delay, rapid structural flips
            // (e.g. Auto enhance switching the shader stage on right
            // after slider drags) stack stop/prepare cycles and the
            // preview dies with a frame-processing error instead of
            // showing the grade (Prince, 11 Dec 2026).
            if (pausedWorkspaceEffectSnapshot != null) kotlinx.coroutines.delay(75L)
            // Raw fallback after a decoder failure waits longer so
            // MediaCodec can release the failed instance before the
            // re-prepare below (Kilo #490).
            else if (!player.playWhenReady) {
                kotlinx.coroutines.delay(if (rawPreviewFallback) 300L else 150L)
            }
            if (photoClip == null) {
                // Coalesce rapid structural flips while playing (Ultra
                // Smooth HDR apply, Prince 19 Dec 2026: preview went
                // black then Video Load Error). Without this delay every
                // flip immediately rebuilt the GL graph via
                // setVideoEffects; cancellation during the delay merges
                // rapid flips into one install. Paused delays above stay.
                if (player.playWhenReady) {
                    kotlinx.coroutines.delay(250L)
                }
                // Raw fallback (stall watchdog): install no effects at all so
                // a stalled effect graph cannot keep the preview black.
                val mergedPreviewEffects = if (rawPreviewFallback) emptyList() else {
                    val dynamicCrop = faceCropConfig?.let { FaceCropGlEffect.forPreview(it.previewConfig()) }
                    val viralHdrEffects = if (usesViralHdrPipeline) {
                        buildList<androidx.media3.common.Effect> {
                            if (gpuFilterPreset != null) {
                                add(com.apexstudio.app.data.filter.LutFilterGlEffect(
                                    context, gpuFilterPreset,
                                    intensityProvider = { liveGpuFilterIntensity.get() }
                                ))
                            }
                            if (!gpuVideoAdjustments.isDefault) {
                                add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(
                                    adjustments = gpuVideoAdjustments,
                                    brightnessProvider = { liveGpuAdjustments.get().brightness },
                                    contrastProvider = { liveGpuAdjustments.get().contrast },
                                    saturationProvider = { liveGpuAdjustments.get().saturation },
                                    exposureProvider = { liveGpuAdjustments.get().exposure },
                                    temperatureProvider = { liveGpuAdjustments.get().temperature },
                                    tintProvider = { liveGpuAdjustments.get().tint },
                                    highlightsProvider = { liveGpuAdjustments.get().highlights },
                                    shadowsProvider = { liveGpuAdjustments.get().shadows },
                                    vibranceProvider = { liveGpuAdjustments.get().vibrance },
                                    clarityProvider = { liveGpuAdjustments.get().clarity },
                                    denoiseProvider = { liveGpuAdjustments.get().denoise },
                                    sharpnessProvider = { liveGpuAdjustments.get().sharpness },
                                    vignetteProvider = { liveGpuAdjustments.get().vignette },
                                    grainProvider = { liveGpuAdjustments.get().grain },
                                    lightnessProvider = { liveGpuAdjustments.get().lightness },
                                    whitesProvider = { liveGpuAdjustments.get().whites },
                                    blacksProvider = { liveGpuAdjustments.get().blacks },
                                    hueProvider = { liveGpuAdjustments.get().hue },
                                    colorMatchProvider = { liveGpuAdjustments.get().colorMatch },
                                    colorMatchIntensityProvider = { liveGpuAdjustments.get().colorMatchIntensity }
                                ))
                            }
                        }
                    } else emptyList()
                    val geometryAndWorkspaceEffects = listOfNotNull(
                        dynamicCrop ?: VideoCropGlEffect.fromSettings(videoCrop),
                        com.apexstudio.app.data.template.ProjectVideoPresets.colorEffect(projectVideoEffectId),
                        *workspaceEffectBinding.renderEffects.toTypedArray()
                    )
                    mergeEditorPreviewEffects(
                        geometryAndWorkspaceEffects,
                        viralHdrEffects + editorGradeEffects
                    )
                }
                // Downscale FIRST so every GL stage runs at the preview
                // tier, not full source resolution (playback smoothness
                // + Ultra Smooth HDR cost on mid-range phones). Raw
                // fallback and no-effect preview stay graph-free.
                val presentationSize = if (mergedPreviewEffects.isEmpty()) null else
                    com.apexstudio.app.data.preview.previewPresentationSize(
                        previewTierWidth, previewTierHeight, videoWidth, videoHeight
                    )
                val previewEffects = if (presentationSize == null) {
                    mergedPreviewEffects
                } else {
                    listOf<androidx.media3.common.Effect>(
                        androidx.media3.effect.Presentation.createForWidthAndHeight(
                            presentationSize.first,
                            presentationSize.second,
                            androidx.media3.effect.Presentation.LAYOUT_SCALE_TO_FIT
                        )
                    ) + mergedPreviewEffects
                }
                val pausedRefreshPositionMs = if (player.playWhenReady) null else {
                    pausedPreviewRefreshPositionMs(
                        player.playbackState, player.currentPosition, player.duration
                    )
                }
                if (player.playbackState == androidx.media3.common.Player.STATE_IDLE && player.mediaItemCount > 0) {
                    player.setVideoEffects(previewEffects)
                    player.prepare()
                }
                // A same-position seek may reuse a rendered buffer; re-prepare the
                // retained source time through a freshly installed effect graph.
                // Wait for Media3's actual rendered-frame callback before returning,
                // so a paused edit cannot leave the old surface buffer visible.
                else if (pausedRefreshPositionMs != null) {
                    // BUFFERING included: a cancelled reinstall leaves the
                    // player buffering with the old surface up; without a
                    // re-prepare the new effect graph never presents a
                    // frame while paused (looks/shakes appeared dead).
                    // ENDED included (Prince, 20 Dec 2026): playhead at
                    // the clip end + filter tap installed the LUT but an
                    // ended player presents no frame, so Colour filters
                    // looked dead. The helper steps back from the end.
                    val retainedPositionMs = pausedRefreshPositionMs
                    player.stop()
                    // Seek BEFORE the suspension point: cancellation
                    // during the delay must not strand the player
                    // stopped at the wrong position (Kilo #490).
                    player.seekTo(retainedPositionMs)
                    // Let MediaCodec release the old decoder instance
                    // before the re-prepare below creates a new one.
                    // Immediate stop->prepare on rapid filter taps
                    // failed decoder init on Prince's phone
                    // (640x368 @ 59.97fps, format_supported=YES,
                    // 14 Dec 2026).
                    kotlinx.coroutines.delay(120L)
                    player.setVideoEffects(previewEffects)
                    val renderedFrame = kotlinx.coroutines.CompletableDeferred<Unit>()
                    val frameListener = object : androidx.media3.common.Player.Listener {
                        override fun onRenderedFirstFrame() {
                            renderedFrame.complete(Unit)
                        }

                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            renderedFrame.completeExceptionally(error)
                        }
                    }
                    player.addListener(frameListener)
                    try {
                        player.prepare()
                        val rendered = kotlinx.coroutines.withTimeoutOrNull(10_000L) {
                            renderedFrame.await()
                        }
                        if (rendered == null) {
                            // Do not error the whole preview: effects stay
                            // installed and the stall watchdog owns genuine
                            // no-frame failures with its raw fallback.
                            android.util.Log.w(
                                "EditorPreviewArea",
                                "Paused preview frame refresh timed out; keeping installed effects"
                            )
                        }
                    } finally {
                        player.removeListener(frameListener)
                    }
                } else {
                    player.setVideoEffects(previewEffects)
                }
            } else player.setVideoEffects(emptyList())
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: androidx.media3.common.PlaybackException) {
            // The main player's onPlayerError owns recovery (raw
            // fallback + auto-retry of the full chain). Surfacing it
            // here too put the raw MediaCodec/format dump on screen
            // as "Video Load Error" over the recovering preview
            // (Prince, 14 Dec 2026, Laghari Pack filter tap).
            android.util.Log.w(
                "EditorPreviewArea",
                "Preview reinstall playback error handled by player listener: " +
                    error.errorCodeName
            )
        } catch (error: Exception) {
            android.util.Log.e(
                "EditorPreviewArea",
                "Preview effect reinstall failed",
                error
            )
            onEffectPreviewFailure("This device cannot preview this video effect.")
        }
    }
    // Colour/Beauty slider values are live uniforms now (no chain
    // reinstall per tick). While paused no new frame is presented on
    // its own, so ONE debounce same-position seek redraws the frame
    // with the new values — a single general effect, not separate
    // beauty + grade effects double-seeking the same position
    // (PR #545 double-seek fix; Prince, 19 Dec 2026).
    LaunchedEffect(gpuFilterConfig, isPlaying, exoPlayer, photoClip?.id, rawPreviewFallback) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isPlaying || photoClip != null || rawPreviewFallback) return@LaunchedEffect
        if (gpuFilterConfig.isDefault) return@LaunchedEffect
        kotlinx.coroutines.delay(120L)
        pausedPreviewRefreshPositionMs(
            player.playbackState, player.currentPosition, player.duration
        )?.let { runCatching { player.seekTo(it) } }
    }
    // HSL/Adjust sliders bhi live uniforms hain; paused preview par
    // naya frame khud nahi aata tha, is liye circle fit karke
    // saturation 100% par bhi rang badla nazar nahi aata tha
    // (Prince, 15 Dec 2026). Beauty wala hi debounce seek redraw.
    LaunchedEffect(adjustments, isPlaying, exoPlayer, photoClip?.id, rawPreviewFallback) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isPlaying || photoClip != null || rawPreviewFallback) return@LaunchedEffect
        kotlinx.coroutines.delay(120L)
        pausedPreviewRefreshPositionMs(
            player.playbackState, player.currentPosition, player.duration
        )?.let { runCatching { player.seekTo(it) } }
    }
    // Filter intensity is a live uniform too, but it had NO paused
    // redraw: dragging the Colour Filters intensity slider while
    // paused (or parked at the clip end, STATE_ENDED) changed
    // nothing on screen (Prince, 20 Dec 2026). Same debounce seek
    // as the grade sliders above; the first composition value is
    // not a user drag, so it never seeks on panel open. A filter
    // TAP is structural and already reinstalls + refreshes above,
    // so this only follows intensity changes.
    var lastFilterIntensity by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(filterIntensity, isPlaying, exoPlayer, photoClip?.id, rawPreviewFallback) {
        val previous = lastFilterIntensity
        lastFilterIntensity = filterIntensity
        if (previous == null || previous == filterIntensity) return@LaunchedEffect
        val player = exoPlayer ?: return@LaunchedEffect
        if (isPlaying || photoClip != null || rawPreviewFallback) return@LaunchedEffect
        if (activeFilterId == null) return@LaunchedEffect
        kotlinx.coroutines.delay(120L)
        pausedPreviewRefreshPositionMs(
            player.playbackState, player.currentPosition, player.duration
        )?.let { runCatching { player.seekTo(it) } }
    }
    // Magic sliders are live GL uniforms now; paused, no new frame
    // presents on its own, so debounce-seek redraws with the new
    // values (same pattern as filter intensity above; first
    // composition is not a drag and never seeks).
    var lastMagicConfig by remember { mutableStateOf<com.apexstudio.app.data.magic.MagicEnhanceConfig?>(null) }
    LaunchedEffect(magicConfig, magicCompareMode, magicCompareSplit, isPlaying, exoPlayer, photoClip?.id, rawPreviewFallback) {
        val previous = lastMagicConfig
        lastMagicConfig = magicConfig
        if (previous == null) return@LaunchedEffect
        val player = exoPlayer ?: return@LaunchedEffect
        if (isPlaying || photoClip != null || rawPreviewFallback) return@LaunchedEffect
        if (!magicConfig.isActive && previous.isActive.not()) return@LaunchedEffect
        kotlinx.coroutines.delay(40L)
        pausedPreviewRefreshPositionMs(
            player.playbackState, player.currentPosition, player.duration
        )?.let { pos ->
            // Seeking to the exact current position can present the
            // cached frame without re-running the GL chain; step
            // 1ms back so a fresh frame is graded live.
            val target = if (pos == player.currentPosition && pos > 0L) pos - 1L else pos
            runCatching { player.seekTo(target) }
        }
    }
    var photoAspectRatio by remember(photoClip?.id) { mutableStateOf<Float?>(null) }
    // Pixel aspect of whichever surface is actually on screen: the
    // transition composition once revealed, else the source preview.
    val surfacePixelAspect =
        (if (transitionPlayerVisible) transitionPlayer else previewPlayer)
            ?.videoSize?.pixelWidthHeightRatio ?: 1f
    val mediaAspectRatio = when {
        photoClip != null -> photoAspectRatio
        else -> previewContentAspect(
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            pixelAspect = surfacePixelAspect,
            rotationDegrees = rotationDegrees,
            effectOutputAspect = faceCropConfig?.track?.outputAspectRatio
                ?: videoCropOutputAspect(videoWidth, videoHeight,
                    surfacePixelAspect, videoCrop)
        )
    }
    // Photo crop handles and dynamic face output force FIT regardless of COVER.
    val contentCoverMode = if (photoClip != null) isCoverMode && !photoCropActive
        else faceCropConfig == null && isCoverMode
    val mediaContentModifier = Modifier.fillMaxSize().clipToPreviewContent(mediaAspectRatio, contentCoverMode)

    // Dynamic face output already has its exact target aspect; never zoom-crop it a second time.
    val currentResizeMode = if (faceCropConfig != null) {
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
    } else if (isCoverMode) {
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_ZOOM
    } else {
        androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT
    }
    val composeTransform = composeTransformForPreview(photoClip != null, animatedTransform)
    // Preview gestures belong to the selected keyframed clip when armed;
    // otherwise they keep the existing canvas zoom / overlay behaviour.
    val previewAutoKeyGestureActive = previewTransformAutoKey && !drawingEnabled &&
        selectedOverlayClipId == null && onPreviewTransform != null
    // Canvas pinch zoom (Prince, 13 Dec): two fingers zoom/pan the
    // preview itself (editing view only, export untouched), indicator
    // shows 1/2 · 1x · 2x, double-tap resets.
    var canvasZoom by remember { mutableFloatStateOf(1f) }
    var canvasPanX by remember { mutableFloatStateOf(0f) }
    var canvasPanY by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (showFrame) Modifier.clip(RoundedCornerShape(EditorLayoutMetrics.PreviewCornerRadius)) else Modifier)
            // Letterbox/frame surface around media: neutral black,
            // NEVER the app theme. Prince, 16 Dec: "Application ki
            // themes videos mein bhi apply ho gayi hain kiyun?" — the
            // Ember (orange) theme must tint UI chrome only; the
            // video preview/export colours stay the footage's own.
            // ApexPalette here is EditorPalette (theme-aware), so a
            // theme bgBase behind/around the surface read as the
            // theme leaking into the video. PlayerView content is
            // not recolored or masked.
            .background(Color.Black)
            // Deliberately no decorative keyline: keep the preview edge-to-edge.
            // Drawing mode owns every touch: parent tap/transform
            // detectors otherwise steal the brush drag (Prince,
            // 14 Dec 2026: brush video par draw nahi hota).
            .pointerInput(drawingEnabled) {
                if (drawingEnabled) return@pointerInput
                detectTapGestures(
                    onTap = { onTapVideo() },
                    onDoubleTap = { canvasZoom = 1f; canvasPanX = 0f; canvasPanY = 0f }
                )
            }
            .pointerInput(drawingEnabled, selectedOverlayClipId, previewAutoKeyGestureActive) {
                // Overlay selected ho to two-finger gesture overlay ka hai
                // (pinch/rotate), preview canvas zoom ka nahi — warna
                // video zoom hota tha aur overlay apni jagah, dono ka
                // hisaab alag ho jata tha (Prince, 17 Dec 2026).
                if (drawingEnabled || selectedOverlayClipId != null || previewAutoKeyGestureActive) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    if (zoom != 1f) {
                        canvasZoom = (canvasZoom * zoom).coerceIn(0.5f, 4f)
                    }
                    if (canvasZoom > 1f) {
                        canvasPanX += pan.x; canvasPanY += pan.y
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (canvasZoom != 1f) {
            Text(
                text = if (canvasZoom < 0.75f) "1/2" else "%.1fx".format(canvasZoom),
                color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        // Video Clip Layer with Keyframe Animations (Scale, Rotation, Opacity, Position)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = canvasZoom; scaleY = canvasZoom
                    translationX = canvasPanX; translationY = canvasPanY
                }
                .pointerInput(onPinchZoom, drawingEnabled, previewAutoKeyGestureActive, previewTransformAutoKey) {
                    // Selected keyframed clip: one detector handles drag
                    // position, pinch scale and two-finger rotation; every
                    // streamed move auto-keys, the end call persists.
                    if (drawingEnabled) return@pointerInput
                    if (previewAutoKeyGestureActive) {
                        val viewportWidth = size.width.coerceAtLeast(1).toFloat()
                        val viewportHeight = size.height.coerceAtLeast(1).toFloat()
                        var gestureActive = false
                        try {
                            detectTransformGestures { _, pan, zoom, rotation ->
                                if (pan == androidx.compose.ui.geometry.Offset.Zero && zoom == 1f && rotation == 0f) {
                                    return@detectTransformGestures
                                }
                                if (!gestureActive) {
                                    gestureActive = true
                                    onPreviewTransformStart?.invoke()
                                }
                                onPreviewTransform?.invoke(
                                    pan.x / viewportWidth,
                                    pan.y / viewportHeight,
                                    zoom,
                                    rotation,
                                    false
                                )
                            }
                        } finally {
                            if (gestureActive) {
                                onPreviewTransform?.invoke(0f, 0f, 1f, 0f, true)
                            }
                        }
                        return@pointerInput
                    }
                    // Non-keyframed clips keep the legacy pinch callback when
                    // a caller supplies one; otherwise the parent canvas zoom
                    // detector handles the gesture.
                    if (onPinchZoom == null) return@pointerInput
                    detectTransformGestures { _, _, zoom, _ ->
                        if (zoom != 1f) onPinchZoom(zoom)
                    }
                }
                .graphicsLayer {
                    scaleX = composeTransform.scale
                    scaleY = composeTransform.scale
                    rotationZ = composeTransform.rotationDeg
                    alpha = composeTransform.opacity.coerceIn(0f, 1f)
                    translationX = composeTransform.translateX * size.width * 0.5f
                    translationY = composeTransform.translateY * size.height * 0.5f
                }
        ) {
            // Photo clip (PR F): still image rendered with its edits via
            // the same CPU pipeline the export uses — WYSIWYG.
            if (photoClip != null) {
                val clipColorMatch = photoClip.gpuFilterConfig.colorMatch
                val effectiveColorMatch = clipColorMatch ?: adjustments.colorMatch
                val effectiveColorMatchIntensity = if (clipColorMatch != null) {
                    photoClip.gpuFilterConfig.colorMatchIntensity
                } else {
                    adjustments.colorMatchIntensity
                }
                PhotoClipPreview(
                    uri = photoClip.uri,
                    settings = photoClip.photoEdit,
                    cropActive = photoCropActive,
                    onCropChange = { onPhotoCropRectChange?.invoke(it) },
                    modifier = Modifier.fillMaxSize(),
                    isCoverMode = isCoverMode,
                    projectSelectiveHsl = adjustments.selectiveHsl,
                    projectHslArea = adjustments.hslArea,
                    colorMatch = effectiveColorMatch,
                    colorMatchIntensity = effectiveColorMatchIntensity,
                    onImageAspectRatioChange = { photoAspectRatio = it }
                )
            } else if (previewPlayer != null || transitionPlayer != null) {
                // Source player for the TextureView-backed main view;
                // never the CompositionPlayer (see
                // sourcePreviewPlayerForTextureView).
                val sourcePlayer =
                    sourcePreviewPlayerForTextureView(previewPlayer, exoPlayer)
                val showTransition = transitionPlayer != null && transitionPlayerVisible
                // SOURCE preview first (bottom layer): it keeps playing
                // and stays fully opaque, so there is never a moment where
                // neither surface paints. The transition surface is
                // attached ON TOP of it as soon as the player exists (before
                // its first frame — gating the attach on the first frame
                // deadlocked Media3 and showed black after Apply, 17 Dec
                // 2026) and is revealed by Compose alpha once its frame for
                // the CURRENT item is presented. Both surfaces are
                // TextureView-backed (see createTransitionPlayerView), so the
                // reveal is a real in-window composite, not a z-order gamble
                // on a SurfaceView hole punch — the 2 Jan 2027 "transition
                // black screen" root cause.
                if (sourcePlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            val pv = android.view.LayoutInflater.from(ctx)
                                .inflate(com.apexstudio.app.R.layout.view_player, null) as androidx.media3.ui.PlayerView
                            pv.apply {
                                useController = false
                                resizeMode = currentResizeMode
                                player = sourcePlayer
                            }
                            val textureView =
                                pv.videoSurfaceView as? android.view.TextureView
                            if (textureView == null) {
                                // view_player.xml pins surface_type to
                                // texture_view; if a device/ROM ever gives
                                // another surface, BG-remove preview falls
                                // back to paced retriever grabs (slower,
                                // still correct) — log so it's diagnosable.
                                android.util.Log.w(
                                    "EditorPreviewArea",
                                    "Preview surface is not a TextureView; " +
                                        "background-removal preview uses retriever grabs"
                                )
                            }
                            matteFrameSource.register(textureView)
                            pv
                        },
                        update = { view ->
                            view.player = sourcePlayer
                            view.resizeMode = currentResizeMode
                            matteFrameSource.register(
                                view.videoSurfaceView as? android.view.TextureView
                            )
                        },
                        onRelease = { view ->
                            matteFrameSource.register(null)
                            runCatching { view.player = null }
                        },
                        // The source surface is never hidden: it stays opaque
                        // underneath so a missing/late transition frame can
                        // never leave the preview black.
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (transitionPlayer != null) {
                    // Transition surface ON TOP, revealed by alpha only once
                    // its frame for the current playlist item has been
                    // presented (transitionPlayerVisible). Alpha 0 = fully
                    // transparent, so the source frame below shows through.
                    AndroidView(
                        factory = { ctx ->
                            createTransitionPlayerView(ctx, transitionPlayer).apply {
                                resizeMode = currentResizeMode
                            }
                        },
                        update = { view ->
                            view.player = transitionPlayer
                            view.resizeMode = currentResizeMode
                        },
                        onRelease = { view ->
                            runCatching { view.player = null }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = if (showTransition) 1f else 0f
                            }
                    )
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No preview yet", color = ApexPalette.TextSecondary, fontSize = 12.sp)
                }
            }

            // Real junction blend (export math) drawn OVER both player
            // surfaces while a saved transition window contains the playhead
            // and the transition player is not presenting. See
            // [TransitionJunctionBlendOverlay].
            if (junctionBlend != null) {
                TransitionJunctionBlendOverlay(
                    junction = junctionBlend,
                    positionMs = junctionPositionMs,
                    modifier = Modifier.fillMaxSize()
                )
            }

            // Media3 can reach STATE_READY while the surface is still black.
            // Keep the surface visually intentional until the listener confirms
            // an actual decoded frame for this clip; this is deliberately below
            // the error layer so retry remains the primary action on failure.
            if (photoClip == null && previewPlayer != null && !firstFrameRendered && playerError == null) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.78f))
                        .semantics { contentDescription = "Loading preview" },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = ApexPalette.NeonCyan,
                            strokeWidth = 2.dp
                        )
                        Text("Loading preview…", color = ApexPalette.TextSecondary, fontSize = 11.sp)
                    }
                }
            }

            // Background removal matte (PR-A): cutout over checkerboard,
            // directly above the video layer and below the grade/FX
            // overlays so their relative order is unchanged.
            if (photoClip == null && backgroundRemovalClip != null && !lowEndPerformanceMode) {
                BackgroundRemovalMatteOverlay(
                    clip = backgroundRemovalClip,
                    clips = backgroundRemovalClips,
                    playheadMs = projectTimeMs,
                    isPlaying = isPlaying,
                    onError = onBackgroundRemovalError,
                    modifier = mediaContentModifier,
                    frameSource = matteFrameSource
                )
            }

            // Video grades run on decoded pixels in Media3. Compose remains the
            // still-image path and the intentional split-comparison fallback.
            if (shouldRenderComposeGrade(photoClip != null, lutCompareMode, activeFilterId != null)) {
                FilterPreviewOverlay(
                    filterId = if (usesViralHdrPipeline) null else activeFilterId,
                    intensity = if (usesViralHdrPipeline) 0f else filterIntensity,
                    adjustments = adjustments,
                    saturationMultiplier = if (photoClip != null) keyframedSaturationFactor else 1f,
                    compareMode = lutCompareMode,
                    splitPosition = lutCompareSplitPosition,
                    modifier = mediaContentModifier
                )
            }

            // Export-parity GPU grades run on video frames; retain the Compose
            // approximation only for photos, compare mode, and GPU-only profiles.
            if (!usesViralHdrPipeline &&
                shouldRenderComposeGpuFilter(photoClip != null, gpuFilterCompareMode, gpuFilterConfig)
            ) {
                GpuVideoFilterOverlay(
                    config = gpuFilterConfig,
                    compareMode = gpuFilterCompareMode,
                    splitPosition = gpuFilterSplitPosition,
                    // On video the Media3 grade stage owns the
                    // parametric grade; the Compose overlay keeps only
                    // the stylistic approximation so sliders are not
                    // double-applied. Photo/compare keep the full
                    // Compose approximation.
                    renderParametricGrade = photoClip != null || gpuFilterCompareMode,
                    modifier = mediaContentModifier
                )
            }

            // Video FX run on decoded pixels in Media3; only photos use this overlay.
            if (shouldRenderComposeFx(photoClip != null) && activeFxId != null && fxIntensity > 0f) {
                FxPreviewOverlay(
                    fxId = activeFxId,
                    intensity = fxIntensity,
                    isPlaying = isPlaying,
                    modifier = mediaContentModifier,
                    speed = fxSpeed,
                    downloadedEffect = downloadedFxEffect
                )
            }

            // Magic Studio on video runs in the Media3 GL chain
            // (liveMagicGlEffect, same shader as export). The Compose
            // blend overlay remains only the photo approximation:
            // over a video surface it never blended with the pixels
            // and Apply looked dead (Prince, 20 Dec 2026).
            if (photoClip != null && magicConfig.isActive) {
                MagicPreviewOverlay(
                    config = magicConfig,
                    compareMode = magicCompareMode,
                    compareSplit = magicCompareSplit,
                    onCompareSplitChange = onMagicCompareSplitChange,
                    modifier = mediaContentModifier
                )
            }

            // Live AR/AI Face & Festival Filter Overlay
            if (activeArFilterId != null && arFilterIntensity > 0f) {
                // Detected face geometry (same cache export reads), so
                // Sunglasses sit on the real eye line in both. The
                // cache fills asynchronously after selection, so poll
                // briefly until it lands.
                var arFace by remember(activeArFilterId, arFaceClipId, arFaceClipUri) {
                    mutableStateOf<com.apexstudio.app.data.ar.DetectedFaceData?>(null)
                }
                LaunchedEffect(activeArFilterId, arFaceClipId, arFaceClipUri) {
                    if (arFaceClipId == null || arFaceClipUri == null) return@LaunchedEffect
                    repeat(20) {
                        val uniforms = com.apexstudio.app.data.ar.BeautyFaceCache
                            .get(arFaceClipId, arFaceClipUri)
                        if (uniforms != null && uniforms.present) {
                            arFace = uniforms.toDetectedFaceData()
                            return@LaunchedEffect
                        }
                        if (com.apexstudio.app.data.ar.BeautyFaceCache
                                .isPrepared(arFaceClipId, arFaceClipUri)
                        ) return@LaunchedEffect
                        kotlinx.coroutines.delay(500L)
                    }
                }
                ArFaceFilterOverlay(
                    filterId = activeArFilterId,
                    intensity = arFilterIntensity,
                    customText = arFilterCustomText,
                    detectedFace = arFace,
                    isPlaying = isPlaying,
                    modifier = mediaContentModifier
                )
            }

            // Shape mask (Mask tool): darken everything outside the mask
            // shape so the kept region is visible; drag to move/resize
            // while the mask panel is open.
            PreviewContentCanvas(mediaAspectRatio, contentCoverMode) {
                MaskPreviewOverlay(
                    mask = mask,
                    editMode = maskEditMode,
                    localTimeMs = currentTimeMs,
                    onCenterChangeLive = onMaskCenterLive,
                    onCenterChangeFinished = onMaskCenterFinished,
                    onSizeChangeLive = onMaskSizeLive,
                    onSizeChangeFinished = onMaskSizeFinished,
                    modifier = Modifier.fillMaxSize()
                )
                // Pin & Sway markers ride the same content bounds as the
                // mask, so a tap lands in the same frame-normalised
                // space the GL warp samples.
                if (sliceRevealSettings != null) {
                    SliceRevealPreviewOverlay(
                        settings = sliceRevealSettings,
                        localMs = sliceLocalMs,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (pinSwaySettings != null) {
                    PinSwayCanvas(
                        settings = pinSwaySettings,
                        selectedPinId = pinSwaySelectedPinId,
                        clipLocalMs = currentTimeMs,
                        onAddPin = onPinSwayAddPin,
                        onSelectPin = onPinSwaySelectPin,
                        onDragStart = onPinSwayDragStart,
                        onDragPin = onPinSwayDragPin,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (cameraTrackingSettings != null) {
                    CameraTrackingPreviewOverlay(
                        settings = cameraTrackingSettings,
                        clipLocalMs = sliceLocalMs,
                        candidates = cameraTrackingCandidates,
                        selectedCandidateId = cameraTrackingSelectedCandidateId,
                        manualAdjustMode = cameraTrackingManualAdjustMode,
                        onSelectCandidate = onCameraTrackingSelectCandidate,
                        onManualKeyframeTap = onCameraTrackingManualKeyframeTap,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

        // Drawings are constrained to the same centered FIT bounds as the
        // actual media (or the full viewport in COVER mode). Coordinates
        // therefore remain frame-normalized and never include letterbox bars.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val density = androidx.compose.ui.platform.LocalDensity.current
            val bounds = previewContentBounds(
                with(density) { maxWidth.toPx() },
                with(density) { maxHeight.toPx() },
                // Fall back to the composition aspect so the drawing
                // canvas exists even before the decoder reports size.
                mediaAspectRatio ?: compositionAspectRatio,
                contentCoverMode
            )
            if (bounds != null) {
                val x = with(density) { bounds.left.toDp() }
                val y = with(density) { bounds.top.toDp() }
                val width = with(density) { (bounds.right - bounds.left).toDp() }
                val height = with(density) { (bounds.bottom - bounds.top).toDp() }
                val emptyLayer = remember(drawingClipId) { VideoDrawingLayer(clipId = drawingClipId) }
                val storedLayer = drawingLayers.lastOrNull { it.clipId == drawingClipId }
                val layerToEdit = storedLayer ?: emptyLayer
                Box(Modifier.offset(x, y).size(width, height)) {
                    VideoDrawingArtwork(
                        layers = if (drawingEnabled && storedLayer != null)
                            drawingLayers.filterNot { it.id == storedLayer.id }
                        else drawingLayers,
                        clipId = drawingClipId,
                        modifier = Modifier.fillMaxSize()
                    )
                    // Selected HSL area outline so the user sees
                    // exactly where colour will change, and can drag
                    // it on the video (corner handle = size). Feather
                    // shows as soft inner/outer rings; invert turns
                    // the outline orange with a clear label.
                    if (hslAreaEditMode && adjustments.hslArea.enabled) {
                        val area = adjustments.hslArea.sanitized()
                        val latestArea by rememberUpdatedState(area)
                        val outlineColor =
                            if (area.invert) Color(0xFFFFA726) else Color.Cyan
                        Canvas(Modifier.fillMaxSize()) {
                            val w = area.width * size.width
                            val h = area.height * size.height
                            val left = area.centerX * size.width - w / 2f
                            // centerY is GL space (0 = bottom).
                            val top = (1f - area.centerY) * size.height - h / 2f
                            fun ring(scale: Float, alpha: Float, strokeDp: Float) {
                                val rw = w * scale
                                val rh = h * scale
                                val rl = area.centerX * size.width - rw / 2f
                                val rt = (1f - area.centerY) * size.height - rh / 2f
                                val stroke =
                                    androidx.compose.ui.graphics.drawscope.Stroke(
                                        width = strokeDp.dp.toPx()
                                    )
                                if (area.shape == 0) {
                                    drawOval(
                                        color = outlineColor.copy(alpha = alpha),
                                        topLeft = androidx.compose.ui.geometry.Offset(rl, rt),
                                        size = androidx.compose.ui.geometry.Size(rw, rh),
                                        style = stroke
                                    )
                                } else {
                                    drawRect(
                                        color = outlineColor.copy(alpha = alpha),
                                        topLeft = androidx.compose.ui.geometry.Offset(rl, rt),
                                        size = androidx.compose.ui.geometry.Size(rw, rh),
                                        style = stroke
                                    )
                                }
                            }
                            if (area.feather > 0.01f) {
                                ring(1f + area.feather, 0.35f, 1.5f)
                                ring((1f - area.feather).coerceAtLeast(0.05f), 0.35f, 1.5f)
                            }
                            ring(1f, 1f, 2.5f)
                        }
                        if (onHslAreaChange != null && !drawingEnabled) {
                            val areaLeft = width * (area.centerX - area.width / 2f)
                            val areaTop = height *
                                ((1f - area.centerY) - area.height / 2f)
                            val areaW = width * area.width
                            val areaH = height * area.height
                            // Drag apni accumulated copy par chalta hai:
                            // recomposition ka wait karne se fast drag
                            // ke increments gir jate thay (Kilo #492).
                            var dragArea by remember {
                                mutableStateOf<com.apexstudio.app.domain.model.HslAreaMask?>(null)
                            }
                            val latestOnHslAreaChange by rememberUpdatedState(onHslAreaChange)
                            val latestOnHslAreaDragEnd by rememberUpdatedState(onHslAreaDragEnd)
                            Box(
                                Modifier
                                    .offset(areaLeft, areaTop)
                                    .size(areaW, areaH)
                                    .pointerInput(width, height) {
                                        detectDragGestures(
                                            onDragStart = { dragArea = latestArea },
                                            onDragEnd = {
                                                dragArea = null
                                                latestOnHslAreaDragEnd?.invoke()
                                            },
                                            onDragCancel = {
                                                dragArea = null
                                                latestOnHslAreaDragEnd?.invoke()
                                            }
                                        ) { change, drag ->
                                            change.consume()
                                            val cur = dragArea ?: latestArea
                                            val fullW = size.width /
                                                cur.width.coerceAtLeast(0.05f)
                                            val fullH = size.height /
                                                cur.height.coerceAtLeast(0.05f)
                                            val next = cur.copy(
                                                centerX = (cur.centerX +
                                                    drag.x / fullW)
                                                    .coerceIn(0f, 1f),
                                                // Screen drag down =
                                                // GL centerY down.
                                                centerY = (cur.centerY -
                                                    drag.y / fullH)
                                                    .coerceIn(0f, 1f)
                                            ).sanitized()
                                            dragArea = next
                                            latestOnHslAreaChange?.invoke(next)
                                        }
                                    }
                            )
                            // Corner resize handle (bottom-right).
                            Box(
                                Modifier
                                    .offset(
                                        areaLeft + areaW - 18.dp,
                                        areaTop + areaH - 18.dp
                                    )
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(outlineColor.copy(alpha = 0.85f))
                                    .border(2.dp, Color.White, RoundedCornerShape(18.dp))
                                    .pointerInput(width, height) {
                                        detectDragGestures(
                                            onDragStart = { dragArea = latestArea },
                                            onDragEnd = {
                                                dragArea = null
                                                latestOnHslAreaDragEnd?.invoke()
                                            },
                                            onDragCancel = {
                                                dragArea = null
                                                latestOnHslAreaDragEnd?.invoke()
                                            }
                                        ) { change, drag ->
                                            change.consume()
                                            val cur = dragArea ?: latestArea
                                            val fullW = with(density) {
                                                width.toPx()
                                            }
                                            val fullH = with(density) {
                                                height.toPx()
                                            }
                                            val next = cur.copy(
                                                width = (cur.width +
                                                    drag.x * 2f / fullW)
                                                    .coerceIn(0.05f, 1f),
                                                height = (cur.height +
                                                    drag.y * 2f / fullH)
                                                    .coerceIn(0.05f, 1f)
                                            ).sanitized()
                                            dragArea = next
                                            latestOnHslAreaChange?.invoke(next)
                                        }
                                    }
                            )
                            Text(
                                if (area.invert) "Invert: bahar wala hissa"
                                else "HSL area — drag karo",
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .offset(areaLeft, areaTop)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(outlineColor.copy(alpha = 0.85f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (drawingEnabled) {
                        VideoDrawingCanvas(
                            layer = layerToEdit,
                            onLayerChange = onDrawingLayerChange,
                            modifier = Modifier.fillMaxSize(),
                            enabled = true,
                            tool = drawingTool,
                            colorArgb = drawingColorArgb,
                            brushWidth = drawingBrushWidth
                        )
                    }
                }
            }
        }
    }

        // Plain-language heads-up only when preview really differs from the
        // exported video. Dismissible, and it stays dismissed until the
        // reason changes — never permanent clutter over the video. The end
        // padding keeps it clear of the "Next 3s" button.
        var dismissedNotice by remember { mutableStateOf<String?>(null) }
        if (transitionPreviewNotice != null && transitionPreviewNotice != dismissedNotice) {
            Row(
                Modifier.align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(start = 8.dp, top = 8.dp, end = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF2B2110).copy(alpha = .94f))
                    .border(1.dp, Color(0xFFFFD98A), RoundedCornerShape(8.dp))
                    .padding(start = 9.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                    .semantics { contentDescription = transitionPreviewNotice ?: "" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    transitionPreviewNotice,
                    color = Color(0xFFFFD98A),
                    fontSize = 10.sp,
                    // Full message, never truncated mid-sentence
                    // (Prince, 16 Dec 2026: "With this speed or
                    // filter, the" and the rest was cut off).
                    maxLines = 8,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Dismiss",
                    tint = Color(0xFFFFD98A),
                    modifier = Modifier.size(28.dp)
                        .clickable { dismissedNotice = transitionPreviewNotice }
                        .padding(6.dp),
                )
            }
        }

        // The lookahead feature used to exist as an isolated composable with
        // no caller, so users could never reach it. Keep it as a small
        // transport action instead of hijacking the preview tap gesture.
        var showUpcomingFrames by remember { mutableStateOf(false) }
        // Next 3s button optional hai, default band (Prince,
        // 14 Dec 2026): Settings -> Video -> Next 3s button.
        val previewContext = androidx.compose.ui.platform.LocalContext.current
        val videoPrefs by remember(previewContext) {
            com.apexstudio.app.ui.screens.settings.SettingsPreferences
                .videoSettings(previewContext)
        }.collectAsState(
            initial = com.apexstudio.app.ui.screens.settings.VideoSettingsPrefs()
        )
        val showNext3sButton = videoPrefs.showNext3sButton
        if (showNext3sButton) Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(ApexPalette.BgGlass.copy(alpha = 0.92f))
                .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                .clickable { showUpcomingFrames = true }
                .semantics { contentDescription = "See the next 3 seconds" }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.FastForward, contentDescription = null, tint = ApexPalette.NeonCyan, modifier = Modifier.size(14.dp))
                Text("Next 3s", color = ApexPalette.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        UpcomingFramesPreviewOverlay(
            visible = showUpcomingFrames,
            videoUri = lookaheadVideoUri,
            currentTimeMs = projectTimeMs,
            durationMs = durationMs,
            onSeekTo = onSeekToLookahead,
            onPlayPreviewSnippet = onPlayPreviewSnippet,
            onDismiss = { showUpcomingFrames = false },
            modifier = Modifier.align(Alignment.BottomCenter),
        )

        // Playback time is in the transport row; no filename/time/keyframe HUD covers the media.
        // Keyframe values stay in their editing panel; never cover the video with a debug HUD.
        // Interactive PiP overlay canvas (video / image overlays on the V2
        // track): tap to select, drag to move, pinch to scale/rotate,
        // delete + resize handles on the selection. Replaces the old
        // fixed bottom-end box, which could not be edited at all.
        if (overlayClips.isNotEmpty()) {
            // Overlay canvas = visible video frame (FIT letterbox rect),
            // stage nahi: stage aspect project/export ka ho sakta hai aur
            // overlay video frame se bahar black hisse mein chala jata
            // tha (Prince, 17 Dec 2026). Mask/drawing bhi yahi bounds
            // use karte hain.
            PreviewContentCanvas(mediaAspectRatio ?: compositionAspectRatio, contentCoverMode) {
                PipOverlayCanvas(
                    overlayClips = overlayClips,
                    selectedOverlayClipId = selectedOverlayClipId,
                    currentTimeMs = projectTimeMs,
                    overlayPlayer = overlayPlayer,
                    overlayPlayerClipId = overlayPlayerClipId,
                    overlayIsVideo = overlayIsVideo,
                    onSelectOverlayClip = { onSelectOverlayClip?.invoke(it) },
                    onMoveOverlayClip = { id, dx, dy, persist ->
                        onMoveOverlayClip?.invoke(id, dx, dy, persist)
                    },
                    onScaleOverlayClip = { id, scale, persist ->
                        onScaleOverlayClip?.invoke(id, scale, persist)
                    },
                    onRotateOverlayClip = { id, deltaDeg, persist ->
                        onRotateOverlayClip?.invoke(id, deltaDeg, persist)
                    },
                    onOverlayGestureEnd = { onOverlayGestureEnd?.invoke(it) },
                    onRemoveOverlayClip = { onRemoveOverlayClip?.invoke(it) },
                    onDuplicateOverlayClip = onDuplicateOverlayClip,
                    onUpsertOverlayKeyframe = onUpsertOverlayKeyframe,
                    onFreeTransformOverlayClip = { id, free, persist ->
                        onFreeTransformOverlayClip?.invoke(id, free, persist)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        if (playerError != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.85f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ErrorOutline,
                        contentDescription = "Video Error",
                        tint = ApexPalette.NeonPink,
                        modifier = Modifier.size(36.dp)
                    )
                    Text(
                        text = "Video Load Error",
                        color = ApexPalette.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = playerError,
                        color = ApexPalette.TextSecondary,
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    if (onRetryLoad != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ApexPalette.NeonCyan.copy(alpha = 0.2f))
                                .border(1.dp, ApexPalette.NeonCyan, RoundedCornerShape(8.dp))
                                .clickable { onRetryLoad() }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = "Retry video preview",
                                color = ApexPalette.NeonCyan,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}



internal fun displayedVideoAspect(width: Int, height: Int, pixelAspect: Float, rotationDegrees: Int = 0): Float? {
    val quarterTurn = ((rotationDegrees % 360) + 360) % 360 in setOf(90, 270)
    val codedDisplayAspect = width.toFloat() * pixelAspect / height.toFloat()
    val displayAspect = if (quarterTurn) 1f / codedDisplayAspect else codedDisplayAspect
    return displayAspect.takeIf { width > 0 && height > 0 && pixelAspect > 0f && it.isFinite() }
}

/**
 * Aspect ratio of pixels actually presented by the preview. A dynamic face crop
 * changes Media3's effect output size while Player.videoSize can still describe
 * the decoded source; use the effect's fixed output aspect for overlay clipping.
 */
internal fun previewContentAspect(
    videoWidth: Int,
    videoHeight: Int,
    pixelAspect: Float,
    effectOutputAspect: Float? = null,
    rotationDegrees: Int = 0
): Float? = effectOutputAspect?.takeIf { it.isFinite() && it > 0f }
    ?: displayedVideoAspect(videoWidth, videoHeight, pixelAspect, rotationDegrees)

/** Aspect of the frame emitted by the manual crop shader, not its uncropped input. */
internal fun videoCropOutputAspect(
    videoWidth: Int,
    videoHeight: Int,
    pixelAspect: Float,
    crop: VideoCropSettings?,
    rotationDegrees: Int = 0
): Float? {
    val sourceAspect = displayedVideoAspect(videoWidth, videoHeight, pixelAspect, rotationDegrees) ?: return null
    if (crop == null || crop.isFullFrame) return null
    val safeCrop = crop.sanitized()
    return (sourceAspect * safeCrop.width / safeCrop.height)
        .takeIf { it.isFinite() && it > 0f }
}

internal data class PreviewContentBounds(val left: Float, val top: Float, val right: Float, val bottom: Float)

/** Centered media frame for FIT; COVER fills the viewport because the player zoom-crops it. */
internal fun previewContentBounds(
    viewportWidth: Float,
    viewportHeight: Float,
    mediaAspectRatio: Float?,
    isCoverMode: Boolean
): PreviewContentBounds? {
    if (viewportWidth <= 0f || viewportHeight <= 0f) return null
    val aspect = mediaAspectRatio?.takeIf { it.isFinite() && it > 0f } ?: return null
    if (isCoverMode) return PreviewContentBounds(0f, 0f, viewportWidth, viewportHeight)
    val viewportAspect = viewportWidth / viewportHeight
    return if (viewportAspect > aspect) {
        val width = viewportHeight * aspect
        val left = (viewportWidth - width) / 2f
        PreviewContentBounds(left, 0f, left + width, viewportHeight)
    } else {
        val height = viewportWidth / aspect
        val top = (viewportHeight - height) / 2f
        PreviewContentBounds(0f, top, viewportWidth, top + height)
    }
}

/** Output-frame aspect selected in export settings; the editor chrome stays 16:9. */
internal fun previewCompositionAspect(aspectRatio: String): Float = when (aspectRatio) {
    "9:16" -> 9f / 16f
    "4:5" -> 4f / 5f
    "3:4" -> 3f / 4f
    "1:1" -> 1f
    "4:3" -> 4f / 3f
    "21:9" -> 21f / 9f
    else -> 16f / 9f
}

/**
 * Constrains frame-normalized interactive overlays to the pixels occupied by
 * the source/output frame. FIT letterboxes are excluded; COVER remains full
 * viewport because the player zoom-crops the source to fill it.
 */
@Composable
internal fun PreviewContentCanvas(
    mediaAspectRatio: Float?,
    isCoverMode: Boolean,
    modifier: Modifier = Modifier,
    frameModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier) {
        val density = androidx.compose.ui.platform.LocalDensity.current
        val bounds = previewContentBounds(
            with(density) { maxWidth.toPx() },
            with(density) { maxHeight.toPx() },
            mediaAspectRatio,
            isCoverMode
        )
        if (bounds == null) {
            Box(Modifier.fillMaxSize().then(frameModifier), content = content)
        } else {
            val x = with(density) { bounds.left.toDp() }
            val y = with(density) { bounds.top.toDp() }
            val width = with(density) { (bounds.right - bounds.left).toDp() }
            val height = with(density) { (bounds.bottom - bounds.top).toDp() }
            Box(Modifier.offset(x, y).size(width, height).then(frameModifier), content = content)
        }
    }
}

private fun Modifier.clipToPreviewContent(mediaAspectRatio: Float?, isCoverMode: Boolean): Modifier =
    drawWithContent {
        val bounds = previewContentBounds(size.width, size.height, mediaAspectRatio, isCoverMode)
        if (bounds == null) {
            drawContent()
        } else {
            clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom) { this@drawWithContent.drawContent() }
        }
    }
