package com.apexstudio.app.data.video

import org.junit.Assert.*
import org.junit.Test

class ApexVisionSoftwareHdrTest {

    @Test
    fun endpointsAreFixed() {
        assertEquals(0f, ApexVisionSoftwareHdr.toneMap(0f, 1f, 0.5f, 0.5f), 1e-4f)
        assertEquals(1f, ApexVisionSoftwareHdr.toneMap(1f, 1f, 0.5f, 0.5f), 1e-4f)
        // Strength 0 => identity regardless of lift/roll.
        assertEquals(0.3f, ApexVisionSoftwareHdr.toneMap(0.3f, 0f, 0.9f, 0.9f), 1e-4f)
    }

    @Test
    fun strengthZeroIsIdentity() {
        for (x in listOf(0f, 0.01f, 0.17f, 0.5f, 0.83f, 0.99f, 1f)) {
            assertEquals(x, ApexVisionSoftwareHdr.toneMap(x, 0f, 0.8f, 0.8f), 1e-4f)
        }
    }

    @Test
    fun toneMapIsMonotonicInLuma() {
        val settings = listOf(
            Triple(0f, 0f, 0f),
            Triple(0.6f, 0.5f, 0.3f),
            Triple(0.2f, 0.8f, 0.8f),
            Triple(1f, 0.3f, 0.9f)
        )
        settings.forEach { (strength, lift, roll) ->
            var prev = -1f
            for (i in 0..200) {
                val x = i / 200f
                val y = ApexVisionSoftwareHdr.toneMap(x, strength, lift, roll)
                assertTrue("non-monotonic at strength=$strength lift=$lift roll=$roll x=$x y=$y prev=$prev", y >= prev - 1e-4f)
                prev = y
            }
        }
    }

    @Test
    fun shadowLiftRaisesLowsAndHighlightRollOffLowersHighs() {
        val midLow = 0.2f
        val midHigh = 0.8f
        // Lift raises lows.
        assertTrue(
            ApexVisionSoftwareHdr.toneMap(midLow, 1f, 0.8f, 0f) >
                ApexVisionSoftwareHdr.toneMap(midLow, 1f, 0f, 0f)
        )
        // Roll-off lowers highs.
        assertTrue(
            ApexVisionSoftwareHdr.toneMap(midHigh, 1f, 0f, 0.8f) <
                ApexVisionSoftwareHdr.toneMap(midHigh, 1f, 0f, 0f)
        )
    }

    @Test
    fun lutHasFixedEndpointsAndMatchesToneMap() {
        val lut = ApexVisionSoftwareHdr.buildLut(0.7f, 0.4f, 0.6f)
        assertEquals(ApexVisionSoftwareHdr.LUT_SIZE, lut.size)
        assertEquals(0f, lut[0], 1e-4f)
        assertEquals(1f, lut[ApexVisionSoftwareHdr.LUT_SIZE - 1], 1e-4f)
        for (i in 0 until ApexVisionSoftwareHdr.LUT_SIZE step 17) {
            val expected = ApexVisionSoftwareHdr.toneMap(i / 255f, 0.7f, 0.4f, 0.6f)
            assertEquals(expected, lut[i], 1e-3f)
        }
    }

    @Test
    fun applyLutIsAllocationFreeAndClamped() {
        val lut = ApexVisionSoftwareHdr.buildLut(0.5f, 0.3f, 0.3f)
        // Out-of-range indices are clamped, never crash.
        assertEquals(lut[0], ApexVisionSoftwareHdr.applyLut(lut, -1), 1e-4f)
        assertEquals(lut[ApexVisionSoftwareHdr.LUT_SIZE - 1], ApexVisionSoftwareHdr.applyLut(lut, 999), 1e-4f)
        assertEquals(lut[100], ApexVisionSoftwareHdr.applyLut(lut, 100), 1e-4f)
    }

    @Test
    fun honestLabelNeverClaimsHardwareHdr() {
        assertEquals("Apex Vision (Software HDR)", ApexVisionSoftwareHdr.LABEL)
        assertFalse(ApexVisionSoftwareHdr.LABEL.contains("HDR10"))
        assertFalse(ApexVisionSoftwareHdr.LABEL.contains("Dolby"))
        assertTrue(ApexVisionSoftwareHdr.SOURCE_NOTE.contains("not hardware HDR"))
    }
}
