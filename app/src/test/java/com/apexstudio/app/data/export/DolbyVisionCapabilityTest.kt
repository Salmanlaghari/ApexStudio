package com.apexstudio.app.data.export

import com.apexstudio.app.domain.model.HdrOutputMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DolbyVisionCapabilityTest {

    @After
    fun tearDown() {
        DolbyVisionCapability.clearCacheForTests()
    }

    private fun defaultRequest(
        resolution: String = "1080P",
        aspectRatio: String = "16:9",
        fps: Int = 30,
        bitrateBps: Int = 18_000_000
    ) = HdrCapabilityRequest(resolution, aspectRatio, fps, bitrateBps)

    private fun dvEncoder(
        codecName: String = "c2.qti.dv.encoder",
        hardwareAccelerated: Boolean = true,
        profiles: Set<Int> = setOf(DvConstants.DV_PROFILE_DVHE_ST, DvConstants.DV_PROFILE_DVHE_STN),
        colorFormats: Set<Int> = setOf(DvConstants.COLOR_FORMAT_SURFACE, DvConstants.COLOR_FORMAT_YUV_P010),
        supportsSizeAndRate: Boolean = true,
        bitrateMin: Int = 1_000_000,
        bitrateMax: Int = 100_000_000
    ) = HdrEncoderCandidate(
        mimeType = DOLBY_VISION_MIME,
        codecName = codecName,
        hardwareAccelerated = hardwareAccelerated,
        profiles = profiles,
        colorFormats = colorFormats,
        supportsSizeAndRate = supportsSizeAndRate,
        bitrateMin = bitrateMin,
        bitrateMax = bitrateMax
    )

    private fun hevcEncoder(
        codecName: String = "c2.qti.hevc.encoder",
        hardwareAccelerated: Boolean = true,
        profiles: Set<Int> = setOf(DvConstants.HEVC_PROFILE_MAIN_10, DvConstants.HEVC_PROFILE_MAIN_10_HDR10),
        supportsSizeAndRate: Boolean = true,
        bitrateMin: Int = 1_000_000,
        bitrateMax: Int = 80_000_000
    ) = HdrEncoderCandidate(
        mimeType = HEVC_MIME,
        codecName = codecName,
        hardwareAccelerated = hardwareAccelerated,
        profiles = profiles,
        colorFormats = setOf(DvConstants.COLOR_FORMAT_SURFACE),
        supportsSizeAndRate = supportsSizeAndRate,
        bitrateMin = bitrateMin,
        bitrateMax = bitrateMax
    )

    @Test
    fun noDolbyVisionEncoderReturnsUnsupportedAndNeverClaimsSupport() {
        val result = evaluateDolbyVisionCapability(
            request = defaultRequest(),
            candidates = listOf(hevcEncoder())
        )
        assertTrue(result is DolbyVisionAvailability.Unsupported)
        val reason = (result as DolbyVisionAvailability.Unsupported).reason
        assertTrue("Expected clear missing-encoder message: $reason", reason.contains("video/dolby-vision"))
    }

    @Test
    fun hardwareDolbyVisionProfileEightIsPreferredOverSoftwareAndProfileFive() {
        val sw = dvEncoder(
            codecName = "c2.android.dv.sw",
            hardwareAccelerated = false,
            profiles = setOf(DvConstants.DV_PROFILE_DVHE_ST)
        )
        val hwP5 = dvEncoder(
            codecName = "c2.vendor.dv.p5",
            hardwareAccelerated = true,
            profiles = setOf(DvConstants.DV_PROFILE_DVHE_STN)
        )
        val hwP8 = dvEncoder(
            codecName = "c2.vendor.dv.p8",
            hardwareAccelerated = true,
            profiles = setOf(DvConstants.DV_PROFILE_DVHE_ST)
        )
        val result = evaluateDolbyVisionCapability(
            request = defaultRequest(),
            candidates = listOf(sw, hwP5, hwP8)
        )
        assertTrue(result is DolbyVisionAvailability.Supported)
        val supported = result as DolbyVisionAvailability.Supported
        assertEquals("c2.vendor.dv.p8", supported.plan.codecName)
        assertEquals(DOLBY_VISION_MIME, supported.plan.mimeType)
        assertEquals(DvConstants.DV_PROFILE_DVHE_ST, supported.profile)
        assertEquals(DvConstants.COLOR_STANDARD_BT2020, supported.colorStandard)
        assertEquals(DvConstants.COLOR_TRANSFER_ST2084, supported.colorTransfer)
        assertTrue(supported.hardwareAccelerated)
        assertTrue(supported.profileLabel.contains("Profile 8"))
    }

    @Test
    fun unsupportedSizeRateOrBitrateOrMissingTenBitBlocksDolbyVision() {
        val badSize = evaluateDolbyVisionCapability(
            defaultRequest(resolution = "4K", fps = 120),
            listOf(dvEncoder(supportsSizeAndRate = false))
        )
        assertTrue(badSize is DolbyVisionAvailability.Unsupported)
        assertTrue((badSize as DolbyVisionAvailability.Unsupported).reason.contains("120 fps"))

        val badBitrate = evaluateDolbyVisionCapability(
            defaultRequest(bitrateBps = 90_000_000),
            listOf(dvEncoder(bitrateMin = 5_000_000, bitrateMax = 40_000_000))
        )
        assertTrue(badBitrate is DolbyVisionAvailability.Unsupported)
        assertTrue((badBitrate as DolbyVisionAvailability.Unsupported).reason.contains("outside"))

        val noTenBit = evaluateDolbyVisionCapability(
            defaultRequest(),
            listOf(dvEncoder(colorFormats = setOf(0x15))) // NV12 only, no surface/P010
        )
        assertTrue(noTenBit is DolbyVisionAvailability.Unsupported)
        assertTrue((noTenBit as DolbyVisionAvailability.Unsupported).reason.contains("10-bit"))

        val photoBlocked = evaluateDolbyVisionCapability(
            defaultRequest(),
            listOf(dvEncoder()),
            isPhotoExport = true
        )
        assertTrue(photoBlocked is DolbyVisionAvailability.Unsupported)
    }

    @Test
    fun honestFallbackSelectsHighestTrulySupportedNonDolbyVisionMode() {
        val hdr10Snap = evaluateHdrExportCapabilities(
            defaultRequest(),
            listOf(hevcEncoder(profiles = setOf(DvConstants.HEVC_PROFILE_MAIN_10_HDR10, DvConstants.HEVC_PROFILE_MAIN_10))),
            DisplayHdrSnapshot()
        )
        assertTrue(hdr10Snap.dolbyVision is DolbyVisionAvailability.Unsupported)
        assertEquals(HdrOutputMode.HDR10, selectHonestHdrFallback(hdr10Snap))
        assertEquals(listOf(HdrOutputMode.HDR10, HdrOutputMode.HLG, HdrOutputMode.SDR), hdr10Snap.availableFallbacks)
        assertFalse(hdr10Snap.isModeSupported(HdrOutputMode.DOLBY_VISION))

        val hlgOnlySnap = evaluateHdrExportCapabilities(
            defaultRequest(),
            listOf(hevcEncoder(profiles = setOf(DvConstants.HEVC_PROFILE_MAIN_10))),
            DisplayHdrSnapshot()
        )
        assertEquals(HdrOutputMode.HLG, selectHonestHdrFallback(hlgOnlySnap))
        assertEquals(listOf(HdrOutputMode.HLG, HdrOutputMode.SDR), hlgOnlySnap.availableFallbacks)

        val sdrOnlySnap = evaluateHdrExportCapabilities(
            defaultRequest(),
            emptyList(),
            DisplayHdrSnapshot()
        )
        assertEquals(HdrOutputMode.SDR, selectHonestHdrFallback(sdrOnlySnap))
        assertEquals(listOf(HdrOutputMode.SDR), sdrOnlySnap.availableFallbacks)
    }

    @Test
    fun actualVideoFormatClassificationNeverFalselyLabelsDolbyVision() {
        val (dvMode, dvLabel) = classifyActualVideoHdrFormat(
            DOLBY_VISION_MIME, DvConstants.DV_PROFILE_DVHE_ST,
            DvConstants.COLOR_STANDARD_BT2020, DvConstants.COLOR_TRANSFER_ST2084
        )
        assertEquals(HdrOutputMode.DOLBY_VISION, dvMode)
        assertTrue(dvLabel.contains("Dolby Vision"))
        assertTrue(dvLabel.contains("Profile 8"))

        val (hdr10Mode, hdr10Label) = classifyActualVideoHdrFormat(
            HEVC_MIME, DvConstants.HEVC_PROFILE_MAIN_10_HDR10,
            DvConstants.COLOR_STANDARD_BT2020, DvConstants.COLOR_TRANSFER_ST2084
        )
        assertEquals(HdrOutputMode.HDR10, hdr10Mode)
        assertFalse(hdr10Label.contains("Dolby Vision"))

        val (hlgMode, hlgLabel) = classifyActualVideoHdrFormat(
            HEVC_MIME, DvConstants.HEVC_PROFILE_MAIN_10,
            DvConstants.COLOR_STANDARD_BT2020, DvConstants.COLOR_TRANSFER_HLG
        )
        assertEquals(HdrOutputMode.HLG, hlgMode)
        assertFalse(hlgLabel.contains("Dolby Vision"))

        val (sdrMode, sdrLabel) = classifyActualVideoHdrFormat(
            AVC_MIME, null, DvConstants.COLOR_STANDARD_BT709, DvConstants.COLOR_TRANSFER_SDR_VIDEO
        )
        assertEquals(HdrOutputMode.SDR, sdrMode)
        assertTrue(sdrLabel.contains("SDR"))
    }

    @Test
    fun previewVsExportNoticeDisclosesDisplayMismatchHonestly() {
        val dvSupport = DolbyVisionAvailability.Supported(
            ExportVideoEncoderPlan(DOLBY_VISION_MIME, "c2.vendor.dv.p8"),
            DvConstants.DV_PROFILE_DVHE_ST,
            hardwareAccelerated = true
        )
        val sdrDisplay = DisplayHdrSnapshot(isHdrDisplay = false, supportedTypes = emptySet())
        val sdrNotice = previewVsExportHdrNotice(HdrOutputMode.DOLBY_VISION, sdrDisplay, dvSupport)
        assertNotNull(sdrNotice)
        assertTrue(sdrNotice!!.contains("SDR display"))
        assertTrue(sdrNotice.contains("Profile 8"))

        val dvDisplay = DisplayHdrSnapshot(
            isHdrDisplay = true,
            supportedTypes = setOf(DvConstants.DISPLAY_HDR_TYPE_DOLBY_VISION)
        )
        val dvNotice = previewVsExportHdrNotice(HdrOutputMode.DOLBY_VISION, dvDisplay, dvSupport)
        assertNotNull(dvNotice)
        assertTrue(dvNotice!!.contains("Preview & export: Dolby Vision"))

        assertNull(previewVsExportHdrNotice(HdrOutputMode.SDR, sdrDisplay, dvSupport))
    }

    @Test
    fun exportSummaryReportsActualFormatResolutionFpsAndBitrate() {
        val summary = ActualExportSummary(
            formatMode = HdrOutputMode.HDR10,
            formatLabel = "HDR10 (HEVC BT.2020 PQ)",
            mimeType = HEVC_MIME,
            profile = DvConstants.HEVC_PROFILE_MAIN_10_HDR10,
            width = 3840,
            height = 2160,
            fps = 60,
            bitrateBps = 50_000_000L,
            colorStandard = DvConstants.COLOR_STANDARD_BT2020,
            colorTransfer = DvConstants.COLOR_TRANSFER_ST2084,
            matchedRequestedMode = true
        )
        val formatted = summary.formattedSummary()
        assertEquals("HDR10 (HEVC BT.2020 PQ) · 3840×2160 · 60 fps · 50.0 Mbps", formatted)
    }

    @Test
    fun rendererBoundaryRejectsUnverifiedOrMismatchedDolbyVisionPlan() {
        val dvConfig = ExportEngine.ExportConfig(
            resolution = "1080P",
            fps = 60,
            quality = "high",
            aspectRatio = "16:9",
            bitrateMbps = 0,
            videoMimeType = DOLBY_VISION_MIME,
            videoEncoderName = "c2.vendor.dv.p8",
            hdrOutputMode = HdrOutputMode.DOLBY_VISION
        )
        // Missing cache entry must block export.
        assertNotNull(DolbyVisionCapability.configFailure(dvConfig))

        val req = hdrCapabilityRequestForSettings("1080P", "16:9", 60, "high", 0)
        val snap = evaluateHdrExportCapabilities(req, listOf(dvEncoder(codecName = "c2.vendor.dv.p8")), DisplayHdrSnapshot())
        DolbyVisionCapability.cacheForTests(req, snap)
        assertNull(DolbyVisionCapability.configFailure(dvConfig))

        // Mismatched codec or MIME must block export (no silent downgrade).
        assertNotNull(DolbyVisionCapability.configFailure(dvConfig.copy(videoMimeType = HEVC_MIME)))
        assertNotNull(DolbyVisionCapability.configFailure(dvConfig.copy(videoEncoderName = "c2.other.encoder")))
    }
}
