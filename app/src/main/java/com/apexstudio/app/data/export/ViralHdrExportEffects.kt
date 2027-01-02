package com.apexstudio.app.data.export

import android.content.Context
import androidx.media3.common.Effect
import androidx.media3.common.util.UnstableApi
import com.apexstudio.app.data.filter.FilterManifest
import com.apexstudio.app.data.filter.GpuFilterConfig
import com.apexstudio.app.data.filter.GpuStylisticGlEffect
import com.apexstudio.app.data.filter.LutFilterEngine
import com.apexstudio.app.data.filter.LutFilterGlEffect
import com.apexstudio.app.data.filter.OneTapLooks
// Parity with preview and the project export route: the STRONG mapping
// (domain.model) carries colour match and bakes SEPIA/SHARPEN/VIGNETTE
// stylistic contributions into the grade. The weaker data/filter mapping
// silently dropped a per-clip colourMatch grade on this export route.
import com.apexstudio.app.domain.model.toVideoAdjustments

/**
 * Export rendering for a clip's GPU filter config — every config the
 * preview can show, not only one-tap looks (Prince, 16 Dec: export
 * stopped with "This GPU filter edit is not supported for export").
 *
 * - One-tap looks: their LUT + shared adjustment shader (unchanged).
 * - Any other profile / manual GPU edit: the same LUT preset (when
 *   known) + the same adjustments mapping the project path uses.
 * - Stylistic kinds + gamma: [GpuStylisticGlEffect], all kinds.
 *
 * [renderGenericGrade] is false on the project path, which already
 * added the clip's LUT + adjustments in its item graph; there this
 * only adds the stylistic/gamma stage (and the one-tap LUT, which
 * the project item graph cannot resolve from FilterManifest).
 * Nothing here throws for a filter edit: unknown LUT ids simply
 * contribute no LUT stage while the rest of the grade still renders.
 */
@UnstableApi
internal fun addGpuFilterEffects(
    context: Context,
    config: GpuFilterConfig,
    effects: MutableList<Effect>,
    renderGenericGrade: Boolean
) {
    if (config.isDefault) return
    val sanitized = config.sanitizedForExport()

    if (OneTapLooks.isOneTapId(sanitized.activeProfileId) &&
        OneTapLooks.isValidRenderConfig(sanitized)
    ) {
        val preset = LutFilterEngine(context).manifest.filters
            .firstOrNull { it.id == sanitized.filterPresetId }
        if (preset != null && sanitized.filterIntensity > 0f) {
            effects.add(LutFilterGlEffect(context, preset, sanitized.filterIntensity))
        }
        val adjustments = sanitized.toVideoAdjustments()
        if (!adjustments.isDefault) {
            effects.add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(adjustments))
        }
    } else if (renderGenericGrade) {
        val preset = sanitized.filterPresetId?.let { FilterManifest.presetById(it) }
        if (preset != null && sanitized.filterIntensity > 0f) {
            effects.add(LutFilterGlEffect(context, preset, sanitized.filterIntensity))
        }
        val adjustments = sanitized.toVideoAdjustments()
        if (!adjustments.isDefault) {
            effects.add(com.apexstudio.app.data.adjust.AdjustmentsGlEffect(adjustments))
        }
    }

    // VIGNETTE/SEPIA/SHARPEN are already folded into the adjustments
    // mapping above (GpuStylisticGlEffect.BAKED_INTO_ADJUSTMENT_KINDS);
    // adding the full stylistic shader for them double-rendered the
    // effect on this route while preview applied it once. effectiveConfig
    // reduces baked kinds to gamma-only and passes every other kind
    // through, so each effect renders exactly once — same as preview.
    GpuStylisticGlEffect.effectiveConfig(sanitized)?.let { stylisticConfig ->
        effects.add(GpuStylisticGlEffect(stylisticConfig))
    }
}

/** Clamp every field into the preview shader's safe range; never block export. */
internal fun GpuFilterConfig.sanitizedForExport(): GpuFilterConfig = copy(
    filterIntensity = filterIntensity.finiteOr(0f).coerceIn(0f, 1f),
    stylisticIntensity = stylisticIntensity.finiteOr(0f).coerceIn(0f, 1f),
    effectParam = effectParam.finiteOr(0.5f).coerceIn(0f, 1f),
    brightness = brightness.finiteOr(0f).coerceIn(-1f, 1f),
    contrast = contrast.finiteOr(1f).coerceIn(0.1f, 2.5f),
    saturation = saturation.finiteOr(1f).coerceIn(0f, 2.5f),
    temperature = temperature.finiteOr(5000f).coerceIn(2000f, 8000f),
    tint = tint.finiteOr(0f).coerceIn(-100f, 100f),
    exposure = exposure.finiteOr(0f).coerceIn(-2f, 2f),
    gamma = gamma.finiteOr(1f).coerceIn(0.2f, 3f),
    highlights = highlights.finiteOr(1f).coerceIn(0f, 1f),
    shadows = shadows.finiteOr(0f).coerceIn(0f, 1f),
    vibrance = vibrance.finiteOr(0f).coerceIn(-1f, 1f),
    lightness = lightness.finiteOr(0f).coerceIn(-1f, 1f),
    whites = whites.finiteOr(0f).coerceIn(-1f, 1f),
    blacks = blacks.finiteOr(0f).coerceIn(-1f, 1f),
    hue = hue.finiteOr(0f).coerceIn(-180f, 180f),
    vignette = vignette.finiteOr(0f).coerceIn(0f, 1f),
    grain = grain.finiteOr(0f).coerceIn(0f, 1f),
    clarity = clarity.finiteOr(0f).coerceIn(-1f, 1f),
    denoise = denoise.finiteOr(0f).coerceIn(0f, 1f),
    sharpness = sharpness.finiteOr(0f).coerceIn(0f, 1f),
    profileIntensity = profileIntensity.finiteOr(1f).coerceIn(0f, 1f)
)

private fun Float.finiteOr(fallback: Float): Float = if (isFinite()) this else fallback
