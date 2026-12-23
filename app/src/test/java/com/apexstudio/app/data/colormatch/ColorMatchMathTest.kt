package com.apexstudio.app.data.colormatch

import com.apexstudio.app.domain.model.ColorMatchProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ColorMatchMathTest {

    private fun dullClipStats(): ColorMatchMath.LabStats {
        val acc = ColorMatchMath.Accumulator()
        // Dull, low-contrast grey-brown frames.
        repeat(200) {
            acc.add(0.42f, 0.40f, 0.37f)
            acc.add(0.35f, 0.34f, 0.32f)
            acc.add(0.48f, 0.46f, 0.43f)
        }
        return acc.toStats()
    }

    private fun tealReferenceStats(): ColorMatchMath.LabStats {
        val acc = ColorMatchMath.Accumulator()
        repeat(200) {
            acc.add(0.08f, 0.55f, 0.55f)
            acc.add(0.10f, 0.48f, 0.50f)
            acc.add(0.04f, 0.62f, 0.60f)
        }
        return acc.toStats()
    }

    private fun tealProfile(): ColorMatchProfile {
        val source = dullClipStats()
        val reference = tealReferenceStats()
        return ColorMatchMath.buildProfile(
            source = source,
            reference = reference,
            referenceLabel = "test teal",
            swatches = emptyList(),
            id = "p1",
            name = "Teal test",
            createdAtMs = 0L
        )
    }

    @Test
    fun `dull clip graded toward a teal reference changes the palette`() {
        val profile = tealProfile()
        val input = floatArrayOf(0.42f, 0.40f, 0.37f)
        val output = ColorMatchMath.applyTransfer(input, profile, 1f)

        assertNotEquals(input[0], output[0], 0.005f)
        // Teal is high green + high blue with almost no red, so a real
        // match removes red and adds cyan. It must not dim the blue
        // channel: that would be a warm/orange grade, the opposite move.
        assertTrue("red channel should drop toward teal", output[0] < input[0] - 0.05f)
        assertTrue("green channel should rise toward teal", output[1] > input[1] + 0.05f)
        assertTrue("blue channel should rise toward teal", output[2] > input[2] + 0.05f)
        val labIn = ColorMatchMath.rgbToLab(input[0], input[1], input[2])
        val labOut = ColorMatchMath.rgbToLab(output[0], output[1], output[2])
        val refMean = profile.referenceMean
        val beforeDistance = abs(labIn[2] - refMean[2]) + abs(labIn[1] - refMean[1])
        val afterDistance = abs(labOut[2] - refMean[2]) + abs(labOut[1] - refMean[1])
        assertTrue("output should sit closer to the reference mean", afterDistance < beforeDistance)
        assertTrue("output chroma should land on the teal side", labOut[1] < 0f && labOut[2] <= 0f)
        // The chroma cap must keep the hue direction, not bend it.
        val shiftA = labOut[1] - labIn[1]
        val shiftB = labOut[2] - labIn[2]
        assertTrue("chroma shift should stay within the cap", kotlin.math.sqrt(shiftA * shiftA + shiftB * shiftB) <= 18.1f)
    }

    @Test
    fun `intensity zero returns the original pixel exactly`() {
        val profile = tealProfile()
        val input = floatArrayOf(0.33f, 0.51f, 0.27f)
        val output = ColorMatchMath.applyTransfer(input, profile, 0f)
        assertEquals(input[0], output[0], 1e-6f)
        assertEquals(input[1], output[1], 1e-6f)
        assertEquals(input[2], output[2], 1e-6f)
    }

    @Test
    fun `intensity blends between original and graded`() {
        val profile = tealProfile()
        val input = floatArrayOf(0.42f, 0.40f, 0.37f)
        val full = ColorMatchMath.applyTransfer(input, profile, 1f)
        val half = ColorMatchMath.applyTransfer(input, profile, 0.5f)
        val expectedBlue = input[2] + (full[2] - input[2]) * 0.5f
        assertEquals(expectedBlue, half[2], 0.01f)
    }

    @Test
    fun `skin tones keep their chroma under a teal reference`() {
        val profile = tealProfile()
        // A typical light skin tone (warm, slight red/yellow).
        val skin = floatArrayOf(0.86f, 0.68f, 0.56f)
        val before = ColorMatchMath.rgbToLab(skin[0], skin[1], skin[2])
        val afterRgb = ColorMatchMath.applyTransfer(skin, profile, 1f)
        val after = ColorMatchMath.rgbToLab(afterRgb[0], afterRgb[1], afterRgb[2])
        // Chroma (a/b) stays close to the original; the tone may shift.
        assertTrue("skin a-shift too large: ${after[1] - before[1]}", abs(after[1] - before[1]) < 6f)
        assertTrue("skin b-shift too large: ${after[2] - before[2]}", abs(after[2] - before[2]) < 6f)
        assertTrue("skin must not turn green (g > r)", afterRgb[1] <= afterRgb[0] + 0.02f)

        // A neutral non-skin pixel still receives the full palette move.
        val neutral = floatArrayOf(0.45f, 0.45f, 0.45f)
        val neutralOut = ColorMatchMath.applyTransfer(neutral, profile, 1f)
        val neutralBefore = ColorMatchMath.rgbToLab(neutral[0], neutral[1], neutral[2])
        val neutralAfter = ColorMatchMath.rgbToLab(neutralOut[0], neutralOut[1], neutralOut[2])
        assertTrue(
            abs(neutralAfter[1] - neutralBefore[1]) + abs(neutralAfter[2] - neutralBefore[2]) >
                abs(after[1] - before[1]) + abs(after[2] - before[2])
        )
    }

    @Test
    fun `cube LUT is a real 17-cubed grid that reproduces the transfer`() {
        val profile = tealProfile()
        val cube = ColorMatchMath.buildCube(profile, 1f, 17)
        val lines = cube.lines().filter { it.isNotBlank() && !it.startsWith("#") }
        assertEquals("LUT_3D_SIZE 17", lines[1])
        val data = lines.drop(4)
        assertEquals(17 * 17 * 17, data.size)
        // The last lattice point is (r,g,b) = (1,1,1) and must equal the transfer of white.
        val last = data.last().split(" ").map { it.toFloat() }
        val whiteOut = ColorMatchMath.applyTransfer(floatArrayOf(1f, 1f, 1f), profile, 1f)
        assertEquals(whiteOut[0], last[0], 0.002f)
        assertEquals(whiteOut[1], last[1], 0.002f)
        assertEquals(whiteOut[2], last[2], 0.002f)
    }

    @Test
    fun `profile survives JSON as part of a project clip config`() {
        val profile = tealProfile()
        val json = kotlinx.serialization.json.Json { encodeDefaults = true }
        val encoded = json.encodeToString(ColorMatchProfile.serializer(), profile)
        val decoded = json.decodeFromString(ColorMatchProfile.serializer(), encoded)
        assertEquals(profile.referenceMean, decoded.referenceMean)
        assertEquals(profile.sourceStd, decoded.sourceStd)
        assertTrue(decoded.isUsable)
    }
}
