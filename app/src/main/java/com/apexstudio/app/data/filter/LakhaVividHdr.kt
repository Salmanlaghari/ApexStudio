package com.apexstudio.app.data.filter

// Laghari Vivid HDR: brand-new glowing cyan / vivid orange-red daylight HDR look.
// Stronger than Vivid HDR Pop, but highlights/shadows are kept clip-safe-ish.
object LakhaVividHdr {
    const val ID = "lakha_vivid_hdr"
    const val FILTER_PRESET_ID = "ff_lakha_vivid_hdr"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari Vivid HDR",
        category = "One-Tap Looks",
        description = "Glowing vivid cyan sky, orange-red lip pop, warm skin and very strong saturation, contrast, clarity and sharpness for daylight selfie HDR.",
        iconEmoji = "🌈",
        gradientColors = listOf(0xFF00C8FFL, 0xFF00E5FFL, 0xFF0090FFL, 0xFFFF5A1FL),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 1f,
            activeProfileId = ID,
            brightness = 0f,
            saturation = 2.05f,
            vibrance = 0.9f,
            contrast = 1.58f,
            clarity = 1.0f,
            sharpness = 1.0f,
            highlights = 0.9f,
            shadows = 0.02f,
            temperature = 5600f,
            tint = 10f,
            exposure = 0.10f,
            gamma = 1f,
            lightness = 0f,
            whites = 0f,
            blacks = 0f,
            hue = 0f,
            vignette = 0f,
            grain = 0f,
            denoise = 0f,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    // Allows Customize slider reductions while keeping this look's identity ranges.
    fun isValidConfig(config: GpuFilterConfig): Boolean {
        val finite = listOf(
            config.filterIntensity, config.saturation, config.vibrance, config.contrast,
            config.clarity, config.sharpness, config.highlights, config.shadows,
            config.tint, config.exposure, config.brightness, config.gamma,
            config.lightness, config.whites, config.blacks, config.hue,
            config.vignette, config.grain, config.denoise
        ).all { it.isFinite() }
        if (!finite) return false
        return config.filterPresetId == FILTER_PRESET_ID &&
            config.activeProfileId == ID &&
            config.filterIntensity >= 0f && config.filterIntensity <= 1f &&
            config.saturation >= 0f && config.saturation <= 2.5f &&
            config.contrast >= 0.1f && config.contrast <= 2.5f &&
            config.vibrance >= -1f && config.vibrance <= 1f &&
            config.clarity >= -1f && config.clarity <= 1f &&
            config.sharpness >= 0f && config.sharpness <= 1f &&
            config.highlights >= 0f && config.highlights <= 1f &&
            config.shadows >= 0f && config.shadows <= 1f &&
            config.temperature >= 5000f && config.temperature <= 5800f &&
            config.tint >= 0f && config.tint <= 16f &&
            config.exposure >= 0f && config.exposure <= 0.15f &&
            config.brightness == 0f &&
            config.gamma == 1f &&
            config.lightness == 0f &&
            config.whites == 0f &&
            config.blacks == 0f &&
            config.hue == 0f &&
            config.vignette == 0f &&
            config.grain == 0f &&
            config.denoise == 0f &&
            config.stylisticEffect == StylisticEffectType.NONE
    }
}

// Laghari Fields HDR: Prince Lakhas video level — cyan sky, vivid green
// fields, orange lips, sharp HDR. Filter, not a camera lens: stronger
// than Laghari Vivid HDR via its own LUT (ff_lakha_fields_hdr.cube).
object LakhaFieldsHdr {
    const val ID = "lakha_fields_hdr"
    const val FILTER_PRESET_ID = "ff_lakha_fields_hdr"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari Fields HDR",
        category = "One-Tap Looks",
        description = "Exact palette grade: sky cyan #3FB9FE, warm golden tan #D69E7B, jet black #191616, coral rose lips #E55B4B, olive #8B8C69, white #F5F7FA. HSL sky pop, warm skin preserved, light grain + vignette.",
        iconEmoji = "🌾",
        gradientColors = listOf(0xFF00C8FFL, 0xFF00E676L, 0xFF76FF03L, 0xFFFF6D00L),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 1f,
            activeProfileId = ID,
            brightness = 0f,
            saturation = 2.1f,
            vibrance = 0.9f,
            contrast = 1.55f,
            clarity = 1f,
            sharpness = 1f,
            highlights = 0.85f,
            shadows = 0.05f,
            temperature = 5600f,
            tint = 8f,
            exposure = 0.12f,
            gamma = 1f,
            lightness = 0f,
            whites = 0.1f,
            blacks = -0.05f,
            hue = 0f,
            vignette = 0.18f,
            grain = 0.08f,
            denoise = 0f,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    // Allows Customize slider reductions while keeping this look's identity ranges.
    fun isValidConfig(config: GpuFilterConfig): Boolean {
        val finite = listOf(
            config.filterIntensity, config.saturation, config.vibrance, config.contrast,
            config.clarity, config.sharpness, config.highlights, config.shadows,
            config.tint, config.exposure, config.brightness, config.gamma,
            config.lightness, config.whites, config.blacks, config.hue,
            config.vignette, config.grain, config.denoise
        ).all { it.isFinite() }
        if (!finite) return false
        return config.filterPresetId == FILTER_PRESET_ID &&
            config.activeProfileId == ID &&
            config.filterIntensity >= 0f && config.filterIntensity <= 1f &&
            config.saturation >= 0f && config.saturation <= 2.5f &&
            config.contrast >= 0.1f && config.contrast <= 2.5f &&
            config.vibrance >= -1f && config.vibrance <= 1f &&
            config.clarity >= -1f && config.clarity <= 1f &&
            config.sharpness >= 0f && config.sharpness <= 1f &&
            config.highlights >= 0f && config.highlights <= 1f &&
            config.shadows >= 0f && config.shadows <= 1f &&
            config.temperature >= 5000f && config.temperature <= 5800f &&
            config.tint >= 0f && config.tint <= 16f &&
            config.exposure >= 0f && config.exposure <= 0.15f &&
            config.brightness == 0f &&
            config.gamma == 1f &&
            config.lightness == 0f &&
            config.whites in -0.2f..0.3f &&
            config.blacks in -0.2f..0.2f &&
            config.hue == 0f &&
            config.vignette in 0f..0.5f &&
            config.grain in 0f..0.3f &&
            config.denoise == 0f &&
            config.stylisticEffect == StylisticEffectType.NONE
    }
}

object LakhaSunlit {
    const val ID = "lakha_sunlit"
    const val FILTER_PRESET_ID = "ff_lakha_sunlit"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari Sunlit",
        category = "One-Tap Looks",
        description = "Exact palette grade: sky cyan #3FB9FE, warm golden tan #D69E7B, jet black #191616, coral rose lips #E55B4B, olive #8B8C69, white #F5F7FA. HSL sky pop, warm skin preserved, light grain + vignette.",
        iconEmoji = "🌾",
        gradientColors = listOf(0xFF00C8FFL, 0xFF00E676L, 0xFF76FF03L, 0xFFFF6D00L),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 1f,
            activeProfileId = ID,
            brightness = 0f,
            saturation = 2.1f,
            vibrance = 0.9f,
            contrast = 1.55f,
            clarity = 1f,
            sharpness = 1f,
            highlights = 0.85f,
            shadows = 0.05f,
            temperature = 5600f,
            tint = 8f,
            exposure = 0.12f,
            gamma = 1f,
            lightness = 0f,
            whites = 0.1f,
            blacks = -0.05f,
            hue = 0f,
            vignette = 0.18f,
            grain = 0.08f,
            denoise = 0f,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    // Allows Customize slider reductions while keeping this look's identity ranges.
    fun isValidConfig(config: GpuFilterConfig): Boolean {
        val finite = listOf(
            config.filterIntensity, config.saturation, config.vibrance, config.contrast,
            config.clarity, config.sharpness, config.highlights, config.shadows,
            config.tint, config.exposure, config.brightness, config.gamma,
            config.lightness, config.whites, config.blacks, config.hue,
            config.vignette, config.grain, config.denoise
        ).all { it.isFinite() }
        if (!finite) return false
        return config.filterPresetId == FILTER_PRESET_ID &&
            config.activeProfileId == ID &&
            config.filterIntensity >= 0f && config.filterIntensity <= 1f &&
            config.saturation >= 0f && config.saturation <= 2.5f &&
            config.contrast >= 0.1f && config.contrast <= 2.5f &&
            config.vibrance >= -1f && config.vibrance <= 1f &&
            config.clarity >= -1f && config.clarity <= 1f &&
            config.sharpness >= 0f && config.sharpness <= 1f &&
            config.highlights >= 0f && config.highlights <= 1f &&
            config.shadows >= 0f && config.shadows <= 1f &&
            config.temperature >= 5000f && config.temperature <= 5800f &&
            config.tint >= 0f && config.tint <= 16f &&
            config.exposure >= 0f && config.exposure <= 0.15f &&
            config.brightness == 0f &&
            config.gamma == 1f &&
            config.lightness == 0f &&
            config.whites in -0.2f..0.3f &&
            config.blacks in -0.2f..0.2f &&
            config.hue == 0f &&
            config.vignette in 0f..0.5f &&
            config.grain in 0f..0.3f &&
            config.denoise == 0f &&
            config.stylisticEffect == StylisticEffectType.NONE
    }
}
