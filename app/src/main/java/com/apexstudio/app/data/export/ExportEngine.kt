package com.apexstudio.app.data.export

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.system.Os
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.ScaleAndRotateTransformation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.compose.ui.graphics.toArgb
import com.apexstudio.app.data.ar.ArFaceGlEffect
import com.apexstudio.app.data.ar.ArFilterCatalog
import com.apexstudio.app.data.audio.AudioTrackEnvelopeAudioProcessor
import com.apexstudio.app.data.audio.DenoiseAudioProcessor
import com.apexstudio.app.data.audio.DenoiseSettings
import com.apexstudio.app.data.audio.SharedVideoClipAudioProcessor
import com.apexstudio.app.data.audio.VoiceEffectsAudioProcessor
import com.apexstudio.app.data.effect.TextOverlayGlEffect
import com.apexstudio.app.data.effect.VideoCropGlEffect
import com.apexstudio.app.data.effect.FaceCropGlEffect
import com.apexstudio.app.data.effect.AspectCropTransformation
import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.data.filter.LutFilterGlEffect
import com.apexstudio.app.data.fx.FxGlEffect
import com.apexstudio.app.data.fx.FxPreset
import com.apexstudio.app.data.gl.TransitionEngine
import com.apexstudio.app.data.gl.GlTransitionAdapterEffect
import com.apexstudio.app.data.gl.TransitionGlEffect
import com.apexstudio.app.data.template.TimelineTemplate
import com.apexstudio.app.data.template.TimelineTemplateManager
import com.apexstudio.app.data.color.ColorStudioGrade
import com.apexstudio.app.data.color.hasValidRenderParameters
import com.apexstudio.app.data.color.isProjectColorGradeTarget
import com.apexstudio.app.data.color.toLutTexture
import com.apexstudio.app.domain.model.APEX_WATERMARK_DEFAULT_TEXT
import com.apexstudio.app.domain.model.APEX_WATERMARK_OVERLAY_ID
import com.apexstudio.app.domain.model.ChromaKeySettings
import com.apexstudio.app.domain.model.DenoiseStrength
import com.apexstudio.app.domain.model.hasValidParameters as hasValidChromaParameters
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.resolveMaskAt
import com.apexstudio.app.domain.model.Signature
import com.apexstudio.app.domain.model.SignatureCorner
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoDrawingLayer
import com.apexstudio.app.domain.model.hasValidParameters
import com.apexstudio.app.domain.model.timeline.animationKeyframeTimes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File
/**
 * Production Video Export and Rendering Engine built with AndroidX Media3 Transformer.
 *
 * Core Engineering Highlights:
 * 1. Hardware-Accelerated Encoding:
 *    - Uses [DefaultEncoderFactory] configured with hardware H.264/AVC & H.265/HEVC profiles.
 *    - Adaptive bitrate configuration for 720p, 1080p, and 4K resolutions.
 * 2. High-Resolution 1080p & 4K OOM Prevention:
 *    - Streams uncompressed video frames directly across GPU surface textures (zero CPU byte buffering).
 *    - Prevents OutOfMemoryError (OOM) on large 4K files by delegating frame buffers to hardware decoders/encoders.
 * 3. Guaranteed Audio-Video Sync:
 *    - Employs Media3's [Effects.createExperimentalSpeedChangingEffect] linking audio resamplers and video timestamps.
 *    - Applies frame-accurate [MediaItem.ClippingConfiguration] so audio never drifts from video cuts.
 * 4. Background Processing & Thread Safety:
 *    - Runs fully on [Dispatchers.IO] using Kotlin Coroutines and emits real-time progress via [StateFlow].
 *    - Clean cancellation and lifecycle teardown to prevent black screens, frozen frames, or native leaks.
 */
internal data class OverlayAudioDurationSelection(
    val sources: List<ExportEngine.AudioExportSource>,
    val omittedCount: Int
)

/** Unknown/non-positive duration means no safe preflight cap is available. */
internal fun selectOverlayAudioWithinDuration(
    sources: List<ExportEngine.AudioExportSource>,
    videoDurationMs: Long?
): OverlayAudioDurationSelection {
    val eligible = if (videoDurationMs == null || videoDurationMs <= 0L) sources
    else sources.filter { it.timelinePositionMs < videoDurationMs }
    return OverlayAudioDurationSelection(eligible, sources.size - eligible.size)
}

/** Testable cancellable continuation boundary for a callback-driven Media3 render. */
internal suspend fun awaitCancellableAudioRender(
    start: (onCompleted: () -> Unit, onFailure: (Exception) -> Unit) -> (() -> Unit)
) = suspendCancellableCoroutine<Unit> { continuation ->
    val completed = AtomicBoolean(false)
    val cancelRequested = AtomicBoolean(false)
    val cancelRender = java.util.concurrent.atomic.AtomicReference<(() -> Unit)?>(null)
    val cancelInvoked = AtomicBoolean(false)
    fun cancelOnce() {
        val action = cancelRender.get() ?: return
        if (cancelInvoked.compareAndSet(false, true)) action()
    }
    continuation.invokeOnCancellation {
        if (completed.compareAndSet(false, true)) {
            cancelRequested.set(true)
            cancelOnce()
        }
    }
    if (!continuation.isActive) return@suspendCancellableCoroutine
    try {
        val cancel = start(
            {
                if (completed.compareAndSet(false, true)) continuation.resume(Unit)
            },
            { failure ->
                if (completed.compareAndSet(false, true)) {
                    continuation.resumeWith(Result.failure(failure))
                }
            }
        )
        cancelRender.set(cancel)
        if (cancelRequested.get()) cancelOnce()
    } catch (failure: Exception) {
        if (completed.compareAndSet(false, true)) continuation.resumeWith(Result.failure(failure))
    }
}

@UnstableApi
class ExportEngine(private val context: Context) {

    companion object {
        private const val TAG = "ExportEngine"

        /**
         * Fresh Audio Studio DSP processor (3-band EQ, bass boost, echo, reverb)
         * matching the live preview sink's [VoiceEffectsAudioProcessor], or null
         * when every control is neutral/disabled.
         */
        internal fun voiceEffectsProcessorOrNull(
            config: ExportConfig
        ): androidx.media3.common.audio.AudioProcessor? {
            val settings = VoiceEffectsAudioProcessor.Settings(
                lowEQ = config.lowEQ,
                midEQ = config.midEQ,
                highEQ = config.highEQ,
                reverbEnabled = config.reverbEnabled,
                reverbPreset = config.reverbPreset,
                echoEnabled = config.echoEnabled,
                bassBoostEnabled = config.bassBoostEnabled,
                bassBoostStrength = config.bassBoostStrength,
            )
            if (settings.isEffectivelyOff) return null
            return VoiceEffectsAudioProcessor(settings)
        }

        /**
         * The curve fractions are defined across each source's retained trim,
         * and Media3 reports processor timestamps relative to the clipped item.
         * Keep those bounds together when constructing that item's processors.
         */
        internal fun audioConfigForSource(
            config: ExportConfig,
            source: AudioExportSource
        ): ExportConfig {
            val fallbackSpeed = config.clipSpeed.takeIf { it.isFinite() && it > 0f } ?: 1f
            val sourceSpeed = source.constantSpeedOverride
                ?.takeIf { it.isFinite() && it > 0f }
                ?: fallbackSpeed
            val baseVolume = config.volume.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f
            val sourceGain = source.sourceGain.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f
            return config.copy(
                trimStartMs = source.trimStartMs,
                trimEndMs = source.trimEndMs,
                clipSpeed = sourceSpeed,
                volume = (baseVolume * sourceGain).coerceIn(0f, 2f),
                speedPoints = source.speedPoints,
                denoiseEnabled = source.denoiseEnabled,
                denoiseStrength = source.denoiseStrength,
                voiceIsolateStrength = source.voiceIsolateStrength
            )
        }

        /** Fresh gain processor supporting the mono and stereo source formats. */
        internal fun volumeProcessorFor(
            volume: Float
        ): androidx.media3.common.audio.ChannelMixingAudioProcessor? {
            val gain = volume.takeIf { it.isFinite() }?.coerceIn(0f, 2f) ?: 1f
            if (gain == 1f) return null
            return androidx.media3.common.audio.ChannelMixingAudioProcessor().apply {
                putChannelMixingMatrix(
                    androidx.media3.common.audio.ChannelMixingMatrix(
                        1, 1, floatArrayOf(gain)
                    )
                )
                putChannelMixingMatrix(
                    androidx.media3.common.audio.ChannelMixingMatrix(
                        2, 2, floatArrayOf(gain, 0f, 0f, gain)
                    )
                )
            }
        }
    }

    private val _exportState = MutableStateFlow(ExportProgressState())
    val exportState: StateFlow<ExportProgressState> = _exportState

    private var transformer: Transformer? = null
    private var progressJob: Job? = null
    /** Work before Transformer.start(), so Cancel also stops slow preflight/setup. */
    private var exportPreparationJob: Job? = null
    private var postMixJob: Job? = null
    private var overlayAudioTransformer: Transformer? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private val projectRunLock = Any()
    private var projectRun: ProjectExportRun? = null
    private var projectExportJob: Job? = null

    /** Invalidates queued callbacks/errors from a cancelled or replaced export. */
    @Volatile private var nonProjectRun: Any? = null

    private data class ProjectExportRun(
        val cancelled: AtomicBoolean = AtomicBoolean(false),
        val lastProgress: java.util.concurrent.atomic.AtomicReference<Float> =
            java.util.concurrent.atomic.AtomicReference(0f)
    )

    data class ExportProgressState(
        val isExporting: Boolean = false,
        val progress: Float = 0f,
        val stage: ExportProgressStage? = null,
        val outputUri: String? = null,
        val error: String? = null,
        val warning: String? = null,
        val actualExportSummary: ActualExportSummary? = null
    )

    data class ExportConfig(
        val resolution: String = "1080p",
        val fps: Int = 60,
        val quality: String = "high",
        // Pro Phase 1: aspect ratio + bitrate controls
        val aspectRatio: String = "16:9", // "16:9" | "9:16" | "1:1"
        /** Explicit photo canvas is already baked into the source frames. */
        val preserveInputAspectRatio: Boolean = false,
        /** Selected main-video placement inside the fixed output composition frame. */
        val videoFitMode: com.apexstudio.app.domain.model.VideoFitMode =
            com.apexstudio.app.domain.model.VideoFitMode.COVER,
        val bitrateMbps: Int = 0, // 0 = auto (resolution-based default)
        /** Output MIME selected by the device capability gate; defaults to AVC for legacy exports. */
        val videoMimeType: String = MimeTypes.VIDEO_H264,
        /** Exact hardware encoder name validated for an 8K/HDR/Dolby Vision request; null keeps Media3's normal selection. */
        val videoEncoderName: String? = null,
        /** Explicit output dynamic range target; defaults to SDR for legacy behavior. */
        val hdrOutputMode: com.apexstudio.app.domain.model.HdrOutputMode =
            com.apexstudio.app.domain.model.HdrOutputMode.SDR,
        /** True only for the still-image-to-video export route, which is capped at 4K. */
        val isPhotoExport: Boolean = false,
        val filterPreset: FilterPreset? = null,
        val filterIntensity: Float = 1f,
        /** Per-clip GPU filter recipe; currently Viral Punch (SDR Look) is export-supported. */
        val gpuFilterConfig: com.apexstudio.app.data.filter.GpuFilterConfig =
            com.apexstudio.app.data.filter.GpuFilterConfig(),
        /** Per-clip beauty settings for selected-clip export; rendered by BeautyGlEffect. */
        val beauty: com.apexstudio.app.domain.model.BeautySettings =
            com.apexstudio.app.domain.model.BeautySettings(),
        /** Source clip id used for the beauty face-geometry cache lookup. */
        val beautySourceClipId: String? = null,
        /** Per-clip stabilization settings for selected-clip export; rendered by StabilizationGlEffect. */
        val stabilization: com.apexstudio.app.domain.model.StabilizationSettings =
            com.apexstudio.app.domain.model.StabilizationSettings(),
        /** Source clip id used for the stabilization track cache lookup. */
        val stabilizationSourceClipId: String? = null,
        val adjustments: com.apexstudio.app.domain.model.VideoAdjustments = com.apexstudio.app.domain.model.VideoAdjustments(),
        /** Fixed non-AI effect; resolved by the same catalog/shader as the video decoder preview. */
        val projectVideoEffectId: String? = null,
        /** Ranged, absolute-source-time visual effects for selected-clip export. */
        val workspaceEffects: List<com.apexstudio.app.domain.model.WorkspaceEffect> = emptyList(),
        // Preferred per-clip crop source. The legacy editor-state cropRect
        // remains a fallback for older callers/projects.
        val videoCrop: com.apexstudio.app.domain.model.VideoCropSettings? = null,
        /** Per-clip chroma key pass; null/disabled preserves the source. */
        val chromaKeySettings: ChromaKeySettings? = null,
        val faceCropConfig: com.apexstudio.app.data.effect.FaceCropRenderConfig? = null,
        val cropRect: com.apexstudio.app.presentation.state.CropRect? = null,
        val clipSpeed: Float = 1f,
        // Variable speed curve (PR-E): when non-empty, the export
        // follows the curve instead of the constant [clipSpeed].
        // Points are fractions 0..1 across the TRIMMED clip span
        // (see SpeedCurveMath). Empty = constant [clipSpeed].
        val speedPoints: List<com.apexstudio.app.domain.model.SpeedPoint> = emptyList(),
        val keyframes: com.apexstudio.app.domain.model.KeyframeTrack =
            com.apexstudio.app.domain.model.KeyframeTrack(),
        val fxPreset: FxPreset? = null,
        /** Requested on-demand profile ID; resolved against the installed pack digest before rendering. */
        val downloadedFxEffectId: String? = null,
        /** Optional profile snapshot; the exporter revalidates it before use. */
        val downloadedFxEffect: com.apexstudio.app.data.fx.DownloadedFxEffect? = null,
        /** 1632-library effect id; resolved from the bundled manifest. */
        val packFxEffectId: String? = null,
        /** AE Laghari Pack effect id; resolved against AeLaghariPack. */
        val aeFxEffectId: String? = null,
        val fxIntensity: Float = 1f,
        val fxSpeed: Float = 1f,
        // AR Face filter (previewed via ArFaceFilterOverlay): the graded
        // look is baked by ArFaceGlEffect; festival banner text is baked
        // as a caption overlay (see buildArGreetingOverlay).
        val arFilterId: String? = null,
        val arFilterIntensity: Float = 0f,
        val arFilterCustomText: String = "",
        val transitionType: TransitionEngine.Companion.TransitionType? = null,
        /**
         * Phase 4: gl-transitions shader id (without the `glpro_` prefix).
         * Takes precedence over [transitionType] when non-null.
         */
        val transitionGlId: String? = null,
        val transitionDurationMs: Long = 500L,
        /** Adjacent main-track transitions for whole-project composition. */
        val clipTransitions: List<com.apexstudio.app.domain.model.ClipTransition> = emptyList(),
        val textOverlays: List<TextOverlay> = emptyList(),
        /** Project branding is appended after every other visual composition layer. */
        val signature: Signature? = null,
        /** ApexStudio corner watermark for this export; see ExportSettings.apexWatermarkEnabled. */
        val apexWatermarkEnabled: Boolean = false,
        /** User watermark from the Watermark tool; baked into every export frame when enabled. */
        val watermark: com.apexstudio.app.domain.model.WatermarkSettings =
            com.apexstudio.app.domain.model.WatermarkSettings(),
        /** Active artwork layers for selected-clip export; callers filter to global + selected clip. */
        val videoDrawings: List<VideoDrawingLayer> = emptyList(),
        /** Source clip id used by VideoDrawingRenderer to include matching clip-specific layers. */
        val videoDrawingClipId: String? = null,
        val stickers: List<com.apexstudio.app.domain.model.StickerOverlay> = emptyList(),
        val rotationAngle: Float = 0f,
        val isFlippedHorizontal: Boolean = false,
        val isFlippedVertical: Boolean = false,
        val trimStartMs: Long = 0L,
        val trimEndMs: Long = 0L,
        val pitchSemitones: Float = 0f,
        val volume: Float = 1f,
        /** Global mixer gain, separate from clip volume when typed audio is animated. */
        val globalAudioVolume: Float? = null,
        // Clean Voice (per-clip voice noise cleanup): when true, the
        // export runs the same DenoiseAudioProcessor the preview uses
        // (first in the audio chain, so it sees the original audio).
        // The engine is classical spectral gating, NOT RNNoise — see
        // SpectralDenoiser's KDoc for the honest reasoning.
        val denoiseEnabled: Boolean = false,
        val denoiseStrength: DenoiseStrength = DenoiseStrength.MEDIUM,
        /** Isolate Voice strength 0..1; when > 0 the export runs voice isolation. */
        val voiceIsolateStrength: Float = 0f,
        val lowEQ: Short = 0,
        val midEQ: Short = 0,
        val highEQ: Short = 0,
        val reverbEnabled: Boolean = false,
        val reverbPreset: Short = 0,
        val echoEnabled: Boolean = false,
        val bassBoostEnabled: Boolean = false,
        val bassBoostStrength: Short = 0,
        // Picture-in-Picture overlays: composited in the export to match preview.
        val pipOverlays: List<PipOverlayConfig> = emptyList(),
        // Shape mask (Mask tool) on the main clip. Null = no mask.
        val mask: com.apexstudio.app.domain.model.VideoMask? = null,
        // Pin & Sway pins on the main clip (selected-clip export; the
        // whole-project path reads them from each clip directly).
        val pinSway: com.apexstudio.app.domain.model.PinSwaySettings? = null,
        val cameraTracking: com.apexstudio.app.domain.model.CameraTrackingSettings? = null,
        val sliceReveal: com.apexstudio.app.domain.model.SliceRevealSettings? = null,
        // Timeline music: unmuted extra audio tracks are decoded and mixed over
        // the exported audio after the Transformer pass (see MusicExportMixer),
        // so added music is actually audible in the exported video. Empty = no-op.
        val musicMixTracks: List<com.apexstudio.app.domain.model.AudioTrack> = emptyList(),
        // Magic Studio GPU enhancement (Real HDR, pixel-to-pixel denoise, HD sharpen)
        val magicConfig: com.apexstudio.app.data.magic.MagicEnhanceConfig =
            com.apexstudio.app.data.magic.MagicEnhanceConfig(),
        // Timeline audio overlays are prepared by Media3, then mixed into the completed video.
        val overlayAudioSources: List<AudioExportSource> = emptyList(),
        /** Project-global start of this clip; keyframes are stored in this clock. */
        val keyframeTimelineStartMs: Long = 0L,
        /** Canonical typed keyframe source for a selected clip export. */
        val sharedVideoClip: com.apexstudio.app.domain.model.timeline.VideoClip? = null,
        /** Canonical typed video clips used by whole-project export, keyed by clip id. */
        val sharedVideoClips: Map<String, com.apexstudio.app.domain.model.timeline.VideoClip> = emptyMap(),
        /** Optional Color Studio project grade. Applied to every eligible composed main-track clip. */
        val colorStudioGrade: ColorStudioGrade? = null,
        /** Selected-clip export must explicitly confirm its source is a main-track video. */
        val isProjectColorGradeTarget: Boolean = false,
        /** Adjustment layers for whole-project segment-split export (PR-B); empty = exact legacy path. */
        val adjustmentLayers: List<com.apexstudio.app.domain.model.AdjustmentLayerClip> = emptyList(),
        /** Ids of adjustment layers hidden in the editor (bypassed, matching preview). */
        val hiddenAdjustmentLayers: Set<String> = emptySet(),
        /**
         * Ultra Smooth HDR export: at 60 fps the encoder keeps distinct
         * source frames (no repeat-fill) so the CFR normalizer can create
         * the in-between frames by deterministic frame blending
         * (minterpolate mi_mode=blend, not AI/optical flow). Standard SDR
         * output; never HDR10 signalling.
         */
        val ultraSmooth: Boolean = false,
        /** Whole-project timeline duration; export extends to it when the
         *  music/overlay tail runs past the main track. 0 = main track only. */
        val timelineDurationMs: Long = 0L
    )

    /**
     * Configuration for one Picture-in-Picture overlay in the export.
     * The overlay video is composited over the main video at [offsetMs] on the
     * export timeline, centred at ([centerX], [centerY]) — normalised 0..1,
     * x from the left, y from the top — with width [widthFraction] of the
     * output width, a 16:9 box, and [rotationDeg] clockwise rotation.
     *
     * These mirror MediaClip's pipX/pipY/pipScale/pipRotationDeg exactly, so
     * the export renders what the preview canvas showed (WYSIWYG). The old
     * fixed bottom-end corner equals centerX = 0.85, centerY = 0.85.
     */
    data class PipOverlayConfig(
        val uri: String,
        val offsetMs: Long = 0L,
        val trimStartMs: Long = 0L,
        val trimEndMs: Long = Long.MAX_VALUE,
        val speedPoints: List<com.apexstudio.app.domain.model.SpeedPoint> = emptyList(),
        val widthFraction: Float = 0.25f,
        val centerX: Float = 0.85f,
        val centerY: Float = 0.85f,
        val rotationDeg: Float = 0f,
        val opacity: Float = 1f,
        // Shape mask (Mask tool) on this overlay clip. Null = no mask.
        val mask: com.apexstudio.app.domain.model.VideoMask? = null,
        // Overlay properties (properties panel) + intrinsic aspect +
        // keyframes. The effect resolves keyframes per frame, so the
        // exported overlay animates exactly like the preview. Opacity
        // here is the BASE opacity — the effect multiplies the
        // keyframe-interpolated opacity per frame (it must NOT be
        // pre-multiplied by the keyframe at the overlay start, which
        // would freeze the animation at its first value).
        val aspect: Float = 16f / 9f,
        val blendMode: Int = 0,
        val blendStrength: Float = 1f,
        val borderWidth: Float = 0f,
        val borderColor: Int = 0xFFFFFFFF.toInt(),
        val shadow: Float = 0f,
        val flipH: Boolean = false,
        val flipV: Boolean = false,
        val keyframes: List<com.apexstudio.app.domain.model.Keyframe> = emptyList(),
        // Per-overlay source crop; affects only the PiP texture, not its canvas geometry.
        val videoCrop: com.apexstudio.app.domain.model.VideoCropSettings = com.apexstudio.app.domain.model.VideoCropSettings(),
        // Per-clip grade + fixed-preset clip animation (Prince, 10 Dec
        // 2026), resolved from the overlay clip by OverlayGrade /
        // ClipAnimationSampling — the same values the preview applies.
        // Previously this snapshot dropped them, so overlay filters,
        // effects and animations never reached the export.
        val lutPreset: com.apexstudio.app.data.filter.FilterPreset? = null,
        val lutIntensity: Float = 0f,
        val gradeMatrix: FloatArray? = null,
        val clipAnimation: com.apexstudio.app.domain.model.ClipAnimationSettings? = null,
        val spanMs: Long = 0L,
        // A still overlay's photo edits, applied to the decoded bitmap
        // in the effect (the preview applies them via
        // PhotoClipPreview/PhotoEditRenderer; the export used to decode
        // the RAW image and drop them).
        val photoEdit: com.apexstudio.app.domain.model.PhotoEditSettings? = null
    )

    /**
     * One audio source for [startAudioExport], including its source trim and
     * placement on the standalone export timeline (both in ms).
     */
    data class AudioExportSource(
        val uri: String,
        val trimStartMs: Long = 0L,
        val trimEndMs: Long = 0L,
        val timelinePositionMs: Long = 0L,
        // Variable speed curve for THIS source (PR-E). Empty = use the
        // source constant override, or config.clipSpeed for legacy callers.
        val speedPoints: List<com.apexstudio.app.domain.model.SpeedPoint> = emptyList(),
        // Constant speed for this source; null preserves legacy callers'
        // config.clipSpeed fallback. A valid per-source curve takes precedence.
        val constantSpeedOverride: Float? = null,
        // Per-source gain, composed with the export's global volume.
        val sourceGain: Float = 1f,
        // Clean Voice for THIS source (per-clip). Extra audio tracks
        // (music / voiceover) leave this off — the toggle is per
        // video clip, and music must never be noise-gated.
        val denoiseEnabled: Boolean = false,
        val denoiseStrength: DenoiseStrength = DenoiseStrength.MEDIUM,
        /** Isolate Voice strength for THIS source (per-clip), 0 = off. */
        val voiceIsolateStrength: Float = 0f,
        // Standalone tracks apply absolute scalar/keyframed volume and fades
        // after pitch/speed processing; do not also put their scalar in sourceGain.
        val trackVolume: Float? = null,
        val trackFadeInMs: Long = 0L,
        val trackFadeOutMs: Long = 0L,
        val trackVolumeKeyframes: List<com.apexstudio.app.domain.model.VolumeKeyframe> = emptyList()
    )

    /**
     * Exports a deliberately limited, sequential V1 video-only project.
     * Unsupported content is rejected before a Transformer is created; clips
     * are never filtered out or silently rendered without their edits.
     */
    fun startProjectExport(
        clips: List<MediaClip>,
        config: ExportConfig,
        outputFileName: String = "apex_studio_project_${System.currentTimeMillis()}.mp4",
        outputDirectory: File? = null
    ) {
        val run = ProjectExportRun()
        synchronized(projectRunLock) {
            if (projectRun != null || _exportState.value.isExporting || transformer != null ||
                overlayAudioTransformer != null || postMixJob?.isActive == true
            ) {
                Log.w(TAG, "Project export refused because another export is active")
                return
            }
            val capabilityFailure = Export8kCapability.configFailure(context, config)
                ?: DolbyVisionCapability.configFailure(config)
            if (capabilityFailure != null) {
                _exportState.value = ExportProgressState(error = capabilityFailure)
                return
            }
            val reason = projectCompositionUnsupportedReason(clips, config)
            if (reason != null) {
                _exportState.value = ExportProgressState(error = reason)
                return
            }
            projectRun = run
            _exportState.value = ExportProgressState(
                isExporting = true, progress = 0f, stage = ExportProgressStage.PREPARING
            )
            projectExportJob = CoroutineScope(Dispatchers.IO).launch {
                var partialFile: File? = null
                var mixedFile: File? = null
                val diagnostics = ExportDiagnosticTrace(emit = { Log.i(TAG, it) })
                val projectPreparationContext = currentCoroutineContext()
                try {
                    diagnostics.phase(ExportProgressStage.PREPARING.diagnosticName)
                    diagnostics.stage("project_preparation_started", "clips=${clips.size}")
                    publishProjectProgress(run, 0.01f)
                    // Beauty: resolve face geometry once per beauty-enabled
                    // clip (one representative frame each) before the
                    // composition effect lists are built. prepare() is a
                    // suspend function called directly in this coroutine —
                    // it is awaited sequentially here, NOT launched — so the
                    // cache is populated before any effect list reads it.
                    // Any failure degrades to no beauty node for that clip.
                    for (beautyClip in clips) {
                        if (beautyClip.gpuFilterConfig.beauty.isDefault &&
                            config.arFilterId != "ar_sunglasses" &&
                            !com.apexstudio.app.data.ar.AiArEffectsRegistry
                                .isPackEffectId(config.arFilterId)) continue
                        if (com.apexstudio.app.data.ar.BeautyFaceCache
                                .isPrepared(beautyClip.id, beautyClip.uri)
                        ) continue
                        val beautySpanMs = (beautyClip.trimEndMs - beautyClip.trimStartMs)
                            .takeIf { it > 0L } ?: 0L
                        com.apexstudio.app.data.ar.BeautyFaceCache.prepare(
                            beautyClip.id, beautyClip.uri
                        ) {
                            val playableUri = com.apexstudio.app.data.media.MediaUriResolver
                                .resolvePlayableUri(context, beautyClip.uri).toString()
                            com.apexstudio.app.data.frame.AndroidFreezeFrameDecoder(context)
                                .decode(playableUri, beautyClip.trimStartMs + beautySpanMs / 2L)
                        }
                    }
                    // Stabilization: run analysis for every
                    // stabilization-enabled clip before effect lists are
                    // built (awaited sequentially in this coroutine,
                    // like beauty above). Unlike beauty, stabilization
                    // FAILS CLOSED: an enabled clip whose analysis
                    // produced no usable track stops the export rather
                    // than silently exporting unstabilized footage.
                    // SOFTWARE mode analyzes frames, so it works on
                    // videos without gyro data (Prince, 19 Dec 2026).
                    for (stabClip in clips) {
                        if (!stabClip.stabilization.enabled) continue
                        if (stabClip.stabilization.mode ==
                            com.apexstudio.app.domain.model.StabilizationMode.SOFTWARE
                        ) {
                            com.apexstudio.app.data.stabilization.StabilizationCache
                                .prepareSoftware(stabClip.id, stabClip.uri) {
                                    com.apexstudio.app.data.stabilization
                                        .AndroidSoftwareStabilization.analyzePath(
                                            context, stabClip.uri,
                                            stabClip.trimStartMs, stabClip.trimEndMs
                                        )
                                }
                            if (com.apexstudio.app.data.stabilization.StabilizationCache
                                    .softwareAvailability(stabClip.id, stabClip.uri) !=
                                com.apexstudio.app.data.stabilization
                                    .StabilizationAvailability.AVAILABLE
                            ) {
                                throw IllegalStateException(
                                    "Software stabilization is enabled on '${stabClip.name}' " +
                                        "but frame analysis failed; disable stabilization " +
                                        "on that clip to export."
                                )
                            }
                        } else {
                            com.apexstudio.app.data.stabilization.StabilizationCache.prepare(
                                stabClip.id, stabClip.uri
                            ) {
                                com.apexstudio.app.data.stabilization.AndroidStabilizationSource
                                    .open(context, stabClip.uri)
                            }
                            if (com.apexstudio.app.data.stabilization.StabilizationCache
                                    .availability(stabClip.id, stabClip.uri) !=
                                com.apexstudio.app.data.stabilization.StabilizationAvailability.AVAILABLE
                            ) {
                                throw IllegalStateException(
                                    "Stabilization is enabled on '${stabClip.name}' but the video has " +
                                        "no usable gyro data; enable software stabilization " +
                                        "on that clip or disable stabilization to export."
                                )
                            }
                        }
                    }
                    val verifiedDownloadedFxEffect =
                        com.apexstudio.app.data.fx.DownloadedEffectRepository.resolveVerifiedForRender(
                            config.downloadedFxEffectId,
                            config.downloadedFxEffect
                        )
                    val packFxEffect = config.packFxEffectId?.let { packId ->
                        com.apexstudio.app.data.effects.PackEffectsRegistry
                            .byId(context, packId)
                            ?: throw IllegalStateException(
                                "Selected library effect is unavailable; " +
                                    "export stopped rather than dropping the edit."
                            )
                    }
                    val aeFxEffect = config.aeFxEffectId?.let { aeId ->
                        com.apexstudio.app.data.aelaghari.AeLaghariPack.find(aeId)
                            ?: throw IllegalStateException(
                                "Selected AE Laghari effect is unavailable; " +
                                    "export stopped rather than dropping the edit."
                            )
                    }
                    // Default destination is the user-visible exports
                    // folder; compound-clip nesting passes its own
                    // app-private directory (filesDir/projects/<id>/nested)
                    // so the intermediate render is published there with
                    // the same temp-file + atomic-rename discipline.
                    val outputDir = outputDirectory
                        ?: File(context.getExternalFilesDir(null), "ApexStudio_Exports")
                    if (!outputDir.exists() && !outputDir.mkdirs()) {
                        throw IllegalStateException("Cannot create project export directory")
                    }
                    val destination = File(outputDir, outputFileName).canonicalFile
                    if (destination.parentFile != outputDir.canonicalFile) {
                        throw IllegalArgumentException("Project export filename must not contain a path")
                    }
                    val partial = File.createTempFile("apex_project_", ".mp4", outputDir)
                    partialFile = partial
                    if (!partial.delete()) throw IllegalStateException("Cannot prepare project export output")

                    val plan = ProjectTransitionTimeline.build(clips, config.clipTransitions)
                    if (plan.entries.size != clips.size || plan.durationMs <= 0L) {
                        throw IllegalStateException("Project composition could not include every video clip")
                    }
                    // Export poori timeline ka: music/overlay tail main
                    // track se aage ho to output wahi tak jayega (23s
                    // timeline ka 15s export wala bug).
                    val targetDurationMs = maxOf(plan.durationMs, config.timelineDurationMs)
                    val (outputWidth, outputHeight) =
                        com.apexstudio.app.data.effect.AspectCropTransformation.targetSizeFor(
                            config.resolution, config.aspectRatio
                        )
                    val allProjectStickerEffects = if (config.stickers.isEmpty()) {
                        emptyList()
                    } else {
                        projectStickerExportEffects(
                            context,
                            config.stickers,
                            outputWidth.toFloat() / outputHeight
                        )
                    }
                    // A lone clip beginning at project time zero has the same item and project
                    // clock. Keep that safe case on Media3's direct-item path so adding a
                    // project sticker does not switch the source video to a different
                    // composition render graph. Multi-clip, offset, or transition projects
                    // still composite project stickers after assembly.
                    val inlineProjectStickers = allProjectStickerEffects.isNotEmpty() &&
                        plan.entries.size == 1 &&
                        plan.entries.single().timelineStartMs == 0L &&
                        plan.transitions.isEmpty()
                    val inlineProjectStickerEffects = if (inlineProjectStickers) {
                        allProjectStickerEffects
                    } else emptyList()
                    val compositionProjectStickerEffects = if (inlineProjectStickers) {
                        emptyList()
                    } else allProjectStickerEffects
                    // ApexStudio PNG watermark (Settings > Watermark) is baked once at
                    // composition level so it overlays the whole project timeline without
                    // repeating in each clip's effect chain. Link-share sets
                    // apexWatermarkEnabled=false for that export only; a manual off in
                    // Settings disables watermark.enabled for good.
                    val activeWatermark = config.watermark.sanitized()
                    val projectWatermarkEffects = if (
                        config.apexWatermarkEnabled && activeWatermark.enabled &&
                        activeWatermark.presetId != com.apexstudio.app.domain.model.WATERMARK_NONE_ID
                    ) {
                        buildUserWatermarkExportEffects(
                            activeWatermark, outputWidth.toFloat() / outputHeight
                        )
                    } else emptyList()
                    // Keep a simple one-clip project with no transitions on Media3's direct-item
                    // path so its source presentation timestamps stay intact. The watermark is
                    // applied exactly once: inline on that item, or at composition level otherwise.
                    val inlineProjectWatermark = projectWatermarkEffects.isNotEmpty() &&
                        plan.entries.size == 1 &&
                        !plan.entries.single().clip.isFreezeFrame &&
                        plan.entries.single().timelineStartMs == 0L &&
                        plan.transitions.isEmpty() &&
                        compositionProjectStickerEffects.isEmpty()
                    val inlineProjectWatermarkEffects = if (inlineProjectWatermark) {
                        projectWatermarkEffects
                    } else emptyList()
                    val compositionProjectEffects = compositionProjectStickerEffects +
                        if (inlineProjectWatermark) emptyList() else projectWatermarkEffects
                    val sourceFormatsByUri = mutableMapOf<String, SourceVideoFormatAudit>()
                    fun sourceFormatFor(uri: String, clipId: String): SourceVideoFormatAudit =
                        sourceFormatsByUri.getOrPut(uri) {
                            try {
                                inspectSourceVideoFormat(context, uri)
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                diagnostics.stage(
                                    "project_source_video_format_unavailable",
                                    "clipId=$clipId failure=${failure.javaClass.simpleName}"
                                )
                                SourceVideoFormatAudit(null, null, null)
                            }
                        }
                    val sourceCadencesByUri = mutableMapOf<String, SourceFrameCadenceAudit>()
                    fun sourceCadenceFor(uri: String, clipId: String, reportedFps: Float?): SourceFrameCadenceAudit =
                        sourceCadencesByUri.getOrPut(uri) {
                            try {
                                inspectSourceFrameCadence(context, uri, reportedFps) {
                                    projectPreparationContext.ensureActive()
                                }.also { audit ->
                                    diagnostics.stage("project_source_frame_cadence", "clipId=$clipId ${audit.diagnosticSummary()}")
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                diagnostics.stage(
                                    "project_source_frame_cadence_unavailable",
                                    "clipId=$clipId failure=${failure.javaClass.simpleName}"
                                )
                                SourceFrameCadenceAudit(0, null, null, null)
                            }
                        }
                    var hasProjectVideoSource = false
                    var allProjectVideoSourcesVerifiedCfr = true
                    var allProjectVideoSourcesMatchRequestedCfr = true
                    var projectCfrSourceRepeatIntervalUs: Long? = null
                    // PR-B: with active adjustment layers, split each plan entry at the
                    // layer boundaries; each fragment carries the grade stack that is
                    // constant across it. Without layers this is one fragment per
                    // entry, identical to the legacy plan.
                    val adjustmentProject = adjustmentProjectFromConfig(config, plan.durationMs)
                    val hasAdjustmentLayers =
                        com.apexstudio.app.domain.color.AdjustmentStackResolver.hasActiveLayers(adjustmentProject)
                    val exportSegments = if (hasAdjustmentLayers) {
                        ProjectAdjustmentSegments.split(plan, adjustmentProject)
                    } else {
                        plan.entries.map { entry ->
                            ProjectAdjustmentSegment(
                                entry, entry.timelineStartMs, entry.timelineEndMs,
                                entry.sourceStartMs, entry.sourceEndMs
                            )
                        }
                    }
                    val items = exportSegments.map { segment ->
                        val entry = segment.entry
                        val clip = entry.clip
                        if (clip.isFreezeFrame) {
                            // Held still: an image item with an explicit
                            // duration, framed by the same output-size
                            // transform as video items so the sequence has
                            // one resolution. No audio — the frozen span is
                            // silent, exactly as in the preview.
                            val imageItem = MediaItem.Builder()
                                .setUri(Uri.parse(clip.uri))
                                .setImageDurationMs(entry.durationMs)
                                .build()
                            return@map EditedMediaItem.Builder(imageItem)
                                .setEffects(
                                    Effects(
                                        emptyList(),
                                        listOf(
                                            projectItemOutputSizeTransformation(
                                                clip, outputWidth, outputHeight
                                            )
                                        )
                                    )
                                )
                                .build()
                        }
                        val itemConfig = config.copy(
                            trimStartMs = segment.sourceStartMs,
                            trimEndMs = segment.sourceEndMs,
                            keyframeTimelineStartMs = segment.timelineStartMs,
                            clipSpeed = clip.speedMultiplier,
                            speedPoints = clip.speedPoints,
                            keyframes = clip.keyframes,
                            sharedVideoClip = config.sharedVideoClips[clip.id],
                            volume = (config.volume * clip.volume).coerceIn(0f, 2f),
                            denoiseEnabled = config.denoiseEnabled || clip.denoiseEnabled,
                            denoiseStrength = if (clip.denoiseEnabled) clip.denoiseStrength else config.denoiseStrength,
                            voiceIsolateStrength = if (clip.voiceIsolateStrength > 0f) clip.voiceIsolateStrength else config.voiceIsolateStrength
                        )
                        val speedPair = buildSpeedProvider(
                            itemConfig,
                            speedCurveTrimStartMs = entry.sourceStartMs,
                            speedCurveTrimEndMs = entry.sourceEndMs,
                            speedCurveOffsetMs = segment.sourceStartMs - entry.sourceStartMs
                        )?.let {
                            Effects.createExperimentalSpeedChangingEffect(it)
                        }
                        val sourceFormat = sourceFormatFor(clip.uri, clip.id)
                        val cadenceAdjustment = sourceFrameRateAdjustment(
                            sourceFrameRate = sourceFormat.reportedFps,
                            requestedFps = config.fps,
                            constantSpeed = itemConfig.clipSpeed,
                            speedPoints = itemConfig.speedPoints,
                            speedEffectApplied = speedPair != null
                        )
                        val sourceCadence = if (
                            clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO &&
                            (shouldInspectSourceCadenceForCfrNormalization(
                                sourceFormat.reportedFps, config.fps, speedPair != null
                            ) || shouldInspectSourceCadenceForRepeatInterval(
                                sourceFormat.reportedFps, config.fps, speedPair != null
                            ))
                        ) {
                            sourceCadenceFor(clip.uri, clip.id, sourceFormat.reportedFps)
                        } else null
                        val sourceRepeatIntervalUs = if (
                            clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO
                        ) {
                            verifiedCfrSourceRepeatIntervalUs(
                                sourceFormat.reportedFps, sourceCadence, config.fps, speedPair != null
                            )
                        } else null
                        val verifiedCfr = clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO &&
                            isVerifiedFasterCfrSource(
                                sourceFormat.reportedFps, sourceCadence, config.fps, speedPair != null
                            )
                        val shouldDropSourceFrames = if (
                            clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO
                        ) {
                            shouldDropSourceFramesWithCadenceProof(
                                cadenceAdjustment,
                                sourceFormat.reportedFps,
                                sourceCadence,
                                config.fps,
                                speedEffectApplied = speedPair != null
                            )
                        } else cadenceAdjustment.dropSourceFrames
                        if (clip.type == com.apexstudio.app.domain.model.ClipType.VIDEO) {
                            hasProjectVideoSource = true
                            if (!verifiedCfr) allProjectVideoSourcesVerifiedCfr = false
                            if (sourceRepeatIntervalUs == null) {
                                allProjectVideoSourcesMatchRequestedCfr = false
                            } else if (projectCfrSourceRepeatIntervalUs == null) {
                                projectCfrSourceRepeatIntervalUs = sourceRepeatIntervalUs
                            } else if (projectCfrSourceRepeatIntervalUs != sourceRepeatIntervalUs) {
                                allProjectVideoSourcesMatchRequestedCfr = false
                            }
                        }
                        val keyframeClock = keyframeClockFor(itemConfig)
                        val sharedAnimation = itemConfig.sharedVideoClip
                        val videoEffects = buildList<androidx.media3.common.Effect> {
                            clip.faceCropTrack?.let { track ->
                                add(FaceCropGlEffect.forExport(
                                    com.apexstudio.app.data.effect.FaceCropRenderConfig(
                                        track = track,
                                        trimStartMs = segment.sourceStartMs,
                                        trimEndMs = segment.sourceEndMs
                                    ).exportConfig()
                                ))
                            }
                            clip.videoCrop.takeUnless { it.isFullFrame }
                                ?.let { com.apexstudio.app.data.effect.VideoCropGlEffect.fromSettings(it) }
                                ?.let { add(it) }
                            com.apexstudio.app.data.effect.ChromaKeyGlEffect.fromSettings(clip.chromaKeySettings)
                                ?.let { add(it) }
                            com.apexstudio.app.data.template.ProjectVideoPresets.colorEffect(clip.projectVideoEffectId)
                                ?.let { add(it) }
                            addAll(com.apexstudio.app.data.effect.WorkspaceEffectGlEffect.createEffects(
                                clip.workspaceEffects,
                                segment.sourceStartMs,
                                sharedAnimation?.takeIf { it.effectIntensityKeyframes.isNotEmpty() }?.let { typed ->
                                    { compositionTimeUs ->
                                        val projectMs = keyframeClock.projectTimeMs(
                                            com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                                compositionTimeUs, segment.timelineStartMs
                                            )
                                        )
                                        typed.effectIntensityAt(projectMs)
                                    }
                                }
                            ))
                            add(projectItemOutputSizeTransformation(clip, outputWidth, outputHeight))
                            // Per-clip GPU filter/LUT state is intentionally resolved inside
                            // this item's effect graph. A default config contributes no stage;
                            // another clip's state can therefore never bleed into this item.
                            if (!clip.gpuFilterConfig.isDefault) {
                                clip.gpuFilterConfig.filterPresetId
                                    ?.let { com.apexstudio.app.data.filter.FilterManifest.presetById(it) }
                                    ?.let { preset ->
                                        add(LutFilterGlEffect(
                                            context,
                                            preset,
                                            clip.gpuFilterConfig.filterIntensity,
                                            // Filter animations (Wave 4 D): same
                                            // ratio formula + keyframe sampling
                                            // as preview (EditorScreen), feeding
                                            // the same uIntensity uniform.
                                            presentationTimeIntensityProvider = sharedAnimation?.let { typed ->
                                                { compositionTimeUs ->
                                                    val projectMs = keyframeClock.projectTimeMs(
                                                        com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                                            compositionTimeUs, segment.timelineStartMs
                                                        )
                                                    )
                                                    com.apexstudio.app.data.animation.FilterAnimationTemplates.effectiveGpuFilterIntensity(
                                                        gpuBase = clip.gpuFilterConfig.filterIntensity,
                                                        clipBase = typed.filterIntensity,
                                                        absoluteAt = typed.filterIntensityAt(projectMs),
                                                        hasKeyframes = typed.filterKeyframes.isNotEmpty()
                                                    )
                                                }
                                            }
                                        ))
                                    }
                                val perClipAdjustments = clip.gpuFilterConfig.toProjectExportAdjustments()
                                if (!perClipAdjustments.isDefault) {
                                    add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(perClipAdjustments))
                                }
                            }
                            // Beauty runs after this clip's adjustment stages
                            // and before project-wide grading and FX. The
                            // source-checked lookup guarantees the geometry
                            // was detected from this clip's current source.
                            com.apexstudio.app.data.effect.StabilizationGlEffectFactory
                                .createForExport(clip)?.let { add(it) }
                            com.apexstudio.app.data.filter.BeautyGlEffectFactory.create(
                                clip.gpuFilterConfig.beauty,
                                com.apexstudio.app.data.ar.BeautyFaceCache.get(clip.id, clip.uri)
                            )?.let { add(it) }
                            if (config.filterPreset != null && (config.filterIntensity > 0f ||
                                    sharedAnimation?.filterKeyframes?.isNotEmpty() == true ||
                                    sharedAnimation?.lutKeyframes?.isNotEmpty() == true)) {
                                add(LutFilterGlEffect(
                                    context,
                                    config.filterPreset,
                                    config.filterIntensity,
                                    presentationTimeIntensityProvider = sharedAnimation?.let { typed ->
                                        { compositionTimeUs ->
                                            val projectMs = keyframeClock.projectTimeMs(
                                                com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                                    compositionTimeUs, segment.timelineStartMs
                                                )
                                            )
                                            config.filterIntensity * typed.filterIntensityAt(projectMs) * typed.lutIntensityAt(projectMs)
                                        }
                                    }
                                ))
                            }
                            val projectAdjustments = if (clip.gpuFilterConfig.colorMatch != null) {
                                config.adjustments.copy(colorMatch = null, colorMatchIntensity = 1f)
                            } else config.adjustments
                            if (!projectAdjustments.isDefault) {
                                val matrix = com.apexstudio.app.data.filter.FilterColorMatrix.getCombinedMatrix(
                                    filterId = null,
                                    intensity = 0f,
                                    adjustments = projectAdjustments
                                )
                                add(com.apexstudio.app.data.filter.ColorMatrixGlEffect(matrix))
                                val v2 = projectAdjustments
                                if (v2.hasNonMatrixAdjustments) {
                                    add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(
                                        adjustments = v2.copy(
                                            hdr = 0f,
                                            brilliance = 0f,
                                            brightness = 0f,
                                            contrast = 1f,
                                            saturation = 1f,
                                            exposure = 0f,
                                            temperature = 0f,
                                            tint = 0f
                                        )
                                    ))
                                }
                            }
                            addGpuFilterEffects(context, clip.gpuFilterConfig, this, renderGenericGrade = false)
                            if (config.fxIntensity > 0f) {
                                val fxEffect = config.fxPreset?.let {
                                    com.apexstudio.app.data.fx.FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                                } ?: packFxEffect?.let {
                                    com.apexstudio.app.data.fx.FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                                } ?: verifiedDownloadedFxEffect?.let {
                                    com.apexstudio.app.data.fx.FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                                } ?: aeFxEffect?.let {
                                    com.apexstudio.app.data.fx.FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                                }
                                if (fxEffect != null) add(fxEffect)
                            }
                            // Pin & Sway warp, before the keyframe transform
                            // (same order as preview). Pin spots use the
                            // clip-output clock, mapped exactly like the
                            // mask clock below.
                            com.apexstudio.app.data.effect.PinSwayGlEffect.fromSettings(
                                clip.pinSway
                            ) { compositionTimeUs ->
                                (keyframeClock.projectTimeMs(
                                    com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                        compositionTimeUs, segment.timelineStartMs
                                    )
                                ) - segment.timelineStartMs + segment.clipOutputOffsetMs)
                                    .coerceAtLeast(0L)
                            }?.let(::add)
                            // Camera Tracking & synchronized Face Effect (same GL stage as preview).
                            com.apexstudio.app.data.effect.CameraTrackingGlEffect.fromSettings(
                                clip.cameraTracking
                            ) { compositionTimeUs ->
                                (keyframeClock.projectTimeMs(
                                    com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                        compositionTimeUs, segment.timelineStartMs
                                    )
                                ) - segment.timelineStartMs + segment.clipOutputOffsetMs)
                                    .coerceAtLeast(0L)
                            }?.let(::add)
                            // Keyframes are in project-global time. This effect runs before
                            // speed changes PTS, so the mapper can apply this clip's source trim,
                            // speed curve, and sequential project placement exactly once.
                            val hasTypedAnimation = itemConfig.sharedVideoClip
                                ?.animationKeyframeTimes()?.isNotEmpty() == true ||
                                itemConfig.sharedVideoClip?.hasClipAnimation() == true
                            if (!clip.keyframes.isEmpty() || hasTypedAnimation) {
                                add(com.apexstudio.app.data.animation.KeyframeAnimationEffect(
                                    trackProvider = { clip.keyframes },
                                    // Composition effects see PTS with this item's sequence offset;
                                    // projectTimeMs expects an item-local, trim-relative timestamp.
                                    timeMsAtPresentationTimeUs = { compositionTimeUs ->
                                        keyframeClock.projectTimeMs(
                                            com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                                compositionTimeUs, segment.timelineStartMs
                                            )
                                        )
                                    },
                                    sharedVideoClipProvider = { itemConfig.sharedVideoClip }
                                ).buildEffects().first())
                            }
                            // Clip masks use the clip-output clock. Composition
                            // PTS includes the sequence offset, so localize it
                            // first, map through this item's speed clock, then
                            // subtract the entry placement before interpolation.
                            com.apexstudio.app.data.effect.MaskGlEffect.fromMask(
                                clip.mask,
                                clip.mask?.let { mask ->
                                    { compositionTimeUs ->
                                        mask.resolveMaskAt(
                                            (keyframeClock.projectTimeMs(
                                                com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                                    compositionTimeUs, segment.timelineStartMs
                                                )
                                            ) - segment.timelineStartMs + segment.clipOutputOffsetMs).coerceAtLeast(0L)
                                        )
                                    }
                                }
                            )?.let(::add)
                            // Slice Reveal intro on this clip (clip-output clock).
                            com.apexstudio.app.data.effect.SliceRevealGlEffect.fromSettings(
                                clip.sliceReveal
                            ) { compositionTimeUs ->
                                (keyframeClock.projectTimeMs(
                                    com.apexstudio.app.data.animation.itemLocalPresentationTimeUs(
                                        compositionTimeUs, segment.timelineStartMs
                                    )
                                ) - segment.timelineStartMs + segment.clipOutputOffsetMs)
                                    .coerceAtLeast(0L)
                            }?.let(::add)
                            speedPair?.second?.let(::add)
                            // Grade footage pixels before clip-attached titles and stickers so
                            // overlay colors remain authored; project signatures/drawings are
                            // likewise composed above the grade below.
                            if (hasAdjustmentLayers) {
                                // Segment-split grade: layers active in this fragment
                                // (bottom -> top), then the project-wide grade last —
                                // the same stack and order the preview resolves.
                                if (clip.isProjectColorGradeTarget()) {
                                    addAll(
                                        com.apexstudio.app.data.color.createAdjustmentStackVideoEffects(
                                            context, adjustmentProject, segment.resolveTimeMs
                                        )
                                    )
                                }
                            } else {
                                projectColorStudioGradeForClip(clip, config.colorStudioGrade)?.let { grade ->
                                    addAll(com.apexstudio.app.data.color.createColorStudioVideoEffects(context, grade))
                                }
                            }
                            // These windows are clip-output-relative: the trimmed sequence item starts at 0,
                            // and the caption/sticker effects follow speed processing on that output clock.
                            val aspect = outputWidth.toFloat() / outputHeight
                            val captions = if (hasAdjustmentLayers) {
                                (ProjectAdjustmentSegments.captionsForSegment(
                                    clip.textOverlays, segment.clipOutputOffsetMs, segment.durationMs
                                ) ?: throw IllegalStateException(
                                    "A caption with manual keyframes spans an adjustment-layer boundary."
                                )).filter { it.text.isNotBlank() }
                            } else {
                                clip.textOverlays.filter { it.text.isNotBlank() }
                            }
                            if (captions.isNotEmpty()) {
                                add(com.apexstudio.app.data.effect.TextOverlayGlEffect(context, captions, aspect))
                            }
                            // Keep sticker layering in editor order, above captions and prior stickers.
                            val segmentStickers = if (hasAdjustmentLayers) {
                                ProjectAdjustmentSegments.stickersForSegment(
                                    clip.stickers, segment.clipOutputOffsetMs, segment.durationMs
                                ) ?: throw IllegalStateException(
                                    "A sticker with manual keyframes spans an adjustment-layer boundary."
                                )
                            } else {
                                clip.stickers
                            }
                            segmentStickers.forEach { sticker ->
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
                            config.signature?.let { signature ->
                                addAll(buildSignatureExportEffects(signature, aspect))
                            }
                            val itemDrawings = projectDrawingLayersForClipExport(config.videoDrawings, clip.id)
                            if (itemDrawings.isNotEmpty()) {
                                val drawingBitmap = com.apexstudio.app.ui.screens.editor.VideoDrawingRenderer.renderBitmap(
                                    outputWidth, outputHeight, itemDrawings, clip.id
                                )
                                add(androidx.media3.effect.OverlayEffect(listOf(
                                    androidx.media3.effect.BitmapOverlay.createStaticBitmapOverlay(drawingBitmap)
                                )))
                            }
                            if (shouldDropSourceFrames) {
                                add(androidx.media3.effect.FrameDropEffect.createDefaultFrameDropEffect(
                                    effectiveExportFrameRate(config.fps).toFloat()
                                ))
                            }
                            inlineProjectStickerEffects.forEach { effect -> add(effect) }
                            inlineProjectWatermarkEffects.forEach { effect -> add(effect) }
                        }
                        val audioProcessors = buildVideoExportAudioProcessors(itemConfig, speedPair?.first)
                        val input = MediaItem.Builder()
                            .setUri(Uri.parse(clip.uri))
                            .setClippingConfiguration(
                                MediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(segment.sourceStartMs)
                                    .setEndPositionMs(segment.sourceEndMs)
                                    .build()
                            )
                            .build()
                        EditedMediaItem.Builder(input)
                        .setEffects(Effects(audioProcessors, videoEffects))
                        .build()
                    }
                    val directSingleItem = items.singleOrNull()?.takeIf {
                        plan.transitions.isEmpty() && compositionProjectEffects.isEmpty()
                    }
                    val keepHdr = config.hdrOutputMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR
                    val composition = if (directSingleItem != null && !keepHdr) {
                        null
                    } else if (plan.transitions.isEmpty()) {
                        Composition.Builder(EditedMediaItemSequence.withAudioAndVideoFrom(items))
                            .apply {
                                if (keepHdr) setHdrMode(Composition.HDR_MODE_KEEP_HDR)
                                if (compositionProjectEffects.isNotEmpty()) {
                                    setEffects(Effects(emptyList(), compositionProjectEffects))
                                }
                            }
                            .build()
                    } else {
                        // Group the built items back under their plan entry:
                        // adjustment-layer splitting can fragment one entry
                        // into several consecutive items, and every fragment
                        // must land in that entry's sequence. Freeze-frame
                        // items are image items whose duration IS their
                        // presentation span, so they take the fragment's
                        // timeline duration; video items take the original
                        // media duration floored at the clipping end.
                        val itemsByEntry = plan.entries.map { mutableListOf<EditedMediaItem>() }
                        exportSegments.forEachIndexed { index, segment ->
                            val entryIndex = plan.entries.indexOfFirst { it === segment.entry }
                                .takeIf { it >= 0 } ?: plan.entries.indexOf(segment.entry)
                            require(entryIndex >= 0) { "Export segment entry is not in the plan" }
                            val durationUs = if (segment.entry.clip.isFreezeFrame) {
                                transitionItemDurationUs(segment.durationMs, segment.durationMs)
                            } else {
                                transitionItemDurationUs(
                                    segment.entry.clip.durationMs, segment.sourceEndMs
                                )
                            }
                            itemsByEntry[entryIndex] += items[index].buildUpon()
                                .setDurationUs(durationUs)
                                .build()
                        }
                        val videoSequences = transitionVideoSequences(plan, itemsByEntry)
                        val audioSequence = if (plan.audioSegments.isEmpty()) null else {
                            val builder = EditedMediaItemSequence.Builder(
                                setOf(androidx.media3.common.C.TRACK_TYPE_AUDIO)
                            )
                            var cursorMs = 0L
                            plan.audioSegments.forEach { segment ->
                                transitionGapUs(segment.timelineStartMs - cursorMs)
                                    ?.let { builder.addGap(it) }
                                val clip = segment.clip
                                val itemConfig = config.copy(
                                    trimStartMs = segment.sourceStartMs,
                                    trimEndMs = segment.sourceEndMs,
                                    keyframeTimelineStartMs = segment.timelineStartMs,
                                    clipSpeed = clip.speedMultiplier,
                                    speedPoints = clip.speedPoints,
                                    keyframes = clip.keyframes,
                                    sharedVideoClip = config.sharedVideoClips[clip.id],
                                    volume = (config.volume * clip.volume).coerceIn(0f, 2f),
                                    denoiseEnabled = config.denoiseEnabled || clip.denoiseEnabled,
                                    denoiseStrength = if (clip.denoiseEnabled) clip.denoiseStrength else config.denoiseStrength,
                                    voiceIsolateStrength = if (clip.voiceIsolateStrength > 0f) clip.voiceIsolateStrength else config.voiceIsolateStrength
                                )
                                val speedPair = buildTransitionAudioSpeedProvider(itemConfig, segment)?.let {
                                    Effects.createExperimentalSpeedChangingEffect(it)
                                }
                                val audioProcessors = buildVideoExportAudioProcessors(itemConfig, speedPair?.first)
                                val mediaItem = MediaItem.Builder()
                                    .setUri(Uri.parse(clip.uri))
                                    .setMediaId("${clip.id}_transition_audio")
                                    .setClippingConfiguration(
                                        MediaItem.ClippingConfiguration.Builder()
                                            .setStartPositionMs(segment.sourceStartMs)
                                            .setEndPositionMs(segment.sourceEndMs)
                                            .build()
                                    )
                                    .build()
                                builder.addItem(
                                    EditedMediaItem.Builder(mediaItem)
                                        .setDurationUs(
                                            transitionItemDurationUs(
                                                clip.durationMs, segment.sourceEndMs
                                            )
                                        )
                                        .setEffects(Effects(audioProcessors, emptyList()))
                                        .build()
                                )
                                cursorMs = segment.timelineEndMs
                            }
                            transitionGapUs(plan.durationMs - cursorMs)
                                ?.let { builder.addGap(it) }
                            builder.build()
                        }
                        val sequences = videoSequences + listOfNotNull(audioSequence)
                        Composition.Builder(sequences)
                            .apply {
                                if (keepHdr) setHdrMode(Composition.HDR_MODE_KEEP_HDR)
                            }
                            .setVideoCompositorSettings(
                                ProjectTransitionCompositorSettings(plan, outputWidth, outputHeight)
                            )
                            .setEffects(Effects(
                                emptyList(),
                                listOf(com.apexstudio.app.data.gl.PackedTransitionGlEffect(plan)) +
                                    compositionProjectEffects
                            ))
                            .build()
                    }
                    val verifiedProjectCfrSourceRepeatIntervalUs = projectCfrSourceRepeatIntervalUs.takeIf {
                        hasProjectVideoSource && allProjectVideoSourcesMatchRequestedCfr
                    }
                    diagnostics.stage(
                        "project_encoder_repeat_interval",
                        "verifiedCfrSourceIntervalUs=${verifiedProjectCfrSourceRepeatIntervalUs ?: "not_applied"} " +
                            "effectiveIntervalUs=${exportRepeatPreviousFrameIntervalUs(config, verifiedProjectCfrSourceRepeatIntervalUs)}"
                    )
                    diagnostics.stage("project_preparation_completed", "durationMs=${plan.durationMs}")
                    publishProjectStage(run, ExportProgressStage.VIDEO_RENDER, diagnostics)
                    val renderResult = renderProjectComposition(
                        composition = composition,
                        directSingleItem = directSingleItem,
                        config = config,
                        outputFile = partial,
                        run = run,
                        diagnostics = diagnostics,
                        verifiedCfrSourceRepeatIntervalUs = verifiedProjectCfrSourceRepeatIntervalUs
                    )
                    currentCoroutineContext().ensureActive()
                    check(!run.cancelled.get()) { "Project export was cancelled" }

                    if (targetDurationMs > plan.durationMs) {
                        // Hold the last frame to the timeline end BEFORE
                        // the music mix, so the mixer (capped at video
                        // duration) keeps the audio tail too.
                        val extendContext = currentCoroutineContext()
                        val extension = Mp4VideoTailDurationNormalizer.normalize(
                            partial, targetDurationMs
                        ) { extendContext.ensureActive() }
                        diagnostics.stage(
                            "project_timeline_tail_extended",
                            "planMs=${plan.durationMs} targetMs=$targetDurationMs " +
                                "applied=${extension.changed} videoAfterUs=${extension.outputVideoDurationUs}"
                        )
                    }
                    var finishedFile = partial
                    if (config.musicMixTracks.isNotEmpty()) {
                        val mixed = File.createTempFile("apex_project_music_", ".mp4", outputDir)
                        mixedFile = mixed
                        if (!mixed.delete()) throw IllegalStateException("Cannot prepare project music mix output")
                        val coroutineContext = currentCoroutineContext()
                        val mixResult = MusicExportMixer.mixMusicIntoVideo(
                            context, partial, config.musicMixTracks, mixed,
                            onStage = { stage ->
                                publishProjectStage(run, stage, diagnostics, stageProgressFloor(stage))
                            }
                        ) { coroutineContext.ensureActive() }
                        coroutineContext.ensureActive()
                        if (mixResult.skippedTracks > 0) {
                            throw IllegalStateException("Project music postmix skipped ${mixResult.skippedTracks} track(s)")
                        }
                        finishedFile = mixed
                    }
                    publishProjectStage(run, ExportProgressStage.FRAME_RATE_VERIFICATION, diagnostics, FINALIZATION_PROGRESS_START)
                    currentCoroutineContext().ensureActive()
                    check(!run.cancelled.get()) { "Project export was cancelled" }
                    val durationToleranceMs = 150L
                    val movieDurationBeforeCorrectionMs = mediaDurationMs(finishedFile)
                    diagnostics.stage(
                        "project_movie_duration_before_correction",
                        "movieDurationMs=$movieDurationBeforeCorrectionMs plannedDurationMs=${plan.durationMs}"
                    )
                    val projectContext = currentCoroutineContext()
                    val durationCorrection = Mp4VideoTailDurationNormalizer.normalize(
                        finishedFile,
                        targetDurationMs
                    ) { projectContext.ensureActive() }
                    projectContext.ensureActive()
                    check(!run.cancelled.get()) { "Project export was cancelled" }
                    val movieDurationAfterCorrectionMs = mediaDurationMs(finishedFile)
                    diagnostics.stage(
                        "project_video_duration_finalized",
                        "applied=${durationCorrection.changed} videoBeforeUs=${durationCorrection.sourceVideoDurationUs} " +
                            "videoAfterUs=${durationCorrection.outputVideoDurationUs} plannedMs=$targetDurationMs " +
                            "lastVideoPtsUs=${durationCorrection.lastVideoPresentationTimeUs} " +
                            "samplesCopied=${durationCorrection.copiedSampleCount} " +
                            "movieBeforeMs=$movieDurationBeforeCorrectionMs movieAfterMs=$movieDurationAfterCorrectionMs"
                    )
                    check(
                        movieDurationAfterCorrectionMs > 0L &&
                            kotlin.math.abs(movieDurationAfterCorrectionMs - targetDurationMs) <= durationToleranceMs
                    ) {
                        "Project export duration correction did not match the planned ${targetDurationMs}ms " +
                            "timeline (movie duration ${movieDurationAfterCorrectionMs}ms)"
                    }
                    val validationWarning = validateEncodedOutput(
                        finishedFile, config.fps, renderResult.videoFrameCount,
                        renderResult.durationMs, diagnostics, config,
                        normalizeKnownCfrFasterSource =
                            hasProjectVideoSource && allProjectVideoSourcesVerifiedCfr,
                        frameRateProgressStart = FINALIZATION_PROGRESS_START,
                        onFrameRateVerificationStarted = {
                            publishProjectStage(
                                run, ExportProgressStage.FRAME_RATE_VERIFICATION,
                                diagnostics, FINALIZATION_PROGRESS_START
                            )
                        },
                        onFrameRateVerificationProgress = { progress ->
                            publishProjectProgress(run, progress)
                        }
                    )
                    publishProjectStage(run, ExportProgressStage.FINALIZATION, diagnostics, 0.99f)
                    check(finishedFile.parentFile?.canonicalPath == destination.parentFile?.canonicalPath) {
                        "Project export candidate must be in the destination directory for atomic publication"
                    }
                    currentCoroutineContext().ensureActive()
                    synchronized(projectRunLock) {
                        if (projectRun !== run || run.cancelled.get()) {
                            throw kotlinx.coroutines.CancellationException("Project export was cancelled")
                        }
                        // Same-directory rename is the publication commit point and preserves any prior export on failure.
                        Os.rename(finishedFile.absolutePath, destination.absolutePath)
                    }
                    val projectSummary = inspectActualExportSummary(destination, config.hdrOutputMode)
                    val projectHdrWarning = if (projectSummary != null && !projectSummary.matchedRequestedMode && config.hdrOutputMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
                        "Output was encoded as ${projectSummary.formatLabel}, not ${config.hdrOutputMode.label}."
                    } else null
                    publishProjectStage(run, ExportProgressStage.COMPLETE, diagnostics)
                    diagnostics.stage(
                        "project_export_completed",
                        "outputBytes=${destination.length()} videoFrames=${renderResult.videoFrameCount}"
                    )
                    withContext(Dispatchers.Main.immediate) {
                        if (isCurrentProjectRun(run)) {
                            _exportState.value = ExportProgressState(
                                isExporting = false,
                                progress = 1f,
                                stage = ExportProgressStage.COMPLETE,
                                outputUri = Uri.fromFile(destination).toString(),
                                warning = listOfNotNull(validationWarning, projectHdrWarning).distinct().joinToString(" ").ifBlank { null },
                                actualExportSummary = projectSummary
                            )
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    diagnostics.failPhase("cancelled=true")
                    throw cancelled
                } catch (failure: Exception) {
                    diagnostics.failPhase("failure=${failure.javaClass.simpleName}")
                    diagnostics.stage(
                        "project_export_failed",
                        "failure=${failure.javaClass.simpleName}" + when (failure) {
                            is ProjectExportException -> " errorCode=${failure.errorCodeName}"
                            is ExportException -> " errorCode=${failure.errorCodeName}"
                            else -> ""
                        }
                    )
                    Log.e(TAG, "startProjectExport failed", failure)
                    withContext(Dispatchers.Main.immediate) {
                        if (isCurrentProjectRun(run) && !run.cancelled.get()) {
                            _exportState.value = ExportProgressState(
                                error = projectExportFailureMessage(failure)
                            )
                        }
                    }
                } finally {
                    partialFile?.let { if (it.exists()) it.delete() }
                    mixedFile?.let { if (it.exists()) it.delete() }
                    synchronized(projectRunLock) {
                        if (projectRun === run) {
                            projectRun = null
                            projectExportJob = null
                        }
                    }
                }
            }
        }
    }

    private fun isCurrentProjectRun(run: ProjectExportRun): Boolean = synchronized(projectRunLock) {
        projectRun === run && !run.cancelled.get()
    }

    /** Preserve monotonic visible progress even when Media3 has no early estimate. */
    private fun publishProjectProgress(run: ProjectExportRun, reported: Float) {
        var next: Float
        while (true) {
            val previous = run.lastProgress.get()
            next = monotonicProjectExportProgress(previous, reported)
            if (run.lastProgress.compareAndSet(previous, next)) break
        }
        synchronized(projectRunLock) {
            if (projectRun === run && !run.cancelled.get() && _exportState.value.isExporting) {
                _exportState.value = _exportState.value.copy(progress = next)
            }
        }
    }

    private fun publishProjectStage(
        run: ProjectExportRun,
        stage: ExportProgressStage,
        diagnostics: ExportDiagnosticTrace?,
        minimumProgress: Float? = null
    ) {
        val canPublish = synchronized(projectRunLock) {
            projectRun === run && !run.cancelled.get() && _exportState.value.isExporting &&
                canAdvanceExportStage(_exportState.value.stage, stage)
        }
        if (!canPublish) return
        if (minimumProgress != null) publishProjectProgress(run, minimumProgress)
        var applied = false
        synchronized(projectRunLock) {
            if (projectRun === run && !run.cancelled.get()) {
                val current = _exportState.value
                if (current.isExporting && canAdvanceExportStage(current.stage, stage)) {
                    _exportState.value = current.copy(stage = stage)
                    applied = true
                }
            }
        }
        if (applied) diagnostics?.phase(stage.diagnosticName)
    }

    private fun stageProgressFloor(stage: ExportProgressStage): Float? = when (stage) {
        ExportProgressStage.VIDEO_OUTPUT_VERIFICATION -> FINALIZATION_PROGRESS_START
        ExportProgressStage.AUDIO_PREPARATION -> 0.92f
        ExportProgressStage.AUDIO_MIX -> 0.94f
        ExportProgressStage.MUX -> 0.97f
        ExportProgressStage.FRAME_RATE_VERIFICATION -> FINALIZATION_PROGRESS_START
        ExportProgressStage.FINALIZATION -> FINALIZATION_PROGRESS_START
        else -> null
    }

    /** Compose callback API is main-looper confined, like the selected-clip route. */
    private suspend fun renderProjectComposition(
    composition: Composition?,
    directSingleItem: EditedMediaItem?,
    config: ExportConfig,
    outputFile: File,
    run: ProjectExportRun,
    diagnostics: ExportDiagnosticTrace,
    verifiedCfrSourceRepeatIntervalUs: Long? = null
): ExportResult = withContext(Dispatchers.Main.immediate) {
        require((composition == null) != (directSingleItem == null)) {
            "Project render must receive exactly one Media3 input"
        }
        suspendCancellableCoroutine<ExportResult> { continuation ->
            val settled = AtomicBoolean(false)
            var active: Transformer? = null
            continuation.invokeOnCancellation {
                run.cancelled.set(true)
                mainHandler.post {
                    active?.let { renderer ->
                        try { renderer.cancel() } catch (_: Exception) {}
                        if (transformer === renderer) transformer = null
                    }
                    if (outputFile.exists()) outputFile.delete()
                }
            }
            if (!continuation.isActive || !isCurrentProjectRun(run)) return@suspendCancellableCoroutine
            try {
                val encoderSettings = exportVideoEncoderSettings(config, verifiedCfrSourceRepeatIntervalUs)
                val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                    .setRequestedVideoEncoderSettings(encoderSettings)
                    .setEnableFallback(false) // Never silently change the owner's requested output settings.
                config.videoEncoderName?.let { codecName ->
                    encoderFactoryBuilder.setVideoEncoderSelector(
                        encoderSelectorForPlan(ExportVideoEncoderPlan(config.videoMimeType, codecName))
                    )
                }
                val encoderFactory = encoderFactoryBuilder.build()
                val listener = object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (!isCurrentProjectRun(run) || !finishTransformerRun(active)) return
                        diagnostics.stage(
                            "project_transformer_completed",
                            "durationMs=${exportResult.durationMs} frames=${exportResult.videoFrameCount}"
                        )
                        if (settled.compareAndSet(false, true) && !run.cancelled.get()) {
                            continuation.resumeWith(Result.success(exportResult))
                        }
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (!isCurrentProjectRun(run) || !finishTransformerRun(active)) return
                        diagnostics.stage(
                            "project_transformer_failed",
                            "errorCode=${exportException.errorCodeName} errorType=${exportException.cause?.javaClass?.simpleName} " +
                                "message=${exportException.message} frames=${exportResult.videoFrameCount} durationMs=${exportResult.durationMs}"
                        )
                        if (settled.compareAndSet(false, true) && !run.cancelled.get()) {
                            continuation.resumeWith(Result.failure(videoExportFailureForProject(exportException)))
                        }
                    }
                }
                active = Transformer.Builder(context)
                    .setLooper(Looper.getMainLooper())
                    .setVideoMimeType(config.videoMimeType)
                    .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                    .setEncoderFactory(encoderFactory)
                    .addListener(listener)
                    .build()
                transformer = active
                if (directSingleItem != null && composition == null) {
                    diagnostics.stage("project_transformer_input", "single_edited_media_item")
                    active!!.start(directSingleItem, outputFile.absolutePath)
                } else {
                    diagnostics.stage("project_transformer_input", "composition")
                    active!!.start(requireNotNull(composition), outputFile.absolutePath)
                }
                diagnostics.stage("project_transformer_started")
                startProgressTracking(active!!, diagnostics) { progress ->
                    publishProjectProgress(run, progress)
                }
            } catch (failure: Exception) {
                active?.let {
                    try { it.cancel() } catch (_: Exception) {}
                    if (transformer === it) transformer = null
                }
                if (settled.compareAndSet(false, true)) continuation.resumeWith(Result.failure(failure))
            }
        }
    }

    internal fun reserveNonProjectExport(
        initialStage: ExportProgressStage = ExportProgressStage.PREPARING
    ): Any? = synchronized(projectRunLock) {
        if (projectRun != null || _exportState.value.isExporting || transformer != null ||
            overlayAudioTransformer != null || postMixJob?.isActive == true
        ) {
            Log.w(TAG, "Export refused because another export is active")
            null
        } else {
            _exportState.value = ExportProgressState(isExporting = true, progress = 0f, stage = initialStage)
            Any().also { nonProjectRun = it }
        }
    }

    /**
     * Initiates hardware-accelerated video export on a background Coroutine.
     */
    fun startExport(
        inputUri: String,
        config: ExportConfig,
        outputFileName: String = "apex_studio_export_${System.currentTimeMillis()}.mp4"
    ) {
        val run = reserveNonProjectExport() ?: return
        val capabilityFailure = Export8kCapability.configFailure(context, config)
            ?: DolbyVisionCapability.configFailure(config)
        if (capabilityFailure != null) {
            synchronized(projectRunLock) {
                if (nonProjectRun === run) {
                    nonProjectRun = null
                    _exportState.value = ExportProgressState(error = capabilityFailure)
                }
            }
            return
        }
        exportPreparationJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val diagnostics = ExportDiagnosticTrace(emit = { Log.i(TAG, it) })
                diagnostics.phase(ExportProgressStage.PREPARING.diagnosticName)
                diagnostics.stage("video_preparation_started")
                val sourceAudit = try {
                    inspectSourceVideoFormat(context, inputUri).also { audit ->
                        diagnostics.stage(
                            "source_video_format",
                            "${audit.diagnosticSummary()} requestedFps=${effectiveExportFrameRate(config.fps)}"
                        )
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    // A missing metadata field is not a decoded-frame failure. Transformer
                    // remains responsible for decoding and reports real codec errors below.
                    diagnostics.stage("source_video_format_unavailable", "failure=${failure.javaClass.simpleName}")
                    null
                }
                currentCoroutineContext().ensureActive()
                val verifiedDownloadedFxEffect =
                    com.apexstudio.app.data.fx.DownloadedEffectRepository.resolveVerifiedForRender(
                        config.downloadedFxEffectId,
                        config.downloadedFxEffect
                    )
                                val packFxEffect = config.packFxEffectId?.let { packId ->
                        com.apexstudio.app.data.effects.PackEffectsRegistry
                            .byId(context, packId)
                            ?: throw IllegalStateException(
                                "Selected library effect is unavailable; " +
                                    "export stopped rather than dropping the edit."
                            )
                    }
                val aeFxEffect = config.aeFxEffectId?.let { aeId ->
                        com.apexstudio.app.data.aelaghari.AeLaghariPack.find(aeId)
                            ?: throw IllegalStateException(
                                "Selected AE Laghari effect is unavailable; " +
                                    "export stopped rather than dropping the edit."
                            )
                    }
                require(config.projectVideoEffectId == null ||
                    com.apexstudio.app.data.template.ProjectVideoPresets.effect(config.projectVideoEffectId) != null) {
                    "Unknown project-video effect; export stopped rather than dropping the edit."
                }
                // Every GPU filter config the preview shows is rendered
                // in export (addGpuFilterEffects: LUT + adjustments +
                // stylistic/gamma shader). No filter edit blocks export
                // (Prince, 16 Dec). Values are clamped there, not gated.
                // Beauty: resolve face geometry for one representative frame
                // before the effect list is built. prepare() is a suspend
                // function called directly in this coroutine — awaited
                // sequentially here, NOT launched — so the cache is
                // populated before the effect list below reads it. Any
                // failure degrades to no beauty node; it never fails the
                // export.
                val beautyClipId = config.beautySourceClipId
                if ((!config.beauty.isDefault ||
                        config.arFilterId == "ar_sunglasses" ||
                        com.apexstudio.app.data.ar.AiArEffectsRegistry
                            .isPackEffectId(config.arFilterId)) && beautyClipId != null &&
                    !com.apexstudio.app.data.ar.BeautyFaceCache.isPrepared(beautyClipId, inputUri)
                ) {
                    val beautySpanMs = (config.trimEndMs - config.trimStartMs)
                        .takeIf { it > 0L } ?: 0L
                    com.apexstudio.app.data.ar.BeautyFaceCache.prepare(beautyClipId, inputUri) {
                        val playableUri = com.apexstudio.app.data.media.MediaUriResolver
                            .resolvePlayableUri(context, inputUri).toString()
                        com.apexstudio.app.data.frame.AndroidFreezeFrameDecoder(context)
                            .decode(playableUri, config.trimStartMs + beautySpanMs / 2L)
                    }
                }
                // Stabilization: analyze before the effect list is
                // built; FAILS CLOSED like the project path. SOFTWARE
                // mode analyzes frames (no gyro needed).
                val stabClipId = config.stabilizationSourceClipId
                if (config.stabilization.enabled && stabClipId != null) {
                    if (config.stabilization.mode ==
                        com.apexstudio.app.domain.model.StabilizationMode.SOFTWARE
                    ) {
                        com.apexstudio.app.data.stabilization.StabilizationCache
                            .prepareSoftware(stabClipId, inputUri) {
                                com.apexstudio.app.data.stabilization
                                    .AndroidSoftwareStabilization.analyzePath(
                                        context, inputUri,
                                        config.trimStartMs, config.trimEndMs
                                    )
                            }
                        require(
                            com.apexstudio.app.data.stabilization.StabilizationCache
                                .softwareAvailability(stabClipId, inputUri) ==
                                com.apexstudio.app.data.stabilization
                                    .StabilizationAvailability.AVAILABLE
                        ) {
                            "Software stabilization is enabled but frame analysis failed; " +
                                "export stopped rather than exporting unstabilized footage."
                        }
                    } else {
                        com.apexstudio.app.data.stabilization.StabilizationCache.prepare(
                            stabClipId, inputUri
                        ) {
                            com.apexstudio.app.data.stabilization.AndroidStabilizationSource
                                .open(context, inputUri)
                        }
                        require(
                            com.apexstudio.app.data.stabilization.StabilizationCache
                                .availability(stabClipId, inputUri) ==
                                com.apexstudio.app.data.stabilization.StabilizationAvailability.AVAILABLE
                        ) {
                            "Stabilization is enabled but this video has no usable gyro data; " +
                                "enable software stabilization or export stopped rather " +
                                "than exporting unstabilized footage."
                        }
                    }
                }
                require(config.workspaceEffects.size <= 16 && config.workspaceEffects.all { !it.enabled || it.hasValidParameters() }) {
                    "Invalid ranged filter or custom grading values; export stopped rather than dropping the edit."
                }
                require(config.chromaKeySettings == null || config.chromaKeySettings.hasValidChromaParameters()) {
                    "Invalid chroma-key parameters; export stopped rather than changing the keyed result."
                }
                require(config.colorStudioGrade?.hasValidRenderParameters() != false) {
                    "Invalid Color Studio grade; export stopped rather than dropping the project grade."
                }
                require(config.chromaKeySettings?.enabled != true) {
                    "Chroma key is pending. Apply it in Chroma key + wallpapers before exporting."
                }

                val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(inputUri))
                if (config.trimStartMs > 0L || (config.trimEndMs > 0L && config.trimEndMs > config.trimStartMs)) {
                    val clippingBuilder = MediaItem.ClippingConfiguration.Builder()
                    if (config.trimStartMs > 0L) {
                        clippingBuilder.setStartPositionMs(config.trimStartMs)
                    }
                    if (config.trimEndMs > config.trimStartMs) {
                        clippingBuilder.setEndPositionMs(config.trimEndMs)
                    }
                    mediaItemBuilder.setClippingConfiguration(clippingBuilder.build())
                }
                val inputMediaItem = mediaItemBuilder.build()

                val outputDir = File(context.getExternalFilesDir(null), "ApexStudio_Exports")
                outputDir.mkdirs()
                val outputFile = File(outputDir, outputFileName)

                val videoEffects = mutableListOf<androidx.media3.common.Effect>()
                val pipOverlayEffects = mutableListOf<androidx.media3.common.Effect>()
                val foregroundEffects = mutableListOf<androidx.media3.common.Effect>()
                // Crop before speed changes, on the clipped source clock. This avoids numerical
                // inverse-curve drift and never applies a clip's speed a second time to crop lookup.
                val speedPair = buildSpeedProvider(config)?.let { Effects.createExperimentalSpeedChangingEffect(it) }
                // This audit also gates FrameDropEffect; PiP may disable post-export normalization,
                // but must not bypass source-PTS verification before discarding input samples.
                val sourceCadenceAudit = if (
                    shouldInspectSourceCadenceForCfrNormalization(
                        sourceAudit?.reportedFps, config.fps, speedPair != null
                    ) || shouldInspectSourceCadenceForRepeatInterval(
                        sourceAudit?.reportedFps, config.fps, speedPair != null
                    )
                ) {
                    try {
                        val sourceCadenceContext = currentCoroutineContext()
                        inspectSourceFrameCadence(context, inputUri, sourceAudit?.reportedFps) {
                            sourceCadenceContext.ensureActive()
                        }.also { audit ->
                            diagnostics.stage("source_frame_cadence", audit.diagnosticSummary())
                        }
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        diagnostics.stage(
                            "source_frame_cadence_unavailable",
                            "failure=${failure.javaClass.simpleName}"
                        )
                        null
                    }
                } else null
                val videoVerifiedRepeatIntervalUs = verifiedCfrSourceRepeatIntervalUs(
                    sourceAudit?.reportedFps, sourceCadenceAudit, config.fps, speedPair != null
                )
                diagnostics.stage(
                    "video_encoder_repeat_interval",
                    "verifiedCfrSourceIntervalUs=${videoVerifiedRepeatIntervalUs ?: "not_applied"} " +
                        "effectiveIntervalUs=${exportRepeatPreviousFrameIntervalUs(config, videoVerifiedRepeatIntervalUs)}"
                )
                val normalizeKnownCfrFasterSource = config.pipOverlays.isEmpty() &&
                    isVerifiedFasterCfrSource(
                        sourceAudit?.reportedFps, sourceCadenceAudit, config.fps, speedPair != null
                    )
                val activeFaceCrop = config.faceCropConfig
                if (activeFaceCrop != null) {
                    videoEffects.add(FaceCropGlEffect.forExport(activeFaceCrop.exportConfig()))
                }

                // Picture-in-Picture overlays: composite each overlay clip as a true
                // PiP in the export, matching the preview's bottom-end corner placement.
                // Each overlay gets its own GlEffect instance (chained like text overlays).
                config.pipOverlays.forEach { pip ->
                    pipOverlayEffects.add(
                        com.apexstudio.app.data.effect.PipOverlayGlEffect(
                            context = context,
                            overlayUri = pip.uri,
                            offsetMs = pip.offsetMs,
                            trimStartMs = pip.trimStartMs,
                            trimEndMs = pip.trimEndMs,
                            speedPoints = pip.speedPoints,
                            widthFraction = pip.widthFraction,
                            centerX = pip.centerX,
                            centerY = pip.centerY,
                            rotationDeg = pip.rotationDeg,
                            opacity = pip.opacity,
                            mask = pip.mask,
                            aspect = pip.aspect,
                            blendMode = pip.blendMode,
                            blendStrength = pip.blendStrength,
                            borderWidth = pip.borderWidth,
                            borderColor = pip.borderColor,
                            shadow = pip.shadow,
                            flipH = pip.flipH,
                            flipV = pip.flipV,
                            keyframes = pip.keyframes,
                            videoCrop = pip.videoCrop,
                            lutPreset = pip.lutPreset,
                            lutIntensity = pip.lutIntensity,
                            gradeMatrix = pip.gradeMatrix,
                            clipAnimation = pip.clipAnimation,
                            spanMs = pip.spanMs,
                            photoEdit = pip.photoEdit
                        )
                    )
                }

                // Mono phone recordings and stereo sources must both obey gain/mute.
                // Use the same bounded gain policy as standalone AAC export.
                val audioProcessors = buildVideoExportAudioProcessors(config, speedPair?.first)

                // 1. Crop (clip-persisted setting takes precedence; old
                // editor-state cropRect callers remain supported).
                val cropEffect = if (activeFaceCrop == null) {
                    if (config.videoCrop != null) VideoCropGlEffect.fromSettings(config.videoCrop)
                    else config.cropRect?.let { r -> VideoCropGlEffect.fromRect(r.left, r.top, r.right, r.bottom) }
                } else null // Dynamic face crop takes precedence over all static crop sources.
                cropEffect?.let { videoEffects.add(it) }
                com.apexstudio.app.data.effect.ChromaKeyGlEffect.fromSettings(config.chromaKeySettings)
                    ?.let { videoEffects.add(it) }

                com.apexstudio.app.data.template.ProjectVideoPresets.colorEffect(config.projectVideoEffectId)
                    ?.let { videoEffects.add(it) }
                // Match preview: source crop → fixed color → ranged effect, before output resize/speed.
                val keyframeClock = keyframeClockFor(config)
                val sharedAnimation = config.sharedVideoClip
                videoEffects.addAll(
                    com.apexstudio.app.data.effect.WorkspaceEffectGlEffect.createEffects(
                        config.workspaceEffects,
                        config.trimStartMs,
                        sharedAnimation?.takeIf { it.effectIntensityKeyframes.isNotEmpty() }?.let { typed ->
                            { presentationTimeUs ->
                                typed.effectIntensityAt(keyframeClock.projectTimeMs(presentationTimeUs))
                            }
                        }
                    )
                )

                // 1.5 Rotation and Flipping
                if (config.rotationAngle != 0f || config.isFlippedHorizontal || config.isFlippedVertical) {
                    val scaleX = if (config.isFlippedHorizontal) -1f else 1f
                    val scaleY = if (config.isFlippedVertical) -1f else 1f
                    videoEffects.add(
                        ScaleAndRotateTransformation.Builder()
                            .setRotationDegrees(config.rotationAngle)
                            .setScale(scaleX, scaleY)
                            .build()
                    )
                }

                // 1.6 Shape mask (Mask tool). Mask keyframes are clip-output
                // relative: convert the pre-speed clipped-item PTS through
                // the same clock as transforms, then remove the timeline
                // placement used by project/global clocks.
                com.apexstudio.app.data.effect.MaskGlEffect.fromMask(
                    config.mask,
                    config.mask?.let { mask ->
                        { presentationTimeUs ->
                            mask.resolveMaskAt(
                                (keyframeClock.projectTimeMs(presentationTimeUs) -
                                    config.keyframeTimelineStartMs).coerceAtLeast(0L)
                            )
                        }
                    }
                )
                    ?.let { videoEffects.add(it) }
                com.apexstudio.app.data.effect.SliceRevealGlEffect.fromSettings(
                    config.sliceReveal
                ) { presentationTimeUs ->
                    (keyframeClock.projectTimeMs(presentationTimeUs) -
                        config.keyframeTimelineStartMs).coerceAtLeast(0L)
                }?.let { videoEffects.add(it) }

                // 2. Color Filter (3D LUT) & Video Adjustments
                if (config.filterPreset != null && (config.filterIntensity > 0f ||
                        sharedAnimation?.filterKeyframes?.isNotEmpty() == true ||
                        sharedAnimation?.lutKeyframes?.isNotEmpty() == true)) {
                    videoEffects.add(LutFilterGlEffect(
                        context,
                        config.filterPreset,
                        config.filterIntensity,
                        split = com.apexstudio.app.data.filter.SplitApply(
                            config.adjustments.splitMode,
                            config.adjustments.splitPosition,
                            config.adjustments.splitFeather
                        ).sanitized(),
                        presentationTimeIntensityProvider = sharedAnimation?.let { typed ->
                            { presentationTimeUs ->
                                val projectMs = keyframeClock.projectTimeMs(presentationTimeUs)
                                config.filterIntensity * typed.filterIntensityAt(projectMs) * typed.lutIntensityAt(projectMs)
                            }
                        }
                    ))
                }
                if (!config.adjustments.isDefault) {
                    val adjustMatrix = com.apexstudio.app.data.filter.FilterColorMatrix.getCombinedMatrix(
                        filterId = null,
                        intensity = 0f,
                        adjustments = config.adjustments
                    )
                    videoEffects.add(
                        com.apexstudio.app.data.filter.ColorMatrixGlEffect(
                            adjustMatrix,
                            com.apexstudio.app.data.filter.SplitApply(
                                config.adjustments.splitMode,
                                config.adjustments.splitPosition,
                                config.adjustments.splitFeather
                            ).sanitized()
                        )
                    )
                }
                // Magic Studio (Edge-preserving pixel clean, HD sharpen, filmic HDR tone map)
                val safeMagic = config.magicConfig.sanitized()
                if (safeMagic.isActive) {
                    videoEffects.add(com.apexstudio.app.data.magic.MagicEnhanceGlEffect(safeMagic))
                }

                // Video Adjustments v2 (export): bake the non-matrix
                // adjustments into the exported MP4 via the GL shader.
                // Matrix-covered knobs are zeroed out so nothing
                // double-applies (ColorMatrix above handles those).
                run {
                    // The per-clip Colour Match (gpuFilterConfig) wins over a
                    // project-wide match, matching the preview.
                    val v2 = if (config.gpuFilterConfig.colorMatch != null) {
                        config.adjustments.copy(colorMatch = null, colorMatchIntensity = 1f)
                    } else config.adjustments
                    if (v2.hasNonMatrixAdjustments) {
                        videoEffects.add(
                            com.apexstudio.app.data.adjust.AdjustmentsGlEffect(
                                adjustments = v2.copy(
                                    hdr = 0f,
                                    brilliance = 0f,
                                    brightness = 0f,
                                    contrast = 1f,
                                    saturation = 1f,
                                    exposure = 0f,
                                    temperature = 0f,
                                    tint = 0f
                                )
                            )
                        )
                    }
                }
                // Beauty bakes after the adjustment stages and before
                // Viral HDR / FX / AR, matching the preview ordering.
                com.apexstudio.app.data.effect.StabilizationGlEffectFactory.createForExport(
                    config.stabilization, config.stabilizationSourceClipId, inputUri,
                    config.trimStartMs, config.trimEndMs
                )?.let { videoEffects.add(it) }
                com.apexstudio.app.data.filter.BeautyGlEffectFactory.create(
                    config.beauty,
                    config.beautySourceClipId?.let {
                        com.apexstudio.app.data.ar.BeautyFaceCache.get(it, inputUri)
                    }
                )?.let { videoEffects.add(it) }
                addGpuFilterEffects(context, config.gpuFilterConfig, videoEffects, renderGenericGrade = true)

                // verifiedDownloadedFxEffect / packFxEffect / aeFxEffect already
                // resolved earlier in this export (fail-closed validation).

                // 3. Dynamic Visual Effects (Glitch, RGB Split, VHS)
                if (config.fxIntensity > 0f) {
                    val fxEffect = config.fxPreset?.let {
                        FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                    } ?: packFxEffect?.let {
                        FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                    } ?: verifiedDownloadedFxEffect?.let {
                        FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                    } ?: aeFxEffect?.let {
                        FxGlEffect(it, config.fxIntensity, config.fxSpeed)
                    }
                    fxEffect?.let(videoEffects::add)
                }

                // 3.5 AR Face filter: bake the graded look of the active AR
                // Face card so the export matches the AR Face preview.
                val aiArPackSpec = com.apexstudio.app.data.ar.AiArEffectsRegistry
                    .byId(context, config.arFilterId)
                val lensSpec = com.apexstudio.app.data.lens.LensRegistry
                    .byId(context, config.arFilterId)
                if (config.arFilterId != null && config.arFilterIntensity > 0f &&
                    (ArFaceGlEffect.isKnownFilter(config.arFilterId) ||
                        aiArPackSpec != null || lensSpec != null)
                ) {
                    videoEffects.add(
                        ArFaceGlEffect(
                            config.arFilterId,
                            config.arFilterIntensity,
                            packSpec = aiArPackSpec,
                            lensSpec = lensSpec,
                            // Sunglasses anchor: same detected geometry
                            // the preview overlay draws from.
                            face = config.beautySourceClipId?.let {
                                com.apexstudio.app.data.ar.BeautyFaceCache.get(it, inputUri)
                            }
                        )
                    )
                }

                // 4. Transitions
                if (config.transitionDurationMs > 0L) {
                    val glId = config.transitionGlId
                    if (glId != null) {
                        // Phase 4: real gl-transitions GLSL shader.
                        videoEffects.add(
                            GlTransitionAdapterEffect(
                                glId = glId,
                                durationUs = config.transitionDurationMs * 1000L,
                                startUs = 0L
                            )
                        )
                    } else if (config.transitionType != null) {
                        videoEffects.add(
                            TransitionGlEffect(
                                transitionType = config.transitionType,
                                durationUs = config.transitionDurationMs * 1000L,
                                startUs = 0L
                            )
                        )
                    }
                }

                // Pin & Sway warp, before the keyframe transform (same
                // order as preview). Pin spots use the clip-output
                // clock: project time minus the clip's timeline start,
                // the same conversion the mask uses above.
                com.apexstudio.app.data.effect.PinSwayGlEffect.fromSettings(
                    config.pinSway
                ) { presentationTimeUs ->
                    (keyframeClock.projectTimeMs(presentationTimeUs) -
                        config.keyframeTimelineStartMs).coerceAtLeast(0L)
                }?.let { videoEffects.add(it) }
                // Camera Tracking & synchronized Face Effect (same GL stage as preview).
                com.apexstudio.app.data.effect.CameraTrackingGlEffect.fromSettings(
                    config.cameraTracking
                ) { presentationTimeUs ->
                    (keyframeClock.projectTimeMs(presentationTimeUs) -
                        config.keyframeTimelineStartMs).coerceAtLeast(0L)
                }?.let { videoEffects.add(it) }

                // Keyframes are stored against the project playhead. Evaluate them on the
                // clipped source clock before SpeedChangeEffect rewrites frame timestamps.
                val hasTypedAnimation = config.sharedVideoClip?.animationKeyframeTimes()?.isNotEmpty() == true ||
                    config.sharedVideoClip?.hasClipAnimation() == true
                if (!config.keyframes.isEmpty() || hasTypedAnimation) {
                    videoEffects.add(
                        com.apexstudio.app.data.animation.KeyframeAnimationEffect(
                            trackProvider = { config.keyframes },
                            timeMsAtPresentationTimeUs = keyframeClock::projectTimeMs,
                            sharedVideoClipProvider = { config.sharedVideoClip }
                        ).buildEffects().first()
                    )
                }

                // 5. Speed Ramping with Audio/Video synchronization
                // Variable curve (PR-E): the SpeedProvider follows the
                // curve; constant speed is the no-curve fallback.
                // Audio is time-stretched with pitch preservation by
                // Media3's experimental speed-changing effect, so a
                // ramped clip's audio stays in sync and on-pitch —
                // no mute, no chipmunk effect.
                speedPair?.let {
                    // Its paired audio processor is already in the production chain.
                    videoEffects.add(it.second)
                }
                selectedClipColorStudioGradeForExportIfEligible(config)?.let { grade ->
                    videoEffects.addAll(com.apexstudio.app.data.color.createColorStudioVideoEffects(context, grade))
                }

                // 7. Caption / Text Overlays & Stickers
                val captionOverlays = config.textOverlays.filter { it.text.isNotBlank() } +
                    listOfNotNull(buildArGreetingOverlay(config))
                if (captionOverlays.isNotEmpty() || config.stickers.isNotEmpty() || config.signature != null ||
                    (config.apexWatermarkEnabled && config.watermark.enabled &&
                        config.watermark.presetId != com.apexstudio.app.domain.model.WATERMARK_NONE_ID)
                ) {
                    val (width, height) = AspectCropTransformation.targetSizeFor(config.resolution, config.aspectRatio)
                    val aspect = config.faceCropConfig?.track?.outputAspectRatio
                        ?: if (config.preserveInputAspectRatio) queryAspectRatio(inputUri) else width.toFloat() / height
                    foregroundEffects.addAll(buildCaptionExportEffects(captionOverlays, aspect))
                    config.stickers.forEach { sticker ->
                        if (sticker.isPngSticker()) {
                            // Bundled PNG sticker: rasterised with crop / cutout /
                            // rotation / opacity and composited as a GL sprite so
                            // the export matches the editor preview exactly.
                            foregroundEffects.add(
                                com.apexstudio.app.data.effect.StickerGlEffect(
                                    context, sticker, aspect
                                )
                            )
                        } else {
                            // Legacy emoji sticker: rendered as text. The size
                            // factor converts the sticker's sizeScale into a
                            // TextOverlay sizeScale so the export font size
                            // matches the preview's emoji font size exactly
                            // (see StickerSpriteRenderer.EMOJI_TEXT_SIZE_FACTOR).
                            val overlay = projectEmojiStickerAsTextOverlay(sticker)
                            foregroundEffects.add(TextOverlayGlEffect(context, overlay, aspect))
                        }
                    }
                    config.signature?.let { signature ->
                        foregroundEffects.addAll(buildSignatureExportEffects(signature, aspect))
                    }
                    config.watermark.takeIf {
                        config.apexWatermarkEnabled && it.enabled &&
                            it.presetId != com.apexstudio.app.domain.model.WATERMARK_NONE_ID
                    }?.let { wm ->
                        foregroundEffects.addAll(buildUserWatermarkExportEffects(wm, aspect))
                    }
                }

                // Main-source geometry, grading and animation must not also transform PiP.
                // Composite PiP after the main chain and captions/stickers above the PiP layer.
                val drawingEffects = mutableListOf<androidx.media3.common.Effect>()
                if (config.videoDrawings.any { it.strokes.isNotEmpty() }) {
                    val (drawingWidth, drawingHeight) = selectedDrawingCanvasSize(
                        config,
                        if (config.preserveInputAspectRatio) queryAspectRatio(inputUri) else null
                    )
                    val drawingBitmap = com.apexstudio.app.ui.screens.editor.VideoDrawingRenderer.renderBitmap(
                        drawingWidth, drawingHeight, config.videoDrawings, config.videoDrawingClipId
                    )
                    drawingEffects.add(
                        androidx.media3.effect.OverlayEffect(
                            listOf(androidx.media3.effect.BitmapOverlay.createStaticBitmapOverlay(drawingBitmap))
                        )
                    )
                }
                val composedVideoEffects = composeVideoEffectLayers(
                    mainVideoEffects = videoEffects + selectedVideoOutputEffects(
                        config = config,
                        sourceFrameRate = sourceAudit?.reportedFps,
                        speedEffectApplied = speedPair != null,
                        sourceCadenceAudit = sourceCadenceAudit
                    ),
                    pipOverlayEffects = pipOverlayEffects,
                    foregroundEffects = foregroundEffects,
                    mainArtworkEffects = drawingEffects
                )
                currentCoroutineContext().ensureActive()
                diagnostics.stage("video_preparation_completed")
                val editedMediaItem = EditedMediaItem.Builder(inputMediaItem)
                    .apply {
                        if (config.isPhotoExport) {
                            setFrameRate(effectiveExportFrameRate(config.fps))
                        }
                    }
                    .setEffects(Effects(audioProcessors, composedVideoEffects))
                    .build()

                // 8. Configure Hardware Encoder Factory based on target resolution
                //    (+ Pro Phase 1 custom bitrate override when set)
                startTransformerOnApplicationThread(
                    factory = {
                        buildHardwareTransformer(
                            config, outputFile, run, config.musicMixTracks,
                            overlayAudioSources = config.overlayAudioSources,
                            diagnostics = diagnostics,
                            normalizeKnownCfrFasterSource = normalizeKnownCfrFasterSource,
                            verifiedCfrSourceRepeatIntervalUs = videoVerifiedRepeatIntervalUs
                        )
                    },
                    start = {
                        if (config.hdrOutputMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
                            val hdrComposition = Composition.Builder(
                                EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedMediaItem))
                            )
                                .setHdrMode(Composition.HDR_MODE_KEEP_HDR)
                                .build()
                            it.start(hdrComposition, outputFile.absolutePath)
                        } else {
                            it.start(editedMediaItem, outputFile.absolutePath)
                        }
                    },
                    diagnostics = diagnostics
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.e(TAG, "startExport failed", e)
                mainHandler.post {
                    if (nonProjectRun !== run) return@post
                    _exportState.value = ExportProgressState(
                        isExporting = false,
                        progress = 0f,
                        error = e.message ?: "Export failed"
                    )
                }
            }
        }
    }

    /** The actual video-export chain; the caller supplies the paired A/V speed processor. */
    internal fun buildVideoExportAudioProcessors(
        config: ExportConfig,
        speedProcessor: androidx.media3.common.audio.AudioProcessor? = null
    ): MutableList<androidx.media3.common.audio.AudioProcessor> {
        val processors = mutableListOf<androidx.media3.common.audio.AudioProcessor>()
        denoiseProcessorOrNull(config)?.let(processors::add)
        voiceEffectsProcessorOrNull(config)?.let(processors::add)
        if (config.pitchSemitones != 0f) {
            val pitchFactor = Math.pow(2.0, (config.pitchSemitones / 12.0).toDouble()).toFloat()
            processors.add(androidx.media3.common.audio.SonicAudioProcessor().apply {
                setPitch(pitchFactor)
            })
        }
        val sharedAudioAnimation = config.sharedVideoClip
            ?.takeIf { it.volumeKeyframes.isNotEmpty() || it.panKeyframes.isNotEmpty() }
        if (sharedAudioAnimation == null) volumeProcessorFor(config.volume)?.let(processors::add)
        speedProcessor?.let(processors::add)
        sharedAudioAnimation?.let { clip ->
            // This runs after speed, so its frame clock is the emitted output
            // clock and does not apply the speed transform a second time.
            processors.add(
                SharedVideoClipAudioProcessor(
                    clip = clip,
                    globalGain = config.globalAudioVolume ?: config.volume,
                    timelineStartMs = config.keyframeTimelineStartMs
                )
            )
        }
        return processors
    }

    /**
     * Builds a fresh list of audio processors (pitch, volume, speed) from the
     * export config. Processors are stateful, so callers must build a new
     * list per media item instead of sharing instances.
     */
    internal fun buildExportAudioProcessors(
        config: ExportConfig,
        source: AudioExportSource? = null
    ): MutableList<androidx.media3.common.audio.AudioProcessor> {
        val audioProcessors = mutableListOf<androidx.media3.common.audio.AudioProcessor>()

        // Clean Voice first: same DenoiseAudioProcessor the preview uses,
        // so it sees the original audio before pitch / volume / speed.
        denoiseProcessorOrNull(config)?.let { audioProcessors.add(it) }
        voiceEffectsProcessorOrNull(config)?.let { audioProcessors.add(it) }

        // Audio Pitch Adjustment via SonicAudioProcessor
        if (config.pitchSemitones != 0f) {
            val pitchFactor = Math.pow(2.0, (config.pitchSemitones / 12.0).toDouble()).toFloat()
            val sonic = androidx.media3.common.audio.SonicAudioProcessor().apply {
                setPitch(pitchFactor)
            }
            audioProcessors.add(sonic)
        }

        // Standalone tracks compose global gain into their final envelope
        // processor so boosted PCM is not clipped before track attenuation.
        // Other sources retain the shared mono/stereo gain processor.
        if (source?.trackVolume == null) {
            volumeProcessorFor(config.volume)?.let { audioProcessors.add(it) }
        }

        // Speed change affects audio too (constant or curve — same
        // provider builder as the video path, so the two can never
        // disagree about the clip's rate).
        buildSpeedProvider(config)?.let { provider ->
            val speedPair = Effects.createExperimentalSpeedChangingEffect(provider)
            audioProcessors.add(speedPair.first)
        }
        // This is intentionally last: timeline keyframes use the placed track's
        // absolute timeline clock and fades follow post-speed samples.
        if (source?.trackVolume != null) {
            val retainedStartMs = source.trimStartMs.coerceAtLeast(0L)
            val retainedEndMs = source.trimEndMs.coerceAtLeast(0L)
            val durationMs = if (retainedEndMs > retainedStartMs) retainedEndMs - retainedStartMs else 0L
            audioProcessors.add(
                AudioTrackEnvelopeAudioProcessor(
                    scalarVolume = source.trackVolume,
                    volumeKeyframes = source.trackVolumeKeyframes,
                    timelinePositionMs = source.timelinePositionMs,
                    fadeInMs = source.trackFadeInMs,
                    fadeOutMs = source.trackFadeOutMs,
                    retainedDurationMs = durationMs,
                    globalGain = config.volume
                )
            )
        }
        return audioProcessors
    }

    /**
     * Fresh Clean Voice processor for an export config, or null when
     * denoise is off. One instance per media item — processors are
     * stateful and must never be shared across items. Shared by both
     * export paths (single-clip [startExport] and [startAudioExport])
     * so they can never disagree about the denoise chain.
     */
    private fun denoiseProcessorOrNull(
        config: ExportConfig
    ): androidx.media3.common.audio.AudioProcessor? {
        val isolate = if (config.voiceIsolateStrength.isFinite()) {
            config.voiceIsolateStrength.coerceIn(0f, 1f)
        } else 0f
        if (!config.denoiseEnabled && isolate <= 0f) return null
        val enabled = config.denoiseEnabled || isolate > 0f
        return DenoiseAudioProcessor(config.denoiseStrength, enabled = enabled).also {
            it.denoiseSettings = DenoiseSettings(
                enabled = enabled,
                strength = config.denoiseStrength,
                isolateStrength = isolate
            )
        }
    }

    private fun keyframeClockFor(config: ExportConfig) =
        com.apexstudio.app.data.animation.KeyframeAnimationClock(
            trimStartMs = config.trimStartMs,
            trimEndMs = config.trimEndMs,
            timelineStartMs = config.keyframeTimelineStartMs,
            clipSpeed = config.clipSpeed,
            speedPoints = config.speedPoints
        )

    /** Builds the audio speed provider for one hard-cut segment in a transition overlap. */
    internal fun buildTransitionAudioSpeedProvider(
        config: ExportConfig,
        segment: ProjectTransitionTimeline.AudioSegment
    ): androidx.media3.common.audio.SpeedProvider? = buildSpeedProvider(
        config = config,
        speedCurveTrimStartMs = segment.entry.sourceStartMs,
        speedCurveTrimEndMs = segment.entry.sourceEndMs,
        speedCurveOffsetMs = segment.sourceStartMs - segment.entry.sourceStartMs
    )

    /**
     * Builds the Media3 [SpeedProvider] for an export, or null when no
     * speed change applies (constant 1x, no curve). By default, curve time
     * spans the configured trim and starts at zero; transition-audio segments
     * pass their original clip trim and source offset instead.
     *
     * The effect receives presentation times relative to the clipped item
     * start (0-based). Each item time is offset into the original speed-curve
     * source clock before the fraction is calculated. KeyframeAnimationEffect
     * separately maps the same source-relative timestamp into project time.
     */
    private fun buildSpeedProvider(
        config: ExportConfig,
        speedCurveTrimStartMs: Long = config.trimStartMs,
        speedCurveTrimEndMs: Long = config.trimEndMs,
        speedCurveOffsetMs: Long = 0L
    ): androidx.media3.common.audio.SpeedProvider? {
        val points = com.apexstudio.app.domain.model.SpeedCurveMath.sanitize(config.speedPoints)
        val hasCurve = points.size >= 2
        val constant = com.apexstudio.app.domain.model.SpeedCurveMath.sanitizeConstantSpeed(config.clipSpeed)
        if (!hasCurve && (constant <= 0f || constant == 1f)) return null
        // Persisted trim values can be extreme (or negative in legacy data).
        // Normalize the source clock and saturate instead of wrapping the
        // speed-curve span into a negative/short interval.
        val spanUs = ExportAudioTimelineMapping.sourceSpanUs(
            speedCurveTrimStartMs, speedCurveTrimEndMs
        ) ?: -1L
        val curveOffsetUs = ExportAudioTimelineMapping.millisToMicros(speedCurveOffsetMs)
        if (hasCurve && spanUs <= 0L) {
            // Curve without a usable trim span (e.g. the photo path
            // passes 0..0): fall back to the constant rate rather
            // than guessing a mapping.
            Log.w(TAG, "Speed curve ignored: no valid trim span in export config")
            if (constant <= 0f || constant == 1f) return null
            return object : androidx.media3.common.audio.SpeedProvider {
                override fun getSpeed(timeUs: Long): Float = constant
                override fun getNextSpeedChangeTimeUs(timeUs: Long): Long =
                    androidx.media3.common.C.TIME_UNSET
            }
        }
        return object : androidx.media3.common.audio.SpeedProvider {
            override fun getSpeed(timeUs: Long): Float {
                if (!hasCurve) return constant
                val fraction = ExportAudioTimelineMapping.speedCurveFractionAtSegmentTime(
                    timeUs, curveOffsetUs, spanUs
                )
                return com.apexstudio.app.domain.model.SpeedCurveMath.speedAt(points, fraction)
            }

            override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
                if (!hasCurve) return androidx.media3.common.C.TIME_UNSET
                // Query on the original curve clock, then translate the next
                // boundary back to this clipped item's local time.
                return ExportAudioTimelineMapping.nextSpeedChangeTimeUs(timeUs, spanUs, curveOffsetUs)
                    ?: androidx.media3.common.C.TIME_UNSET
            }
        }
    }

    /** One timed text batch rather than one full-frame GL effect per karaoke word. */
    internal fun buildCaptionExportEffects(
        overlays: List<TextOverlay>,
        aspectRatio: Float
    ): List<TextOverlayGlEffect> {
        val visibleText = overlays.filter { it.text.isNotBlank() }
        return if (visibleText.isEmpty()) emptyList()
        else listOf(TextOverlayGlEffect(context, visibleText, aspectRatio))
    }

    /** Text/logo signature effects are appended last and composite over every other layer. */
    internal fun buildSignatureExportEffects(
        signature: Signature,
        aspectRatio: Float
    ): List<androidx.media3.common.Effect> = buildList<androidx.media3.common.Effect> {
        val alpha = signature.alpha.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: 0f
        val fontSize = signature.fontSize.takeIf(Float::isFinite)?.coerceIn(12f, 256f) ?: 24f
        val margin = signature.marginDp.takeIf(Float::isFinite)?.coerceIn(0f, 256f) ?: 16f
        val isRight = signature.position == SignatureCorner.TOP_RIGHT ||
            signature.position == SignatureCorner.BOTTOM_RIGHT
        val isTop = signature.position == SignatureCorner.TOP_LEFT ||
            signature.position == SignatureCorner.TOP_RIGHT
        if (signature.text.isNotBlank() && alpha > 0f) {
            val marginFraction = (margin / 1080f).coerceIn(0f, 0.2f)
            val sizeScale = (fontSize / 64f).coerceIn(0.3f, 4f)
            val textHeightFraction = 0.07f * sizeScale
            val x = if (isRight) 1f - marginFraction else marginFraction
            val y = if (isTop) marginFraction + textHeightFraction / 2f
                else 1f - marginFraction - textHeightFraction / 2f
            add(
                TextOverlayGlEffect(
                    context,
                    TextOverlay(
                        id = "project-signature",
                        text = signature.text,
                        x = x,
                        y = y,
                        sizeScale = sizeScale,
                        colorArgb = signature.color.toArgb().toLong() and 0xFFFFFFFFL,
                        fontFamily = "sans",
                        isBold = false,
                        startMs = 0L,
                        endMs = Long.MAX_VALUE,
                        opacity = alpha,
                        textAlign = if (isRight) "RIGHT" else "LEFT"
                    ),
                    aspectRatio
                )
            )
        }
        signature.logoUri?.takeIf { alpha > 0f }?.let { logoUri ->
            val marginFraction = (margin / 1080f).coerceIn(0f, 0.2f)
            val backgroundX = if (isRight) 1f - marginFraction * 2f else -1f + marginFraction * 2f
            val backgroundY = if (isTop) 1f - marginFraction * 2f else -1f + marginFraction * 2f
            val overlayX = if (isRight) 1f else -1f
            val overlayY = if (isTop) 1f else -1f
            val settings = androidx.media3.effect.StaticOverlaySettings.Builder()
                .setAlphaScale(alpha)
                .setBackgroundFrameAnchor(backgroundX, backgroundY)
                .setOverlayFrameAnchor(overlayX, overlayY)
                .setScale(0.12f, 0.12f)
                .build()
            val bitmapOverlay = androidx.media3.effect.BitmapOverlay
                .createStaticBitmapOverlay(context, logoUri, settings)
            add(androidx.media3.effect.OverlayEffect(listOf(bitmapOverlay)))
        }
    }

    /**
     * Small ApexStudio corner watermark, appended above every other layer.
     * Position is normalized to the output frame, so it stays in the top-right
     * corner in 16:9, 9:16 and 1:1 and does not cover centre content. It is a
     * plain text overlay (same sprite renderer as captions), not an AI effect.
     * The default copy is the short [APEX_WATERMARK_DEFAULT_TEXT] ("ApexStudio");
     * the previous "A ApexStudio 4K" baked-in spelling was removed.
     */
    internal fun buildApexWatermarkExportEffects(
        aspectRatio: Float
    ): List<androidx.media3.common.Effect> {
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) return emptyList()
        return listOf(
            TextOverlayGlEffect(
                context,
                TextOverlay(
                    id = APEX_WATERMARK_OVERLAY_ID,
                    text = APEX_WATERMARK_DEFAULT_TEXT,
                    x = 0.97f,
                    y = 0.048f,
                    sizeScale = 0.36f,
                    colorArgb = 0xFFFFFFFFL,
                    fontFamily = "sans",
                    isBold = true,
                    startMs = 0L,
                    endMs = Long.MAX_VALUE,
                    opacity = 0.82f,
                    textAlign = "RIGHT"
                ),
                aspectRatio
            )
        )
    }

    /**
     * User watermark (Watermark tool) baked into the export. Text presets render
     * through the same sprite renderer as captions so preview == export; PNG/custom
     * image presets render as a static bitmap overlay. Geometry is normalised to the
     * output frame via [WatermarkLayout.origin].
     *
     * Export limitation (documented in README): Media3 static overlays cannot animate,
     * so watermark animation (fade/slide/pulse/shimmer/bounce) is preview-only and is
     * baked statically (opacity applied, no motion) in the export. Nothing is forced:
     * default is None/off until the user picks Text/PNG/Custom.
     */
    internal fun buildUserWatermarkExportEffects(
        watermark: com.apexstudio.app.domain.model.WatermarkSettings,
        aspectRatio: Float
    ): List<androidx.media3.common.Effect> {
        if (!watermark.enabled || watermark.presetId == com.apexstudio.app.domain.model.WATERMARK_NONE_ID) {
            return emptyList()
        }
        if (!aspectRatio.isFinite() || aspectRatio <= 0f) return emptyList()
        val settings = watermark.sanitized()
        val text = settings.text.takeIf { it.isNotEmpty() } ?: "ApexStudio"
        // PNG designs (built-in badge/gradient/... or a custom PNG) render through
        // WatermarkGlEffect: same bitmap, geometry and animation clock the preview
        // uses, so the exported watermark animates and sits exactly like the preview.
        // The old static BitmapOverlay had wrong Y-anchor (bottom instead of top) and
        // no animation (Prince, 2 Jan 2027).
        if (settings.isImageKind()) {
            val bitmap: android.graphics.Bitmap? = when (settings.kind) {
                com.apexstudio.app.domain.model.WatermarkKind.CUSTOM ->
                    decodeCustomWatermarkBitmap(settings.customPngUri)
                else -> {
                    val design = settings.selectedPngDesign()
                        ?: com.apexstudio.app.domain.model.WatermarkPngDesigns.find(
                            com.apexstudio.app.domain.model.WATERMARK_DEFAULT_PNG_DESIGN_ID
                        )
                    design?.let { com.apexstudio.app.data.export.WatermarkPngBitmapStore.bitmap(context, it) }
                }
            }
            if (bitmap != null && bitmap.width > 0 && bitmap.height > 0) {
                return listOf(
                    com.apexstudio.app.data.effect.WatermarkGlEffect(
                        context = context,
                        sourceBitmap = bitmap,
                        settings = settings,
                        aspectRatio = aspectRatio
                    )
                )
            }
            // Fall through to text only when the image cannot be decoded at all.
        }
        val sizeScale = (settings.size * 0.34f).coerceIn(0.1f, 2f)
        val (originX, originY) = com.apexstudio.app.domain.model.WatermarkLayout.origin(
            settings.position, settings.padding, sizeScale * 0.55f, sizeScale * 0.55f
        )
        val textAlign = when (settings.position) {
            com.apexstudio.app.domain.model.WatermarkPosition.TOP_LEFT,
            com.apexstudio.app.domain.model.WatermarkPosition.BOTTOM_LEFT -> "LEFT"
            com.apexstudio.app.domain.model.WatermarkPosition.TOP_RIGHT,
            com.apexstudio.app.domain.model.WatermarkPosition.BOTTOM_RIGHT -> "RIGHT"
            com.apexstudio.app.domain.model.WatermarkPosition.CENTRE -> "CENTER"
            else -> "CENTER"
        }
        val y = when (settings.position) {
            com.apexstudio.app.domain.model.WatermarkPosition.TOP_LEFT,
            com.apexstudio.app.domain.model.WatermarkPosition.TOP_RIGHT -> originY + 0.035f
            com.apexstudio.app.domain.model.WatermarkPosition.BOTTOM_LEFT,
            com.apexstudio.app.domain.model.WatermarkPosition.BOTTOM_RIGHT -> originY - 0.035f
            else -> originY
        }
        return listOf(
            com.apexstudio.app.data.effect.TextOverlayGlEffect(
                context,
                com.apexstudio.app.domain.model.TextOverlay(
                    id = "user-watermark",
                    text = text,
                    x = originX,
                    y = y.coerceIn(0f, 1f),
                    sizeScale = sizeScale,
                    colorArgb = 0xFFFFFFFFL,
                    fontFamily = "sans",
                    isBold = true,
                    startMs = 0L,
                    endMs = Long.MAX_VALUE,
                    opacity = settings.opacity,
                    textAlign = textAlign
                ),
                aspectRatio
            )
        )
    }

    private fun decodeCustomWatermarkBitmap(uri: String?): android.graphics.Bitmap? {
        if (uri.isNullOrBlank()) return null
        return try {
            val parsed = Uri.parse(uri)
            when {
                uri.startsWith("/") -> android.graphics.BitmapFactory.decodeFile(uri)
                parsed.scheme == "file" -> android.graphics.BitmapFactory.decodeFile(parsed.path)
                else -> context.contentResolver.openInputStream(parsed)
                    ?.use { android.graphics.BitmapFactory.decodeStream(it) }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Build fresh, independently processed Media3 items for either standalone or overlay audio. */
    internal fun buildPlacedAudioItems(
        config: ExportConfig,
        sources: List<AudioExportSource>,
        overlay: Boolean = false
    ): List<PlacedAudioItem> = sources.map { src ->
        val mediaItemBuilder = MediaItem.Builder().setUri(Uri.parse(src.uri))
        val retainedStartMs = src.trimStartMs.coerceAtLeast(0L)
        val retainedEndMs = src.trimEndMs.coerceAtLeast(0L)
        if (retainedStartMs > 0L || retainedEndMs > retainedStartMs) {
            val clippingBuilder = MediaItem.ClippingConfiguration.Builder()
            if (retainedStartMs > 0L) clippingBuilder.setStartPositionMs(retainedStartMs)
            if (retainedEndMs > retainedStartMs) clippingBuilder.setEndPositionMs(retainedEndMs)
            mediaItemBuilder.setClippingConfiguration(clippingBuilder.build())
        }
        // Overlay source gain is authoritative. Do not inherit the main V1 clip's
        // gain/mute, pitch or speed; each source's own speed curve and denoise remain.
        val itemBase = if (overlay) config.copy(
            clipSpeed = 1f, speedPoints = emptyList(), volume = 1f, pitchSemitones = 0f
        ) else config
        val itemConfig = audioConfigForSource(itemBase, src)
        val editedItem = EditedMediaItem.Builder(mediaItemBuilder.build())
            .setRemoveVideo(true)
            .setEffects(Effects(buildExportAudioProcessors(itemConfig, src), emptyList()))
            .build()
        PlacedAudioItem(editedItem, src.timelinePositionMs)
    }

    /**
     * Exports the project's audio as a standalone AAC (.m4a) timeline mix.
     * Each source gets an independent sequence, with a leading timeline gap
     * for its placement; Media3 mixes the overlapping audio streams while
     * retaining each item's trim, speed, gain, pitch and denoise processors.
     */
    fun startAudioExport(
        sources: List<AudioExportSource>,
        config: ExportConfig,
        outputFileName: String = "apex_studio_audio.m4a"
    ) {
        val run = reserveNonProjectExport(ExportProgressStage.AUDIO_PREPARATION) ?: return
        exportPreparationJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                if (sources.isEmpty()) {
                    throw IllegalArgumentException("No audio sources to export")
                }
                // OVERLAY does not retain the original video/image kind.
                // Probe containers so stills/silent videos cannot abort a mix.
                val selectedSources = selectAudioExportSources(sources) { uri ->
                    AudioExportSourceProbe.hasAudio(context, uri)
                }
                require(selectedSources.sources.isNotEmpty()) { "No readable audio sources to export" }

                val outputDir = File(context.getExternalFilesDir(null), "ApexStudio_Exports")
                outputDir.mkdirs()
                val outputFile = File(outputDir, outputFileName)

                val placedItems = buildPlacedAudioItems(config, selectedSources.sources)
                val composition = StandaloneAudioComposition.build(placedItems)
                currentCoroutineContext().ensureActive()

                var active: Transformer? = null
                startTransformerOnApplicationThread(factory = { Transformer.Builder(context)
                    .setLooper(Looper.getMainLooper())
                    .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (nonProjectRun !== run || !finishTransformerRun(active)) return
                            mainHandler.post {
                                if (nonProjectRun !== run) return@post
                                _exportState.value = ExportProgressState(
                                    isExporting = false,
                                    progress = 1f,
                                    stage = ExportProgressStage.COMPLETE,
                                    outputUri = Uri.fromFile(outputFile).toString(),
                                    warning = selectedSources.warning
                                )
                            }
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            if (nonProjectRun !== run || !finishTransformerRun(active)) return
                            mainHandler.post {
                                if (nonProjectRun !== run) return@post
                                _exportState.value = ExportProgressState(
                                    isExporting = false,
                                    progress = 0f,
                                    error = exportException.message ?: "Audio export failed"
                                )
                            }
                        }
                    })
                    .build()
                    .also { active = it }
                }, phase = ExportProgressStage.AUDIO_MIX, progressMapper = ::audioExportProgress,
                    start = { it.start(composition, outputFile.absolutePath) })
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.e(TAG, "startAudioExport failed", e)
                mainHandler.post {
                    if (nonProjectRun !== run) return@post
                    _exportState.value = ExportProgressState(
                        isExporting = false,
                        progress = 0f,
                        error = e.message ?: "Audio export failed"
                    )
                }
            }
        }
    }

    /**
     * Exports a multi-clip template timeline with transitions, filters, and audio tracks.
     */
    fun startTemplateExport(
        template: TimelineTemplate,
        outputFileName: String = "apex_template_export_${System.currentTimeMillis()}.mp4"
    ) {
        val run = reserveNonProjectExport() ?: return
        exportPreparationJob = CoroutineScope(Dispatchers.IO).launch {
            try {
                val templateManager = TimelineTemplateManager(context)
                val composition = templateManager.mapTemplateToComposition(template)

                val outputDir = File(context.getExternalFilesDir(null), "ApexStudio_Exports")
                outputDir.mkdirs()
                val outputFile = File(outputDir, outputFileName)
                currentCoroutineContext().ensureActive()

                startTransformerOnApplicationThread(
                    factory = { buildHardwareTransformer(ExportConfig(resolution = template.resolution), outputFile, run) },
                    start = { it.start(composition, outputFile.absolutePath) }
                )
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                Log.e(TAG, "startTemplateExport failed", e)
                mainHandler.post {
                    if (nonProjectRun !== run) return@post
                    _exportState.value = ExportProgressState(
                        isExporting = false,
                        progress = 0f,
                        error = e.message ?: "Template export failed"
                    )
                }
            }
        }
    }

    /** Render one shared standalone composition so overlay items retain timeline gaps/overlaps. */
    private suspend fun renderOverlayAudio(composition: Composition, outputFile: File) {
        outputFile.parentFile?.mkdirs()
        // Transformer expects to own its destination path; the temp-file reservation
        // prevents collisions between exports, but must be removed before start.
        if (outputFile.exists() && !outputFile.delete()) throw IllegalStateException("Cannot prepare overlay audio output")
        withContext(Dispatchers.Main.immediate) {
            awaitCancellableAudioRender { onCompleted, onFailure ->
                var active: Transformer? = null
                try {
                    active = Transformer.Builder(context)
                        .setLooper(Looper.getMainLooper())
                        .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
                        .addListener(object : Transformer.Listener {
                            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                if (overlayAudioTransformer === active) overlayAudioTransformer = null
                                onCompleted()
                            }
                            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                                if (overlayAudioTransformer === active) overlayAudioTransformer = null
                                onFailure(exportException)
                            }
                        }).build()
                    overlayAudioTransformer = active
                    active.start(composition, outputFile.absolutePath)
                    val renderer = requireNotNull(active)
                    val cancel: () -> Unit = {
                        // Media3 cancellation is main-looper confined; clean its partial target there too.
                        mainHandler.post {
                            try { renderer.cancel() } catch (_: Exception) {}
                            if (overlayAudioTransformer === renderer) overlayAudioTransformer = null
                            if (outputFile.exists()) outputFile.delete()
                        }
                    }
                    cancel
                } catch (failure: Exception) {
                    if (overlayAudioTransformer === active) overlayAudioTransformer = null
                    try { active?.cancel() } catch (_: Exception) {}
                    throw failure
                }
            }
        }
    }

    private fun mediaDurationMs(file: File): Long {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    private fun publishPostMixState(run: Any, owner: Job, state: ExportProgressState) {
        mainHandler.post {
            synchronized(projectRunLock) {
                if (!owner.isCancelled && postMixJob === owner && nonProjectRun === run) {
                    _exportState.value = state
                    if (!state.isExporting) nonProjectRun = null
                }
            }
        }
    }

    private fun publishNonProjectStage(
        run: Any,
        stage: ExportProgressStage,
        diagnostics: ExportDiagnosticTrace?,
        minimumProgress: Float? = null
    ) {
        val canPublishPhase = synchronized(projectRunLock) {
            val current = _exportState.value
            nonProjectRun === run && current.isExporting && canAdvanceExportStage(current.stage, stage)
        }
        if (canPublishPhase) {
            diagnostics?.phase(stage.diagnosticName)
        }
        mainHandler.post {
            synchronized(projectRunLock) {
                if (nonProjectRun === run) {
                    val current = _exportState.value
                    if (current.isExporting && canAdvanceExportStage(current.stage, stage)) {
                        _exportState.value = current.copy(
                            progress = minimumProgress?.let { maxOf(current.progress, it) } ?: current.progress,
                            stage = stage
                        )
                    }
                }
            }
        }
    }

    private fun publishNonProjectProgress(
        run: Any,
        progress: Float,
        expectedStage: ExportProgressStage = ExportProgressStage.FRAME_RATE_VERIFICATION
    ) {
        if (!progress.isFinite()) return
        mainHandler.post {
            synchronized(projectRunLock) {
                if (nonProjectRun === run) {
                    val current = _exportState.value
                    val next = nextVerificationProgress(
                        current.isExporting, current.stage, current.progress, progress, expectedStage
                    )
                    if (next != null) _exportState.value = current.copy(progress = next)
                }
            }
        }
    }

    /** Demuxes the completed output on a worker and returns only evidence-backed warnings. */
    private suspend fun validateEncodedOutput(
        outputFile: File,
        requestedFps: Int,
        transformerFrameCount: Int?,
        transformerDurationMs: Long?,
        diagnostics: ExportDiagnosticTrace?,
        config: ExportConfig,
        normalizeKnownCfrFasterSource: Boolean = false,
        frameRateProgressStart: Float = FINALIZATION_PROGRESS_START,
        onFrameRateVerificationStarted: () -> Unit = {},
        onFrameRateVerificationProgress: (Float) -> Unit = {}
    ): String? {
        var cfrNormalizationRequired = false
        val validationContext = currentCoroutineContext()
        try {
            val audit = inspectEncodedVideo(
                context = context,
                file = outputFile,
                requestedFps = requestedFps,
                transformerFrameCount = transformerFrameCount,
                transformerDurationMs = transformerDurationMs,
                cancellationCheck = { validationContext.ensureActive() }
            )
            if (com.apexstudio.app.domain.model.ExportResolution.canonical(config.resolution) == "8K") {
                check(config.videoMimeType in setOf(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_H265)) {
                    "8K output must use a supported H.264 or HEVC video MIME."
                }
                check(!config.videoEncoderName.isNullOrBlank()) {
                    "8K output must carry a capability-verified hardware encoder plan."
                }
                val (expectedWidth, expectedHeight) = AspectCropTransformation.targetSizeFor(
                    "8K", config.aspectRatio
                )
                val mismatch = eightKOutputFormatMismatch(
                    expectedMimeType = config.videoMimeType,
                    expectedWidth = expectedWidth,
                    expectedHeight = expectedHeight,
                    actualMimeType = audit.videoMimeType,
                    actualWidth = audit.videoWidth,
                    actualHeight = audit.videoHeight
                )
                if (mismatch != null) throw IllegalStateException(mismatch)
            }

            cfrNormalizationRequired = ExportCfrCadenceNormalizer.shouldNormalize(
                config, audit, verifiedFasterCfrSource = normalizeKnownCfrFasterSource
            )
            if (cfrNormalizationRequired &&
                !ExportCfrCadenceNormalizer.shouldRunSlowNormalization(config, audit)
            ) {
                // Fast finish (Prince, 16 Dec): no whole-video software
                // re-encode for a plain cadence miss. The rendered file
                // is kept as-is; audit above is metadata/demux only.
                diagnostics?.stage("cfr_slow_normalization_skipped", audit.diagnosticSummary())
                return "Video saved. It may not be perfectly smooth at ${effectiveExportFrameRate(config.fps)} FPS."
            }
            if (cfrNormalizationRequired) {
                val targetFps = effectiveExportFrameRate(config.fps)
                diagnostics?.stage("cfr${targetFps}_fallback_started", audit.diagnosticSummary())
                onFrameRateVerificationStarted()
                val blendFrames = ExportCfrCadenceNormalizer.shouldBlendFrames(config, audit)
                diagnostics?.stage(
                    "cfr${targetFps}_fallback_mode",
                    "ultraSmooth=${config.ultraSmooth} blendFrames=$blendFrames"
                )
                val candidate = try {
                    kotlinx.coroutines.withTimeout(
                        ExportCfrCadenceNormalizer.normalizationTimeoutMs(
                            checkNotNull(audit.outputDurationMs)
                        )
                    ) {
                        ExportCfrCadenceNormalizer.transcode(
                            inputFile = outputFile,
                            targetBitrate = exportTargetBitrate(config),
                            outputDurationMs = checkNotNull(audit.outputDurationMs),
                            targetFps = targetFps,
                            blendFrames = blendFrames,
                            finalizationProgressStart = frameRateProgressStart,
                            onProgress = onFrameRateVerificationProgress
                        )
                    }
                } catch (timeout: kotlinx.coroutines.TimeoutCancellationException) {
                    // Recovery: keep the rendered file, finish export.
                    // A user cancel also surfaces here only if the
                    // outer job is cancelled — rethrow that.
                    if (!validationContext.isActive) throw timeout
                    diagnostics?.stage("cfr_normalization_timeout", audit.diagnosticSummary())
                    return "Video saved. Smooth finishing took too long, so it was skipped."
                }
                try {
                    val candidateAudit = inspectEncodedVideo(
                        context = context,
                        file = candidate,
                        requestedFps = targetFps,
                        // The source transform's frame count is no longer comparable after frame generation.
                        transformerFrameCount = null,
                        transformerDurationMs = transformerDurationMs,
                        progressStart = frameRateProgressStart,
                        onProgress = onFrameRateVerificationProgress,
                        cancellationCheck = { validationContext.ensureActive() }
                    )
                    diagnostics?.stage("cfr${targetFps}_fallback_audited", candidateAudit.diagnosticSummary())
                    check(candidateAudit.videoMimeType == audit.videoMimeType &&
                        candidateAudit.videoWidth == audit.videoWidth &&
                        candidateAudit.videoHeight == audit.videoHeight
                    ) {
                        "The $targetFps fps conversion changed the rendered video format or dimensions."
                    }
                    val expectedDurationMs = audit.outputDurationMs ?: transformerDurationMs
                    val candidateDurationMs = candidateAudit.outputDurationMs
                    if (expectedDurationMs != null && candidateDurationMs != null) {
                        check(kotlin.math.abs(candidateDurationMs - expectedDurationMs) <= 150L) {
                            "The $targetFps fps conversion changed the rendered video duration."
                        }
                    }
                    val sourceVideoDurationMs = audit.outputDurationMs
                        ?: throw IllegalStateException("The source video duration could not be verified before $targetFps fps conversion.")
                    val verifiedCandidateDurationMs = candidateDurationMs
                        ?: throw IllegalStateException("The converted video duration could not be verified.")
                    val audioTrackCount = ExportCfrCadenceNormalizer.verifyAudioPreserved(
                        sourceFile = outputFile,
                        candidateFile = candidate,
                        sourceVideoDurationMs = sourceVideoDurationMs,
                        candidateVideoDurationMs = verifiedCandidateDurationMs,
                        targetFps = targetFps
                    )
                    diagnostics?.stage("cfr${targetFps}_fallback_audio_verified", "audioTracks=$audioTrackCount")
                    val candidateWarning = candidateAudit.warning
                    if (candidateWarning != null) {
                        throw IllegalStateException("The converted video failed its $targetFps fps audit: $candidateWarning")
                    }
                    val candidateCadenceError = if (targetFps == 60) {
                        candidateAudit.strict60FpsCadenceError
                    } else {
                        ExportCfrCadenceNormalizer.targetCadenceError(candidateAudit, targetFps)
                    }
                    if (candidateCadenceError != null) {
                        throw IllegalStateException("The converted video failed its $targetFps fps cadence audit: $candidateCadenceError")
                    }
                    val verifiedCandidateBytes = candidate.length()
                    validationContext.ensureActive()
                    ExportCfrCadenceNormalizer.replaceAtomically(candidate, outputFile, targetFps)
                    check(outputFile.isFile && outputFile.length() == verifiedCandidateBytes) {
                        "The verified $targetFps fps video could not be published intact."
                    }
                    ExportCfrCadenceNormalizer.verifyAudioTrackCount(
                        file = outputFile,
                        expectedTrackCount = audioTrackCount,
                        targetFps = targetFps
                    )
                    val publishedAudit = inspectEncodedVideo(
                        context = context,
                        file = outputFile,
                        requestedFps = targetFps,
                        transformerFrameCount = null,
                        transformerDurationMs = transformerDurationMs,
                        progressStart = frameRateProgressStart,
                        cancellationCheck = { validationContext.ensureActive() }
                    )
                    diagnostics?.stage(
                        "cfr${targetFps}_fallback_published_audited",
                        publishedAudit.diagnosticSummary()
                    )
                    check(publishedAudit.videoMimeType == candidateAudit.videoMimeType &&
                        publishedAudit.videoWidth == candidateAudit.videoWidth &&
                        publishedAudit.videoHeight == candidateAudit.videoHeight &&
                        publishedAudit.sampleCount == candidateAudit.sampleCount
                    ) {
                        "The published $targetFps fps video changed format, dimensions, or frame count."
                    }
                    val publishedDurationMs = publishedAudit.outputDurationMs
                        ?: throw IllegalStateException("The published $targetFps fps video duration could not be verified.")
                    check(kotlin.math.abs(publishedDurationMs - verifiedCandidateDurationMs) <= 150L) {
                        "The published $targetFps fps video duration changed after replacement."
                    }
                    publishedAudit.warning?.let { warning ->
                        throw IllegalStateException("The published video failed its $targetFps fps audit: $warning")
                    }
                    val publishedCadenceError = if (targetFps == 60) {
                        publishedAudit.strict60FpsCadenceError
                    } else {
                        ExportCfrCadenceNormalizer.targetCadenceError(publishedAudit, targetFps)
                    }
                    if (publishedCadenceError != null) {
                        throw IllegalStateException(
                            "The published video failed its $targetFps fps cadence audit: $publishedCadenceError"
                        )
                    }
                    check(outputFile.isFile && outputFile.length() == verifiedCandidateBytes) {
                        "The published $targetFps fps video changed while it was being audited."
                    }
                    diagnostics?.stage(
                        "cfr${targetFps}_fallback_completed",
                        "${candidateAudit.diagnosticSummary()} publishedOutputBytes=$verifiedCandidateBytes"
                    )
                    diagnostics?.stage("encoded_output_validated", candidateAudit.diagnosticSummary())
                    return null
                } finally {
                    if (candidate.exists()) candidate.delete()
                }
            }

            val warning = audit.warning
            // Plain finish, never a stuck/failed export for a cadence
            // warning alone (Prince, 16 Dec).
            if (warning != null) return "Video saved. It may not be perfectly smooth."
            diagnostics?.stage("encoded_output_validated", audit.diagnosticSummary())
            audit.outputDurationMs?.let { durationMs ->
                frameRateVerificationProgress(
                    encodedTimeMs = durationMs.toDouble(),
                    outputDurationMs = durationMs,
                    startProgress = frameRateProgressStart
                )?.let(onFrameRateVerificationProgress)
            }
            return warning
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            diagnostics?.stage("encoded_output_validation_failed", "failure=${failure.javaClass.simpleName}")
            if (com.apexstudio.app.domain.model.ExportResolution.canonical(config.resolution) == "8K") {
                throw IllegalStateException("8K export was blocked because its final video format could not be verified.", failure)
            }
            if ((config.fps == 60 || cfrNormalizationRequired) &&
                outputFile.isFile && outputFile.length() > 0L &&
                isPlayableVideoFile(outputFile)
            ) {
                // The rendered video itself is complete and readable;
                // only the extra fps conversion/verification failed.
                // Keep the video and finish with simple words instead
                // of a technical dead-end error (Prince, 16 Dec 2026:
                // "The 60 fps conversion changed the rendered video
                // format or dimensions."). The technical reason stays
                // in diagnostics/Logcat.
                diagnostics?.stage(
                    "cfr_conversion_failed_kept_rendered",
                    "failure=${failure.javaClass.simpleName} message=${failure.message}"
                )
                Log.w(TAG, "FPS conversion failed; keeping rendered export", failure)
                return "Video saved. It may not be perfectly smooth at " +
                    "${effectiveExportFrameRate(config.fps)} FPS."
            }
            Log.w(TAG, "Could not validate encoded export output", failure)
            return "Export finished, but its encoded video stream could not be validated."
        }
    }

    /** True only when the file demuxes as a video with a real duration. */
    private fun isPlayableVideoFile(file: java.io.File): Boolean {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            val hasVideo = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO
            ) == "yes"
            hasVideo && durationMs > 0L
        } catch (failure: Exception) {
            Log.w(TAG, "Kept-export playability check failed", failure)
            false
        } finally {
            runCatching { retriever.release() }
        }
    }

    internal fun buildHardwareTransformer(
        config: ExportConfig,
        outputFile: File,
        run: Any,
        musicMixTracks: List<com.apexstudio.app.domain.model.AudioTrack> = emptyList(),
        overlayAudioSources: List<AudioExportSource> = emptyList(),
        diagnostics: ExportDiagnosticTrace? = null,
        normalizeKnownCfrFasterSource: Boolean = false,
        verifiedCfrSourceRepeatIntervalUs: Long? = null
    ): Transformer {
        // Let Media3 negotiate the normal profile/level for standard exports.
        // 8K passes the exact hardware encoder verified by Export8kCapability.
        val encoderSettings = exportVideoEncoderSettings(config, verifiedCfrSourceRepeatIntervalUs)

        val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(encoderSettings)
            .setEnableFallback(false) // Never silently change the owner's requested output settings.
        config.videoEncoderName?.let { codecName ->
            encoderFactoryBuilder.setVideoEncoderSelector(
                encoderSelectorForPlan(ExportVideoEncoderPlan(config.videoMimeType, codecName))
            )
        }
        val encoderFactory = encoderFactoryBuilder.build()

        var active: Transformer? = null
        val transformerListener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                if (nonProjectRun !== run || !finishTransformerRun(active)) return
                diagnostics?.stage(
                    "video_transformer_completed",
                    "durationMs=${exportResult.durationMs} frames=${exportResult.videoFrameCount} outputBytes=${outputFile.length()}"
                )
                val frameRateProgressStart = if (musicMixTracks.isEmpty() && overlayAudioSources.isEmpty()) {
                    FINALIZATION_PROGRESS_START
                } else {
                    0.97f
                }
                val outputValidation: suspend (ExportProgressStage, Float) -> String? = { verificationStage, verificationProgressStart ->
                    val durationCorrection = if (
                        exportResult.durationMs > 0L && outputFile.isFile && outputFile.length() > 0L
                    ) {
                        val validationContext = currentCoroutineContext()
                        Mp4VideoTailDurationNormalizer.normalize(
                            outputFile,
                            exportResult.durationMs
                        ) { validationContext.ensureActive() }
                    } else null
                    diagnostics?.stage(
                        "selected_video_duration_finalized",
                        durationCorrection?.let {
                            "applied=${it.changed} videoBeforeUs=${it.sourceVideoDurationUs} " +
                                "videoAfterUs=${it.outputVideoDurationUs} targetMs=${exportResult.durationMs} " +
                                "lastVideoPtsUs=${it.lastVideoPresentationTimeUs} samplesCopied=${it.copiedSampleCount}"
                        } ?: "applied=false skipped=synthetic_or_unusable_output targetMs=${exportResult.durationMs}"
                    )
                    validateEncodedOutput(
                        outputFile, config.fps, exportResult.videoFrameCount,
                        exportResult.durationMs, diagnostics, config,
                        normalizeKnownCfrFasterSource = normalizeKnownCfrFasterSource,
                        frameRateProgressStart = verificationProgressStart,
                        onFrameRateVerificationStarted = {
                            publishNonProjectStage(
                                run, verificationStage, diagnostics, verificationProgressStart
                            )
                        },
                        onFrameRateVerificationProgress = { progress ->
                            publishNonProjectProgress(run, progress, verificationStage)
                        }
                    )
                }
                if (musicMixTracks.isEmpty() && overlayAudioSources.isEmpty()) {
                    val outputUri = Uri.fromFile(outputFile).toString()
                    publishNonProjectStage(run, ExportProgressStage.FRAME_RATE_VERIFICATION, diagnostics, FINALIZATION_PROGRESS_START)
                    postMixJob?.cancel()
                    val validationJob = CoroutineScope(Dispatchers.IO).launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                        val owner = currentCoroutineContext().job
                        val validationWarning = try {
                            outputValidation(ExportProgressStage.FRAME_RATE_VERIFICATION, frameRateProgressStart)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            diagnostics?.failPhase("cancelled=true")
                            if (outputFile.exists()) outputFile.delete()
                            throw cancelled
                        } catch (failure: Exception) {
                            diagnostics?.failPhase("video_duration_finalization_failed=true")
                            diagnostics?.stage("video_duration_finalization_failed", "failure=${failure.javaClass.simpleName}")
                            if (outputFile.exists()) outputFile.delete()
                            publishPostMixState(run, owner, ExportProgressState(
                                error = failure.message ?: "Could not finalize exported video duration"
                            ))
                            return@launch
                        }
                        publishNonProjectStage(run, ExportProgressStage.FINALIZATION, diagnostics, 0.99f)
                        diagnostics?.phase(null)
                        diagnostics?.stage("export_completed")
                        val outputSummary = inspectActualExportSummary(outputFile, config.hdrOutputMode)
                        val hdrMismatchWarning = if (outputSummary != null && !outputSummary.matchedRequestedMode && config.hdrOutputMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
                            "Output was encoded as ${outputSummary.formatLabel}, not ${config.hdrOutputMode.label}."
                        } else null
                        publishPostMixState(run, owner, ExportProgressState(
                            isExporting = false,
                            progress = 1f,
                            stage = ExportProgressStage.COMPLETE,
                            outputUri = outputUri,
                            warning = listOfNotNull(validationWarning, hdrMismatchWarning).distinct().joinToString(" ").ifBlank { null },
                            actualExportSummary = outputSummary
                        ))
                    }
                    postMixJob = validationJob
                    validationJob.start()
                    return
                }
                diagnostics?.stage(
                    "post_mix_started",
                    "musicTracks=${musicMixTracks.size} overlaySources=${overlayAudioSources.size}"
                )
                publishNonProjectStage(run, ExportProgressStage.VIDEO_OUTPUT_VERIFICATION, diagnostics, 0.97f)
                postMixJob?.cancel()
                postMixJob = CoroutineScope(Dispatchers.IO).launch {
                    val mixContext = currentCoroutineContext()
                    val owner = mixContext.job
                    var videoValidationWarning = try {
                        outputValidation(ExportProgressStage.VIDEO_OUTPUT_VERIFICATION, frameRateProgressStart)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        if (outputFile.exists()) outputFile.delete()
                        throw cancelled
                    } catch (failure: Exception) {
                        diagnostics?.failPhase("video_duration_finalization_failed=true")
                        diagnostics?.stage("video_duration_finalization_failed", "failure=${failure.javaClass.simpleName}")
                        if (outputFile.exists()) outputFile.delete()
                        publishPostMixState(run, owner, ExportProgressState(
                            error = failure.message ?: "Could not finalize exported video duration"
                        ))
                        return@launch
                    }
                    publishNonProjectStage(run, ExportProgressStage.AUDIO_PREPARATION, diagnostics, 0.97f)
                    val mixedFile = File(outputFile.parentFile, outputFile.nameWithoutExtension + "_music.mp4")
                    var preparedOverlay: File? = null
                    var overlayWarning: String? = null
                    try {
                        var overlayTrack: com.apexstudio.app.domain.model.AudioTrack? = null
                        if (overlayAudioSources.isNotEmpty()) {
                            try {
                                diagnostics?.stage("overlay_audio_prepare_started", "sources=${overlayAudioSources.size}")
                                val probed = selectAudioExportSources(overlayAudioSources) { uri ->
                                    AudioExportSourceProbe.hasAudio(context, uri)
                                }
                                // Avoid asking Transformer to materialize arbitrarily long leading
                                // gaps for sources that cannot intersect the rendered video.
                                val durationCapMs = exportResult.durationMs.takeIf { it > 0L }
                                val durationSelection = selectOverlayAudioWithinDuration(
                                    probed.sources, durationCapMs
                                )
                                val inRangeSources = durationSelection.sources
                                val outOfRange = durationSelection.omittedCount
                                val rangeWarning = if (outOfRange > 0) {
                                    "$outOfRange overlay audio source(s) starting after the rendered video were omitted."
                                } else null
                                overlayWarning = listOfNotNull(probed.warning, rangeWarning).joinToString(" ").ifBlank { null }
                                if (inRangeSources.isEmpty()) {
                                    if (overlayWarning == null) overlayWarning = "Overlay audio could not be prepared; original video audio was retained."
                                } else {
                                    val items = buildPlacedAudioItems(ExportConfig(), inRangeSources, overlay = true)
                                    val composition = StandaloneAudioComposition.build(items)
                                    val outputDir = outputFile.parentFile ?: throw IllegalStateException("Missing export directory")
                                    val overlayTemp = File.createTempFile("apex_overlay_", ".m4a", outputDir)
                                    preparedOverlay = overlayTemp
                                    renderOverlayAudio(composition, overlayTemp)
                                    val durationMs = mediaDurationMs(overlayTemp)
                                    if (durationMs <= 0L) throw IllegalStateException("Prepared overlay audio has no readable duration")
                                    diagnostics?.stage("overlay_audio_prepare_completed", "durationMs=$durationMs")
                                    overlayTrack = com.apexstudio.app.domain.model.AudioTrack(
                                        id = "export_overlay_audio",
                                        name = "Overlay audio",
                                        uri = Uri.fromFile(overlayTemp).toString(),
                                        volume = 1f,
                                        trimEndMs = durationMs
                                    )
                                    // Keep source-probe and duration-cap warnings alongside the mix result.
                                }
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                Log.w(TAG, "Overlay audio preparation failed; retaining rendered video audio", failure)
                                overlayWarning = "Overlay audio could not be prepared; original video audio was retained."
                            }
                        }
                        val tracks = musicMixTracks + listOfNotNull(overlayTrack)
                        if (tracks.isEmpty()) {
                            publishNonProjectStage(run, ExportProgressStage.FINALIZATION, diagnostics, 0.99f)
                            diagnostics?.phase(null)
                            diagnostics?.stage("export_completed")
                            publishPostMixState(run, owner, ExportProgressState(
                                    isExporting = false, progress = 1f, stage = ExportProgressStage.COMPLETE,
                                    outputUri = Uri.fromFile(outputFile).toString(),
                                    warning = listOfNotNull(videoValidationWarning, overlayWarning).distinct().joinToString(" ").ifBlank { null }
                                ))
                            return@launch
                        }
                        mixContext.ensureActive()
                        diagnostics?.stage("music_audio_mix_started", "tracks=${tracks.size}")
                        val result = MusicExportMixer.mixMusicIntoVideo(
                            context, outputFile, tracks, mixedFile,
                            onStage = { stage ->
                                publishNonProjectStage(run, stage, diagnostics, stageProgressFloor(stage))
                            }
                        ) { mixContext.ensureActive() }
                        mixContext.ensureActive()
                        diagnostics?.stage(
                            "music_audio_mix_completed",
                            "mixedTracks=${result.mixedTracks} skippedTracks=${result.skippedTracks} outputBytes=${mixedFile.length()}"
                        )
                        publishNonProjectStage(run, ExportProgressStage.FRAME_RATE_VERIFICATION, diagnostics, 0.97f)
                        Log.i(TAG, "Audio mix done: ${result.mixedTracks} mixed, ${result.skippedTracks} skipped")
                        val mixedDurationCorrection = Mp4VideoTailDurationNormalizer.normalize(
                            mixedFile,
                            exportResult.durationMs
                        ) { mixContext.ensureActive() }
                        diagnostics?.stage(
                            "post_mix_video_duration_finalized",
                            "applied=${mixedDurationCorrection.changed} videoBeforeUs=${mixedDurationCorrection.sourceVideoDurationUs} " +
                                "videoAfterUs=${mixedDurationCorrection.outputVideoDurationUs} targetMs=${exportResult.durationMs} " +
                                "lastVideoPtsUs=${mixedDurationCorrection.lastVideoPresentationTimeUs} " +
                                "samplesCopied=${mixedDurationCorrection.copiedSampleCount}"
                        )
                        val mixedOutputWarning = validateEncodedOutput(
                            mixedFile, config.fps, exportResult.videoFrameCount,
                            exportResult.durationMs, diagnostics, config,
                            normalizeKnownCfrFasterSource = normalizeKnownCfrFasterSource,
                            frameRateProgressStart = 0.97f,
                            onFrameRateVerificationStarted = {
                                publishNonProjectStage(
                                    run, ExportProgressStage.FRAME_RATE_VERIFICATION,
                                    diagnostics, 0.97f
                                )
                            },
                            onFrameRateVerificationProgress = { progress ->
                                publishNonProjectProgress(run, progress)
                            }
                        )
                        publishNonProjectStage(run, ExportProgressStage.FINALIZATION, diagnostics, 0.99f)
                        videoValidationWarning = listOfNotNull(videoValidationWarning, mixedOutputWarning)
                            .distinct().joinToString(" ").ifBlank { null }
                        if (!outputFile.delete()) Log.w(TAG, "Could not delete intermediate export file")
                        val mixWarning = result.warning ?: AudioMixExportNotice.forSkippedTracks(result.skippedTracks)
                        diagnostics?.phase(null)
                        diagnostics?.stage("export_completed")
                        val mixedSummary = inspectActualExportSummary(mixedFile, config.hdrOutputMode)
                        val mixedHdrWarning = if (mixedSummary != null && !mixedSummary.matchedRequestedMode && config.hdrOutputMode != com.apexstudio.app.domain.model.HdrOutputMode.SDR) {
                            "Output was encoded as ${mixedSummary.formatLabel}, not ${config.hdrOutputMode.label}."
                        } else null
                        publishPostMixState(run, owner, ExportProgressState(
                                isExporting = false, progress = 1f, stage = ExportProgressStage.COMPLETE,
                                outputUri = Uri.fromFile(mixedFile).toString(),
                                warning = listOfNotNull(videoValidationWarning, overlayWarning, mixWarning, mixedHdrWarning).distinct().joinToString(" ").ifBlank { null },
                                actualExportSummary = mixedSummary
                            ))
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        diagnostics?.failPhase("cancelled=true")
                        if (mixedFile.exists()) mixedFile.delete()
                        if (outputFile.exists()) outputFile.delete()
                        throw cancelled
                    } catch (e: Exception) {
                        diagnostics?.failPhase("failure=${e.javaClass.simpleName}")
                        diagnostics?.stage("post_mix_failed", "failure=${e.javaClass.simpleName}")
                        Log.w(TAG, "Audio mix failed; keeping video without postmix audio", e)
                        if (mixedFile.exists() && !mixedFile.delete()) Log.w(TAG, "Could not delete partial mixed file")
                        val warning = listOfNotNull(videoValidationWarning, overlayWarning, AudioMixExportNotice.MIX_FAILED).distinct().joinToString(" ")
                        publishNonProjectStage(run, ExportProgressStage.FINALIZATION, diagnostics, 0.99f)
                        diagnostics?.phase(null)
                        diagnostics?.stage("export_completed", "audioMix=failed")
                        val fallbackSummary = inspectActualExportSummary(outputFile, config.hdrOutputMode)
                        publishPostMixState(run, owner, ExportProgressState(
                                isExporting = false, progress = 1f, stage = ExportProgressStage.COMPLETE,
                                outputUri = Uri.fromFile(outputFile).toString(),
                                warning = warning,
                                actualExportSummary = fallbackSummary
                            ))
                    } finally {
                        preparedOverlay?.let { temp ->
                            if (temp.exists() && !temp.delete()) Log.w(TAG, "Could not delete prepared overlay audio")
                        }
                    }
                }
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                if (nonProjectRun !== run || !finishTransformerRun(active)) return
                diagnostics?.failPhase("errorCode=${exportException.errorCodeName}")
                diagnostics?.stage(
                    "video_transformer_failed",
                    "errorCode=${exportException.errorCodeName} errorType=${exportException.cause?.javaClass?.simpleName} " +
                        "message=${exportException.message}"
                )
                mainHandler.post {
                    if (nonProjectRun !== run) return@post
                    _exportState.value = ExportProgressState(
                        isExporting = false,
                        progress = 0f,
                        error = videoExportFailureMessage(exportException)
                    )
                }
            }
        }

        return Transformer.Builder(context)
            .setLooper(Looper.getMainLooper())
            .setVideoMimeType(config.videoMimeType)
            .setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .addListener(transformerListener)
            .build()
            .also { active = it }
    }

    /** Terminal callbacks must retire only their own renderer, so retry is possible. */
    internal fun finishTransformerRun(active: Transformer?): Boolean {
        if (active == null || transformer !== active) return false
        progressJob?.cancel()
        progressJob = null
        transformer = null
        return true
    }

    /** Media3 start/getProgress/cancel all require its configured application looper. */
    internal suspend fun startTransformerOnApplicationThread(
        factory: () -> Transformer,
        diagnostics: ExportDiagnosticTrace? = null,
        phase: ExportProgressStage? = ExportProgressStage.VIDEO_RENDER,
        progressMapper: (Float) -> Float = ::videoRenderProgress,
        start: (Transformer) -> Unit
    ) = withContext(Dispatchers.Main.immediate) {
        val active = factory()
        transformer = active
        try {
            phase?.let {
                diagnostics?.phase(it.diagnosticName)
                _exportState.value = _exportState.value.copy(stage = it)
            }
            start(active)
            diagnostics?.stage("video_transformer_started")
            startProgressTracking(active, diagnostics, progressMapper = progressMapper)
        } catch (failure: Exception) {
            if (transformer === active) transformer = null
            try { active.cancel() } catch (cleanup: Exception) { failure.addSuppressed(cleanup) }
            throw failure
        }
    }

    private fun startProgressTracking(
        activeTransformer: Transformer,
        diagnostics: ExportDiagnosticTrace? = null,
        progressMapper: (Float) -> Float = ::videoRenderProgress,
        onProgress: ((Float) -> Unit)? = null
    ) {
        progressJob?.cancel()
        val progressHolder = ProgressHolder()
        progressJob = CoroutineScope(Dispatchers.Main.immediate).launch {
            while (_exportState.value.isExporting && this@ExportEngine.transformer === activeTransformer) {
                val pState = activeTransformer.getProgress(progressHolder)
                if (pState == Transformer.PROGRESS_STATE_AVAILABLE) {
                    diagnostics?.progress(progressHolder.progress)
                    val p = progressMapper(progressHolder.progress / 100f)
                    if (onProgress != null) onProgress(p)
                    else _exportState.value = _exportState.value.copy(progress = p)
                }
                delay(100)
            }
        }
    }

    /**
     * The AR Face festival banner text (e.g. "Happy Ganesh Chaturthi")
     * is previewed as a bottom banner by [ArFaceFilterOverlay]; bake it
     * into the export as a caption overlay so it survives, matching the
     * preview. Non-festival AR filters return null.
     */
    private fun buildArGreetingOverlay(config: ExportConfig): TextOverlay? {
        if (config.arFilterIntensity <= 0f) return null
        val preset = ArFilterCatalog.getFilterById(config.arFilterId) ?: return null
        if (!preset.hasEditableText) return null
        val greeting = config.arFilterCustomText.ifBlank { preset.defaultGreetingText }
        if (greeting.isBlank()) return null
        return TextOverlay(
            id = "ar_greeting_${preset.id}",
            text = "✨ $greeting ✨",
            x = 0.5f,
            y = 0.88f,
            sizeScale = 1f,
            colorArgb = 0xFFFFFDFAL,
            bgArgb = 0xE6C2410CL,
            isBold = true
        )
    }

    private fun queryAspectRatio(inputUri: String): Float = try {
        val retriever = android.media.MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(inputUri))
            val w = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH
            )?.toIntOrNull() ?: 0
            val h = retriever.extractMetadata(
                android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT
            )?.toIntOrNull() ?: 0
            if (w > 0 && h > 0) w.toFloat() / h.toFloat() else 16f / 9f
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    } catch (e: Exception) {
        Log.w(TAG, "queryAspectRatio failed for $inputUri", e)
        16f / 9f
    }

    fun cancelExport() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { cancelExport() }
            return
        }
        progressJob?.cancel()
        progressJob = null
        nonProjectRun = null
        exportPreparationJob?.cancel()
        exportPreparationJob = null
        postMixJob?.cancel()
        postMixJob = null
        synchronized(projectRunLock) {
            projectRun?.cancelled?.set(true)
            projectRun = null
            projectExportJob?.cancel()
            projectExportJob = null
        }
        try { overlayAudioTransformer?.cancel() } catch (_: Exception) {}
        overlayAudioTransformer = null
        val renderer = transformer
        transformer = null
        try { renderer?.cancel() } catch (failure: Exception) { Log.w(TAG, "Export cancellation cleanup failed", failure) }
        _exportState.value = ExportProgressState()
    }

    /**
     * Cancels exports and joins coroutine-backed writers.
     *
     * @return true only when no Media3 Transformer was active at cancellation time. Media3 does not
     * guarantee a terminal listener callback after cancellation, so callers must not delete files
     * owned by this engine when this returns false.
     */
    internal suspend fun cancelExportAndAwait(): Boolean =
        withContext(kotlinx.coroutines.NonCancellable + Dispatchers.Main.immediate) {
            val hadActiveTransformer = transformer != null || overlayAudioTransformer != null
            val writers = listOfNotNull(
                progressJob,
                exportPreparationJob,
                postMixJob,
                synchronized(projectRunLock) { projectExportJob }
            ).distinct()
            cancelExport()
            writers.forEach { it.join() }
            !hadActiveTransformer
        }

    /** Backwards-compatible name for existing project-export comparison tests. */
    internal suspend fun cancelProjectExportAndAwait(): Boolean = cancelExportAndAwait()

    fun release() {
        cancelExport()
    }
}
