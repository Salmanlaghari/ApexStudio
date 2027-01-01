package com.apexstudio.app.domain.model

import androidx.annotation.FloatRange
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.serialization.Serializable
import kotlin.math.pow
import com.apexstudio.app.domain.model.timeline.FloatType
import com.apexstudio.app.domain.model.timeline.Interpolator
import com.apexstudio.app.domain.model.timeline.Keyframe as TimelineKeyframe
import com.apexstudio.app.domain.model.timeline.Timeline
import com.apexstudio.app.domain.model.timeline.AndroidUriSerializer
import com.apexstudio.app.domain.model.timeline.ComposeColorSerializer

/** How a main-track video is placed inside the fixed project composition frame. */
@Serializable
enum class VideoFitMode { FIT, COVER }

/** Normalized top-left-origin crop window persisted with a video clip. */
@Serializable
data class VideoCropSettings(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f,
    /** One of the ids in VideoCropPreset; "free" is the default. */
    val presetId: String = "free"
) {
    val width: Float get() = (right - left).coerceAtLeast(0.01f)
    val height: Float get() = (bottom - top).coerceAtLeast(0.01f)
    val isFullFrame: Boolean
        get() = left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    fun sanitized(): VideoCropSettings {
        // NaN survives coerceIn and would poison GL transforms, overlay bounds and hit testing.
        // Restore malformed geometry as an untouched frame, not an invisible layer.
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return VideoCropSettings()
        }
        val l = left.coerceIn(0f, 0.99f)
        val t = top.coerceIn(0f, 0.99f)
        val r = right.coerceIn(l + 0.01f, 1f)
        val b = bottom.coerceIn(t + 0.01f, 1f)
        return copy(left = l, top = t, right = r, bottom = b)
    }
}

/** One deterministic visual effect applied over an absolute source-media time range. */
@Serializable
data class WorkspaceEffect(
    /** Stable preset id from [WorkspaceEffectPresets]. */
    val id: String,
    /** Inclusive absolute source timestamp in milliseconds. */
    val startMs: Long,
    /** Exclusive absolute source timestamp in milliseconds. */
    val endMs: Long,
    /** Blend/strength amount, clamped to 0..1 by the renderer. */
    val intensity: Float = 1f,
    /** Exposure correction in stops; zero preserves every legacy saved effect. */
    val exposure: Float = 0f,
    /** Contrast multiplier; one is the neutral setting. */
    val contrast: Float = 1f,
    /** Saturation multiplier; one is the neutral setting. */
    val saturation: Float = 1f,
    /** Bloom strength 0..1 (bright-pass glow); zero preserves legacy rendering. */
    val bloom: Float = 0f,
    /** Film grain strength 0..1; zero preserves legacy rendering. */
    val grain: Float = 0f,
    /** Colour temperature -1 (cool) .. +1 (warm); zero is neutral. */
    val temperature: Float = 0f,
    /**
     * On/off switch in the clip's effect stack ("Effects on this clip").
     * A switched-off effect stays in the list with its settings kept, but
     * neither preview nor export renders it. Defaults to true so projects
     * saved before the stack existed deserialise unchanged.
     */
    val enabled: Boolean = true,
    /**
     * Dash Magnifier manual controls, each 0..1 (shown as 0-100 sliders).
     * Only read by the dash_magnifier shader branch; the defaults are the
     * centred lens Prince asked for, so rows saved before this effect
     * existed deserialise unchanged and every other effect ignores them.
     */
    /** Lens size + magnification: 0 = small/1.0x, 0.5 = ~40% frame width/1.5x, 1 = large/2.0x. */
    val dashFactor: Float = 0.5f,
    /** Lens centre height: 0 = near bottom, 0.5 = centre, 1 = near top. */
    val dashVertical: Float = 0.5f,
    /** Lens centre sideways: 0 = near left, 0.5 = centre, 1 = near right. */
    val dashHorizontal: Float = 0.5f,
    /** Blur outside the lens: 0 = sharp everywhere, 1 = strongest spotlight blur. */
    val dashBlur: Float = 0.35f
)

/** Strict persisted-value validation shared by apply and export preflights. */
fun WorkspaceEffect.hasValidParameters(durationMs: Long? = null): Boolean =
    id in WorkspaceEffectPresets.all &&
        startMs >= 0L && endMs > startMs && (durationMs == null || endMs <= durationMs) &&
        intensity.isFinite() && intensity in 0f..1f &&
        exposure.isFinite() && exposure in -2f..2f &&
        contrast.isFinite() && contrast in 0.5f..1.5f &&
        saturation.isFinite() && saturation in 0f..2f &&
        bloom.isFinite() && bloom in 0f..1f &&
        grain.isFinite() && grain in 0f..1f &&
        temperature.isFinite() && temperature in -1f..1f &&
        dashFactor.isFinite() && dashFactor in 0f..1f &&
        dashVertical.isFinite() && dashVertical in 0f..1f &&
        dashHorizontal.isFinite() && dashHorizontal in 0f..1f &&
        dashBlur.isFinite() && dashBlur in 0f..1f

/** Preset ids supported by the shared preview/export GL renderer. */
object WorkspaceEffectPresets {
    const val MONO = "mono"
    const val WARM = "warm"
    const val PIXELATE = "pixelate"
    const val SPLIT_2 = "split2"
    const val SPLIT_3 = "split3"
    const val CARTOON = "cartoon"
    const val BUBBLE = "bubble"
    const val HEARTS = "hearts"
    const val HEARTBEAT = "heartbeat"
    const val ICE = "ice"
    const val VFX_CHROMATIC_SPLIT = "vfx_chromatic_split"
    const val VFX_SCAN_GLITCH = "vfx_scan_glitch"
    const val VFX_LIGHT_LEAK = "vfx_light_leak"
    const val VFX_VIGNETTE = "vfx_vignette"
    const val VFX_EDGE_GLOW = "vfx_edge_glow"

    // Original, offline color looks (not LUT downloads or third-party presets).
    const val FILTER_SOFT_WARM = "filter_soft_warm"
    const val FILTER_COOL = "filter_cool"
    const val FILTER_FADED = "filter_faded"
    const val FILTER_AMBER = "filter_amber"
    const val FILTER_ROSE = "filter_rose"
    const val FILTER_MINT = "filter_mint"
    const val FILTER_TEAL_ORANGE = "filter_teal_orange"
    const val FILTER_CRISP = "filter_crisp"
    const val FILTER_MATTE = "filter_matte"
    const val FILTER_BW_CONTRAST = "filter_bw_contrast"
    const val FILTER_SEPIA = "filter_sepia"
    const val FILTER_LAVENDER = "filter_lavender"

    // Studio pages (Play promo screenshots made real): deterministic GLSL
    // looks rendered by the same shared preview/export shader. "Smart"
    // effects are classical processing only — no generative AI, no face
    // detection, no segmentation claims.
    const val NEON_GLOW = "studio_neon_glow"
    const val CINEMATIC_FILM = "studio_cinematic_film"
    const val SOFT_BOKEH = "studio_soft_bokeh"
    const val CYBERPUNK_GLOW = "studio_cyberpunk_glow"
    const val SMOKE_FOG = "studio_smoke_fog"
    const val PORTRAIT_ENHANCE = "studio_portrait_enhance"
    const val BACKGROUND_BLUR = "studio_background_blur"
    const val DRAMATIC_LIGHTING = "studio_dramatic_lighting"
    const val CINEMATIC_NOIR = "studio_cinematic_noir"
    const val RETRO_35MM = "studio_retro_35mm"
    const val DREAMY_GLOW = "studio_dreamy_glow"
    const val COOL_BLUE = "studio_cool_blue"

    // Node-graph "Colour adjust" node: a neutral stage whose picture is
    // changed only by the WorkspaceEffect grade params (exposure /
    // contrast / saturation / bloom / grain / temperature). Same shared
    // preview/export shader, kind 41 = pass the input through, then grade.
    const val COLOUR_ADJUST = "colour_adjust"

    // Dash Magnifier: original animated dashed-lens magnifier (kind 42 in
    // the shared shader). A ranged stack row like every other workspace
    // effect, plus its own purple timeline segment; the four manual
    // controls live on WorkspaceEffect.dash* fields.
    const val DASH_MAGNIFIER = "dash_magnifier"

    // Prince screenshot design effects: real GLSL looks from the
    // shared workspace renderer, each mapped to an existing kind so
    // preview and export render them identically. Kind assignments are
    // additive and never renumber existing entries.
    const val FX_1994 = "fx_1994"
    const val FX_3D_GLASSES = "fx_3d_glasses"
    const val FX_ACID_BLOTTER = "fx_acid_blotter"
    const val FX_APP_WINDOW = "fx_app_window"
    const val FX_AURA = "fx_aura"
    const val FX_BLURRED = "fx_blurred"
    const val FX_CAMERA_SHAKE = "fx_camera_shake"

    /** These are lightweight GLSL looks, not neural filters, face tracking, or imported art. */
    val all: Set<String> = setOf(
        MONO, WARM, PIXELATE, SPLIT_2, SPLIT_3, CARTOON, BUBBLE, HEARTS, HEARTBEAT, ICE,
        VFX_CHROMATIC_SPLIT, VFX_SCAN_GLITCH, VFX_LIGHT_LEAK, VFX_VIGNETTE, VFX_EDGE_GLOW,
        FILTER_SOFT_WARM, FILTER_COOL, FILTER_FADED, FILTER_AMBER, FILTER_ROSE, FILTER_MINT,
        FILTER_TEAL_ORANGE, FILTER_CRISP, FILTER_MATTE, FILTER_BW_CONTRAST, FILTER_SEPIA, FILTER_LAVENDER,
        NEON_GLOW, CINEMATIC_FILM, SOFT_BOKEH, CYBERPUNK_GLOW, SMOKE_FOG,
        PORTRAIT_ENHANCE, BACKGROUND_BLUR, DRAMATIC_LIGHTING,
        CINEMATIC_NOIR, RETRO_35MM, DREAMY_GLOW, COOL_BLUE,
        COLOUR_ADJUST, DASH_MAGNIFIER,
        FX_1994, FX_3D_GLASSES, FX_ACID_BLOTTER, FX_APP_WINDOW, FX_AURA, FX_BLURRED, FX_CAMERA_SHAKE
    ) + WorkspaceFilterPresetAdditions.ids

    val filterIds: Set<String> = setOf(
        FILTER_SOFT_WARM, FILTER_COOL, FILTER_FADED, FILTER_AMBER, FILTER_ROSE, FILTER_MINT,
        FILTER_TEAL_ORANGE, FILTER_CRISP, FILTER_MATTE, FILTER_BW_CONTRAST, FILTER_SEPIA, FILTER_LAVENDER,
        CINEMATIC_NOIR, RETRO_35MM, DREAMY_GLOW, COOL_BLUE
    ) + WorkspaceFilterPresetAdditions.ids

    fun label(id: String): String = when (id) {
        MONO -> "Monochrome"
        WARM -> "Warm"
        PIXELATE -> "Pixelate"
        SPLIT_2 -> "2 tiles"
        SPLIT_3 -> "3 tiles"
        CARTOON -> "Cartoon · posterized"
        BUBBLE -> "Bubble lens"
        HEARTS -> "Hearts · procedural"
        HEARTBEAT -> "Heartbeat pulse"
        ICE -> "Ice · cool tint"
        VFX_CHROMATIC_SPLIT -> "Chromatic split"
        VFX_SCAN_GLITCH -> "Scan glitch"
        VFX_LIGHT_LEAK -> "Light leak"
        VFX_VIGNETTE -> "Vignette"
        VFX_EDGE_GLOW -> "Edge glow"
        FILTER_SOFT_WARM -> "Soft Warm"
        FILTER_COOL -> "Cool Air"
        FILTER_FADED -> "Faded Film"
        FILTER_AMBER -> "Amber Glow"
        FILTER_ROSE -> "Rose Light"
        FILTER_MINT -> "Mint Haze"
        FILTER_TEAL_ORANGE -> "Teal / Ember"
        FILTER_CRISP -> "Crisp Color"
        FILTER_MATTE -> "Matte Fade"
        FILTER_BW_CONTRAST -> "Bold Mono"
        FILTER_SEPIA -> "Sepia Wash"
        FILTER_LAVENDER -> "Lavender"
        NEON_GLOW -> "Neon Glow"
        CINEMATIC_FILM -> "Cinematic Film"
        SOFT_BOKEH -> "Soft Bokeh"
        CYBERPUNK_GLOW -> "Cyberpunk Glow"
        SMOKE_FOG -> "Smoke & Fog"
        PORTRAIT_ENHANCE -> "Portrait Enhance"
        BACKGROUND_BLUR -> "Background Blur"
        DRAMATIC_LIGHTING -> "Dramatic Lighting"
        CINEMATIC_NOIR -> "Cinematic Noir"
        RETRO_35MM -> "Retro 35mm"
        DREAMY_GLOW -> "Dreamy Glow"
        COOL_BLUE -> "Cool Blue"
        COLOUR_ADJUST -> "Colour adjust"
        DASH_MAGNIFIER -> "Dash Magnifier"
        FX_1994 -> "1994"
        FX_3D_GLASSES -> "3D Glasses"
        FX_ACID_BLOTTER -> "Acid Blotter"
        FX_APP_WINDOW -> "App Window"
        FX_AURA -> "Aura"
        FX_BLURRED -> "Blurred"
        FX_CAMERA_SHAKE -> "Camera Shake"
        else -> WorkspaceFilterPresetAdditions.find(id)?.preset?.label ?: "Unknown effect"
    }
}

/** UI metadata for the original shader-based filter looks. Colors are decorative swatches only. */
data class WorkspaceFilterPreset(val id: String, val label: String, val description: String, val swatchArgb: Long)

object WorkspaceFilterPresets {
    val all: List<WorkspaceFilterPreset> = listOf(
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_SOFT_WARM, "Soft Warm", "Gentle warmth with lifted highlights", 0xFFFFB77A),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_COOL, "Cool Air", "Blue-cyan shadows and clean whites", 0xFF77C8E8),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_FADED, "Faded Film", "Muted color and lifted black point", 0xFFD9B986),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_AMBER, "Amber Glow", "Golden amber wash", 0xFFFFA83D),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_ROSE, "Rose Light", "Soft rosy highlights", 0xFFE884A5),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_MINT, "Mint Haze", "Subtle green-cyan tint", 0xFF77D0B3),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_TEAL_ORANGE, "Teal / Ember", "Cool shadows with warm highlights", 0xFF3AB9A7),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_CRISP, "Crisp Color", "Moderate saturation and contrast lift", 0xFF5D9FE8),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_MATTE, "Matte Fade", "Soft contrast with a matte black floor", 0xFFB8A7CE),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_BW_CONTRAST, "Bold Mono", "High-contrast black and white", 0xFF616773),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_SEPIA, "Sepia Wash", "Classic reddish-brown monochrome tint", 0xFFB77C4F),
        WorkspaceFilterPreset(WorkspaceEffectPresets.FILTER_LAVENDER, "Lavender", "Cool violet highlights and shadows", 0xFF9A8DE0),
        WorkspaceFilterPreset(WorkspaceEffectPresets.CINEMATIC_NOIR, "Cinematic Noir", "Black-and-white film look, hard contrast and grain", 0xFF3A3A42),
        WorkspaceFilterPreset(WorkspaceEffectPresets.RETRO_35MM, "Retro 35mm", "Faded warm film colour, lifted blacks and grain", 0xFFC99A5B),
        WorkspaceFilterPreset(WorkspaceEffectPresets.DREAMY_GLOW, "Dreamy Glow", "Soft pastel glow with lifted shadows", 0xFFF3C6D3),
        WorkspaceFilterPreset(WorkspaceEffectPresets.COOL_BLUE, "Cool Blue", "Clean cool-blue grade with cool shadows", 0xFF7FB2D9)
    ) + WorkspaceFilterPresetAdditions.presets
    fun find(id: String): WorkspaceFilterPreset? = all.firstOrNull { it.id == id }

    /** Catalog entry for a verified Drive filter recipe (kept out of the static list). */
    fun newPreset(
        id: String,
        label: String,
        description: String,
        swatchArgb: Long,
    ): WorkspaceFilterPreset = WorkspaceFilterPreset(id, label, description, swatchArgb)
}

/** Pure half-open range check shared by preview/export and regression tests. */
fun WorkspaceEffect.isActiveAtSourceTime(sourceTimeMs: Long): Boolean =
    enabled && startMs >= 0L && endMs > startMs && sourceTimeMs >= startMs && sourceTimeMs < endMs &&
        hasValidParameters() && intensity > 0f

/**
 * Declarative clip animation (Wave 4C): a fixed, deterministic preset
 * chosen in the Animation panel — CapCut-style In / Out / Combo.
 *
 * Only the *selection* is stored, never generated keyframes: the render
 * path (`KeyframeAnimationEffect`) materialises the preset from these
 * values on every frame, anchored to the clip's current timeline edges,
 * so trims, moves and speed changes keep the animation glued to the
 * clip head/tail with no stored-track rewriting. Presets live on their
 * own layer — applying or clearing one never touches the user's
 * manually authored [MediaClip.keyframes].
 *
 * Preset ids are `AnimationPresetType.name` strings for In/Out and
 * stable snake_case ids for Combo (see `ClipAnimationPresets` in
 * data.animation); this layer must not import data.animation, so ids
 * stay plain strings here. At most one of the three slots is non-null.
 * Null (the default) preserves pre-feature projects unchanged.
 */
@Serializable
data class ClipAnimationSettings(
    val inPreset: String? = null,
    val outPreset: String? = null,
    val comboPreset: String? = null,
    val durationMs: Long = 1_000L,
    val intensity: Float = 1f
) {
    val hasAnyPreset: Boolean
        get() = inPreset != null || outPreset != null || comboPreset != null

    /**
     * Enforce the single-preset invariant declared above: if several
     * slots are set (hand-edited or legacy JSON), keep only the
     * highest-priority one — In > Out > Combo, the same priority the
     * render path (`ClipAnimationPresets.createSubTracks`) and the
     * preset panel use when reading the slots. The write path
     * (`applyClipAnimation`) only ever sets one slot; this is the
     * model-level backstop for persisted data it never saw.
     */
    fun normalized(): ClipAnimationSettings = when {
        inPreset != null -> copy(outPreset = null, comboPreset = null)
        outPreset != null -> copy(comboPreset = null)
        else -> this
    }
}

@Serializable
data class MediaClip(
    val id: String,
    val name: String,
    val uri: String,
    val durationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long,
    val thumbnail: String? = null,
    val trackIndex: Int = 0,
    val type: ClipType = ClipType.VIDEO,
    val timelineOffsetMs: Long = 0L,
    // Clips sharing a non-null groupId move/reorder together. Null preserves
    // the legacy ungrouped behavior and keeps older project JSON compatible.
    val groupId: String? = null,
    // Speed ramping: speedMultiplier is the per-clip playback rate
    // (0.25 slow-mo → 8 fast-forward). The user picks one of the
    // SpeedPreset values OR a custom value via the speed panel.
    // speedCurve models acceleration across the clip — LINEAR keeps
    // a constant rate, EASE_IN/OUT ramps the rate, RAMP allows
    // start/end keyframe anchors via [rampStartSpeed, rampEndSpeed].
    val speedMultiplier: Float = 1f,
    val speedCurve: SpeedCurve = SpeedCurve.LINEAR,
    val rampStartSpeed: Float = 1f,
    val rampEndSpeed: Float = 1f,
    // Variable speed curve (PR-E): per-clip speed-ramping graph.
    // Empty = no variable curve — the clip plays at [speedMultiplier]
    // (constant). Non-empty = a list of (timeFraction, speed) control
    // points, timeFraction in 0..1 across the TRIMMED clip span, speed
    // in 0.1..10. The engine interpolates with monotone cubic (PCHIP)
    // so the curve never overshoots between points. Backwards
    // compatible: older project JSONs without this field deserialise
    // as empty (constant speed).
    val speedPoints: List<SpeedPoint> = emptyList(),
    // Per-clip audio gain (0 = silent, 1 = original, up to 2 = boosted).
    // Applied to the ExoPlayer preview of this clip and multiplied into
    // the export audio volume, so the Volume tool is real in both.
    val volume: Float = 1f,
    // Clean Voice (voice noise cleanup): per-clip spectral noise
    // suppression for the clip's embedded audio (hiss / fan hum / room
    // tone). Applied via the same DenoiseAudioProcessor in the preview
    // (DenoiseRenderersFactory audio sink) and the export (Transformer
    // Effects), so preview == export. Backwards-compatible: older project JSONs
    // without these fields deserialise as off.
    // NOTE: the engine is classical spectral gating, NOT RNNoise — see
    // SpectralDenoiser's KDoc for the honest reasoning.
    val denoiseEnabled: Boolean = false,
    val denoiseStrength: DenoiseStrength = DenoiseStrength.MEDIUM,
    // Isolate Voice: per-clip continuous voice isolation (0..1, 0 = off).
    // Uses the same spectral-gating DSP as Clean Voice plus voice-band
    // weighting that suppresses background noise and music outside the
    // speech band. Preview runs the DenoiseAudioProcessor instance in the
    // player audio sink; export runs a fresh instance first in the audio
    // chain, so preview == export. Backwards-compatible: old JSON = off.
    val voiceIsolateStrength: Float = 0f,
    // Background replace (PR-G): per-clip MediaPipe person
    // segmentation. Null = original background (no processing).
    // When set, [uri] points at the processed video file (same
    // duration / resolution as the original) and
    // [backgroundReplace.sourceUri] points at the untouched
    // original, so "Original" restores it and re-applying a
    // different treatment always starts from the original —
    // never from an already-processed file. Preview and export
    // both read [uri], so they show the identical pixels by
    // construction. Backwards-compatible: older project JSONs
    // without this field deserialise as null (original).
    val backgroundReplace: BackgroundReplaceSettings? = null,
    // Background removal (Workstream E, PR-A): per-clip person
    // segmentation shown as a live matte in the PREVIEW only.
    // Unlike background replace it never rewrites [uri] — the
    // preview composites the cutout over a backdrop while export
    // still reads the original file, so export is blocked (fail
    // closed, see ProjectExportPreflight) while this is enabled
    // instead of silently dropping the effect. Backwards-compatible:
    // older project JSONs without this field deserialise as the
    // default (disabled).
    val backgroundRemoval: BackgroundRemovalSettings = BackgroundRemovalSettings(),
    // Body effects (grouped Effects sheet): per-clip person-matte
    // treatments (outline glow, background blur/colour/gradient,
    // clone echo) rendered by the SAME segmentation matte as
    // background removal — preview overlay + export bake share
    // BodyEffectCompositor, so preview == export by construction.
    // Default NONE preserves legacy rendering / old project JSON.
    val bodyEffect: BodyEffectSettings = BodyEffectSettings(),
    // Animated transform track — empty by default. When populated
    // by the Keyframe panel, the GL effect applies the interpolated
    // translate / scale / rotation / opacity on every preview frame
    // and bakes the same into the exported video.
    val keyframes: KeyframeTrack = KeyframeTrack(),
    // Fixed-preset clip animation (In / Out / Combo) — a separate layer
    // from [keyframes]: evaluated on top of the user keyframe sample in
    // the shared preview/export GL effect. Null in older project JSONs
    // deserialises as "no animation", preserving their rendering.
    val clipAnimation: ClipAnimationSettings? = null,
    // Caption / title overlays attached to this clip. Each overlay
    // carries its own text, style, and a normalised (0..1) anchor
    // inside the video frame so the preview (Compose layer) and the
    // export (TextOverlayGlEffect) render the text at exactly the
    // same relative position and size.
    val textOverlays: List<TextOverlay> = emptyList(),
    val stickers: List<StickerOverlay> = emptyList(),
    val gpuFilterConfig: GpuFilterConfig = GpuFilterConfig(),
    /** Pending chroma settings; Apply bakes them with a wallpaper into [uri] and clears this field. */
    val chromaKeySettings: ChromaKeySettings? = null,
    // Optional fixed, deterministic project-video effect. The preset id is resolved by
    // ProjectVideoPresets in both preview and export; null preserves legacy rendering.
    val projectVideoEffectId: String? = null,
    // Per-clip normalized video crop. Absent in older project JSON; the
    // full-frame default preserves their prior preview/export behavior.
    val videoCrop: VideoCropSettings = VideoCropSettings(),
    // Offline face-reframe crop samples in absolute source-media time.
    // Null for existing projects; this geometry is persisted for explicit editor integration.
    val faceCropTrack: FaceCropTrack? = null,
    // PiP overlay transform — only meaningful when type == ClipType.OVERLAY.
    // The live preview (PipOverlayCanvas) and the export (PipOverlayGlEffect)
    // resolve these against the same frame geometry, so what you drag on
    // screen is exactly what bakes into the MP4:
    // - pipX / pipY: normalised centre of the overlay (0..1; x from the
    //   left, y from the top). Defaults put the box in the classic
    //   bottom-end PiP corner.
    // - pipScale: overlay width as a fraction of the frame width
    //   (0.05..0.9). The box keeps a 16:9 aspect, matching the export.
    // - pipRotationDeg: clockwise rotation in degrees.
    // - pipOpacity: 0..1 alpha.
    // Default values preserve the pre-editing bottom-end PiP look, and
    // keep older saved projects (missing fields) deserialising unchanged.
    val pipX: Float = 0.85f,
    val pipY: Float = 0.85f,
    val pipScale: Float = 0.25f,
    val pipRotationDeg: Float = 0f,
    val pipOpacity: Float = 1f,
    // Overlay (PiP) properties-panel fields — only meaningful when
    // type == ClipType.OVERLAY. All normalised / resolution-independent
    // so preview and export resolve the same numbers:
    // - overlayAspect: intrinsic media aspect (width / height) of the
    //   overlay source. The preview box and the export PiP box both
    //   derive their height from this (pipScale is the width fraction),
    //   so a portrait photo is never stretched into the legacy 16:9
    //   box. 16:9 default preserves older projects.
    // - overlayBlend: how the overlay composites over V1 (Normal /
    //   Screen / Multiply / Overlay), implemented in the preview
    //   (saveLayer blendMode) and the export shader.
    // - overlayBorderWidth: border thickness as a fraction of the
    //   overlay box width (0 = no border). overlayBorderColor: ARGB.
    // - overlayShadow: soft drop-shadow strength 0..1 (0 = none).
    // - overlayFlipH / overlayFlipV: mirror the overlay.
    // - overlayVolume: video-overlay audio gain 0..2 (preview
    //   overlayPlayer volume). Default 0 keeps older projects muted
    //   (previous behaviour); new video overlays are created at 1.
    // Backwards-compatible: older project JSONs without these fields
    // deserialise as the defaults above.
    val overlayAspect: Float = 16f / 9f,
    val overlayBlend: OverlayBlend = OverlayBlend.NORMAL,
    val overlayBorderWidth: Float = 0f,
    val overlayBorderColor: Int = 0xFFFFFFFF.toInt(),
    val overlayShadow: Float = 0f,
    val overlayFlipH: Boolean = false,
    val overlayFlipV: Boolean = false,
    val overlayVolume: Float = 0f,
    // Photo-editing tools for IMAGE clips (crop / adjust / LUT filter /
    // rotate+flip). Stored per-clip so every photo keeps its own edits;
    // the preview renderer and the export path both read this single
    // source of truth. Default = untouched photo. Backwards-compatible:
    // older project JSONs without this field deserialise as default.
    val photoEdit: PhotoEditSettings = PhotoEditSettings(),
    // Shape mask (CapCut-style Mask tool). Null = no mask. When set,
    // the preview darkens everything outside the mask shape and the
    // export bakes the same mask via MaskGlEffect (V1) or
    // PipOverlayGlEffect (V2 overlay). Backwards-compatible: older
    // project JSONs without this field deserialise as null.
    val mask: VideoMask? = null,
    // Ranged deterministic workspace effects, using absolute source-media time.
    // Kept at the end so older positional MediaClip construction remains source-compatible.
    val workspaceEffects: List<WorkspaceEffect> = emptyList(),
    // Main-track video placement inside the project composition frame. FIT preserves
    // the complete source image (legacy saved-project behavior); newly imported main
    // videos explicitly start at COVER. Missing JSON fields therefore do not alter
    // existing projects.
    val videoFitMode: VideoFitMode = VideoFitMode.FIT,
    // True freeze frame provenance. A freeze frame is an IMAGE clip whose
    // [uri] is a full-resolution frame extracted from a source video and
    // stored in app-private project storage (filesDir/projects/<projectId>/
    // freeze_frames/). [frozenSourceUri] is the video the frame came from;
    // [frozenAtSourceTimeMs] is the exact source timestamp that was held.
    // Both default to null so older project JSON deserialises unchanged,
    // and ordinary photo clips are unaffected.
    val frozenSourceUri: String? = null,
    val frozenAtSourceTimeMs: Long? = null,
    // Compound clip (flatten-on-nest) provenance. A nested clip is an
    // ordinary VIDEO clip whose [uri] is an intermediate render of a
    // flattened sub-timeline, stored in app-private project storage
    // (filesDir/projects/<projectId>/nested/). [nestedRenderedFileName]
    // is the basename of that rendered file (used by orphan collection);
    // [nestedSourceClipIds] are the clips that were flattened, kept as
    // provenance only — v1 has no un-nest or sub-timeline re-entry.
    // All default so older project JSON deserialises unchanged.
    val nestedRenderedFileName: String? = null,
    val nestedSourceClipIds: List<String> = emptyList(),
    val nestedSourceSpanDurationMs: Long? = null,
    // Video stabilization (Wave 3): per-clip gyro-based stabilization.
    // Default = disabled, so older project JSONs without this field
    // deserialise unchanged. The analyzed correction track itself is
    // runtime-only (StabilizationCache) and never serialized.
    val stabilization: StabilizationSettings = StabilizationSettings(),
    // Pin & Sway: pins on the picture that pull it gently (deterministic
    // warp, same GL effect in preview and export). Main-track VIDEO clips
    // only in this version; empty default keeps older project JSON
    // deserialising unchanged.
    val pinSway: PinSwaySettings = PinSwaySettings(),
    // Slice Reveal intro: clip reveals in vertical columns against a
    // solid background (preview overlay + export GL, same maths).
    val sliceReveal: SliceRevealSettings = SliceRevealSettings(),
    // Splice/blend strength for overlay clips, 0..1 (1 = full blend).
    val overlayBlendStrength: Float = 1f,
    // Manual background replace (Picsart-style brush cutout) for photo
    // overlays. Null = untouched. When set, uri is the baked cutout PNG
    // and manualCutout.originalUri + strokes allow re-editing.
    val manualCutout: ManualCutoutSettings? = null,
    // One-click Camera Tracking & synchronized Face Effects (preview == export GL stage).
    val cameraTracking: CameraTrackingSettings = CameraTrackingSettings()
) {
    /**
     * True only for a freeze-frame clip: an IMAGE clip carrying freeze
     * provenance. Computed (not stored) so serialization can never drift
     * out of sync with [frozenSourceUri].
     */
    val isFreezeFrame: Boolean
        get() = type == ClipType.IMAGE && frozenSourceUri != null

    /**
     * True only for a nested (flattened compound) clip. Computed (not
     * stored) so serialization can never drift out of sync with
     * [nestedRenderedFileName].
     */
    val isNestedClip: Boolean
        get() = type == ClipType.VIDEO && nestedRenderedFileName != null
    /**
     * True when this clip lives on an overlay layer (V2..V10) and must
     * composite PiP above the main track. Normally type ==
     * [ClipType.OVERLAY], but legacy/template/import/restore paths can
     * leave a VIDEO/IMAGE clip sitting on track 1..9: the timeline
     * shows it in the overlay lane ("overlay · V2") while preview and
     * export used to filter on type alone, so the overlay was
     * invisible on screen and missing from the export (Prince,
     * 17 Dec 2026). Every overlay consumer uses this one identity.
     */
    val isOverlayLayerClip: Boolean
        get() = type == ClipType.OVERLAY ||
            (trackIndex in 1..9 && (type == ClipType.VIDEO || type == ClipType.IMAGE))

    /**

    /**
     * True when this overlay clip should be visible at [timeMs] on the
     * timeline: from its [timelineOffsetMs] for exactly its trimmed
     * duration. The preview canvas and the export visibility check
     * both use this single helper so they can never disagree.
     */
    fun isOverlayActiveAt(timeMs: Long): Boolean {
        if (!isOverlayLayerClip) return false
        val trimmedMs = if (hasSpeedCurve()) overlayTimelineDurationMs() else
            (trimEndMs - trimStartMs).coerceAtLeast(0L)
        val endMs = if ((trimEndMs == Long.MAX_VALUE && !hasSpeedCurve()) ||
            (trimmedMs > 0L && timelineOffsetMs > Long.MAX_VALUE - trimmedMs)
        ) Long.MAX_VALUE else timelineOffsetMs + trimmedMs
        return timeMs in timelineOffsetMs until endMs
    }

    /** True when this clip has a variable speed curve (2+ points). */
    fun hasSpeedCurve(): Boolean = speedPoints.size >= 2

    /**
     * Clip length in output/project time. Main-track video duration follows
     * the same constant or variable speed mapping used by the preview/export;
     * other media keeps its existing trim-based duration semantics.
     */
    fun effectiveDurationMs(): Long = if (trackIndex == 0 && type == ClipType.VIDEO) {
        ClipTimeMapping.mainClipDurationMs(this)
    } else {
        SpeedCurveMath.effectiveDurationMs(trimEndMs - trimStartMs, speedPoints)
    }

    /** Timeline duration of an overlay's trimmed source under its variable-speed curve. */
    fun overlayTimelineDurationMs(): Long {
        val end = if (trimEndMs == Long.MAX_VALUE) durationMs else trimEndMs
        val span = (end - trimStartMs).coerceAtLeast(0L)
        return OverlayTimeMapping.timelineDurationMs(span, speedPoints)
    }

    /** Source-relative offset corresponding to elapsed output time on this overlay. */
    fun overlaySourceOffsetMs(outputMs: Long): Long {
        val end = if (trimEndMs == Long.MAX_VALUE) durationMs else trimEndMs
        val span = (end - trimStartMs).coerceAtLeast(0L)
        return OverlayTimeMapping.sourceOffsetMs(outputMs, span, speedPoints)
    }

    /** Instantaneous source playback rate at elapsed output time on this overlay. */
    fun overlaySpeedAtOutputMs(outputMs: Long): Float {
        val end = if (trimEndMs == Long.MAX_VALUE) durationMs else trimEndMs
        val span = (end - trimStartMs).coerceAtLeast(0L)
        return OverlayTimeMapping.speedAtOutputMs(outputMs, span, speedPoints)
    }
}

/**
 * Normalised crop rectangle for a photo clip (all values 0..1 in the
 * *displayed* (post-rotation) image space).
 *
 * Null on [PhotoEditSettings.crop] means "full frame" — the rect is
 * only stored once the user actually crops.
 */
@Serializable
data class PhotoCropRect(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 1f,
    val bottom: Float = 1f
) {
    fun width(): Float = (right - left).coerceAtLeast(0.01f)
    fun height(): Float = (bottom - top).coerceAtLeast(0.01f)
    fun aspect(): Float = width() / height().coerceAtLeast(0.01f)

    fun isFullFrame(): Boolean =
        left <= 0f && top <= 0f && right >= 1f && bottom >= 1f

    companion object {
        fun full() = PhotoCropRect(0f, 0f, 1f, 1f)

        /**
         * Largest centred rect of [targetAspect] (width / height) that
         * fits inside the unit square — used when the user picks an
         * aspect preset (1:1, 4:5, 16:9, 9:16, 3:2).
         */
        fun centeredForAspect(targetAspect: Float): PhotoCropRect {
            val aspect = targetAspect.coerceAtLeast(0.01f)
            return if (aspect >= 1f) {
                // Wider than tall: full width, centred vertically.
                val h = (1f / aspect).coerceIn(0.01f, 1f)
                val t = (1f - h) / 2f
                PhotoCropRect(0f, t, 1f, t + h)
            } else {
                // Taller than wide: full height, centred horizontally.
                val w = aspect.coerceIn(0.01f, 1f)
                val l = (1f - w) / 2f
                PhotoCropRect(l, 0f, l + w, 1f)
            }
        }
    }
}

/**
 * All photo-editing state for one IMAGE [MediaClip].
 *
 * Render order (identical in the live preview and the export so WYSIWYG
 * holds): decode (+EXIF) → rotate/flip → crop → sharpen → colour
 * adjustments → LUT filter.
 */
@Serializable
data class PhotoEditSettings(
    /** Null = full frame. */
    val crop: PhotoCropRect? = null,
    /** Aspect preset id: "free", "1:1", "4:5", "16:9", "9:16", "3:2". */
    val cropAspectPreset: String? = null,
    /** Brightness / contrast / saturation / warmth / sharpness. */
    val adjustments: VideoAdjustments = VideoAdjustments(),
    /** LUT preset id from the app's filter manifest; null = none. */
    val filterId: String? = null,
    val filterIntensity: Float = 1f,
    /** Quarter-turns clockwise (normalised to 0..3). */
    val rotationSteps: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    /** App-private, durable PNG generated by the bundled offline ESPCN still-photo action. */
    val aiUpscaledImageUri: String? = null,
    /** Small-angle single-image auto-level; this cannot remove temporal motion blur. */
    val stabilizePhoto: Boolean = false,
    /**
     * Phase 4: Ken Burns pan/zoom animation (flavioarfaria/KenBurnsView,
     * Apache-2.0). When true the photo gently zooms/pans in preview and
     * the export bakes the motion into the still-video.
     */
    val kenBurns: Boolean = false,
    /** Still-photo effect id (PhotoFxRenderer curated set); null = none. */
    val fxId: String? = null,
    val fxIntensity: Float = 1f,
    /** Applied after photo filters so the background is never colour graded. */
    val canvas: PhotoCanvasSettings = PhotoCanvasSettings()
) {
    val normalizedRotationSteps: Int
        get() = ((rotationSteps % 4) + 4) % 4

    val isDefault: Boolean
        get() = (crop == null || crop.isFullFrame()) &&
                adjustments.isDefault &&
                filterId == null &&
                normalizedRotationSteps == 0 &&
                !flipHorizontal &&
                !flipVertical &&
                aiUpscaledImageUri == null &&
                !stabilizePhoto &&
                !kenBurns &&
                fxId == null &&
                canvas.isOriginal

    companion object {
        /** Aspect presets offered by the Crop tool (id → width/height). Null ratio = free. */
        val ASPECT_PRESETS: List<Pair<String, Float?>> = listOf(
            "free" to null,
            "1:1" to 1f,
            "4:5" to 0.8f,
            "16:9" to (16f / 9f),
            "9:16" to (9f / 16f),
            "3:2" to 1.5f
        )

        fun aspectRatioForPreset(presetId: String?): Float? =
            ASPECT_PRESETS.firstOrNull { it.first == presetId }?.second
    }
}

/**
 * A text overlay (caption / title) rendered on top of a video clip.
 *
 * Position and font scale are *normalised* to the video frame:
 * [x], [y] are the centre of the text as fractions of the frame
 * width / height (0..1), and [sizeScale] multiplies a base font
 * size of ~7% of the frame height. Because both the editor preview
 * and the export GL effect resolve these against the same frame
 * geometry, what you drag on screen is exactly what bakes into the
 * MP4.
 *
 * Colours are stored as 0xAARRGGBB longs so the JSON project file
 * stays readable; null [bgArgb] means no pill behind the text.
 */
/**
 * One keyframe on a text overlay's [VideoMask]: pins the mask centre
 * (normalised frame coords) at an absolute timeline position. The
 * preview ([AnimatedTextOverlayView]) and the export
 * ([TextSpriteRenderer] via [TextOverlayGlEffect]) both interpolate
 * the centre linearly between neighbouring mask keyframes and clamp
 * to the endpoints outside them — so a travelling wipe (the Text
 * Reveal template) previews exactly as it bakes.
 */
@Serializable
data class TextMaskKeyframe(
    val id: String,
    val timeMs: Long,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f
) {
    companion object {
        fun at(timeMs: Long, centerX: Float, centerY: Float, id: String = java.util.UUID.randomUUID().toString()) =
            TextMaskKeyframe(id = id, timeMs = timeMs, centerX = centerX, centerY = centerY)
    }
}

const val APEX_WATERMARK_OVERLAY_ID = "apexstudio-watermark"

/**
 * Default visible copy of the baked ApexStudio corner watermark. It used to read
 * "A ApexStudio 4K" (with the legacy "A " prefix and the output-resolution
 * suffix baked into the artwork); device users reported the preview and export
 * showing a stray "A " and a 4K tag on 1080p/720p exports, so the default is
 * now simply "ApexStudio". Keep this as the single source of truth for both
 * the live preview and the export.
 */
const val APEX_WATERMARK_DEFAULT_TEXT = "ApexStudio"

/** UI-only placeholder for empty text overlays; never persisted or rendered on export. */
const val TEXT_OVERLAY_PLACEHOLDER = "TEXT"

@Serializable
data class TextOverlay(
    val id: String,
    val text: String = "",
    // Normalised centre (0..1) inside the video frame.
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizeScale: Float = 1f,
    val colorArgb: Long = 0xFFFFFFFFL,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val shadowColorArgb: Long? = null,
    val fontFamily: String = "sans",
    val isItalic: Boolean = false,
    val isBold: Boolean = true,
    val presetId: String? = null,
    // Active window on the clip's timeline (ms). Defaults to the
    // whole clip.
    val startMs: Long = 0L,
    val endMs: Long = Long.MAX_VALUE,
    val animationType: String = "NONE",
    val animationDurationMs: Long = 800L,
    // Exit animation timed at the END of the overlay's window
    // (FADE_OUT, SLIDE_DOWN, SHRINK, or NONE).
    val outroAnimationType: String = "NONE",
    val outroAnimationDurationMs: Long = 600L,
    // Manual text animation options, edited per text and persisted with
    // the project. Intensity scales the preset's motion (0 = static, 1 =
    // full strength); direction flips travel where the preset supports it.
    val animationIntensity: Float = 1f,
    val animationDirection: String? = null,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    // Text block alignment relative to the (x, y) anchor:
    // CENTER keeps the classic behaviour; LEFT pins the block's left
    // edge at the anchor, RIGHT pins the right edge.
    val textAlign: String = "CENTER",
    // Extra letter spacing in em units (-0.2 .. 1.0).
    val letterSpacingEm: Float = 0f,
    // Vertical gradient fill: both non-null to enable.
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val keyframes: KeyframeTrack = KeyframeTrack(),
    // Shape mask (same [VideoMask] as video clips). Null = no mask.
    // When set, only the masked region of the text is visible — the
    // preview clips the text and the export bakes the same clip via
    // the sprite renderer. Backwards-compatible: older project JSONs
    // without this field deserialise as null.
    val mask: VideoMask? = null,
    // Keyframes animating the mask centre over time (travelling wipe).
    // Empty = the mask stays at its static [mask] centre.
    val maskKeyframes: List<TextMaskKeyframe> = emptyList(),
    // Optional static karaoke span. The source fingerprint prevents stale offsets
    // from highlighting unrelated text after a manual caption edit.
    val highlightStartUtf16: Int? = null,
    val highlightEndUtf16: Int? = null,
    val highlightSourceFingerprint: String? = null,
    val highlightColorArgb: Long = 0xFFFFFF00L,
    // Caption look selection is persisted with each generated caption so preview
    // and export resolve the same preset after the project is reopened.
    val captionStyleId: String? = null,
    val captionFontWeight: Int? = null,
    // Optional animation timing window on the clip-output timeline. Segmented
    // overlays share a logical window that may extend beyond their local window.
    val animationWindowStartMs: Long? = null,
    val animationWindowEndMs: Long? = null,
    // Non-null only for explicitly linked cross-clip text layers. Legacy overlays
    // with colliding IDs remain independent when this is null.
    val projectTextLayerId: String? = null,
    // Legacy karaoke generators persist inclusive end frames. New segmented
    // project-clock windows opt into conventional half-open [start, end) ranges.
    val rangeEndExclusive: Boolean = false,
    // Explicit identity shared by the timed slices of one generated karaoke phrase.
    // Kept last so older positional constructors remain source-compatible.
    val karaokePhraseGroupId: String? = null,
    // Target language code (e.g. "ur") for overlays on the translated
    // caption lane (presetId == "caption_translated"); null for every other
    // overlay. Kept last so older positional constructors remain
    // source-compatible; project JSON saved before caption translation
    // existed deserialises as null.
    val captionLanguage: String? = null,
    // CapCut-parity per-property style controls (Wave 4B). All defaults
    // reproduce the legacy fixed renderer constants exactly, so project
    // JSON saved before these fields existed renders identically.
    // Stroke width multiplier over the legacy 0.008 * frameHeight width.
    val strokeWidthScale: Float = 1f,
    // Shadow direction in degrees (0 = east, 90 = south; Android y-down).
    // 45 with distance scale 1 reproduces the legacy dx=dy=0.004*H offset.
    val shadowAngleDeg: Float = 45f,
    // Shadow offset magnitude multiplier over the legacy offset.
    val shadowDistanceScale: Float = 1f,
    // Shadow blur radius multiplier over the legacy 0.015 * frameHeight.
    val shadowBlurScale: Float = 1f,
    // Multiplies the shadow colour's alpha (0..1).
    val shadowOpacity: Float = 1f,
    // Glow (bloom around the glyphs), distinct from the drop shadow.
    // Null = no glow.
    val glowColorArgb: Long? = null,
    // Glow blur radius multiplier over 0.022 * frameHeight.
    val glowBlurScale: Float = 1f,
    // Background pill geometry multipliers over the legacy padding
    // (0.012 * frameWidth / 0.008 * frameHeight) and corner radius
    // (0.012 * frameHeight).
    val bgPaddingScale: Float = 1f,
    val bgCornerRadiusScale: Float = 1f,
    // Multiplies the pill colour's alpha (0..1).
    val bgOpacity: Float = 1f,
    // Speech/thought bubble (round-2 text sheet). Null shape = no
    // bubble; when set, the bubble replaces the background pill in
    // both preview and export (shared TextBubble geometry) and the
    // words wrap inside it. Older project JSONs deserialise as null.
    val bubbleShape: String? = null,
    val bubbleColorArgb: Long? = null,
    val bubbleOutlineArgb: Long? = null,
    // Tail direction id (TextBubble.Tail): bottom_left etc.
    val bubbleTail: String = "bottom_left",
    // Text Wave (snake letters): per-character vertical wave, same
    // math in preview and export. Defaults = off, old JSONs fine.
    val waveEnabled: Boolean = false,
    val waveAmplitudePx: Float = 14f,
    val waveFrequency: Float = 1.2f,
    val wavePhase: Float = 0f,
    val waveSpeed: Float = 1f,
    // Per-word / per-character stagger reveal (Nova-style text
    // logic): WHOLE = classic, WORD/CHAR = units fade+rise in
    // sequence during the intro. Old JSONs default to WHOLE.
    val staggerMode: String = "WHOLE",
    val staggerAmount: Float = 0.6f,
    // Line-height multiplier over the renderer's 1.12 line height
    // for multi-line titles. Default reproduces legacy rendering;
    // older project JSONs deserialise as 1f.
    val lineHeightScale: Float = 1f,
    // Premium text (15 Dec 2026): curve/arch amount -1..1 (0 = flat,
    // positive arches centre up) and case transform NONE/UPPER/
    // LOWER/TITLE. Defaults reproduce legacy rendering; old JSONs
    // deserialise flat/as-typed.
    val curveAmount: Float = 0f,
    val textCase: String = "NONE",
    // Text & Overlay Fix Pack v1.2: karaoke word timings persisted with
    // the overlay (project snapshot), so save/load no longer drops them.
    // Default empty: older project JSONs deserialise unchanged, and the
    // renderer falls back to splitIntoWords over the visible window.
    val captionWords: List<CaptionWord> = emptyList(),
    // Clip-local keyframe track (position/scale/rotation/opacity/font/style).
    val textKeyframes: List<TextKeyframe> = emptyList(),
    val autoKeyframeEnabled: Boolean = false
) {
    fun isActiveAt(timeMs: Long): Boolean =
        timeMs >= startMs && if (rangeEndExclusive) timeMs < endMs else timeMs <= endMs

    /**
     * The mask to render at [timeMs]: the static [mask] with its
     * centre replaced by the interpolated mask-keyframe centre.
     * Null when no mask is set. Keyframes interpolate linearly and
     * clamp to the endpoints outside their range.
     */
    fun effectiveMaskAt(timeMs: Long): VideoMask? {
        val base = mask ?: return null
        if (maskKeyframes.isEmpty()) return base
        val sorted = maskKeyframes.sortedBy { it.timeMs }
        val before = sorted.lastOrNull { it.timeMs <= timeMs }
        val after = sorted.firstOrNull { it.timeMs >= timeMs }
        if (before == null) return base.copy(centerX = sorted.first().centerX, centerY = sorted.first().centerY)
        if (after == null) return base.copy(centerX = sorted.last().centerX, centerY = sorted.last().centerY)
        if (before.id == after.id) return base.copy(centerX = before.centerX, centerY = before.centerY)
        val span = (after.timeMs - before.timeMs).coerceAtLeast(1L)
        val t = ((timeMs - before.timeMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
        return base.copy(
            centerX = before.centerX + (after.centerX - before.centerX) * t,
            centerY = before.centerY + (after.centerY - before.centerY) * t
        )
    }

    companion object {
        fun of(
            id: String = java.util.UUID.randomUUID().toString(),
            text: String = "",
            x: Float = 0.5f,
            y: Float = 0.35f,
            sizeScale: Float = 1f,
            colorArgb: Long = 0xFFFFFFFFL,
            bgArgb: Long? = null,
            strokeColorArgb: Long? = null,
            shadowColorArgb: Long? = null,
            fontFamily: String = "sans",
            isItalic: Boolean = false,
            isBold: Boolean = true,
            presetId: String? = null,
            animationType: String = "NONE",
            animationDurationMs: Long = 800L,
            outroAnimationType: String = "NONE",
            outroAnimationDurationMs: Long = 600L,
            rotationDeg: Float = 0f,
            opacity: Float = 1f,
            textAlign: String = "CENTER",
            letterSpacingEm: Float = 0f,
            gradientStartArgb: Long? = null,
            gradientEndArgb: Long? = null,
            keyframes: KeyframeTrack = KeyframeTrack(),
            startMs: Long = 0L,
            endMs: Long = Long.MAX_VALUE,
            mask: VideoMask? = null,
            maskKeyframes: List<TextMaskKeyframe> = emptyList()
        ): TextOverlay = TextOverlay(
            id = id, text = text, x = x, y = y, sizeScale = sizeScale,
            colorArgb = colorArgb, bgArgb = bgArgb, strokeColorArgb = strokeColorArgb,
            shadowColorArgb = shadowColorArgb, fontFamily = fontFamily,
            isItalic = isItalic, isBold = isBold, presetId = presetId,
            animationType = animationType, animationDurationMs = animationDurationMs,
            outroAnimationType = outroAnimationType,
            outroAnimationDurationMs = outroAnimationDurationMs,
            rotationDeg = rotationDeg, opacity = opacity,
            textAlign = textAlign, letterSpacingEm = letterSpacingEm,
            gradientStartArgb = gradientStartArgb, gradientEndArgb = gradientEndArgb,
            keyframes = keyframes, startMs = startMs, endMs = endMs,
            mask = mask, maskKeyframes = maskKeyframes
        )
    }
}

enum class ClipType { VIDEO, OVERLAY, AUDIO, SFX, IMAGE }

/**
 * Blend mode for an overlay (PiP) clip over the V1 frame.
 * Implemented identically in the preview (saveLayer blendMode) and
 * the export ([PipOverlayGlEffect] fragment shader), so WYSIWYG holds.
 */
@Serializable
enum class OverlayBlend {
    NORMAL,
    SCREEN,
    MULTIPLY,
    OVERLAY,
    SOFT_LIGHT,
    DODGE,
    DARKEN,
    LIGHTEN,
    HARD_LIGHT;

    val label: String get() = when (this) {
        NORMAL -> "Normal"
        SCREEN -> "Screen"
        MULTIPLY -> "Multiply"
        OVERLAY -> "Overlay"
        SOFT_LIGHT -> "Soft Light"
        DODGE -> "Dodge"
        DARKEN -> "Darken"
        LIGHTEN -> "Lighten"
        HARD_LIGHT -> "Hard"
    }

    /** ID consumed by the export shader's uPipBlend (do NOT use ordinal). */
    val glId: Int get() = when (this) {
        NORMAL -> 0
        SCREEN -> 1
        MULTIPLY -> 2
        OVERLAY -> 3
        SOFT_LIGHT -> 4
        DODGE -> 5
        DARKEN -> 6
        LIGHTEN -> 7
        HARD_LIGHT -> 8
    }
}

/**
 * Shape of a [VideoMask].
 *
 * Ten top-level mask modes (Bug 4). The three original values are kept
 * FIRST and unchanged so previously saved projects deserialise exactly
 * as before, and each keeps its numeric order so the export shader's
 * `uShape` ids 0/1/2 stay stable:
 *
 *   0 rect | 1 ellipse | 2 linear(horizontal wipe) | 3 circle |
 *   4 heart | 5 star | 6 triangle | 7 mirror | 8 pen | 9 blur faces
 *
 * `LINEAR` is the Horizontal mode; its legacy enum name is deliberate
 * project-format compatibility — [label] is what the UI shows.
 */
@Serializable
enum class MaskShape {
    RECTANGLE,
    ELLIPSE,
    /** Horizontal gradient wipe: the left side is kept, feathered edge. */
    LINEAR,
    /** True circle: width and height are forced equal, unlike [ELLIPSE]. */
    CIRCLE,
    /** Heart silhouette, classic Valentine-style cut-out. */
    HEART,
    /** Five-pointed star. */
    STAR,
    /** Upward-pointing triangle. */
    TRIANGLE,
    /** Vertical mirror: the frame folds about the mask's centre line. */
    MIRROR,
    /** Freeform pen: the region the user draws by hand. */
    DRAW,
    /** Softens a circular region over detected faces. */
    BLUR_FACE;

    val label: String get() = when (this) {
        RECTANGLE -> "Rectangle"
        ELLIPSE -> "Ellipse"
        LINEAR -> "Horizontal"
        CIRCLE -> "Circle"
        HEART -> "Heart"
        STAR -> "Star"
        TRIANGLE -> "Triangle"
        MIRROR -> "Mirror"
        DRAW -> "Pen"
        BLUR_FACE -> "Blur Faces"
    }

    /**
     * Value passed to the export shader's `uShape` uniform — the index
     * in this declaration order. Agrees with the enum ordinal today, and
     * `MaskShapeTest` pins it so a reordering cannot silently remap an
     * already-exported mask.
     */
    val shaderId: Float get() = ordinal.toFloat()
}

/**
 * A shape mask applied to a video clip (CapCut-style Mask tool).
 *
 * All geometry is normalised to the clip's own video frame (0..1):
 * [centerX]/[centerY] is the mask centre, [sizeX]/[sizeY] the full
 * width/height as fractions of the frame. [feather] (0..1) softens
 * the mask edge, [invert] keeps everything OUTSIDE the shape, and
 * [opacity] fades the whole masked result.
 *
 * The preview ([MaskPreviewOverlay]) and the export ([MaskGlEffect]
 * / [PipOverlayGlEffect]) resolve the same numbers against the frame
 * geometry, so what the user drags on screen is exactly what bakes
 * into the MP4.
 */
@Serializable
data class VideoMask(
    val shape: MaskShape = MaskShape.ELLIPSE,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val sizeX: Float = 0.6f,
    val sizeY: Float = 0.6f,
    val feather: Float = 0.15f,
    val invert: Boolean = false,
    val opacity: Float = 1f,
    val enabled: Boolean = true,
    // Bug 4 control (rotation): clockwise rotation of the mask geometry,
    // in degrees. The preview rotates the shape path and the export
    // shader rotates the same point set, so both agree.
    val rotationDeg: Float = 0f,
    // Bug 4 control (presets): id of the MaskPreset last applied, so the
    // picker can highlight the active recipe. Null = hand-tuned mask.
    val presetId: String? = null,
    // Bug 4 control (keyframe animation): clip-relative ms keyframes
    // animating centre / size / rotation / feather / opacity / invert.
    // Empty = the static values above are used unchanged.
    val maskKeyframes: List<MaskKeyframe> = emptyList(),
    // Bug 4 control (draw/pen): normalised shape-space points of the
    // hand-drawn region for MaskShape.DRAW, in draw order. Under 3 points
    // is not an area - both consumers treat it as "no region" until the
    // user has closed a shape. Empty for every other mode.
    val drawPoints: List<MaskPoint> = emptyList(),
    // Round corner (CapCut-style card look): 0..1 of the shorter half
    // extent. Rectangle mask only; preview path and export shader use
    // the same rounded-box geometry.
    val cornerRadius: Float = 0f
) {
    fun withCenter(x: Float, y: Float) = copy(
        centerX = x.coerceIn(0f, 1f),
        centerY = y.coerceIn(0f, 1f)
    )

    fun withSize(sx: Float, sy: Float) = copy(
        sizeX = sx.coerceIn(0.05f, 1f),
        sizeY = sy.coerceIn(0.05f, 1f)
    )

    companion object {
        fun default(shape: MaskShape = MaskShape.ELLIPSE) = VideoMask(shape = shape)
    }
}

@Serializable
enum class SpeedCurve {
    LINEAR,        // constant speed across the clip
    EASE_IN,       // accelerate from start speed → end speed
    EASE_OUT,      // decelerate from start speed → end speed
    EASE_IN_OUT,   // smooth accel + decel
    RAMP           // keyframe-driven (start + end)
}

/**
 * Clean Voice strength (per-clip voice noise cleanup). Maps to the
 * spectral-gating parameters in [SpectralDenoiser]: LIGHT is gentle
 * (keeps almost everything, removes only clear hiss), MEDIUM is the
 * balanced default, STRONG suppresses aggressively (may thin very
 * quiet speech — that is the documented trade-off of a classical
 * suppressor). This is NOT an RNNoise strength — see SpectralDenoiser's
 * KDoc for why this feature uses classical spectral gating instead of
 * RNNoise.
 */
/**
 * Per-clip background-removal settings (Workstream E, PR-A).
 * Persisted on [MediaClip.backgroundRemoval].
 *
 * PR-A carried only the enable toggle. PR-C adds the edge controls
 * below — defaulted, the same way this class itself is defaulted on
 * the clip, so project JSON saved before PR-C deserialises with
 * exactly the pre-PR-C behaviour:
 * - [featherPx] default (6) maps to the original 0.35..0.65
 *   confidence→alpha smoothstep band in MattePostProcessor.
 * - [spillSuppression] default (0) means no spill processing at
 *   all, as in PR-A/PR-B. (Unlike ChromaKeySettings' 0.5 default:
 *   chroma key knows its background colour, segmentation does not,
 *   so spill suppression here is opt-in remediation only.)
 *
 * Use [sanitized] before processing: it clamps every knob so the
 * matte pipeline never sees an out-of-range or non-finite value.
 */
@Serializable
data class BackgroundRemovalSettings(
    val enabled: Boolean = false,
    /** Edge feather, nominal px 0..24; 6 reproduces the legacy smoothstep band. */
    val featherPx: Float = 6f,
    /** Colour-spill suppression on matte edge pixels, 0..1; 0 = off (legacy). */
    val spillSuppression: Float = 0f
)

/** Clamped copy: feather is 0..24, spill is 0..1; non-finite values fall back to the defaults. */
fun BackgroundRemovalSettings.sanitized(): BackgroundRemovalSettings = copy(
    featherPx = featherPx.takeIf { it.isFinite() }?.coerceIn(0f, 24f) ?: 6f,
    spillSuppression = spillSuppression.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
)

/** Body-effect treatments driven by the person segmentation matte. */
@Serializable
enum class BodyEffectMode {
    NONE, OUTLINE_GLOW, BG_BLUR, BG_COLOUR, BG_GRADIENT, CLONE_ECHO
}

/**
 * Per-clip body-effect settings (grouped Effects sheet, Body group).
 * Persisted on [MediaClip.bodyEffect]; defaulted so older project
 * JSON deserialises as [BodyEffectMode.NONE] (no processing).
 * [colourArgb] is the glow / solid backdrop / gradient top colour;
 * the gradient bottom is derived deterministically in the compositor.
 */
@Serializable
data class BodyEffectSettings(
    val mode: BodyEffectMode = BodyEffectMode.NONE,
    /** Strength 0..1 (glow width/alpha, blur radius, echo offset). */
    val intensity: Float = 0.8f,
    val colourArgb: Long = 0xFF00E5FFL
) {
    val isEnabled: Boolean get() = mode != BodyEffectMode.NONE
}

/** Clamped copy; non-finite intensity falls back to the default. */
fun BodyEffectSettings.sanitized(): BodyEffectSettings = copy(
    intensity = intensity.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.8f,
    colourArgb = colourArgb or 0xFF000000L
)

/**
 * How a clip's stabilization track is computed. [GYRO] uses motion
 * metadata embedded in the source (GoPro GPMF today); [SOFTWARE]
 * estimates camera motion from the frames themselves, so it works on
 * every video — translation-only, no rotation correction.
 */
@Serializable
enum class StabilizationMode { GYRO, SOFTWARE }

/**
 * Per-clip video stabilization settings (Wave 3 gyro + software path).
 * Persisted on [MediaClip.stabilization].
 *
 * [smoothness] 0..1 controls the smoothing window of the camera path
 * (higher = smoother/slower path, more crop headroom consumed).
 * [mode] defaults to [StabilizationMode.GYRO] so projects saved before
 * software stabilization load unchanged.
 */
@Serializable
data class StabilizationSettings(
    val enabled: Boolean = false,
    val smoothness: Float = 0.5f,
    val mode: StabilizationMode = StabilizationMode.GYRO
) {
    /** Clamped copy: smoothness is finite 0..1 (NaN falls back to the default). */
    fun sanitized(): StabilizationSettings = copy(
        smoothness = if (smoothness.isFinite()) smoothness.coerceIn(0f, 1f) else 0.5f
    )

    val isDefault: Boolean
        get() = this == StabilizationSettings()
}

/**
 * Background replace mode (PR-G): what replaces the background
 * behind the segmented person. ORIGINAL means "no processing" —
 * it is represented by `MediaClip.backgroundReplace == null`,
 * never by a settings object with this mode.
 */
@Serializable
enum class BackgroundReplaceMode {
    /** Blur the background (strength = [BackgroundReplaceSettings.blurStrength]). */
    BLUR,
    /** Solid colour ([BackgroundReplaceSettings.colorArgb]). */
    COLOR,
    /** Another image, cover-cropped to the frame ([BackgroundReplaceSettings.imageUri]). */
    IMAGE
}

/**
 * Per-clip background-replace settings (PR-G, MediaPipe person
 * segmentation). Persisted on [MediaClip.backgroundReplace].
 *
 * - [sourceUri] is the untouched original clip. The processed
 *   file lives at [MediaClip.uri]. Keeping the original here
 *   (instead of deriving it) is what makes "Original" a lossless
 *   restore and re-apply idempotent.
 * - [blurStrength] 0..1 maps to the blur divisor in
 *   [com.apexstudio.app.data.background.BackgroundReplaceMath]
 *   (0 = light blur, 1 = strongest).
 * - [colorArgb] is 0xAARRGGBB; only read in COLOR mode.
 * - [imageUri] is the resolved replacement image; only read in IMAGE mode. A
 *   downloaded wallpaper also keeps its stable identity in [imageAssetId].
 *
 * Use [sanitized] before processing: it clamps every knob so the
 * engine never sees an out-of-range value.
 */
@Serializable
data class BackgroundReplaceSettings(
    val mode: BackgroundReplaceMode = BackgroundReplaceMode.BLUR,
    val blurStrength: Float = 0.5f,
    val colorArgb: Long = 0xFF000000L,
    val imageUri: String? = null,
    /** Stable catalog identity when [imageUri] resolves to a downloaded wallpaper. */
    val imageAssetId: String? = null,
    /** Present when the processed file was made with chroma key instead of person segmentation. */
    val chromaKeySettings: ChromaKeySettings? = null,
    val sourceUri: String = "",
    /** Pinned bytes used for a catalog wallpaper, so content updates invalidate the render cache. */
    val imageAssetSha256: String? = null
) {
    /** Clamped copy: blur is 0..1; solid-color alpha is intentionally forced to FF so encoding cannot punch a transparent hole. */
    fun sanitized(): BackgroundReplaceSettings = copy(
        blurStrength = blurStrength.coerceIn(0f, 1f),
        // A transparent "solid colour" would punch a hole to black in
        // the encoder; force opaque so COLOR always means a real colour.
        colorArgb = colorArgb or 0xFF000000L,
        imageAssetId = imageAssetId?.takeIf { it.isNotBlank() },
        chromaKeySettings = chromaKeySettings?.takeIf { it.enabled }?.sanitized(),
        imageAssetSha256 = imageAssetSha256?.lowercase()
            ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    )

    /**
     * Stable cache key for the processed output file: identical
     * settings + identical source map to the same file, so a
     * re-apply with unchanged settings reuses the file instead of
     * re-processing. Any knob change yields a different key.
     */
    fun cacheKey(): String = listOf(
        sourceUri,
        mode.name,
        blurStrength.toString(),
        colorArgb.toString(),
        imageUri ?: "",
        imageAssetId ?: "",
        chromaKeySettings?.toString() ?: "",
        imageAssetSha256 ?: ""
    ).joinToString("|")

    companion object {
        /** Default first-use settings: medium blur. */
        fun defaultFor(sourceUri: String) = BackgroundReplaceSettings(
            mode = BackgroundReplaceMode.BLUR,
            blurStrength = 0.5f,
            sourceUri = sourceUri
        )
    }
}

@Serializable
enum class DenoiseStrength {
    LIGHT,
    MEDIUM,
    STRONG
}

/**
 * One control point of a variable speed curve ([MediaClip.speedPoints]).
 * [timeFraction] is 0..1 across the TRIMMED clip span (0 = first frame,
 * 1 = last frame). [speed] is the playback rate at that point (0.1..10).
 * [sharp] marks an abrupt segment: when true, the segment ENDING at
 * this point interpolates linearly (a straight, near-vertical drop /
 * rise, CapCut velocity-edit style) instead of the default smooth
 * PCHIP curve. Lets one curve mix smooth Bezier-like ramps with
 * sharp cuts and rapid fast/slow flicker (alternating sharp points).
 */
@Serializable
data class SpeedPoint(
    val timeFraction: Float,
    val speed: Float,
    val sharp: Boolean = false
)

enum class SpeedPreset(val label: String, val multiplier: Float) {
    QUARTER("0.25x", 0.25f),
    HALF("0.5x", 0.5f),
    NORMAL("1x", 1f),
    DOUBLE("2x", 2f),
    QUAD("4x", 4f),
    FAST("8x", 8f);

    companion object {
        fun nearest(value: Float): SpeedPreset =
            values().minBy { kotlin.math.abs(it.multiplier - value) }
    }
}

@Serializable
enum class SignatureCorner { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Optional project-owned branding, rendered above every other composition layer. */
@Serializable
data class Signature(
    val text: String = "",
    @Serializable(with = AndroidUriSerializer::class)
    val logoUri: Uri? = null,
    val position: SignatureCorner = SignatureCorner.BOTTOM_RIGHT,
    val fontSize: Float = 18f,
    @Serializable(with = ComposeColorSerializer::class)
    val color: Color = Color.White,
    val alpha: Float = 0.75f,
    val marginDp: Float = 16f,
    val alwaysOn: Boolean = true
)

/** Manual project-wide FX values; a non-null snapshot with a null effect id means explicit Original. */
@Serializable
data class ProjectFxSettings(
    val effectId: String? = null,
    val intensity: Float = 1f,
    val speed: Float = 1f
)

/** Manual project-wide LUT values; a non-null snapshot with a null filter id means explicit Original. */
@Serializable
data class ProjectLutSettings(
    val filterId: String? = null,
    val intensity: Float = 1f
)

/** Color Studio wheel offsets persisted as part of a project grade. */
@Serializable
data class ColorWheelVector(val x: Float = 0f, val y: Float = 0f)

/** Project-wide SDR Color Studio grade, applied to main-track footage before attached titles. */
@Serializable
data class ColorStudioGrade(
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val shadows: ColorWheelVector = ColorWheelVector(),
    val midtones: ColorWheelVector = ColorWheelVector(),
    val highlights: ColorWheelVector = ColorWheelVector(),
    val rCurve: List<Float> = IDENTITY_CURVE,
    val gCurve: List<Float> = IDENTITY_CURVE,
    val bCurve: List<Float> = IDENTITY_CURVE,
    val lumaCurve: List<Float> = IDENTITY_CURVE,
    /** SDR tone-map amount; output remains SDR. */
    val hdr: Float = 0f,
    val sharpness: Float = 0f
) {
    companion object { val IDENTITY_CURVE = listOf(0f, 0.25f, 0.5f, 0.75f, 1f) }
}

/**
 * One named, coloured point annotation on the timeline ruler.
 *
 * A marker labels a content moment ("intro ends", "beat drop"); it has no
 * duration and no clip/track reference. [timeMs] is timeline-absolute and
 * is clamped to >= 0 by the controller at mutation time — the model stays
 * a dumb serializable data class like the other types in this file.
 * [colorArgb] is a full ARGB int (values above 0x7FFFFFFF are negative
 * ints; that is expected and round-trips through JSON as a plain number).
 */
@Serializable
data class TimelineMarker(
    val id: String,
    val timeMs: Long,
    val name: String,
    val colorArgb: Int = DEFAULT_COLOR_ARGB
) {
    companion object {
        /** Default marker colour: amber. */
        val DEFAULT_COLOR_ARGB: Int = 0xFFFFC107.toInt()
    }
}

@Serializable
data class Project(
    val id: String,
    val name: String,
    val durationMs: Long,
    val resolution: String = "4K",
    val fps: Int = 60,
    val clips: List<MediaClip> = emptyList(),
    val audioTracks: List<AudioTrack> = emptyList(),
    /**
     * Last transmission template the user applied to this project.
     * Pure metadata — when the editor opens the project it preloads
     * this template's LUT + FX + intensity so the user starts with
     * the look they had last time. Separate manual FX and LUT overrides
     * may supersede their respective template values. Null means no
     * template was applied; manual choices may still be saved separately.
     *
     * Default-null + a default-value field means the JSON project
     * file stays backwards-compatible: older saved projects without
     * this field deserialise as null and behave exactly as before.
     */
    val lastTransmissionTemplateId: String? = null,
    // Transition hint chosen by the Transmission panel. Project-level
    // for now (per-clip transitions are a follow-up feature); null
    // means "no transition preset was picked". Persisted alongside
    // lastTransmissionTemplateId so the choice survives an app
    // restart.
    val lastTransitionType: String? = null,
    val lastTransitionDurationMs: Long = 500L,
    val transitions: List<ClipTransition> = emptyList(),
    /** User-created transition presets (base preset + duration/strength/direction). */
    val customTransitions: List<CustomTransitionPreset> = emptyList(),
    val stickers: List<StickerOverlay> = emptyList(),
    /** Freehand artwork over video; default-empty for legacy project JSON. */
    val videoDrawings: List<VideoDrawingLayer> = emptyList(),
    /**
     * Named timeline markers (ruler annotations). Project-level like
     * [stickers]/[videoDrawings] so they survive regardless of which side
     * of the typed-timeline authority is active. Default-empty keeps
     * legacy project JSON compatible. NOTE for any future typed-timeline
     * migration: markers must be carried over explicitly or they are lost.
     * Kept sorted by timeMs (then id) by EditorProjectController.
     */
    val markers: List<TimelineMarker> = emptyList(),
    val coverFrameMs: Long? = null,
    val coverCustomUri: String? = null,
    /**
     * Auto-detected source video aspect ratio (width / height).
     * Set automatically when the first video clip is added; null means
     * "not detected yet" (falls back to 16:9). Used to set the preview
     * frame and export output ratio without manual user setup.
     */
    val videoAspectRatio: Float? = null,
    val magicConfig: com.apexstudio.app.data.magic.MagicEnhanceConfig = com.apexstudio.app.data.magic.MagicEnhanceConfig(),
    /**
     * Phase 3: last time this project was saved/edited (epoch ms).
     * Drives the History tab ordering. Defaults to 0 for projects
     * saved before this field existed (they sort last).
     */
    val lastEditedMs: Long = 0L,
    /**
     * Phase 3: user-visible draft label, e.g. "Draft" vs "Project".
     * Pure metadata for the History/Drafts UI.
     */
    val isDraft: Boolean = false,
    /**
     * Version of the main-track timing semantics used when this project was
     * created. Missing in older project JSON, so legacy projects decode as 0.
     * Keep legacy versions unchanged on save: their absolute overlay/music
     * placements are intentionally not rewritten during migration.
     */
    val timingModelVersion: Int = 0,
    /**
     * Version of the typed timeline authority/schema, independent from the
     * main-track timing semantics above. Missing legacy JSON decodes as 0.
     * Ordinary editor projects remain legacy-authoritative until consumers
     * explicitly opt into the typed timeline.
     */
    val timelineAuthorityVersion: Int = 0,
    /** Shared sealed-track timeline; empty by default for existing saved projects. */
    val timeline: Timeline = Timeline(),
    /** Video lanes hidden in the editor; default-empty keeps older project JSON compatible. */
    val hiddenVideoLayers: Set<Int> = emptySet(),
    /** Video lanes locked against editing; default-empty keeps older project JSON compatible. */
    val lockedVideoLayers: Set<Int> = emptySet(),
    /** Optional branding layer; missing in older projects and therefore omitted by default. */
    val signature: Signature? = null,
    /** Explicit FX-only override; null follows the template/default, while effectId=null clears it. */
    val manualFxOverride: ProjectFxSettings? = null,
    /** Project-wide video color/detail adjustments; absent in legacy JSON means no adjustments. */
    val videoAdjustments: VideoAdjustments = VideoAdjustments(),
    /** Manual LUT choice overrides the template LUT; null follows the template/default. */
    val manualLutOverride: ProjectLutSettings? = null,
    /** Optional project-wide Color Studio grade; null preserves legacy project appearance. */
    val colorStudioGrade: ColorStudioGrade? = null,
    /**
     * Time-ranged adjustment layers on the dedicated lane above the video
     * tracks. List order is the stacking order (index 0 = bottom, last =
     * topmost). Default-empty: legacy project JSON without this field decodes
     * to no layers and renders pixel-identically to before (the resolver's
     * legacy path). See [AdjustmentLayerClip] for the documented pixel order.
     */
    val adjustmentLayers: List<AdjustmentLayerClip> = emptyList(),
    /** Adjustment layer ids hidden via the lane eye toggle (bypassed in preview AND export). */
    val hiddenAdjustmentLayers: Set<String> = emptySet(),
    /** Adjustment layer ids locked against move/trim/delete/reorder (still apply normally). */
    val lockedAdjustmentLayers: Set<String> = emptySet(),
    /** Whether the original video audio is muted; missing legacy JSON defaults to unmuted. */
    val originalVideoMuted: Boolean = false,
    /**
     * ApexStudio watermark mandatory for this project. Set to [true] when the project was
     * created by applying a template; the export pipeline then forces the watermark ON and
     * the template flow must not offer its removal. Default [false] keeps legacy and
     * free-form projects on the existing share-to-remove behaviour.
     */
    val watermarkEnabled: Boolean = false,
     /**
     * User watermark applied as a project-level layer. Preview and export both
     * resolve it from this single source of truth, so what the user positions
     * in the editor is exactly what bakes into the MP4. Default = off, so
     * legacy project JSON without this field deserialises unchanged.
     */
    val watermark: WatermarkSettings = WatermarkSettings(),
    /** Global Audio Studio DSP settings (EQ, pitch, reverb, echo, bass boost); defaults keep legacy JSON valid. */
    val audioEffects: ProjectAudioEffects = ProjectAudioEffects()
) {
    /** Conservative warning predicate for legacy projects affected by speed-based duration. */
    fun hasLegacyAbsolutePlacementTimingRisk(): Boolean {
        if (timingModelVersion >= CURRENT_TIMING_MODEL_VERSION) return false
        val hasNonNormalMainVideo = clips.any { clip ->
            clip.trackIndex == 0 && clip.type == ClipType.VIDEO &&
                (kotlin.math.abs(clip.speedMultiplier - 1f) > 0.0001f ||
                    clip.speedPoints.size >= 2)
        }
        val hasIndependentPlacements = clips.any { it.type == ClipType.OVERLAY } ||
            audioTracks.isNotEmpty()
        return hasNonNormalMainVideo && hasIndependentPlacements
    }

    companion object {
        /** Current main-video output duration behavior: trim span / constant speed. */
        const val CURRENT_TIMING_MODEL_VERSION: Int = 1
        /** First version of the complete typed timeline schema. */
        const val CURRENT_TIMELINE_AUTHORITY_VERSION: Int = 1
    }
}

@Serializable
data class ProjectAudioEffects(
    val volume: Float = 0.75f,
    val lowEQ: Short = 0,
    val midEQ: Short = 0,
    val highEQ: Short = 0,
    val pitchSemitones: Float = 0f,
    val reverbEnabled: Boolean = false,
    val reverbPreset: Short = 0,
    val echoEnabled: Boolean = false,
    val bassBoostEnabled: Boolean = false,
    val bassBoostStrength: Short = 0
)

/**
 * One volume keyframe on an [AudioTrack]: an absolute volume value
 * pinned at a timeline-absolute [timeMs]. The track's effective
 * volume interpolates linearly between adjacent pins and clamps to
 * the first/last pin outside the pinned range. Empty list = the
 * scalar [AudioTrack.volume] applies (backwards compatible with
 * projects saved before volume keyframes existed).
 */
@Serializable
data class VolumeKeyframe(
    val id: String,
    val timeMs: Long,
    val volume: Float
)

@Serializable
data class AudioTrack(
    val id: String,
    val name: String,
    val uri: String,
    val volume: Float = 0.75f,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false,
    /**
     * CapCut-style volume animation: per-point volume keyframes over
     * timeline time (distinct from fade in/out, which are envelope
     * ramps at the track edges). Empty = scalar [volume] applies.
     */
    val volumeKeyframes: List<VolumeKeyframe> = emptyList(),
    /** Stereo pan in -1..1; animation is stored as typed timeline keys. */
    val pan: Float = 0f,
    val panKeyframes: List<TimelineKeyframe<Float>> = emptyList(),
    // Per-track trim + fade (all in ms, relative to the source media).
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = 0L,
    /** Timeline placement in project time; independent of source trim. */
    val startTimeMs: Long = 0L,
    /** Original source length; 0 means legacy data only knows trimEndMs. */
    val sourceDurationMs: Long = 0L,
    val fadeInMs: Long = 0L,
    val fadeOutMs: Long = 0L,
    /**
     * Persisted track kind: drives the timeline's A1 (music) / A2 (voice)
     * lane split and the mixer fader labels ("Video", "Music",
     * "Voiceover / SFX"). Defaults to MUSIC so pre-existing saved projects
     * decode unchanged. Voice recordings are stored as SFX.
     */
    val kind: Kind = Kind.MUSIC,
    /** Main-track video clip whose embedded audio was detached into this track. */
    val sourceVideoClipId: String? = null,
    /** Runtime-renderable recipe identity; null for imported and recorded audio. */
    val sfxEffectId: String? = null,
    /** Synthesis gain used to deterministically restore a cleared cached source. */
    val sfxIntensity: Float = 1f,
    /** Optional source license and attribution metadata for downloaded music. */
    val sourceLicense: String? = null,
    val sourceLicenseUrl: String? = null,
    val attributionRequired: Boolean = false,
    val attributionText: String? = null,
    val sourcePageUrl: String? = null,
    val sourceChanges: String? = null
) {
    /**
     * The kind of audio track, used by the mixer UI to label faders
     * ("Video", "Music", "Voiceover / SFX") and to pick a default
     * colour strip. SFX tracks default to a louder volume than music.
     */
    @Serializable
    enum class Kind { ORIGINAL_VIDEO, MUSIC, SFX }

    /** Full source boundary, falling back to the pre-field trim end. */
    val sourceEndMs: Long
        get() = sourceDurationMs.takeIf { it > 0L } ?: trimEndMs

    /** Per-track volume multiplier in 0..1, with mute applied. */
    fun effectiveVolume(): Float = if (isMuted) 0f else volume.coerceIn(0f, 1f)

    /**
     * Interpolated absolute volume at timeline [timeMs] from the
     * volume keyframes; falls back to the scalar [volume] when no
     * volume keyframes exist.
     */
    fun volumeAt(timeMs: Long): Float =
        interpolateVolumeKeyframes(volumeKeyframes.sortedBy { it.timeMs }, volume, timeMs)

    /** [volumeAt] with mute applied (0 when muted). */
    fun effectiveVolumeAt(timeMs: Long): Float =
        if (isMuted) 0f else volumeAt(timeMs).coerceIn(0f, 1f)

    fun panAt(timeMs: Long): Float = interpolatePanKeyframes(panKeyframes.sortedBy { it.timeMs }, pan, timeMs)

    companion object {
        /**
         * Pure interpolation over a pre-sorted volume-keyframe list.
         * The export mixer calls this per sample with a list sorted
         * once per track (sorting per sample would allocate on the
         * audio hot path). [fallback] applies when [sorted] is empty.
         */
        fun interpolateVolumeKeyframes(
            sorted: List<VolumeKeyframe>,
            fallback: Float,
            timeMs: Long
        ): Float {
            if (sorted.isEmpty()) return fallback
            if (timeMs <= sorted.first().timeMs) return sorted.first().volume
            if (timeMs >= sorted.last().timeMs) return sorted.last().volume
            for (i in 0 until sorted.size - 1) {
                val a = sorted[i]
                val b = sorted[i + 1]
                if (timeMs in a.timeMs..b.timeMs) {
                    val span = (b.timeMs - a.timeMs).coerceAtLeast(1L)
                    val frac = (timeMs - a.timeMs).toFloat() / span.toFloat()
                    return a.volume + (b.volume - a.volume) * frac
                }
            }
            return fallback
        }

        /** Pure interpolation over a pre-sorted typed pan track. */
        fun interpolatePanKeyframes(
            sorted: List<TimelineKeyframe<Float>>,
            fallback: Float,
            timeMs: Long
        ): Float = if (sorted.isEmpty()) fallback else Interpolator.valueAt(sorted, timeMs, FloatType)
    }
}

/**
 * One keyframe on a clip. Holds the four animated transform
 * properties every editor supports (translateX, translateY, scale,
 * rotation, opacity) at a single point on the clip's local timeline.
 *
 * `timeMs` is the absolute timeline position (in ms) at which the
 * keyframe's value is "pinned". The [KeyframeTrack] interpolates
 * between adjacent keyframes using the curve shape declared on the
 * later of the two.
 */
@Serializable
data class Keyframe(
    val id: String,
    val timeMs: Long,
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val volume: Float = 1f,
    val effectIntensity: Float = 1f,
    val filterIntensity: Float = 1f,
    /**
     * Per-clip saturation factor pinned by this keyframe (multiplies
     * the project-global saturation; 1f = global grade unchanged,
     * 0f = fully black-and-white). Null = this keyframe does not pin
     * saturation (old keyframes, and overlay/text/sticker keyframes
     * which never touch saturation).
     *
     * Saturation interpolates only over the subsequence of keyframes
     * with a non-null value — see [KeyframeTrack.interpolateAt].
     * Null vs 1f is NOT an inconsistency: null means "no pin" (the
     * keyframe is invisible to the ramp), while 1f is an explicit
     * pin at the current effective factor. New keyframes created via
     * `addKeyframe` / upsert pin the current effective saturation,
     * so a scale-only keyframe preserves the ramp instead of
     * leaving a hole that would clamp backwards.
     */
    val saturation: Float? = null,
    val curve: KeyframeCurve = KeyframeCurve.LINEAR,
    /** Optional custom cubic-Bezier controls for the segment ending at this keyframe. */
    val bezierCp1X: Float? = null,
    val bezierCp1Y: Float? = null,
    val bezierCp2X: Float? = null,
    val bezierCp2Y: Float? = null
) {
    companion object {
        fun identity(timeMs: Long, id: String = java.util.UUID.randomUUID().toString()) =
            Keyframe(id = id, timeMs = timeMs)
    }
}

/**
 * A single keyframeable parameter on a clip, for CapCut-style
 * auto-keyframing: changing [KeyframeParam] at a playhead position
 * with no keyframe nearby auto-generates one there (see
 * `upsertKeyframeParam`). First keyframe stays manual.
 */
enum class KeyframeParam {
    TRANSLATE_X,
    TRANSLATE_Y,
    SCALE,
    ROTATION,
    OPACITY,
    VOLUME,
    EFFECT_INTENSITY,
    FILTER_INTENSITY,
    SATURATION
}

@Serializable
enum class KeyframeCurve {
    /**
     * LINEAR is a straight line; the others are cheap analytic
     * approximations good enough for editor previews — a real CapCut
     * implementation would back these with an ML spline, but the math
     * here is the same `easeOutCubic` / `easeInOutQuad` family every
     * editor uses.
     *
     * SPRING / OVERSHOOT give the buttery CapCut/TikTok feel: springy
     * entrances with a soft overshoot settle, like CapCut's "Spring"
     * and "Bounce" combo animations.
     */
    LINEAR,
    EASE_IN,
    EASE_OUT,
    EASE_IN_OUT,
    BEZIER,
    HOLD,
    /** Damped spring oscillation that settles at 1.0 — CapCut "Spring" feel. */
    SPRING,
    /** Ease-out with a single overshoot past 1.0 — CapCut "Pop/Bounce" feel. */
    OVERSHOOT,
    /** Canonical easeOutBounce: lands, then bounces with decaying height — CapCut "Bounce" graph preset. */
    BOUNCE,
    /** Canonical easeOutElastic: springy oscillation around 1.0 with growing overshoot decay — CapCut "Elastic" graph preset. */
    ELASTIC,
    /** Ease-in cubic: slow start, fast middle — CapCut "Cube In" graph preset. */
    CUBE_IN,
    /** Ease-out cubic: fast start, slow end — CapCut "Cube Out" graph preset. */
    CUBE_OUT,
    /** Cubic ease-in-out: slow start, fast middle, slow end — CapCut "Cube In-Out" graph preset. */
    CUBE_IN_OUT
}

/** Shared easing math for playback, export, and the curve editor graph. */
object KeyframeCurveMath {
    private const val DEFAULT_CP1_X = 1.0 / 3.0
    private const val DEFAULT_CP1_Y = 0.0
    private const val DEFAULT_CP2_X = 2.0 / 3.0
    private const val DEFAULT_CP2_Y = 1.0

    /**
     * Evaluate a normalized curve fraction. Bezier x controls are clamped to
     * [0, 1] so x(t) remains monotonic; y controls may overshoot within
     * [-0.35, 1.35] for pop effects. Missing controls use the legacy smoothstep.
     */
    fun evaluate(
        progress: Float,
        curve: KeyframeCurve,
        bezierCp1X: Float? = null,
        bezierCp1Y: Float? = null,
        bezierCp2X: Float? = null,
        bezierCp2Y: Float? = null
    ): Float = evaluate(
        progress.toDouble(), curve, bezierCp1X, bezierCp1Y, bezierCp2X, bezierCp2Y
    ).toFloat()

    /** Double precision variant used by [KeyframeTrack] on rendered frames. */
    fun evaluate(
        progress: Double,
        curve: KeyframeCurve,
        bezierCp1X: Float? = null,
        bezierCp1Y: Float? = null,
        bezierCp2X: Float? = null,
        bezierCp2Y: Float? = null
    ): Double {
        val t = if (progress.isFinite()) progress.coerceIn(0.0, 1.0) else 0.0
        return when (curve) {
            KeyframeCurve.LINEAR -> t
            KeyframeCurve.EASE_IN -> t * t
            KeyframeCurve.EASE_OUT -> 1.0 - (1.0 - t) * (1.0 - t)
            KeyframeCurve.EASE_IN_OUT -> if (t < 0.5) 2.0 * t * t else 1.0 - 2.0 * (1.0 - t) * (1.0 - t)
            KeyframeCurve.BEZIER -> {
                val custom = bezierCp1X?.isFinite() == true && bezierCp1Y?.isFinite() == true &&
                    bezierCp2X?.isFinite() == true && bezierCp2Y?.isFinite() == true
                val x1 = (if (custom) bezierCp1X!!.toDouble() else DEFAULT_CP1_X).coerceIn(0.0, 1.0)
                val y1 = (if (custom) bezierCp1Y!!.toDouble() else DEFAULT_CP1_Y).coerceIn(-0.35, 1.35)
                val x2 = (if (custom) bezierCp2X!!.toDouble() else DEFAULT_CP2_X).coerceIn(0.0, 1.0)
                val y2 = (if (custom) bezierCp2Y!!.toDouble() else DEFAULT_CP2_Y).coerceIn(-0.35, 1.35)
                cubicBezierAtX(t, x1, y1, x2, y2)
            }
            KeyframeCurve.HOLD -> 0.0
            KeyframeCurve.SPRING -> if (t <= 0.0) 0.0 else if (t >= 1.0) 1.0
                else 1.0 - kotlin.math.exp(-6.0 * t) * kotlin.math.cos(11.0 * t)
            KeyframeCurve.OVERSHOOT -> {
                val c1 = 1.70158
                val c3 = c1 + 1.0
                1.0 + c3 * (t - 1.0).pow(3.0) + c1 * (t - 1.0).pow(2.0)
            }
            KeyframeCurve.BOUNCE -> easeOutBounce(t)
            KeyframeCurve.ELASTIC -> easeOutElastic(t)
            KeyframeCurve.CUBE_IN -> t * t * t
            KeyframeCurve.CUBE_OUT -> 1.0 - (1.0 - t) * (1.0 - t) * (1.0 - t)
            KeyframeCurve.CUBE_IN_OUT ->
                if (t < 0.5) 4.0 * t * t * t
                else 1.0 - (-2.0 * t + 2.0) * (-2.0 * t + 2.0) * (-2.0 * t + 2.0) / 2.0
        }
    }

    /** Canonical easeOutBounce (easings.net): four parabolic arcs, exact 0/1 endpoints, output stays in [0, 1]. */
    private fun easeOutBounce(t: Double): Double {
        val n1 = 7.5625
        val d1 = 2.75
        return when {
            t < 1.0 / d1 -> n1 * t * t
            t < 2.0 / d1 -> {
                val u = t - 1.5 / d1
                n1 * u * u + 0.75
            }
            t < 2.5 / d1 -> {
                val u = t - 2.25 / d1
                n1 * u * u + 0.9375
            }
            else -> {
                val u = t - 2.625 / d1
                n1 * u * u + 0.984375
            }
        }
    }

    /** Canonical easeOutElastic (easings.net): damped sine overshooting 1.0, pinned to exact 0/1 endpoints. */
    private fun easeOutElastic(t: Double): Double {
        if (t <= 0.0) return 0.0
        if (t >= 1.0) return 1.0
        val c4 = (2.0 * kotlin.math.PI) / 3.0
        return 2.0.pow(-10.0 * t) * kotlin.math.sin((t * 10.0 - 0.75) * c4) + 1.0
    }

    /** Solve x(t)=progress with Newton steps and a bounded bisection fallback. */
    private fun cubicBezierAtX(progress: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
        if (progress <= 0.0) return 0.0
        if (progress >= 1.0) return 1.0

        var low = 0.0
        var high = 1.0
        var parameter = progress
        repeat(8) {
            val error = cubicCoordinate(parameter, x1, x2) - progress
            if (kotlin.math.abs(error) <= 1e-8) return cubicCoordinate(parameter, y1, y2)
            if (error < 0.0) low = parameter else high = parameter
            val slope = cubicDerivative(parameter, x1, x2)
            val candidate = if (slope > 1e-8) parameter - error / slope else Double.NaN
            parameter = if (candidate.isFinite() && candidate > low && candidate < high) candidate else (low + high) * 0.5
        }
        repeat(24) {
            parameter = (low + high) * 0.5
            if (cubicCoordinate(parameter, x1, x2) < progress) low = parameter else high = parameter
        }
        return cubicCoordinate((low + high) * 0.5, y1, y2)
    }

    private fun cubicCoordinate(t: Double, p1: Double, p2: Double): Double {
        val inverse = 1.0 - t
        return 3.0 * inverse * inverse * t * p1 + 3.0 * inverse * t * t * p2 + t * t * t
    }

    private fun cubicDerivative(t: Double, p1: Double, p2: Double): Double {
        val inverse = 1.0 - t
        return 3.0 * inverse * inverse * p1 + 6.0 * inverse * t * (p2 - p1) + 3.0 * t * t * (1.0 - p2)
    }
}

/**
 * Full animated-transform track attached to a single clip. The
 * track stores the keyframes sorted by time and exposes
 * [interpolateAt] which returns the (translate, scale, rotation,
 * opacity, volume, effectIntensity, filterIntensity) tuple to render at the given ms.
 */
@Serializable
data class KeyframeTrack(
    val keyframes: List<Keyframe> = emptyList()
) {
    fun isEmpty(): Boolean = keyframes.isEmpty()

    fun sorted(): KeyframeTrack = copy(keyframes = keyframes.sortedBy { it.timeMs })

    // KeyframeTrack is sampled for every preview/export frame. Sort once per immutable track rather
    // than allocating and sorting on the render hot path.
    private val orderedKeyframes: List<Keyframe> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        keyframes.sortedBy { it.timeMs }
    }
    private val saturationKeyframes: List<Keyframe> by lazy(LazyThreadSafetyMode.PUBLICATION) {
        orderedKeyframes.filter { it.saturation != null }
    }

    private fun floatAt(timeMs: Long, valueOf: (Keyframe) -> Float): Float =
        Interpolator.valueAt(
            keys = orderedKeyframes,
            nowMs = timeMs,
            type = FloatType,
            timeMsOf = { it.timeMs },
            valueOf = valueOf,
            // The legacy format assigns a segment's curve to its incoming (later) keyframe.
            easedFraction = { fraction, _, next -> ease(fraction.toDouble(), next).toFloat() },
            exactMatchUsesPriorSegment = true
        )

    /**
     * Return the animated transform at [timeMs] (interpolated from
     * the surrounding keyframes). When no keyframes exist, returns
     * the identity transform (translate 0, scale 1, rotation 0,
     * opacity 1). When [timeMs] is before the first or after the
     * last keyframe, clamps to that endpoint.
     */
    fun interpolateAt(timeMs: Long): AnimatedTransform {
        if (keyframes.isEmpty()) return AnimatedTransform.Identity
        // Saturation interpolates over its own pinned subsequence
        // (keyframes with a non-null saturation), not over the
        // bracketing pair — a scale-only keyframe must not reset the
        // saturation ramp. Null = nothing pins saturation.
        return AnimatedTransform(
            translateX = floatAt(timeMs) { it.translateX },
            translateY = floatAt(timeMs) { it.translateY },
            scale = floatAt(timeMs) { it.scale },
            rotationDeg = floatAt(timeMs) { it.rotationDeg },
            opacity = floatAt(timeMs) { it.opacity },
            volume = floatAt(timeMs) { it.volume },
            effectIntensity = floatAt(timeMs) { it.effectIntensity },
            filterIntensity = floatAt(timeMs) { it.filterIntensity },
            saturation = interpolateSaturation(timeMs)
        )
    }

    /**
     * Interpolated saturation factor at [timeMs] over the subsequence
     * of keyframes with a non-null [Keyframe.saturation], using the
     * later pin's curve. Null when no keyframe pins saturation.
     *
     * Boundary semantics (CapCut per-parameter behaviour):
     * - BEFORE the first pin the clip keeps its BASE saturation
     *   (factor 1f): a saturation pin never retroactively changes
     *   earlier times. (Clamping to the first pin instead would make
     *   a lone pin at t=2500 desaturate the whole clip from t=0.)
     * - AFTER the last pin the value HOLDS at the last pin.
     * - New keyframes pin the current effective saturation, so a
     *   scale-only keyframe preserves — never resets — the ramp.
     */
    private fun interpolateSaturation(timeMs: Long): Float? {
        val pinned = saturationKeyframes
        if (pinned.isEmpty()) return null
        if (timeMs < pinned.first().timeMs) return 1f
        if (timeMs >= pinned.last().timeMs) return pinned.last().saturation
        return Interpolator.valueAt(
            keys = pinned,
            nowMs = timeMs,
            type = FloatType,
            timeMsOf = { it.timeMs },
            valueOf = { requireNotNull(it.saturation) },
            easedFraction = { fraction, _, next -> ease(fraction.toDouble(), next).toFloat() },
            exactMatchUsesPriorSegment = true
        )
    }

    /** True when at least one keyframe pins a saturation value. */
    fun hasSaturationPins(): Boolean = keyframes.any { it.saturation != null }

    /**
     * Effective saturation factor at [timeMs]: the interpolated
     * keyframed factor, or 1f (no change) when nothing pins
     * saturation. The factor MULTIPLIES the project-global
     * saturation — 1f leaves the global grade untouched, 0f is
     * fully black-and-white.
     */
    fun saturationFactorAt(timeMs: Long): Float =
        interpolateAt(timeMs).saturation ?: 1f

    private fun ease(t: Double, keyframe: Keyframe): Double = KeyframeCurveMath.evaluate(
        t,
        keyframe.curve,
        keyframe.bezierCp1X,
        keyframe.bezierCp1Y,
        keyframe.bezierCp2X,
        keyframe.bezierCp2Y
    )

    private fun lerp(a: Float, b: Float, t: Double): Float =
        (a + (b - a) * t.toFloat())
}

/** Snapshot of a keyframe track evaluated at a single time point. */
data class AnimatedTransform(
    val translateX: Float,
    val translateY: Float,
    val scale: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val volume: Float = 1f,
    val effectIntensity: Float = 1f,
    val filterIntensity: Float = 1f,
    /** Interpolated saturation factor, or null when nothing pins it (factor 1f). */
    val saturation: Float? = null
) {
    companion object {
        val Identity = AnimatedTransform(0f, 0f, 1f, 0f, 1f, 1f, 1f, 1f)
    }
}

data class ToolItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val color: Color
)

data class LutPreset(
    val id: String,
    val name: String,
    val thumbnail: String
)

/** Canonical resolution values accepted by the editor and export pipeline. */
object ExportResolution {
    val supported: List<String> = listOf("480P", "720P", "1080P", "1440P", "4K", "8K")

    /**
     * Convert current and historical UI labels to a canonical output preset.
     * 8K remains distinct here; device-specific encoder/render checks must gate it
     * at export time rather than silently changing the requested output to 4K.
     */
    fun canonical(value: String?): String = when {
        value.isNullOrBlank() -> "1080P"
        value.contains("8k", ignoreCase = true) || value.contains("4320") -> "8K"
        value.contains("4k", ignoreCase = true) || value.contains("2160") -> "4K"
        value.contains("1440") || value.contains("2k", ignoreCase = true) -> "1440P"
        value.contains("1080") -> "1080P"
        value.contains("720") -> "720P"
        value.contains("480") -> "480P"
        else -> "1080P"
    }
}

data class ExportSettings(
    val resolution: String = "1080P",
    val frameRate: Int = 60,
    val quality: ExportQuality = ExportQuality.HIGH,
    val estimatedSizeGb: Float = 1.8f,
    // Pro Phase 1: aspect ratio + bitrate controls
    val aspectRatio: String = "16:9", // "16:9" | "9:16" | "1:1"
    val bitrateMbps: Int = 0, // 0 = auto (resolution-based default)
    /**
     * ApexStudio corner watermark for this export. On by default; it is only
     * removed for this export after the user shares the official ApexStudio
     * link and Android confirms the share (RESULT_OK).
     */
    val apexWatermarkEnabled: Boolean = true,
    /** Export-sheet "HD Video" enhance toggle: ESPCN upscale (when in envelope) + colour lift. Default off = legacy export. */
    val hdVideoEnabled: Boolean = false,
    /**
     * "Ultra Smooth HDR" (Video quality tab): HDR-style SDR grade recipe
     * (written into the clip adjustments) + 60 fps export with frame
     * blending when the source is below 60 fps. Session state only; the
     * grade itself persists with the clip adjustments. This is NOT HDR10
     * output — the export stays standard SDR video.
     */
    val ultraSmooth: Boolean = false,
    /**
     * Explicit user opt-in for genuine Dolby Vision encoding (video/dolby-vision).
     * Never silently forced; requires a verified hardware/platform Dolby Vision
     * encoder profile on the current device.
     */
    val dolbyVisionEnabled: Boolean = false,
    /**
     * Explicit HDR/SDR output selection. Defaults to SDR for backwards compatibility.
     * When Dolby Vision is unavailable, the UI offers only genuinely supported
     * fallbacks (HDR10, HLG, or SDR) — never renaming HDR10 as Dolby Vision.
     */
    val hdrOutputMode: HdrOutputMode = HdrOutputMode.SDR
)

/** Honest output dynamic-range target selected by the user for video export. */
enum class HdrOutputMode(val label: String) {
    SDR("SDR"),
    HLG("HLG"),
    HDR10("HDR10"),
    DOLBY_VISION("Dolby Vision")
}

/** Shared source-aspect validation for project creation, preview sizing and export defaults. */
object ProjectAspectRatio {
    fun fromDimensions(width: Int, height: Int, rotationDegrees: Int = 0): Float? {
        if (width <= 0 || height <= 0) return null
        val rotation = ((rotationDegrees % 360) + 360) % 360
        val (displayWidth, displayHeight) = if (rotation == 90 || rotation == 270) {
            height to width
        } else {
            width to height
        }
        val ratio = displayWidth.toFloat() / displayHeight.toFloat()
        return ratio.takeIf { it.isFinite() && it in 0.1f..10f }
    }

    /** Map arbitrary source geometry to one of the editor's supported export presets. */
    fun exportPreset(videoAspectRatio: Float?): String? {
        val ratio = videoAspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f } ?: return null
        return when {
            ratio < 0.9f -> "9:16"
            ratio > 1.1f -> "16:9"
            else -> "1:1"
        }
    }
}

enum class ExportQuality(val label: String) {
    HIGH("High"), MEDIUM("Med"), LOW("Low")
}

/** Selective hue ranges used by the editor's HSL colour controls. */
enum class HslColorRange(val displayName: String, val centerDegrees: Float, val shaderUniformName: String) {
    // Sab rang: har pixel par weight 1 (centerDegrees -1 = sentinel).
    // Circle fit karke saturation badhane par rang lazmi badle —
    // pehle default RED band cyan/skin par kuch nahi karta tha
    // (Prince, 15 Dec 2026).
    ALL("All", -1f, "uHslAll"),
    RED("Red", 0f, "uHslRed"),
    YELLOW("Yellow", 60f, "uHslYellow"),
    GREEN("Green", 120f, "uHslGreen"),
    CYAN("Cyan", 180f, "uHslCyan"),
    BLUE("Blue", 240f, "uHslBlue"),
    MAGENTA("Magenta", 300f, "uHslMagenta")
}

@Serializable
data class HslBandAdjustment(
    @FloatRange(from = -180.0, to = 180.0) val hueShift: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0) val saturation: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0) val lightness: Float = 0f
) {
    val isDefault: Boolean get() = hueShift == 0f && saturation == 0f && lightness == 0f
}

/**
 * Manually selected area for selective HSL (Prince, 14 Dec 2026):
 * colour changes apply ONLY inside the area the user selects, the
 * rest of the video stays exactly as it was. Coordinates are
 * normalised 0..1 (centre + size; centerY in GL space, 0 = bottom,
 * 1 = top, matching the shader's vTextureCoord), shape 0 = ellipse,
 * 1 = rectangle,
 * feather softens the edge, invert flips inside/outside.
 */
@Serializable
data class HslAreaMask(
    val enabled: Boolean = false,
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val width: Float = 0.5f,
    val height: Float = 0.5f,
    val feather: Float = 0.25f,
    val shape: Int = 0,
    val invert: Boolean = false,
    // Halka low level by default (Prince, 15 Dec 2026): area HSL
    // rang ulta heavy lag raha tha. 0.35 = gentle, slider se user
    // manually badhaye. Old projects decode to this gentle level.
    val strength: Float = 0.35f
) {
    fun sanitized(): HslAreaMask {
        fun finite(v: Float, fallback: Float, range: ClosedFloatingPointRange<Float>) =
            (if (v.isFinite()) v else fallback).coerceIn(range)
        return copy(
            centerX = finite(centerX, 0.5f, 0f..1f),
            centerY = finite(centerY, 0.5f, 0f..1f),
            width = finite(width, 0.5f, 0.05f..1f),
            height = finite(height, 0.5f, 0.05f..1f),
            feather = finite(feather, 0.25f, 0f..0.5f),
            shape = shape.coerceIn(0, 1),
            strength = finite(strength, 0.35f, 0f..1f)
        )
    }
}

/** Per-colour HSL offsets; all values default to a neutral, legacy-safe grade. */
@Serializable
data class SelectiveHslAdjustments(
    val all: HslBandAdjustment = HslBandAdjustment(),
    val red: HslBandAdjustment = HslBandAdjustment(),
    val yellow: HslBandAdjustment = HslBandAdjustment(),
    val green: HslBandAdjustment = HslBandAdjustment(),
    val cyan: HslBandAdjustment = HslBandAdjustment(),
    val blue: HslBandAdjustment = HslBandAdjustment(),
    val magenta: HslBandAdjustment = HslBandAdjustment()
) {
    val isDefault: Boolean
        get() = all.isDefault && red.isDefault && yellow.isDefault && green.isDefault &&
            cyan.isDefault && blue.isDefault && magenta.isDefault

    fun forRange(range: HslColorRange): HslBandAdjustment = when (range) {
        HslColorRange.ALL -> all
        HslColorRange.RED -> red
        HslColorRange.YELLOW -> yellow
        HslColorRange.GREEN -> green
        HslColorRange.CYAN -> cyan
        HslColorRange.BLUE -> blue
        HslColorRange.MAGENTA -> magenta
    }

    fun updateRange(range: HslColorRange, transform: (HslBandAdjustment) -> HslBandAdjustment): SelectiveHslAdjustments =
        when (range) {
            HslColorRange.ALL -> copy(all = transform(all))
            HslColorRange.RED -> copy(red = transform(red))
            HslColorRange.YELLOW -> copy(yellow = transform(yellow))
            HslColorRange.GREEN -> copy(green = transform(green))
            HslColorRange.CYAN -> copy(cyan = transform(cyan))
            HslColorRange.BLUE -> copy(blue = transform(blue))
            HslColorRange.MAGENTA -> copy(magenta = transform(magenta))
        }
}

@Serializable
data class VideoAdjustments(
    /** SDR tone-map/color grade only; this field does not signal or produce HDR output. Kept as `hdr` for saved-project compatibility. */
    val hdr: Float = 0f,
    val brilliance: Float = 0f,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val exposure: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val temperature: Float = 0f,
    val tint: Float = 0f,
    val sharpness: Float = 0f,
    val fade: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    // Video Adjustments v2 (photo-editor parity):
    // lightness/whites/blacks/clarity are -1..1, hue is degrees -180..180,
    // denoise is 0..1. All default to "no change" so old saved
    // adjustments keep working (backward compatible).
    @FloatRange(from = -1.0, to = 1.0)
    val lightness: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0)
    val whites: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0)
    val blacks: Float = 0f,
    @FloatRange(from = -180.0, to = 180.0)
    val hue: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0)
    val clarity: Float = 0f,
    @FloatRange(from = 0.0, to = 1.0)
    val denoise: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0)
    val vibrance: Float = 0f,
    val selectiveHsl: SelectiveHslAdjustments = SelectiveHslAdjustments(),
    /** Manual area for selective HSL; disabled = whole frame. */
    val hslArea: HslAreaMask = HslAreaMask(),
    // Half-apply: 0=Full, 1=Left, 2=Right, 3=Top, 4=Bottom. The
    // look applies to that side only; the other side stays original.
    val splitMode: Int = 0,
    val splitPosition: Float = 0.5f,
    val splitFeather: Float = 0.05f,
    /** One-click Colour Match look (LAB mean/std transfer from a reference). */
    val colorMatch: ColorMatchProfile? = null,
    /** 0..1 blend of the colour match; 0 = original pixel. */
    val colorMatchIntensity: Float = 1f
) {
    val isDefault: Boolean
        get() = hdr == 0f &&
                brilliance == 0f &&
                brightness == 0f &&
                contrast == 1f &&
                saturation == 1f &&
                exposure == 0f &&
                highlights == 0f &&
                shadows == 0f &&
                temperature == 0f &&
                tint == 0f &&
                sharpness == 0f &&
                fade == 0f &&
                vignette == 0f &&
                grain == 0f &&
                lightness == 0f &&
                whites == 0f &&
                blacks == 0f &&
                hue == 0f &&
                clarity == 0f &&
                denoise == 0f &&
                vibrance == 0f &&
                selectiveHsl.isDefault &&
                splitMode == 0 &&
                colorMatch == null

    /**
     * True when any adjustment that can't be expressed as a color matrix is
     * active. The live preview (EditorScreen) and the export path
     * (ExportEngine) use this to decide whether the GL shader stage is
     * needed; the matrix stage handles the rest, so nothing double-applies.
     */
    val hasNonMatrixAdjustments: Boolean
        get() = highlights != 0f || shadows != 0f ||
                sharpness != 0f || fade != 0f || vignette != 0f || grain != 0f ||
                lightness != 0f || whites != 0f || blacks != 0f || hue != 0f ||
                vibrance != 0f || clarity != 0f || denoise != 0f ||
                !selectiveHsl.isDefault || colorMatch != null
}

/**
 * Minimum sticker crop-rect edge as a fraction of the source bitmap.
 * Shared by the interactive crop editor ([com.apexstudio.app.ui.screens.editor.StickerCanvas])
 * and [StickerOverlay.sanitizedCrop] so the preview and the export can
 * never disagree on the smallest allowed crop.
 */
const val STICKER_CROP_MIN_FRACTION = 0.05f

@Serializable
data class StickerOverlay(
    val id: String = java.util.UUID.randomUUID().toString(),
    val symbolOrUri: String = "🔥",
    val category: String = "Emoji",
    val name: String = "Sticker",
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val sizeScale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val startMs: Long = 0L,
    val endMs: Long = Long.MAX_VALUE,
    val keyframes: KeyframeTrack = KeyframeTrack(),
    /**
     * Bundled sticker from `assets/stickers/` (e.g. "love/red-heart.webp"),
     * loaded via [com.apexstudio.app.data.stickers.StickerPack]. Null means
     * this is a legacy emoji sticker rendered from [symbolOrUri] as text.
     * Default-null keeps old saved projects deserialising unchanged.
     */
    val assetPath: String? = null,
    // Rect crop of the source bitmap, as fractions (0..1) of the bitmap.
    // (0,0,1,1) = no crop. Applied by the preview Canvas and the export
    // GL sprite renderer, so WYSIWYG holds in both places.
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 1f,
    val cropBottom: Float = 1f,
    /**
     * Shape mask applied on top of the crop: "NONE" (default), "RECT",
     * "OVAL". Only meaningful for PNG stickers.
     */
    val cutoutShape: String = "NONE"
) {
    fun isActiveAt(timeMs: Long): Boolean = timeMs in startMs..endMs

    /**
     * Keyframe-interpolated transform at [timeMs] (translate / scale /
     * rotation / opacity offsets relative to the sticker's base
     * [x]/[y]/[sizeScale]/[rotationDeg]/[opacity]). Identity when the
     * sticker has no keyframes. Preview ([StickerCanvas]) and export
     * ([StickerGlEffect]) both evaluate this single helper so a
     * keyframed sticker moves identically on screen and in the MP4.
     */
    fun effectiveTransformAt(timeMs: Long): AnimatedTransform =
        keyframes.interpolateAt(timeMs)

    /** True for bundled PNG stickers (asset library), false for legacy emoji stickers. */
    fun isPngSticker(): Boolean = !assetPath.isNullOrBlank()

    /** Crop fractions sanitised into a valid rect (left < right, top < bottom, 0..1). */
    fun sanitizedCrop(): FloatArray {
        val min = STICKER_CROP_MIN_FRACTION
        val l = cropLeft.coerceIn(0f, 1f - min)
        val t = cropTop.coerceIn(0f, 1f - min)
        val r = cropRight.coerceIn(min, 1f)
        val b = cropBottom.coerceIn(min, 1f)
        return floatArrayOf(
            minOf(l, r - min),
            minOf(t, b - min),
            maxOf(r, l + min),
            maxOf(b, t + min)
        )
    }
}
