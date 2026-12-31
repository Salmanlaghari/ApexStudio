package com.apexstudio.app.data.magic

import kotlinx.serialization.Serializable

/**
 * Persistent configuration for Magic Studio's GPU enhancement pipeline:
 *  - Filmic HDR tone mapping (shadow lift, highlight recovery, dynamic range)
 *  - Edge-preserving pixel-to-pixel cleaning (5-tap cross bilateral denoise)
 *  - Luminance-weighted HD unsharp mask sharpening & micro-contrast clarity
 *  - Premium color grading balance (vibrance, warmth, subtle RGB grade tint)
 *  - Target export smoothness FPS (30 / 60 / 90 / 120 fps, subject to device encoder support)
 */
@Serializable
data class MagicEnhanceConfig(
    val enabled: Boolean = false,
    val presetId: String = "off",
    val hdrStrength: Float = 0f,
    val pixelClean: Float = 0f,
    val sharpness: Float = 0f,
    val clarity: Float = 0f,
    val vibrance: Float = 0f,
    val shadowLift: Float = 0f,
    val highlightRecover: Float = 0f,
    val warmth: Float = 0f,
    val gradeTintR: Float = 1f,
    val gradeTintG: Float = 1f,
    val gradeTintB: Float = 1f,
    val targetFps: Int = 60,
    val motionClarity: Boolean = false
) {
    val isActive: Boolean
        get() = enabled && (
            hdrStrength > 0.001f ||
                pixelClean > 0.001f ||
                sharpness > 0.001f ||
                clarity > 0.001f ||
                vibrance > 0.001f ||
                shadowLift > 0.001f ||
                highlightRecover > 0.001f ||
                kotlin.math.abs(warmth) > 0.001f ||
                motionClarity ||
                kotlin.math.abs(gradeTintR - 1f) > 0.001f ||
                kotlin.math.abs(gradeTintG - 1f) > 0.001f ||
                kotlin.math.abs(gradeTintB - 1f) > 0.001f
            )

    fun sanitized(): MagicEnhanceConfig {
        fun unit(v: Float): Float = if (v.isFinite()) v.coerceIn(0f, 1f) else 0f
        fun signed(v: Float): Float = if (v.isFinite()) v.coerceIn(-1f, 1f) else 0f
        fun tint(v: Float): Float = if (v.isFinite()) v.coerceIn(0.75f, 1.25f) else 1f
        val safeFps = if (targetFps in MagicEnhanceCatalog.SUPPORTED_FPS) targetFps else 60
        return copy(
            hdrStrength = unit(hdrStrength),
            pixelClean = unit(pixelClean),
            sharpness = unit(sharpness),
            clarity = unit(clarity),
            vibrance = unit(vibrance),
            shadowLift = unit(shadowLift),
            highlightRecover = unit(highlightRecover),
            warmth = signed(warmth),
            gradeTintR = tint(gradeTintR),
            gradeTintG = tint(gradeTintG),
            gradeTintB = tint(gradeTintB),
            targetFps = safeFps
        )
    }
}

data class MagicPreset(
    val id: String,
    val name: String,
    val tag: String,
    val subtitle: String,
    val swatchStartArgb: Long,
    val swatchEndArgb: Long,
    val config: MagicEnhanceConfig
)

/**
 * Curated catalog of 14 premium Magic Studio looks combining real HDR tone
 * mapping, pixel-to-pixel bilateral denoising, HD edge sharpening, and filmic
 * color grades.
 */
object MagicEnhanceCatalog {

    val SUPPORTED_FPS: List<Int> = listOf(30, 60, 90, 120)

    val presets: List<MagicPreset> = listOf(
        MagicPreset(
            id = "real_hdr_pro",
            name = "Real HDR Pro",
            tag = "HDR",
            subtitle = "Filmic dynamic range & clean detail",
            swatchStartArgb = 0xFF00E5FF,
            swatchEndArgb = 0xFF2563EB,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "real_hdr_pro",
                hdrStrength = 0.72f,
                pixelClean = 0.42f,
                sharpness = 0.50f,
                clarity = 0.44f,
                vibrance = 0.36f,
                shadowLift = 0.32f,
                highlightRecover = 0.48f,
                warmth = 0.04f,
                gradeTintR = 1.02f,
                gradeTintG = 1.01f,
                gradeTintB = 1.02f,
                targetFps = 60,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "crystal_clean_4k",
            name = "4K Crystal Clean",
            tag = "CLEAN",
            subtitle = "Pixel-to-pixel denoise + crisp edges",
            swatchStartArgb = 0xFF38BDF8,
            swatchEndArgb = 0xFF0F766E,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "crystal_clean_4k",
                hdrStrength = 0.38f,
                pixelClean = 0.78f,
                sharpness = 0.68f,
                clarity = 0.52f,
                vibrance = 0.18f,
                shadowLift = 0.18f,
                highlightRecover = 0.25f,
                warmth = -0.02f,
                targetFps = 60,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "vivid_120hz_crisp",
            name = "Vivid 120Hz Crisp",
            tag = "120FPS",
            subtitle = "Punchy clarity for high-fps motion",
            swatchStartArgb = 0xFF06B6D4,
            swatchEndArgb = 0xFF8B5CF6,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "vivid_120hz_crisp",
                hdrStrength = 0.62f,
                pixelClean = 0.48f,
                sharpness = 0.74f,
                clarity = 0.60f,
                vibrance = 0.46f,
                shadowLift = 0.22f,
                highlightRecover = 0.36f,
                warmth = 0.0f,
                gradeTintR = 1.01f,
                gradeTintG = 1.02f,
                gradeTintB = 1.05f,
                targetFps = 120,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "cinema_teal_gold",
            name = "Cinema Teal & Gold",
            tag = "PRO",
            subtitle = "Blockbuster contrast & warm highlights",
            swatchStartArgb = 0xFF0E7490,
            swatchEndArgb = 0xFFD97706,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "cinema_teal_gold",
                hdrStrength = 0.65f,
                pixelClean = 0.36f,
                sharpness = 0.42f,
                clarity = 0.54f,
                vibrance = 0.28f,
                shadowLift = 0.14f,
                highlightRecover = 0.52f,
                warmth = 0.18f,
                gradeTintR = 1.06f,
                gradeTintG = 1.00f,
                gradeTintB = 0.94f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "velvet_skin_hdr",
            name = "Velvet Skin HDR",
            tag = "SKIN",
            subtitle = "Soft denoise with protected skin tones",
            swatchStartArgb = 0xFFFDA4AF,
            swatchEndArgb = 0xFFFB923C,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "velvet_skin_hdr",
                hdrStrength = 0.46f,
                pixelClean = 0.66f,
                sharpness = 0.28f,
                clarity = 0.20f,
                vibrance = 0.22f,
                shadowLift = 0.34f,
                highlightRecover = 0.38f,
                warmth = 0.14f,
                gradeTintR = 1.05f,
                gradeTintG = 1.01f,
                gradeTintB = 0.98f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "night_denoise_clear",
            name = "Night Denoise Clear",
            tag = "LOW-LIGHT",
            subtitle = "Clean grain & lift dark shadows",
            swatchStartArgb = 0xFF1E3A8A,
            swatchEndArgb = 0xFF6366F1,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "night_denoise_clear",
                hdrStrength = 0.58f,
                pixelClean = 0.88f,
                sharpness = 0.45f,
                clarity = 0.36f,
                vibrance = 0.26f,
                shadowLift = 0.56f,
                highlightRecover = 0.44f,
                warmth = -0.06f,
                gradeTintR = 0.98f,
                gradeTintG = 1.00f,
                gradeTintB = 1.05f,
                targetFps = 60,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "natural_dslr",
            name = "Natural DSLR",
            tag = "TRUE",
            subtitle = "Balanced realistic camera look",
            swatchStartArgb = 0xFF64748B,
            swatchEndArgb = 0xFF22C55E,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "natural_dslr",
                hdrStrength = 0.34f,
                pixelClean = 0.30f,
                sharpness = 0.38f,
                clarity = 0.28f,
                vibrance = 0.16f,
                shadowLift = 0.20f,
                highlightRecover = 0.30f,
                warmth = 0.03f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "documentary_contrast",
            name = "Documentary Grit",
            tag = "FILM",
            subtitle = "Deep micro-contrast & crisp texture",
            swatchStartArgb = 0xFF334155,
            swatchEndArgb = 0xFF94A3B8,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "documentary_contrast",
                hdrStrength = 0.54f,
                pixelClean = 0.22f,
                sharpness = 0.62f,
                clarity = 0.72f,
                vibrance = 0.08f,
                shadowLift = 0.12f,
                highlightRecover = 0.55f,
                warmth = -0.05f,
                gradeTintR = 0.99f,
                gradeTintG = 1.00f,
                gradeTintB = 1.02f,
                targetFps = 30,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "dreamy_soft_hdr",
            name = "Dreamy Soft HDR",
            tag = "GLOW",
            subtitle = "Silky highlights & luminous warmth",
            swatchStartArgb = 0xFFC084FC,
            swatchEndArgb = 0xFFF472B6,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "dreamy_soft_hdr",
                hdrStrength = 0.50f,
                pixelClean = 0.60f,
                sharpness = 0.20f,
                clarity = 0.14f,
                vibrance = 0.30f,
                shadowLift = 0.40f,
                highlightRecover = 0.28f,
                warmth = 0.20f,
                gradeTintR = 1.05f,
                gradeTintG = 1.00f,
                gradeTintB = 1.04f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "sunset_amber",
            name = "Sunset Amber",
            tag = "WARM",
            subtitle = "Golden hour glow with sky recovery",
            swatchStartArgb = 0xFFEA580C,
            swatchEndArgb = 0xFFFACC15,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "sunset_amber",
                hdrStrength = 0.68f,
                pixelClean = 0.34f,
                sharpness = 0.42f,
                clarity = 0.38f,
                vibrance = 0.42f,
                shadowLift = 0.26f,
                highlightRecover = 0.62f,
                warmth = 0.36f,
                gradeTintR = 1.08f,
                gradeTintG = 1.01f,
                gradeTintB = 0.90f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "arctic_sharp",
            name = "Arctic Sharp",
            tag = "COOL",
            subtitle = "Crisp cool clarity & high micro-detail",
            swatchStartArgb = 0xFF0EA5E9,
            swatchEndArgb = 0xFFBAE6FD,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "arctic_sharp",
                hdrStrength = 0.56f,
                pixelClean = 0.52f,
                sharpness = 0.72f,
                clarity = 0.58f,
                vibrance = 0.22f,
                shadowLift = 0.24f,
                highlightRecover = 0.42f,
                warmth = -0.30f,
                gradeTintR = 0.94f,
                gradeTintG = 1.01f,
                gradeTintB = 1.09f,
                targetFps = 120,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "obsidian_grade",
            name = "Obsidian Grade",
            tag = "DARK",
            subtitle = "Inky blacks & luxury metallic pop",
            swatchStartArgb = 0xFF0F172A,
            swatchEndArgb = 0xFF475569,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "obsidian_grade",
                hdrStrength = 0.64f,
                pixelClean = 0.50f,
                sharpness = 0.60f,
                clarity = 0.66f,
                vibrance = 0.14f,
                shadowLift = 0.08f,
                highlightRecover = 0.46f,
                warmth = -0.08f,
                gradeTintR = 0.99f,
                gradeTintG = 1.00f,
                gradeTintB = 1.03f,
                targetFps = 60,
                motionClarity = true
            )
        ),
        MagicPreset(
            id = "emerald_film",
            name = "Emerald Film",
            tag = "GRADE",
            subtitle = "Lush greens with rich cinema tone",
            swatchStartArgb = 0xFF059669,
            swatchEndArgb = 0xFF10B981,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "emerald_film",
                hdrStrength = 0.52f,
                pixelClean = 0.40f,
                sharpness = 0.46f,
                clarity = 0.42f,
                vibrance = 0.34f,
                shadowLift = 0.28f,
                highlightRecover = 0.40f,
                warmth = -0.04f,
                gradeTintR = 0.96f,
                gradeTintG = 1.05f,
                gradeTintB = 0.98f,
                targetFps = 60,
                motionClarity = false
            )
        ),
        MagicPreset(
            id = "golden_portrait",
            name = "Golden Portrait",
            tag = "HD+",
            subtitle = "Radiant portraits & clean backgrounds",
            swatchStartArgb = 0xFFF59E0B,
            swatchEndArgb = 0xFFEC4899,
            config = MagicEnhanceConfig(
                enabled = true,
                presetId = "golden_portrait",
                hdrStrength = 0.48f,
                pixelClean = 0.64f,
                sharpness = 0.36f,
                clarity = 0.26f,
                vibrance = 0.32f,
                shadowLift = 0.38f,
                highlightRecover = 0.36f,
                warmth = 0.22f,
                gradeTintR = 1.06f,
                gradeTintG = 1.02f,
                gradeTintB = 0.96f,
                targetFps = 60,
                motionClarity = false
            )
        )
    )

    fun byId(id: String?): MagicPreset? = presets.firstOrNull { it.id == id }

    /**
     * The grade parameters exported for a clip are exactly the sanitized
     * preview config: the live preview reads [config] per frame via
     * [liveMagicGlEffect] and export resolves the same [MagicEnhanceConfig]
     * fields, so preview params == export params by construction.
     *
     * Returns a sanitized copy safe to persist and to hand to the export
     * pipeline. Cancel/dismiss without Apply must leave this untouched.
     */
    fun magicExportParams(config: MagicEnhanceConfig): MagicEnhanceConfig =
        config.sanitized()
}
