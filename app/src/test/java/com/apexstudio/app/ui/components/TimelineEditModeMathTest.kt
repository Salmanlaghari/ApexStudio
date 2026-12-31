package com.apexstudio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimelineEditModeMathTest {

    @Test
    fun `canMutateTimelineTrack blocks locked tracks`() {
        assertTrue(canMutateTimelineTrack(0, setOf(1, 2)))
        assertFalse(canMutateTimelineTrack(1, setOf(1, 2)))
    }

    @Test
    fun `ripple insert pushes subsequent segments right without overlap`() {
        val existing = listOf(
            TimelineLaneSegment("a", 0L, 2_000L),
            TimelineLaneSegment("b", 2_000L, 3_000L),
        )
        val out = TimelineEditModeMath.insert(
            existing = existing,
            incoming = TimelineLaneSegment("new", 2_000L, 1_500L),
            mode = TimelineEditMode.RIPPLE,
        )
        assertEquals(
            listOf(
                TimelineLaneSegment("a", 0L, 2_000L),
                TimelineLaneSegment("new", 2_000L, 1_500L),
                TimelineLaneSegment("b", 3_500L, 3_000L),
            ),
            out,
        )
    }

    @Test
    fun `overwrite insert splits middle of covered segment and preserves outer anchors`() {
        val existing = listOf(
            TimelineLaneSegment("a", 0L, 10_000L),
        )
        val out = TimelineEditModeMath.insert(
            existing = existing,
            incoming = TimelineLaneSegment("broll", 3_000L, 2_000L),
            mode = TimelineEditMode.OVERWRITE,
            splitIdProvider = { "${it}_r" },
        )
        assertEquals(
            listOf(
                TimelineLaneSegment("a", 0L, 3_000L),
                TimelineLaneSegment("broll", 3_000L, 2_000L),
                TimelineLaneSegment("a_r", 5_000L, 5_000L),
            ),
            out,
        )
    }

    @Test
    fun `overwrite insert trims head tail and drops fully covered segments`() {
        val existing = listOf(
            TimelineLaneSegment("left", 0L, 3_000L),
            TimelineLaneSegment("mid", 3_000L, 2_000L),
            TimelineLaneSegment("right", 5_000L, 4_000L),
        )
        val out = TimelineEditModeMath.insert(
            existing = existing,
            incoming = TimelineLaneSegment("cover", 2_000L, 4_000L),
            mode = TimelineEditMode.OVERWRITE,
        )
        assertEquals(
            listOf(
                TimelineLaneSegment("left", 0L, 2_000L),
                TimelineLaneSegment("cover", 2_000L, 4_000L),
                TimelineLaneSegment("right", 6_000L, 3_000L),
            ),
            out,
        )
    }

    @Test
    fun `ripple delete closes gap while lift delete preserves downstream timing`() {
        val existing = listOf(
            TimelineLaneSegment("a", 0L, 2_000L),
            TimelineLaneSegment("b", 2_000L, 3_000L),
            TimelineLaneSegment("c", 5_000L, 2_000L),
        )
        val rippled = TimelineEditModeMath.delete(existing, "b", TimelineEditMode.RIPPLE)
        assertEquals(
            listOf(
                TimelineLaneSegment("a", 0L, 2_000L),
                TimelineLaneSegment("c", 2_000L, 2_000L),
            ),
            rippled,
        )
        val lifted = TimelineEditModeMath.delete(existing, "b", TimelineEditMode.OVERWRITE)
        assertEquals(
            listOf(
                TimelineLaneSegment("a", 0L, 2_000L),
                TimelineLaneSegment("c", 5_000L, 2_000L),
            ),
            lifted,
        )
    }
}
