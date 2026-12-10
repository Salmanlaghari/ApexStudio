package com.apexstudio.app.domain.color

import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoAdjustTest {

    private fun argb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    private fun statsOf(pixel: Int, count: Int = 1000): FrameColourStats =
        AutoAdjust.statsFromPixels(IntArray(count) { pixel })!!

    @Test
    fun `empty pixels yield no stats`() {
        assertNull(AutoAdjust.statsFromPixels(IntArray(0)))
        assertNull(AutoAdjust.mergeStats(emptyList()))
    }

    @Test
    fun `dark frame gets exposure and brightness lift`() {
        val stats = statsOf(argb(30, 30, 30))
        val out = AutoAdjust.correction(VideoAdjustments(), stats)
        assertTrue(out.exposure > 0f)
        assertTrue(out.brightness > 0f)
    }

    @Test
    fun `bright frame gets pulled down`() {
        val stats = statsOf(argb(235, 235, 235))
        val out = AutoAdjust.correction(VideoAdjustments(), stats)
        assertTrue(out.exposure < 0f)
        assertTrue(out.highlights < 0f)
    }

    @Test
    fun `flat grey frame gets contrast and saturation`() {
        val stats = statsOf(argb(118, 118, 118))
        val out = AutoAdjust.correction(VideoAdjustments(), stats)
        assertTrue("contrast ${out.contrast}", out.contrast > 1f)
        assertTrue("saturation ${out.saturation}", out.saturation > 1f)
    }

    @Test
    fun `warm cast is cooled and cool cast is warmed`() {
        val warm = AutoAdjust.correction(VideoAdjustments(), statsOf(argb(180, 110, 60)))
        val cool = AutoAdjust.correction(VideoAdjustments(), statsOf(argb(60, 110, 180)))
        assertTrue(warm.temperature < 0f)
        assertTrue(cool.temperature > 0f)
    }

    @Test
    fun `strength zero is a no-op and half strength is gentler`() {
        val stats = statsOf(argb(30, 30, 30))
        assertEquals(
            VideoAdjustments(),
            AutoAdjust.correction(VideoAdjustments(), stats, strength = 0f)
        )
        val half = AutoAdjust.correction(VideoAdjustments(), stats, strength = 0.5f)
        val full = AutoAdjust.correction(VideoAdjustments(), stats, strength = 1f)
        assertTrue(half.exposure in 0f..full.exposure)
    }

    @Test
    fun `pathological frames stay inside adjustment ranges`() {
        listOf(argb(0, 0, 0), argb(255, 255, 255), argb(255, 0, 0)).forEach { pixel ->
            val out = AutoAdjust.autoEnhance(VideoAdjustments(), statsOf(pixel))
            assertTrue(out.exposure in -1f..1f)
            assertTrue(out.brightness in -1f..1f)
            assertTrue(out.contrast in 0.2f..2f)
            assertTrue(out.saturation in 0f..2f)
            assertTrue(out.temperature in -1f..1f)
            assertTrue(out.tint in -1f..1f)
            assertTrue(out.clarity in -1f..1f)
            assertTrue(out.sharpness in 0f..1f)
        }
    }

    @Test
    fun `auto enhance adds clarity sharpness over plain correction`() {
        val stats = statsOf(argb(90, 95, 100))
        val plain = AutoAdjust.correction(VideoAdjustments(), stats)
        val enhanced = AutoAdjust.autoEnhance(VideoAdjustments(), stats)
        assertTrue(enhanced.clarity > plain.clarity)
        assertTrue(enhanced.sharpness > plain.sharpness)
        assertTrue(enhanced.contrast >= plain.contrast)
    }

    @Test
    fun `colour match steers toward reference`() {
        val target = statsOf(argb(50, 50, 70))
        val reference = statsOf(argb(170, 140, 110))
        val out = AutoAdjust.colourMatch(VideoAdjustments(), target, reference)
        assertTrue(out.exposure > 0f)
        assertTrue(out.temperature > 0f)
        // Matching a frame to itself is (nearly) a no-op.
        val same = AutoAdjust.colourMatch(VideoAdjustments(), target, target)
        assertEquals(0f, same.exposure, 0.001f)
        assertEquals(0f, same.temperature, 0.001f)
    }

    @Test
    fun `merge weights by sample count`() {
        val dark = statsOf(argb(0, 0, 0), count = 300)
        val bright = statsOf(argb(255, 255, 255), count = 100)
        val merged = AutoAdjust.mergeStats(listOf(dark, bright))
        assertNotNull(merged)
        assertEquals(0.25f, merged!!.meanLuma, 0.01f)
        assertEquals(400, merged.sampleCount)
    }

    @Test
    fun `histogram percentiles track tonal spread`() {
        val pixels = IntArray(1000) { i ->
            val v = (i * 255 / 999)
            argb(v, v, v)
        }
        val stats = AutoAdjust.statsFromPixels(pixels)!!
        assertTrue(stats.shadowLuma < 0.1f)
        assertTrue(stats.highlightLuma > 0.9f)
        assertTrue(stats.tonalSpread > 0.8f)
    }
}
