package com.apexstudio.app.data.engine

import com.apexstudio.app.domain.model.HslAreaMask
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorGradingProcessorTest {

    private fun area(
        invert: Boolean = false,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        width: Float = 0.6f,
        height: Float = 0.6f,
        feather: Float = 0f,
        strength: Float = 1f,
        enabled: Boolean = true
    ) = HslAreaMask(
        enabled = enabled, centerX = centerX, centerY = centerY,
        width = width, height = height, feather = feather,
        shape = 0, invert = invert, strength = strength
    )

    @Test
    fun hslAreaInvertOffGradesOnlyInsideBox() {
        val a = area(invert = false)
        // Well inside the box -> full strength.
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 0.5f, 0.5f), 0f)
        // Well outside the box -> no grade.
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(a, 0f, 0f), 0f)
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(a, 1f, 1f), 0f)
    }

    @Test
    fun hslAreaInvertOnGradesOnlyOutsideBox() {
        val a = area(invert = true)
        // Well inside the box -> no grade.
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(a, 0.5f, 0.5f), 0f)
        // Well outside the box -> full strength.
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 0f, 0f), 0f)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 1f, 1f), 0f)
    }

    @Test
    fun hslAreaFeatherSoftensTheEdge() {
        val sharp = area(feather = 0f, invert = false)
        val soft = area(feather = 0.5f, invert = false)
        // Well inside the box -> full strength, sharp or soft.
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(sharp, 0.5f, 0.5f), 0f)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(soft, 0.5f, 0.5f), 0f)
        // Probe inside the feather falloff zone (dist in [1-feather, 1+feather]
        // = [0.5, 1.5] for feather 0.5): the soft mask is partial (soft edge)
        // while the sharp mask is still full at that point.
        val softEdge = ColorGradingProcessor.hslAreaMask(soft, 0.725f, 0.5f)
        assertTrue("soft edge should be partial, was $softEdge", softEdge > 0f && softEdge < 1f)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(sharp, 0.725f, 0.5f), 0f)
        // Far outside the box -> no grade for both.
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(sharp, 0f, 0f), 0f)
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(soft, 0f, 0f), 0f)
    }

    @Test
    fun hslAreaDisabledGradesWholeFrame() {
        val a = area(enabled = false)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 0f, 0f), 0f)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 1f, 1f), 0f)
    }
}
