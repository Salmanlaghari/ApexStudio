package com.apexstudio.app.data.megapack

object SkinTunePack {
    const val GROUP = "Skin Tune Auto"

    val presets: List<MegaPreset> = listOf(
        MegaPreset(
            id = "skin-auto",
            name = "Skin Tune Auto",
            category = MegaCategory.CCS,
            description = "Bright lifted warm soft skin tone with a gently lifted, warm soft finish.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.06f,
                contrast = -0.04f,
                saturation = -0.04f,
                highlights = 0.02f,
                shadows = 0.12f,
                warmth = 0.05f,
                tint = 0.0f,
                clarity = -0.04f,
                sharpness = 0.02f,
                vignette = 0.1f,
                vibrance = 0.04f,
                blacks = 0.0f
            )
        ),
        MegaPreset(
            id = "skin-fair",
            name = "Skin Tune Fair",
            category = MegaCategory.CCS,
            description = "Very bright soft low saturation fair skin tone for a pale, soft look.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.13f,
                contrast = -0.11f,
                saturation = -0.18f,
                highlights = 0.11f,
                shadows = 0.21f,
                warmth = -0.06f,
                tint = 0.05f,
                clarity = -0.12f,
                sharpness = -0.05f,
                vignette = 0.01f,
                vibrance = -0.08f,
                blacks = 0.07f
            )
        ),
        MegaPreset(
            id = "skin-warm",
            name = "Skin Tune Warm",
            category = MegaCategory.CCS,
            description = "Strong warmth saturated warm skin tone with rich golden warmth.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.08f,
                contrast = 0.03f,
                saturation = 0.14f,
                highlights = 0.05f,
                shadows = 0.14f,
                warmth = 0.26f,
                tint = -0.03f,
                clarity = -0.06f,
                sharpness = 0.05f,
                vignette = 0.14f,
                vibrance = 0.19f,
                blacks = -0.03f
            )
        ),
        MegaPreset(
            id = "skin-cool",
            name = "Skin Tune Cool",
            category = MegaCategory.CCS,
            description = "Cool contrast vignette skin tone with a cool, defined contrast and vignette.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.0f,
                contrast = 0.05f,
                saturation = -0.08f,
                highlights = -0.08f,
                shadows = 0.04f,
                warmth = -0.18f,
                tint = 0.07f,
                clarity = 0.03f,
                sharpness = 0.11f,
                vignette = 0.21f,
                vibrance = -0.04f,
                blacks = 0.03f
            )
        ),
        MegaPreset(
            id = "skin-glow-auto",
            name = "Skin Tune Glow",
            category = MegaCategory.CCS,
            description = "Brightest glow soft skin tone with the brightest soft glow finish.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.14f,
                contrast = -0.14f,
                saturation = 0.04f,
                highlights = 0.12f,
                shadows = 0.22f,
                warmth = 0.14f,
                tint = 0.03f,
                clarity = -0.17f,
                sharpness = -0.01f,
                vignette = 0.0f,
                vibrance = 0.12f,
                blacks = 0.08f
            )
        ),
        MegaPreset(
            id = "skin-matte",
            name = "Skin Tune Matte",
            category = MegaCategory.CCS,
            description = "Muted matte contrast vignette skin tone with a muted matte finish and vignette.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = -0.02f,
                contrast = 0.06f,
                saturation = -0.25f,
                highlights = -0.1f,
                shadows = 0.02f,
                warmth = 0.0f,
                tint = -0.07f,
                clarity = -0.09f,
                sharpness = -0.09f,
                vignette = 0.22f,
                vibrance = -0.15f,
                blacks = -0.07f
            )
        ),
        MegaPreset(
            id = "soft-colour",
            name = "Soft Colour",
            category = MegaCategory.CCS,
            description = "Saturated soft vivid soft colours with a vivid soft finish.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.03f,
                contrast = -0.01f,
                saturation = 0.16f,
                highlights = -0.02f,
                shadows = 0.07f,
                warmth = 0.08f,
                tint = 0.07f,
                clarity = 0.08f,
                sharpness = 0.09f,
                vignette = 0.05f,
                vibrance = 0.2f,
                blacks = -0.01f
            )
        ),
        MegaPreset(
            id = "soft-pastel",
            name = "Soft Pastel",
            category = MegaCategory.CCS,
            description = "Pastel desaturated bright soft pastel tone with a bright, delicate finish.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.12f,
                contrast = -0.13f,
                saturation = -0.28f,
                highlights = 0.06f,
                shadows = 0.19f,
                warmth = -0.12f,
                tint = -0.08f,
                clarity = -0.15f,
                sharpness = -0.07f,
                vignette = 0.03f,
                vibrance = -0.12f,
                blacks = 0.05f
            )
        ),
        MegaPreset(
            id = "soft-morning",
            name = "Soft Morning",
            category = MegaCategory.CCS,
            description = "Warm morning bright soft morning tone with fresh warm morning light.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.1f,
                contrast = -0.06f,
                saturation = 0.1f,
                highlights = 0.07f,
                shadows = 0.16f,
                warmth = 0.2f,
                tint = -0.04f,
                clarity = -0.08f,
                sharpness = 0.03f,
                vignette = 0.0f,
                vibrance = 0.06f,
                blacks = 0.01f
            )
        ),
        MegaPreset(
            id = "soft-evening",
            name = "Soft Evening",
            category = MegaCategory.CCS,
            description = "Evening warm muted vignette soft evening tone for a warm evening look.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = -0.01f,
                contrast = 0.04f,
                saturation = -0.16f,
                highlights = -0.09f,
                shadows = 0.03f,
                warmth = 0.16f,
                tint = -0.05f,
                clarity = 0.06f,
                sharpness = 0.06f,
                vignette = 0.2f,
                vibrance = -0.1f,
                blacks = -0.06f
            )
        )
    )
}
