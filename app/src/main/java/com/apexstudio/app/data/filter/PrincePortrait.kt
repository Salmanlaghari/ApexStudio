package com.apexstudio.app.data.filter

import com.apexstudio.app.domain.model.BeautySettings

/**
 * Prince Portrait (Prince reference photo, 17 Dec 2026): bright daylight
 * portrait with a strongly blurred green bokeh background, warm natural
 * skin, clean/smooth skin finish and vivid shirt/sky colour.
 *
 * How it renders (preview == export by construction):
 * - Grade: this profile's [GpuFilterConfig] + the ff_prince_portrait LUT,
 *   through the same One-Tap path as Laghari/Soft Gel looks.
 * - Clean skin + background bokeh: [BeautySettings] carried on the config
 *   and rendered by BeautyGlEffect, which preview and both export paths
 *   share via BeautyGlEffectFactory. The background blur is a
 *   face-ellipse portrait blur (expanded subject ellipse stays sharp),
 *   NOT person segmentation — see BeautyGlEffect for the honest limit.
 * - Manual strength: applyWithIntensity scales grade AND beauty
 *   (including portraitBlur); the editor applies it at 50% by default
 *   (DEFAULT_FILTER_STRENGTH) and the Customize/Preset Strength slider
 *   moves it 0..100%.
 *
 * Added beside the existing looks; nothing existing is overwritten.
 */
object PrincePortrait {
    const val ID = "prince_portrait"
    const val FILTER_PRESET_ID = "ff_prince_portrait"

    val PROFILE = GpuColorProfile(
        id = ID,
        name = "Prince Portrait",
        category = "Face & Fun",
        description = "Portrait background bokeh blur, warm natural daylight, clean smooth skin, bright vivid colour. Strength slider se halka/full karo.",
        iconEmoji = "📷",
        gradientColors = listOf(
            0xFF7ED957L,
            0xFFFFD166L,
            0xFF38BDF8L
        ),
        config = GpuFilterConfig(
            filterPresetId = FILTER_PRESET_ID,
            filterIntensity = 0.9f,
            // Bright daylight, warm natural colour (reference: vivid
            // green background, saturated blue shirt, warm skin).
            saturation = 1.32f,
            vibrance = 0.42f,
            contrast = 1.14f,
            clarity = 0.42f,
            sharpness = 0.5f,
            highlights = 0.88f,
            shadows = 0.16f,
            temperature = 5350f,
            tint = 4f,
            exposure = 0.05f,
            brightness = 0.03f,
            vignette = 0.08f,
            denoise = 0.14f,
            activeProfileId = ID,
            profileIntensity = 1f,
            stylisticEffect = StylisticEffectType.NONE,
            beauty = BeautySettings(
                skinSmooth = 0.55f,
                whiten = 0.18f,
                eyeSharpen = 0.45f,
                glow = 0.35f,
                lips = 0.15f,
                teeth = 0.2f,
                warmth = 0.45f,
                portraitBlur = 0.9f
            )
        )
    )

    /**
     * Accepts the profile config at ANY manual strength 0..1 (values are
     * scaled toward neutral by applyWithIntensity), rejects foreign or
     * non-finite configs. Ranges span neutral..full for every field.
     */
    fun isValidConfig(config: GpuFilterConfig): Boolean {
        if (config.filterPresetId != FILTER_PRESET_ID) return false
        if (config.activeProfileId != ID) return false
        if (config.stylisticEffect != StylisticEffectType.NONE) return false
        val finite = listOf(
            config.filterIntensity, config.saturation, config.vibrance,
            config.contrast, config.clarity, config.sharpness,
            config.highlights, config.shadows, config.temperature,
            config.tint, config.exposure, config.brightness,
            config.vignette, config.denoise, config.profileIntensity,
            config.gamma, config.lightness, config.whites, config.blacks,
            config.hue, config.grain,
            config.beauty.skinSmooth, config.beauty.whiten,
            config.beauty.eyeSharpen, config.beauty.glow,
            config.beauty.lips, config.beauty.teeth,
            config.beauty.warmth, config.beauty.portraitBlur
        )
        if (!finite.all { it.isFinite() }) return false
        if (config.filterIntensity !in 0f..0.9f) return false
        if (config.profileIntensity !in 0f..1f) return false
        if (config.saturation !in 1f..1.32f) return false
        if (config.vibrance !in 0f..0.42f) return false
        if (config.contrast !in 1f..1.14f) return false
        if (config.clarity !in 0f..0.42f) return false
        if (config.sharpness !in 0f..0.5f) return false
        if (config.highlights !in 0.88f..1f) return false
        if (config.shadows !in 0f..0.16f) return false
        if (config.temperature !in 5000f..5350f) return false
        if (config.tint !in 0f..4f) return false
        if (config.exposure !in 0f..0.05f) return false
        if (config.brightness !in 0f..0.03f) return false
        if (config.vignette !in 0f..0.08f) return false
        if (config.denoise !in 0f..0.14f) return false
        if (config.gamma != 1f || config.lightness != 0f ||
            config.whites != 0f || config.blacks != 0f ||
            config.hue != 0f || config.grain != 0f
        ) return false
        val b = config.beauty
        if (b.skinSmooth !in 0f..0.55f) return false
        if (b.whiten !in 0f..0.18f) return false
        if (b.eyeSharpen !in 0f..0.45f) return false
        if (b.glow !in 0f..0.35f) return false
        if (b.lips !in 0f..0.15f) return false
        if (b.teeth !in 0f..0.2f) return false
        if (b.warmth !in 0f..0.45f) return false
        if (b.portraitBlur !in 0f..0.9f) return false
        return true
    }
}
