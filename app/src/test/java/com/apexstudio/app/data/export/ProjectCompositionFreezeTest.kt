package com.apexstudio.app.data.export

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.FreezeInsertPlan
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.PhotoEditSettings
import com.apexstudio.app.domain.model.planFreezeInsert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectCompositionFreezeTest {
    private fun video(id: String) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", durationMs = 10_000L,
        trimEndMs = 10_000L, type = ClipType.VIDEO
    )

    private fun frozenProjectClips(): List<MediaClip> {
        val plan = planFreezeInsert(listOf(video("v1")), "v1", 4_000L, "frz1", "file:///frz1.jpg")
        assertTrue(plan is FreezeInsertPlan.Success)
        return (plan as FreezeInsertPlan.Success).clips
    }

    @Test
    fun `composition plan is left video, held image, right video with exact offsets`() {
        val plan = ProjectCompositionTimeline.build(frozenProjectClips())

        assertEquals(3, plan.entries.size)
        assertEquals(emptyList<String>(), plan.excludedClipIds)
        val (left, freeze, right) = plan.entries
        assertEquals(ClipType.VIDEO, left.clip.type)
        assertEquals(0L, left.timelineStartMs)
        assertEquals(4_000L, left.timelineEndMs)

        assertEquals(ClipType.IMAGE, freeze.clip.type)
        assertEquals(4_000L, freeze.timelineStartMs)
        assertEquals(6_000L, freeze.timelineEndMs)
        assertEquals(2_000L, freeze.durationMs)
        // Any output offset inside the freeze maps back to the one held frame.
        assertEquals(freeze.sourceStartMs, freeze.sourceTimeAtOutputOffset(0L))
        assertEquals(freeze.sourceStartMs, freeze.sourceTimeAtOutputOffset(1_999L))

        assertEquals(ClipType.VIDEO, right.clip.type)
        assertEquals(6_000L, right.timelineStartMs)
        assertEquals(12_000L, right.timelineEndMs)
        assertEquals(12_000L, plan.durationMs)
    }

    @Test
    fun `freeze has no audio segment while video halves keep theirs`() {
        val plan = ProjectTransitionTimeline.build(frozenProjectClips())
        val audioOwners = plan.audioSegments.map { it.clip.id }
        assertEquals(listOf("v1", "frz1_right"), audioOwners)
        // The frozen span [4000, 6000) has no audio owner: it is silent.
        assertNull(plan.audioSegmentAt(5_000L))
        assertEquals("v1", plan.audioSegmentAt(3_999L)!!.clip.id)
        assertEquals("frz1_right", plan.audioSegmentAt(6_000L)!!.clip.id)
    }

    @Test
    fun `export gate accepts a freeze project but still rejects plain photos`() {
        assertNull(projectCompositionUnsupportedReason(frozenProjectClips(), ExportEngine.ExportConfig()))

        val photo = video("p").copy(type = ClipType.IMAGE)
        assertTrue(
            projectCompositionUnsupportedReason(listOf(photo), ExportEngine.ExportConfig())!!
                .contains("photo")
        )
    }

    @Test
    fun `export gate fails closed for malformed freeze clips`() {
        val freeze = frozenProjectClips().first { it.isFreezeFrame }

        val noUri = frozenProjectClips().map { if (it.isFreezeFrame) it.copy(uri = "") else it }
        assertTrue(
            projectCompositionUnsupportedReason(noUri, ExportEngine.ExportConfig())!!
                .contains("no extracted frame image")
        )

        val noTimestamp = frozenProjectClips().map {
            if (it.isFreezeFrame) it.copy(frozenAtSourceTimeMs = null) else it
        }
        assertTrue(
            projectCompositionUnsupportedReason(noTimestamp, ExportEngine.ExportConfig())!!
                .contains("missing its source timestamp")
        )

        val photoEdited = frozenProjectClips().map {
            if (it.isFreezeFrame) {
                it.copy(photoEdit = PhotoEditSettings(filterId = "lut_x"))
            } else it
        }
        assertTrue(
            projectCompositionUnsupportedReason(photoEdited, ExportEngine.ExportConfig())!!
                .contains("photo-only edits")
        )
        assertTrue(freeze.isFreezeFrame)
    }
}
