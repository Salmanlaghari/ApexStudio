package com.apexstudio.app.data.megapack

object HdrSmoothScanPack {
    const val ID = "cc_hdr_smooth_scan"
    const val GROUP = "Vivid & Pop"

    val preset = MegaPreset(
        id = ID,
        name = "HDR Smooth Scan",
        category = MegaCategory.CCS,
        description = "Teal-orange HDR smooth scan wipe reveal: turquoise cyan kurta shine, warm smooth skin glow, pink-red lips, whitened teeth, black-teal hair, copper/teal leaves background.",
        group = GROUP,
        durationMs = 900L,
        keyframes = emptyList(),
        grade = MegaGrade(
            brightness = 0.08f,
            contrast = 0.35f,
            saturation = 0.65f,
            highlights = 0.30f,
            shadows = 0.18f,
            warmth = 0.28f,
            tint = -0.14f,
            clarity = 0.45f,
            sharpness = 0.50f,
            vignette = 0.22f,
            vibrance = 0.55f,
            blacks = -0.20f
        )
    )

    val presets = listOf(preset)
}
