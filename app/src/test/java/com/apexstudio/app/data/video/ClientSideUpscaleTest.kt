package com.apexstudio.app.data.video

import android.graphics.Bitmap
import android.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ClientSideUpscaleTest {

    @Test
    fun supportedScales_areTwoAndFour() {
        assertTrue(ClientSideUpscale.supportedScales.contains(2))
        assertTrue(ClientSideUpscale.supportedScales.contains(4))
        assertFalse(ClientSideUpscale.supportedScales.contains(3))
    }

    @Test
    fun enhanceOptions_scaleLabel_describesFactorAndBackend() {
        assertEquals("2× (client-side)", EnhanceOptions(scale = 2).scaleLabel())
        assertEquals("3× (AI model)", EnhanceOptions(scale = 3).scaleLabel())
        assertEquals("4× (client-side)", EnhanceOptions(scale = 4).scaleLabel())
    }

    @Test
    fun enhanceOptions_isAiModel_trueOnlyFor3x() {
        assertTrue(EnhanceOptions(scale = 3).isAiModel())
        assertFalse(EnhanceOptions(scale = 2).isAiModel())
        assertFalse(EnhanceOptions(scale = 4).isAiModel())
    }

    @Test
    fun enhanceOptions_normalize_coercesScaleTo2_3_4() {
        assertEquals(2, EnhanceOptions(scale = 2).normalized().scale)
        assertEquals(4, EnhanceOptions(scale = 4).normalized().scale)
        assertEquals(3, EnhanceOptions(scale = 5).normalized().scale)
        assertEquals(3, EnhanceOptions(scale = 1).normalized().scale)
        assertEquals(3, EnhanceOptions().normalized().scale)
    }

    @Test
    fun upscaleBitmap_2x_doublesDimensions() {
        val source = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val result = ClientSideUpscale.upscaleBitmap(source, 2)
        assertNotNull(result)
        assertEquals(200, result.width)
        assertEquals(200, result.height)
        // Original is untouched.
        assertEquals(100, source.width)
        assertEquals(100, source.height)
    }

    @Test
    fun upscaleBitmap_4x_quadruplesDimensions() {
        val source = Bitmap.createBitmap(50, 80, Bitmap.Config.ARGB_8888)
        val result = ClientSideUpscale.upscaleBitmap(source, 4)
        assertNotNull(result)
        assertEquals(200, result.width)
        assertEquals(320, result.height)
    }

    @Test
    fun upscaleBitmap_copiesPixelContent() {
        val source = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
        source.setPixel(0, 0, Color.RED)
        source.setPixel(1, 1, Color.BLUE)
        val result = ClientSideUpscale.upscaleBitmap(source, 2)
        // Bilinear resampling preserves exact source corners and blends interior pixels.
        assertEquals(Color.RED, result.getPixel(0, 0))
        assertEquals(Color.BLUE, result.getPixel(3, 3))
        assertNotEquals(Color.RED, result.getPixel(1, 1))
        assertNotEquals(Color.BLUE, result.getPixel(2, 2))
    }

    @Test(expected = IllegalArgumentException::class)
    fun upscaleBitmap_unsupportedScale_throws() {
        val source = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        ClientSideUpscale.upscaleBitmap(source, 3)
    }
}
