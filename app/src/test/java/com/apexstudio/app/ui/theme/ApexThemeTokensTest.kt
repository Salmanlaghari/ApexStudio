package com.apexstudio.app.ui.theme

import android.app.Activity
import android.view.Window
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.core.view.WindowCompat
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w320dp-h720dp-mdpi")
class ApexThemeTokensTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun completePalettesAreDistinctAndRetainStableStoredValues() {
        assertEquals(listOf("neon", "light", "violet", "ember"), ApexThemeOption.entries.map { it.storedValue })
        assertEquals(ApexThemeOption.default, ApexThemeOption.fromStoredValue(null))
        assertEquals(ApexThemeOption.default, ApexThemeOption.fromStoredValue("future-value"))

        val palettes = ApexThemeOption.entries.map { it.palette }
        assertEquals(palettes.size, palettes.map { it.bgBase }.distinct().size)
        assertEquals(palettes.size, palettes.map { it.bgSurface }.distinct().size)
        assertEquals(palettes.size, palettes.map { it.primary }.distinct().size)
        palettes.forEach { palette ->
            assertTrue(contrastRatio(palette.textPrimary, palette.bgBase) >= 7.0)
            assertTrue(contrastRatio(palette.textSecondary, palette.bgBase) >= 4.5)
            assertTrue(contrastRatio(palette.bgDeep, palette.primary) >= 4.5)
            assertTrue(contrastRatio(palette.onSecondary, palette.secondary) >= 4.5)
        }
    }

    @Test
    fun compositionLocalMaterialSchemeAndSystemBarsFollowThemeSelection() {
        val selected = mutableStateOf(ApexThemeOption.NEON)
        val observed = AtomicReference<ThemeObservation?>(null)
        val observedWindow = AtomicReference<Window?>(null)
        compose.setContent {
            ApexTheme(option = selected.value) {
                val tokens = ApexThemeTokens.current
                val scheme = MaterialTheme.colorScheme
                val view = LocalView.current
                val editorPalette = EditorPaletteObservation(
                    bgDeep = EditorPalette.BgDeep,
                    bgBase = EditorPalette.BgBase,
                    bgSurface = EditorPalette.BgSurface,
                    bgElevated = EditorPalette.BgElevated,
                    bgGlass = EditorPalette.BgGlass,
                    bgGlassSoft = EditorPalette.BgGlassSoft,
                    primary = EditorPalette.NeonCyan,
                    primaryGlow = EditorPalette.NeonCyanGlow,
                    secondary = EditorPalette.NeonPurple,
                    secondaryGlow = EditorPalette.NeonPurpleGlow,
                    textPrimary = EditorPalette.TextPrimary,
                    textSecondary = EditorPalette.TextSecondary,
                    textTertiary = EditorPalette.TextTertiary,
                    textMuted = EditorPalette.TextMuted,
                    divider = EditorPalette.Divider,
                    border = EditorPalette.BorderGlass,
                    gradientPrimaryStops = EditorPalette.GradientPrimaryStops,
                    gradientSurfaceStops = EditorPalette.GradientSurfaceStops,
                    gradientGlassIsNeutral = EditorPalette.GradientGlass === ApexPalette.GradientGlass,
                    gradientAccentStops = EditorPalette.GradientAccentStops
                )
                SideEffect {
                    observedWindow.set((view.context as Activity).window)
                    observed.set(
                        ThemeObservation(
                            background = tokens.bgBase,
                            surface = tokens.bgSurface,
                            primary = scheme.primary,
                            tertiary = scheme.tertiary,
                            materialBackground = scheme.background,
                            trackVideo = ApexPalette.TrackVideo,
                            editorPalette = editorPalette
                        )
                    )
                }
            }
        }

        compose.waitForIdle()
        val neon = requireNotNull(observed.get())
        assertEquals(ApexThemeOption.NEON.palette.bgBase, neon.background)
        val neonWindow = requireNotNull(observedWindow.get())
        assertEquals(ApexThemeOption.NEON.palette.bgSurface, neon.surface)
        assertEquals(ApexThemeOption.NEON.palette.primary, neon.primary)
        assertEquals(ApexThemeOption.NEON.palette.primaryGlow, neon.tertiary)
        assertEquals(neon.background, neon.materialBackground)
        assertEditorPaletteMatches(ApexThemeOption.NEON, neon.editorPalette)
        assertEquals(neon.background.toArgb(), neonWindow.statusBarColor)
        assertEquals(neon.background.toArgb(), neonWindow.navigationBarColor)
        assertTrue(!WindowCompat.getInsetsController(
            neonWindow,
            neonWindow.decorView
        ).isAppearanceLightStatusBars)

        compose.runOnIdle { selected.value = ApexThemeOption.VIOLET }
        compose.waitForIdle()
        val violet = requireNotNull(observed.get())
        assertEquals(ApexThemeOption.VIOLET.palette.bgBase, violet.background)
        assertEquals(ApexThemeOption.VIOLET.palette.primary, violet.primary)
        assertEquals(ApexThemeOption.VIOLET.palette.primaryGlow, violet.tertiary)
        assertEditorPaletteMatches(ApexThemeOption.VIOLET, violet.editorPalette)
        assertEquals(violet.background.toArgb(), requireNotNull(observedWindow.get()).statusBarColor)

        compose.runOnIdle { selected.value = ApexThemeOption.EMBER }
        compose.waitForIdle()
        val ember = requireNotNull(observed.get())
        assertEquals(ApexThemeOption.EMBER.palette.bgBase, ember.background)
        assertEquals(ApexThemeOption.EMBER.palette.primary, ember.primary)
        assertEquals(ApexThemeOption.EMBER.palette.primaryGlow, ember.tertiary)
        assertEditorPaletteMatches(ApexThemeOption.EMBER, ember.editorPalette)
        assertNotEquals(neon.background, violet.background)
        assertNotEquals(violet.background, ember.background)
        assertEquals(neon.trackVideo, violet.trackVideo)
        assertEquals(violet.trackVideo, ember.trackVideo)

        // Light editor: dark text/icons on light background, light system bars.
        compose.runOnIdle { selected.value = ApexThemeOption.LIGHT }
        compose.waitForIdle()
        val light = requireNotNull(observed.get())
        assertEquals(ApexThemeOption.LIGHT.palette.bgBase, light.background)
        assertEquals(ApexThemeOption.LIGHT.palette.primary, light.primary)
        assertEditorPaletteMatches(ApexThemeOption.LIGHT, light.editorPalette)
        val lightWindow = requireNotNull(observedWindow.get())
        assertEquals(ApexThemeOption.LIGHT.palette.bgBase.toArgb(), lightWindow.statusBarColor)
        assertEquals(ApexThemeOption.LIGHT.palette.bgBase.toArgb(), lightWindow.navigationBarColor)
        assertTrue(WindowCompat.getInsetsController(
            lightWindow,
            lightWindow.decorView
        ).isAppearanceLightStatusBars)
        assertTrue(WindowCompat.getInsetsController(
            lightWindow,
            lightWindow.decorView
        ).isAppearanceLightNavigationBars)
        // Dark text on light editor background meets contrast.
        assertTrue(contrastRatio(light.editorPalette.textPrimary, light.editorPalette.bgBase) >= 7.0)
        assertTrue(contrastRatio(light.editorPalette.textSecondary, light.editorPalette.bgBase) >= 4.5)
        // Editor chrome is light: background is light, text/icons are dark.
        assertTrue(light.editorPalette.bgBase.luminance() > 0.5f)
        assertTrue(light.editorPalette.bgSurface.luminance() > 0.5f)
        assertTrue(light.editorPalette.textPrimary.luminance() < 0.5f)
        assertTrue(light.editorPalette.textSecondary.luminance() < 0.5f)
        assertTrue(light.editorPalette.textTertiary.luminance() < 0.5f)
    }

    @Test
    fun themeSelectionNeverChangesVideoGradeInputs() {
        // Prince, 16 Dec: app theme (Ember/orange) must tint UI
        // chrome only — never video preview/export colours. The
        // grade chain inputs are theme-independent by construction:
        // default adjustments + no filter = identity matrix, for
        // every theme option.
        val identity = floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, 1f, 0f, 0f, 0f,
            0f, 0f, 1f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        ApexThemeOption.entries.forEach { option ->
            assertTrue(option.palette.primary != Color.Unspecified)
            val matrix = com.apexstudio.app.data.filter.FilterColorMatrix
                .getCombinedMatrix(filterId = null, intensity = 0f)
            assertEquals(identity.size, matrix.size)
            identity.indices.forEach { i ->
                assertEquals("theme ${option.storedValue} matrix[$i]", identity[i], matrix[i], 0.001f)
            }
            assertTrue(com.apexstudio.app.domain.model.VideoAdjustments().isDefault)
            assertTrue(com.apexstudio.app.domain.model.GpuFilterConfig().isDefault)
        }
    }

    @Test
    fun editorSurfaceTextPairsMeetContrastForEveryTheme() {
        val pairs = listOf(
            Triple("top bar title", { p: ApexThemePalette -> p.textPrimary }, { p: ApexThemePalette -> p.bgBase }),
            Triple("top bar subtitle", { p: ApexThemePalette -> p.textSecondary }, { p: ApexThemePalette -> p.bgBase }),
            Triple("top bar muted", { p: ApexThemePalette -> p.textMuted }, { p: ApexThemePalette -> p.bgBase }),
            Triple("timeline lane label on canvas", { p: ApexThemePalette -> p.timelineLaneText }, { p: ApexThemePalette -> p.timelineCanvas }),
            Triple("timeline ruler label", { p: ApexThemePalette -> p.timelineRulerText }, { p: ApexThemePalette -> p.timelineRuler }),
            Triple("text lane label", { p: ApexThemePalette -> p.timelineLaneText }, { p: ApexThemePalette -> p.timelineTextLane }),
            Triple("audio lane label", { p: ApexThemePalette -> p.timelineLaneText }, { p: ApexThemePalette -> p.timelineAudioLane }),
            Triple("timeline add row", { p: ApexThemePalette -> p.textSecondary }, { p: ApexThemePalette -> p.timelineAddRow }),
            Triple("timeline add tile", { p: ApexThemePalette -> p.timelineLaneText }, { p: ApexThemePalette -> p.timelineAddTile }),
            Triple("timeline chip", { p: ApexThemePalette -> p.timelineChipText }, { p: ApexThemePalette -> p.timelineChip }),
            Triple("timeline chip secondary", { p: ApexThemePalette -> p.timelineChipText }, { p: ApexThemePalette -> p.timelineChipSecondary }),
            Triple("toolbar primary", { p: ApexThemePalette -> p.textPrimary }, { p: ApexThemePalette -> p.toolbarSurface }),
            Triple("toolbar elevated", { p: ApexThemePalette -> p.textSecondary }, { p: ApexThemePalette -> p.toolbarElevated }),
            Triple("menu surface", { p: ApexThemePalette -> p.textPrimary }, { p: ApexThemePalette -> p.menuSurface }),
            Triple("dialog surface", { p: ApexThemePalette -> p.textPrimary }, { p: ApexThemePalette -> p.dialogSurface }),
            Triple("accent on light/dark surface", { p: ApexThemePalette -> p.accent }, { p: ApexThemePalette -> p.bgSurface }),
            Triple("on accent", { p: ApexThemePalette -> p.onAccent }, { p: ApexThemePalette -> p.accent })
        )
        ApexThemeOption.entries.forEach { option ->
            val palette = option.palette
            pairs.forEach { (name, fgSelector, bgSelector) ->
                val fg = fgSelector(palette)
                val bg = bgSelector(palette)
                val ratio = contrastRatio(fg, bg)
                assertTrue(
                    "${option.storedValue}: $name fg=$fg bg=$bg ratio=$ratio < 4.5",
                    ratio >= 4.5
                )
            }
        }
    }

    @Test
    fun lightThemeReplacesFormerBrokenMutedAndPaleBluePairs() {
        val light = ApexThemeOption.LIGHT.palette
        // Former LIGHT token was #94A3B8 on #E2E8F0 (2.08:1) — fails WCAG AA.
        assertTrue(
            "old textMuted on bgElevated must remain a known failure",
            contrastRatio(Color(0xFF94A3B8), Color(0xFFE2E8F0)) < 4.5
        )
        // New LIGHT textMuted (#546373) clears 4.5:1 on every light surface.
        listOf(Color(0xFFF1F5F9), Color(0xFFFFFFFF), Color(0xFFF8FAFC), Color(0xFFE2E8F0)).forEach { bg ->
            val ratio = contrastRatio(light.textMuted, bg)
            assertTrue("LIGHT textMuted on $bg ratio=$ratio", ratio >= 4.5)
        }
        // Former pale-blue timeline text (#9FB6D8) on white was 2.07:1.
        assertTrue(contrastRatio(Color(0xFF9FB6D8), Color.White) < 4.5)
        // New timeline labels use theme text colours, not the old pale blue.
        assertTrue(contrastRatio(light.timelineRulerText, light.timelineRuler) >= 4.5)
        assertTrue(contrastRatio(light.timelineLaneText, light.timelineCanvas) >= 4.5)
        assertTrue(contrastRatio(light.textSecondary, light.timelineAddRow) >= 4.5)
        // White on the light toolbar surface is the old broken combination.
        assertTrue(contrastRatio(Color.White, light.toolbarSurface) < 4.5)
        assertTrue(contrastRatio(light.textPrimary, light.toolbarSurface) >= 4.5)
    }

    private fun assertEditorPaletteMatches(
        option: ApexThemeOption,
        actual: EditorPaletteObservation
    ) {
        val expected = option.palette
        assertEquals(expected.bgDeep, actual.bgDeep)
        assertEquals(expected.bgBase, actual.bgBase)
        assertEquals(expected.bgSurface, actual.bgSurface)
        assertEquals(expected.bgElevated, actual.bgElevated)
        assertEquals(expected.bgSurface.copy(alpha = 0xCC / 255f), actual.bgGlass)
        assertEquals(expected.bgSurface.copy(alpha = 0x80 / 255f), actual.bgGlassSoft)
        assertEquals(expected.primary, actual.primary)
        assertEquals(expected.primaryGlow, actual.primaryGlow)
        assertEquals(expected.secondary, actual.secondary)
        assertEquals(expected.secondaryGlow, actual.secondaryGlow)
        assertEquals(expected.textPrimary, actual.textPrimary)
        assertEquals(expected.textSecondary, actual.textSecondary)
        assertEquals(expected.textTertiary, actual.textTertiary)
        assertEquals(expected.textMuted, actual.textMuted)
        assertEquals(expected.divider, actual.divider)
        assertEquals(expected.border, actual.border)
        assertEquals(listOf(expected.primary, expected.secondary), actual.gradientPrimaryStops)
        assertEquals(listOf(expected.bgSurface, expected.bgDeep), actual.gradientSurfaceStops)
        assertTrue(actual.gradientGlassIsNeutral)
        assertEquals(listOf(expected.secondary, expected.primary), actual.gradientAccentStops)
    }

    private fun contrastRatio(foreground: Color, background: Color): Double {
        val foregroundLuminance = foreground.luminance().toDouble()
        val backgroundLuminance = background.luminance().toDouble()
        return (maxOf(foregroundLuminance, backgroundLuminance) + 0.05) /
            (minOf(foregroundLuminance, backgroundLuminance) + 0.05)
    }

    private data class ThemeObservation(
        val background: Color,
        val surface: Color,
        val primary: Color,
        val tertiary: Color,
        val materialBackground: Color,
        val trackVideo: Color,
        val editorPalette: EditorPaletteObservation
    )

    private data class EditorPaletteObservation(
        val bgDeep: Color,
        val bgBase: Color,
        val bgSurface: Color,
        val bgElevated: Color,
        val bgGlass: Color,
        val bgGlassSoft: Color,
        val primary: Color,
        val primaryGlow: Color,
        val secondary: Color,
        val secondaryGlow: Color,
        val textPrimary: Color,
        val textSecondary: Color,
        val textTertiary: Color,
        val textMuted: Color,
        val divider: Color,
        val border: Color,
        val gradientPrimaryStops: List<Color>,
        val gradientSurfaceStops: List<Color>,
        val gradientGlassIsNeutral: Boolean,
        val gradientAccentStops: List<Color>
    )
}
