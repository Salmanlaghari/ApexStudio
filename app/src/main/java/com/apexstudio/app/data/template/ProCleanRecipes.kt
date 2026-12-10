package com.apexstudio.app.data.template

import com.apexstudio.app.data.filter.FilterColorMatrix
import com.apexstudio.app.domain.model.GpuFilterConfig

/**
 * "Pro Clean" colour-combo pack (Prince, 10 Dec 2026) — a one-tap
 * pro-editor grade that sits BESIDE Clean HD (#395) and the Mega Pack,
 * built only from existing deterministic engines. Where Clean HD is a
 * single contrast/saturation/brightness matrix, each Pro Clean variant
 * layers two stages a colourist would stack by hand:
 *
 *  1. Colour combo (4x5 matrix, [effects]): white-balance channel
 *     gains + tint, saturation with a red-channel skin-protection
 *     pull-back, contrast around a chosen pivot, then a levels remap
 *     (haze-crushing black point in, near-black out so blacks stay
 *     clean instead of milky, white point held below 255 so highlights
 *     compress instead of clipping hard). The matrix rides
 *     `clip.projectVideoEffectId`, so main clips render it on the
 *     shared preview/export colour path and overlay clips through
 *     OverlayGrade's combined matrix — preview and export cannot
 *     diverge.
 *  2. Detail layer ([ProCleanDetail] -> the clip's [GpuFilterConfig]):
 *     the non-linear moves a matrix cannot express — shadow lift,
 *     highlight pull-down, vibrance (muted colours boosted more than
 *     already-saturated ones), midtone clarity and the real 4-tap
 *     unsharp-mask sharpness of AdjustmentsGlEffect, which preview and
 *     export both run for main-track clips. Overlay clips get stage 1
 *     only (their grade path is matrix-only on BOTH preview and
 *     export); the apply feedback says so plainly.
 *
 * Applying also enables the export sheet's existing "HD Video" option,
 * so an in-envelope main-track source gets the real ESPCN x3 upscale
 * at export; out-of-envelope sources get the grade only and the export
 * already reports which happened.
 *
 * Honest limits: no generative AI, no learned model, no prompt, no
 * recovered detail. The white-point hold is a linear compression, not
 * a filmic roll-off curve; sharpness is a real unsharp mask, labelled
 * as such. Names are original.
 */
data class ProCleanDetail(
    /** Shadow lift, added with a shadow-weighted curve (0..0.2). */
    val shadows: Float,
    /** Highlight pull-down (negative) or lift, highlight-weighted. */
    val highlights: Float,
    /** Smart saturation: muted colours move more than saturated ones. */
    val vibrance: Float,
    /** Midtone-localised contrast (perceived detail, not sharpening). */
    val clarity: Float,
    /** Real 4-tap unsharp-mask amount in AdjustmentsGlEffect. */
    val sharpness: Float,
    /** Levels blacks: positive crushes haze, negative lifts blacks. */
    val blacks: Float,
    /** Levels whites: positive stretches whites, negative holds them. */
    val whites: Float,
    /** Soft 4-tap denoise blend (low-light variant only). */
    val denoise: Float = 0f,
)

data class ProCleanRecipe(
    val id: String,
    val label: String,
    val description: String,
    /** The ProjectVideoEffect id carrying this recipe's colour combo. */
    val effectId: String,
    val detail: ProCleanDetail,
)

object ProCleanRecipes {

    const val NATURAL = "pro-clean-natural"
    const val VIVID = "pro-clean-vivid"
    const val SKIN = "pro-clean-skin"
    const val LOW_LIGHT = "pro-clean-low-light"
    const val SHORTS = "pro-clean-shorts"

    val recipes: List<ProCleanRecipe> = listOf(
        ProCleanRecipe(
            NATURAL, "Pro Clean · Natural",
            "Neutral correction: clean whites, tidy blacks, gentle detail.",
            effectId = NATURAL,
            detail = ProCleanDetail(
                shadows = 0.05f, highlights = -0.05f, vibrance = 0.10f,
                clarity = 0.10f, sharpness = 0.14f, blacks = 0.03f, whites = 0.02f,
            ),
        ),
        ProCleanRecipe(
            VIVID, "Pro Clean · Vivid",
            "Punchy social look: rich colour, deep clean blacks, crisp edges.",
            effectId = VIVID,
            detail = ProCleanDetail(
                shadows = 0.03f, highlights = -0.07f, vibrance = 0.20f,
                clarity = 0.16f, sharpness = 0.18f, blacks = 0.05f, whites = 0.03f,
            ),
        ),
        ProCleanRecipe(
            SKIN, "Pro Clean · Skin / Interview",
            "Talking-head grade: warm skin protected, soft highlights, calm colour.",
            effectId = SKIN,
            detail = ProCleanDetail(
                shadows = 0.08f, highlights = -0.10f, vibrance = 0.04f,
                clarity = 0.05f, sharpness = 0.10f, blacks = 0.01f, whites = -0.02f,
            ),
        ),
        ProCleanRecipe(
            LOW_LIGHT, "Pro Clean · Low-Light",
            "Dark footage: shadows lifted, noise softened, blacks kept clean.",
            effectId = LOW_LIGHT,
            detail = ProCleanDetail(
                shadows = 0.16f, highlights = -0.08f, vibrance = 0.10f,
                clarity = 0.08f, sharpness = 0.12f, blacks = -0.03f, whites = 0.02f,
                denoise = 0.16f,
            ),
        ),
        ProCleanRecipe(
            SHORTS, "Pro Clean · Shorts 9:16",
            "Vertical pop: bold colour and contrast that reads on a phone feed.",
            effectId = SHORTS,
            detail = ProCleanDetail(
                shadows = 0.04f, highlights = -0.05f, vibrance = 0.18f,
                clarity = 0.18f, sharpness = 0.20f, blacks = 0.06f, whites = 0.04f,
            ),
        ),
    )

    fun byId(id: String): ProCleanRecipe? = recipes.firstOrNull { it.id == id }

    fun isProCleanEffect(effectId: String?): Boolean =
        effectId != null && recipes.any { it.effectId == effectId }

    /**
     * Merge [recipe]'s detail layer into [config], preserving the
     * clip's filter preset, beauty and every other field. Only the
     * eight detail fields are overwritten.
     */
    fun applyDetail(config: GpuFilterConfig, recipe: ProCleanRecipe): GpuFilterConfig {
        val d = recipe.detail
        return config.copy(
            shadows = d.shadows,
            // GpuFilterConfig stores highlights around a 1.0 neutral;
            // VideoAdjustments (and the shader) use the signed offset.
            highlights = 1f + d.highlights,
            vibrance = d.vibrance,
            clarity = d.clarity,
            sharpness = d.sharpness,
            blacks = d.blacks,
            whites = d.whites,
            denoise = d.denoise,
        )
    }

    /** Reset exactly the detail fields [applyDetail] writes. */
    fun clearDetail(config: GpuFilterConfig): GpuFilterConfig = config.copy(
        shadows = 0f, highlights = 1f, vibrance = 0f, clarity = 0f,
        sharpness = 0f, blacks = 0f, whites = 0f, denoise = 0f,
    )

    /** True when [config]'s detail fields already match [recipe]. */
    fun detailMatches(config: GpuFilterConfig, recipe: ProCleanRecipe): Boolean =
        applyDetail(config, recipe) == config

    /** The colour-combo matrices, registered in [ProjectVideoPresets.effect]. */
    val effects: List<ProjectVideoEffect> = listOf(
        // Neutral: slight warm WB (phone footage skews cool/green),
        // sat 1.08 with 6% red pull-back, contrast 1.07 about pivot
        // 124 (midtones stay bright, shadows tidy), blacks 8->3, whites ->250.
        combo(NATURAL, "Pro Clean · Natural",
            wbR = 1.015f, wbG = 1.0f, wbB = 0.985f, tint = -1f,
            saturation = 1.08f, skinProtect = 0.06f,
            contrast = 1.07f, pivot = 124f,
            blackIn = 8f, blackOut = 3f, whiteOut = 250f),
        // Vivid: warmer WB, sat 1.22 (skin pull-back 12% stops faces
        // going sunburnt), contrast 1.10, deeper haze crush 10->2,
        // whites held at 248 against the saturation push.
        combo(VIVID, "Pro Clean · Vivid",
            wbR = 1.03f, wbG = 1.0f, wbB = 0.96f, tint = -1f,
            saturation = 1.22f, skinProtect = 0.12f,
            contrast = 1.10f, pivot = 126f,
            blackIn = 10f, blackOut = 2f, whiteOut = 248f),
        // Skin/interview: warmest WB (indoor light), green tint cut,
        // sat only 1.03 with the strongest 14% red pull-back, soft
        // contrast 1.04, whites held at 246 so
        // forehead/cheek highlights roll off instead of blowing out.
        combo(SKIN, "Pro Clean · Skin / Interview",
            wbR = 1.035f, wbG = 0.995f, wbB = 0.95f, tint = -2.5f,
            saturation = 1.03f, skinProtect = 0.14f,
            contrast = 1.04f, pivot = 128f,
            blackIn = 5f, blackOut = 4f, whiteOut = 246f),
        // Low-light: gentle WB, sat 1.10, contrast 1.05 about a low
        // pivot (shadow side expands), minimal black crush so lifted
        // shadows (detail layer) are not re-crushed, out at 6.
        combo(LOW_LIGHT, "Pro Clean · Low-Light",
            wbR = 1.02f, wbG = 1.0f, wbB = 0.97f, tint = -1.5f,
            saturation = 1.10f, skinProtect = 0.06f,
            contrast = 1.05f, pivot = 118f,
            blackIn = 4f, blackOut = 6f, whiteOut = 248f),
        // Shorts: bold sat 1.18 + contrast 1.12, strongest haze crush
        // 12->2 for feed-stopping blacks, whites held at 250.
        combo(SHORTS, "Pro Clean · Shorts 9:16",
            wbR = 1.025f, wbG = 1.0f, wbB = 0.965f, tint = -1f,
            saturation = 1.18f, skinProtect = 0.10f,
            contrast = 1.12f, pivot = 125f,
            blackIn = 12f, blackOut = 2f, whiteOut = 250f),
    )

    /**
     * Compose one variant's colour combo in colourist order:
     * white balance -> saturation + skin protection -> contrast ->
     * levels (black/white point). All values on the 0..255 scale.
     */
    private fun combo(
        id: String,
        label: String,
        wbR: Float, wbG: Float, wbB: Float, tint: Float,
        saturation: Float, skinProtect: Float,
        contrast: Float, pivot: Float,
        blackIn: Float, blackOut: Float, whiteOut: Float,
    ): ProjectVideoEffect {
        // 1. White balance: per-channel gains; tint nudges green
        //    (negative = less green cast, toward magenta).
        val wb = floatArrayOf(
            wbR, 0f, 0f, 0f, 0f,
            0f, wbG, 0f, 0f, tint,
            0f, 0f, wbB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        // 2. Saturation (Android ColorMatrix luma weights), then the
        //    skin-protection pull-back: red is blended toward green by
        //    [skinProtect], desaturating exactly the red/orange band
        //    skin lives in while blues/greens keep the full boost.
        val inv = 1f - saturation
        val wr = 0.213f; val wg = 0.715f; val wbgt = 0.072f
        val sat = floatArrayOf(
            inv * wr + saturation, inv * wg, inv * wbgt, 0f, 0f,
            inv * wr, inv * wg + saturation, inv * wbgt, 0f, 0f,
            inv * wr, inv * wg, inv * wbgt + saturation, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        val skin = floatArrayOf(
            1f - skinProtect, skinProtect, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        // 3. Contrast around [pivot] instead of mid-grey: a pivot
        //    above 128 spends the contrast in the shadows and is
        //    gentler on skin/highlights; below 128 opens shadows.
        val co = pivot * (1f - contrast)
        val con = floatArrayOf(
            contrast, 0f, 0f, 0f, co,
            0f, contrast, 0f, 0f, co,
            0f, 0f, contrast, 0f, co,
            0f, 0f, 0f, 1f, 0f,
        )
        // 4. Levels: input [blackIn..255] -> [blackOut..whiteOut].
        //    Crushing blackIn removes the grey haze phone footage
        //    carries; blackOut stays near 0 so blacks are clean, not
        //    milky; whiteOut < 255 compresses highlights linearly.
        val scale = (whiteOut - blackOut) / (255f - blackIn)
        val offset = blackOut - blackIn * scale
        val levels = floatArrayOf(
            scale, 0f, 0f, 0f, offset,
            0f, scale, 0f, 0f, offset,
            0f, 0f, scale, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )
        val combined = listOf(wb, sat, skin, con, levels)
            .reduce { acc, next -> FilterColorMatrix.compose(acc, next) }
        return ProjectVideoEffect(id = id, label = label, matrixValues = combined.toList())
    }
}
