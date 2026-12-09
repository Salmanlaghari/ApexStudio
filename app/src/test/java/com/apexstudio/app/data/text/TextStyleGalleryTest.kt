package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 4B: curated style gallery integrity. */
class TextStyleGalleryTest {

    @Test
    fun `gallery has at least 12 styles with unique ids`() {
        assertTrue(TextStyleGallery.styles.size >= 12)
        assertEquals(
            TextStyleGallery.styles.size,
            TextStyleGallery.styles.map { it.id }.toSet().size
        )
    }

    @Test
    fun `every gallery font key is a bundled OFL family`() {
        // Core registry keys + fonts.json manifest keys (family name,
        // lowercased alphanumerics) — the same derivation TextFontRegistry uses.
        val known = setOf(
            "sans", "serif", "monospace", "cursive",
            "poppins", "montserrat", "bebas", "anton", "script",
            "archivoblack", "righteous", "bungee", "titanone", "alfaslabone",
            "russoone", "orbitron", "audiowide", "monoton", "pacifico",
            "dancingscript", "caveat", "shadowsintolight", "kalam",
            "indieflower", "gochihand", "amaticsc", "playfairdisplay",
            "merriweather", "lora", "dmserifdisplay", "abrilfatface",
            "cinzel", "cormorantgaramond", "zillazlab", "inter", "opensans",
            "lato", "nunito", "quicksand", "rubik", "worksans", "dmsans",
            "fredoka", "baloo2", "sigmarone"
        )
        for (style in TextStyleGallery.styles) {
            assertTrue(
                "unknown font key ${style.fontFamily} in ${style.id}",
                style.fontFamily in known
            )
        }
    }

    @Test
    fun `gallery covers glow pill gradient and heavy stroke looks`() {
        assertTrue(TextStyleGallery.styles.count { it.glowColorArgb != null } >= 3)
        assertTrue(TextStyleGallery.styles.count { it.bgArgb != null } >= 4)
        assertTrue(TextStyleGallery.styles.count { it.gradientStartArgb != null } >= 3)
        assertTrue(TextStyleGallery.styles.count { it.strokeWidthScale >= 2f } >= 2)
    }

    @Test
    fun `applyTo replaces style but preserves words timing position and animation`() {
        val original = TextOverlay(
            id = "keep-id", text = "My own words",
            x = 0.3f, y = 0.7f, sizeScale = 1.4f,
            startMs = 1000L, endMs = 9000L,
            animationType = "POP_SPRING", animationDurationMs = 750L,
            outroAnimationType = "FADE_OUT", outroAnimationDurationMs = 500L,
            rotationDeg = 12f, opacity = 0.8f
        )
        val styled = TextStyleGallery.find("style_neon_glow")!!.applyTo(original)
        assertEquals("style_neon_glow", styled.presetId)
        assertEquals(0xFF00E5FFL, styled.glowColorArgb)
        assertEquals("My own words", styled.text)
        assertEquals("keep-id", styled.id)
        assertEquals(0.3f, styled.x, 0.001f)
        assertEquals(0.7f, styled.y, 0.001f)
        assertEquals(1.4f, styled.sizeScale, 0.001f)
        assertEquals(1000L, styled.startMs)
        assertEquals(9000L, styled.endMs)
        assertEquals("POP_SPRING", styled.animationType)
        assertEquals("FADE_OUT", styled.outroAnimationType)
        assertEquals(12f, styled.rotationDeg, 0.001f)
        assertEquals(0.8f, styled.opacity, 0.001f)
        assertNotNull(TextStyleGallery.find("style_comic_pow"))
        assertNull(TextStyleGallery.find("style_does_not_exist"))
    }
}
