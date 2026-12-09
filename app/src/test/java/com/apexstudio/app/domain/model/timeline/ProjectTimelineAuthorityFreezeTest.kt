package com.apexstudio.app.domain.model.timeline

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.FreezeInsertPlan
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.planFreezeInsert
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectTimelineAuthorityFreezeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private fun projectWithFreeze(): Project {
        val video = MediaClip(
            id = "v1", name = "v1", uri = "file:///v1.mp4", durationMs = 10_000L,
            trimEndMs = 10_000L, type = ClipType.VIDEO
        )
        val plan = planFreezeInsert(listOf(video), "v1", 4_000L, "frz1", "file:///frz1.jpg")
        assertTrue(plan is FreezeInsertPlan.Success)
        return Project(
            id = "p", name = "P", durationMs = 12_000L,
            clips = (plan as FreezeInsertPlan.Success).clips
        )
    }

    @Test
    fun `freeze clip survives typed timeline sync round trip`() {
        val synced = projectWithFreeze().syncSharedTimeline(refreshLegacyClipFields = true)
        val freeze = synced.clips.first { it.id == "frz1" }

        assertEquals(ClipType.IMAGE, freeze.type)
        assertTrue(freeze.isFreezeFrame)
        assertEquals("file:///frz1.jpg", freeze.uri)
        assertEquals("file:///v1.mp4", freeze.frozenSourceUri)
        assertEquals(4_000L, freeze.frozenAtSourceTimeMs)
        assertEquals(2_000L, freeze.effectiveDurationMs())
        // The typed V1 track carries it as an IMAGE media clip, not an overlay.
        val v1 = synced.timeline.tracks.filterIsInstance<VideoTrack>().single()
        assertEquals(ClipType.IMAGE, v1.clips.first { it.id == "frz1" }.mediaType)
    }

    @Test
    fun `freeze clip survives project json round trip`() {
        val project = projectWithFreeze()
        val restored = json.decodeFromString<Project>(json.encodeToString(project))
        val freeze = restored.clips.first { it.id == "frz1" }
        assertTrue(freeze.isFreezeFrame)
        assertEquals("file:///v1.mp4", freeze.frozenSourceUri)
        assertEquals(4_000L, freeze.frozenAtSourceTimeMs)
    }

    @Test
    fun `old project json without freeze fields loads unchanged`() {
        val oldJson = """
            {"id":"p","name":"P","durationMs":5000,"clips":[
              {"id":"v1","name":"v1","uri":"file:///v1.mp4","durationMs":5000,"trimEndMs":5000}
            ]}
        """.trimIndent()
        val restored = json.decodeFromString<Project>(oldJson)
        val clip = restored.clips.single()
        assertNull(clip.frozenSourceUri)
        assertNull(clip.frozenAtSourceTimeMs)
        assertTrue(!clip.isFreezeFrame)
    }
}
