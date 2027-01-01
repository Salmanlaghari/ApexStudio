package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import java.util.Locale

/**
 * CapCut-style HD Text Style + Motion preset.
 * Every visual field and animation ID is directly backed by [TextSpriteRenderer]
 * and [TextAnimEngine], so live preview and export render identically.
 */
data class CapCutTextMotionPreset(
    val id: String,
    val name: String,
    val designName: String,
    val motionName: String,
    val category: String,
    val colorArgb: Long,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val shadowColorArgb: Long? = null,
    val fontFamily: String = "inter",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val sizeScale: Float = 1f,
    val textAlign: String = "CENTER",
    val letterSpacingEm: Float = 0f,
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val animationType: String,
    val animationDurationMs: Long
) {
    /** Applies style + motion while keeping the user's text, timing, position, scale and keyframes. */
    fun applyTo(overlay: TextOverlay): TextOverlay = overlay.copy(
        presetId = id,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        shadowColorArgb = shadowColorArgb,
        fontFamily = fontFamily,
        isBold = isBold,
        isItalic = isItalic,
        sizeScale = sizeScale,
        textAlign = textAlign,
        letterSpacingEm = letterSpacingEm,
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        animationType = animationType,
        animationDurationMs = animationDurationMs
    )
}

/**
 * 280 real HD Text Style + Animation combinations:
 * 14 curated CapCut-style designs × 20 [TextAnimEngine]-verified animations.
 * Uses only bundled OFL font families verified in [TextStyleGallery] and keeps
 * [TextDesignMotionPack] intact so existing 120-preset tests remain untouched.
 */
object CapCutTextMotionStudio {

    data class DesignSpec(
        val id: String,
        val name: String,
        val category: String,
        val colorArgb: Long,
        val bgArgb: Long? = null,
        val strokeColorArgb: Long? = null,
        val shadowColorArgb: Long? = null,
        val fontFamily: String = "inter",
        val isBold: Boolean = true,
        val isItalic: Boolean = false,
        val sizeScale: Float = 1f,
        val textAlign: String = "CENTER",
        val letterSpacingEm: Float = 0f,
        val gradientStartArgb: Long? = null,
        val gradientEndArgb: Long? = null
    )

    data class MotionSpec(
        val id: String,
        val label: String,
        val durationMs: Long
    )

    /** 20 real animation operations implemented in [TextAnimEngine]. */
    val motions: List<MotionSpec> = listOf(
        MotionSpec("FADE_IN", "Fade In", 650L),
        MotionSpec("SLIDE_UP", "Slide Up", 750L),
        MotionSpec("SLIDE_DOWN", "Slide Down", 750L),
        MotionSpec("SLIDE_LEFT", "Slide Left", 750L),
        MotionSpec("SLIDE_RIGHT", "Slide Right", 750L),
        MotionSpec("TYPEWRITER", "Typewriter", 1100L),
        MotionSpec("POP_SPRING", "Spring Pop", 700L),
        MotionSpec("BLUR_IN", "Focus Blur", 800L),
        MotionSpec("SLIDE_BOUNCE", "Bounce Rise", 850L),
        MotionSpec("PULSE", "Beat Pulse", 800L),
        MotionSpec("BOUNCE", "Hop Bounce", 800L),
        MotionSpec("GLITCH_IN", "Glitch In", 750L),
        MotionSpec("WAVE_IN", "Wave In", 900L),
        MotionSpec("SPIN_IN", "Spin In", 850L),
        MotionSpec("DROP_IN", "Drop In", 750L),
        MotionSpec("ZOOM_IN", "Zoom In", 700L),
        MotionSpec("3D_FLIP_X", "3D Flip X", 900L),
        MotionSpec("3D_ROTATE_Y", "3D Spin Y", 900L),
        MotionSpec("3D_DEPTH_WARP", "3D Depth", 950L),
        MotionSpec("3D_SWING", "3D Swing", 900L)
    )

    /** 14 premium creator-ready CapCut-inspired designs using bundled OFL fonts. */
    val designs: List<DesignSpec> = listOf(
        DesignSpec(
            id = "viral_yellow",
            name = "Viral Yellow",
            category = "CapCut",
            colorArgb = 0xFFFFE600L,
            strokeColorArgb = 0xFF000000L,
            shadowColorArgb = 0xCC000000L,
            fontFamily = "archivoblack",
            sizeScale = 1.12f,
            letterSpacingEm = 0.02f
        ),
        DesignSpec(
            id = "reels_clean",
            name = "Reels Clean",
            category = "CapCut",
            colorArgb = 0xFFFFFFFFL,
            shadowColorArgb = 0xAA000000L,
            fontFamily = "inter",
            sizeScale = 1.04f,
            letterSpacingEm = 0.01f
        ),
        DesignSpec(
            id = "cinema_gold",
            name = "Cinema Gold",
            category = "Cinema",
            colorArgb = 0xFFFFE082L,
            shadowColorArgb = 0xCC2B1B00L,
            fontFamily = "cinzel",
            sizeScale = 1.08f,
            letterSpacingEm = 0.14f,
            gradientStartArgb = 0xFFFFF3C4L,
            gradientEndArgb = 0xFFD4A017L
        ),
        DesignSpec(
            id = "cyber_pulse",
            name = "Cyber Pulse",
            category = "Neon",
            colorArgb = 0xFFFDE8FFL,
            strokeColorArgb = 0xFF2E0854L,
            shadowColorArgb = 0xFFFF2E93L,
            fontFamily = "orbitron",
            sizeScale = 1.06f,
            letterSpacingEm = 0.07f,
            gradientStartArgb = 0xFF00F5FFL,
            gradientEndArgb = 0xFFFF2E93L
        ),
        DesignSpec(
            id = "glass_dark",
            name = "Glass Dark",
            category = "Glass",
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0x990B1220L,
            fontFamily = "montserrat",
            sizeScale = 1.0f,
            letterSpacingEm = 0.02f
        ),
        DesignSpec(
            id = "frost_light",
            name = "Frost Light",
            category = "Glass",
            colorArgb = 0xFF0F172AL,
            bgArgb = 0xCCFFFFFFL,
            fontFamily = "montserrat",
            sizeScale = 1.0f,
            letterSpacingEm = 0.02f
        ),
        DesignSpec(
            id = "sunset_blaze",
            name = "Sunset Blaze",
            category = "CapCut",
            colorArgb = 0xFFFFF3C4L,
            strokeColorArgb = 0xFF4A1800L,
            shadowColorArgb = 0xAA000000L,
            fontFamily = "bungee",
            sizeScale = 1.08f,
            letterSpacingEm = 0.03f,
            gradientStartArgb = 0xFFFFD166L,
            gradientEndArgb = 0xFFFF5722L
        ),
        DesignSpec(
            id = "emerald_glow",
            name = "Emerald Glow",
            category = "Neon",
            colorArgb = 0xFFE6FFF5L,
            strokeColorArgb = 0xFF023D2EL,
            shadowColorArgb = 0xFF10B981L,
            fontFamily = "orbitron",
            sizeScale = 1.05f,
            letterSpacingEm = 0.06f
        ),
        DesignSpec(
            id = "cobalt_title",
            name = "Cobalt Title",
            category = "Title",
            colorArgb = 0xFFFFFFFFL,
            strokeColorArgb = 0xFF0F172AL,
            shadowColorArgb = 0xCC020617L,
            fontFamily = "russoone",
            sizeScale = 1.1f,
            letterSpacingEm = 0.04f,
            gradientStartArgb = 0xFF60A5FAL,
            gradientEndArgb = 0xFF2563EBL
        ),
        DesignSpec(
            id = "minimal_caps",
            name = "Minimal Caps",
            category = "Minimal",
            colorArgb = 0xFFF8FAFCL,
            shadowColorArgb = 0x88000000L,
            fontFamily = "worksans",
            isBold = false,
            sizeScale = 0.96f,
            letterSpacingEm = 0.2f
        ),
        DesignSpec(
            id = "doc_serif",
            name = "Documentary",
            category = "Cinema",
            colorArgb = 0xFFFFF8E7L,
            shadowColorArgb = 0xAA1A120BL,
            fontFamily = "playfairdisplay",
            isBold = false,
            isItalic = true,
            sizeScale = 1.04f,
            letterSpacingEm = 0.04f
        ),
        DesignSpec(
            id = "podcast_punch",
            name = "Podcast Punch",
            category = "CapCut",
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0xFFE11D48L,
            shadowColorArgb = 0xAA000000L,
            fontFamily = "archivoblack",
            sizeScale = 1.04f,
            letterSpacingEm = 0.02f
        ),
        DesignSpec(
            id = "gaming_neon",
            name = "Gaming Neon",
            category = "Gaming",
            colorArgb = 0xFFB9FF70L,
            strokeColorArgb = 0xFF17310BL,
            shadowColorArgb = 0xFF4D9B18L,
            fontFamily = "russoone",
            sizeScale = 1.1f,
            letterSpacingEm = 0.05f
        ),
        DesignSpec(
            id = "luxury_champagne",
            name = "Champagne",
            category = "Luxury",
            colorArgb = 0xFFF7E7CEL,
            shadowColorArgb = 0xBB1E140AL,
            fontFamily = "cinzel",
            isBold = false,
            sizeScale = 1.02f,
            letterSpacingEm = 0.16f
        )
    )

    val categories: List<String> by lazy {
        designs.map { it.category }.distinct()
    }

    val presets: List<CapCutTextMotionPreset> by lazy {
        designs.flatMap { design ->
            motions.map { motion ->
                CapCutTextMotionPreset(
                    id = "cc_${design.id}_${motion.id.lowercase(Locale.ROOT)}",
                    name = "${design.name} · ${motion.label}",
                    designName = design.name,
                    motionName = motion.label,
                    category = design.category,
                    colorArgb = design.colorArgb,
                    bgArgb = design.bgArgb,
                    strokeColorArgb = design.strokeColorArgb,
                    shadowColorArgb = design.shadowColorArgb,
                    fontFamily = design.fontFamily,
                    isBold = design.isBold,
                    isItalic = design.isItalic,
                    sizeScale = design.sizeScale,
                    textAlign = design.textAlign,
                    letterSpacingEm = design.letterSpacingEm,
                    gradientStartArgb = design.gradientStartArgb,
                    gradientEndArgb = design.gradientEndArgb,
                    animationType = motion.id,
                    animationDurationMs = motion.durationMs
                )
            }
        }
    }

    val totalCount: Int get() = presets.size

    fun find(id: String?): CapCutTextMotionPreset? {
        if (id.isNullOrBlank()) return null
        val key = id.trim().lowercase(Locale.ROOT)
        return presets.firstOrNull { it.id == key }
    }

    fun byCategory(category: String): List<CapCutTextMotionPreset> =
        presets.filter { it.category.equals(category.trim(), ignoreCase = true) }

    fun byMotion(motionId: String): List<CapCutTextMotionPreset> =
        presets.filter { it.animationType.equals(motionId.trim(), ignoreCase = true) }

    fun search(query: String): List<CapCutTextMotionPreset> {
        val tokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return presets
        return presets.filter { preset ->
            val haystack = "${preset.name} ${preset.category} ${preset.designName} ${preset.motionName} ${preset.animationType}".lowercase(Locale.ROOT)
            tokens.all { it in haystack }
        }
    }
}
