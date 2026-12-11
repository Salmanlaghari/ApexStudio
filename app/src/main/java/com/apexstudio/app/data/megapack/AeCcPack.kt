package com.apexstudio.app.data.megapack

object AeCcPack {
    const val GROUP = "AE CC"

    val presets: List<MegaPreset> = listOf(
        MegaPreset(
            id = "aecc_dark",
            name = "AE Dark CC",
            category = MegaCategory.CCS,
            description = "Dark glossy football look with crushed blacks, strong contrast and rich saturated colour.",
            group = GROUP,
            grade = MegaGrade(
                brightness = -0.10f,
                contrast = 0.35f,
                saturation = 0.30f,
                highlights = 0.05f,
                shadows = -0.30f,
                warmth = 0.10f,
                tint = 0.05f,
                clarity = 0.30f,
                sharpness = 0.20f,
                vignette = 0.25f,
                vibrance = 0.25f,
                blacks = -0.30f
            )
        ),
        MegaPreset(
            id = "aecc_gold",
            name = "AE Gold CC",
            category = MegaCategory.CCS,
            description = "Warm golden glossy grade with bright highlights and a rich sunset feel on skin and kits.",
            group = GROUP,
            grade = MegaGrade(
                brightness = 0.05f,
                contrast = 0.30f,
                saturation = 0.35f,
                highlights = 0.15f,
                shadows = -0.20f,
                warmth = 0.40f,
                tint = 0.10f,
                clarity = 0.25f,
                sharpness = 0.18f,
                vignette = 0.20f,
                vibrance = 0.30f,
                blacks = -0.20f
            )
        ),
        MegaPreset(
            id = "aecc_cold",
            name = "AE Cold CC",
            category = MegaCategory.CCS,
            description = "Cold clean football grade with deep blue tones, crisp contrast and cooler highlights.",
            group = GROUP,
            grade = MegaGrade(
                brightness = -0.05f,
                contrast = 0.25f,
                saturation = 0.15f,
                highlights = -0.05f,
                shadows = -0.15f,
                warmth = -0.35f,
                tint = -0.10f,
                clarity = 0.20f,
                sharpness = 0.15f,
                vignette = 0.15f,
                vibrance = 0.15f,
                blacks = -0.15f
            )
        ),
        MegaPreset(
            id = "aecc_gloss",
            name = "AE Gloss CC",
            category = MegaCategory.CCS,
            description = "Bright glossy edit look with punchy colour, shiny highlights and lifted clean shadows.",
            group = GROUP,
            grade = MegaGrade(
                brightness = 0.10f,
                contrast = 0.20f,
                saturation = 0.40f,
                highlights = 0.10f,
                shadows = -0.10f,
                warmth = 0.15f,
                tint = 0.0f,
                clarity = 0.15f,
                sharpness = 0.10f,
                vignette = 0.10f,
                vibrance = 0.35f,
                blacks = -0.12f
            )
        ),
        MegaPreset(
            id = "aecc_night",
            name = "AE Night CC",
            category = MegaCategory.CCS,
            description = "Moody night match grade with very dark shadows, high contrast and deep cool colour.",
            group = GROUP,
            grade = MegaGrade(
                brightness = -0.15f,
                contrast = 0.40f,
                saturation = 0.10f,
                highlights = -0.10f,
                shadows = -0.35f,
                warmth = -0.20f,
                tint = 0.0f,
                clarity = 0.35f,
                sharpness = 0.25f,
                vignette = 0.35f,
                vibrance = 0.12f,
                blacks = -0.35f
            )
        ),
        MegaPreset(
            id = "aecc_red",
            name = "AE Red CC",
            category = MegaCategory.CCS,
            description = "Fiery red boosted look with warm saturated reds, glossy highlights and deep blacks.",
            group = GROUP,
            grade = MegaGrade(
                brightness = -0.08f,
                contrast = 0.30f,
                saturation = 0.45f,
                highlights = 0.0f,
                shadows = -0.25f,
                warmth = 0.25f,
                tint = 0.20f,
                clarity = 0.28f,
                sharpness = 0.22f,
                vignette = 0.28f,
                vibrance = 0.28f,
                blacks = -0.25f
            )
        ),
        MegaPreset(
            id = "aecc_blue",
            name = "AE Blue CC",
            category = MegaCategory.CCS,
            description = "Deep blue stadium look with cool tones, strong contrast and clean sharp detail.",
            group = GROUP,
            grade = MegaGrade(
                brightness = 0.0f,
                contrast = 0.35f,
                saturation = 0.20f,
                highlights = 0.05f,
                shadows = -0.18f,
                warmth = -0.30f,
                tint = -0.08f,
                clarity = 0.38f,
                sharpness = 0.28f,
                vignette = 0.22f,
                vibrance = 0.18f,
                blacks = -0.18f
            )
        ),
        MegaPreset(
            id = "aecc_clean",
            name = "AE Clean CC",
            category = MegaCategory.CCS,
            description = "Clean natural AE look with gentle contrast, balanced colour and a polished sharp finish.",
            group = GROUP,
            grade = MegaGrade(
                brightness = 0.08f,
                contrast = 0.15f,
                saturation = 0.12f,
                highlights = 0.08f,
                shadows = -0.12f,
                warmth = 0.0f,
                tint = -0.02f,
                clarity = 0.18f,
                sharpness = 0.12f,
                vignette = 0.12f,
                vibrance = 0.10f,
                blacks = -0.10f
            )
        )
    )
}
