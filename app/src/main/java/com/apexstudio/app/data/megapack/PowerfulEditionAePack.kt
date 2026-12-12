package com.apexstudio.app.data.megapack

object PowerfulEditionAePack {
    const val GROUP = "Powerful Edition AE"

    val presets: List<MegaPreset> = listOf(
        // ---- 6 combo presets: transform keyframes + grade ----

        MegaPreset(
            id = "powerae-punch-zoom-glossy",
            name = "Punch Zoom Glossy",
            category = MegaCategory.EFFECTS,
            description = "Zor wala punch zoom, halki shake, aur glossy chamak — video foran powerful lagta hai.",
            group = GROUP,
            durationMs = 1200,
            fxId = "bloom",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 150, translateX = 0.0200f, translateY = -0.0120f, scale = 1.08f, rotationDeg = -1.5f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 300, translateX = -0.0360f, translateY = 0.0240f, scale = 1.22f, rotationDeg = 2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 450, translateX = 0.0280f, translateY = -0.0180f, scale = 1.13f, rotationDeg = -1.2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 700, translateX = -0.0140f, translateY = 0.0100f, scale = 1.06f, rotationDeg = 0.6f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 950, translateX = 0.0060f, translateY = -0.0040f, scale = 1.02f, rotationDeg = -0.2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1200, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = 0.08f, contrast = 0.28f, saturation = 0.25f,
                highlights = 0.12f, shadows = -0.08f, warmth = 0.05f, tint = 0.02f,
                clarity = 0.20f, sharpness = 0.18f, vignette = 0.10f, vibrance = 0.22f, blacks = -0.06f
            )
        ),

        MegaPreset(
            id = "powerae-slow-push-warm",
            name = "Slow Push Warm",
            category = MegaCategory.EFFECTS,
            description = "Aasta aasta zoom aur garam warm rang — soft scene ko bhi film jaisa bana deta hai.",
            group = GROUP,
            durationMs = 2400,
            fxId = "halation",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 600, translateX = -0.0120f, translateY = 0.0060f, scale = 1.05f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1200, translateX = -0.0240f, translateY = 0.0120f, scale = 1.10f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1800, translateX = -0.0100f, translateY = 0.0060f, scale = 1.14f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 2400, translateX = 0.0000f, translateY = 0.0000f, scale = 1.18f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = 0.05f, contrast = 0.18f, saturation = 0.18f,
                highlights = 0.08f, shadows = 0.04f, warmth = 0.30f, tint = 0.05f,
                clarity = 0.10f, sharpness = 0.08f, vignette = 0.08f, vibrance = 0.14f, blacks = -0.03f
            )
        ),

        MegaPreset(
            id = "powerae-spin-settle-cold",
            name = "Spin Settle Cold",
            category = MegaCategory.EFFECTS,
            description = "Ghoom kar settle hone wala spin, saath mein thanda cold grade — entry scene powerful ho jati hai.",
            group = GROUP,
            durationMs = 1800,
            fxId = "chromatic",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = -18f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 300, translateX = 0.0320f, translateY = -0.0200f, scale = 1.10f, rotationDeg = -9f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 600, translateX = -0.0240f, translateY = 0.0160f, scale = 1.16f, rotationDeg = 4f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 900, translateX = 0.0160f, translateY = -0.0100f, scale = 1.09f, rotationDeg = -2.5f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1250, translateX = -0.0080f, translateY = 0.0060f, scale = 1.04f, rotationDeg = 1.2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1550, translateX = 0.0040f, translateY = -0.0020f, scale = 1.01f, rotationDeg = -0.4f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1800, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = 0.02f, contrast = 0.24f, saturation = -0.05f,
                highlights = 0.10f, shadows = -0.06f, warmth = -0.25f, tint = -0.10f,
                clarity = 0.18f, sharpness = 0.16f, vignette = 0.12f, vibrance = 0.06f, blacks = -0.08f
            )
        ),

        MegaPreset(
            id = "powerae-bounce-settle-vibrant",
            name = "Bounce Settle Vibrant",
            category = MegaCategory.EFFECTS,
            description = "Uchhal kar settle hone wala bounce, bright vibrant rangon ke saath — fun aur energetic feel.",
            group = GROUP,
            durationMs = 1600,
            fxId = "sparkle",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = -0.1200f, scale = 0.92f, rotationDeg = -3f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 200, translateX = 0.0000f, translateY = 0.0480f, scale = 1.06f, rotationDeg = 2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 400, translateX = 0.0000f, translateY = -0.0680f, scale = 0.97f, rotationDeg = -1.5f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 600, translateX = 0.0000f, translateY = 0.0280f, scale = 1.04f, rotationDeg = 1f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 800, translateX = 0.0000f, translateY = -0.0360f, scale = 0.99f, rotationDeg = -0.6f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1000, translateX = 0.0000f, translateY = 0.0140f, scale = 1.02f, rotationDeg = 0.3f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1200, translateX = 0.0000f, translateY = -0.0120f, scale = 1f, rotationDeg = -0.2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1400, translateX = 0.0000f, translateY = 0.0040f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1600, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = 0.06f, contrast = 0.16f, saturation = 0.30f,
                highlights = 0.06f, shadows = 0.06f, warmth = 0.08f, tint = 0.03f,
                clarity = 0.12f, sharpness = 0.10f, vignette = 0.04f, vibrance = 0.35f, blacks = -0.02f
            )
        ),

        MegaPreset(
            id = "powerae-drift-moody",
            name = "Drift Moody",
            category = MegaCategory.EFFECTS,
            description = "Side mein aasta drift aur dark moody grade — slow cinematic scene ke liye best.",
            group = GROUP,
            durationMs = 2200,
            fxId = "glow_diffuse",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = -0.0800f, translateY = 0.0000f, scale = 1.12f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 550, translateX = -0.0520f, translateY = -0.0080f, scale = 1.09f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1100, translateX = -0.0240f, translateY = 0.0060f, scale = 1.06f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1650, translateX = -0.0080f, translateY = -0.0040f, scale = 1.03f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 2200, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = -0.12f, contrast = 0.35f, saturation = -0.15f,
                highlights = -0.10f, shadows = -0.14f, warmth = -0.08f, tint = -0.04f,
                clarity = 0.22f, sharpness = 0.12f, vignette = 0.35f, vibrance = -0.06f, blacks = -0.18f
            )
        ),

        MegaPreset(
            id = "powerae-pulse-neon",
            name = "Pulse Neon",
            category = MegaCategory.EFFECTS,
            description = "Beat par pulse hota zoom aur neon jaisi tez rangat — music edit mein full power feel.",
            group = GROUP,
            durationMs = 1000,
            fxId = "edge_glow",
            fxIntensity = 0.7f,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 160, translateX = 0.0000f, translateY = 0.0000f, scale = 1.12f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 320, translateX = 0.0000f, translateY = 0.0000f, scale = 1.02f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 480, translateX = 0.0000f, translateY = 0.0000f, scale = 1.16f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 660, translateX = 0.0000f, translateY = 0.0000f, scale = 1.04f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 840, translateX = 0.0000f, translateY = 0.0000f, scale = 1.08f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1000, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = MegaGrade(
                brightness = 0.04f, contrast = 0.30f, saturation = 0.35f,
                highlights = 0.14f, shadows = -0.10f, warmth = -0.06f, tint = 0.15f,
                clarity = 0.24f, sharpness = 0.20f, vignette = 0.14f, vibrance = 0.30f, blacks = -0.10f
            )
        ),

        // ---- 3 shake presets: keyframes only ----

        MegaPreset(
            id = "powerae-bass-punch-shake",
            name = "Bass Punch Shake",
            category = MegaCategory.SHAKES,
            description = "Bass drop par zor dar punch shake — clean start aur clean end ke saath.",
            group = GROUP,
            durationMs = 900,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 120, translateX = -0.0400f, translateY = 0.0280f, scale = 1.14f, rotationDeg = -2.5f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 250, translateX = 0.0360f, translateY = -0.0240f, scale = 1.08f, rotationDeg = 2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 380, translateX = -0.0260f, translateY = 0.0180f, scale = 1.10f, rotationDeg = -1.4f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 520, translateX = 0.0180f, translateY = -0.0120f, scale = 1.05f, rotationDeg = 0.9f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 700, translateX = -0.0080f, translateY = 0.0060f, scale = 1.02f, rotationDeg = -0.4f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 900, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = null
        ),

        MegaPreset(
            id = "powerae-whip-settle-shake",
            name = "Whip Settle Shake",
            category = MegaCategory.SHAKES,
            description = "Tez whip maar ke baad aasta settle — transition wali jagah par bohat clean lagta hai.",
            group = GROUP,
            durationMs = 1100,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 140, translateX = 0.0920f, translateY = -0.0360f, scale = 1.07f, rotationDeg = 3.5f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 300, translateX = -0.0600f, translateY = 0.0240f, scale = 1.04f, rotationDeg = -2.2f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 480, translateX = 0.0360f, translateY = -0.0160f, scale = 1.02f, rotationDeg = 1.3f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 680, translateX = -0.0200f, translateY = 0.0100f, scale = 1.01f, rotationDeg = -0.7f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 880, translateX = 0.0080f, translateY = -0.0040f, scale = 1f, rotationDeg = 0.3f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1100, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = null
        ),

        MegaPreset(
            id = "powerae-heartbeat-pulse-shake",
            name = "Heartbeat Pulse Shake",
            category = MegaCategory.SHAKES,
            description = "Dil ki dhadkan jaisa double pulse — beat sync edit ke liye simple aur powerful.",
            group = GROUP,
            durationMs = 1000,
            keyframes = listOf(
                MegaKeyframe(timeMs = 0, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 130, translateX = 0.0000f, translateY = 0.0000f, scale = 1.09f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 260, translateX = 0.0000f, translateY = 0.0000f, scale = 1.01f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 390, translateX = 0.0000f, translateY = 0.0000f, scale = 1.12f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 540, translateX = 0.0000f, translateY = 0.0000f, scale = 1.02f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 700, translateX = 0.0000f, translateY = 0.0000f, scale = 1.06f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 850, translateX = 0.0000f, translateY = 0.0000f, scale = 1.01f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR"),
                MegaKeyframe(timeMs = 1000, translateX = 0.0000f, translateY = 0.0000f, scale = 1f, rotationDeg = 0f, opacity = 1f, curve = "LINEAR")
            ),
            grade = null
        ),

        // ---- 3 CC presets: grade only ----

        MegaPreset(
            id = "powerae-dark-power-cc",
            name = "Dark Power CC",
            category = MegaCategory.CCS,
            description = "Gehra dark aur heavy contrast wala powerful look — rang phata nahi, feel full hai.",
            group = GROUP,
            durationMs = 2000,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = -0.15f, contrast = 0.45f, saturation = 0.05f,
                highlights = -0.10f, shadows = -0.20f, warmth = -0.04f, tint = -0.02f,
                clarity = 0.30f, sharpness = 0.22f, vignette = 0.35f, vibrance = 0.08f, blacks = -0.25f
            )
        ),

        MegaPreset(
            id = "powerae-golden-power-cc",
            name = "Golden Power CC",
            category = MegaCategory.CCS,
            description = "Sunehra golden glow aur tez contrast — normal clip ko premium bana deta hai.",
            group = GROUP,
            durationMs = 2000,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.08f, contrast = 0.35f, saturation = 0.25f,
                highlights = 0.15f, shadows = -0.06f, warmth = 0.35f, tint = 0.08f,
                clarity = 0.24f, sharpness = 0.18f, vignette = 0.12f, vibrance = 0.22f, blacks = -0.12f
            )
        ),

        MegaPreset(
            id = "powerae-ice-power-cc",
            name = "Ice Power CC",
            category = MegaCategory.CCS,
            description = "Thanda ice blue look, saaf highlights aur tez sharpness — cold powerful vibe.",
            group = GROUP,
            durationMs = 2000,
            keyframes = emptyList(),
            grade = MegaGrade(
                brightness = 0.10f, contrast = 0.32f, saturation = -0.10f,
                highlights = 0.25f, shadows = -0.04f, warmth = -0.30f, tint = -0.15f,
                clarity = 0.25f, sharpness = 0.20f, vignette = 0.10f, vibrance = 0.04f, blacks = -0.10f
            )
        )
    )
}
