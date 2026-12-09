package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.StickerOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTrackTimeMapperTest {

    private fun clip(id: String, durationMs: Long, trimStartMs: Long = 0L, trimEndMs: Long = durationMs) = MediaClip(
        id = id,
        name = id,
        uri = "/tmp/$id.mp4",
        durationMs = durationMs,
        trimStartMs = trimStartMs,
        trimEndMs = trimEndMs,
    )

    private fun project(clips: List<MediaClip>, stickers: List<StickerOverlay> = emptyList(), durationMs: Long = 20_000L) =
        Project(id = "p1", name = "P", durationMs = durationMs, clips = clips, stickers = stickers)

    @Test
    fun `project sticker resolves with project-clock offset`() {
        val sticker = StickerOverlay(id = "s1", startMs = 0L, endMs = 10_000L)
        val proj = project(
            clips = listOf(clip("c1", 10_000L), clip("c2", 10_000L)),
            stickers = listOf(sticker),
        )
        // Anchor inside the second clip (starts at 10s on the composition).
        val result = MotionTrackTimeMapper.resolve(proj, sticker, anchorProjectMs = 12_000L)
        val ok = result as MotionTrackTimeMapper.Result.Ok
        assertEquals("c2", ok.resolved.clip.id)
        assertEquals(10_000L, ok.resolved.clipTimelineStartMs)
        assertEquals(2_000L, ok.resolved.rangeStartOutputMs)
        assertEquals(10_000L, ok.resolved.stickerClockOffsetMs)
        assertEquals(false, ok.resolved.clipAttached)
    }

    @Test
    fun `range ends at the sticker window end`() {
        val sticker = StickerOverlay(id = "s1", startMs = 0L, endMs = 5_000L)
        val proj = project(clips = listOf(clip("c1", 10_000L)), stickers = listOf(sticker))
        val ok = MotionTrackTimeMapper.resolve(proj, sticker, 1_000L) as MotionTrackTimeMapper.Result.Ok
        assertEquals(5_000L, ok.resolved.rangeEndOutputMs)
    }

    @Test
    fun `anchor outside any clip is refused`() {
        val sticker = StickerOverlay(id = "s1")
        val proj = project(clips = listOf(clip("c1", 5_000L)), stickers = listOf(sticker), durationMs = 5_000L)
        val result = MotionTrackTimeMapper.resolve(proj, sticker, anchorProjectMs = 9_000L)
        assertTrue(result is MotionTrackTimeMapper.Result.Refused)
    }

    @Test
    fun `too-short remaining range is refused`() {
        val sticker = StickerOverlay(id = "s1", startMs = 0L, endMs = 1_100L)
        val proj = project(clips = listOf(clip("c1", 10_000L)), stickers = listOf(sticker))
        val result = MotionTrackTimeMapper.resolve(proj, sticker, anchorProjectMs = 1_000L)
        assertTrue(result is MotionTrackTimeMapper.Result.Refused)
    }

    @Test
    fun `clip-attached sticker uses the clip-output clock`() {
        val sticker = StickerOverlay(id = "s1", startMs = 0L, endMs = 8_000L)
        val owner = clip("c1", 10_000L).copy(stickers = listOf(sticker))
        val proj = project(clips = listOf(owner))
        val ok = MotionTrackTimeMapper.resolve(proj, sticker, anchorProjectMs = 2_000L)
            as MotionTrackTimeMapper.Result.Ok
        assertTrue(ok.resolved.clipAttached)
        assertEquals(0L, ok.resolved.stickerClockOffsetMs)
        assertEquals(2_000L, ok.resolved.rangeStartOutputMs)
        assertEquals(8_000L, ok.resolved.rangeEndOutputMs)
    }

    @Test
    fun `clip-attached sticker refuses when the anchor is on another clip`() {
        val sticker = StickerOverlay(id = "s1", startMs = 0L, endMs = 8_000L)
        val owner = clip("c1", 10_000L).copy(stickers = listOf(sticker))
        val proj = project(clips = listOf(owner, clip("c2", 10_000L)))
        val result = MotionTrackTimeMapper.resolve(proj, sticker, anchorProjectMs = 12_000L)
        assertTrue(result is MotionTrackTimeMapper.Result.Refused)
    }
}
