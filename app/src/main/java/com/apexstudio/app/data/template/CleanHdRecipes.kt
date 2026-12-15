package com.apexstudio.app.data.template

import com.apexstudio.app.data.filter.FilterColorMatrix

/**
 * "Clean HD" one-tap looks (Prince, 10 Dec 2026) — ApexStudio's answer
 * to Nova-style one-tap enhances, built ONLY from existing
 * deterministic engines:
 *
 *  - the look itself is a fixed 4x5 colour matrix registered as a
 *    [ProjectVideoEffect], so it flows through `clip.projectVideoEffectId`
 *    on the shared preview/export colour path (main clips) and through
 *    OverlayGrade's combined matrix (overlay clips);
 *  - applying a recipe also enables the export sheet's existing
 *    "HD Video" option, so an in-envelope source gets the real ESPCN
 *    x3 upscale at export (out-of-envelope sources get the colour
 *    lift only — the export already reports which happened).
 *
 * No generative AI, no learned model, no prompt: the matrices below
 * are fixed arithmetic (contrast / saturation / brightness / warmth),
 * composed with FilterColorMatrix.compose. Names are original.
 * "Crisp" is a contrast recipe — a colour matrix cannot sharpen, and
 * the label does not claim otherwise.
 */
data class CleanHdRecipe(
    val id: String,
    val label: String,
    val description: String,
    /** The ProjectVideoEffect id carrying this recipe's matrix. */
    val effectId: String,
    /** Also enable the export "HD Video" (ESPCN) option on apply. */
    val hdUpscale: Boolean = true,
)

object CleanHdRecipes {

    const val NATURAL = "clean-hd-natural"
    const val CRISP = "clean-hd-crisp"
    const val SOFT = "clean-hd-soft"
    const val SHORTS = "clean-hd-shorts"
    const val CLEAN_SHADOWS = "clean-hd-clean-shadows"
    const val FOUR_K_COLOURS = "clean-hd-4k-colours"
    const val VIVID_COLOURS = "clean-hd-vivid-colours"

    val recipes: List<CleanHdRecipe> = listOf(
        CleanHdRecipe(
            NATURAL, "Clean HD · Natural",
            "Balanced clean look: gentle contrast and colour, true whites.",
            effectId = NATURAL
        ),
        CleanHdRecipe(
            CRISP, "Clean HD · Crisp",
            "Punchier contrast for dull phone footage and interviews.",
            effectId = CRISP
        ),
        CleanHdRecipe(
            SOFT, "Clean HD · Soft Glow",
            "Lower contrast, warm lift — kind to skin tones.",
            effectId = SOFT
        ),
        CleanHdRecipe(
            SHORTS, "Clean HD · Shorts 9:16",
            "Extra colour and contrast tuned for vertical social video.",
            effectId = SHORTS
        ),
        CleanHdRecipe(
            CLEAN_SHADOWS, "Clean HD · Clean Shadows",
            "Saaf shadows: halki lift, saaf blacks, rang saaf.",
            effectId = CLEAN_SHADOWS
        ),
        CleanHdRecipe(
            FOUR_K_COLOURS, "Clean HD · 4K Colours",
            "4K export ke liye tez saaf rang aur crisp contrast.",
            effectId = FOUR_K_COLOURS
        ),
        CleanHdRecipe(
            VIVID_COLOURS, "Clean HD · Vivid Colours",
            "Bharpoor rang — sky, kapre aur skin pop karein.",
            effectId = VIVID_COLOURS
        ),
    )

    fun byId(id: String): CleanHdRecipe? = recipes.firstOrNull { it.id == id }

    /** The recipe matrices, registered in [ProjectVideoPresets.effect]. */
    val effects: List<ProjectVideoEffect> = listOf(
        effect(NATURAL, "Clean HD · Natural", contrast = 1.06f, saturation = 1.06f, brightness = 2f),
        effect(CRISP, "Clean HD · Crisp", contrast = 1.15f, saturation = 1.10f, brightness = 1f),
        effect(SOFT, "Clean HD · Soft Glow", contrast = 0.93f, saturation = 1.04f, brightness = 7f, warm = 4f),
        effect(SHORTS, "Clean HD · Shorts 9:16", contrast = 1.13f, saturation = 1.20f, brightness = 3f),
        // Clean Shadows: contrast halka kam + brightness lift se
        // shadows khulte hain, saturation halki taake rang saaf rahen.
        effect(CLEAN_SHADOWS, "Clean HD · Clean Shadows", contrast = 0.96f, saturation = 1.08f, brightness = 10f),
        effect(FOUR_K_COLOURS, "Clean HD · 4K Colours", contrast = 1.18f, saturation = 1.22f, brightness = 2f),
        effect(VIVID_COLOURS, "Clean HD · Vivid Colours", contrast = 1.12f, saturation = 1.38f, brightness = 2f, warm = 2f),
    )

    private fun effect(
        id: String,
        label: String,
        contrast: Float,
        saturation: Float,
        brightness: Float,
        warm: Float = 0f,
    ): ProjectVideoEffect {
        // Saturation (Android ColorMatrix luma weights).
        val inv = 1f - saturation
        val wr = 0.213f; val wg = 0.715f; val wb = 0.072f
        val sat = floatArrayOf(
            inv * wr + saturation, inv * wg, inv * wb, 0f, 0f,
            inv * wr, inv * wg + saturation, inv * wb, 0f, 0f,
            inv * wr, inv * wg, inv * wb + saturation, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        )
        // Contrast around mid-grey, then brightness/warmth offsets.
        val co = 128f * (1f - contrast)
        val con = floatArrayOf(
            contrast, 0f, 0f, 0f, co,
            0f, contrast, 0f, 0f, co,
            0f, 0f, contrast, 0f, co,
            0f, 0f, 0f, 1f, 0f,
        )
        val bri = floatArrayOf(
            1f, 0f, 0f, 0f, brightness + warm,
            0f, 1f, 0f, 0f, brightness,
            0f, 0f, 1f, 0f, brightness - warm,
            0f, 0f, 0f, 1f, 0f,
        )
        val combined = FilterColorMatrix.compose(
            FilterColorMatrix.compose(sat, con), bri
        )
        return ProjectVideoEffect(id = id, label = label, matrixValues = combined.toList())
    }
}
