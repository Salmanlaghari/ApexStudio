package com.apexstudio.app.ai.motiontracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class TemplateTrackerTest {

    private val width = 64
    private val height = 48

    /** Deterministic textured frame with a distinct patch placed at ([patchX], [patchY]). */
    private fun frameWithPatch(patchX: Int, patchY: Int, patchSize: Int = 12): FloatArray {
        val random = Random(42)
        val frame = FloatArray(width * height) { random.nextFloat() * 0.3f }
        val patchRandom = Random(7)
        val patch = FloatArray(patchSize * patchSize) { patchRandom.nextFloat() }
        for (y in 0 until patchSize) {
            for (x in 0 until patchSize) {
                frame[(patchY + y) * width + (patchX + x)] = patch[y * patchSize + x]
            }
        }
        return frame
    }

    private fun trackerFrom(frame: FloatArray, patchX: Int, patchY: Int, patchSize: Int = 12): TemplateTracker {
        val out = FloatArray(patchSize * patchSize)
        for (y in 0 until patchSize) {
            for (x in 0 until patchSize) {
                out[y * patchSize + x] = frame[(patchY + y) * width + (patchX + x)]
            }
        }
        return TemplateTracker(out, patchSize, patchSize)
    }

    @Test
    fun `translated patch is found at the exact offset`() {
        val seedFrame = frameWithPatch(10, 10)
        val tracker = trackerFrom(seedFrame, 10, 10)
        val movedFrame = frameWithPatch(20, 14)
        val result = tracker.search(movedFrame, width, height, 16f, 16f, radiusPx = 16, threshold = 0.65f)
        assertNotNull(result)
        val (centre, score) = result!!
        assertEquals(26f, centre.first, 1.5f)
        assertEquals(20f, centre.second, 1.5f)
        assertTrue(score > 0.9f)
    }

    @Test
    fun `unrelated frame scores below threshold`() {
        val seedFrame = frameWithPatch(10, 10)
        val tracker = trackerFrom(seedFrame, 10, 10)
        val random = Random(99)
        val noise = FloatArray(width * height) { random.nextFloat() }
        assertNull(tracker.search(noise, width, height, 16f, 16f, radiusPx = 16, threshold = 0.65f))
    }

    @Test
    fun `flat template is degenerate`() {
        val flat = TemplateTracker(FloatArray(16) { 0.5f }, 4, 4)
        assertEquals(0f, flat.templateStdDev, 0.0001f)
        assertNull(flat.search(FloatArray(width * height) { 0.5f }, width, height, 10f, 10f, 8, 0.65f))
    }

    @Test
    fun `search radius excludes a far identical patch`() {
        val seedFrame = frameWithPatch(8, 8)
        val tracker = trackerFrom(seedFrame, 8, 8)
        // Same patch texture, but far outside the search window around the prediction.
        val farFrame = frameWithPatch(48, 32)
        assertNull(tracker.search(farFrame, width, height, 14f, 14f, radiusPx = 6, threshold = 0.65f))
    }

    @Test
    fun `luminance conversion is rec601`() {
        val white = TemplateTracker.luminanceOf(intArrayOf(0xFFFFFFFF.toInt()))
        assertEquals(1f, white[0], 0.01f)
        val black = TemplateTracker.luminanceOf(intArrayOf(0xFF000000.toInt()))
        assertEquals(0f, black[0], 0.01f)
    }
}
