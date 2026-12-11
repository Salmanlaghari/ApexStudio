package com.apexstudio.app.data.export

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UltraSmoothExportTest {

    private fun audit30Fps(durationMs: Long = 1_800L) = auditEncodedFrameTimestamps(
        timestampsUs = (0 until 54).map { it * 33_333L },
        outputDurationMs = durationMs,
        requestedFps = 60
    ).copy(videoMimeType = MimeTypes.VIDEO_H264, videoWidth = 1280, videoHeight = 720)

    private fun audit60Fps() = auditEncodedFrameTimestamps(
        timestampsUs = (0 until 108).map { it * 16_667L },
        outputDurationMs = 1_800L,
        requestedFps = 60
    ).copy(videoMimeType = MimeTypes.VIDEO_H264, videoWidth = 1280, videoHeight = 720)

    @Test
    fun blendFilterIsMinterpolateBlendAndDefaultStaysPlainFps() {
        assertEquals(
            "minterpolate=fps=60:mi_mode=blend",
            ExportCfrCadenceNormalizer.videoFilter(60, blendFrames = true)
        )
        assertEquals("fps=60", ExportCfrCadenceNormalizer.videoFilter(60, blendFrames = false))
        val blended = ExportCfrCadenceNormalizer.buildArguments(
            "/tmp/in.mp4", "/tmp/out.mp4", 6_000_000, targetFps = 60, blendFrames = true
        )
        assertEquals(
            "minterpolate=fps=60:mi_mode=blend",
            blended[blended.indexOf("-vf") + 1]
        )
        val plain = ExportCfrCadenceNormalizer.buildArguments(
            "/tmp/in.mp4", "/tmp/out.mp4", 6_000_000, targetFps = 60
        )
        assertEquals("fps=60", plain[plain.indexOf("-vf") + 1])
    }

    @Test
    fun blendingOnlyWhenUltraSmoothBelowSixtyAndWithinDurationCap() {
        val config = ExportEngine.ExportConfig(
            resolution = "720p", fps = 60,
            videoMimeType = MimeTypes.VIDEO_H264, ultraSmooth = true
        )
        // Distinct 30 fps frames rendered for a 60 fps Ultra Smooth export.
        assertTrue(ExportCfrCadenceNormalizer.shouldBlendFrames(config, audit30Fps()))
        // Native 60 fps needs no blending.
        assertFalse(ExportCfrCadenceNormalizer.shouldBlendFrames(config, audit60Fps()))
        // Off by default / not 60 fps: never blend.
        assertFalse(
            ExportCfrCadenceNormalizer.shouldBlendFrames(
                config.copy(ultraSmooth = false), audit30Fps()
            )
        )
        assertFalse(
            ExportCfrCadenceNormalizer.shouldBlendFrames(
                config.copy(fps = 30), audit30Fps()
            )
        )
        // Past the 10-minute cap the cadence is still repaired, by repetition.
        val longAudit = audit30Fps(
            durationMs = ExportCfrCadenceNormalizer.ULTRA_SMOOTH_BLEND_MAX_DURATION_MS + 1L
        )
        assertFalse(ExportCfrCadenceNormalizer.shouldBlendFrames(config, longAudit))
    }

    @Test
    fun ultraSmoothThirtyFpsRenderTriggersNormalizationButNativeSixtyDoesNot() {
        val config = ExportEngine.ExportConfig(
            resolution = "720p", fps = 60,
            videoMimeType = MimeTypes.VIDEO_H264, ultraSmooth = true
        )
        // Repeat-fill is disabled for Ultra Smooth, so a 30 fps source
        // renders at ~30 fps distinct frames and must be normalized
        // (where blending happens); a native-60 render passes as-is.
        assertTrue(ExportCfrCadenceNormalizer.shouldNormalize(config, audit30Fps()))
        assertFalse(ExportCfrCadenceNormalizer.shouldNormalize(config, audit60Fps()))
    }

    @Test
    fun ultraSmoothDisablesEncoderRepeatFillOnlyAtSixtyFps() {
        val ultra = ExportEngine.ExportConfig(fps = 60, ultraSmooth = true)
        assertEquals(
            EXPORT_REPEAT_PREVIOUS_FRAME_INTERVAL_US,
            exportRepeatPreviousFrameIntervalUs(ultra)
        )
        // Legacy 60 fps keeps repeat-fill at the target interval.
        assertEquals(
            exportRepeatPreviousFrameIntervalUs(60),
            exportRepeatPreviousFrameIntervalUs(ultra.copy(ultraSmooth = false))
        )
        // 8K cannot run the normalizer, so repeat-fill stays there.
        assertEquals(
            exportRepeatPreviousFrameIntervalUs(60),
            exportRepeatPreviousFrameIntervalUs(ultra.copy(resolution = "8K"))
        )
        // Ultra Smooth below 60 fps does not change the repeat policy.
        assertEquals(
            exportRepeatPreviousFrameIntervalUs(30),
            exportRepeatPreviousFrameIntervalUs(ultra.copy(fps = 30))
        )
    }
}
