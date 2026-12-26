package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoFitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StockAddLogicTest {
    private fun generatedSample() = MediaClip(
        id = "sample",
        name = "Sample_V1.mp4",
        uri = "file:///storage/emulated/0/APEX/apex_sample_cinematic.mp4",
        durationMs = 10_000L,
        trimEndMs = 10_000L,
        type = ClipType.VIDEO,
        trackIndex = 0
    )

    @Test
    fun `stock becomes a full-frame main clip with its real duration`() {
        val main = MediaClip(
            "main", "main.mp4", "file:///main.mp4", 3_000L, trimEndMs = 3_000L,
            type = ClipType.VIDEO, trackIndex = 0, videoFitMode = VideoFitMode.FIT
        )
        val result = addStockClipToClips(
            clips = listOf(main),
            audioTracks = emptyList(),
            transitions = emptyList(),
            name = "Sunset",
            uri = "file:///sunset.jpg",
            isVideo = false,
            durationMs = 5_000L
        )

        val stock = result.clips.last()
        assertEquals("Sunset", stock.name)
        assertEquals(0, stock.trackIndex)
        assertEquals(ClipType.IMAGE, stock.type)
        assertEquals(VideoFitMode.COVER, stock.videoFitMode)
        assertEquals(5_000L, stock.durationMs)
        assertEquals(0L, stock.trimStartMs)
        assertEquals(5_000L, stock.trimEndMs)
        // Main track is sequential: 3s + 5s = 8s total.
        assertEquals(8_000L, result.durationMs)
        assertEquals(2, result.clips.size)
    }

    @Test
    fun `stock video uses its real duration and cover framing`() {
        val result = addStockClipToClips(
            clips = emptyList(),
            audioTracks = emptyList(),
            transitions = emptyList(),
            name = "Clip",
            uri = "file:///clip.mp4",
            isVideo = true,
            durationMs = 7_500L
        )
        val stock = result.clips.single()
        assertEquals(ClipType.VIDEO, stock.type)
        assertEquals(0, stock.trackIndex)
        assertEquals(VideoFitMode.COVER, stock.videoFitMode)
        assertEquals(7_500L, stock.durationMs)
        assertEquals(7_500L, result.durationMs)
    }

    @Test
    fun `generated preview sample is removed when stock is added`() {
        val sample = generatedSample()
        val real = MediaClip(
            "real", "real.mp4", "file:///real.mp4", 3_000L, trimEndMs = 3_000L,
            type = ClipType.VIDEO, trackIndex = 0
        )
        val result = addStockClipToClips(
            clips = listOf(sample, real),
            audioTracks = emptyList(),
            transitions = emptyList(),
            name = "Stock",
            uri = "file:///stock.jpg",
            isVideo = false,
            durationMs = 2_000L
        )

        assertTrue(result.clips.none { isGeneratedSampleClip(it) })
        assertEquals(2, result.clips.size) // real + stock, sample gone
        assertEquals(5_000L, result.durationMs) // 3s + 2s, not the old 10s sample total
        assertEquals(VideoFitMode.COVER, result.clips.last().videoFitMode)
    }

    @Test
    fun `blank stock name gets a clear fallback label`() {
        val result = addStockClipToClips(
            clips = emptyList(),
            audioTracks = emptyList(),
            transitions = emptyList(),
            name = "   ",
            uri = "file:///x.mp4",
            isVideo = true,
            durationMs = 4_000L
        )
        assertEquals("Stock video", result.clips.single().name)
        assertFalse(result.clips.single().name.isBlank())
    }
}