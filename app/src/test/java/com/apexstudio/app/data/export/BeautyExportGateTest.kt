package com.apexstudio.app.data.export

import com.apexstudio.app.domain.model.BeautySettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The project-export gate must accept beauty as a renderable per-clip
 * feature (it is baked by BeautyGlEffect in the composition) while still
 * rejecting out-of-range persisted values fail-closed.
 */
class BeautyExportGateTest {

    @Test
    fun beautyOnlyConfig_isSupportedByProjectExport() {
        val config = GpuFilterConfig(beauty = BeautySettings(skinSmooth = 0.5f, whiten = 0.2f))
        assertNull(projectGpuFilterUnsupportedReason(config))
    }

    @Test
    fun outOfRangeBeauty_isRejected() {
        val config = GpuFilterConfig(beauty = BeautySettings(skinSmooth = 1.5f))
        assertNotNull(projectGpuFilterUnsupportedReason(config))
        val nanConfig = GpuFilterConfig(beauty = BeautySettings(whiten = Float.NaN))
        assertNotNull(projectGpuFilterUnsupportedReason(nanConfig))
    }

    @Test
    fun itemFilterExports_carryBeautyThrough() {
        val beauty = BeautySettings(eyeSharpen = 0.7f)
        val clip = MediaClip(
            id = "clip-1",
            name = "Clip 1",
            type = ClipType.VIDEO,
            uri = "file:///tmp/clip.mp4",
            durationMs = 5_000L,
            trimEndMs = 5_000L,
            gpuFilterConfig = GpuFilterConfig(beauty = beauty)
        )
        val exports = projectItemFilterExports(listOf(clip))
        assertEquals(1, exports.size)
        assertEquals("clip-1", exports[0].clipId)
        assertEquals(beauty, exports[0].config.beauty)
    }
}
