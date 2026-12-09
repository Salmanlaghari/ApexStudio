package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Wave 4B: new in/out animation presets + style-field model defaults. */
class TextAnimEngineWave4Test {

    private fun overlay(
        animationType: String = "NONE",
        outroAnimationType: String = "NONE",
        startMs: Long = 0L,
        endMs: Long = 5000L
    ) = TextOverlay(
        id = "w4",
        text = "Hello",
        animationType = animationType,
        animationDurationMs = 800L,
        outroAnimationType = outroAnimationType,
        outroAnimationDurationMs = 600L,
        startMs = startMs,
        endMs = endMs
    )

    @Test
    fun `SLIDE_LEFT enters from the right and settles at identity`() {
        val o = overlay(animationType = "SLIDE_LEFT")
        assertTrue(TextAnimEngine.compute(o, 0L).transXFrac > 0.05f)
        val end = TextAnimEngine.compute(o, 800L)
        assertEquals(0f, end.transXFrac, 0.001f)
        assertEquals(1f, end.alpha, 0.001f)
    }

    @Test
    fun `SLIDE_RIGHT enters from the left`() {
        val o = overlay(animationType = "SLIDE_RIGHT")
        assertTrue(TextAnimEngine.compute(o, 0L).transXFrac < -0.05f)
        assertEquals(0f, TextAnimEngine.compute(o, 800L).transXFrac, 0.001f)
    }

    @Test
    fun `ZOOM_IN starts scaled down and DROP_IN starts above`() {
        val zoom = TextAnimEngine.compute(overlay(animationType = "ZOOM_IN"), 0L)
        assertEquals(0.6f, zoom.scaleX, 0.01f)
        assertEquals(1f, TextAnimEngine.compute(overlay(animationType = "ZOOM_IN"), 800L).scaleX, 0.001f)
        val drop = TextAnimEngine.compute(overlay(animationType = "DROP_IN"), 0L)
        assertTrue(drop.transYFrac < -0.05f)
        assertEquals(0f, TextAnimEngine.compute(overlay(animationType = "DROP_IN"), 800L).transYFrac, 0.02f)
    }

    @Test
    fun `new outros are identity before the outro window and animated inside it`() {
        for (type in listOf("SLIDE_UP", "SLIDE_LEFT_OUT", "ZOOM_OUT", "BLUR_OUT")) {
            val o = overlay(outroAnimationType = type)
            val before = TextAnimEngine.compute(o, 1000L)
            assertEquals("before $type", 1f, before.alpha, 0.001f)
            assertEquals("before $type", 0f, before.blurFrac, 0.001f)
            val mid = TextAnimEngine.compute(o, 4700L)
            assertNotEquals("mid $type must be animated", TextAnimEngine.State.Identity, mid)
        }
    }

    @Test
    fun `BLUR_OUT ends fully blurred and transparent`() {
        val o = overlay(outroAnimationType = "BLUR_OUT")
        val end = TextAnimEngine.compute(o, 5000L)
        assertEquals(0f, end.alpha, 0.001f)
        assertTrue(end.blurFrac > 0.03f)
    }

    @Test
    fun `legacy JSON without style fields deserialises to legacy defaults`() {
        val legacy = Json.decodeFromString<TextOverlay>("""{"id":"legacy","text":"Old"}""")
        assertEquals(1f, legacy.strokeWidthScale, 0.001f)
        assertEquals(45f, legacy.shadowAngleDeg, 0.001f)
        assertEquals(1f, legacy.shadowDistanceScale, 0.001f)
        assertEquals(1f, legacy.shadowBlurScale, 0.001f)
        assertEquals(1f, legacy.shadowOpacity, 0.001f)
        assertEquals(null, legacy.glowColorArgb)
        assertEquals(1f, legacy.glowBlurScale, 0.001f)
        assertEquals(1f, legacy.bgPaddingScale, 0.001f)
        assertEquals(1f, legacy.bgCornerRadiusScale, 0.001f)
        assertEquals(1f, legacy.bgOpacity, 0.001f)
    }

    @Test
    fun `style fields round trip through JSON`() {
        val styled = overlay().copy(
            strokeWidthScale = 2.5f,
            shadowAngleDeg = 135f,
            shadowOpacity = 0.5f,
            glowColorArgb = 0xFF00E5FFL,
            bgPaddingScale = 1.8f,
            bgCornerRadiusScale = 0f,
            bgOpacity = 0.7f
        )
        assertEquals(styled, Json.decodeFromString<TextOverlay>(Json.encodeToString(styled)))
    }
}
