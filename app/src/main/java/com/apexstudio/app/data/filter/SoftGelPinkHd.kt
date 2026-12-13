package com.apexstudio.app.data.filter

object SoftGelPinkHd {
    const val ID = "soft_gel_pink_hd"
    const val FILTER_PRESET_ID = "ff_soft_gel_pink_hd"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Soft Gel Pink HD",
        category = "Skin & Beauty",
        description = "Website settings: blur bg 6, lips pink 50%, eyes outline 23%, blush 43%, warm tint 0.32, glow 0.18, brightness 1.08, contrast 1.12, saturation 1.28, sepia 0.10, vignette 0.22, hair black. Soft gel pink face, ultra soft cake HD, dewy glow skin, pinky lips, warm-pink tone, eyes halki sharp, teeth subtle white, clothes colours tez halki chamak, hair black silky tez, background halka blur (grade approximation).",
        iconEmoji = "🌸",
        gradientColors = listOf(
            0xFFFBCFE8L,
            0xFFF9A8D4L,
            0xFFF472B6L,
            0xFFFDE68AL
        ),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 0.9f,
            saturation = 1.28f,
            vibrance = 0.35f,
            contrast = 1.12f,
            clarity = 0.35f,
            sharpness = 0.55f,
            highlights = 0.9f,
            shadows = 0.20f,
            temperature = 5200f,
            tint = -6f,
            exposure = 0.04f,
            brightness = 0.08f
            vignette = 0.22f,,
            activeProfileId = ID,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    fun isValidConfig(config: GpuFilterConfig): Boolean {
        if (config.filterPresetId != FILTER_PRESET_ID) return false
        if (config.activeProfileId != ID) return false
        if (config.stylisticEffect != StylisticEffectType.NONE) return false
        if (!config.filterIntensity.isFinite()) return false
        if (!config.saturation.isFinite()) return false
        if (!config.vibrance.isFinite()) return false
        if (!config.contrast.isFinite()) return false
        if (!config.clarity.isFinite()) return false
        if (!config.sharpness.isFinite()) return false
        if (!config.highlights.isFinite()) return false
        if (!config.shadows.isFinite()) return false
        if (!config.temperature.isFinite()) return false
        if (!config.tint.isFinite()) return false
        if (!config.exposure.isFinite()) return false
        if (!config.brightness.isFinite()) return false
        if (config.saturation !in 0f..2.5f) return false
        if (config.contrast !in 0.1f..2.5f) return false
        if (config.vibrance !in -1f..1f) return false
        if (config.clarity !in -1f..1f) return false
        if (config.sharpness !in 0f..1f) return false
        if (config.highlights !in 0f..1f) return false
        if (config.shadows !in 0f..1f) return false
        if (config.temperature !in 4500f..5600f) return false
        if (config.tint !in -16f..16f) return false
        if (config.exposure !in -0.05f..0.12f) return false
        if (config.brightness !in -0.1f..0.1f) return false
        if (config.filterIntensity !in 0f..1f) return false
        if (!listOf(config.gamma, config.lightness, config.whites, config.blacks, config.hue, config.vignette, config.grain, config.denoise, config.stylisticIntensity, config.effectParam).all { it.isFinite() }) return false
        if (config.gamma != 1f || config.lightness != 0f || config.whites != 0f || config.blacks != 0f || config.hue != 0f || config.vignette !in 0f..0.3f || config.grain != 0f || config.denoise != 0f) return false
        if (config.stylisticEffect != StylisticEffectType.NONE) return false
        return true
    }
}
