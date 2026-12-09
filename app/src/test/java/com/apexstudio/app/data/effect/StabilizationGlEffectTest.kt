package com.apexstudio.app.data.effect

import androidx.media3.common.util.UnstableApi
import com.apexstudio.app.data.stabilization.StabilizationKeyframe
import com.apexstudio.app.data.stabilization.StabilizationTrack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.StabilizationSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@UnstableApi
class StabilizationGlEffectTest {

    private val track = StabilizationTrack(
        listOf(
            StabilizationKeyframe(5_000L, 2f, 0.02f, 0.01f),
            StabilizationKeyframe(9_000L, -1f, -0.01f, 0f)
        ),
        zoom = 1.12f
    )

    private fun clip(
        enabled: Boolean = true,
        trackIndex: Int = 0,
        type: ClipType = ClipType.VIDEO
    ) = MediaClip(
        id = "stab-clip", name = "clip.mp4", uri = "file:///clip.mp4",
        durationMs = 20_000L, trimStartMs = 5_000L, trimEndMs = 9_000L,
        trackIndex = trackIndex, type = type,
        stabilization = StabilizationSettings(enabled = enabled, smoothness = 0.5f)
    )

    @Test
    fun exportPtsMappingAddsTrimOffset() {
        val config = StabilizationRenderConfig(track, trimStartMs = 5_000L, trimEndMs = 9_000L)
            .exportConfig()
        assertEquals(5_000L, config.sourceTimestampMs(0L))
        assertEquals(6_000L, config.sourceTimestampMs(1_000_000L))
        assertEquals(9_000L, config.sourceTimestampMs(Long.MAX_VALUE))
        assertEquals(5_000L, config.sourceTimestampMs(-1L))
    }

    @Test
    fun previewPtsAreSourceAbsolute() {
        val config = StabilizationRenderConfig(track, trimStartMs = 5_000L, trimEndMs = 9_000L)
            .previewConfig()
        assertEquals(6_000L, config.sourceTimestampMs(6_000_000L))
        assertEquals(0L, config.sourceTimestampMs(-5L))
    }

    @Test
    fun factoryReturnsNullWhenDisabled() {
        assertNull(StabilizationRenderConfig.forMainVideo(clip(enabled = false)))
    }

    @Test
    fun factoryReturnsNullForNonMainTrackOrNonVideo() {
        assertNull(StabilizationRenderConfig.forMainVideo(clip(trackIndex = 1)))
        assertNull(StabilizationRenderConfig.forMainVideo(clip(type = ClipType.IMAGE)))
        assertNull(StabilizationRenderConfig.forMainVideo(null))
    }

    @Test
    fun factoryReturnsNullWithoutCachedTrack() {
        // Cache has no entry for this clip: no analysis, no effect.
        assertNull(StabilizationGlEffectFactory.createForPreview(clip()))
        assertNull(StabilizationGlEffectFactory.createForExport(clip()))
    }

    @Test
    fun factoryWithExplicitParamsReturnsNullWithoutTrack() {
        assertNull(
            StabilizationGlEffectFactory.createForExport(
                StabilizationSettings(enabled = true), "missing", "file:///x", 0L, 1000L
            )
        )
        assertNull(
            StabilizationGlEffectFactory.createForExport(
                StabilizationSettings(enabled = false), "missing", "file:///x", 0L, 1000L
            )
        )
        assertNull(
            StabilizationGlEffectFactory.createForExport(
                StabilizationSettings(enabled = true), null, "file:///x", 0L, 1000L
            )
        )
    }

    @Test
    fun trackAvailableThroughCacheProducesEffect() {
        // Install an AVAILABLE entry whose path integrates to a real
        // (non-identity) correction, then the factory must produce one.
        val samples = (0 until 100).map { i ->
            com.apexstudio.app.data.stabilization.GyroSample(
                i * 10_000L, 0f, 0f, if (i < 50) 6f else -6f
            )
        }
        val path = com.apexstudio.app.data.stabilization.StabilizationAnalyzer.integratePath(samples)
        com.apexstudio.app.data.stabilization.StabilizationCache.installForTest(
            "stab-clip", "file:///clip.mp4",
            com.apexstudio.app.data.stabilization.StabilizationAvailability.AVAILABLE, path
        )
        try {
            assertNotNull(StabilizationGlEffectFactory.createForPreview(clip()))
            assertNotNull(StabilizationGlEffectFactory.createForExport(clip()))
        } finally {
            com.apexstudio.app.data.stabilization.StabilizationCache.clearForTest()
        }
    }
}
