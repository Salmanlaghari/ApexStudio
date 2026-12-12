package com.apexstudio.app.data.megapack

object SpecialEditionPack {
    const val GROUP = "Special Edition"

    val presets: List<MegaPreset> = listOf(
        MegaPreset(
            "special-gold", "Special Gold", MegaCategory.CCS,
            "Warm gold grade with soft highlights and rich colour, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.05f, contrast = 0.12f, saturation = 0.18f, highlights = 0.25f, shadows = -0.05f, warmth = 0.35f, tint = 0.05f, clarity = 0.05f, sharpness = 0.05f, vignette = 0.1f, vibrance = 0.22f, blacks = -0.08f)
        ),
        MegaPreset(
            "special-teal", "Special Teal", MegaCategory.CCS,
            "Cool teal grade with lifted shadows and clean contrast, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.0f, contrast = 0.25f, saturation = 0.1f, highlights = -0.1f, shadows = 0.2f, warmth = -0.25f, tint = -0.15f, clarity = 0.2f, sharpness = 0.15f, vignette = 0.2f, vibrance = 0.05f, blacks = 0.1f)
        ),
        MegaPreset(
            "special-rose", "Special Rose", MegaCategory.CCS,
            "Soft rose grade with gentle vibrance and flattering warmth, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.12f, contrast = 0.05f, saturation = 0.22f, highlights = 0.15f, shadows = 0.1f, warmth = 0.15f, tint = 0.25f, clarity = -0.05f, sharpness = 0.0f, vignette = 0.05f, vibrance = 0.3f, blacks = -0.05f)
        ),
        MegaPreset(
            "special-mono-luxe", "Special Mono Luxe", MegaCategory.CCS,
            "High contrast monochrome grade with deep blacks and film feel, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.0f, contrast = 0.35f, saturation = -0.3f, highlights = 0.2f, shadows = -0.15f, warmth = 0.0f, tint = 0.0f, clarity = 0.3f, sharpness = 0.25f, vignette = 0.35f, vibrance = -0.3f, blacks = -0.2f)
        ),
        MegaPreset(
            "special-sunset", "Special Sunset", MegaCategory.CCS,
            "Vivid sunset grade with warm highlights and saturated colour, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.08f, contrast = 0.18f, saturation = 0.3f, highlights = 0.3f, shadows = -0.1f, warmth = 0.45f, tint = 0.1f, clarity = 0.1f, sharpness = 0.05f, vignette = 0.15f, vibrance = 0.35f, blacks = -0.12f)
        ),
        MegaPreset(
            "special-midnight", "Special Midnight", MegaCategory.CCS,
            "Dark midnight grade with cool tones and strong vignette, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = -0.12f, contrast = 0.3f, saturation = -0.05f, highlights = -0.2f, shadows = -0.25f, warmth = -0.35f, tint = -0.1f, clarity = 0.18f, sharpness = 0.12f, vignette = 0.4f, vibrance = 0.0f, blacks = -0.25f)
        ),
        MegaPreset(
            "smooth-glow-ae", "Smooth Glow AE", MegaCategory.EFFECTS,
            "Gentle smooth glow effect with soft highlights, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.1f, contrast = -0.05f, saturation = 0.05f, highlights = 0.2f, shadows = 0.08f, warmth = 0.05f, tint = 0.02f, clarity = -0.15f, sharpness = -0.05f, vignette = 0.0f, vibrance = 0.08f, blacks = 0.05f),
            fxId = "bloom", fxIntensity = 0.6f
        ),
        MegaPreset(
            "smooth-dream-ae", "Smooth Dream AE", MegaCategory.EFFECTS,
            "Dreamy smooth diffuse effect with softened detail, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.08f, contrast = -0.12f, saturation = 0.1f, highlights = 0.12f, shadows = 0.12f, warmth = 0.1f, tint = 0.05f, clarity = -0.22f, sharpness = -0.1f, vignette = 0.05f, vibrance = 0.12f, blacks = 0.08f),
            fxId = "glow_diffuse", fxIntensity = 0.7f
        ),
        MegaPreset(
            "smooth-film-ae", "Smooth Film AE", MegaCategory.EFFECTS,
            "Smooth film effect with gentle halation on highlights, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.02f, contrast = 0.08f, saturation = 0.02f, highlights = 0.25f, shadows = 0.02f, warmth = 0.08f, tint = 0.0f, clarity = -0.08f, sharpness = -0.02f, vignette = 0.08f, vibrance = 0.02f, blacks = -0.02f),
            fxId = "halation", fxIntensity = 0.55f
        ),
        MegaPreset(
            "smooth-sparkle-ae", "Smooth Sparkle AE", MegaCategory.EFFECTS,
            "Subtle smooth sparkle effect with bright clean highlights, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.12f, contrast = 0.05f, saturation = 0.15f, highlights = 0.3f, shadows = 0.0f, warmth = 0.02f, tint = 0.0f, clarity = 0.0f, sharpness = 0.18f, vignette = 0.0f, vibrance = 0.18f, blacks = -0.03f),
            fxId = "sparkle", fxIntensity = 0.5f
        ),
        MegaPreset(
            "smooth-edge-ae", "Smooth Edge AE", MegaCategory.EFFECTS,
            "Gentle smooth edge glow effect with clean definition, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.03f, contrast = 0.12f, saturation = 0.06f, highlights = 0.15f, shadows = 0.03f, warmth = 0.0f, tint = -0.02f, clarity = 0.1f, sharpness = 0.12f, vignette = 0.06f, vibrance = 0.06f, blacks = 0.0f),
            fxId = "edge_glow", fxIntensity = 0.65f
        ),
        MegaPreset(
            "smooth-prism-ae", "Smooth Prism AE", MegaCategory.EFFECTS,
            "Soft smooth prism effect with subtle chromatic colour, one-tap ready.",
            group = GROUP, durationMs = 900L, keyframes = emptyList(),
            grade = MegaGrade(brightness = 0.05f, contrast = 0.1f, saturation = 0.2f, highlights = 0.18f, shadows = 0.05f, warmth = 0.05f, tint = 0.08f, clarity = 0.05f, sharpness = 0.08f, vignette = 0.05f, vibrance = 0.22f, blacks = -0.04f),
            fxId = "chromatic", fxIntensity = 0.55f
        )
    )
}
