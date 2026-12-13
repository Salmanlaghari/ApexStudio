package com.apexstudio.app.data.filter

object HdrSmoothScan {
    const val ID = "hdr_smooth_scan"
    const val FILTER_PRESET_ID = "ff_hdr_smooth_scan"

    val SATURATION_RANGE = 0.0f..2.5f
    val VIBRANCE_RANGE = -1.0f..1.5f
    val CONTRAST_RANGE = 0.0f..2.0f
    val CLARITY_RANGE = -1.0f..1.0f
    val SHARPNESS_RANGE = 0.0f..1.5f
    val HIGHLIGHTS_RANGE = -1.0f..1.0f
    val SHADOWS_RANGE = -1.0f..1.0f
    val TEMPERATURE_RANGE = 2500.0f..8000.0f
    val TINT_RANGE = -50.0f..50.0f
    val EXPOSURE_RANGE = -1.0f..1.0f
    val FILTER_INTENSITY_RANGE = 0.0f..1.0f

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "HDR Smooth Scan",
        category = "HDR",
        description = "Teal-orange HDR smooth with turquoise cyan shiny kurta pop, warm glowing skin, pink-red lips, white teeth, black hair with teal sheen, copper/teal leaves background and scan wipe reveal feel.",
        iconEmoji = "🌊",
        gradientColors = listOf(0xFF00E5D4, 0xFF0FB5A8, 0xFFFF8A3D, 0xFFB87333),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 0.92f,
            saturation = 1.7f,
            vibrance = 0.65f,
            contrast = 1.35f,
            clarity = 0.7f,
            sharpness = 0.8f,
            highlights = 0.85f,
            shadows = 0.20f,
            temperature = 5450f,
            tint = -4f,
            exposure = 0.05f,
            activeProfileId = ID,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    fun isValidConfig(config: GpuFilterConfig): Boolean {
        return config.filterPresetId == FILTER_PRESET_ID &&
            config.activeProfileId == ID &&
            config.filterIntensity in FILTER_INTENSITY_RANGE &&
            config.saturation in SATURATION_RANGE &&
            config.vibrance in VIBRANCE_RANGE &&
            config.contrast in CONTRAST_RANGE &&
            config.clarity in CLARITY_RANGE &&
            config.sharpness in SHARPNESS_RANGE &&
            config.highlights in HIGHLIGHTS_RANGE &&
            config.shadows in SHADOWS_RANGE &&
            config.temperature in TEMPERATURE_RANGE &&
            config.tint in TINT_RANGE &&
            config.exposure in EXPOSURE_RANGE &&
            config.brightness.isFinite() && config.brightness in -0.1f..0.1f &&
            listOf(config.gamma, config.lightness, config.whites, config.blacks, config.hue, config.vignette, config.grain, config.denoise, config.stylisticIntensity, config.effectParam).all { it.isFinite() } &&
            config.gamma == 1f && config.lightness == 0f && config.whites == 0f &&
            config.blacks == 0f && config.hue == 0f && config.vignette == 0f &&
            config.grain == 0f && config.denoise == 0f &&
            config.stylisticEffect == StylisticEffectType.NONE
    }

    fun reducedConfig(config: GpuFilterConfig): GpuFilterConfig {
        return config.copy(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = config.filterIntensity.coerceIn(FILTER_INTENSITY_RANGE),
            saturation = config.saturation.coerceIn(SATURATION_RANGE),
            vibrance = config.vibrance.coerceIn(VIBRANCE_RANGE),
            contrast = config.contrast.coerceIn(CONTRAST_RANGE),
            clarity = config.clarity.coerceIn(CLARITY_RANGE),
            sharpness = config.sharpness.coerceIn(SHARPNESS_RANGE),
            highlights = config.highlights.coerceIn(HIGHLIGHTS_RANGE),
            shadows = config.shadows.coerceIn(SHADOWS_RANGE),
            temperature = config.temperature.coerceIn(TEMPERATURE_RANGE),
            tint = config.tint.coerceIn(TINT_RANGE),
            exposure = config.exposure.coerceIn(EXPOSURE_RANGE),
            activeProfileId = ID,
            stylisticEffect = StylisticEffectType.NONE
        )
    }
}
