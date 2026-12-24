package com.apexstudio.app.data.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSheetPolicyTest {

    // -------- Estimated file size: duration x bitrate --------

    @Test fun estimatedSizeUsesRenderedDurationTimesBitrate() {
        // 10 s at 20 Mbps = 200 Mbit = 25 MB (decimal, same units as Mbps).
        assertEquals(25_000_000L, estimateExportFileSizeBytes(10_000L, 20))
        // 60 s at 5 Mbps = 37.5 MB.
        assertEquals(37_500_000L, estimateExportFileSizeBytes(60_000L, 5))
        // Doubling duration or bitrate doubles the estimate.
        assertEquals(50_000_000L, estimateExportFileSizeBytes(20_000L, 20))
        assertEquals(50_000_000L, estimateExportFileSizeBytes(10_000L, 40))
        // 4K typical long export: 2 min at 100 Mbps = 1.5 GB.
        assertEquals(1_500_000_000L, estimateExportFileSizeBytes(120_000L, 100))
    }

    @Test fun estimatedSizeIsUnavailableForInvalidInputs() {
        assertNull(estimateExportFileSizeBytes(0L, 20))
        assertNull(estimateExportFileSizeBytes(-1_000L, 20))
        assertNull(estimateExportFileSizeBytes(10_000L, 0))
        assertNull(estimateExportFileSizeBytes(10_000L, -5))
    }

    @Test fun bitrateChoicesMatchTheRequestedListAndRecommendedMarker() {
        assertEquals(listOf(5, 10, 20, 50, 100), EXPORT_SHEET_BITRATES)
        assertEquals(5, recommendedBitrateMbps("480P", 30))
        assertEquals(10, recommendedBitrateMbps("720P", 30))
        assertEquals(20, recommendedBitrateMbps("1080P", 60))
        assertEquals(50, recommendedBitrateMbps("1440P", 30))
        assertEquals(100, recommendedBitrateMbps("4K", 60))
        EXPORT_SHEET_RESOLUTIONS.forEach { choice ->
            assertTrue(
                "${choice.canonical} recommended bitrate must be one of the buttons",
                recommendedBitrateMbps(choice.canonical, 30) in EXPORT_SHEET_BITRATES
            )
        }
    }

    // -------- Watermark on/off states --------

    @Test fun watermarkIsOnByDefault() {
        assertTrue(WatermarkState().enabled)
    }

    @Test fun cancelledOrUnconfirmedShareLeavesWatermarkOn() {
        val start = WatermarkState(enabled = true)
        val cancelled = watermarkAfterShareResult(start, shareResultOk = false)
        assertTrue(cancelled.enabled)
        assertEquals(start, cancelled)
    }

    @Test fun confirmedShareRemovesWatermarkForThisExport() {
        val start = WatermarkState(enabled = true)
        val removed = watermarkAfterShareResult(start, shareResultOk = true)
        assertFalse(removed.enabled)
        // A cancelled share afterwards does not silently restore or further change it.
        assertEquals(removed, watermarkAfterShareResult(removed, shareResultOk = false))
    }

    // -------- Unsupported resolution fallback --------

    @Test fun supportedResolutionStaysAndHasNoMessage() {
        val fallback = nearestSupportedResolution("1080P", setOf("480P", "720P", "1080P"))
        assertEquals("1080P", fallback.effective)
        assertNull(fallback.message)
    }

    @Test fun unsupported4KFallsBackToNearestLowerSupportedResolution() {
        val fallback = nearestSupportedResolution("4K", setOf("480P", "720P", "1080P"))
        assertEquals("1080P", fallback.effective)
        assertNotNull(fallback.message)
        assertTrue(fallback.message!!.contains("4K"))
        assertTrue(fallback.message!!.contains("1080p"))
    }

    @Test fun unsupported2KUsesLowerEvenWhen4KIsSupported() {
        val fallback = nearestSupportedResolution("1440P", setOf("480P", "720P", "1080P", "4K"))
        assertEquals("1080P", fallback.effective)
        assertNotNull(fallback.message)
    }

    @Test fun stored8KUsesHighestVerifiedSheetResolution() {
        val fallback = nearestSupportedResolution("8K", setOf("480P", "720P", "1080P", "4K"))
        assertEquals("4K", fallback.effective)
        assertNotNull(fallback.message)
    }

    @Test fun noSupportedResolutionBlocksInsteadOfInventingOne() {
        val fallback = nearestSupportedResolution("4K", emptySet())
        assertNull(fallback.effective)
        assertNotNull(fallback.message)
    }

    @Test fun unverifiedEncoderHides2KAnd4KSo4KIsNeverFaked() {
        val unverified = EncoderCapabilitySnapshot(
            verified = false,
            supportedResolutions = setOf("4K"),
            supportedFpsByResolution = mapOf("4K" to setOf(120))
        )
        val allowed = sheetSupportedResolutions(unverified)
        assertEquals(setOf("480P", "720P", "1080P"), allowed)
        assertFalse("4K" in allowed)
        val fallback = nearestSupportedResolution("4K", allowed)
        assertEquals("1080P", fallback.effective)
        assertNotNull(fallback.message)
    }

    @Test fun verifiedEncoderOffersOnlyVerifiedResolutions() {
        val verified = EncoderCapabilitySnapshot(
            verified = true,
            supportedResolutions = setOf("480P", "720P", "1080P"),
            supportedFpsByResolution = mapOf(
                "1080P" to setOf(24, 25, 30, 50, 60)
            )
        )
        assertEquals(setOf("480P", "720P", "1080P"), sheetSupportedResolutions(verified))
    }

    // -------- Frame rate capability --------

    @Test fun baseFrameRatesAlwaysListedAndHighRatesOnlyWhenSupported() {
        val noHigh = EncoderCapabilitySnapshot(
            verified = true,
            supportedResolutions = setOf("1080P"),
            supportedFpsByResolution = mapOf("1080P" to setOf(24, 25, 30, 50, 60))
        )
        val choices = exportFpsChoices(noHigh, "1080P")
        assertEquals(listOf(24, 25, 30, 50, 60), choices.base)
        assertTrue(choices.high.isEmpty())

        val withHigh = noHigh.copy(
            supportedFpsByResolution = mapOf("1080P" to setOf(24, 25, 30, 50, 60, 120))
        )
        val highChoices = exportFpsChoices(withHigh, "1080P")
        assertEquals(listOf(120), highChoices.high)
        assertTrue(90 in highChoices.unsupported)
        assertFalse(120 in highChoices.unsupported)
    }

    @Test fun fpsSupportIsCheckedAgainstTheSelectedResolution() {
        val capability = EncoderCapabilitySnapshot(
            verified = true,
            supportedResolutions = setOf("1080P", "4K"),
            supportedFpsByResolution = mapOf(
                "1080P" to setOf(24, 25, 30, 50, 60, 90, 120),
                "4K" to setOf(24, 25, 30, 50, 60)
            )
        )
        assertTrue(isExportFpsSupported(capability, "1080P", 120))
        assertFalse(isExportFpsSupported(capability, "4K", 120))
        assertTrue(isExportFpsSupported(capability, "4K", 60))
        // Unverified capability never offers 90/120.
        assertFalse(isExportFpsSupported(capability.copy(verified = false), "1080P", 120))
        assertTrue(isExportFpsSupported(capability.copy(verified = false), "1080P", 30))
    }

    @Test fun frameCadenceDisclosureStatesRepeatNotInterpolation() {
        val note = exportFrameCadenceDisclosure(60)
        assertTrue(note.contains("repeat"))
        assertTrue(note.contains("No interpolation"))
        val blend = exportFrameCadenceDisclosure(60, ultraSmooth = true)
        assertTrue(blend.contains("blended"))
        assertTrue(blend.contains("not optical flow"))
    }

    @Test fun exportClockFormatsElapsedAndRemainingTime() {
        assertEquals("00:00", formatExportClock(0L))
        assertEquals("01:05", formatExportClock(65_400L))
        assertEquals("00:00", formatExportClock(-500L))
    }
}
