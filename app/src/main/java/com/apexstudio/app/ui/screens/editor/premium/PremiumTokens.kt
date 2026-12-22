package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.theme.ApexPalette

/**
 * Design tokens for the Premium Edition editor shell.
 *
 * These tokens are design language only: aurora gradients, glass panels and
 * premium radii are applied on top of the REAL editor components. This file
 * deliberately ships no fake preview canvas, no fake timeline and no fake
 * dock/clip tool data — those are provided by the real editor and its state.
 *
 * Colors are derived from [ApexPalette] so the premium shell stays coherent
 * with the user-selected app theme. Magenta is the only additional hue, used
 * as the third stop of the aurora gradient.
 */
object PremiumTokens {
    val Space: Color = Color(0xFF000000)
    val Glass: Color = Color(0xFF09090B)
    val GlassDeep: Color = Color(0xFF000000)
    val Hairline: Color = Color.White.copy(alpha = 0.07f)
    val HairlineStrong: Color = Color.White.copy(alpha = 0.12f)
    val Cyan: Color = ApexPalette.NeonCyan
    val Violet: Color = ApexPalette.NeonPurple
    val Magenta: Color = Color(0xFFFF4DCE)
    val TextPrimary: Color = Color(0xFFFFFFFF)
    val TextSecondary: Color = ApexPalette.TextSecondary
    val TextTertiary: Color = ApexPalette.TextTertiary
    val Emerald: Color = ApexPalette.NeonEmerald
    val OnGradient: Color = Color(0xFF000000)

    /** The single brand gradient used by every accent surface. */
    val Aurora: Brush = Brush.horizontalGradient(listOf(Cyan, Color(0xFF00D4E6)))
    val AuroraWide: Brush = Brush.horizontalGradient(listOf(Cyan, Color(0xFF00D4E6), Cyan.copy(alpha = 0.4f)))
    val GlassFill: Brush = Brush.verticalGradient(listOf(Glass, GlassDeep))
    val AuroraGlow: Brush = Brush.verticalGradient(
        listOf(
            Cyan.copy(alpha = 0.05f),
            Color.Transparent
        )
    )

    val RadiusSmall = 10.dp
    val RadiusCard = 18.dp
    val RadiusPanel = 20.dp
    val RadiusDock = 24.dp
    /** 1px hairline stroke for premium glass panels; override per site when a site intentionally opts out of the aurora border. */
    val Stroke = 1.dp

    // Compact header budget (single line, no separate view-mode row).
    val HeaderPadding = PaddingValues(horizontal = 11.dp, vertical = 9.dp)
    val HeaderIcon = 30.dp
    val HeaderGap = 8.dp
    val ViewBoxHeight = 28.dp

    // Content margins shared by every section.
    val ScreenMargin = 18.dp
    val SectionGap = 12.dp
}

/** View modes that live in the small box beside Export. */
enum class PremiumViewMode(val label: String) {
    FIT("Fit"), COVER("Cover"), COMPARE("Compare"), FULLSCREEN("Fullscreen")
}

/** Dock entries of the primary horizontally scrollable tool rail. */
enum class PremiumDockTool(val label: String) {
    // Prince, 21 Dec 2026: timeline ke neeche CapCut jaisay features.
    MEDIA("Media"), AUDIO("Audio"), AUDIO_MIX("Audio Mix"), TEXT("Text"),
    CAPTIONS("Captions"), OVERLAY("Overlay"),
    STICKERS("Stickers"), FX("FX"), AUTO_TEMPLATE("Auto Template"),
    FILTERS("Filters"), MAGIC("Magic"), COLOUR("Colour"), ADJUST("Adjust"),
    TRANSITION("Transition"), BACKGROUND("Background"), MORE("More")
}

/** Selected-clip actions below the timeline. */
enum class PremiumClipTool(val label: String) {
    SPLIT("Split"), TRIM("Trim"), SPEED("Speed"), VOLUME("Volume"), ANIMATION("Animation")
}

/**
 * Floating glass panel with a 1px aurora gradient border.
 * Use this instead of a plain [border] so cyan/violet/magenta stays consistent
 * across header, transport, timeline and dock.
 */
fun Modifier.premiumGlass(
    shape: Shape = RoundedCornerShape(PremiumTokens.RadiusPanel),
    fill: Brush = PremiumTokens.GlassFill,
    border: Brush = PremiumTokens.Aurora,
    stroke: Dp = PremiumTokens.Stroke,
    contentPadding: PaddingValues? = null
): Modifier = this
    .clip(shape)
    .background(fill)
    .border(stroke, border, shape)
    .then(if (contentPadding != null) Modifier.padding(contentPadding) else Modifier)
