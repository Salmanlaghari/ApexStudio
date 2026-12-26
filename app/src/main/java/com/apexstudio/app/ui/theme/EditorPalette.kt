package com.apexstudio.app.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Composition-scoped editor palette aligned with the user's selected app theme. */
object EditorPalette {
    private val selected: ApexThemePalette
        @Composable @ReadOnlyComposable get() = ApexThemeTokens.current

    val BgDeep: Color
        @Composable @ReadOnlyComposable get() = selected.bgDeep
    val BgBase: Color
        @Composable @ReadOnlyComposable get() = selected.bgBase
    val BgSurface: Color
        @Composable @ReadOnlyComposable get() = selected.bgSurface
    val BgElevated: Color
        @Composable @ReadOnlyComposable get() = selected.bgElevated
    val BgGlass: Color
        @Composable @ReadOnlyComposable get() = selected.bgSurface.copy(alpha = 0xCC / 255f)
    val BgGlassSoft: Color
        @Composable @ReadOnlyComposable get() = selected.bgSurface.copy(alpha = 0x80 / 255f)

    val NeonCyan: Color
        @Composable @ReadOnlyComposable get() = selected.primary
    val NeonCyanGlow: Color
        @Composable @ReadOnlyComposable get() = selected.primaryGlow
    val NeonPurple: Color
        @Composable @ReadOnlyComposable get() = selected.secondary
    val NeonPurpleGlow: Color
        @Composable @ReadOnlyComposable get() = selected.secondaryGlow

    // Semantic/status and timeline colors intentionally remain consistent across themes.
    val NeonEmerald = ApexPalette.NeonEmerald
    val NeonPink = ApexPalette.NeonPink
    val NeonAmber = ApexPalette.NeonAmber
    val TrackBlue = ApexPalette.TrackBlue

    val TextPrimary: Color
        @Composable @ReadOnlyComposable get() = selected.textPrimary
    val TextSecondary: Color
        @Composable @ReadOnlyComposable get() = selected.textSecondary
    val TextTertiary: Color
        @Composable @ReadOnlyComposable get() = selected.textTertiary
    val TextMuted: Color
        @Composable @ReadOnlyComposable get() = selected.textMuted

    val Success = ApexPalette.Success
    val Warning = ApexPalette.Warning
    val Danger = ApexPalette.Danger
    val Divider: Color
        @Composable @ReadOnlyComposable get() = selected.divider
    val BorderGlass: Color
        @Composable @ReadOnlyComposable get() = selected.border

    /** Editor chrome surfaces derived from the active palette. */
    val ToolbarSurface: Color
        @Composable @ReadOnlyComposable get() = selected.toolbarSurface
    val ToolbarElevated: Color
        @Composable @ReadOnlyComposable get() = selected.toolbarElevated
    val MenuSurface: Color
        @Composable @ReadOnlyComposable get() = selected.menuSurface
    val DialogSurface: Color
        @Composable @ReadOnlyComposable get() = selected.dialogSurface

    /** Timeline chrome derived from the active theme palette. */
    data class EditorTimelineColors(
        val canvas: Color,
        val header: Color,
        val ruler: Color,
        val textLane: Color,
        val audioLane: Color,
        val addRow: Color,
        val addTile: Color,
        val chip: Color,
        val chipSecondary: Color,
        val chipText: Color,
        val playhead: Color,
        val tick: Color,
        val rulerText: Color,
        val laneText: Color,
        val trimGripEnd: Color
    )

    /** Editor chrome (toolbar / menus / dialogs / accent) derived from the active palette. */
    data class EditorChromeColors(
        val toolbarSurface: Color,
        val toolbarElevated: Color,
        val menuSurface: Color,
        val dialogSurface: Color,
        val accent: Color,
        val onAccent: Color,
        val accentSoft: Color
    )

    val Timeline: EditorTimelineColors
        @Composable @ReadOnlyComposable get() = EditorTimelineColors(
            canvas = selected.timelineCanvas,
            header = selected.timelineHeader,
            ruler = selected.timelineRuler,
            textLane = selected.timelineTextLane,
            audioLane = selected.timelineAudioLane,
            addRow = selected.timelineAddRow,
            addTile = selected.timelineAddTile,
            chip = selected.timelineChip,
            chipSecondary = selected.timelineChipSecondary,
            chipText = selected.timelineChipText,
            playhead = selected.timelinePlayhead,
            tick = selected.timelineTick,
            rulerText = selected.timelineRulerText,
            laneText = selected.timelineLaneText,
            trimGripEnd = selected.timelineTrimGripEnd
        )

    val Chrome: EditorChromeColors
        @Composable @ReadOnlyComposable get() = EditorChromeColors(
            toolbarSurface = selected.toolbarSurface,
            toolbarElevated = selected.toolbarElevated,
            menuSurface = selected.menuSurface,
            dialogSurface = selected.dialogSurface,
            accent = selected.accent,
            onAccent = selected.onAccent,
            accentSoft = selected.accentSoft
        )

    /** Theme-aware accent for text/icons on light surfaces. */
    val Accent: Color
        @Composable @ReadOnlyComposable get() = selected.accent
    val OnAccent: Color
        @Composable @ReadOnlyComposable get() = selected.onAccent
    val AccentSoft: Color
        @Composable @ReadOnlyComposable get() = selected.accentSoft
    val AccentSecondary: Color
        @Composable @ReadOnlyComposable get() = selected.secondary

    val TrackVideo = ApexPalette.TrackVideo
    val TrackAudio = ApexPalette.TrackAudio
    val TrackOverlay = ApexPalette.TrackOverlay
    val TrackSfx = ApexPalette.TrackSfx

    internal val GradientPrimaryStops: List<Color>
        @Composable @ReadOnlyComposable get() = listOf(selected.primary, selected.secondary)
    internal val GradientSurfaceStops: List<Color>
        @Composable @ReadOnlyComposable get() = listOf(selected.bgSurface, selected.bgDeep)
    internal val GradientAccentStops: List<Color>
        @Composable @ReadOnlyComposable get() = listOf(selected.secondary, selected.primary)
    val GradientPrimary: Brush
        @Composable @ReadOnlyComposable get() = Brush.linearGradient(GradientPrimaryStops)
    val GradientSurface: Brush
        @Composable @ReadOnlyComposable get() = Brush.verticalGradient(GradientSurfaceStops)
    // Neutral specular sheen intentionally stays theme-independent; its surface is theme-aware.
    val GradientGlass = ApexPalette.GradientGlass
    val GradientAccent: Brush
        @Composable @ReadOnlyComposable get() = Brush.linearGradient(GradientAccentStops)
}
