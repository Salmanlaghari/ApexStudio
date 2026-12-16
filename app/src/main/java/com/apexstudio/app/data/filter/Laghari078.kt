package com.apexstudio.app.data.filter

private fun laghari078Config(
    profileId: String,
    presetId: String,
    saturation: Float = 1.38f,
    vibrance: Float = 0.52f,
    contrast: Float = 1.20f,
    clarity: Float = 0.62f,
    sharpness: Float = 0.70f,
    highlights: Float = 0.86f,
    shadows: Float = 0.10f,
    temperature: Float = 5350f,
    tint: Float = 6f,
    exposure: Float = 0.06f,
    whites: Float = 0.06f,
    blacks: Float = -0.03f,
    denoise: Float = 0.12f
): GpuFilterConfig = GpuFilterConfig(
    filterPresetId = presetId,
    filterIntensity = 1f,
    activeProfileId = profileId,
    brightness = 0f,
    saturation = saturation,
    vibrance = vibrance,
    contrast = contrast,
    clarity = clarity,
    sharpness = sharpness,
    highlights = highlights,
    shadows = shadows,
    temperature = temperature,
    tint = tint,
    exposure = exposure,
    gamma = 1f,
    lightness = 0f,
    whites = whites,
    blacks = blacks,
    hue = 0f,
    vignette = 0f,
    grain = 0f,
    denoise = denoise,
    stylisticEffect = StylisticEffectType.NONE,
    profileIntensity = 1f
)

private fun isValidLaghari078Config(
    config: GpuFilterConfig,
    profileId: String,
    presetId: String
): Boolean {
    if (config.filterPresetId != presetId) return false
    if (config.activeProfileId != profileId) return false
    if (config.stylisticEffect != StylisticEffectType.NONE) return false

    val finiteValues = listOf(
        config.filterIntensity,
        config.brightness,
        config.saturation,
        config.vibrance,
        config.contrast,
        config.clarity,
        config.sharpness,
        config.highlights,
        config.shadows,
        config.temperature,
        config.tint,
        config.exposure,
        config.gamma,
        config.lightness,
        config.whites,
        config.blacks,
        config.hue,
        config.vignette,
        config.grain,
        config.denoise,
        config.profileIntensity
    )
    if (!finiteValues.all { it.isFinite() }) return false

    if (config.brightness != 0f) return false
    if (config.gamma != 1f) return false
    if (config.lightness != 0f) return false
    if (config.hue != 0f) return false
    if (config.vignette != 0f) return false
    if (config.grain != 0f) return false

    if (config.filterIntensity !in 0f..1f) return false
    if (config.profileIntensity !in 0f..1.5f) return false
    if (config.saturation !in 1f..2.2f) return false
    if (config.vibrance !in 0f..1.5f) return false
    if (config.contrast !in 1f..2f) return false
    if (config.clarity !in 0f..1.5f) return false
    if (config.sharpness !in 0f..1.5f) return false
    if (config.highlights !in 0f..1.5f) return false
    if (config.shadows !in -0.5f..1f) return false
    if (config.temperature !in 5100f..5700f) return false
    if (config.tint !in -50f..50f) return false
    if (config.exposure !in -1f..1f) return false
    if (config.whites !in -0.5f..0.5f) return false
    if (config.blacks !in -0.5f..0.5f) return false
    if (config.denoise !in 0f..1f) return false

    return true
}

object Laghari078Hd {
    const val ID = "laghari078_hd"
    const val FILTER_PRESET_ID = "ff_laghari078_hd"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari 078 HD",
        category = "One-Tap Looks",
        description = "Warm creamy skin, glossy black hair and a vivid cyan kurta against a bright cyan sky; rich HD colour with a polished, creamy finish.",
        iconEmoji = "📸",
        gradientColors = listOf(0xFF0891B2L, 0xFF22D3EEL, 0xFFFDE68AL),
        config = laghari078Config(
            profileId = ID,
            presetId = FILTER_PRESET_ID
        )
    )

    fun isValidConfig(config: GpuFilterConfig): Boolean =
        isValidLaghari078Config(config, ID, FILTER_PRESET_ID)
}

object Laghari078RedLips {
    const val ID = "laghari078_red_lips"
    const val FILTER_PRESET_ID = "ff_laghari078_redlips"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari 078 Red Lips",
        category = "One-Tap Looks",
        description = "Warm creamy skin with bold red lips, glossy black hair and a vivid cyan kurta against a bright cyan sky; saturated and striking.",
        iconEmoji = "💋",
        gradientColors = listOf(0xFFDC2626L, 0xFFF43F5EL, 0xFF0891B2L),
        config = laghari078Config(
            profileId = ID,
            presetId = FILTER_PRESET_ID,
            saturation = 1.45f,
            vibrance = 0.58f,
            clarity = 0.66f,
            sharpness = 0.72f
        )
    )

    fun isValidConfig(config: GpuFilterConfig): Boolean =
        isValidLaghari078Config(config, ID, FILTER_PRESET_ID)
}

object Laghari078Soft {
    const val ID = "laghari078_soft"
    const val FILTER_PRESET_ID = "ff_laghari078_soft"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari 078 Soft",
        category = "One-Tap Looks",
        description = "Warm creamy skin, soft black hair and a cyan kurta against a bright cyan sky; indoor-safe, gentler and softer with a creamy glow.",
        iconEmoji = "🌸",
        gradientColors = listOf(0xFF67E8F9L, 0xFFFDE68AL, 0xFFFBCFE8L),
        config = laghari078Config(
            profileId = ID,
            presetId = FILTER_PRESET_ID,
            saturation = 1.22f,
            vibrance = 0.42f,
            contrast = 1.10f,
            clarity = 0.40f,
            sharpness = 0.50f,
            highlights = 0.90f,
            shadows = 0.14f,
            temperature = 5300f,
            exposure = 0.04f,
            denoise = 0.16f
        )
    )

    fun isValidConfig(config: GpuFilterConfig): Boolean =
        isValidLaghari078Config(config, ID, FILTER_PRESET_ID)
}

object Laghari078 {
    val ALL: List<GpuColorProfile> = listOf(
        Laghari078Hd.PROFILE,
        Laghari078RedLips.PROFILE,
        Laghari078Soft.PROFILE
    )

    fun isId(id: String?): Boolean = ALL.any { it.id == id }

    fun isValidRenderConfig(config: GpuFilterConfig): Boolean = when (config.activeProfileId) {
        Laghari078Hd.ID -> Laghari078Hd.isValidConfig(config)
        Laghari078RedLips.ID -> Laghari078RedLips.isValidConfig(config)
        Laghari078Soft.ID -> Laghari078Soft.isValidConfig(config)
        else -> false
    }
}
