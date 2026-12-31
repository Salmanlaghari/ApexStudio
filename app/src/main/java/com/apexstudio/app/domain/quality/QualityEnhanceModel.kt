package com.apexstudio.app.domain.quality

import com.apexstudio.app.data.filter.FilterPreset
import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.VideoAdjustments
import kotlin.math.abs
import kotlin.math.roundToInt

/** Top-level tabs inside the Koloro + Wink Quality Enhance bottom sheet. */
enum class QualityEnhanceTab(val label: String) {
    FILTERS("Filters"),
    EFFECTS("Effects"),
    ADJUST("Adjust"),
    ENHANCE("Enhance")
}

/** Koloro-style filter categories mapped from real installed LUT presets. */
enum class QualityFilterCategory(val label: String) {
    CUSTOM("Custom"),
    FEATURED("Featured"),
    MORANDI("Morandi"),
    CINEMATIC("Cinematic")
}

/**
 * Classifies a real [FilterPreset] into one of the four Quality Enhance filter
 * categories without inventing missing filter names or placeholder entries.
 */
fun resolveQualityFilterCategory(
    preset: FilterPreset,
    customIds: Set<String>
): QualityFilterCategory {
    if (preset.id in customIds) return QualityFilterCategory.CUSTOM
    val cat = preset.category.lowercase()
    val id = preset.id.lowercase()
    return when {
        "cinematic" in cat || "film" in cat || "vintage" in cat ||
            "black & white" in cat || "noir" in id || "cinema" in id ->
            QualityFilterCategory.CINEMATIC
        "cool" in cat || "warm" in cat || "morandi" in id ||
            "soft" in id || "pastel" in id || "muted" in id ||
            "matte" in id || "cream" in id || "sage" in id ||
            "mist" in id || "fade" in id || "dust" in id ->
            QualityFilterCategory.MORANDI
        else -> QualityFilterCategory.FEATURED
    }
}

/** Sub-tabs inside the Wink-style Enhance tab. */
enum class QualityEnhanceSubTab(val label: String) {
    QUALITY_ENHANCER("Quality Enhancer"),
    SMART_ENHANCE("Smart Enhance")
}

/** Cards inside Quality Enhancer — every card drives a real preview + export pipeline. */
enum class QualityEnhanceMode(val label: String) {
    ORIGINAL("Original"),
    HD("HD"),
    ULTRA_HD("Ultra HD"),
    PORTRAIT("Portrait")
}

/** Adjust tab tool groups matching the Koloro layout. */
enum class QualityAdjustGroup(val label: String) {
    DETAIL("Detail"),
    COLOUR("Colour"),
    LIGHT("Light"),
    EXTRA("Extra")
}

/**
 * Real GL-shader-backed adjustment sliders. Every entry maps 1:1 to a field on
 * [VideoAdjustments] rendered identically in live preview and Media3 export via
 * `AdjustmentsGlEffect`.
 */
enum class QualityAdjustField(
    val label: String,
    val group: QualityAdjustGroup,
    val displayMin: Int,
    val displayMax: Int,
    val defaultDisplay: Int
) {
    // Detail group
    SHARPEN("Sharpen", QualityAdjustGroup.DETAIL, 0, 100, 0),
    STRUCTURE("Structure", QualityAdjustGroup.DETAIL, -100, 100, 0),
    CLARITY("Clarity", QualityAdjustGroup.DETAIL, -100, 100, 0),

    // Colour group (Color/HSL is wired directly to SelectiveHslControls)
    SATURATION("Saturation", QualityAdjustGroup.COLOUR, -100, 100, 0),
    VIBRANCE("Vibrance", QualityAdjustGroup.COLOUR, -100, 100, 0),

    // Light group (Exposure -14 -> -0.14f)
    EXPOSURE("Exposure", QualityAdjustGroup.LIGHT, -100, 100, 0),
    CONTRAST("Contrast", QualityAdjustGroup.LIGHT, -80, 100, 0),
    HIGHLIGHTS("Highlights", QualityAdjustGroup.LIGHT, -100, 100, 0),

    // Extra group (Crop launches the real crop tool; Curve edits Shadows/Whites/Blacks)
    TINT("Tint", QualityAdjustGroup.EXTRA, -100, 100, 0),
    VIGNETTE("Vignette", QualityAdjustGroup.EXTRA, 0, 100, 0),
    GLOW("Glow", QualityAdjustGroup.EXTRA, 0, 100, 0),
    SHADOWS("Shadows", QualityAdjustGroup.EXTRA, -100, 100, 0),
    WHITES("Whites", QualityAdjustGroup.EXTRA, -100, 100, 0),
    BLACKS("Blacks", QualityAdjustGroup.EXTRA, -100, 100, 0),
    FADE("Fade", QualityAdjustGroup.EXTRA, 0, 100, 0);

    fun rawValue(adjustments: VideoAdjustments): Float = when (this) {
        SHARPEN -> adjustments.sharpness
        STRUCTURE -> adjustments.clarity
        CLARITY -> adjustments.brilliance
        SATURATION -> adjustments.saturation
        VIBRANCE -> adjustments.vibrance
        EXPOSURE -> adjustments.exposure
        CONTRAST -> adjustments.contrast
        HIGHLIGHTS -> adjustments.highlights
        TINT -> adjustments.tint
        VIGNETTE -> adjustments.vignette
        GLOW -> adjustments.hdr
        SHADOWS -> adjustments.shadows
        WHITES -> adjustments.whites
        BLACKS -> adjustments.blacks
        FADE -> adjustments.fade
    }

    fun displayValue(adjustments: VideoAdjustments): Int {
        val raw = rawValue(adjustments)
        val scaled = when (this) {
            SATURATION, CONTRAST -> (raw - 1f) * 100f
            else -> raw * 100f
        }
        return scaled.roundToInt().coerceIn(displayMin, displayMax)
    }

    fun applyDisplayValue(adjustments: VideoAdjustments, displayInt: Int): VideoAdjustments {
        val clamped = displayInt.coerceIn(displayMin, displayMax)
        val unit = clamped / 100f
        return when (this) {
            SHARPEN -> adjustments.copy(sharpness = unit.coerceIn(0f, 1f))
            STRUCTURE -> adjustments.copy(clarity = unit.coerceIn(-1f, 1f))
            CLARITY -> adjustments.copy(brilliance = unit.coerceIn(-1f, 1f))
            SATURATION -> adjustments.copy(saturation = (1f + unit).coerceIn(0f, 2f))
            VIBRANCE -> adjustments.copy(vibrance = unit.coerceIn(-1f, 1f))
            EXPOSURE -> adjustments.copy(exposure = unit.coerceIn(-1f, 1f))
            CONTRAST -> adjustments.copy(contrast = (1f + unit).coerceIn(0.2f, 2f))
            HIGHLIGHTS -> adjustments.copy(highlights = unit.coerceIn(-1f, 1f))
            TINT -> adjustments.copy(tint = unit.coerceIn(-1f, 1f))
            VIGNETTE -> adjustments.copy(vignette = unit.coerceIn(0f, 1f))
            GLOW -> adjustments.copy(hdr = unit.coerceIn(0f, 1f))
            SHADOWS -> adjustments.copy(shadows = unit.coerceIn(-1f, 1f))
            WHITES -> adjustments.copy(whites = unit.coerceIn(-1f, 1f))
            BLACKS -> adjustments.copy(blacks = unit.coerceIn(-1f, 1f))
            FADE -> adjustments.copy(fade = unit.coerceIn(0f, 1f))
        }
    }

    fun resetField(adjustments: VideoAdjustments): VideoAdjustments =
        applyDisplayValue(adjustments, defaultDisplay)

    fun isEdited(adjustments: VideoAdjustments): Boolean =
        abs(displayValue(adjustments) - defaultDisplay) > 0
}

/** Manual export choices inside Quality Enhance — never forced by default. */
data class QualityExportSelection(
    val resolution: String? = null,
    val fps: Int? = null
) {
    val isValid: Boolean
        get() = (resolution == null || resolution in SUPPORTED_RESOLUTIONS) &&
            (fps == null || fps in SUPPORTED_FPS)

    companion object {
        val SUPPORTED_RESOLUTIONS = listOf("720P", "1080P", "4K")
        val SUPPORTED_FPS = listOf(30, 60)
    }
}

/** Existing Magic Studio preset ID backing the Wink-style HD enhance card. */
const val QUALITY_HD_MAGIC_PRESET_ID = "crystal_clean_4k"

/** Natural portrait beauty recipe rendered through the real BeautyGlEffect pipeline. */
fun qualityPortraitBeautySettings(): BeautySettings = BeautySettings(
    skinSmooth = 0.45f,
    whiten = 0.15f,
    eyeSharpen = 0.40f,
    glow = 0.20f,
    lips = 0.12f,
    teeth = 0.15f,
    warmth = 0.12f,
    portraitBlur = 0.20f
)
