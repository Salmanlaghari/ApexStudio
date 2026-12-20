package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTemplateCatalogTest {

    private val allowedFonts = setOf(
        "sans", "serif", "monospace", "cursive", "poppins", "montserrat", "bebas", "anton", "script",
        "abrilfatface", "alfaslabone", "amaticsc", "archivoblack", "audiowide", "baloo2", "bungee",
        "caveat", "cinzel", "cormorantgaramond", "dancingscript", "dmsans", "dmserifdisplay",
        "fredoka", "gochihand", "indieflower", "inter", "kalam", "lato", "lora", "merriweather",
        "monoton", "nunito", "opensans", "orbitron", "pacifico", "playfairdisplay", "quicksand",
        "righteous", "rubik", "russoone", "shadowsintolight", "sigmarone", "titanone", "worksans",
        "zillaslab"
    )

    private val allowedIntros = setOf(
        "NONE", "FADE_IN", "SLIDE_UP", "SLIDE_LEFT", "SLIDE_RIGHT", "SLIDE_BOUNCE",
        "POP_SPRING", "ZOOM_IN", "DROP_IN", "TYPEWRITER", "BLUR_IN", "GLITCH_IN",
        "SPIN_IN", "WAVE_IN", "PULSE", "BOUNCE"
    )

    private val allowedOutros = setOf(
        "NONE", "FADE_OUT", "SLIDE_DOWN", "SLIDE_LEFT_OUT", "SHRINK", "BLUR_OUT", "ZOOM_OUT"
    )

    @Test
    fun upgradedLibraryHasOver500UniqueItems() {
        assertEquals(360, TextPresetEngine.presets.size)
        assertEquals(100, TextTemplateCatalog.templates.size)
        assertEquals(60, TextTemplateCatalog.intros.size)
        assertEquals(60, TextTemplateCatalog.outros.size)
        assertTrue(TextTemplateCatalog.totalLibraryCount >= 500)

        assertEquals(TextPresetEngine.presets.size, TextPresetEngine.presets.map { it.id }.toSet().size)
        assertEquals(TextTemplateCatalog.allPacks.size, TextTemplateCatalog.allPacks.map { it.id }.toSet().size)
    }

    @Test
    fun allPresetsAndPacksUseValidFontsAndAnimations() {
        TextPresetEngine.presets.forEach { preset ->
            assertTrue("Unknown font '${preset.fontFamily}' on ${preset.id}", preset.fontFamily in allowedFonts)
            assertTrue("Blank name on ${preset.id}", preset.name.isNotBlank())
        }
        assertTrue("Expected gradients on upgraded presets", TextPresetEngine.presets.any { it.gradientStartArgb != null && it.gradientEndArgb != null })
        assertTrue("Expected glows on upgraded presets", TextPresetEngine.presets.any { it.glowColorArgb != null })

        TextTemplateCatalog.allPacks.forEach { pack ->
            assertTrue("Unknown font '${pack.fontFamily}' on ${pack.id}", pack.fontFamily in allowedFonts)
            assertTrue("Unknown intro '${pack.introAnim}' on ${pack.id}", pack.introAnim in allowedIntros)
            assertTrue("Unknown outro '${pack.outroAnim}' on ${pack.id}", pack.outroAnim in allowedOutros)
            assertTrue("Blank text on ${pack.id}", pack.defaultText.isNotBlank())
        }
    }

    @Test
    fun presetsAndPacksPreserveOverlayTimingWhenApplied() {
        val base = TextOverlay(id = "ov-1", text = "Custom", startMs = 500L, endMs = 4500L)
        val cinematic = TextPresetEngine.getPresetsForCategory("Cinematic").first()
        val styled = cinematic.applyTo(base)
        assertEquals("ov-1", styled.id)
        assertEquals("Custom", styled.text)
        assertEquals(500L, styled.startMs)
        assertEquals(4500L, styled.endMs)
        assertEquals(cinematic.id, styled.presetId)

        val intro = TextTemplateCatalog.intros.first()
        val appliedIntro = intro.toOverlay(startMs = 0L, endMs = 3000L)
        assertEquals(intro.id, appliedIntro.presetId)
        assertTrue(appliedIntro.isActiveAt(1500L))
        assertFalse(appliedIntro.isActiveAt(3500L))
    }
}
