package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.AdjustmentLayerClip
import com.apexstudio.app.domain.model.StickerOverlay
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Pure boundary-rule tests for the sticker / adjustment-layer ripple helpers.
 *
 * Contract (same as rippleOverlays / rippleAudioTracks): a main-track edit
 * that changes V1's length must carry every project-time sticker window and
 * adjustment layer that starts AT OR AFTER the edit boundary by the same
 * delta; anything starting earlier is untouched. "To project end" stickers
 * (endMs == Long.MAX_VALUE) stay open-ended instead of wrapping.
 */
class TimelineRippleLayersTest {

    private fun sticker(id: String, startMs: Long, endMs: Long) =
        StickerOverlay(id = id, startMs = startMs, endMs = endMs)

    private fun layer(id: String, offsetMs: Long, durationMs: Long = 2_000L) =
        AdjustmentLayerClip(id = id, timelineOffsetMs = offsetMs, durationMs = durationMs)

    // ---------------------------------------------------------------- stickers

    @Test
    fun `stickers at or after the anchor shift by the delta, earlier ones stay put`() {
        val stickers = listOf(
            sticker("before", startMs = 0L, endMs = 1_000L),
            sticker("at", startMs = 5_000L, endMs = 6_000L),
            sticker("after", startMs = 8_000L, endMs = 9_000L)
        )
        val rippled = rippleStickers(stickers, anchorMs = 5_000L, deltaMs = 2_000L)
        assertEquals(0L, rippled[0].startMs)
        assertEquals(1_000L, rippled[0].endMs)
        assertEquals(7_000L, rippled[1].startMs)
        assertEquals(8_000L, rippled[1].endMs)
        assertEquals(10_000L, rippled[2].startMs)
        assertEquals(11_000L, rippled[2].endMs)
    }

    @Test
    fun `negative delta pulls later stickers left and clamps at zero`() {
        val stickers = listOf(
            sticker("edge", startMs = 5_000L, endMs = 6_000L),
            sticker("near", startMs = 5_500L, endMs = 5_900L)
        )
        val rippled = rippleStickers(stickers, anchorMs = 5_000L, deltaMs = -4_000L)
        assertEquals(1_000L, rippled[0].startMs)
        assertEquals(2_000L, rippled[0].endMs)
        assertEquals(1_500L, rippled[1].startMs)
        assertEquals(1_900L, rippled[1].endMs)

        val clamped = rippleStickers(
            listOf(sticker("c", startMs = 5_000L, endMs = 6_000L)),
            anchorMs = 5_000L,
            deltaMs = -60_000L
        )
        assertEquals(0L, clamped[0].startMs)
        assertEquals(0L, clamped[0].endMs)
    }

    @Test
    fun `open-ended stickers keep Long MAX_VALUE end after a ripple`() {
        val rippled = rippleStickers(
            listOf(sticker("open", startMs = 6_000L, endMs = Long.MAX_VALUE)),
            anchorMs = 5_000L,
            deltaMs = 1_500L
        )
        assertEquals(7_500L, rippled[0].startMs)
        assertEquals(Long.MAX_VALUE, rippled[0].endMs)
    }

    @Test
    fun `zero delta is an exact no-op`() {
        val stickers = listOf(sticker("s", startMs = 3_000L, endMs = 4_000L))
        assertEquals(stickers, rippleStickers(stickers, anchorMs = 0L, deltaMs = 0L))
    }

    // ------------------------------------------------------- adjustment layers

    @Test
    fun `adjustment layers at or after the anchor shift, earlier ones stay put`() {
        val layers = listOf(
            layer("before", offsetMs = 0L),
            layer("at", offsetMs = 4_000L),
            layer("after", offsetMs = 9_000L)
        )
        val rippled = rippleAdjustmentLayers(layers, anchorMs = 4_000L, deltaMs = -1_000L)
        assertEquals(0L, rippled[0].timelineOffsetMs)
        assertEquals(3_000L, rippled[1].timelineOffsetMs)
        assertEquals(8_000L, rippled[2].timelineOffsetMs)
        // Durations never change — layers move, they don't stretch.
        assertEquals(layers.map { it.durationMs }, rippled.map { it.durationMs })
    }

    @Test
    fun `adjustment layer offset clamps at zero on an oversized negative delta`() {
        val rippled = rippleAdjustmentLayers(
            listOf(layer("l", offsetMs = 2_000L)),
            anchorMs = 1_000L,
            deltaMs = -90_000L
        )
        assertEquals(0L, rippled[0].timelineOffsetMs)
    }

    @Test
    fun `zero delta leaves adjustment layers untouched`() {
        val layers = listOf(layer("l", offsetMs = 7_000L))
        assertEquals(layers, rippleAdjustmentLayers(layers, anchorMs = 0L, deltaMs = 0L))
    }
}
