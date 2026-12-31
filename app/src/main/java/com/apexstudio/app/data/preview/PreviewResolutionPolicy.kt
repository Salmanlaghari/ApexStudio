package com.apexstudio.app.data.preview

/**
 * Preview resolution tiers (gap report §3). The preview is permanently
 * separated from export size: export keeps its own full-resolution
 * pipeline, while the preview never exceeds these caps on any device.
 *
 * Ordinal order is severity: a higher ordinal is a LOWER quality tier.
 */
enum class PreviewTier(val capWidth: Int, val capHeight: Int) {
    TIER_720(1280, 720),
    TIER_540(960, 540),
    TIER_360(640, 360),
}

/** Inputs for [PreviewResolutionPolicy]. Pure data — no Android types. */
data class PreviewPolicyInputs(
    val videoTrackCount: Int,
    val hasActiveGlEffectOrTransition: Boolean,
    val isThermalThrottling: Boolean,
    val isScrubbing: Boolean,
    val sourceWidth: Int,
    val sourceHeight: Int,
    val sourceFps: Float?,
    // User-facing preview quality from Settings. "Auto" keeps the device
    // policy; "High"/"720P" request the 720p tier; "Balanced"/"540P"
    // request the 540p tier. These values never touch export settings:
    // export keeps its own resolution/fps/quality.
    val previewQuality: String = "Auto",
    // Low-End Performance Mode (Kamzor Phone Mode). Manual ON only. Its
    // Auto baseline is 540p so a 4 GB phone is not sent to 720p just
    // because the project happens to be simple.
    val lowEndMode: Boolean = false,
)

/** Resolved preview cap: pixel size plus an optional frame-rate cap. */
data class PreviewVideoSize(
    val width: Int,
    val height: Int,
    val maxFrameRate: Float?,
    val tier: PreviewTier,
)

/**
 * Stateless preview-quality policy (gap report §3):
 *
 * - 720p for a single video track with no GL work.
 * - 540p when 2+ video tracks are composited or any GL effect /
 *   transition is active.
 * - 360p while the device reports thermal THROTTLING.
 * - Frame rate is capped at the source rate, and at 60fps while
 *   scrubbing so timeline editing stays smooth at 60fps (Prince,
 *   13 Dec 2026); thermal throttling still drops resolution.
 *
 * Size math never upscales and forces even dimensions (encoders and
 * several GL texture paths require them).
 */
object PreviewResolutionPolicy {

    const val SCRUB_MAX_FPS = 60f

    fun baseTier(inputs: PreviewPolicyInputs): PreviewTier = when {
        // Thermal throttling is an environmental signal: it always wins,
        // even for an explicit manual preview quality.
        inputs.isThermalThrottling -> PreviewTier.TIER_360
        inputs.previewQuality == "720P" || inputs.previewQuality == "High" -> PreviewTier.TIER_720
        inputs.previewQuality == "540P" || inputs.previewQuality == "Balanced" -> PreviewTier.TIER_540
        // Low-end Auto is deliberately a 540p baseline; explicit 720P is
        // still available when the user asks for it.
        inputs.lowEndMode -> PreviewTier.TIER_540
        inputs.videoTrackCount >= 2 || inputs.hasActiveGlEffectOrTransition -> PreviewTier.TIER_540
        else -> PreviewTier.TIER_720
    }

    /**
     * Resolve the effective size. [downgradeSteps] comes from
     * [PreviewAdaptiveDowngrader] and steps the base tier down,
     * floored at TIER_360.
     */
    fun resolve(inputs: PreviewPolicyInputs, downgradeSteps: Int = 0): PreviewVideoSize {
        val base = baseTier(inputs)
        val tier = PreviewTier.entries[
            (base.ordinal + downgradeSteps.coerceAtLeast(0)).coerceAtMost(PreviewTier.TIER_360.ordinal)
        ]

        val srcW = inputs.sourceWidth
        val srcH = inputs.sourceHeight
        val (w, h) = if (srcW <= 0 || srcH <= 0) {
            tier.capWidth to tier.capHeight
        } else {
            // Caps are landscape-shaped (1280x720 etc.); for a portrait
            // source, swap them so the tier means the same short-edge
            // resolution in either orientation.
            val capW = if (srcH > srcW) tier.capHeight else tier.capWidth
            val capH = if (srcH > srcW) tier.capWidth else tier.capHeight
            val scale = minOf(
                1f,
                capW.toFloat() / srcW.toFloat(),
                capH.toFloat() / srcH.toFloat(),
            )
            val scaledW = (srcW * scale).toInt().coerceAtLeast(2)
            val scaledH = (srcH * scale).toInt().coerceAtLeast(2)
            // Force even dimensions, rounding down so we never exceed the cap.
            (scaledW - scaledW % 2) to (scaledH - scaledH % 2)
        }

        val fpsCap = when {
            inputs.isScrubbing -> minOf(inputs.sourceFps ?: SCRUB_MAX_FPS, SCRUB_MAX_FPS)
            inputs.sourceFps != null && inputs.sourceFps > 0f -> inputs.sourceFps
            else -> null
        }
        return PreviewVideoSize(width = w, height = h, maxFrameRate = fpsCap, tier = tier)
    }
}

/**
 * Presentation size for the preview effect graph, or null when no
 * downscale is needed. Null when any dimension is unknown (<= 0) or the
 * source already fits the tier: no upscale and no no-op GL graph.
 * Otherwise the tier dimensions, forced even (GL texture paths) with a
 * minimum of 2. Prepending a Presentation effect of this size makes
 * every downstream GL stage (Ultra Smooth HDR adjustments shader, LUT,
 * beauty) run at the capped tier instead of full source resolution on
 * mid-range phones (Prince, 19 Dec 2026: Ultra Smooth HDR preview black
 * + playback hang on Helio G200). Export never uses this.
 */
fun previewPresentationSize(
    tierWidth: Int,
    tierHeight: Int,
    sourceWidth: Int,
    sourceHeight: Int
): Pair<Int, Int>? {
    if (tierWidth <= 0 || tierHeight <= 0 || sourceWidth <= 0 || sourceHeight <= 0) {
        return null
    }
    if (sourceWidth <= tierWidth && sourceHeight <= tierHeight) {
        return null
    }
    val w = (tierWidth - tierWidth % 2).coerceAtLeast(2)
    val h = (tierHeight - tierHeight % 2).coerceAtLeast(2)
    return w to h
}
