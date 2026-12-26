package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProjectOpenDurationTest {
    @Test
    fun `opening a stale project recomputes the real total and clamps the playhead`() {
        val stale = Project(
            id = "p",
            name = "Old project",
            durationMs = 300_000L, // stale 05:00 for a ~5s timeline
            clips = listOf(
                MediaClip(
                    "a", "a.mp4", "file:///a.mp4", 2_000L, trimEndMs = 2_000L,
                    trackIndex = 0
                ),
                MediaClip(
                    "b", "b.mp4", "file:///b.mp4", 3_000L, trimEndMs = 3_000L,
                    trackIndex = 0, timelineOffsetMs = 2_000L
                )
            )
        )

        val (project, playhead) = sanitizeProjectForOpen(stale, 217_000L)

        assertEquals("total must be 2s + 3s, not the stale 05:00", 5_000L, project.durationMs)
        assertEquals("playhead must clamp into the real total", 5_000L, playhead)
    }

    @Test
    fun `opening a project drops the generated preview sample and recomputes`() {
        val sample = MediaClip(
            "sample", "Sample_V1.mp4", "file:///data/apex_sample_cinematic.mp4",
            10_000L, trimEndMs = 10_000L, type = ClipType.OVERLAY, trackIndex = 2
        )
        val real = MediaClip(
            "real", "real.mp4", "file:///real.mp4", 4_000L, trimEndMs = 4_000L,
            trackIndex = 0
        )

        val (project, playhead) = sanitizeProjectForOpen(
            Project("p", "Free Stock", 14_000L, clips = listOf(real, sample)),
            9_000L
        )

        assertTrue("generated preview sample leaked into the project", project.clips.none { isGeneratedSampleClip(it) })
        assertEquals(4_000L, project.durationMs)
        assertEquals(4_000L, playhead)
    }
}