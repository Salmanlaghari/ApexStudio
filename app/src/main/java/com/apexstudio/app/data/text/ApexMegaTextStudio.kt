package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import java.util.Locale

/**
 * Sections powering the Mega Text Studio library.
 */
enum class MegaTextSection(val id: String, val label: String) {
    MOVING("moving", "Moving"),
    TEMPLATES("templates", "Templates"),
    COLOURFUL("colourful", "Colourful"),
    SHAPES("shapes", "Shapes"),
    SMOOTH("smooth", "Smooth"),
    CREATOR_PRO("creator_pro", "Creator Pro")
}

/**
 * One real, renderer-backed text preset. Every visual property and animation ID
 * maps directly onto [TextOverlay], rendered identically by [TextSpriteRenderer]
 * and [TextAnimEngine] (preview == export).
 */
data class MegaTextPreset(
    val id: String,
    val name: String,
    val section: MegaTextSection,
    val group: String,
    val sampleText: String? = null,
    val colorArgb: Long = 0xFFFFFFFFL,
    val bgArgb: Long? = null,
    val bgPaddingScale: Float = 1.0f,
    val bgCornerRadiusScale: Float = 0.0f,
    val bgOpacity: Float = 0.0f,
    val strokeColorArgb: Long? = null,
    val strokeWidthScale: Float = 1.0f,
    val shadowColorArgb: Long? = null,
    val shadowDistanceScale: Float = 0.8f,
    val shadowBlurScale: Float = 1.0f,
    val shadowOpacity: Float = 0.65f,
    val glowColorArgb: Long? = null,
    val glowBlurScale: Float = 1.0f,
    val fontFamily: String = "inter",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val sizeScale: Float = 1.0f,
    val textAlign: String = "CENTER",
    val letterSpacingEm: Float = 0.0f,
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val animationType: String = "NONE",
    val animationDurationMs: Long = 800L
) {
    /**
     * Applies visual style and motion to [overlay] without overwriting the user's
     * words, timing, position, scale, rotation, mask, or keyframes.
     */
    fun applyTo(overlay: TextOverlay): TextOverlay = overlay.copy(
        presetId = id,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        bgPaddingScale = bgPaddingScale,
        bgCornerRadiusScale = bgCornerRadiusScale,
        bgOpacity = bgOpacity,
        strokeColorArgb = strokeColorArgb,
        strokeWidthScale = strokeWidthScale,
        shadowColorArgb = shadowColorArgb,
        shadowDistanceScale = shadowDistanceScale,
        shadowBlurScale = shadowBlurScale,
        shadowOpacity = shadowOpacity,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale,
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
 * ApexMegaTextStudio — 816 unique, real, renderer-backed text presets:
 * - Moving:      200 (10 bold creator styles × 20 TextAnimEngine motions)
 * - Templates:   208 (13 creator template archetypes × 16 styles/motions)
 * - Colourful:   120 (12 vivid gradient palettes × 10 typography/motion looks)
 * - Shapes:      120 (12 background/pill/glass/frame geometries × 10 colorways)
 * - Smooth:      120 (12 silky editorial styles × 10 calm long-ease motions)
 * - Creator Pro:  48 (curated Reels/Podcast hooks, Urdu/RTL-friendly & Cinema lower-thirds)
 */
object ApexMegaTextStudio {

    private data class Motion(val id: String, val label: String, val durationMs: Long)
    private data class StyleLook(
        val id: String,
        val name: String,
        val font: String,
        val bold: Boolean = true,
        val italic: Boolean = false,
        val color: Long = 0xFFFFFFFFL,
        val stroke: Long? = null,
        val strokeW: Float = 0.9f,
        val shadow: Long? = 0xFF000000L,
        val glow: Long? = null,
        val glowBlur: Float = 1.2f,
        val gradStart: Long? = null,
        val gradEnd: Long? = null,
        val spacing: Float = 0.02f,
        val size: Float = 1.0f,
        val align: String = "CENTER"
    )
    private data class ShapeGeom(
        val id: String,
        val name: String,
        val padding: Float,
        val radius: Float,
        val opacity: Float,
        val align: String = "CENTER"
    )
    private data class Colorway(
        val id: String,
        val name: String,
        val fg: Long,
        val bg: Long,
        val stroke: Long? = null,
        val glow: Long? = null
    )
    private data class GradientPal(
        val id: String,
        val name: String,
        val start: Long,
        val end: Long,
        val stroke: Long,
        val glow: Long
    )
    private data class TemplateArchetype(
        val id: String,
        val name: String,
        val sample: String,
        val font: String,
        val bold: Boolean,
        val italic: Boolean,
        val size: Float,
        val align: String,
        val spacing: Float
    )

    private val all20Motions = listOf(
        Motion("FADE_IN", "Fade In", 650L),
        Motion("SLIDE_UP", "Slide Up", 750L),
        Motion("SLIDE_DOWN", "Slide Down", 750L),
        Motion("SLIDE_LEFT", "Slide Left", 750L),
        Motion("SLIDE_RIGHT", "Slide Right", 750L),
        Motion("TYPEWRITER", "Typewriter", 1100L),
        Motion("POP_SPRING", "Spring Pop", 700L),
        Motion("BLUR_IN", "Focus Blur", 800L),
        Motion("SLIDE_BOUNCE", "Bounce Rise", 850L),
        Motion("PULSE", "Beat Pulse", 800L),
        Motion("BOUNCE", "Hop Bounce", 800L),
        Motion("GLITCH_IN", "Glitch In", 750L),
        Motion("WAVE_IN", "Wave In", 900L),
        Motion("SPIN_IN", "Spin In", 850L),
        Motion("DROP_IN", "Drop In", 750L),
        Motion("ZOOM_IN", "Zoom In", 700L),
        Motion("3D_FLIP_X", "3D Flip X", 900L),
        Motion("3D_ROTATE_Y", "3D Spin Y", 900L),
        Motion("3D_DEPTH_WARP", "3D Depth", 950L),
        Motion("3D_SWING", "3D Swing", 900L)
    )

    private val smooth10Motions = listOf(
        Motion("FADE_IN", "Velvet Fade", 1150L),
        Motion("BLUR_IN", "Soft Defocus", 1250L),
        Motion("SLIDE_UP", "Glide Up", 1100L),
        Motion("SLIDE_DOWN", "Drift Down", 1100L),
        Motion("SLIDE_LEFT", "Calm Left", 1050L),
        Motion("SLIDE_RIGHT", "Calm Right", 1050L),
        Motion("TYPEWRITER", "Gentle Type", 1500L),
        Motion("WAVE_IN", "Silk Wave", 1300L),
        Motion("3D_SWING", "Slow Swing", 1350L),
        Motion("ZOOM_IN", "Airy Zoom", 1200L)
    )

    // ----------------------------------------------------------------- 1. MOVING (200)
    private val movingStyles = listOf(
        StyleLook("crisp", "Crisp White", "inter", color = 0xFFFFFFFFL),
        StyleLook("viral", "Viral Yellow", "archivoblack", color = 0xFFFFE600L, stroke = 0xFF000000L, strokeW = 1.2f, size = 1.08f),
        StyleLook("cyber", "Cyber Cyan", "orbitron", color = 0xFFE8FBFFL, stroke = 0xFF063849L, glow = 0xFF00E5FFL, glowBlur = 1.5f, spacing = 0.06f),
        StyleLook("fire", "Fire Pop", "bungee", color = 0xFFFFF3C4L, stroke = 0xFF4A1800L, gradStart = 0xFFFFD166L, gradEnd = 0xFFFF4500L),
        StyleLook("neon_pink", "Neon Pink", "orbitron", color = 0xFFFFE4F2L, stroke = 0xFF4A042EL, glow = 0xFFFF2E93L, glowBlur = 1.6f, spacing = 0.05f),
        StyleLook("emerald", "Emerald", "russoone", color = 0xFFE6FFF5L, stroke = 0xFF023D2EL, glow = 0xFF10B981L, glowBlur = 1.4f),
        StyleLook("gold", "Cinema Gold", "cinzel", color = 0xFFFFE082L, gradStart = 0xFFFFF3C4L, gradEnd = 0xFFD4A017L, spacing = 0.12f),
        StyleLook("cobalt", "Cobalt", "anton", color = 0xFFFFFFFFL, stroke = 0xFF0F172AL, gradStart = 0xFF60A5FAL, gradEnd = 0xFF2563EBL, spacing = 0.04f),
        StyleLook("royal", "Royal", "montserrat", color = 0xFFF3E5F5L, stroke = 0xFF311B92L, glow = 0xFF8B5CF6L, glowBlur = 1.4f),
        StyleLook("lime", "Electric Lime", "russoone", color = 0xFFB9FF70L, stroke = 0xFF17310BL, glow = 0xFF4D9B18L, glowBlur = 1.3f, spacing = 0.05f)
    )

    val movingPresets: List<MegaTextPreset> by lazy {
        movingStyles.flatMap { s ->
            all20Motions.map { m ->
                MegaTextPreset(
                    id = "mega_mv_${s.id}_${m.id.lowercase(Locale.ROOT)}",
                    name = "${s.name} · ${m.label}",
                    section = MegaTextSection.MOVING,
                    group = m.label,
                    colorArgb = s.color,
                    strokeColorArgb = s.stroke,
                    strokeWidthScale = s.strokeW,
                    shadowColorArgb = s.shadow,
                    glowColorArgb = s.glow,
                    glowBlurScale = s.glowBlur,
                    fontFamily = s.font,
                    isBold = s.bold,
                    isItalic = s.italic,
                    sizeScale = s.size,
                    letterSpacingEm = s.spacing,
                    gradientStartArgb = s.gradStart,
                    gradientEndArgb = s.gradEnd,
                    animationType = m.id,
                    animationDurationMs = m.durationMs
                )
            }
        }
    }

    // ----------------------------------------------------------------- 2. TEMPLATES (208)
    private val templateArchetypes = listOf(
        TemplateArchetype("title", "Title", "MAIN TITLE", "archivoblack", true, false, 1.18f, "CENTER", 0.03f),
        TemplateArchetype("reels_hook", "Reels Hook", "WATCH TILL END", "anton", true, false, 1.15f, "CENTER", 0.04f),
        TemplateArchetype("podcast", "Podcast", "KEY POINT", "montserrat", true, false, 1.02f, "CENTER", 0.02f),
        TemplateArchetype("vlog_intro", "Vlog Intro", "DAY IN MY LIFE", "fredoka", true, false, 1.10f, "CENTER", 0.02f),
        TemplateArchetype("lower_third", "Lower Third", "Speaker Name", "inter", true, false, 0.92f, "LEFT", 0.01f),
        TemplateArchetype("quote", "Quote", "Words that stay", "playfairdisplay", false, true, 1.06f, "CENTER", 0.03f),
        TemplateArchetype("news", "News Bar", "BREAKING UPDATE", "russoone", true, false, 0.96f, "LEFT", 0.04f),
        TemplateArchetype("subtitle", "Subtitle", "Clean caption line", "inter", true, false, 0.90f, "CENTER", 0.0f),
        TemplateArchetype("poetry", "Poetry", "Dil ki baat", "playfairdisplay", false, true, 1.08f, "CENTER", 0.04f),
        TemplateArchetype("countdown", "Countdown", "TOP 5 MOMENTS", "bungee", true, false, 1.16f, "CENTER", 0.03f),
        TemplateArchetype("outro", "Outro CTA", "FOLLOW FOR MORE", "montserrat", true, false, 1.00f, "CENTER", 0.06f),
        TemplateArchetype("review", "Review", "HONEST RATING 10/10", "worksans", true, false, 0.98f, "CENTER", 0.02f),
        TemplateArchetype("chapter", "Chapter", "CHAPTER 01", "cinzel", true, false, 1.05f, "CENTER", 0.16f)
    )

    private val templateThemes = listOf(
        Colorway("white", "Clean White", 0xFFFFFFFFL, 0x00000000L, null, null),
        Colorway("yellow", "Bold Yellow", 0xFFFFE600L, 0x00000000L, 0xFF000000L, null),
        Colorway("dark_glass", "Dark Glass", 0xFFFFFFFFL, 0xFF0B1220L, null, null),
        Colorway("frost", "Frost Tag", 0xFF0F172AL, 0xFFFFFFFFL, null, null),
        Colorway("crimson", "Crimson Bar", 0xFFFFFFFFL, 0xFFDC2626L, null, null),
        Colorway("cyan", "Neon Cyan", 0xFFE8FBFFL, 0x00000000L, 0xFF063849L, 0xFF00E5FFL),
        Colorway("gold", "Gold Trim", 0xFFFFE082L, 0xFF1A1205L, 0xFF5A3E0AL, null),
        Colorway("emerald", "Emerald", 0xFF042F2EL, 0xFF34D399L, null, null)
    )

    private val templateMotions = listOf(
        Motion("SLIDE_UP", "Rise", 750L),
        Motion("POP_SPRING", "Pop", 700L)
    )

    val templatePresets: List<MegaTextPreset> by lazy {
        templateArchetypes.flatMap { arch ->
            templateThemes.flatMap { theme ->
                val hasBg = (theme.bg ushr 24) != 0L
                templateMotions.map { motion ->
                    MegaTextPreset(
                        id = "mega_tpl_${arch.id}_${theme.id}_${motion.id.lowercase(Locale.ROOT)}",
                        name = "${arch.name} · ${theme.name} (${motion.label})",
                        section = MegaTextSection.TEMPLATES,
                        group = arch.name,
                        sampleText = arch.sample,
                        colorArgb = theme.fg,
                        bgArgb = if (hasBg) theme.bg else null,
                        bgPaddingScale = if (hasBg) 1.25f else 1.0f,
                        bgCornerRadiusScale = if (hasBg) 1.0f else 0.0f,
                        bgOpacity = if (hasBg) 0.78f else 0.0f,
                        strokeColorArgb = theme.stroke,
                        strokeWidthScale = 0.9f,
                        shadowColorArgb = 0xFF000000L,
                        glowColorArgb = theme.glow,
                        glowBlurScale = 1.3f,
                        fontFamily = arch.font,
                        isBold = arch.bold,
                        isItalic = arch.italic,
                        sizeScale = arch.size,
                        textAlign = arch.align,
                        letterSpacingEm = arch.spacing,
                        animationType = motion.id,
                        animationDurationMs = motion.durationMs
                    )
                }
            }
        }
    }

    // ----------------------------------------------------------------- 3. COLOURFUL (120)
    private val gradients12 = listOf(
        GradientPal("sunset", "Sunset", 0xFFFFD166L, 0xFFFF2E93L, 0xFF3D0C3CL, 0xFFFF2E93L),
        GradientPal("ocean", "Ocean", 0xFF00F5FFL, 0xFF2563EBL, 0xFF082F49L, 0xFF00E5FFL),
        GradientPal("aurora", "Aurora", 0xFF34D399L, 0xFF38BDF8L, 0xFF064E3BL, 0xFF10B981L),
        GradientPal("candy", "Candy", 0xFFF472B6L, 0xFFA78BFAL, 0xFF4C1D95L, 0xFFEC4899L),
        GradientPal("mango", "Mango", 0xFFFDE047L, 0xFFF97316L, 0xFF431407L, 0xFFF59E0BL),
        GradientPal("berry", "Berry", 0xFFFB7185L, 0xFF9333EAL, 0xFF3B0764L, 0xFFE11D48L),
        GradientPal("mint_sky", "Mint Sky", 0xFF6EE7B7L, 0xFF60A5FAL, 0xFF0F172AL, 0xFF2DD4BFL),
        GradientPal("gold_fire", "Gold Fire", 0xFFFEF08AL, 0xFFEF4444L, 0xFF450A0AL, 0xFFF97316L),
        GradientPal("electric", "Electric", 0xFF22D3EEL, 0xFFE879F9L, 0xFF2E1065L, 0xFFD946EFL),
        GradientPal("lime_pop", "Lime Pop", 0xFFBEF264L, 0xFF10B981L, 0xFF14532DL, 0xFF84CC16L),
        GradientPal("coral", "Coral", 0xFFFDA4AFL, 0xFFFB923CL, 0xFF450A0AL, 0xFFFB7185L),
        GradientPal("galaxy", "Galaxy", 0xFF818CF8L, 0xFFEC4899L, 0xFF1E1B4BL, 0xFF6366F1L)
    )

    private val colourfulFonts = listOf(
        Triple("bold", "Bold", "archivoblack"),
        Triple("neon", "Neon", "orbitron"),
        Triple("play", "Playful", "baloo2"),
        Triple("block", "Block", "bungee"),
        Triple("modern", "Modern", "montserrat"),
        Triple("sport", "Sport", "russoone"),
        Triple("impact", "Impact", "anton"),
        Triple("script", "Script", "caveat"),
        Triple("soft", "Soft", "fredoka"),
        Triple("clean", "Clean", "inter")
    )

    val colourfulPresets: List<MegaTextPreset> by lazy {
        gradients12.flatMap { g ->
            colourfulFonts.mapIndexed { idx, (fid, flabel, font) ->
                val motion = all20Motions[idx % all20Motions.size]
                MegaTextPreset(
                    id = "mega_clr_${g.id}_$fid",
                    name = "${g.name} · $flabel",
                    section = MegaTextSection.COLOURFUL,
                    group = g.name,
                    colorArgb = g.start,
                    gradientStartArgb = g.start,
                    gradientEndArgb = g.end,
                    strokeColorArgb = g.stroke,
                    strokeWidthScale = 0.8f,
                    shadowColorArgb = 0xFF000000L,
                    glowColorArgb = g.glow,
                    glowBlurScale = 1.25f,
                    fontFamily = font,
                    isBold = true,
                    sizeScale = 1.08f,
                    letterSpacingEm = 0.03f,
                    animationType = motion.id,
                    animationDurationMs = motion.durationMs
                )
            }
        }
    }

    // ----------------------------------------------------------------- 4. SHAPES (120)
    private val shapeGeometries = listOf(
        ShapeGeom("pill", "Rounded Pill", 1.25f, 2.2f, 0.95f),
        ShapeGeom("capsule", "Full Capsule", 1.45f, 3.0f, 0.95f),
        ShapeGeom("sharp", "Sharp Tag", 1.15f, 0.1f, 0.96f),
        ShapeGeom("card", "Soft Card", 1.35f, 0.8f, 0.92f),
        ShapeGeom("glass_dark", "Dark Glass", 1.30f, 1.3f, 0.52f),
        ShapeGeom("glass_soft", "Light Glass", 1.30f, 1.3f, 0.36f),
        ShapeGeom("ribbon", "Ribbon Strip", 1.50f, 0.3f, 0.90f, "LEFT"),
        ShapeGeom("compact", "Tight Label", 0.75f, 0.5f, 0.95f),
        ShapeGeom("badge", "Wide Badge", 1.65f, 1.1f, 0.92f),
        ShapeGeom("box", "Cinema Box", 1.20f, 0.25f, 0.78f),
        ShapeGeom("soft_pill", "Airy Pill", 1.55f, 2.4f, 0.68f),
        ShapeGeom("subtle_bar", "Subtle Bar", 1.10f, 0.6f, 0.45f)
    )

    private val shapeColorways = listOf(
        Colorway("obsidian", "Obsidian", 0xFFFFFFFFL, 0xFF0F172AL),
        Colorway("snow", "Snow", 0xFF0F172AL, 0xFFFFFFFFL),
        Colorway("yellow", "Viral Gold", 0xFF111827L, 0xFFFFE600L),
        Colorway("cyan", "Cyan", 0xFF042F2EL, 0xFF22D3EEL),
        Colorway("crimson", "Crimson", 0xFFFFFFFFL, 0xFFEF4444L),
        Colorway("emerald", "Emerald", 0xFF022C22L, 0xFF34D399L),
        Colorway("violet", "Violet", 0xFFFFFFFFL, 0xFF7C3AEDL),
        Colorway("pink", "Rose Pink", 0xFFFFFFFFL, 0xFFEC4899L),
        Colorway("amber", "Amber", 0xFF1F1300L, 0xFFF59E0BL),
        Colorway("cream", "Warm Cream", 0xFF1F2937L, 0xFFF7F1DEL)
    )

    val shapePresets: List<MegaTextPreset> by lazy {
        shapeGeometries.flatMap { g ->
            shapeColorways.map { c ->
                MegaTextPreset(
                    id = "mega_shp_${g.id}_${c.id}",
                    name = "${g.name} · ${c.name}",
                    section = MegaTextSection.SHAPES,
                    group = g.name,
                    colorArgb = c.fg,
                    bgArgb = c.bg,
                    bgPaddingScale = g.padding,
                    bgCornerRadiusScale = g.radius,
                    bgOpacity = g.opacity,
                    shadowColorArgb = 0xFF000000L,
                    shadowOpacity = 0.35f,
                    fontFamily = "montserrat",
                    isBold = true,
                    sizeScale = 1.0f,
                    textAlign = g.align,
                    letterSpacingEm = 0.02f,
                    animationType = "POP_SPRING",
                    animationDurationMs = 700L
                )
            }
        }
    }

    // ----------------------------------------------------------------- 5. SMOOTH (120)
    private val smoothStyles = listOf(
        StyleLook("pearl", "Pearl White", "inter", bold = false, color = 0xFFFFFFFFL, shadow = 0x88000000L, spacing = 0.02f),
        StyleLook("ivory", "Ivory Serif", "playfairdisplay", bold = false, italic = true, color = 0xFFFFF8E7L, shadow = 0x991A120BL, spacing = 0.04f),
        StyleLook("silver", "Silver Mist", "worksans", bold = false, color = 0xFFE2E8F0L, shadow = 0x88000000L, spacing = 0.14f),
        StyleLook("champagne", "Champagne", "cinzel", bold = false, color = 0xFFF7E7CEL, shadow = 0x991E140AL, spacing = 0.16f),
        StyleLook("blush", "Soft Blush", "playfairdisplay", bold = false, color = 0xFFFFE4E6L, shadow = 0x773B0A1AL, spacing = 0.03f),
        StyleLook("sky", "Sky Whisper", "inter", bold = false, color = 0xFFE0F2FEL, shadow = 0x77082F49L, spacing = 0.06f),
        StyleLook("sage", "Sage Calm", "worksans", bold = false, color = 0xFFECFDF5L, shadow = 0x77064E3BL, spacing = 0.05f),
        StyleLook("gold_soft", "Warm Gold", "cinzel", bold = true, color = 0xFFFFE082L, gradStart = 0xFFFFF3C4L, gradEnd = 0xFFD9A441L, spacing = 0.12f),
        StyleLook("script_calm", "Quiet Script", "caveat", bold = false, color = 0xFFFFFFFFL, shadow = 0x99000000L, spacing = 0.02f, size = 1.12f),
        StyleLook("editorial", "Editorial", "montserrat", bold = false, color = 0xFFF8FAFCL, shadow = 0x88000000L, spacing = 0.22f),
        StyleLook("dawn", "Dawn Glow", "montserrat", bold = true, color = 0xFFFFEDD5L, gradStart = 0xFFFFEDD5L, gradEnd = 0xFFFDBA74L, spacing = 0.04f),
        StyleLook("twilight", "Twilight", "inter", bold = false, color = 0xFFE0E7FFL, shadow = 0x881E1B4BL, spacing = 0.08f)
    )

    val smoothPresets: List<MegaTextPreset> by lazy {
        smoothStyles.flatMap { s ->
            smooth10Motions.map { m ->
                MegaTextPreset(
                    id = "mega_sm_${s.id}_${m.id.lowercase(Locale.ROOT)}",
                    name = "${s.name} · ${m.label}",
                    section = MegaTextSection.SMOOTH,
                    group = s.name,
                    colorArgb = s.color,
                    shadowColorArgb = s.shadow,
                    shadowOpacity = 0.45f,
                    shadowBlurScale = 1.2f,
                    fontFamily = s.font,
                    isBold = s.bold,
                    isItalic = s.italic,
                    sizeScale = s.size,
                    letterSpacingEm = s.spacing,
                    gradientStartArgb = s.gradStart,
                    gradientEndArgb = s.gradEnd,
                    animationType = m.id,
                    animationDurationMs = m.durationMs
                )
            }
        }
    }

    // ----------------------------------------------------------------- 6. CREATOR PRO EXTRAS (48)
    private val creatorProGroups = listOf(
        Triple("Reels Hook", "archivoblack", listOf("STOP SCROLLING", "WAIT FOR IT", "SECRET TIP", "PART 01")),
        Triple("Podcast Caption", "inter", listOf("Listen closely", "Here is why", "Real talk", "One habit")),
        Triple("Urdu & Poetry", "playfairdisplay", listOf("Dil ki awaaz", "Khamoshi", "Yaadein", "Sukoon")),
        Triple("Cinema Lower-3rd", "montserrat", listOf("KARACHI · 2026", "DIRECTOR CUT", "EPISODE 04", "LIVE SESSION"))
    )

    private val creatorProColors = listOf(
        Colorway("pure", "Pure", 0xFFFFFFFFL, 0x00000000L, null, null),
        Colorway("gold", "Gold", 0xFFFFE600L, 0x00000000L, 0xFF000000L, null),
        Colorway("glass", "Glass", 0xFFFFFFFFL, 0xFF0B1220L, null, null)
    )

    val creatorProPresets: List<MegaTextPreset> by lazy {
        creatorProGroups.flatMap { (group, font, samples) ->
            samples.flatMapIndexed { sIdx, sample ->
                creatorProColors.map { c ->
                    val hasBg = (c.bg ushr 24) != 0L
                    val motion = smooth10Motions[sIdx % smooth10Motions.size]
                    val gid = group.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "_")
                    MegaTextPreset(
                        id = "mega_pro_${gid}_${sIdx}_${c.id}",
                        name = "$group · ${c.name} #${sIdx + 1}",
                        section = MegaTextSection.CREATOR_PRO,
                        group = group,
                        sampleText = sample,
                        colorArgb = c.fg,
                        bgArgb = if (hasBg) c.bg else null,
                        bgPaddingScale = if (hasBg) 1.2f else 1.0f,
                        bgCornerRadiusScale = if (hasBg) 1.2f else 0.0f,
                        bgOpacity = if (hasBg) 0.58f else 0.0f,
                        strokeColorArgb = c.stroke,
                        strokeWidthScale = 1.0f,
                        shadowColorArgb = 0xFF000000L,
                        fontFamily = font,
                        isBold = group != "Urdu & Poetry",
                        isItalic = group == "Urdu & Poetry",
                        textAlign = if (group == "Cinema Lower-3rd") "LEFT" else "CENTER",
                        letterSpacingEm = if (group == "Cinema Lower-3rd") 0.14f else 0.02f,
                        animationType = motion.id,
                        animationDurationMs = motion.durationMs
                    )
                }
            }
        }
    }

    /** Master list: 816 unique real presets across all 6 sections. */
    val all: List<MegaTextPreset> by lazy {
        movingPresets + templatePresets + colourfulPresets + shapePresets + smoothPresets + creatorProPresets
    }

    val totalCount: Int get() = all.size

    fun bySection(section: MegaTextSection): List<MegaTextPreset> = when (section) {
        MegaTextSection.MOVING -> movingPresets
        MegaTextSection.TEMPLATES -> templatePresets
        MegaTextSection.COLOURFUL -> colourfulPresets
        MegaTextSection.SHAPES -> shapePresets
        MegaTextSection.SMOOTH -> smoothPresets
        MegaTextSection.CREATOR_PRO -> creatorProPresets
    }

    fun countsBySection(): Map<MegaTextSection, Int> = MegaTextSection.entries.associateWith { bySection(it).size }

    fun find(id: String?): MegaTextPreset? {
        if (id.isNullOrBlank()) return null
        val key = id.trim().lowercase(Locale.ROOT)
        return all.firstOrNull { it.id == key }
    }

    fun search(query: String, section: MegaTextSection? = null): List<MegaTextPreset> {
        val pool = if (section == null) all else bySection(section)
        val tokens = query.trim().lowercase(Locale.ROOT).split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return pool
        return pool.filter { p ->
            val haystack = "${p.name} ${p.section.label} ${p.group} ${p.animationType} ${p.sampleText.orEmpty()}".lowercase(Locale.ROOT)
            tokens.all { it in haystack }
        }
    }
}
