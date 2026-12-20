package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

data class TextPreset(
    val id: String,
    val name: String,
    val category: String,
    val colorArgb: Long,
    val bgArgb: Long? = null,
    val strokeColorArgb: Long? = null,
    val shadowColorArgb: Long? = null,
    val fontFamily: String = "sans",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val sizeScale: Float = 1f,
    // Backwards-compatible premium style extensions backed by TextOverlay fields on main.
    val gradientStartArgb: Long? = null,
    val gradientEndArgb: Long? = null,
    val glowColorArgb: Long? = null,
    val glowBlurScale: Float = 1f,
    val strokeWidthScale: Float = 1f,
    val letterSpacingEm: Float = 0f,
    val bgCornerRadiusScale: Float = 1f,
    val bgOpacity: Float = 1f
) {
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
        gradientStartArgb = gradientStartArgb,
        gradientEndArgb = gradientEndArgb,
        glowColorArgb = glowColorArgb,
        glowBlurScale = glowBlurScale,
        strokeWidthScale = strokeWidthScale,
        letterSpacingEm = letterSpacingEm,
        bgCornerRadiusScale = bgCornerRadiusScale,
        bgOpacity = bgOpacity
    )
}

/**
 * 360 Premium Stylish Text Presets across 12 curated categories.
 * Every preset uses real bundled OFL font keys from [TextFontRegistry]
 * (`coreFonts` + `assets/fonts/fonts.json`) with crafted gradients, glows,
 * strokes, shadows, letter spacing, and glass/solid background pills.
 */
object TextPresetEngine {

    val categories: List<String> = listOf(
        "Cinematic",
        "Luxury",
        "Cyberpunk",
        "Neon Glow",
        "Social / Reels",
        "Minimalist",
        "Broadcast",
        "Retro 80s",
        "Gaming",
        "Comic Pop",
        "Tech & Glitch",
        "Handwritten"
    )

    private data class PaletteSeed(
        val name: String,
        val fg: Long,
        val gradEnd: Long,
        val bg: Long,
        val glow: Long,
        val stroke: Long
    )

    private data class VariantStyle(
        val suffix: String,
        val fontIdx: Int,
        val bold: Boolean,
        val italic: Boolean,
        val scale: Float,
        val spacing: Float,
        val useBg: Boolean,
        val useGlow: Boolean,
        val useStroke: Boolean,
        val useGradient: Boolean,
        val bgCornerScale: Float = 1f,
        val bgOpacity: Float = 1f,
        val strokeScale: Float = 1f,
        val glowScale: Float = 1f
    )

    val presets: List<TextPreset> by lazy {
        buildList {
            addCategory(
                category = "Cinematic",
                prefix = "cine",
                fonts = listOf("cinzel", "bebas", "playfairdisplay"),
                palettes = listOf(
                    PaletteSeed("Gold Foil", 0xFFFFDF73L, 0xFFC58B16L, 0xCC140F02L, 0xAAFFB300L, 0xFF1A1000L),
                    PaletteSeed("Silver Screen", 0xFFF5F7FAL, 0xFF9EA8B8L, 0xCC0C0F14L, 0x88BFD8FFL, 0xFF0A0D12L),
                    PaletteSeed("Noir Ivory", 0xFFFDF8EEL, 0xFFCFC3AFL, 0xDD0A0A0CL, 0x66FFFFFFL, 0xFF000000L),
                    PaletteSeed("Dune Bronze", 0xFFFFBC75L, 0xFFB85B24L, 0xCC1B0B02L, 0x99FF8C3BL, 0xFF1A0900L),
                    PaletteSeed("Steel Horizon", 0xFFC8E4FFL, 0xFF5E88B8L, 0xBB06111EL, 0x8864B5F6L, 0xFF030B14L),
                    PaletteSeed("Crimson Epic", 0xFFFF6E6EL, 0xFFB71C1CL, 0xCC1B0204L, 0x99FF3B30L, 0xFF140000L),
                    PaletteSeed("Emerald Film", 0xFF9EFFCCL, 0xFF1B8A5AL, 0xBB041810L, 0x882ECC71L, 0xFF02120BL),
                    PaletteSeed("Amber Dusk", 0xFFFFD180L, 0xFFFF6D00L, 0xCC1F0E00L, 0x99FFA000L, 0xFF190A00L),
                    PaletteSeed("Ice Odyssey", 0xFFE3F9FFL, 0xFF4FC3F7L, 0xBB021520L, 0xAA00E5FFL, 0xFF001018L),
                    PaletteSeed("Obsidian Mist", 0xFFE6ECF5L, 0xFF7D8A9CL, 0xDD0B0E14L, 0x668899AAL, 0xFF000000L)
                ),
                variants = listOf(
                    VariantStyle("Epic", 0, true, false, 1.10f, 0.14f, false, true, false, true, glowScale = 1.15f),
                    VariantStyle("Trailer", 1, true, false, 1.18f, 0.08f, false, false, true, true, strokeScale = 1.1f),
                    VariantStyle("Letterbox", 2, false, true, 0.96f, 0.06f, true, false, false, true, bgCornerScale = 0.6f, bgOpacity = 0.9f)
                )
            )

            addCategory(
                category = "Luxury",
                prefix = "lux",
                fonts = listOf("playfairdisplay", "cormorantgaramond", "cinzel"),
                palettes = listOf(
                    PaletteSeed("Champagne", 0xFFFFF1D0L, 0xFFC79D55L, 0xCC18130BL, 0x88F5D08AL, 0xFF1E1608L),
                    PaletteSeed("Rose Gold", 0xFFFFD5D9L, 0xFFB86B78L, 0xCC1B0D10L, 0x88E598A5L, 0xFF1F0A0FL),
                    PaletteSeed("Platinum", 0xFFFFFFFFL, 0xFFB6BFCBL, 0xCC0D0E12L, 0x77DCE6F5L, 0xFF0B0C10L),
                    PaletteSeed("Emerald Velvet", 0xFFB2F5D0L, 0xFF288E63L, 0xCC051810L, 0x8848C78EL, 0xFF03140CL),
                    PaletteSeed("Sapphire", 0xFFBFD9FFL, 0xFF3366CCL, 0xCC050D1FL, 0x885C9EFFL, 0xFF030A18L),
                    PaletteSeed("Pearl Silk", 0xFFFFFBF5L, 0xFFD9CBB8L, 0xAA1C1A17L, 0x66FFF4E0L, 0xFF191512L),
                    PaletteSeed("Monaco Gold", 0xFFFFE57FL, 0xFFD4AF37L, 0xDD110D03L, 0xAAFFD54FL, 0xFF140D00L),
                    PaletteSeed("Burgundy", 0xFFFFC1CCL, 0xFF880E4FL, 0xCC1B040EL, 0x88D81B60L, 0xFF160208L),
                    PaletteSeed("Copper Glow", 0xFFFFD1B3L, 0xFFBF6536L, 0xCC1D0C04L, 0x88E07A47L, 0xFF190A03L),
                    PaletteSeed("Onyx Noir", 0xFFF2F2F2L, 0xFF9C9C9CL, 0xEE080808L, 0x55FFFFFFL, 0xFF000000L)
                ),
                variants = listOf(
                    VariantStyle("Couture", 0, true, false, 1.04f, 0.10f, false, false, false, true),
                    VariantStyle("Editorial", 1, false, true, 1.00f, 0.05f, true, false, false, true, bgCornerScale = 0.5f, bgOpacity = 0.85f),
                    VariantStyle("Crown", 2, true, false, 1.02f, 0.18f, false, true, false, true, glowScale = 1.0f)
                )
            )

            addCategory(
                category = "Cyberpunk",
                prefix = "cyber",
                fonts = listOf("orbitron", "audiowide", "russoone"),
                palettes = listOf(
                    PaletteSeed("Neon Cyan", 0xFF7DFFFFL, 0xFF00B8D4L, 0xDD041219L, 0xFF00E5FFL, 0xFF00141AL),
                    PaletteSeed("Acid Lime", 0xFFE6FF6EL, 0xFF76FF03L, 0xDD0A1402L, 0xFFAEEA00L, 0xFF091200L),
                    PaletteSeed("Hot Magenta", 0xFFFF80D5L, 0xFFFF007FL, 0xDD1A0312L, 0xFFFF00A8L, 0xFF14000DL),
                    PaletteSeed("Laser Blue", 0xFF82B1FFL, 0xFF2962FFL, 0xDD040C21L, 0xFF2979FFL, 0xFF020816L),
                    PaletteSeed("Plasma Violet", 0xFFEA80FCL, 0xFFAA00FFL, 0xDD13031FL, 0xFFD500F9L, 0xFF0E0017L),
                    PaletteSeed("Hyper Gold", 0xFFFFFF8DL, 0xFFFFAB00L, 0xDD1B1000L, 0xFFFFD600L, 0xFF150C00L),
                    PaletteSeed("Overdrive Red", 0xFFFF8A80L, 0xFFFF1744L, 0xDD1F0308L, 0xFFFF1744L, 0xFF180004L),
                    PaletteSeed("Matrix Core", 0xFF69F0AEL, 0xFF00C853L, 0xDD021A0CL, 0xFF00E676L, 0xFF001408L),
                    PaletteSeed("Quantum Mint", 0xFFA7FFEBL, 0xFF1DE9B6L, 0xDD021A14L, 0xFF1DE9B6L, 0xFF001410L),
                    PaletteSeed("Solar Flare", 0xFFFFD180L, 0xFFFF3D00L, 0xDD1F0700L, 0xFFFF6D00L, 0xFF180500L)
                ),
                variants = listOf(
                    VariantStyle("Pulse", 0, true, false, 1.04f, 0.09f, false, true, false, true, glowScale = 1.35f),
                    VariantStyle("HUD Pill", 1, true, false, 0.96f, 0.06f, true, true, false, true, bgCornerScale = 0.7f, glowScale = 1.0f),
                    VariantStyle("Strike", 2, true, true, 1.08f, 0.05f, false, true, true, true, strokeScale = 1.0f, glowScale = 1.1f)
                )
            )

            addCategory(
                category = "Neon Glow",
                prefix = "neon",
                fonts = listOf("monoton", "righteous", "bungee"),
                palettes = listOf(
                    PaletteSeed("Electric Aqua", 0xFFE0FFFFL, 0xFF00E5FFL, 0xAA00171FL, 0xFF00E5FFL, 0xFF004D66L),
                    PaletteSeed("Miami Pink", 0xFFFFE5F1L, 0xFFFF2D85L, 0xAA1D0411L, 0xFFFF2D85L, 0xFF660030L),
                    PaletteSeed("Violet Beam", 0xFFF3E5FFL, 0xFFB347FFL, 0xAA120420L, 0xFFB347FFL, 0xFF400070L),
                    PaletteSeed("Emerald Sign", 0xFFE3FFEDL, 0xFF00FF87L, 0xAA031B0FL, 0xFF00FF87L, 0xFF00552BL),
                    PaletteSeed("Sunburst", 0xFFFFF8D6L, 0xFFFFC400L, 0xAA1E1400L, 0xFFFFC400L, 0xFF664B00L),
                    PaletteSeed("Coral Pulse", 0xFFFFE8E0L, 0xFFFF5E5BL, 0xAA1F0908L, 0xFFFF5E5BL, 0xFF661816L),
                    PaletteSeed("Ice Blue", 0xFFE8F4FFL, 0xFF38BDF8L, 0xAA041424L, 0xFF38BDF8L, 0xFF074666L),
                    PaletteSeed("Lime Tube", 0xFFF4FFE0L, 0xFFA3E635L, 0xAA101B02L, 0xFFA3E635L, 0xFF3D5900L),
                    PaletteSeed("Amber Bar", 0xFFFFF3E0L, 0xFFFF9100L, 0xAA1E0D00L, 0xFFFF9100L, 0xFF663700L),
                    PaletteSeed("Ultraviolet", 0xFFEDE9FEL, 0xFF8B5CF6L, 0xAA0E0724L, 0xFF8B5CF6L, 0xFF351378L)
                ),
                variants = listOf(
                    VariantStyle("Tube", 0, false, false, 1.02f, 0.06f, false, true, false, false, glowScale = 1.45f),
                    VariantStyle("Halo", 1, true, false, 1.06f, 0.05f, false, true, true, true, glowScale = 1.35f, strokeScale = 0.9f),
                    VariantStyle("Night", 2, true, false, 0.98f, 0.04f, true, true, false, true, bgCornerScale = 1.2f, glowScale = 1.15f)
                )
            )

            addCategory(
                category = "Social / Reels",
                prefix = "soc",
                fonts = listOf("poppins", "montserrat", "anton"),
                palettes = listOf(
                    PaletteSeed("Creator Gold", 0xFF101010L, 0xFF222222L, 0xFFFFD600L, 0x66FFD600L, 0xFFFFFFFFL),
                    PaletteSeed("Reels Crisp", 0xFFFFFFFFL, 0xFFE3F2FDL, 0xCC0D1117L, 0x5500E5FFL, 0xFF000000L),
                    PaletteSeed("Shorts Fire", 0xFFFFFFFFL, 0xFFFFE0B2L, 0xFFFF0055L, 0x88FF0055L, 0xFF140008L),
                    PaletteSeed("Mint Pop", 0xFF071A14L, 0xFF04120EL, 0xFF00F5D4L, 0x8800F5D4L, 0xFFFFFFFFL),
                    PaletteSeed("Insta Sunset", 0xFFFFFFFFL, 0xFFFFF5E6L, 0xFFD62976L, 0x88FF512FL, 0xFF260012L),
                    PaletteSeed("Story White", 0xFF111827L, 0xFF374151L, 0xF5FFFFFFL, 0x44FFFFFFL, 0xFF000000L),
                    PaletteSeed("YouTube Pro", 0xFFFFFFFFL, 0xFFFFEBEEL, 0xFFE50914L, 0x88E50914L, 0xFF180000L),
                    PaletteSeed("Podcast Slate", 0xFFF8FAFCL, 0xFFCBD5E1L, 0xDD111827L, 0x5538BDF8L, 0xFF000000L),
                    PaletteSeed("Bold Lemon", 0xFF000000L, 0xFF1F2937L, 0xFFEAFF00L, 0x66EAFF00L, 0xFFFFFFFFL),
                    PaletteSeed("Sky Highlight", 0xFF051324L, 0xFF020B17L, 0xFF38BDF8L, 0x8838BDF8L, 0xFFFFFFFFL)
                ),
                variants = listOf(
                    VariantStyle("Caption", 0, true, false, 0.96f, 0.01f, true, false, false, false, bgCornerScale = 1.1f),
                    VariantStyle("Headline", 1, true, false, 1.08f, 0.05f, true, false, false, false, bgCornerScale = 0.7f),
                    VariantStyle("Impact", 2, true, false, 1.18f, 0.02f, false, false, true, false, strokeScale = 1.25f)
                )
            )

            addCategory(
                category = "Minimalist",
                prefix = "min",
                fonts = listOf("inter", "dmsans", "worksans"),
                palettes = listOf(
                    PaletteSeed("Pure Snow", 0xFFFFFFFFL, 0xFFE2E8F0L, 0x44000000L, 0x44FFFFFFL, 0xFF000000L),
                    PaletteSeed("Soft Mist", 0xFFF1F5F9L, 0xFF94A3B8L, 0x550F172AL, 0x44FFFFFFL, 0xFF000000L),
                    PaletteSeed("Warm Linen", 0xFFFFF8EEL, 0xFFE0D5C5L, 0x551F1A14L, 0x44FFF4E0L, 0xFF1A140EL),
                    PaletteSeed("Nordic Ice", 0xFFE0F2FEL, 0xFF7DD3FCL, 0x55082F49L, 0x557DD3FCL, 0xFF041C2CL),
                    PaletteSeed("Sage Calm", 0xFFDCFCE7L, 0xFF86EFACL, 0x55052E16L, 0x5586EFACL, 0xFF021A0CL),
                    PaletteSeed("Blush Air", 0xFFFFE4E6L, 0xFFFDA4AFL, 0x554C0519L, 0x55FDA4AFL, 0xFF2E030FL),
                    PaletteSeed("Charcoal", 0xFF1F2937L, 0xFF0F172AL, 0xEEFFFFFFL, 0x44FFFFFFL, 0xFFFFFFFFL),
                    PaletteSeed("Sandstone", 0xFFFEF3C7L, 0xFFFCD34DL, 0x551C1917L, 0x44FCD34DL, 0xFF1C1917L),
                    PaletteSeed("Slate Ghost", 0xFFE2E8F0L, 0xFF64748BL, 0x440F172AL, 0x44CBD5E1L, 0xFF0F172AL),
                    PaletteSeed("Lavender", 0xFFEDE9FEL, 0xFFC4B5FDL, 0x551E1B4BL, 0x55C4B5FDL, 0xFF12102EL)
                ),
                variants = listOf(
                    VariantStyle("Light", 0, false, false, 0.90f, 0.04f, false, false, false, false),
                    VariantStyle("Tracked", 1, true, false, 0.88f, 0.20f, false, false, false, false),
                    VariantStyle("Glass", 2, false, false, 0.92f, 0.02f, true, false, false, false, bgOpacity = 0.8f)
                )
            )

            addCategory(
                category = "Broadcast",
                prefix = "broad",
                fonts = listOf("archivoblack", "rubik", "lato"),
                palettes = listOf(
                    PaletteSeed("Breaking Red", 0xFFFFFFFFL, 0xFFFFCDD2L, 0xFFD50000L, 0x66FF1744L, 0xFF000000L),
                    PaletteSeed("News Blue", 0xFFFFFFFFL, 0xFFBBDEFBL, 0xFF0D47A1L, 0x552979FFL, 0xFF000000L),
                    PaletteSeed("Sports Amber", 0xFF111111L, 0xFF333333L, 0xFFFFAB00L, 0x66FFAB00L, 0xFFFFFFFFL),
                    PaletteSeed("Finance Green", 0xFFFFFFFFL, 0xFFC8E6C9L, 0xFF00695CL, 0x5500E676L, 0xFF000000L),
                    PaletteSeed("Live Magenta", 0xFFFFFFFFL, 0xFFF8BBD0L, 0xFFAD1457L, 0x66FF4081L, 0xFF000000L),
                    PaletteSeed("Alert Orange", 0xFFFFFFFFL, 0xFFFFE0B2L, 0xFFE65100L, 0x66FF6D00L, 0xFF000000L),
                    PaletteSeed("Report Indigo", 0xFFFFFFFFL, 0xFFC5CAE9L, 0xFF283593L, 0x55536DFEL, 0xFF000000L),
                    PaletteSeed("Ticker Dark", 0xFF00E5FFL, 0xFF84FFFFL, 0xEE0B1020L, 0x7700E5FFL, 0xFF000000L),
                    PaletteSeed("Studio Slate", 0xFFFFFFFFL, 0xFFCFD8DCL, 0xEE263238L, 0x44FFFFFFL, 0xFF000000L),
                    PaletteSeed("Global Gold", 0xFF0D0D0DL, 0xFF1F1F1FL, 0xFFFFD700L, 0x66FFD700L, 0xFFFFFFFFL)
                ),
                variants = listOf(
                    VariantStyle("Banner", 0, true, false, 1.00f, 0.04f, true, false, false, false, bgCornerScale = 0.35f),
                    VariantStyle("Ticker", 1, true, false, 0.88f, 0.05f, true, false, false, false, bgCornerScale = 0.5f),
                    VariantStyle("Badge", 2, true, false, 0.94f, 0.06f, true, false, false, false, bgCornerScale = 1.8f)
                )
            )

            addCategory(
                category = "Retro 80s",
                prefix = "retro",
                fonts = listOf("righteous", "bungee", "monoton"),
                palettes = listOf(
                    PaletteSeed("Synthwave", 0xFFFF75C3L, 0xFF00F5D4L, 0xDD1A0033L, 0xFFFF007FL, 0xFF0D0019L),
                    PaletteSeed("Outrun Sun", 0xFFFFEA00L, 0xFFFF007FL, 0xDD22052EL, 0xFFFF6D00L, 0xFF1A0010L),
                    PaletteSeed("Miami Vice", 0xFF00F5D4L, 0xFFFF75C3L, 0xDD130B2EL, 0xFF00E5FFL, 0xFF061621L),
                    PaletteSeed("Arcade Gold", 0xFFFFEB3BL, 0xFFFF5722L, 0xEE0C0C0CL, 0xFFFFC107L, 0xFF000000L),
                    PaletteSeed("VHS Green", 0xFF69F0AEL, 0xFF00E5FFL, 0xEE04140AL, 0xFF00FF66L, 0xFF000000L),
                    PaletteSeed("Chrome Sky", 0xFFFFFFFFL, 0xFF38BDF8L, 0xDD0A1628L, 0xFF60A5FAL, 0xFF050B14L),
                    PaletteSeed("Cassette", 0xFFFFAB40L, 0xFFFF1744L, 0xDD1C100EL, 0xFFFF6E40L, 0xFF120705L),
                    PaletteSeed("Laser Grid", 0xFFD500F9L, 0xFF00E5FFL, 0xDD0F0324L, 0xFFD500F9L, 0xFF0A0017L),
                    PaletteSeed("Neon Palms", 0xFF76FF03L, 0xFF00E5FFL, 0xDD061812L, 0xFF76FF03L, 0xFF00140BL),
                    PaletteSeed("Sunset Drive", 0xFFFF8A65L, 0xFFBA68C8L, 0xDD1C0720L, 0xFFFF5252L, 0xFF140217L)
                ),
                variants = listOf(
                    VariantStyle("Prime", 0, true, false, 1.05f, 0.04f, false, true, false, true, glowScale = 1.25f),
                    VariantStyle("Glass", 1, true, false, 0.98f, 0.05f, true, false, false, true, bgCornerScale = 0.8f),
                    VariantStyle("Outline", 2, false, false, 1.00f, 0.08f, false, true, true, true, strokeScale = 0.95f)
                )
            )

            addCategory(
                category = "Gaming",
                prefix = "game",
                fonts = listOf("russoone", "titanone", "orbitron"),
                palettes = listOf(
                    PaletteSeed("Victory Gold", 0xFFFFEA00L, 0xFFFF9100L, 0xEE180D00L, 0xFFFFC400L, 0xFF000000L),
                    PaletteSeed("Headshot Red", 0xFFFF5252L, 0xFFD50000L, 0xEE1E0000L, 0xFFFF1744L, 0xFF000000L),
                    PaletteSeed("Esports Cyan", 0xFF18FFFFL, 0xFF00B0FFL, 0xEE00131FL, 0xFF00E5FFL, 0xFF000000L),
                    PaletteSeed("Clutch Violet", 0xFFE040FBL, 0xFF7C4DFFL, 0xEE140424L, 0xFFD500F9L, 0xFF000000L),
                    PaletteSeed("Toxic Lime", 0xFFB2FF59L, 0xFF00E676L, 0xEE061A0AL, 0xFF76FF03L, 0xFF000000L),
                    PaletteSeed("Shield Blue", 0xFF82B1FFL, 0xFF2962FFL, 0xEE030C24L, 0xFF448AFFL, 0xFF000000L),
                    PaletteSeed("Boss Ember", 0xFFFFB74DL, 0xFFFF3D00L, 0xEE210700L, 0xFFFF6D00L, 0xFF000000L),
                    PaletteSeed("Stealth Grey", 0xFFECEFF1L, 0xFF78909CL, 0xEE0E1116L, 0x8890A4AEL, 0xFF000000L),
                    PaletteSeed("XP Mint", 0xFF64FFDAL, 0xFF00BFA5L, 0xEE001B16L, 0xFF1DE9B6L, 0xFF000000L),
                    PaletteSeed("Combo Pink", 0xFFFF80ABL, 0xFFFF0055L, 0xEE1E000CL, 0xFFFF4081L, 0xFF000000L)
                ),
                variants = listOf(
                    VariantStyle("Rank", 0, true, false, 1.12f, 0.06f, false, true, true, true, strokeScale = 1.2f, glowScale = 1.2f),
                    VariantStyle("Banner", 1, true, false, 1.04f, 0.03f, true, true, true, true, bgCornerScale = 0.5f),
                    VariantStyle("HUD", 2, true, true, 1.00f, 0.09f, false, true, true, true, glowScale = 1.3f)
                )
            )

            addCategory(
                category = "Comic Pop",
                prefix = "comic",
                fonts = listOf("sigmarone", "bungee", "fredoka"),
                palettes = listOf(
                    PaletteSeed("POW Yellow", 0xFFFFEB3BL, 0xFFFF9800L, 0xFFD50000L, 0x99FFD600L, 0xFF000000L),
                    PaletteSeed("BAM Cyan", 0xFF00E5FFL, 0xFF00B0FFL, 0xFF2962FFL, 0x8800E5FFL, 0xFF000000L),
                    PaletteSeed("ZAP Lime", 0xFFB2FF59L, 0xFF00E676L, 0xFF263238L, 0x8876FF03L, 0xFF000000L),
                    PaletteSeed("POP Pink", 0xFFFFFFFFL, 0xFFFFE4ECL, 0xFFFF007FL, 0x88FF4081L, 0xFF000000L),
                    PaletteSeed("WOW Orange", 0xFFFFF59DL, 0xFFFFEB3BL, 0xFFFF5722L, 0x88FFAB00L, 0xFF000000L),
                    PaletteSeed("HERO Blue", 0xFFFFFFFFL, 0xFFBBDEFBL, 0xFF1E88E5L, 0x882979FFL, 0xFF000000L),
                    PaletteSeed("FIZZ Berry", 0xFFFFEA00L, 0xFFFFD54FL, 0xFF7B1FA2L, 0x88E040FBL, 0xFF000000L),
                    PaletteSeed("Sticker", 0xFF111111L, 0xFF333333L, 0xFFFFFFFFL, 0x44FFFFFFL, 0xFF000000L),
                    PaletteSeed("Splash", 0xFF18FFFFL, 0xFF64FFDAL, 0xFFE91E63L, 0x88FF4081L, 0xFF000000L),
                    PaletteSeed("Ink Bold", 0xFFFFFFFFL, 0xFFEEEEEEL, 0xFF000000L, 0x44FFFFFFL, 0xFF000000L)
                ),
                variants = listOf(
                    VariantStyle("Blast", 0, true, false, 1.16f, 0.02f, false, false, true, true, strokeScale = 1.4f),
                    VariantStyle("Badge", 1, true, false, 1.06f, 0.04f, true, false, true, false, bgCornerScale = 1.6f),
                    VariantStyle("Bubble", 2, true, false, 1.08f, 0.01f, true, true, true, true, bgCornerScale = 1.9f)
                )
            )

            addCategory(
                category = "Tech & Glitch",
                prefix = "tech",
                fonts = listOf("monospace", "orbitron", "audiowide"),
                palettes = listOf(
                    PaletteSeed("Kernel Green", 0xFF00FF66L, 0xFF00C853L, 0xEE001408L, 0xAA00FF66L, 0xFF002A10L),
                    PaletteSeed("Holo Cyan", 0xFF00E5FFL, 0xFF40C4FFL, 0xDD001321L, 0xAA00E5FFL, 0xFF002030L),
                    PaletteSeed("Alert Red", 0xFFFF5252L, 0xFFFF1744L, 0xEE180305L, 0xAAFF1744L, 0xFF280005L),
                    PaletteSeed("Quantum", 0xFFB388FFL, 0xFF7C4DFFL, 0xEE0E0624L, 0xAA7C4DFFL, 0xFF1A0A3EL),
                    PaletteSeed("Telemetry", 0xFFFFD180L, 0xFFFF9100L, 0xEE1A0E00L, 0xAAFFAB00L, 0xFF261300L),
                    PaletteSeed("Radar Mint", 0xFF64FFDAL, 0xFF00BFA5L, 0xEE001A14L, 0xAA1DE9B6L, 0xFF002920L),
                    PaletteSeed("AI Core", 0xFFEA80FCL, 0xFFD500F9L, 0xEE160024L, 0xAAE040FBL, 0xFF240038L),
                    PaletteSeed("Ice Code", 0xFFE0F7FAL, 0xFF80DEEAL, 0xDD041A21L, 0x8880DEEAL, 0xFF002430L),
                    PaletteSeed("Debug Pink", 0xFFFF80ABL, 0xFFF50057L, 0xEE1C000CL, 0xAAFF4081L, 0xFF2B0012L),
                    PaletteSeed("Matrix Teal", 0xFF1DE9B6L, 0xFF00E5FFL, 0xEE011819L, 0xAA00E5FFL, 0xFF002628L)
                ),
                variants = listOf(
                    VariantStyle("Console", 0, true, false, 0.90f, 0.08f, true, true, false, false, bgCornerScale = 0.4f),
                    VariantStyle("Node", 1, true, false, 0.96f, 0.12f, false, true, false, true, glowScale = 1.25f),
                    VariantStyle("Data", 2, true, false, 0.94f, 0.06f, true, false, false, true, bgCornerScale = 0.6f)
                )
            )

            addCategory(
                category = "Handwritten",
                prefix = "hand",
                fonts = listOf("script", "dancingscript", "pacifico"),
                palettes = listOf(
                    PaletteSeed("Rose Ink", 0xFFFFD1DCL, 0xFFFF5C8AL, 0xAA1B0610L, 0x77FF5C8AL, 0xFF1B0610L),
                    PaletteSeed("Golden Script", 0xFFFFF3C4L, 0xFFFFB703L, 0xAA1A1200L, 0x77FFD166L, 0xFF1A1200L),
                    PaletteSeed("Snow Cursive", 0xFFFFFFFFL, 0xFFE0F2FEL, 0x990F172AL, 0x66FFFFFFL, 0xFF0F172AL),
                    PaletteSeed("Peach Blossom", 0xFFFFE5D4L, 0xFFFF8A65L, 0xAA1C0B05L, 0x77FFAB91L, 0xFF1C0B05L),
                    PaletteSeed("Lavender Mist", 0xFFF3E8FFL, 0xFFC084FCL, 0xAA140826L, 0x77D8B4FEL, 0xFF140826L),
                    PaletteSeed("Ocean Breeze", 0xFFE0F7FAL, 0xFF26C6DAL, 0xAA021A1FL, 0x774DD0E1L, 0xFF021A1FL),
                    PaletteSeed("Sage Script", 0xFFECFDF5L, 0xFF34D399L, 0xAA031B12L, 0x776EE7B7L, 0xFF031B12L),
                    PaletteSeed("Berry Jam", 0xFFFFE4F1L, 0xFFEC4899L, 0xAA1E0412L, 0x77F472B6L, 0xFF1E0412L),
                    PaletteSeed("Caramel", 0xFFFFF1D6L, 0xFFD97706L, 0xAA1C0F02L, 0x77F59E0BL, 0xFF1C0F02L),
                    PaletteSeed("Midnight Blue", 0xFFE0E7FFL, 0xFF818CF8L, 0xAA090E29L, 0x77A5B4FCL, 0xFF090E29L)
                ),
                variants = listOf(
                    VariantStyle("Signature", 0, false, false, 1.18f, 0.01f, false, true, false, true, glowScale = 0.9f),
                    VariantStyle("Journal", 1, true, false, 1.08f, 0.01f, true, false, false, true, bgOpacity = 0.85f),
                    VariantStyle("Retro", 2, false, false, 1.05f, 0.02f, false, true, true, true, strokeScale = 0.8f)
                )
            )
        }
    }

    private fun MutableList<TextPreset>.addCategory(
        category: String,
        prefix: String,
        fonts: List<String>,
        palettes: List<PaletteSeed>,
        variants: List<VariantStyle>
    ) {
        variants.forEachIndexed { vIdx, v ->
            val font = fonts[vIdx % fonts.size]
            palettes.forEachIndexed { pIdx, pal ->
                add(
                    TextPreset(
                        id = "${prefix}_${vIdx}_$pIdx",
                        name = "${pal.name} ${v.suffix}",
                        category = category,
                        colorArgb = pal.fg,
                        bgArgb = if (v.useBg) pal.bg else null,
                        strokeColorArgb = if (v.useStroke) pal.stroke else null,
                        shadowColorArgb = if (!v.useGlow && !v.useBg) 0xAA000000L else null,
                        fontFamily = font,
                        isBold = v.bold,
                        isItalic = v.italic,
                        sizeScale = v.scale,
                        gradientStartArgb = if (v.useGradient) pal.fg else null,
                        gradientEndArgb = if (v.useGradient) pal.gradEnd else null,
                        glowColorArgb = if (v.useGlow) pal.glow else null,
                        glowBlurScale = v.glowScale,
                        strokeWidthScale = v.strokeScale,
                        letterSpacingEm = v.spacing,
                        bgCornerRadiusScale = v.bgCornerScale,
                        bgOpacity = v.bgOpacity
                    )
                )
            }
        }
    }

    fun getPresetsForCategory(category: String): List<TextPreset> =
        presets.filter { it.category.equals(category, ignoreCase = true) }

    fun findPresetById(id: String?): TextPreset? {
        if (id == null) return null
        return presets.firstOrNull { it.id == id }
    }
}
