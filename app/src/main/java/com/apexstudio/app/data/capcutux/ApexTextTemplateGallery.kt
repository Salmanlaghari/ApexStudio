package com.apexstudio.app.data.capcutux

import com.apexstudio.app.data.text.TextPreset
import com.apexstudio.app.domain.model.TextOverlay

/**
 * 24 CapCut-grid text template looks backed directly by real [TextPreset]
 * objects. Uses only the shared TextPreset constructor fields so this file
 * compiles cleanly across ApexStudio branches and produces real [TextOverlay]
 * instances through [TextPreset.applyTo].
 */
data class CapCutTextTemplateLook(
    val id: String,
    val label: String,
    val category: String,
    val badge: String? = null,
    val preset: TextPreset
) {
    fun toOverlay(overlayId: String, text: String = label): TextOverlay =
        preset.applyTo(
            TextOverlay(
                id = overlayId,
                text = text.ifBlank { label }
            )
        )
}

object ApexTextTemplateGallery {

    val looks: List<CapCutTextTemplateLook> = listOf(
        look(
            id = "cc_default", label = "Default", category = "Bold",
            fg = 0xFFFFFFFFL, shadow = 0xAA000000L, font = "sans",
            bold = true, size = 1.0f, spacing = 0f
        ),
        look(
            id = "cc_smart", label = "SMART", category = "Trending", badge = "New",
            fg = 0xFF7DFFFFL, gradEnd = 0xFF00B8D4L, bg = 0xDD041219L, glow = 0xAA00E5FFL,
            font = "orbitron", bold = true, size = 1.06f, spacing = 0.08f
        ),
        look(
            id = "cc_show", label = "SHOW", category = "Trending",
            fg = 0xFFFFEB3BL, gradEnd = 0xFFFF9100L, stroke = 0xFF1A0E00L, shadow = 0xCC000000L,
            font = "anton", bold = true, size = 1.18f, spacing = 0.04f
        ),
        look(
            id = "cc_editor", label = "EDITOR", category = "Cinema",
            fg = 0xFFF5F7FAL, gradEnd = 0xFF94A3B8L, bg = 0xCC0F172AL,
            font = "bebas", bold = true, size = 1.08f, spacing = 0.14f
        ),
        look(
            id = "cc_final", label = "FINAL", category = "Cinema",
            fg = 0xFFFF6E6EL, gradEnd = 0xFFB71C1CL, stroke = 0xFF1B0000L, glow = 0x88FF1744L,
            font = "cinzel", bold = true, size = 1.10f, spacing = 0.10f
        ),
        look(
            id = "cc_luck", label = "LUCK", category = "Trending",
            fg = 0xFFB2FF59L, gradEnd = 0xFF00E676L, bg = 0xCC052E16L, glow = 0x9976FF03L,
            font = "bungee", bold = true, size = 1.04f, spacing = 0.03f
        ),
        look(
            id = "cc_vamos", label = "VAMOS!", category = "Trending", badge = "Hot",
            fg = 0xFFFFFFFFL, bg = 0xFFFF0055L, stroke = 0xFF1A000AL,
            font = "montserrat", bold = true, italic = true, size = 1.14f, spacing = 0.02f
        ),
        look(
            id = "cc_abc", label = "Abc", category = "Vlog",
            fg = 0xFF111827L, bg = 0xF5FFFFFFL, shadow = 0x55000000L,
            font = "poppins", bold = true, size = 0.98f, spacing = 0f
        ),
        look(
            id = "cc_christmas", label = "Christmas", category = "Christmas", badge = "Seasonal",
            fg = 0xFFFFF8E1L, gradEnd = 0xFFFFD54FL, bg = 0xDD7F1D1DL, glow = 0x88FFD54FL,
            font = "playfair", bold = true, italic = true, size = 1.06f, spacing = 0.04f
        ),
        look(
            id = "cc_vision_board", label = "Vision Board", category = "Vlog",
            fg = 0xFFFFF1D0L, gradEnd = 0xFFD9B382L, bg = 0xBB1F1A14L,
            font = "playfair", bold = false, italic = true, size = 0.96f, spacing = 0.05f
        ),
        look(
            id = "cc_glow", label = "GLOW", category = "Neon",
            fg = 0xFFE0FFFFL, gradEnd = 0xFF00E5FFL, glow = 0xFF00E5FFL,
            font = "righteous", bold = true, size = 1.10f, spacing = 0.08f
        ),
        look(
            id = "cc_retro", label = "RETRO", category = "Retro",
            fg = 0xFFFF75C3L, gradEnd = 0xFF00F5D4L, bg = 0xDD1A0033L, glow = 0xAAFF007FL,
            font = "righteous", bold = true, size = 1.08f, spacing = 0.06f
        ),
        look(
            id = "cc_bold", label = "BOLD", category = "Bold",
            fg = 0xFF101010L, bg = 0xFFFFD600L,
            font = "anton", bold = true, size = 1.16f, spacing = 0.03f
        ),
        look(
            id = "cc_gold", label = "GOLD", category = "Cinema",
            fg = 0xFFFFDF73L, gradEnd = 0xFFC58B16L, stroke = 0xFF1A1000L, glow = 0x99FFB300L,
            font = "cinzel", bold = true, size = 1.10f, spacing = 0.12f
        ),
        look(
            id = "cc_neon", label = "NEON", category = "Neon",
            fg = 0xFFFFE5F1L, gradEnd = 0xFFFF2D85L, glow = 0xFFFF2D85L,
            font = "orbitron", bold = true, size = 1.06f, spacing = 0.10f
        ),
        look(
            id = "cc_cinema", label = "CINEMA", category = "Cinema",
            fg = 0xFFFDF8EEL, gradEnd = 0xFFCFC3AFL, bg = 0xCC0A0A0CL,
            font = "bebas", bold = true, size = 1.02f, spacing = 0.20f
        ),
        look(
            id = "cc_vlog", label = "VLOG", category = "Vlog",
            fg = 0xFF071A14L, bg = 0xFF00F5D4L,
            font = "poppins", bold = true, size = 1.02f, spacing = 0.05f
        ),
        look(
            id = "cc_sale", label = "SALE", category = "Bold",
            fg = 0xFFFFFFFFL, bg = 0xFFD50000L, stroke = 0xFF140000L,
            font = "montserrat", bold = true, size = 1.16f, spacing = 0.04f
        ),
        look(
            id = "cc_fire", label = "FIRE", category = "Neon",
            fg = 0xFFFFFF8DL, gradEnd = 0xFFFF3D00L, stroke = 0xFF210700L, glow = 0xCCFF6D00L,
            font = "bungee", bold = true, size = 1.12f, spacing = 0.04f
        ),
        look(
            id = "cc_ice", label = "ICE", category = "Neon",
            fg = 0xFFE3F9FFL, gradEnd = 0xFF38BDF8L, stroke = 0xFF041424L, glow = 0xAA00E5FFL,
            font = "orbitron", bold = true, size = 1.06f, spacing = 0.08f
        ),
        look(
            id = "cc_love", label = "LOVE", category = "Christmas",
            fg = 0xFFFFD1DCL, gradEnd = 0xFFFF5C8AL, glow = 0x88FF5C8AL,
            font = "pacifico", bold = false, size = 1.14f, spacing = 0.01f
        ),
        look(
            id = "cc_music", label = "MUSIC", category = "Retro",
            fg = 0xFFEA80FCL, gradEnd = 0xFF00E5FFL, bg = 0xDD13031FL, glow = 0xAAD500F9L,
            font = "monospace", bold = true, size = 1.02f, spacing = 0.12f
        ),
        look(
            id = "cc_travel", label = "TRAVEL", category = "Vlog",
            fg = 0xFFFFF8EEL, gradEnd = 0xFF7DD3FCL, bg = 0x99082F49L,
            font = "inter", bold = true, size = 0.98f, spacing = 0.14f
        ),
        look(
            id = "cc_gamer", label = "GAMER", category = "Retro",
            fg = 0xFF18FFFFL, gradEnd = 0xFF7C4DFFL, bg = 0xEE00131FL, stroke = 0xFF000000L, glow = 0xAA00E5FFL,
            font = "orbitron", bold = true, italic = true, size = 1.10f, spacing = 0.06f
        )
    )

    fun forCategory(category: String): List<CapCutTextTemplateLook> {
        if (category.isBlank() || category.equals("All", ignoreCase = true)) return looks
        return looks.filter { it.category.equals(category, ignoreCase = true) }
    }

    fun findById(id: String): CapCutTextTemplateLook? =
        looks.firstOrNull { it.id == id }

    private fun look(
        id: String,
        label: String,
        category: String,
        fg: Long,
        gradEnd: Long? = null,
        bg: Long? = null,
        stroke: Long? = null,
        shadow: Long? = null,
        glow: Long? = null,
        font: String = "sans",
        bold: Boolean = true,
        italic: Boolean = false,
        size: Float = 1f,
        spacing: Float = 0f,
        badge: String? = null
    ): CapCutTextTemplateLook = CapCutTextTemplateLook(
        id = id,
        label = label,
        category = category,
        badge = badge,
        preset = TextPreset(
            id = id,
            name = label,
            category = category,
            colorArgb = fg,
            bgArgb = bg,
            strokeColorArgb = stroke,
            shadowColorArgb = shadow,
            fontFamily = font,
            isBold = bold,
            isItalic = italic,
            sizeScale = size,
            letterSpacingEm = spacing,
            gradientStartArgb = if (gradEnd != null) fg else null,
            gradientEndArgb = gradEnd,
            glowColorArgb = glow
        )
    )
}
