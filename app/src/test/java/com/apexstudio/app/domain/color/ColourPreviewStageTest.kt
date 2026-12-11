package com.apexstudio.app.domain.color

import com.apexstudio.app.data.filter.FilterColorMatrix
import com.apexstudio.app.domain.model.VideoAdjustments
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Regression (Prince, 11 Dec 2026): Colour Adjust sliders looked dead
 * in preview and Auto enhance killed the preview. The preview chain
 * now rebuilds only when the grade's structural shape flips (matrix
 * stage on/off, shader stage on/off) and reads live values per frame
 * otherwise. These tests pin the structural contract that decision
 * relies on, plus proof the saturation matrix actually moves colour.
 */
class ColourPreviewStageTest {

    @Test
    fun `default adjustments need no grade stage`() {
        val adjustments = VideoAdjustments()
        assertTrue(adjustments.isDefault)
        assertFalse(adjustments.hasNonMatrixAdjustments)
    }

    @Test
    fun `saturation slider is matrix stage only`() {
        val adjustments = VideoAdjustments(saturation = 0.74f)
        assertFalse(adjustments.isDefault)
        assertFalse(adjustments.hasNonMatrixAdjustments)
    }

    @Test
    fun `moving saturation further does not flip structural shape`() {
        val before = VideoAdjustments(saturation = 0.74f)
        val after = VideoAdjustments(saturation = 1.6f)
        assertTrue(before.isDefault == after.isDefault)
        assertTrue(before.hasNonMatrixAdjustments == after.hasNonMatrixAdjustments)
    }

    @Test
    fun `auto enhance adds the shader stage exactly once`() {
        val stats = FrameColourStats(
            meanLuma = 0.4f,
            shadowLuma = 0.05f,
            highlightLuma = 0.85f,
            meanRed = 0.45f,
            meanGreen = 0.4f,
            meanBlue = 0.35f,
            meanSaturation = 0.3f,
            sampleCount = 1000
        )
        val enhanced = AutoAdjust.autoEnhance(VideoAdjustments(saturation = 0.74f), stats, 1f)
        assertFalse(enhanced.isDefault)
        assertTrue(enhanced.hasNonMatrixAdjustments)
        // Re-applying keeps the same structural shape: no second rebuild.
        val again = AutoAdjust.autoEnhance(enhanced, stats, 1f)
        assertTrue(again.hasNonMatrixAdjustments == enhanced.hasNonMatrixAdjustments)
    }

    @Test
    fun `saturation matrix visibly desaturates a colour pixel`() {
        fun applyMatrix(matrix: FloatArray, r: Float, g: Float, b: Float): Triple<Float, Float, Float> {
            fun row(i: Int) = matrix[i] * r + matrix[i + 1] * g + matrix[i + 2] * b +
                matrix[i + 3] * 255f + matrix[i + 4]
            return Triple(row(0), row(5), row(10))
        }
        // Vivid blue shirt pixel, 0..255 scale.
        val (r, g, b) = Triple(60f, 180f, 220f)
        val neutral = applyMatrix(
            FilterColorMatrix.getCombinedMatrix(adjustments = VideoAdjustments()), r, g, b
        )
        val desaturated = applyMatrix(
            FilterColorMatrix.getCombinedMatrix(
                adjustments = VideoAdjustments(saturation = 0.2f)
            ), r, g, b
        )
        val neutralSpread = maxOf(neutral.first, neutral.second, neutral.third) -
            minOf(neutral.first, neutral.second, neutral.third)
        val desatSpread = maxOf(desaturated.first, desaturated.second, desaturated.third) -
            minOf(desaturated.first, desaturated.second, desaturated.third)
        assertTrue("saturation 0.2 must narrow channel spread", desatSpread < neutralSpread * 0.5f)
        assertTrue(abs(neutral.first - r) < 1f)
    }
}
