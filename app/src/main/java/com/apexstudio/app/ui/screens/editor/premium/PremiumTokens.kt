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
    // V2 'Obsidian Indigo Glass' values from apex-editor-premium-v2.ts.
    val Space: Color = Color(0xFF04050A)
    val Glass: Color = Color(0xFF10142A).copy(alpha = 0.72f)
    val GlassDeep: Color = Color(0xFF04050A)
    val Hairline: Color = Color.White.copy(alpha = 0.10f)
    val HairlineStrong: Color = Color.White.copy(alpha = 0.14f)
    val Cyan: Color = Color(0xFF00F0FF)
    val Violet: Color = Color(0xFF8B5CF6)
    val Magenta: Color = Color(0xFFFF4DCE)
    val TextPrimary: Color = Color(0xFFF8FAFC)
    val TextSecondary: Color = Color(0xFFCBD5E1)
    val TextTertiary: Color = Color(0xFF94A3B8)
    val Emerald: Color = ApexPalette.NeonEmerald
    val OnGradient: Color = Color(0xFF04121A)

    /** The single brand gradient used by every accent surface. */
    val Aurora: Brush = Brush.horizontalGradient(listOf(Cyan, Violet))
    val AuroraWide: Brush = Brush.horizontalGradient(listOf(Cyan, Violet, Cyan.copy(alpha = 0.4f)))
    val GlassFill: Brush = Brush.verticalGradient(listOf(Glass, GlassDeep))
    val AuroraGlow: Brush = Brush.verticalGradient(
        listOf(
            Cyan.copy(alpha = 0.18f),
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

    // V2 'Obsidian Indigo Glass' layout values from apex-editor-premium-v2.ts.
    // All values are the recovered Px lines; non-recovered values are not guessed.
    val V2TopBarHeight = 58.dp
    val V2TopBarPaddingH = 16.dp
    val V2ExportRadius = 12.dp
    val V2TitleSize = 17
    val V2PreviewRadius = 24.dp
    val V2PreviewMarginH = 16.dp
    val V2FloatingToolbarHeight = 66.dp
    val V2FloatingToolbarMarginH = 14.dp
    val V2FloatingToolbarMarginB = 12.dp
    val V2FloatingToolbarRadius = 22.dp
    val V2FloatingToolbarBlur = 24.dp
    val V2FloatingToolbarIcon = 22.dp
    val V2FloatingToolbarLabel = 11
    val V2TimelinePanelRadius = 20.dp
    val V2TimelinePanelPadding = 12.dp
    val V2PlayheadWidth = 2.5.dp
    val V2LaneGap = 8.dp
    val V2LaneVideoHeight = 56.dp
    val V2LaneOverlayHeight = 38.dp
    val V2LaneTextHeight = 34.dp
    val V2LaneAudioHeight = 38.dp
    val V2LaneRadius = 12.dp
    val V2TransitionButtonSize = 26.dp
    val V2TransitionButtonRadius = 999.dp
    val V2SelectedClipBorder = 2.dp
    val V2ToolsSheetTopRadius = 28.dp
    val V2ToolsSheetBlur = 26.dp
    val V2ToolsSheetTitleSize = 18
    val V2SliderTrackHeight = 5.dp
    val V2SliderThumbSize = 18.dp
    val V2SliderLabelSize = 14
    val V2SliderValueSize = 14
    val V2HomeHeaderHeight = 62.dp
    val V2HeroCardHeight = 72.dp
    val V2HeroCardRadius = 22.dp
    val V2HeroCardTitleSize = 19
    val V2TemplateCardWidth = 120.dp
    val V2TemplateCardHeight = 214.dp
    val V2TemplateCardRadius = 18.dp
    val V2RecentCardRadius = 18.dp
    val V2BottomNavHeight = 64.dp
    val V2BottomNavMarginH = 16.dp
    val V2BottomNavMarginB = 14.dp
    val V2BottomNavRadius = 24.dp
    val V2BottomNavBlur = 24.dp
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
