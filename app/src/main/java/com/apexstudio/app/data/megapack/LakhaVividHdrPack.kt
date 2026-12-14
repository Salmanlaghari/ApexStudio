package com.apexstudio.app.data.megapack

// Mega-pack companion to Lakha Vivid HDR with a clearly stronger animated grade.
object LakhaVividHdrPack {
    val preset = MegaPreset(
        id = "cc_lakha_vivid_hdr",
        name = "Lakha Vivid HDR",
        category = MegaCategory.CCS,
        description = "Glowing vivid cyan sky, orange-red lip pop, warm skin and very strong saturation, contrast, clarity and sharpness for daylight selfie HDR.",
        group = "Vivid & Pop",
        durationMs = 900L,
        keyframes = emptyList(),
        grade = MegaGrade(
            brightness = 0.04f,
            contrast = 0.52f,
            saturation = 0.95f,
            highlights = 0.10f,
            shadows = -0.18f,
            warmth = 0.45f,
            tint = -0.08f,
            clarity = 0.75f,
            sharpness = 0.85f,
            vignette = 0.10f,
            vibrance = 0.68f,
            blacks = -0.12f
        )
    )

    // Stronger companion: cyan sky, vivid green fields, orange lips, sharp HDR.
    val fieldsPreset = MegaPreset(
        id = "cc_lakha_fields_hdr",
        name = "Lakha Fields HDR",
        category = MegaCategory.CCS,
        description = "Cyan sky, vivid green fields, orange lips and sharp HDR — stronger than Lakha Vivid HDR for Prince Lakhas video-level grade.",
        group = "Vivid & Pop",
        durationMs = 900L,
        keyframes = emptyList(),
        grade = MegaGrade(
            brightness = 0.05f,
            contrast = 0.60f,
            saturation = 1.10f,
            highlights = 0.12f,
            shadows = -0.20f,
            warmth = 0.50f,
            tint = -0.08f,
            clarity = 0.90f,
            sharpness = 1.0f,
            vignette = 0.10f,
            vibrance = 0.80f,
            blacks = -0.14f
        )
    )
}
