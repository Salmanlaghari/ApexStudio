package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NestedClipPlanTest {
    private fun video(
        id: String,
        durationMs: Long = 10_000L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = durationMs,
        trackIndex: Int = 0,
        type: ClipType = ClipType.VIDEO,
        timelineOffsetMs: Long = 0L
    ) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = durationMs,
        trimStartMs = trimStartMs, trimEndMs = trimEndMs, trackIndex = trackIndex,
        type = type, timelineOffsetMs = timelineOffsetMs
    )

    private fun success(plan: NestedClipPlan): NestedClipPlan.Success {
        assertTrue("expected Success but was $plan", plan is NestedClipPlan.Success)
        return plan as NestedClipPlan.Success
    }

    private fun rejected(plan: NestedClipPlan): NestedClipPlan.Rejected {
        assertTrue("expected Rejected but was $plan", plan is NestedClipPlan.Rejected)
        return plan as NestedClipPlan.Rejected
    }

    @Test
    fun `two contiguous main clips nest with cumulative span`() {
        val clips = listOf(video("a"), video("b", durationMs = 4_000L), video("c"))
        val plan = success(planNest(clips, setOf("a", "b")))
        assertEquals(listOf("a", "b"), plan.selectedClipIds)
        assertEquals(0L, plan.spanStartMs)
        assertEquals(14_000L, plan.spanDurationMs)
        assertEquals(14_000L, plan.spanEndMs)
        assertEquals(0, plan.insertionIndex)
    }

    @Test
    fun `span start accounts for preceding main clips and trims`() {
        val clips = listOf(
            video("pre", durationMs = 20_000L, trimStartMs = 5_000L, trimEndMs = 8_000L),
            video("a", durationMs = 6_000L),
            video("b", durationMs = 6_000L)
        )
        val plan = success(planNest(clips, setOf("a", "b")))
        assertEquals(3_000L, plan.spanStartMs)
        assertEquals(12_000L, plan.spanDurationMs)
        assertEquals(1, plan.insertionIndex)
    }

    @Test
    fun `non contiguous main selection is rejected`() {
        val clips = listOf(video("a"), video("b"), video("c"))
        val reason = rejected(planNest(clips, setOf("a", "c"))).reason
        assertTrue(reason.contains("next to each other"))
    }

    @Test
    fun `single clip and empty selection are rejected`() {
        val clips = listOf(video("a"), video("b"))
        rejected(planNest(clips, setOf("a")))
        rejected(planNest(clips, emptySet()))
    }

    @Test
    fun `overlay in selection is rejected`() {
        val overlay = video("ov", trackIndex = 1, type = ClipType.OVERLAY, timelineOffsetMs = 2_000L)
        val clips = listOf(video("a"), video("b"), overlay)
        val reason = rejected(planNest(clips, setOf("a", "b", "ov"))).reason
        assertTrue(reason.contains("main-track"))
    }

    @Test
    fun `plain photo on main track is rejected but freeze frame is allowed`() {
        val photo = video("ph", type = ClipType.IMAGE)
        rejected(planNest(listOf(video("a"), photo), setOf("a", "ph")))

        val freeze = video("fr", type = ClipType.IMAGE).copy(
            frozenSourceUri = "file:///a.mp4", frozenAtSourceTimeMs = 1_000L
        )
        val plan = success(planNest(listOf(video("a"), freeze), setOf("a", "fr")))
        assertEquals(listOf("a", "fr"), plan.selectedClipIds)
    }

    @Test
    fun `missing selected clip is rejected`() {
        val clips = listOf(video("a"), video("b"))
        rejected(planNest(clips, setOf("a", "ghost")))
    }

    @Test
    fun `unselected overlay overlapping the span does not change the span`() {
        val overlay = video("ov", trackIndex = 1, type = ClipType.OVERLAY, timelineOffsetMs = 1_000L)
        val clips = listOf(video("a"), overlay, video("b"))
        val plan = success(planNest(clips, setOf("a", "b")))
        assertEquals(0L, plan.spanStartMs)
        assertEquals(20_000L, plan.spanDurationMs)
    }

    @Test
    fun `replacement inserts one plain nested clip where the span began`() {
        val clips = listOf(video("pre"), video("a"), video("b"), video("post"))
        val plan = success(planNest(clips, setOf("a", "b")))
        val replacement = buildNestedReplacement(
            clips, plan, "nested1", "file:///nested1.mp4", "nested1.mp4", 19_500L
        )!!
        assertEquals(listOf("pre", "nested1", "post"), replacement.clips.map { it.id })
        val nested = replacement.nestedClip
        assertEquals("Nested Clip", nested.name)
        assertEquals(ClipType.VIDEO, nested.type)
        assertEquals(0, nested.trackIndex)
        assertEquals(19_500L, nested.durationMs)
        assertEquals(0L, nested.trimStartMs)
        assertEquals(19_500L, nested.trimEndMs)
        assertEquals(10_000L, nested.timelineOffsetMs)
        assertTrue(nested.isNestedClip)
        assertEquals(listOf("a", "b"), nested.nestedSourceClipIds)
        assertEquals(20_000L, nested.nestedSourceSpanDurationMs)
        assertEquals("nested1.mp4", nested.nestedRenderedFileName)
        // No baked-in edits ride on the replacement clip itself.
        assertEquals(1f, nested.speedMultiplier)
        assertTrue(nested.speedPoints.isEmpty())
        assertTrue(nested.keyframes.isEmpty())
        assertNull(nested.frozenSourceUri)
    }

    @Test
    fun `replacement aborts when the project changed after planning`() {
        val clips = listOf(video("a"), video("b"))
        val plan = success(planNest(clips, setOf("a", "b")))
        val changed = listOf(video("a"), video("b").copy(name = "edited"))
        assertNull(buildNestedReplacement(changed, plan, "n", "file:///n.mp4", "n.mp4", 5_000L))
        assertNull(buildNestedReplacement(clips, plan, "n", "file:///n.mp4", "n.mp4", 0L))
    }
}
