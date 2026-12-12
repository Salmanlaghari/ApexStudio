package com.apexstudio.app.data.megapack

object SkinTunePack {
    const val GROUP = "Skin Tune Auto"

    val presets: List<MegaPreset> = listOf(
        MegaPreset(
            id = "skin-auto",
            name = "Skin Tune Auto",
            category = MegaCategory.CCS,
            description = "Balanced automatic skin tune: gentle brightness and shadow lift, soft contrast, mild warmth and soft skin clarity.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.03f,
                contrast = -0.05f,
                saturation = 0.02f,
                highlights = -0.05f,
                shadows = 0.12f,
                warmth = 0.06f,
                tint = 0.01f,
                clarity = -0.08f,
                sharpness = -0.02f,
                vignette = 0.0f,
                vibrance = 0.08f,
                blacks = 0.02f
            )
        ),
        MegaPreset(
            id = "skin-fair",
            name = "Skin Tune Fair",
            category = MegaCategory.CCS,
            description = "Gentle skin-safe tune for fair skin: lifted shadows, brighter and softer skin with low clarity.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.06f,
                contrast = -0.04f,
                saturation = -0.02f,
                highlights = -0.03f,
                shadows = 0.14f,
                warmth = 0.02f,
                tint = 0.01f,
                clarity = -0.06f,
                sharpness = -0.01f,
                vignette = 0.0f,
                vibrance = 0.04f,
                blacks = 0.02f
            )
        ),
        MegaPreset(
            id = "skin-warm",
            name = "Skin Tune Warm",
            category = MegaCategory.CCS,
            description = "Warm skin-safe tune: mild warmth, shadow lift, soft contrast and smooth skin with gentle vibrance.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.04f,
                contrast = -0.06f,
                saturation = 0.03f,
                highlights = -0.06f,
                shadows = 0.13f,
                warmth = 0.14f,
                tint = 0.02f,
                clarity = -0.09f,
                sharpness = -0.02f,
                vignette = 0.03f,
                vibrance = 0.07f,
                blacks = 0.01f
            )
        ),
        MegaPreset(
            id = "skin-cool",
            name = "Skin Tune Cool",
            category = MegaCategory.CCS,
            description = "Cool skin-safe tune: slight brightness and shadow lift with reduced warmth for balanced skin colour.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.03f,
                contrast = -0.05f,
                saturation = 0.0f,
                highlights = -0.04f,
                shadows = 0.12f,
                warmth = -0.08f,
                tint = -0.01f,
                clarity = -0.07f,
                sharpness = -0.02f,
                vignette = 0.0f,
                vibrance = 0.05f,
                blacks = 0.02f
            )
        ),
        MegaPreset(
            id = "skin-glow-auto",
            name = "Skin Tune Glow",
            category = MegaCategory.CCS,
            description = "Glowing skin-safe tune: brighter skin, lifted shadows, gentle highlights and soft low clarity.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.08f,
                contrast = -0.03f,
                saturation = 0.05f,
                highlights = 0.08f,
                shadows = 0.16f,
                warmth = 0.08f,
                tint = 0.01f,
                clarity = -0.1f,
                sharpness = 0.0f,
                vignette = 0.0f,
                vibrance = 0.12f,
                blacks = 0.0f
            )
        ),
        MegaPreset(
            id = "skin-matte",
            name = "Skin Tune Matte",
            category = MegaCategory.CCS,
            description = "Matte skin-safe tune: very soft contrast and clarity, muted colour and gentle shadow lift.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.01f,
                contrast = -0.08f,
                saturation = -0.04f,
                highlights = -0.1f,
                shadows = 0.1f,
                warmth = 0.04f,
                tint = 0.0f,
                clarity = -0.12f,
                sharpness = -0.03f,
                vignette = 0.05f,
                vibrance = 0.02f,
                blacks = 0.04f
            )
        ),
        MegaPreset(
            id = "soft-colour",
            name = "Soft Colour",
            category = MegaCategory.CCS,
            description = "Soft colour grade: low saturation, lifted shadows and gentle contrast for a delicate look.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.03f,
                contrast = -0.04f,
                saturation = -0.1f,
                highlights = -0.05f,
                shadows = 0.12f,
                warmth = 0.03f,
                tint = 0.01f,
                clarity = -0.05f,
                sharpness = -0.02f,
                vignette = 0.02f,
                vibrance = -0.04f,
                blacks = 0.03f
            )
        ),
        MegaPreset(
            id = "soft-pastel",
            name = "Soft Pastel",
            category = MegaCategory.CCS,
            description = "Soft pastel grade: lowered saturation, lifted shadows and gentle contrast for a light pastel feel.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.05f,
                contrast = -0.06f,
                saturation = -0.16f,
                highlights = -0.02f,
                shadows = 0.14f,
                warmth = 0.01f,
                tint = 0.02f,
                clarity = -0.07f,
                sharpness = -0.03f,
                vignette = 0.0f,
                vibrance = -0.08f,
                blacks = 0.04f
            )
        ),
        MegaPreset(
            id = "soft-morning",
            name = "Soft Morning",
            category = MegaCategory.CCS,
            description = "Soft morning grade: bright lifted shadows, mild warmth and low saturation for fresh daylight.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.06f,
                contrast = -0.03f,
                saturation = -0.08f,
                highlights = 0.04f,
                shadows = 0.13f,
                warmth = 0.1f,
                tint = 0.0f,
                clarity = -0.04f,
                sharpness = -0.01f,
                vignette = 0.0f,
                vibrance = -0.02f,
                blacks = 0.02f
            )
        ),
        MegaPreset(
            id = "soft-evening",
            name = "Soft Evening",
            category = MegaCategory.CCS,
            description = "Soft evening grade: gentle contrast, lifted shadows, muted cool colour and a subtle vignette.",
            group = GROUP,
            durationMs = 900L,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.0f,
                contrast = -0.02f,
                saturation = -0.06f,
                highlights = -0.08f,
                shadows = 0.1f,
                warmth = -0.02f,
                tint = 0.01f,
                clarity = -0.05f,
                sharpness = -0.02f,
                vignette = 0.06f,
                vibrance = 0.0f,
                blacks = 0.05f
            )
        )
    )
}
