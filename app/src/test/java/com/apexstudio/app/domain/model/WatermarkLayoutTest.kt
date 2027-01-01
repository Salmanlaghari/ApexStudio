package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkLayoutTest {
    private val boundaryTolerance = 0.0001f

    @Test
    fun `top left origin is at padding`() {
        val (x, y) = WatermarkLayout.origin(WatermarkPosition.TOP_LEFT, 0.05f, 0.2f, 0.1f)
        assertEquals(0.05f, x, 0.0001f)
        assertEquals(0.05f, y, 0.0001f)
    }

    @Test
    fun `top right origin is frame width minus box minus padding`() {
        val (x, y) = WatermarkLayout.origin(WatermarkPosition.TOP_RIGHT, 0.05f, 0.2f, 0.1f)
        assertEquals(1f - 0.2f - 0.05f, x, 0.0001f)
        assertEquals(0.05f, y, 0.0001f)
    }

    @Test
    fun `bottom left origin y is frame height minus box minus padding`() {
        val (x, y) = WatermarkLayout.origin(WatermarkPosition.BOTTOM_LEFT, 0.05f, 0.2f, 0.1f)
        assertEquals(0.05f, x, 0.0001f)
        assertEquals(1f - 0.1f - 0.05f, y, 0.0001f)
    }

    @Test
    fun `bottom right origin is frame minus box minus padding on both axes`() {
        val (x, y) = WatermarkLayout.origin(WatermarkPosition.BOTTOM_RIGHT, 0.05f, 0.2f, 0.1f)
        assertEquals(1f - 0.2f - 0.05f, x, 0.0001f)
        assertEquals(1f - 0.1f - 0.05f, y, 0.0001f)
    }

    @Test
    fun `centre origin is middle of remaining space`() {
        val (x, y) = WatermarkLayout.origin(WatermarkPosition.CENTRE, 0.05f, 0.2f, 0.1f)
        assertEquals((1f - 0.2f) / 2f, x, 0.0001f)
        assertEquals((1f - 0.1f) / 2f, y, 0.0001f)
    }

    @Test
    fun `origin never places the box outside the frame`() {
        val positions = listOf(
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT,
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT,
            WatermarkPosition.CENTRE
        )
        for (pos in positions) {
            val (x, y) = WatermarkLayout.origin(pos, 0.25f, 0.9f, 0.9f)
            assertTrue(
                "x out of range for $pos: $x",
                x >= 0f && (x <= 0.1f || x - 0.1f <= boundaryTolerance)
            )
            assertTrue(
                "y out of range for $pos: $y",
                y >= 0f && (y <= 0.1f || y - 0.1f <= boundaryTolerance)
            )
        }
    }

    @Test
    fun `baseBox scales with size multiplier`() {
        assertEquals(0.18f, WatermarkLayout.baseBox(1f), 0.0001f)
        assertEquals(0.09f, WatermarkLayout.baseBox(0.5f), 0.0001f)
        assertEquals(0.72f, WatermarkLayout.baseBox(4f), 0.0001f)
        assertEquals(0.045f, WatermarkLayout.baseBox(0.25f), 0.0001f)
    }
}
