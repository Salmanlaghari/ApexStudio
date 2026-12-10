package com.apexstudio.app.data.text

import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit tests for [TextStyleMath] — the shared preview/export style geometry. */
class TextStyleMathTest {

    private val h = 1000f

    @Test
    fun `defaults reproduce legacy shadow offset radius and stroke`() {
        val (dx, dy) = TextStyleMath.shadowOffsetPx(h, 45f, 1f)
        assertEquals(4f, dx, 0.01f)
        assertEquals(4f, dy, 0.01f)
        assertEquals(15f, TextStyleMath.shadowRadiusPx(h, 1f), 0.01f)
        assertEquals(8f, TextStyleMath.strokeWidthPx(h, 1f), 0.01f)
        assertEquals(12f, TextStyleMath.pillPadXPx(h, 1f), 0.01f)
        assertEquals(8f, TextStyleMath.pillPadYPx(h, 1f), 0.01f)
        assertEquals(12f, TextStyleMath.pillRadiusPx(h, 1f), 0.01f)
    }

    @Test
    fun `shadow angle cardinal directions`() {
        val east = TextStyleMath.shadowOffsetPx(h, 0f, 1f)
        assertEquals(5.657f, east.first, 0.01f)
        assertEquals(0f, east.second, 0.01f)
        val south = TextStyleMath.shadowOffsetPx(h, 90f, 1f)
        assertEquals(0f, south.first, 0.01f)
        assertEquals(5.657f, south.second, 0.01f)
        val west = TextStyleMath.shadowOffsetPx(h, 180f, 1f)
        assertEquals(-5.657f, west.first, 0.01f)
        val north = TextStyleMath.shadowOffsetPx(h, 270f, 1f)
        assertEquals(-5.657f, north.second, 0.01f)
    }

    @Test
    fun `zero distance and negative scales coerce to zero`() {
        val (dx, dy) = TextStyleMath.shadowOffsetPx(h, 45f, 0f)
        assertEquals(0f, dx, 0.001f)
        assertEquals(0f, dy, 0.001f)
        assertEquals(0f, TextStyleMath.shadowRadiusPx(h, -1f), 0.001f)
        assertEquals(0f, TextStyleMath.glowRadiusPx(h, 0f), 0.001f)
        assertEquals(0f, TextStyleMath.strokeWidthPx(h, 0f), 0.001f)
        assertEquals(0f, TextStyleMath.pillRadiusPx(h, -2f), 0.001f)
    }

    @Test
    fun `scales multiply the base fractions`() {
        assertEquals(24f, TextStyleMath.strokeWidthPx(h, 3f), 0.01f)
        assertEquals(30f, TextStyleMath.shadowRadiusPx(h, 2f), 0.01f)
        assertEquals(44f, TextStyleMath.glowRadiusPx(h, 2f), 0.01f)
        assertEquals(24f, TextStyleMath.pillPadXPx(h, 2f), 0.01f)
    }
}
