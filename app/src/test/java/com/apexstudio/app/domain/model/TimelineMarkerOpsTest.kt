package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Pure-operation tests for [TimelineMarkerOps]. */
class TimelineMarkerOpsTest {

    private fun marker(id: String, timeMs: Long, name: String = id) =
        TimelineMarker(id = id, timeMs = timeMs, name = name)

    @Test
    fun `add inserts sorted and clamps negative time`() {
        val result = TimelineMarkerOps.add(
            listOf(marker("b", 5_000L)),
            marker("a", -100L)
        )
        assertEquals(listOf("a", "b"), result.map { it.id })
        assertEquals(0L, result.first().timeMs)
    }

    @Test
    fun `sorted orders by time then id`() {
        val result = TimelineMarkerOps.sorted(
            listOf(marker("z", 1_000L), marker("a", 1_000L), marker("m", 500L))
        )
        assertEquals(listOf("m", "a", "z"), result.map { it.id })
    }

    @Test
    fun `update renames and recolours by id`() {
        val markers = listOf(marker("a", 100L, "Old"), marker("b", 200L))
        val result = TimelineMarkerOps.update(markers, "a", "New", 0xFF0000FF.toInt())
        assertEquals("New", result.first { it.id == "a" }.name)
        assertEquals(0xFF0000FF.toInt(), result.first { it.id == "a" }.colorArgb)
        assertEquals("b", result.first { it.id == "b" }.name)
    }

    @Test
    fun `update with blank name keeps existing name`() {
        val markers = listOf(marker("a", 100L, "Keep me"))
        val result = TimelineMarkerOps.update(markers, "a", "   ", 123)
        assertEquals("Keep me", result.single().name)
        assertEquals(123, result.single().colorArgb)
    }

    @Test
    fun `update with unknown id is a no-op`() {
        val markers = listOf(marker("a", 100L))
        assertEquals(markers, TimelineMarkerOps.update(markers, "missing", "X", 1))
    }

    @Test
    fun `delete removes by id only`() {
        val markers = listOf(marker("a", 100L), marker("b", 100L))
        assertEquals(
            listOf("b"),
            TimelineMarkerOps.delete(markers, "a").map { it.id }
        )
    }

    @Test
    fun `markerAtTime finds exact matches only`() {
        val markers = listOf(marker("a", 100L), marker("b", 200L))
        assertEquals("b", TimelineMarkerOps.markerAtTime(markers, 200L)?.id)
        assertNull(TimelineMarkerOps.markerAtTime(markers, 201L))
    }

    @Test
    fun `nextDefaultName skips taken names`() {
        val markers = listOf(marker("a", 0L, "Marker 3"), marker("b", 1L, "Marker 4"))
        assertEquals("Marker 5", TimelineMarkerOps.nextDefaultName(markers))
        assertEquals("Marker 1", TimelineMarkerOps.nextDefaultName(emptyList()))
    }

    @Test
    fun `shiftForRipple moves markers after the edit point`() {
        val markers = listOf(marker("before", 1_000L), marker("after", 5_000L))
        val result = TimelineMarkerOps.shiftForRipple(markers, 2_000L, 3_000L)
        assertEquals(1_000L, result.first { it.id == "before" }.timeMs)
        assertEquals(8_000L, result.first { it.id == "after" }.timeMs)
    }

    @Test
    fun `shiftForRipple keeps marker exactly at the edit point`() {
        val markers = listOf(marker("at", 2_000L))
        val result = TimelineMarkerOps.shiftForRipple(markers, 2_000L, -1_500L)
        assertEquals(2_000L, result.single().timeMs)
    }

    @Test
    fun `shiftForRipple clamps negative results at zero`() {
        val markers = listOf(marker("a", 1_000L), marker("b", 3_000L))
        val result = TimelineMarkerOps.shiftForRipple(markers, 500L, -2_000L)
        assertEquals(0L, result.first { it.id == "a" }.timeMs)
        assertEquals(1_000L, result.first { it.id == "b" }.timeMs)
    }

    @Test
    fun `shiftForRipple with zero delta is a no-op`() {
        val markers = listOf(marker("a", 1_000L))
        assertEquals(markers, TimelineMarkerOps.shiftForRipple(markers, 0L, 0L))
    }

    @Test
    fun `shiftForRipple lets duplicate times converge`() {
        val markers = listOf(marker("a", 1_000L), marker("b", 2_500L))
        val result = TimelineMarkerOps.shiftForRipple(markers, 0L, -2_000L)
        assertEquals(listOf(0L, 500L), result.map { it.timeMs })
    }
}
