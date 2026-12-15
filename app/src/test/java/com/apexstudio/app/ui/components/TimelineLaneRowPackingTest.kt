package com.apexstudio.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineLaneRowPackingTest {
    @Test
    fun `overlapping timeline items receive separate independently visible subrows`() {
        val rows = timelineLaneRowIndices(
            listOf(
                TimelineLaneSpan(0L, 1_000L),
                TimelineLaneSpan(250L, 750L),
                TimelineLaneSpan(500L, 1_250L),
            )
        )

        assertEquals(listOf(0, 1, 2), rows)
        assertEquals(3, timelineLaneRowCount(rows))
    }

    @Test
    fun `out of order and touching segments reuse rows without unnecessary lane growth`() {
        val rows = timelineLaneRowIndices(
            listOf(
                TimelineLaneSpan(1_000L, 2_000L),
                TimelineLaneSpan(0L, 1_000L),
                TimelineLaneSpan(500L, 750L),
            )
        )

        assertEquals(listOf(0, 0, 1), rows)
        assertEquals(2, timelineLaneRowCount(rows))
    }

    @Test
    fun `empty lane has no rows and zero length spans remain placeable`() {
        assertEquals(emptyList<Int>(), timelineLaneRowIndices(emptyList()))
        val rows = timelineLaneRowIndices(listOf(TimelineLaneSpan(-10L, -10L)))
        assertEquals(listOf(0), rows)
        assertEquals(1, timelineLaneRowCount(rows))
    }

    @Test
    fun `stack order puts frontmost text layer on top row so drag reorder shows`() {
        // Chapter One 13-17s pehle, Interview Call 14-18s baad mein
        // (list ka aakhri = sab se upar). Start-time packing Interview
        // ko hamesha neeche rakhti thi; reorder nazar nahi aata tha.
        val spans = listOf(
            TimelineLaneSpan(13_000L, 17_000L),
            TimelineLaneSpan(14_000L, 18_000L),
        )
        assertEquals(listOf(1, 0), timelineLaneRowIndices(spans, stackOrder = true))
        // Reorder ke baad list ulta [Interview, Chapter]: Chapter
        // aakhri = frontmost = row 0, Interview row 1.
        assertEquals(
            listOf(1, 0),
            timelineLaneRowIndices(spans.reversed(), stackOrder = true)
        )
        // Non-overlapping layers ek hi row share karte hain.
        assertEquals(
            listOf(0, 0),
            timelineLaneRowIndices(
                listOf(TimelineLaneSpan(0L, 1_000L), TimelineLaneSpan(2_000L, 3_000L)),
                stackOrder = true
            )
        )
    }
}
