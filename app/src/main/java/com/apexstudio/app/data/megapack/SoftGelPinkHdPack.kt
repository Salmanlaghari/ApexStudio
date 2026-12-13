package com.apexstudio.app.data.megapack

object SoftGelPinkHdPack {
    val preset = MegaPreset(
        id = "cc_soft_gel_pink_hd",
        name = "Soft Gel Pink HD",
        category = MegaCategory.CCS,
        description = "Soft gel pink face, ultra soft cake HD, dewy glow skin, pinky lips, warm-pink tone, eyes halki sharp, teeth subtle white, clothes colours tez halki chamak, hair black silky tez, background halka blur (grade approximation).",
        group = "Skin & Beauty",
        durationMs = 900L,
        keyframes = emptyList(),
        grade = MegaGrade(
            brightness = 0.04f,
            contrast = 0.08f,
            saturation = 0.35f,
            highlights = 0.10f,
            shadows = 0.20f,
            warmth = 0.12f,
            tint = -0.06f,
            clarity = 0.35f,
            sharpness = 0.55f,
            vignette = 0.05f,
            vibrance = 0.35f,
            blacks = -0.05f
        )
    )

    val presetS = listOf(preset)
}
