package com.apexstudio.app.data.captions

import com.apexstudio.app.data.text.CaptionRtl
import com.apexstudio.app.domain.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionStylesScreenshotGridTest {

    @Test
    fun `original 5 curated presets remain unchanged and screenshot adds 8 unique looks`() {
        assertEquals(5, CaptionStyles.presets.size)
        assertEquals(8, CaptionStyles.screenshotPresets.size)
        assertEquals(13, CaptionStyles.allPresets.size)
        val uniqueIds = CaptionStyles.allPresets.map { it.id }.toSet()
        assertEquals(CaptionStyles.allPresets.size, uniqueIds.size)
    }

    @Test
    fun `find resolves every screenshot preset and returns null for unknown id`() {
        CaptionStyles.screenshotPresets.forEach { preset ->
            val found = CaptionStyles.find(preset.id)
            assertNotNull("Expected find(${preset.id}) to resolve", found)
            assertEquals(preset.id, found!!.id)
        }
        assertNull(CaptionStyles.find("does_not_exist"))
        assertEquals(CaptionStyles.CLASSIC_ID, CaptionStyles.orClassic("does_not_exist").id)
    }

    @Test
    fun `applyTo copies italic stroke glow shadow and box properties identically for export`() {
        val base = TextOverlay.of(text = "Sample", presetId = "caption_auto")

        val cyan = CaptionStyles.find(CaptionStyles.CYAN_GLOW_POP_ID)!!.applyTo(base)
        assertEquals(CaptionStyles.CYAN_GLOW_POP_ID, cyan.captionStyleId)
        assertTrue(cyan.isItalic)
        assertEquals(0xFF00E5FFL, cyan.glowColorArgb)
        assertEquals(0xFF062A2EL, cyan.strokeColorArgb)
        assertNull(cyan.bgArgb)

        val blueBox = CaptionStyles.find(CaptionStyles.ELECTRIC_BLUE_PILL_ID)!!.applyTo(base)
        assertEquals(0xF02563EBL, blueBox.bgArgb)
        assertEquals(0xFFFFFFFFL, blueBox.colorArgb)

        val yellow = CaptionStyles.find(CaptionStyles.YELLOW_OUTLINE_POP_ID)!!.applyTo(base)
        assertEquals(0xFFFACC15L, yellow.colorArgb)
        assertEquals(0xFF111111L, yellow.strokeColorArgb)
        assertTrue(yellow.strokeWidthScale > 1f)

        val purple = CaptionStyles.find(CaptionStyles.PURPLE_ACTIVE_BOX_ID)!!.applyTo(base)
        assertEquals(0xFF7C3AEDL, purple.highlightColorArgb)
        assertEquals(0xD97C3AEDL, purple.bgArgb)
    }

    @Test
    fun `urdu script and ur locale render RTL while Roman Urdu stays LTR`() {
        val urdu = TextOverlay.of(text = "السلام علیکم دوستو", presetId = "caption_auto")
            .copy(captionLanguage = "ur")
        assertTrue(CaptionRtl.isRtl(urdu))

        val romanUrdu = TextOverlay.of(text = "Assalam o alaikum dosto", presetId = "caption_auto")
            .copy(captionLanguage = "ur-Latn")
        assertFalse(CaptionRtl.isRtl(romanUrdu))
    }
}
