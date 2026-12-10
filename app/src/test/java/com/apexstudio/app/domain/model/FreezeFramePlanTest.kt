package com.apexstudio.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreezeFramePlanTest {
    private fun video(
        id: String,
        durationMs: Long = 10_000L,
        trimStartMs: Long = 0L,
        trimEndMs: Long = durationMs
    ) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = durationMs,
        trimStartMs = trimStartMs, trimEndMs = trimEndMs, type = ClipType.VIDEO
    )

    private fun success(plan: FreezeInsertPlan): FreezeInsertPlan.Success {
        assertTrue("expected Success but was $plan", plan is FreezeInsertPlan.Success)
        return plan as FreezeInsertPlan.Success
    }

    @Test
    fun `canFreezeAtPlayhead applies the source margin on slow-mo clips`() {
        // Kilo (PR #403): at 0.5x, 150ms of timeline from the edge is
        // only 75ms of source — inside the timeline margin but inside
        // the source margin, so Freeze must render disabled.
        val slow = video("v1", durationMs = 10_000L).copy(speedMultiplier = 0.5f)
        assertFalse(canFreezeAtPlayhead(listOf(slow), slow, 150L))
        assertTrue(canFreezeAtPlayhead(listOf(slow), slow, 400L))
        assertFalse(canFreezeAtPlayhead(listOf(slow), slow, 19_850L))
        val normal = video("v2")
        assertFalse(canFreezeAtPlayhead(listOf(normal), normal, 50L))
        assertTrue(canFreezeAtPlayhead(listOf(normal), normal, 5_000L))
        assertFalse(canFreezeAtPlayhead(listOf(normal), normal, 9_950L))
    }

    @Test
    fun `split and insert holds the frame at the playhead for the default duration`() {
        val clip = video("v1")
        val plan = success(planFreezeInsert(listOf(clip), "v1", 4_000L, "frz1", "file:///frz1.jpg"))

        assertEquals(4_000L, plan.sourceTimeMs)
        assertEquals(listOf("v1", "frz1", "frz1_right"), plan.clips.map { it.id })
        assertEquals(4_000L, plan.leftClip.trimEndMs)
        assertEquals(0L, plan.leftClip.trimStartMs)
        assertEquals(4_000L, plan.rightClip.trimStartMs)
        assertEquals(10_000L, plan.rightClip.trimEndMs)

        val freeze = plan.freezeClip
        assertEquals(ClipType.IMAGE, freeze.type)
        assertTrue(freeze.isFreezeFrame)
        assertEquals(2_000L, freeze.effectiveDurationMs())
        assertEquals("file:///v1.mp4", freeze.frozenSourceUri)
        assertEquals(4_000L, freeze.frozenAtSourceTimeMs)
        // Total V1 length grows by exactly the freeze duration.
        assertEquals(12_000L, plan.clips.sumOf { it.effectiveDurationMs() })
    }

    @Test
    fun `source trim is respected when resolving the held frame`() {
        val clip = video("v1", durationMs = 20_000L, trimStartMs = 2_000L, trimEndMs = 12_000L)
        val plan = success(planFreezeInsert(listOf(clip), "v1", 3_000L, "frz1", "file:///frz1.jpg"))
        // 3s into the trimmed output is 5s in the source media.
        assertEquals(5_000L, plan.sourceTimeMs)
        assertEquals(5_000L, plan.leftClip.trimEndMs)
        assertEquals(2_000L, plan.leftClip.trimStartMs)
        assertEquals(5_000L, plan.rightClip.trimStartMs)
    }

    @Test
    fun `constant clip speed maps the playhead to the displayed source frame`() {
        val fast = video("v1", durationMs = 12_000L).copy(speedMultiplier = 2f)
        val plan = success(planFreezeInsert(listOf(fast), "v1", 2_000L, "frz1", "file:///frz1.jpg"))
        assertEquals(4_000L, plan.sourceTimeMs)
    }

    @Test
    fun `speed ramped clip freezes the frame displayed at that timeline instant`() {
        val ramped = video("v1", durationMs = 8_000L).copy(
            speedPoints = SpeedCurveMath.flat(0.5f)
        )
        // At 0.5x, 4s of output shows the source frame at 2s.
        val plan = success(planFreezeInsert(listOf(ramped), "v1", 4_000L, "frz1", "file:///frz1.jpg"))
        assertTrue(kotlin.math.abs(plan.sourceTimeMs - 2_000L) <= 2L)
    }

    @Test
    fun `freeze in a later clip uses that clip's own start and leaves earlier clips untouched`() {
        val first = video("a", durationMs = 5_000L)
        val second = video("b", durationMs = 10_000L)
        val plan = success(planFreezeInsert(listOf(first, second), "b", 7_000L, "frz1", "file:///frz1.jpg"))
        assertEquals(5_000L, plan.clipStartMs)
        assertEquals(2_000L, plan.sourceTimeMs)
        assertEquals(first, plan.clips.first())
        assertEquals(listOf("a", "b", "frz1", "frz1_right"), plan.clips.map { it.id })
    }

    @Test
    fun `playhead at or near a clip edge is rejected`() {
        val clip = video("v1")
        assertTrue(planFreezeInsert(listOf(clip), "v1", 50L, "f", "u") is FreezeInsertPlan.Rejected)
        assertTrue(planFreezeInsert(listOf(clip), "v1", 9_950L, "f", "u") is FreezeInsertPlan.Rejected)
        assertTrue(planFreezeInsert(listOf(clip), "v1", 20_000L, "f", "u") is FreezeInsertPlan.Rejected)
    }

    @Test
    fun `non video and off track clips are rejected`() {
        val image = video("p").copy(type = ClipType.IMAGE)
        assertTrue(planFreezeInsert(listOf(image), "p", 4_000L, "f", "u") is FreezeInsertPlan.Rejected)
        val offTrack = video("v").copy(trackIndex = 1)
        assertTrue(planFreezeInsert(listOf(offTrack), "v", 4_000L, "f", "u") is FreezeInsertPlan.Rejected)
        assertTrue(planFreezeInsert(listOf(video("v")), "missing", 4_000L, "f", "u") is FreezeInsertPlan.Rejected)
    }

    @Test
    fun `ordinary photo clips are not freeze frames`() {
        val photo = video("p").copy(type = ClipType.IMAGE)
        assertNull(photo.frozenSourceUri)
        assertTrue(!photo.isFreezeFrame)
    }
}
