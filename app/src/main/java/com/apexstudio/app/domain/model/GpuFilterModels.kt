package com.apexstudio.app.domain.model

import androidx.annotation.FloatRange
import kotlinx.serialization.Serializable
import kotlin.math.abs

/** Serializable GPU color/effect configuration shared by domain, preview and export. */
@Serializable
enum class StylisticEffectType(
    val title: String,
    val description: String,
    val category: String,
    val defaultParam: Float = 0.5f,
    val paramName: String = "Intensity"
) {
    NONE("Original", "No stylistic effect applied", "Basic"),
    VIGNETTE("Vignette", "Soft cinema border shading focusing attention to center", "Cinematic", 0.75f, "Border Depth"),
    HALFTONE("Halftone Print", "Classic retro comic & newspaper dot matrix pattern", "Artistic", 0.4f, "Dot Density"),
    TOON("Cel Cartoon", "Stylized animation contours with quantized color bands", "Artistic", 0.5f, "Threshold"),
    SMOOTH_TOON("Smooth Anime", "Smooth cel-shaded anime look with softened edges", "Artistic", 0.5f, "Quantization"),
    SKETCH("Pencil Sketch", "Hand-drawn monochrome pencil illustration lineart", "Artistic", 0.8f, "Line Weight"),
    PIXELATION("8-Bit Pixel", "Retro arcade game pixel grid aesthetic", "Retro", 0.35f, "Pixel Size"),
    EMBOSS("Metallic Emboss", "Tactile 3D metallic stamped surface relief", "Stylistic"),
    SWIRL("Vortex Swirl", "Gravitational optical vortex spiral distortion", "Distortion"),
    BULGE("Fish-Eye Bulge", "Wide-angle curved glass lens perspective", "Distortion", 0.6f, "Curvature"),
    GLASS_SPHERE("Crystal Ball", "Optical refractive crystal sphere inversion", "Distortion"),
    KUWAHARA("Oil Painting", "Impressionistic painterly brush stroke smoothing", "Artistic"),
    POSTERIZE("Pop Art Poster", "Bold Pop-art color separation and tonal reduction", "Artistic", 0.4f, "Color Bands"),
    CROSSHATCH("Crosshatch", "Finely etched pen-and-ink crosshatched shading", "Artistic", 0.4f, "Hatch Spacing"),
    SOLARIZE("Solarize", "Experimental Sabattier photographic tone reversal", "Stylistic"),
    GAUSSIAN_BLUR("Dreamy Blur", "Soft atmospheric bloom and ethereal glow", "Cinematic"),
    SHARPEN("Crisp Clarity", "Ultra-high definition edge clarity and texture", "Cinematic", 0.6f, "Sharpness"),
    SEPIA("Antique Sepia", "Warm golden 19th-century vintage photograph", "Retro", 0.8f, "Warmth"),
    INVERT("Color Negative", "Striking reversed chromatic optical negative", "Stylistic", 1.0f, "Inversion")
}

/**
 * Per-clip beauty filter settings (Wave 2 Beauty Panel).
 *
 * Filter-chain only: masked skin smoothing, whitening and eye sharpening,
 * rendered by `BeautyGlEffect`. No reshaping/warping and no generative AI.
 * All-zero is the default, so legacy project JSON without a `beauty` key
 * deserializes to a no-op configuration.
 */
@Serializable
data class BeautySettings(
    val skinSmooth: Float = 0f,
    val whiten: Float = 0f,
    val eyeSharpen: Float = 0f,
    // Beauty Glow (Prince 13 Dec): dewy glow, soft rose lips, subtle
    // teeth whitening, warm tone. Zero face/eye shape change.
    val glow: Float = 0f,
    val lips: Float = 0f,
    val teeth: Float = 0f,
    val warmth: Float = 0f,
    // Prince Portrait (17 Dec 2026): portrait background bokeh blur.
    // 0 = off (legacy projects), 1 = strongest. Rendered inside
    // BeautyGlEffect from the face ellipse, so preview == export.
    val portraitBlur: Float = 0f
) {
    // Epsilon comparison (unlike the exact comparisons used by the rest of
    // GpuFilterConfig): beauty values pass through slider/coercion math, and
    // a residual ~1e-7 must still count as "no beauty" so the effect node
    // is skipped entirely.
    val isDefault: Boolean
        get() = abs(skinSmooth) < BEAUTY_EPSILON &&
            abs(whiten) < BEAUTY_EPSILON &&
            abs(eyeSharpen) < BEAUTY_EPSILON &&
            abs(glow) < BEAUTY_EPSILON && abs(lips) < BEAUTY_EPSILON &&
            abs(teeth) < BEAUTY_EPSILON && abs(warmth) < BEAUTY_EPSILON &&
            abs(portraitBlur) < BEAUTY_EPSILON
}

private const val BEAUTY_EPSILON = 1e-6f

/** Halka natural default (Prince, 14 Dec 2026): har filter 50% par lage, user slider se badhaye. */
const val DEFAULT_FILTER_STRENGTH = 0.5f

@Serializable
data class GpuFilterConfig(
    val filterPresetId: String? = null,
    val filterIntensity: Float = 1.0f,
    val stylisticEffect: StylisticEffectType = StylisticEffectType.NONE,
    val stylisticIntensity: Float = 1.0f,
    val effectParam: Float = 0.5f,
    val brightness: Float = 0f,
    val contrast: Float = 1.0f,
    val saturation: Float = 1.0f,
    val temperature: Float = 5000f,
    val tint: Float = 0f,
    val exposure: Float = 0f,
    val gamma: Float = 1.0f,
    val highlights: Float = 1.0f,
    val shadows: Float = 0f,
    val vibrance: Float = 0f,
    val lightness: Float = 0f,
    val whites: Float = 0f,
    val blacks: Float = 0f,
    val hue: Float = 0f,
    val vignette: Float = 0f,
    val grain: Float = 0f,
    val clarity: Float = 0f,
    val denoise: Float = 0f,
    val sharpness: Float = 0f,
    // Quality-panel additions (Koloro/Wink style): structure / curve /
    // glow / border sliders. Mirrored in VideoAdjustments so preview and
    // export share identical params.
    @FloatRange(from = 0.0, to = 1.0)
    val structure: Float = 0f,
    @FloatRange(from = -1.0, to = 1.0)
    val curve: Float = 0f,
    @FloatRange(from = 0.0, to = 1.0)
    val glow: Float = 0f,
    @FloatRange(from = 0.0, to = 1.0)
    val border: Float = 0f,
    val activeProfileId: String? = null,
    val profileIntensity: Float = 1.0f,
    val beauty: BeautySettings = BeautySettings(),
    /** Per-clip Colour Match look, saved with the project (non-destructive). */
    val colorMatch: ColorMatchProfile? = null,
    val colorMatchIntensity: Float = 1.0f
) {
    val isDefault: Boolean
        get() = activeProfileId == null && filterPresetId == null && stylisticEffect == StylisticEffectType.NONE &&
            brightness == 0f && contrast == 1f && saturation == 1f && temperature == 5000f && tint == 0f &&
            exposure == 0f && gamma == 1f && highlights == 1f && shadows == 0f && vibrance == 0f &&
            lightness == 0f && whites == 0f && blacks == 0f && hue == 0f && vignette == 0f && grain == 0f &&
            clarity == 0f && denoise == 0f && sharpness == 0f && structure == 0f &&
            curve == 0f && glow == 0f && border == 0f && beauty.isDefault &&
            colorMatch == null
}

/** Maps the persisted GPU profile config onto the shared Media3 adjustment model. */
fun GpuFilterConfig.toVideoAdjustments(): VideoAdjustments = VideoAdjustments(
    brightness = brightness,
    contrast = contrast,
    saturation = when (stylisticEffect) {
        StylisticEffectType.SEPIA -> saturation * (1f - 0.35f * stylisticIntensity.coerceIn(0f, 1f))
        else -> saturation
    },
    exposure = exposure,
    temperature = (((temperature - 5000f) / 3000f) +
        if (stylisticEffect == StylisticEffectType.SEPIA) 0.35f * stylisticIntensity.coerceIn(0f, 1f) else 0f)
        .coerceIn(-1f, 1f),
    tint = ((tint / 100f) +
        if (stylisticEffect == StylisticEffectType.SEPIA) 0.12f * stylisticIntensity.coerceIn(0f, 1f) else 0f)
        .coerceIn(-1f, 1f),
    highlights = highlights - 1f,
    shadows = shadows,
    sharpness = (sharpness +
        if (stylisticEffect == StylisticEffectType.SHARPEN) stylisticIntensity else 0f).coerceIn(0f, 1f),
    vignette = (vignette +
        if (stylisticEffect == StylisticEffectType.VIGNETTE) stylisticIntensity else 0f).coerceIn(0f, 1f),
    grain = grain,
    lightness = lightness,
    whites = whites,
    blacks = blacks,
    hue = hue,
    clarity = clarity,
    denoise = denoise,
    vibrance = vibrance,
    structure = structure,
    curve = curve,
    glow = glow,
    border = border,
    colorMatch = colorMatch?.sanitized(),
    colorMatchIntensity = colorMatchIntensity.coerceIn(0f, 1f)
)

/**
 * Merges editable [VideoAdjustments] back into this [GpuFilterConfig],
 * preserving non-adjustment fields (filter preset, stylistic effect, beauty,
 * profile, gamma, colour match) and subtracting any active stylistic-effect
 * contribution baked into [toVideoAdjustments] so repeated round-trips never
 * double-apply SEPIA / SHARPEN / VIGNETTE.
 *
 * Note: [VideoAdjustments.hslArea] and [VideoAdjustments.selectiveHsl] have no
 * carrier on [GpuFilterConfig] yet and are edited on the project/adjustment-layer
 * grade path.
 */
fun GpuFilterConfig.mergeVideoAdjustments(updated: VideoAdjustments): GpuFilterConfig {
    val styleAmount = stylisticIntensity.coerceIn(0f, 1f)
    val baseSaturation = if (stylisticEffect == StylisticEffectType.SEPIA) {
        val factor = (1f - 0.35f * styleAmount).coerceAtLeast(0.05f)
        updated.saturation / factor
    } else updated.saturation
    val baseTemperatureNorm = if (stylisticEffect == StylisticEffectType.SEPIA) {
        (updated.temperature - 0.35f * styleAmount).coerceIn(-1f, 1f)
    } else updated.temperature
    val baseTintNorm = if (stylisticEffect == StylisticEffectType.SEPIA) {
        (updated.tint - 0.12f * styleAmount).coerceIn(-1f, 1f)
    } else updated.tint
    val baseSharpness = if (stylisticEffect == StylisticEffectType.SHARPEN) {
        (updated.sharpness - styleAmount).coerceIn(0f, 1f)
    } else updated.sharpness
    val baseVignette = if (stylisticEffect == StylisticEffectType.VIGNETTE) {
        (updated.vignette - styleAmount).coerceIn(0f, 1f)
    } else updated.vignette
    return copy(
        brightness = updated.brightness,
        contrast = updated.contrast,
        saturation = baseSaturation,
        exposure = updated.exposure,
        temperature = (5000f + baseTemperatureNorm * 3000f).coerceIn(2000f, 8000f),
        tint = (baseTintNorm * 100f).coerceIn(-100f, 100f),
        highlights = updated.highlights + 1f,
        shadows = updated.shadows,
        vibrance = updated.vibrance,
        lightness = updated.lightness,
        whites = updated.whites,
        blacks = updated.blacks,
        hue = updated.hue,
        clarity = updated.clarity,
        denoise = updated.denoise,
        sharpness = baseSharpness,
        structure = updated.structure,
        curve = updated.curve,
        glow = updated.glow,
        border = updated.border,
        vignette = baseVignette,
        grain = updated.grain
    )
}
