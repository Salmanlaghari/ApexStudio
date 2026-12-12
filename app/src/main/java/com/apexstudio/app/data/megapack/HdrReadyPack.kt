package com.apexstudio.app.data.megapack

/**
 * HDR Ready — an original, ready-to-apply HDR pack for ApexStudio.
 *
 * Ratio-agnostic grade path: every preset is a pure [MegaGrade] delta
 * (plus, for the two EFFECTS entries, a shared bloom/halation fx pass),
 * applied through the same pipeline used by preview and by export, so
 * preview == export for both horizontal 16:9 and vertical 9:16 timelines.
 * One tap applies the preset to the selected timeline clip; no per-ratio
 * variants are needed because grades operate on pixels, not frame geometry.
 *
 * Grades are deliberately strong but clip-safe: modest brightness lift,
 * boosted clarity/sharpness/contrast, lifted shadows with slightly rolled-off
 * highlights, and blacks deepened only a touch.
 */
object HdrReadyPack {
    const val GROUP = "HDR Ready"

    val presets: List<MegaPreset> = listOf(

        // ---------------------------------------------------------------
        // CCS — pure HDR grades
        // ---------------------------------------------------------------

        MegaPreset(
            id = "hdr-punch",
            name = "HDR Punch",
            category = MegaCategory.CCS,
            description = "Strong all-round HDR punch: lifted exposure, deep clarity and colour pop for any clip. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.08f,
                contrast = 0.28f,
                saturation = 0.38f,
                highlights = 0.02f,
                shadows = 0.10f,
                warmth = 0.08f,
                tint = 0.0f,
                clarity = 0.55f,
                sharpness = 0.45f,
                vignette = 0.12f,
                vibrance = 0.35f,
                blacks = -0.06f
            )
        ),

        MegaPreset(
            id = "hdr-clean",
            name = "HDR Clean",
            category = MegaCategory.CCS,
            description = "Mild, skin-safe HDR lift for faces and everyday footage without harsh contrast. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.06f,
                contrast = 0.14f,
                saturation = 0.18f,
                highlights = 0.08f,
                shadows = 0.08f,
                warmth = 0.10f,
                tint = 0.02f,
                clarity = 0.28f,
                sharpness = 0.22f,
                vignette = 0.0f,
                vibrance = 0.18f,
                blacks = -0.02f
            )
        ),

        MegaPreset(
            id = "hdr-vivid-pop",
            name = "HDR Vivid Pop",
            category = MegaCategory.CCS,
            description = "Maximum colour pop and micro-contrast for travel, food and outdoor clips. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.05f,
                contrast = 0.26f,
                saturation = 0.45f,
                highlights = -0.03f,
                shadows = 0.06f,
                warmth = 0.12f,
                tint = 0.0f,
                clarity = 0.45f,
                sharpness = 0.40f,
                vignette = 0.08f,
                vibrance = 0.40f,
                blacks = -0.08f
            )
        ),

        MegaPreset(
            id = "hdr-cinematic",
            name = "HDR Cinematic",
            category = MegaCategory.CCS,
            description = "Filmic HDR contrast with gentle highlight roll-off, lifted shadows and a soft vignette. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.02f,
                contrast = 0.24f,
                saturation = 0.18f,
                highlights = -0.05f,
                shadows = 0.12f,
                warmth = -0.12f,
                tint = 0.03f,
                clarity = 0.38f,
                sharpness = 0.32f,
                vignette = 0.25f,
                vibrance = 0.16f,
                blacks = -0.10f
            )
        ),

        MegaPreset(
            id = "hdr-golden",
            name = "HDR Golden",
            category = MegaCategory.CCS,
            description = "Warm golden-hour HDR: glowing highlights, rich saturation and lifted shadows. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.10f,
                contrast = 0.20f,
                saturation = 0.32f,
                highlights = 0.06f,
                shadows = 0.10f,
                warmth = 0.45f,
                tint = 0.05f,
                clarity = 0.35f,
                sharpness = 0.30f,
                vignette = 0.10f,
                vibrance = 0.28f,
                blacks = -0.04f
            )
        ),

        MegaPreset(
            id = "hdr-cool-chrome",
            name = "HDR Cool Chrome",
            category = MegaCategory.CCS,
            description = "Cool, chrome-clean HDR with crisp edges and controlled highlights. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.04f,
                contrast = 0.30f,
                saturation = 0.16f,
                highlights = 0.10f,
                shadows = 0.04f,
                warmth = -0.38f,
                tint = -0.04f,
                clarity = 0.55f,
                sharpness = 0.48f,
                vignette = 0.14f,
                vibrance = 0.20f,
                blacks = -0.07f
            )
        ),

        MegaPreset(
            id = "hdr-night-glow",
            name = "HDR Night Glow",
            category = MegaCategory.CCS,
            description = "Night HDR with lifted shadows, glowing highlights and vivid neon-friendly colour. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.12f,
                contrast = 0.18f,
                saturation = 0.30f,
                highlights = 0.12f,
                shadows = 0.18f,
                warmth = 0.15f,
                tint = 0.0f,
                clarity = 0.30f,
                sharpness = 0.28f,
                vignette = 0.20f,
                vibrance = 0.30f,
                blacks = -0.03f
            )
        ),

        MegaPreset(
            id = "hdr-soft-dream",
            name = "HDR Soft Dream",
            category = MegaCategory.CCS,
            description = "Soft dreamy HDR: gentle lift, low contrast crunch and a smooth, flattering finish. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.09f,
                contrast = 0.12f,
                saturation = 0.22f,
                highlights = 0.08f,
                shadows = 0.14f,
                warmth = 0.18f,
                tint = 0.04f,
                clarity = 0.25f,
                sharpness = 0.20f,
                vignette = 0.06f,
                vibrance = 0.22f,
                blacks = 0.0f
            )
        ),

        // ---------------------------------------------------------------
        // EFFECTS — HDR grade + fx combo (AE-style looks)
        // ---------------------------------------------------------------

        MegaPreset(
            id = "hdr-glow-ae",
            name = "HDR Glow AE",
            category = MegaCategory.EFFECTS,
            description = "AE-style HDR glow: punchy grade plus bloom for luminous highlights. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.08f,
                contrast = 0.22f,
                saturation = 0.34f,
                highlights = 0.04f,
                shadows = 0.12f,
                warmth = 0.10f,
                tint = 0.0f,
                clarity = 0.45f,
                sharpness = 0.38f,
                vignette = 0.10f,
                vibrance = 0.32f,
                blacks = -0.05f
            ),
            fxId = "bloom",
            fxIntensity = 0.65f
        ),

        MegaPreset(
            id = "hdr-halation-ae",
            name = "HDR Halation AE",
            category = MegaCategory.EFFECTS,
            description = "AE-style film halation: warm HDR grade plus halation bleed around bright areas. 16:9 + 9:16 ready.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.07f,
                contrast = 0.20f,
                saturation = 0.28f,
                highlights = -0.02f,
                shadows = 0.10f,
                warmth = 0.16f,
                tint = 0.02f,
                clarity = 0.40f,
                sharpness = 0.35f,
                vignette = 0.12f,
                vibrance = 0.28f,
                blacks = -0.06f
            ),
            fxId = "halation",
            fxIntensity = 0.60f
        )
    )
}
