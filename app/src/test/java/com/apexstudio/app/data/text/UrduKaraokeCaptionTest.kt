package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.TextOverlayKaraoke
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UrduKaraokeCaptionTest {

    @Test
    fun testUrduRtlDetection() {
        val urduOverlay = TextOverlay.of(text = "ہم دیکھیں گے").copy(captionLanguage = "ur")
        assertTrue(CaptionRtl.isRtl(urduOverlay))

        val romanOverlay = TextOverlay.of(text = "hum dekhein ge").copy(captionLanguage = "ur-Latn")
        org.junit.Assert.assertFalse(CaptionRtl.isRtl(romanOverlay))

        val sindhiOverlay = TextOverlay.of(text = "سنڌ سلامت").copy(captionLanguage = "sd")
        assertTrue(CaptionRtl.isRtl(sindhiOverlay))
    }

    @Test
    fun testUrduKaraokeExportParity() {
        val phrase = "ہم دیکھیں گے"
        val overlay = TextOverlay.of(text = phrase).copy(
            x = 0.5f,
            y = 0.8f,
            captionLanguage = "ur",
            fontFamily = "urdu_nastaliq",
            colorArgb = 0xFFFFFFFFL,
            highlightColorArgb = 0xFFFFFF00L,
            highlightStartUtf16 = 3,
            highlightEndUtf16 = 9,
            highlightSourceFingerprint = TextOverlayKaraoke.fingerprint(phrase)
        )

        val bitmap = TextSpriteRenderer.render(listOf(overlay), 1080, 1920)
        assertNotNull(bitmap)
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)

        val nonTransparent = pixels.count { (it ushr 24 and 0xff) > 30 }
        assertTrue("Rendered Urdu overlay must have visible pixels, found $nonTransparent", nonTransparent > 100)
        bitmap.recycle()
    }

    @Test
    fun testMultiLineKaraokeHighlightExport() {
        val phrase = "ہم دیکھیں گے\nلازم ہے کہ ہم بھی دیکھیں گے"
        val overlay = TextOverlay.of(text = phrase).copy(
            x = 0.5f,
            y = 0.7f,
            captionLanguage = "ur",
            fontFamily = "urdu_nastaliq",
            colorArgb = 0xFFFFFFFFL,
            highlightColorArgb = 0xFF00FFFFL,
            highlightStartUtf16 = 0,
            highlightEndUtf16 = 2,
            highlightSourceFingerprint = TextOverlayKaraoke.fingerprint(phrase)
        )

        val bitmap = TextSpriteRenderer.render(listOf(overlay), 720, 1280)
        assertNotNull(bitmap)
        bitmap.recycle()
    }
}
