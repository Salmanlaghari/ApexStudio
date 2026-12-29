package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

/**
 * One curated CapCut-style text look: a FIXED combination of font,
 * stroke, shadow, glow, gradient and background-pill geometry that a
 * single tap applies. Process-only and deterministic — every field is
 * renderer-backed by [TextSpriteRenderer] (preview bitmap + export)
 * and the interactive Compose preview, via [TextStyleMath].
 */
data class TextStylePreset(
    val id: String,
    val name: String,
    val fontFamily: String,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val colorArgb: Long = 0xFFFFFFFFL,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val strokeWidthScale: Float = 1f,
    val shadowColorArgb: Long? = null,
    val shadowAngleDeg: Float = 45f,
    val shadowDistanceScale: Float = 1f,
    val shadowBlurScale: Float = 1f,
    val shadowOpacity: Float = 1f,
    val glowColorArgb: Long? = null,
    val glowBlurScale: Float = 1f,
    val bgPaddingScale: Float = 1f,
    val bgCornerRadiusScale: Float = 1f,
    val bgOpacity: Float = 1f,
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val letterSpacingEm: Float = 0f,
    val textAlign: String = "CENTER"
) {
    /**
     * Applies the whole look to [overlay]. Only visual style fields are
     * replaced (presetId records the style); the user's words, timing,
     * position, size, animation, keyframes, mask and caption/karaoke
     * identity all survive — exactly like CapCut's Styles tab.
     */
    fun applyTo(overlay: TextOverlay): TextOverlay = overlay.copy(
        presetId = id,
        colorArgb = colorArgb,
        bgArgb = bgArgb,
        strokeColorArgb = strokeColorArgb,
        shadowColorArgb = shadowColorArgb,
        fontFamily = fontFamily,
        isBold = isBold,
        isItalic = isItalic,
        textAlign = textAlign,
        letterSpacingEm = letterSpacingEm,
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        strokeWidthScale = strokeWidthScale,
        shadowAngleDeg = shadowAngleDeg,
        shadowDistanceScale = shadowDistanceScale,
        shadowBlurScale = shadowBlurScale,
        shadowOpacity = shadowOpacity,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale,
        bgPaddingScale = bgPaddingScale,
        bgCornerRadiusScale = bgCornerRadiusScale,
        bgOpacity = bgOpacity
    )
}

/**
 * The curated style gallery: 28 hand-designed fixed styles using only
 * bundled OFL font families (core registry keys + `fonts.json`
 * manifest keys). Unlike the combinatorial [TextPresetEngine], every
 * entry here is a distinct, deliberately designed look, and the panel
 * tiles render the same stroke/shadow/glow/pill the renderer bakes.
 */
object TextStyleGallery {

    val styles: List<TextStylePreset> = listOf(
        TextStylePreset(
            id = "style_plain", name = "Plain",
            fontFamily = "inter", isBold = false,
            colorArgb = 0xFFFFFFFFL,
            bgArgb = null, strokeColorArgb = null,
            shadowColorArgb = null, glowColorArgb = null,
            bgPaddingScale = 1f, bgCornerRadiusScale = 0f, bgOpacity = 0f
        ),
        TextStylePreset(
            id = "style_neon_glow", name = "Neon Glow",
            fontFamily = "orbitron",
            colorArgb = 0xFFE8FBFFL,
            strokeColorArgb = 0xFF063849L, strokeWidthScale = 1f,
            glowColorArgb = 0xFF00E5FFL, glowBlurScale = 1.6f,
            letterSpacingEm = 0.06f
        ),
        TextStylePreset(
            id = "style_retro_sunset", name = "Retro Sunset",
            fontFamily = "bungee",
            colorArgb = 0xFFFFD319L,
            gradientStartArgb = 0xFFFFD319L, gradientEndArgb = 0xFFFF2975L,
            shadowColorArgb = 0xFF3D0C5CL,
            shadowAngleDeg = 120f, shadowDistanceScale = 1.6f,
            shadowBlurScale = 1.2f, shadowOpacity = 0.8f,
            letterSpacingEm = 0.02f
        ),
        TextStylePreset(
            id = "style_sticker_pop", name = "Sticker Pop",
            fontFamily = "fredoka",
            colorArgb = 0xFF14213DL,
            bgArgb = 0xFFFFFFFFL, bgPaddingScale = 1.15f,
            bgCornerRadiusScale = 1.2f, bgOpacity = 1f,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 90f, shadowDistanceScale = 0.8f,
            shadowBlurScale = 0.8f, shadowOpacity = 0.35f
        ),
        TextStylePreset(
            id = "style_editorial", name = "Editorial",
            fontFamily = "playfairdisplay", isBold = false, isItalic = true,
            colorArgb = 0xFFF5EFE6L,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 90f, shadowDistanceScale = 0.6f,
            shadowBlurScale = 1f, shadowOpacity = 0.5f,
            letterSpacingEm = 0.12f, textAlign = "LEFT"
        ),
        TextStylePreset(
            id = "style_chrome", name = "Chrome",
            fontFamily = "montserrat",
            colorArgb = 0xFFFFFFFFL,
            gradientStartArgb = 0xFFFFFFFFL, gradientEndArgb = 0xFF8E9EABL,
            strokeColorArgb = 0xFF263238L, strokeWidthScale = 0.8f,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1f, shadowOpacity = 0.6f
        ),
        TextStylePreset(
            id = "style_bubble_candy", name = "Bubble Candy",
            fontFamily = "baloo2",
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0xFFFF5D8FL, bgPaddingScale = 1.8f,
            bgCornerRadiusScale = 3f, bgOpacity = 1f,
            shadowColorArgb = 0xFF7A1030L,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1f, shadowOpacity = 0.5f
        ),
        TextStylePreset(
            id = "style_horror_glow", name = "Horror Glow",
            fontFamily = "monoton", isBold = false,
            colorArgb = 0xFFFF2A2AL,
            bgArgb = 0xFF0A0A0AL, bgPaddingScale = 1.2f,
            bgCornerRadiusScale = 0.5f, bgOpacity = 0.85f,
            glowColorArgb = 0xFFFF0000L, glowBlurScale = 2f,
            letterSpacingEm = 0.04f
        ),
        TextStylePreset(
            id = "style_minimal_pill", name = "Minimal Pill",
            fontFamily = "inter", isBold = false,
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0xFF111111L, bgPaddingScale = 1.4f,
            bgCornerRadiusScale = 2f, bgOpacity = 0.75f
        ),
        TextStylePreset(
            id = "style_gold_luxury", name = "Gold Luxury",
            fontFamily = "cinzel",
            colorArgb = 0xFFF6E27AL,
            gradientStartArgb = 0xFFF6E27AL, gradientEndArgb = 0xFFB8860BL,
            shadowColorArgb = 0xFF2A1A00L,
            shadowAngleDeg = 60f, shadowDistanceScale = 1.2f,
            shadowBlurScale = 1f, shadowOpacity = 0.7f,
            letterSpacingEm = 0.08f
        ),
        TextStylePreset(
            id = "style_comic_pow", name = "Comic Pow",
            fontFamily = "archivoblack",
            colorArgb = 0xFFFFEB3BL,
            strokeColorArgb = 0xFF000000L, strokeWidthScale = 2.2f,
            shadowColorArgb = 0xFFD50000L,
            shadowAngleDeg = 45f, shadowDistanceScale = 2f,
            shadowBlurScale = 0.4f, shadowOpacity = 1f,
            letterSpacingEm = 0.01f
        ),
        TextStylePreset(
            id = "style_newsprint", name = "Newsprint",
            fontFamily = "zillazlab", isBold = false,
            colorArgb = 0xFF222222L,
            bgArgb = 0xFFF4F0E8L, bgPaddingScale = 1.3f,
            bgCornerRadiusScale = 0.3f, bgOpacity = 1f,
            textAlign = "LEFT"
        ),
        TextStylePreset(
            id = "style_vaporwave", name = "Vaporwave",
            fontFamily = "audiowide", isBold = false,
            colorArgb = 0xFF01CDFEL,
            gradientStartArgb = 0xFF01CDFEL, gradientEndArgb = 0xFFFF71CEL,
            glowColorArgb = 0xFFB967FFL, glowBlurScale = 1.2f,
            shadowColorArgb = 0xFF2B0F4CL,
            shadowAngleDeg = 135f, shadowDistanceScale = 1.4f,
            shadowBlurScale = 1f, shadowOpacity = 0.8f,
            letterSpacingEm = 0.03f
        ),
        TextStylePreset(
            id = "style_broadcast", name = "Broadcast",
            fontFamily = "worksans",
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0xFFC8102EL, bgPaddingScale = 1.5f,
            bgCornerRadiusScale = 0.4f, bgOpacity = 1f,
            textAlign = "LEFT", letterSpacingEm = 0.02f
        ),
        TextStylePreset(
            id = "style_handwritten", name = "Handwritten",
            fontFamily = "caveat",
            colorArgb = 0xFFFFF9C4L,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 60f, shadowDistanceScale = 1f,
            shadowBlurScale = 1.2f, shadowOpacity = 0.55f
        ),
        TextStylePreset(
            id = "style_ice_crystal", name = "Ice Crystal",
            fontFamily = "russoone", isBold = false,
            colorArgb = 0xFFE0F7FAL,
            strokeColorArgb = 0xFF01579BL, strokeWidthScale = 1.2f,
            glowColorArgb = 0xFF40C4FFL, glowBlurScale = 1f,
            shadowColorArgb = 0xFF00202BL,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1f, shadowOpacity = 0.6f
        ),
        TextStylePreset(
            id = "style_bold_outline", name = "Bold Outline",
            fontFamily = "anton", isBold = false,
            colorArgb = 0xFFFFFFFFL,
            strokeColorArgb = 0xFF000000L, strokeWidthScale = 3f,
            letterSpacingEm = 0.03f
        ),
        // ---- Mega Pack v1 additions (Beyond-Nova Phase 1): 8 originals ----
        TextStylePreset(
            id = "style_midnight_neon", name = "Midnight Neon",
            fontFamily = "audiowide",
            colorArgb = 0xFFBFF6FFL,
            strokeColorArgb = 0xFF02131AL, strokeWidthScale = 1.2f,
            glowColorArgb = 0xFF00B8D4L, glowBlurScale = 1.8f,
            letterSpacingEm = 0.05f
        ),
        TextStylePreset(
            id = "style_paper_cut", name = "Paper Cut",
            fontFamily = "caveat",
            colorArgb = 0xFF4E342EL,
            bgArgb = 0xFFFFF3E0L, bgPaddingScale = 1.4f,
            bgCornerRadiusScale = 0.5f, bgOpacity = 1f,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 75f, shadowDistanceScale = 0.7f,
            shadowBlurScale = 0.8f, shadowOpacity = 0.3f
        ),
        TextStylePreset(
            id = "style_brutalist", name = "Brutalist Block",
            fontFamily = "archivoblack", isBold = false,
            colorArgb = 0xFFFFFFFFL,
            strokeColorArgb = 0xFF111111L, strokeWidthScale = 1.6f,
            shadowColorArgb = 0xFF111111L,
            shadowAngleDeg = 135f, shadowDistanceScale = 2.2f,
            shadowBlurScale = 0f, shadowOpacity = 1f,
            letterSpacingEm = 0.01f
        ),
        TextStylePreset(
            id = "style_soft_serif", name = "Soft Serif",
            fontFamily = "zillazlab", isBold = false, isItalic = true,
            colorArgb = 0xFFF7EFE3L,
            shadowColorArgb = 0xFF2B2118L,
            shadowAngleDeg = 90f, shadowDistanceScale = 0.8f,
            shadowBlurScale = 1.4f, shadowOpacity = 0.45f,
            letterSpacingEm = 0.08f
        ),
        TextStylePreset(
            id = "style_cyber_mono", name = "Cyber Mono",
            fontFamily = "monoton", isBold = false,
            colorArgb = 0xFFFFE3F3L,
            strokeColorArgb = 0xFF2A0A1EL, strokeWidthScale = 0.8f,
            glowColorArgb = 0xFFFF2E88L, glowBlurScale = 1.5f,
            letterSpacingEm = 0.1f
        ),
        TextStylePreset(
            id = "style_golden_script", name = "Golden Script",
            fontFamily = "caveat",
            colorArgb = 0xFFFFD54FL,
            gradientStartArgb = 0xFFFFECB3L, gradientEndArgb = 0xFFFF8F00L,
            shadowColorArgb = 0xFF3E2723L,
            shadowAngleDeg = 100f, shadowDistanceScale = 1.1f,
            shadowBlurScale = 1.1f, shadowOpacity = 0.65f
        ),
        TextStylePreset(
            id = "style_ice_block", name = "Ice Block",
            fontFamily = "russoone",
            colorArgb = 0xFFFFFFFFL,
            gradientStartArgb = 0xFFE1F5FEL, gradientEndArgb = 0xFF29B6F6L,
            strokeColorArgb = 0xFFFFFFFFL, strokeWidthScale = 0.7f,
            shadowColorArgb = 0xFF0D2B3EL,
            shadowAngleDeg = 90f, shadowDistanceScale = 1.2f,
            shadowBlurScale = 1f, shadowOpacity = 0.7f,
            letterSpacingEm = 0.04f
        ),
        TextStylePreset(
            id = "style_candy_bold", name = "Candy Bold",
            fontFamily = "baloo2",
            colorArgb = 0xFFFFFFFFL,
            bgArgb = 0xFFFF5C8AL, bgPaddingScale = 1.7f,
            bgCornerRadiusScale = 2.6f, bgOpacity = 1f,
            strokeColorArgb = 0xFF7A1030L, strokeWidthScale = 0.9f,
            shadowColorArgb = 0xFF4A0E20L,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1f, shadowOpacity = 0.5f
        ),
        TextStylePreset(
            id = "style_sunset_bold", name = "Sunset Bold",
            fontFamily = "archivoblack",
            colorArgb = 0xFFFFFFFFL,
            gradientStartArgb = 0xFFFFB300L, gradientEndArgb = 0xFFFF5722L,
            strokeColorArgb = 0xFF4E1000L, strokeWidthScale = 0.7f,
            shadowColorArgb = 0xFF000000L,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1f, shadowOpacity = 0.55f,
            letterSpacingEm = 0.03f
        ),
        TextStylePreset(
            id = "style_mint_fresh", name = "Mint Fresh",
            fontFamily = "fredoka",
            colorArgb = 0xFF0B3D2EL,
            bgArgb = 0xFFB9F6CAL, bgPaddingScale = 1.6f,
            bgCornerRadiusScale = 2.4f, bgOpacity = 1f,
            shadowColorArgb = 0xFF1B5E20L,
            shadowAngleDeg = 90f, shadowDistanceScale = 0.7f,
            shadowBlurScale = 0.9f, shadowOpacity = 0.4f
        ),
        TextStylePreset(
            id = "style_royal_velvet", name = "Royal Velvet",
            fontFamily = "cinzel",
            colorArgb = 0xFFF3E5F5L,
            strokeColorArgb = 0xFF311B92L, strokeWidthScale = 0.6f,
            glowColorArgb = 0xFF7C4DFFL, glowBlurScale = 1.4f,
            shadowColorArgb = 0xFF12002FL,
            shadowAngleDeg = 90f, shadowDistanceScale = 1f,
            shadowBlurScale = 1.2f, shadowOpacity = 0.7f,
            letterSpacingEm = 0.14f
        ),
        TextStylePreset(
            id = "style_typewriter", name = "Typewriter",
            fontFamily = "worksans", isBold = false,
            colorArgb = 0xFF212121L,
            bgArgb = 0xFFF7F1DEL, bgPaddingScale = 1.4f,
            bgCornerRadiusScale = 0.4f, bgOpacity = 1f,
            letterSpacingEm = 0.08f, textAlign = "LEFT"
        )
    )

    fun plain(): TextStylePreset = styles.first()

    fun find(id: String?): TextStylePreset? =
        styles.firstOrNull { it.id == id }
}
