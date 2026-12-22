package com.apexstudio.app.data.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.apexstudio.app.domain.model.HslAreaMask
import com.apexstudio.app.domain.model.HslBandAdjustment
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorGradingProcessorTest {

    // A selective HSL grade that visibly changes coloured pixels so the
    // area mask can be observed: desaturate everything by half.
    private val grade = SelectiveHslAdjustments(
        all = HslBandAdjustment(saturation = -0.5f)
    )

    private fun area(
        invert: Boolean = false,
        centerX: Float = 0.5f,
        centerY: Float = 0.5f,
        width: Float = 1.0f,
        height: Float = 1.0f,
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
        // Just inside the box edge: sharp is full, soft is partial.
        val edgeInside = 0.501f
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(sharp, edgeInside, 0.5f), 0f)
        val softEdge = ColorGradingProcessor.hslAreaMask(soft, edgeInside, 0.5f)
        assertTrue("soft edge should be partial, was $softEdge", softEdge > 0f && softEdge < 1f)
        // Far outside both are zero.
        assertEquals(0f, ColorGradingProcessor.hslAreaMask(soft, 0f, 0f), 0f)
    }

    @Test
    fun hslAreaDisabledGradesWholeFrame() {
        val a = area(enabled = false)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 0f, 0f), 0f)
        assertEquals(1f, ColorGradingProcessor.hslAreaMask(a, 1f, 1f), 0f)
    }

    @Test
    fun processAppliesGradeOnlyInsideTheBoxWhenInvertOff() {
        val bitmap = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)
        // All pixels start red.
        for (y in 0 until 3) for (x in 0 until 3) bitmap.setPixel(x, y, Color.RED)

        val a = area(invert = false, centerX = 0.5f, centerY = 0.5f, width = 0.6f, height = 0.6f, strength = 1f)
        val params = com.apexstudio.app.data.engine.ColorGradingProcessor.ColorParams(
            selectiveHsl = grade, hslArea = a
        )
        val out = ColorGradingProcessor.process(bitmap, params)

        // Centre pixel lies inside the box -> desaturated (changed from red).
        assertTrue("centre should be desaturated inside the box",
            isGreyish(out.getPixel(1, 1)) || !isRed(out.getPixel(1, 1)))
        // Corner pixel lies outside the box -> unchanged red.
        assertTrue("corner should stay red outside the box", isRed(out.getPixel(0, 0)))
        assertTrue("corner should stay red outside the box", isRed(out.getPixel(2, 2)))
    }

    @Test
    fun processAppliesGradeOnlyOutsideTheBoxWhenInvertOn() {
        val bitmap = Bitmap.createBitmap(3, 3, Bitmap.Config.ARGB_8888)
        for (y in 0 until 3) for (x in 0 until 3) bitmap.setPixel(x, y, Color.RED)

        val a = area(invert = true, centerX = 0.5f, centerY = 0.5f, width = 0.6f, height = 0.6f, strength = 1f)
        val params = com.apexstudio.app.data.engine.ColorGradingProcessor.ColorParams(
            selectiveHsl = grade, hslArea = a
        )
        val out = ColorGradingProcessor.process(bitmap, params)

        // Centre pixel lies inside the box -> unchanged red (invert on).
        assertTrue("centre should stay red inside the box (invert on)", isRed(out.getPixel(1, 1)))
        // Corner pixel lies outside the box -> desaturated (changed from red).
        assertTrue("corner should be desaturated outside the box (invert on)",
            isGreyish(out.getPixel(0, 0)) || !isRed(out.getPixel(0, 0)))
    }

    private fun isRed(pixel: Int): Boolean =
        Color.red(pixel) > 150 && Color.green(pixel) < 80 && Color.blue(pixel) < 80

    private fun isGreyish(pixel: Int): Boolean =
        (Color.red(pixel) - Color.green(pixel)).absoluteValue < 40 &&
            (Color.green(pixel) - Color.blue(pixel)).absoluteValue < 40
}
