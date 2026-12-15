package com.apexstudio.app.data.adjust

import com.apexstudio.app.domain.model.HslBandAdjustment
import com.apexstudio.app.domain.model.SelectiveHslAdjustments
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class SelectiveHslMathTest {
    private val output = FloatArray(3)

    @Test
    fun neutralHslPreservesTheInputExactly() {
        val input = floatArrayOf(0.12f, 0.47f, 0.91f)
        SelectiveHslMath.apply(input[0], input[1], input[2], SelectiveHslAdjustments(), output)
        assertArrayEquals(input, output, 0f)
    }

    @Test
    fun redHueShiftMovesRedToYellowAndLeavesGreenOutsideTheSelectedRange() {
        val settings = SelectiveHslAdjustments(red = HslBandAdjustment(hueShift = 60f))
        SelectiveHslMath.apply(1f, 0f, 0f, settings, output)
        assertArrayEquals(floatArrayOf(1f, 1f, 0f), output, 0.0001f)

        SelectiveHslMath.apply(0f, 1f, 0f, settings, output)
        assertArrayEquals(floatArrayOf(0f, 1f, 0f), output, 0.0001f)
    }

    @Test
    fun saturationAndLightnessAreClampedAndHueWrapsAroundTheWheel() {
        SelectiveHslMath.apply(
            1f, 0f, 0f,
            SelectiveHslAdjustments(red = HslBandAdjustment(saturation = -1f)),
            output
        )
        // Full manual range (Prince, 15 Dec 2026): saturation -100%
        // poora grey kare, +100% poora tez — slider manual hai.
        assertArrayEquals(floatArrayOf(0.5f, 0.5f, 0.5f), output, 0.0001f)

        SelectiveHslMath.apply(
            1f, 0f, 0f,
            SelectiveHslAdjustments(red = HslBandAdjustment(lightness = 0.25f)),
            output
        )
        assertArrayEquals(floatArrayOf(1f, 0.5f, 0.5f), output, 0.0001f)

        SelectiveHslMath.apply(
            1f, 0f, 0f,
            SelectiveHslAdjustments(red = HslBandAdjustment(hueShift = -30f)),
            output
        )
        assertArrayEquals(floatArrayOf(1f, 0f, 0.5f), output, 0.0001f)
    }

    @Test
    fun allBandChangesEveryColourAtFullSaturation() {
        // Sab rang (All): cyan pixel bhi badle, sirf red nahi —
        // circle fit karke saturation 100% par rang lazmi badle.
        val settings = SelectiveHslAdjustments(all = HslBandAdjustment(saturation = -1f))
        SelectiveHslMath.apply(0f, 1f, 1f, settings, output)
        assertArrayEquals(floatArrayOf(0.5f, 0.5f, 0.5f), output, 0.0001f)
        SelectiveHslMath.apply(0.8f, 0.5f, 0.3f, settings, output)
        assertArrayEquals(floatArrayOf(0.55f, 0.55f, 0.55f), output, 0.0001f)
    }

    @Test
    fun cyanAndBlueBandsShiftColorsAtTheirCenters() {
        val settings = SelectiveHslAdjustments(
            cyan = HslBandAdjustment(hueShift = 60f),
            blue = HslBandAdjustment(hueShift = 60f)
        )
        SelectiveHslMath.apply(0f, 1f, 1f, settings, output)
        assertArrayEquals(floatArrayOf(0f, 0f, 1f), output, 0.0001f)

        SelectiveHslMath.apply(0f, 0f, 1f, settings, output)
        assertArrayEquals(floatArrayOf(1f, 0f, 1f), output, 0.0001f)
    }

    @Test
    fun redBandWrapsAcrossZeroAndHasZeroWeightAtSixtyDegrees() {
        val settings = SelectiveHslAdjustments(red = HslBandAdjustment(hueShift = 60f))
        SelectiveHslMath.apply(1f, 0f, 0.5f, settings, output)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f), output, 0.0001f)

        SelectiveHslMath.apply(1f, 1f, 0f, settings, output)
        assertArrayEquals(floatArrayOf(1f, 1f, 0f), output, 0.0001f)
    }
}
