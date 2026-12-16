package com.apexstudio.app.data.filter

// Laghari Creamy HD (Laghari Pack): "This is my device" daylight selfie look —
// creamy bright warm skin, coral-rose lips, jet-black curls, cyan sky and
// lush green kept intact. Works on top of ff_lakha_creamy_hd.cube
// (assets/luts/, auto-scanned by FilterManifest).
//
// INSTALL
// 1. Copy luts/ff_lakha_creamy_hd.cube -> app/src/main/assets/luts/
// 2. Copy this file -> app/src/main/java/com/apexstudio/app/data/filter/
// 3. Patch GpuColorProfile.kt (see README_install.md step 3)
// 4. For the creamy glow, keep Beauty (skin smoothing + whitening + glow)
//    ON, around 40-60%, while this look is selected.
object LakhaCreamyHd {
    const val ID = "lakha_creamy_hd"
    const val FILTER_PRESET_ID = "ff_lakha_creamy_hd"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Laghari Creamy HD",
        category = "One-Tap Looks",
        description = "Creamy HD selfie glow: bright smooth warm skin, coral lips, jet-black hair, cyan sky and vivid green — close to Laghari device look. Beauty ON ~50% recommended.",
        iconEmoji = "📱",
        gradientColors = listOf(0xFF3FB9FEL, 0xFF4CAF50L, 0xFFD69E7BL, 0xFFE55B4BL),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 1f,
            activeProfileId = ID,
            brightness = 0f,
            saturation = 1.85f,
            vibrance = 0.75f,
            contrast = 1.35f,
            clarity = 0.7f,
            sharpness = 0.75f,
            highlights = 0.8f,
            shadows = 0.12f,
            temperature = 5400f,
            tint = 8f,
            exposure = 0.08f,
            gamma = 1f,
            whites = 0.08f,
            blacks = -0.04f,
            hue = 0f,
            vignette = 0f,
            grain = 0f,
            denoise = 0.1f,
            stylisticEffect = StylisticEffectType.NONE
        )
    )

    // Lets the Customize sliders come down while keeping this look's identity.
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
            config.filterIntensity in 0f..1f &&
            config.saturation in 1.0f..2.5f &&
            config.contrast in 1.0f..2.5f &&
            config.vibrance in -1f..1f &&
            config.clarity in -1f..1f &&
            config.sharpness in 0f..1f &&
            config.highlights in 0.5f..1f &&
            config.shadows in 0f..0.4f &&
            config.temperature in 5000f..5700f &&
            config.tint in 0f..16f &&
            config.exposure in 0f..0.15f &&
            config.brightness == 0f &&
            config.gamma == 1f &&
            config.lightness == 0f &&
            config.whites in -0.2f..0.3f &&
            config.blacks in -0.2f..0.2f &&
            config.hue == 0f &&
            config.vignette in 0f..0.5f &&
            config.grain in 0f..0.3f &&
            config.denoise in 0f..0.4f &&
            config.stylisticEffect == StylisticEffectType.NONE
    }
}
