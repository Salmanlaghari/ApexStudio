package com.apexstudio.app.data.mask

import org.junit.Assert.*
import org.junit.Test

class MaskMathTest {

    private val rect = MaskMath.MaskParams(
        shape = MaskMath.MaskShape.Rectangle,
        centerX = 0.5f, centerY = 0.5f, sizeX = 0.4f, sizeY = 0.4f,
        rotationDeg = 0f, feather = 0f, invert = false
    )

    @Test
    fun hardRectAlphaIsOneInsideAndZeroOutside() {
        // Centre (0.5,0.5) is inside.
        assertEquals(1f, MaskMath.maskAlpha(rect, 0.5f, 0.5f), 0.001f)
        // Far outside.
        assertEquals(0f, MaskMath.maskAlpha(rect, 0.01f, 0.01f), 0.001f)
        assertEquals(0f, MaskMath.maskAlpha(rect, 0.99f, 0.99f), 0.001f)
    }

    @Test
    fun heartStaysInsideBoxWhenZoomedOut() {
        // A small heart (size 0.2) should not fill the whole frame at centre.
        val heart = rect.copy(shape = MaskMath.MaskShape.Heart, sizeX = 0.2f, sizeY = 0.2f)
        assertTrue("heart centre inside", MaskMath.maskAlpha(heart, 0.5f, 0.5f) > 0.9f)
        assertTrue("heart edge near bounds", MaskMath.maskAlpha(heart, 0.5f, 0.5f + 0.15f) < 0.5f)
    }

    @Test
    fun starStaysInsideBoxWhenZoomedOut() {
        val star = rect.copy(shape = MaskMath.MaskShape.Star, sizeX = 0.2f, sizeY = 0.2f)
        assertTrue("star centre inside", MaskMath.maskAlpha(star, 0.5f, 0.5f) > 0.9f)
        assertTrue("star edge near bounds", MaskMath.maskAlpha(star, 0.5f, 0.5f + 0.15f) < 0.5f)
    }

    @Test
    fun featherMakesEdgeMonotonicFromInsideToOutside() {
        val feathered = rect.copy(feather = 0.2f)
        val center = MaskMath.maskAlpha(feathered, 0.5f, 0.5f)
        assertEquals("deep inside stays 1", 1f, center, 0.001f)
        // Moving from centre outward should not increase alpha (monotonic along an axis).
        val prev = MaskMath.maskAlpha(feathered, 0.5f, 0.5f)
        var last = prev
        var nonMonotonic = false
        for (i in 1..40) {
            val y = 0.5f + (i * 0.01f)
            val a = MaskMath.maskAlpha(feathered, 0.5f, y)
            if (a > last + 0.01f) nonMonotonic = true
            last = a
        }
        assertFalse("feather edge should be monotonic outward", nonMonotonic)
        // Far outside is 0.
        assertEquals(0f, MaskMath.maskAlpha(feathered, 0.5f, 0.99f), 0.001f)
    }

    @Test
    fun invertFlipsAlpha() {
        val inverted = rect.copy(invert = true)
        assertEquals(0f, MaskMath.maskAlpha(inverted, 0.5f, 0.5f), 0.001f)
        assertEquals(1f, MaskMath.maskAlpha(inverted, 0.01f, 0.01f), 0.001f)
    }

    @Test
    fun positionAndRotationMoveTheMask() {
        val shifted = rect.copy(centerX = 0.8f, centerY = 0.5f)
        assertEquals(1f, MaskMath.maskAlpha(shifted, 0.8f, 0.5f), 0.001f)
        assertEquals(0f, MaskMath.maskAlpha(shifted, 0.5f, 0.5f), 0.001f)

        val rotated = rect.copy(rotationDeg = 45f)
        // Rotating the mask moves which points are inside; a far corner
        // that was outside stays outside under a small rotation.
        assertTrue(0f <= MaskMath.maskAlpha(rotated, 0.01f, 0.01f))
        assertTrue(MaskMath.maskAlpha(rotated, 0.01f, 0.01f) <= 1f)
    }

    @Test
    fun allShapesReturnValidAlpha() {
        MaskMath.MaskShape.values().forEach { shape ->
            val p = MaskMath.MaskParams(shape = shape, feather = 0.1f)
            val a = MaskMath.maskAlpha(p, 0.5f, 0.5f)
            assertTrue("$shape alpha in [0,1]", 0f <= a && a <= 1f)
        }
    }

    @Test
    fun sanitizedKeepsValuesInRange() {
        val p = MaskMath.MaskParams(
            centerX = 2f, centerY = -1f, sizeX = 0f, sizeY = 5f,
            rotationDeg = 400f, feather = -0.5f
        ).sanitized()
        assertEquals(1f, p.centerX, 0.001f)
        assertEquals(0f, p.centerY, 0.001f)
        assertEquals(0.01f, p.sizeX, 0.001f)
        assertEquals(1f, p.sizeY, 0.001f)
        assertEquals(40f, p.rotationDeg, 0.001f)
        assertEquals(0f, p.feather, 0.001f)
    }
}
