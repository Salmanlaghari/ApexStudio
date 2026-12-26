package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3 acceptance tests (plan): insertionIndexAtPlayhead, duplicate index,
 * split-guard predicate — all pure functions in TimelineInsertMath.
 */
class TimelineInsertMathTest {

    private fun mainClip(
        id: String,
        durationMs: Long = 10_000L,
        type: ClipType = ClipType.VIDEO,
        groupId: String? = null,
        nestedFile: String? = null
    ) = MediaClip(
        id = id,
        name = "$id.mp4",
        uri = "content://$id",
        durationMs = durationMs,
        trimStartMs = 0L,
        trimEndMs = durationMs,
        type = type,
        groupId = groupId,
        nestedRenderedFileName = nestedFile
    )

    private val three = listOf(mainClip("a"), mainClip("b"), mainClip("c"))

    // --- insertionIndexAtPlayhead / mainInsertPlanAtPlayhead ---

    @Test
    fun `empty track appends at index 0`() {
        assertEquals(0, insertionIndexAtPlayhead(emptyList(), 5_000L))
        assertEquals(MainInsertPlan(0, 0L), mainInsertPlanAtPlayhead(emptyList(), 5_000L))
    }

    @Test
    fun `playhead at zero inserts before first clip`() {
        val plan = mainInsertPlanAtPlayhead(three, 0L)
        assertEquals(0, plan.mainIndex)
        assertEquals(0L, plan.anchorMs)
    }

    @Test
    fun `playhead inside a clip inserts before it anchored at its start`() {
        val plan = mainInsertPlanAtPlayhead(three, 15_000L)
        assertEquals(1, plan.mainIndex)
        assertEquals(10_000L, plan.anchorMs)
    }

    @Test
    fun `playhead exactly on a boundary inserts before the next clip`() {
        val plan = mainInsertPlanAtPlayhead(three, 10_000L)
        assertEquals(1, plan.mainIndex)
        assertEquals(10_000L, plan.anchorMs)
    }

    @Test
    fun `playhead at end appends`() {
        val plan = mainInsertPlanAtPlayhead(three, 30_000L)
        assertEquals(3, plan.mainIndex)
        assertEquals(30_000L, plan.anchorMs)
    }

    @Test
    fun `playhead past end appends`() {
        assertEquals(3, insertionIndexAtPlayhead(three, 999_999L))
    }

    @Test
    fun `negative playhead coerces to start`() {
        assertEquals(0, insertionIndexAtPlayhead(three, -500L))
    }

    @Test
    fun `playhead inside a nested compound clip inserts after it`() {
        val clips = listOf(mainClip("a"), mainClip("n", nestedFile = "nested_1.mp4"), mainClip("c"))
        val plan = mainInsertPlanAtPlayhead(clips, 15_000L)
        assertEquals(2, plan.mainIndex)
        assertEquals(20_000L, plan.anchorMs)
    }

    @Test
    fun `playhead inside a grouped run inserts after the whole group`() {
        val clips = listOf(
            mainClip("a"),
            mainClip("g1", groupId = "grp"),
            mainClip("g2", groupId = "grp"),
            mainClip("d")
        )
        // Inside g1 (10s..20s) and inside g2 (20s..30s) both land after g2.
        assertEquals(MainInsertPlan(3, 30_000L), mainInsertPlanAtPlayhead(clips, 12_000L))
        assertEquals(MainInsertPlan(3, 30_000L), mainInsertPlanAtPlayhead(clips, 25_000L))
        // Outside the group the normal rule applies.
        assertEquals(MainInsertPlan(0, 0L), mainInsertPlanAtPlayhead(clips, 5_000L))
        assertEquals(MainInsertPlan(3, 30_000L), mainInsertPlanAtPlayhead(clips, 30_000L))
    }

    @Test
    fun `single clip carrying a groupId is not treated as a group`() {
        val clips = listOf(mainClip("a", groupId = "solo"), mainClip("b"))
        assertEquals(MainInsertPlan(0, 0L), mainInsertPlanAtPlayhead(clips, 5_000L))
    }

    @Test
    fun `freeze frame clips insert like normal main clips`() {
        val freeze = mainClip("frz", durationMs = 3_000L, type = ClipType.IMAGE)
            .copy(frozenSourceUri = "content://src")
        val clips = listOf(mainClip("a"), freeze, mainClip("c"))
        assertEquals(MainInsertPlan(1, 10_000L), mainInsertPlanAtPlayhead(clips, 11_000L))
        assertEquals(MainInsertPlan(2, 13_000L), mainInsertPlanAtPlayhead(clips, 13_000L))
    }

    // --- duplicateInsertIndex ---

    @Test
    fun `duplicate lands immediately after the original`() {
        assertEquals(1, duplicateInsertIndex(3, 0))
        assertEquals(2, duplicateInsertIndex(3, 1))
        assertEquals(3, duplicateInsertIndex(3, 2))
    }

    @Test
    fun `duplicate index is -1 for an invalid source`() {
        assertEquals(-1, duplicateInsertIndex(3, -1))
        assertEquals(-1, duplicateInsertIndex(3, 3))
        assertEquals(-1, duplicateInsertIndex(0, 0))
    }

    // --- canSplitAtPlayhead ---

    @Test
    fun `split allowed well inside the clip`() {
        assertTrue(canSplitAtPlayhead(10_000L, 20_000L, 15_000L))
        assertTrue(canSplitAtPlayhead(0L, 10_000L, 100L))
        assertTrue(canSplitAtPlayhead(0L, 10_000L, 9_900L))
    }

    @Test
    fun `split denied outside the clip`() {
        assertFalse(canSplitAtPlayhead(10_000L, 20_000L, 5_000L))
        assertFalse(canSplitAtPlayhead(10_000L, 20_000L, 25_000L))
        assertFalse(canSplitAtPlayhead(10_000L, 20_000L, 10_000L))
        assertFalse(canSplitAtPlayhead(10_000L, 20_000L, 20_000L))
    }

    @Test
    fun `split denied within the minimum segment of an edge`() {
        assertFalse(canSplitAtPlayhead(0L, 10_000L, 99L))
        assertFalse(canSplitAtPlayhead(0L, 10_000L, 9_901L))
    }

    @Test
    fun `split denied when the clip is too short to split`() {
        assertFalse(canSplitAtPlayhead(0L, 150L, 75L))
        assertFalse(canSplitAtPlayhead(0L, 199L, 100L))
        assertTrue(canSplitAtPlayhead(0L, 200L, 100L))
    }

    // --- computeDropSlot ---

    private val threeCentres = listOf(10f, 50f, 90f)

    @Test
    fun `drop slot resolves to first when drag centre is before all remaining clips`() {
        assertEquals(0, computeDropSlot(threeCentres, 5f))
        assertEquals(0, computeDropSlot(threeCentres, -1000f))
    }

    @Test
    fun `drop slot resolves to middle slots between remaining clip centres`() {
        assertEquals(1, computeDropSlot(threeCentres, 30f)) // between 10 and 50
        assertEquals(2, computeDropSlot(threeCentres, 70f)) // between 50 and 90
    }

    @Test
    fun `drop slot resolves to last when drag centre is past all remaining clips`() {
        assertEquals(3, computeDropSlot(threeCentres, 100f)) // N = last
        assertEquals(3, computeDropSlot(threeCentres, 9999f)) // beyond end still last
    }

    @Test
    fun `drop slot clamps to first and last for a single remaining clip`() {
        assertEquals(0, computeDropSlot(listOf(50f), 5f))   // first
        assertEquals(1, computeDropSlot(listOf(50f), 55f))  // last (N = 1)
    }

    @Test
    fun `drop slot with no remaining clips is zero`() {
        assertEquals(0, computeDropSlot(emptyList(), 42f))
    }

    @Test
    fun `drop slot at an exact centre stays before that clip`() {
        assertEquals(0, computeDropSlot(threeCentres, 10f))
        assertEquals(1, computeDropSlot(threeCentres, 50f))
    }
}
