package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Test

class ClipReorderMathTest {

    private fun clip(id: String, durMs: Long = 1_000L, offsetMs: Long = 0L) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4",
        durationMs = durMs, trimStartMs = 0L, trimEndMs = durMs,
        timelineOffsetMs = offsetMs, type = ClipType.VIDEO
    )

    @Test
    fun insertionSlotHandlesFirstMiddleAndLastSlots() {
        val bounds = mapOf(
            0 to (0f to 100f),
            1 to (100f to 100f),
            2 to (200f to 100f)
        )
        assertEquals(0, ClipReorderMath.insertionSlotForCenter(10f, 3, bounds))
        assertEquals(1, ClipReorderMath.insertionSlotForCenter(60f, 3, bounds))
        assertEquals(2, ClipReorderMath.insertionSlotForCenter(160f, 3, bounds))
        assertEquals(3, ClipReorderMath.insertionSlotForCenter(260f, 3, bounds))
    }

    @Test
    fun moveToSlotSupportsSlot0AndSlotN() {
        val items = listOf("A", "B", "C")
        assertEquals(listOf("C", "A", "B"), ClipReorderMath.moveToSlot(items, fromIndex = 2, targetSlot = 0))
        assertEquals(listOf("B", "C", "A"), ClipReorderMath.moveToSlot(items, fromIndex = 0, targetSlot = 3))
        assertEquals(listOf("A", "C", "B"), ClipReorderMath.moveToSlot(items, fromIndex = 2, targetSlot = 1))
    }

    @Test
    fun recomputeMainTrackOffsetsAndPreserveFields() {
        val clips = listOf(
            clip("c2", durMs = 2_000L, offsetMs = 1_000L).copy(speedMultiplier = 2f),
            clip("c1", durMs = 3_000L, offsetMs = 0L)
        )
        val recomputed = ClipReorderMath.recomputeMainTrackOffsets(clips) { it.type == ClipType.VIDEO }
        assertEquals(0L, recomputed[0].timelineOffsetMs)
        assertEquals(2f, recomputed[0].speedMultiplier, 0.0001f)
        assertEquals(1_000L, recomputed[1].timelineOffsetMs)
    }

    @Test
    fun visualShiftMovesOnlyAffectedNeighbours() {
        assertEquals(100f, ClipReorderMath.visualShiftPx(index = 0, origIndex = 2, targetSlot = 0, draggedWidthPx = 100f), 0.001f)
        assertEquals(-100f, ClipReorderMath.visualShiftPx(index = 1, origIndex = 0, targetSlot = 3, draggedWidthPx = 100f), 0.001f)
        assertEquals(0f, ClipReorderMath.visualShiftPx(index = 2, origIndex = 2, targetSlot = 0, draggedWidthPx = 100f), 0.001f)
    }
}
