package com.apexstudio.app.ui.screens.editor

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.media3.common.Effect
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.StylisticEffectType
import com.apexstudio.app.data.adjust.AdjustmentsGlEffect
import com.apexstudio.app.data.magic.MagicEnhanceConfig
import com.apexstudio.app.data.magic.MagicEnhanceGlEffect
import com.apexstudio.app.domain.model.VideoAdjustments
import com.apexstudio.app.domain.model.toVideoAdjustments

/** Effects built from the editor's active LUT, adjustments, FX and keyframe state. */
internal val LocalEditorPreviewEffects = staticCompositionLocalOf<List<Effect>> { emptyList() }


/**
 * Where a paused preview must seek so Media3 presents a fresh frame
 * through the current effect graph, or null when no refresh seek is
 * possible/needed. STATE_ENDED is the trap (Prince, 20 Dec 2026):
 * playhead parked at the clip end, filter tile tapped, effect graph
 * installed — but an ended player presents no new frame, so the
 * preview looked unchanged. Ended (or at-duration) positions step
 * back a quarter second so a real frame exists to grade.
 * Playback-state ints are Media3 Player.STATE_* values, passed as
 * plain ints so this stays JVM-testable without Android.
 */
internal fun pausedPreviewRefreshPositionMs(
    playbackState: Int,
    currentPositionMs: Long,
    durationMs: Long,
): Long? {
    val position = currentPositionMs.coerceAtLeast(0L)
    val endStepBackMs = 250L
    return when (playbackState) {
        // Player.STATE_READY, Player.STATE_BUFFERING
        3, 2 -> if (durationMs > 0L && position >= durationMs) {
            (durationMs - endStepBackMs).coerceAtLeast(0L)
        } else {
            position
        }
        // Player.STATE_ENDED
        4 -> if (durationMs > 0L) {
            (durationMs - endStepBackMs).coerceAtLeast(0L)
        } else {
            (position - endStepBackMs).coerceAtLeast(0L)
        }
        else -> null
    }
}

/** Keep crop/preset/workspace stages ahead of the export-parity editor grade stages. */
internal fun mergeEditorPreviewEffects(
    geometryAndWorkspaceEffects: List<Effect>,
    editorGradeEffects: List<Effect>,
): List<Effect> = geometryAndWorkspaceEffects + editorGradeEffects

/**
 * Compose grading remains the photo path and the explicit video A/B
 * compare fallback. Video with an active global filter renders the real
 * LUT once through the Media3 chain (EditorScreen installs
 * LutFilterGlEffect for exactly that condition) — the extra Compose wash
 * that `hasActiveFilter` used to force here double-applied the LUT and
 * made the preview visibly stronger than the export.
 */
internal fun shouldRenderComposeGrade(isPhotoClip: Boolean, lutCompareMode: Boolean, hasActiveFilter: Boolean = false): Boolean =
    isPhotoClip || lutCompareMode

/** Video FX are processed by Media3; photos retain their Compose FX path. */
internal fun shouldRenderComposeFx(isPhotoClip: Boolean): Boolean = isPhotoClip

/**
 * True when the transition-composition preview can represent this
 * config in Media3. Since the transition chain gained the same
 * GpuStylisticGlEffect stage as the main preview, every config renders
 * for real there — gamma and all stylistic kinds included — so nothing
 * blocks the composition preview anymore. The parameter is kept for
 * call-site compatibility.
 */
@Suppress("UNUSED_PARAMETER")
internal fun gpuFilterConfigTransitionRepresentable(config: GpuFilterConfig): Boolean = true

/**
 * GPU filter configs use Media3 when their preset (if any) is resolvable.
 * Stylistic kinds and gamma no longer force the Compose approximation on
 * video: they now render through GpuStylisticGlEffect inside the preview
 * GL chain — the SAME shader export uses — and profile grades have rendered
 * through the AdjustmentsGlEffect stage since 19 Dec. The old gate sent
 * 15 of 19 stylistic kinds plus every gamma edit to a fake Compose canvas
 * overlay that never touched the actual video pixels, while export applied
 * the real shader (preview != export).
 */
internal fun gpuFilterConfigUsesMedia3(config: GpuFilterConfig): Boolean {
    return config.filterPresetId == null || FilterManifest.presetById(config.filterPresetId) != null
}

/**
 * True when the per-clip parametric grade (Temperature/Tint/Exposure/
 * Contrast/Saturation/...) differs from default and therefore needs
 * the Media3 AdjustmentsGlEffect stage in preview. This is
 * deliberately independent of activeProfileId/gamma/stylistic kind:
 * export renders the grade for profile configs too, so gating the
 * preview stage on gpuFilterConfigUsesMedia3 made every Colour and
 * Beauty Glow slider look dead after any one-tap look tap (Prince,
 * 19 Dec 2026).
 */
internal fun gpuFilterGradeStageActive(config: GpuFilterConfig): Boolean =
    !config.toVideoAdjustments().isDefault

/**
 * Intensity, beauty and grade slider values are per-frame uniforms;
 * changing them must not rebuild the decoder/GL graph. Beauty and
 * grade are normalized to on/off markers: the effect node appears
 * when any slider leaves its default and disappears when all return
 * to default, while the values themselves flow through live
 * providers (Prince, 14 Dec 2026 beauty; 19 Dec 2026 grade sliders
 * reinstalled the chain per tick and never showed live). Structural
 * fields (preset/profile/stylistic/gamma) stay in the key.
 */
internal fun gpuFilterConfigPreviewKey(config: GpuFilterConfig): GpuFilterConfig =
    config.copy(
        filterIntensity = 0f,
        // Grade marker: brightness carries only the on/off bit.
        brightness = if (gpuFilterGradeStageActive(config)) GRADE_STAGE_MARKER else 0f,
        contrast = 1f,
        saturation = 1f,
        temperature = 5000f,
        tint = 0f,
        exposure = 0f,
        highlights = 1f,
        shadows = 0f,
        vibrance = 0f,
        lightness = 0f,
        whites = 0f,
        blacks = 0f,
        hue = 0f,
        vignette = 0f,
        grain = 0f,
        clarity = 0f,
        denoise = 0f,
        sharpness = 0f,
        beauty = if (config.beauty.isDefault) {
            com.apexstudio.app.domain.model.BeautySettings()
        } else {
            com.apexstudio.app.domain.model.BeautySettings(skinSmooth = 1f)
        },
        // Colour Match is a live uniform: only its presence is structural,
        // so dragging the strength slider never reinstalls the GL chain.
        colorMatch = if (config.colorMatch != null) {
            com.apexstudio.app.domain.model.ColorMatchProfile(id = "colour-match")
        } else null,
        colorMatchIntensity = 1f,
        // Stylistic intensity / effect param / gamma values are live
        // uniforms now (GpuStylisticGlEffect providers). Only the kind and
        // the on/off transitions stay structural, so dragging those
        // sliders updates the shader per frame instead of reinstalling
        // the whole GL chain on every tick.
        stylisticIntensity = if (config.stylisticEffect != StylisticEffectType.NONE &&
            config.stylisticIntensity > 0f
        ) 1f else 0f,
        effectParam = 0.5f,
        gamma = if (config.gamma != 1f) GAMMA_STAGE_MARKER else 1f
    )

private const val GRADE_STAGE_MARKER = 0.001f
private const val GAMMA_STAGE_MARKER = 1.0001f

/** Keep the legacy visual fallback for photos, A/B compare, and GPU-only profile/shader modes. */
internal fun shouldRenderComposeGpuFilter(
    isPhotoClip: Boolean,
    compareMode: Boolean,
    config: GpuFilterConfig,
): Boolean = isPhotoClip || compareMode || !gpuFilterConfigUsesMedia3(config)

/** Video keyframes render in Media3; still images retain their Compose transform. */
internal fun composeTransformForPreview(
    isPhotoClip: Boolean,
    animatedTransform: AnimatedTransform,
): AnimatedTransform = if (isPhotoClip) animatedTransform else AnimatedTransform.Identity

/** Live decoded geometry wins; a persisted source ratio prevents a new portrait project flashing landscape. */
internal fun editorPreviewStageAspectRatio(
    sourceAspectRatio: Float?,
    projectAspectRatio: Float?,
    fallbackAspectRatio: Float,
): Float = sourceAspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: projectAspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: fallbackAspectRatio.takeIf { it.isFinite() && it in 0.1f..10f }
    ?: LOCKED_EDITOR_PREVIEW_ASPECT

/** Backwards-compatible two-argument helper for callers without persisted project metadata. */
internal fun editorPreviewStageAspectRatio(sourceAspectRatio: Float?, fallbackAspectRatio: Float): Float =
    editorPreviewStageAspectRatio(
        sourceAspectRatio = sourceAspectRatio,
        projectAspectRatio = null,
        fallbackAspectRatio = fallbackAspectRatio
    )

/** Select the denser mobile editor shell only for a clearly horizontal project composition. */
internal fun usesHorizontalProjectLayout(aspectRatio: Float?): Boolean =
    aspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f }?.let { it > 1.1f } == true

/** Keep the phone preview usable above the adaptive workspace's scrollable timeline pane. */
internal const val MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP = 180f

/**
 * Use the preview pane's allocated height directly. The legacy [reservedHeight] argument stays
 * for call compatibility, but subtracting dynamic timeline rows here double-counts the sibling
 * timeline pane and collapses landscape previews on multilayer projects.
 */
@Suppress("UNUSED_PARAMETER")
internal fun previewStageHeightBudget(availableHeight: Float, reservedHeight: Float): Float {
    if (availableHeight.isNaN() || availableHeight <= 0f) return 0f
    if (availableHeight == Float.POSITIVE_INFINITY) return MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP
    return availableHeight.coerceAtLeast(MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP)
}

/**
 * Stage size fitted inside the allocated preview area with breathing
 * room on every side, so the frame never touches the header above or
 * the transport/timeline chrome below (Prince, 11 Dec 2026: the 9:16
 * preview stretched up to the Export row). Insets are total dp
 * reserved horizontally/vertically; fullscreen passes zero.
 */
internal fun containedPreviewStageSize(
    maxWidth: Float,
    maxHeight: Float,
    aspectRatio: Float?,
    horizontalInset: Float,
    verticalInset: Float,
): PreviewStageSize? {
    val availableWidth = (maxWidth - horizontalInset.coerceAtLeast(0f)).coerceAtLeast(1f)
    // The margin never eats the stable minimum preview height: on a
    // short landscape pane the stage keeps its 180dp floor and the
    // inset yields instead.
    val availableHeight = (maxHeight - verticalInset.coerceAtLeast(0f))
        .coerceAtLeast(minOf(maxHeight, MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP))
        .coerceAtLeast(1f)
    val contained = fittedPreviewStageSize(availableWidth, availableHeight, aspectRatio)
    // The margin also yields when it would shrink the stage below
    // the stable minimum height through the aspect ratio (a 320dp
    // wide landscape pane: insetting the width drops a 16:9 stage
    // from 180dp to 167dp tall).
    if (contained != null &&
        contained.height < MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP &&
        maxHeight >= MIN_STABLE_PHONE_PREVIEW_HEIGHT_DP
    ) {
        return fittedPreviewStageSize(maxWidth, maxHeight, aspectRatio) ?: contained
    }
    return contained
}

/** Pixel-independent size of a source-ratio preview stage fitted inside the available phone viewport. */
internal data class PreviewStageSize(val width: Float, val height: Float)

internal fun fittedPreviewStageSize(
    maxWidth: Float,
    maxHeight: Float,
    aspectRatio: Float?,
): PreviewStageSize? {
    if (!maxWidth.isFinite() || !maxHeight.isFinite() || maxWidth <= 0f || maxHeight <= 0f) return null
    val aspect = aspectRatio?.takeIf { it.isFinite() && it in 0.1f..10f } ?: return null
    return if (maxWidth / maxHeight > aspect) {
        PreviewStageSize(maxHeight * aspect, maxHeight)
    } else {
        PreviewStageSize(maxWidth, maxWidth / aspect)
    }
}


/**
 * Live per-clip grade values for AdjustmentsGlEffect providers.
 * Kept outside EditorScreenContent: that composable is at the DEX
 * verifier register limit (VerifyError copy1 v1<-v349 on device),
 * so new state/effect construction must live in helper functions.
 */
internal class LiveGpuAdjustments(
    private val liveConfig: java.util.concurrent.atomic.AtomicReference<GpuFilterConfig>,
) {
    @Volatile private var cachedFor: GpuFilterConfig? = null
    @Volatile private var cached: VideoAdjustments = VideoAdjustments()

    fun get(): VideoAdjustments {
        val config = liveConfig.get()
        if (config !== cachedFor) {
            cachedFor = config
            cached = config.toVideoAdjustments()
        }
        return cached
    }
}

/** Adjustments effect whose providers read live slider values per frame. */
internal fun liveAdjustmentsGlEffect(
    base: VideoAdjustments,
    live: LiveGpuAdjustments,
): AdjustmentsGlEffect = AdjustmentsGlEffect(
    adjustments = base,
    brightnessProvider = { live.get().brightness },
    contrastProvider = { live.get().contrast },
    saturationProvider = { live.get().saturation },
    exposureProvider = { live.get().exposure },
    temperatureProvider = { live.get().temperature },
    tintProvider = { live.get().tint },
    highlightsProvider = { live.get().highlights },
    shadowsProvider = { live.get().shadows },
    vibranceProvider = { live.get().vibrance },
    clarityProvider = { live.get().clarity },
    denoiseProvider = { live.get().denoise },
    sharpnessProvider = { live.get().sharpness },
    vignetteProvider = { live.get().vignette },
    grainProvider = { live.get().grain },
    lightnessProvider = { live.get().lightness },
    whitesProvider = { live.get().whites },
    blacksProvider = { live.get().blacks },
    hueProvider = { live.get().hue },
    colorMatchProvider = { live.get().colorMatch },
    colorMatchIntensityProvider = { live.get().colorMatchIntensity },
)


/**
 * Live Magic Studio values for the preview GL stage. Magic used to
 * preview through a Compose Canvas blend overlay over the video
 * surface; Compose blend modes do not blend with the separate
 * TextureView pixels, so sliders at 80-90% changed nothing on
 * screen (Prince, 20 Dec 2026: "Magic apply nahi huta"). The real
 * MagicEnhanceGlEffect now runs in the preview chain with per-frame
 * providers, exactly like grade/beauty: the chain only reinstalls
 * when the stage appears/disappears, slider ticks change uniforms.
 * Kept outside EditorScreenContent (DEX verifier register limit).
 */
internal class LiveMagicPreview {
    @Volatile var config: MagicEnhanceConfig = MagicEnhanceConfig()
    @Volatile var compareSplit: Float = 0f

    fun update(config: MagicEnhanceConfig, compareMode: Boolean, compareSplit: Float) {
        this.config = config
        this.compareSplit = sanitizedMagicCompareSplit(compareMode, compareSplit)
    }
}

/** Stage installs only while Magic is actually active. */
internal fun magicPreviewStageActive(config: MagicEnhanceConfig): Boolean =
    config.sanitized().isActive

/** 0 = full Magic frame; compare split stays inside the frame. */
internal fun sanitizedMagicCompareSplit(compareMode: Boolean, split: Float): Float =
    if (!compareMode || !split.isFinite()) 0f else split.coerceIn(0.08f, 0.92f)

/** Magic effect whose providers read live slider/compare values per frame. */
internal fun liveMagicGlEffect(live: LiveMagicPreview): MagicEnhanceGlEffect =
    MagicEnhanceGlEffect(
        configProvider = { live.config },
        compareSplitProvider = { live.compareSplit }
    )

/**
 * Quantized Magic values for the transition bridge cache key:
 * slider micro-ticks must not thrash bridge renders, real changes
 * must re-render the baked junction segment.
 */
internal fun magicBridgeFingerprint(config: MagicEnhanceConfig): String {
    val cfg = config.sanitized()
    fun q(v: Float) = kotlin.math.round(v * 20f) / 20f
    return listOf(
        cfg.isActive, q(cfg.hdrStrength), q(cfg.pixelClean), q(cfg.sharpness),
        q(cfg.clarity), q(cfg.vibrance), q(cfg.shadowLift),
        q(cfg.highlightRecover), q(cfg.warmth), q(cfg.gradeTintR),
        q(cfg.gradeTintG), q(cfg.gradeTintB), cfg.motionClarity
    ).joinToString(":")
}
