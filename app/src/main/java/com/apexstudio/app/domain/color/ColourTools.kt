package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.VideoAdjustments

/**
 * The colour panel's tool catalog (round-2, 10 Dec 2026): every
 * circular icon in Adjust/Customize and Video quality maps to exactly
 * one real [VideoAdjustments] parameter (or, for HSL, the selective-HSL
 * block). Kept as pure data so unit tests can prove no icon is a dead
 * toggle: each tool reads and writes a distinct field, resets to its
 * neutral value, and stays inside its declared range.
 */
data class ColourTool(
    val id: String,
    val label: String,
    val range: ClosedFloatingPointRange<Float>,
    val neutral: Float,
    val step: Float,
    /**
     * False when the overlay grade path cannot render it today:
     * overlays composite through a 4x5 colour matrix (OverlayGrade)
     * in both preview and export, so spatial/nonlinear tools
     * (denoise, sharpness, clarity, vignette, grain, HSL, …) are
     * main-track/adjustment-layer only until the overlay preview
     * gains a GL grade stage. The panel disables them honestly
     * instead of writing values nothing renders.
     */
    val overlaySupported: Boolean = true,
    val get: (VideoAdjustments) -> Float,
    val set: (VideoAdjustments, Float) -> VideoAdjustments
) {
    fun isModified(adjustments: VideoAdjustments): Boolean =
        get(adjustments) != neutral

    fun reset(adjustments: VideoAdjustments): VideoAdjustments =
        set(adjustments, neutral)
}

object ColourTools {

    private fun tool(
        id: String,
        label: String,
        range: ClosedFloatingPointRange<Float>,
        neutral: Float = 0f,
        step: Float = 0.05f,
        overlaySupported: Boolean = true,
        get: (VideoAdjustments) -> Float,
        set: (VideoAdjustments, Float) -> VideoAdjustments
    ) = ColourTool(id, label, range, neutral, step, overlaySupported, get) { a, v ->
        set(a, v.coerceIn(range))
    }

    /** Customize row, in display order. Brightness first (panel default). */
    val customizeTools: List<ColourTool> = listOf(
        tool("brightness", "Brightness", -1f..1f, get = { it.brightness }) { a, v -> a.copy(brightness = v) },
        tool("contrast", "Contrast", 0f..2f, neutral = 1f, get = { it.contrast }) { a, v -> a.copy(contrast = v) },
        tool("saturation", "Saturation", 0f..2f, neutral = 1f, get = { it.saturation }) { a, v -> a.copy(saturation = v) },
        tool("exposure", "Exposure", -1f..1f, get = { it.exposure }) { a, v -> a.copy(exposure = v) },
        tool("temperature", "Temperature", -1f..1f, get = { it.temperature }) { a, v -> a.copy(temperature = v) },
        tool("tint", "Tint", -1f..1f, get = { it.tint }) { a, v -> a.copy(tint = v) },
        tool("vibrance", "Vibrance", -1f..1f, overlaySupported = false, get = { it.vibrance }) { a, v -> a.copy(vibrance = v) },
        tool("hue", "Hue", -180f..180f, step = 1f, overlaySupported = false, get = { it.hue }) { a, v -> a.copy(hue = v) },
        tool("highlights", "Highlights", -1f..1f, overlaySupported = false, get = { it.highlights }) { a, v -> a.copy(highlights = v) },
        tool("shadows", "Shadows", -1f..1f, overlaySupported = false, get = { it.shadows }) { a, v -> a.copy(shadows = v) },
        tool("whites", "Whites", -1f..1f, overlaySupported = false, get = { it.whites }) { a, v -> a.copy(whites = v) },
        tool("blacks", "Blacks", -1f..1f, overlaySupported = false, get = { it.blacks }) { a, v -> a.copy(blacks = v) },
        tool("lightness", "Lightness", -1f..1f, overlaySupported = false, get = { it.lightness }) { a, v -> a.copy(lightness = v) },
        tool("brilliance", "Brilliance", -1f..1f, overlaySupported = false, get = { it.brilliance }) { a, v -> a.copy(brilliance = v) },
        tool("hdr", "SDR Tone Map", 0f..1f, overlaySupported = false, get = { it.hdr }) { a, v -> a.copy(hdr = v) },
        tool("sharpness", "Sharpness", 0f..1f, overlaySupported = false, get = { it.sharpness }) { a, v -> a.copy(sharpness = v) },
        tool("structure", "Structure", 0f..1f, overlaySupported = false, get = { it.structure }) { a, v -> a.copy(structure = v) },
        tool("clarity", "Clarity", -1f..1f, overlaySupported = false, get = { it.clarity }) { a, v -> a.copy(clarity = v) },
        tool("curve", "Curve", -1f..1f, overlaySupported = false, get = { it.curve }) { a, v -> a.copy(curve = v) },
        tool("denoise", "Reduce Noise", 0f..1f, overlaySupported = false, get = { it.denoise }) { a, v -> a.copy(denoise = v) },
        tool("glow", "Glow", 0f..1f, overlaySupported = false, get = { it.glow }) { a, v -> a.copy(glow = v) },
        tool("vignette", "Vignette", 0f..1f, overlaySupported = false, get = { it.vignette }) { a, v -> a.copy(vignette = v) },
        tool("border", "Border", 0f..1f, overlaySupported = false, get = { it.border }) { a, v -> a.copy(border = v) },
        tool("grain", "Film Grain", 0f..1f, overlaySupported = false, get = { it.grain }) { a, v -> a.copy(grain = v) },
        tool("fade", "Fade", 0f..1f, overlaySupported = false, get = { it.fade }) { a, v -> a.copy(fade = v) }
    )

    fun byId(id: String): ColourTool? = customizeTools.firstOrNull { it.id == id }

    /** Video-quality tab tools, in display order. All free/unlocked. */
    val videoQualityToolIds: List<String> = listOf(
        "auto_enhance", "enhance_quality", "reduce_noise", "auto_adjust"
    )

    /** Adjust/Smart one-tap tools, in display order. */
    val smartToolIds: List<String> = listOf(
        "auto_adjust", "colour_match", "colour_correction"
    )

    /** Colour panel tabs, in display order. */
    val tabIds: List<String> = listOf("presets", "filters", "adjust", "video_quality")
}
