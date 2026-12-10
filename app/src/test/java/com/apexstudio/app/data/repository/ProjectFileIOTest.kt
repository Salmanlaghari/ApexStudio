package com.apexstudio.app.data.repository

import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class ProjectFileIOTest {

    private fun sampleProject() = Project(
        id = "orig-id",
        name = "Round Trip",
        durationMs = 12_000L,
        clips = listOf(
            MediaClip(
                id = "c1", name = "clip.mp4", uri = "content://media/1",
                durationMs = 12_000L, trimEndMs = 12_000L
            )
        ),
        audioTracks = listOf(AudioTrack(id = "a1", name = "song.mp3", uri = "content://media/2"))
    )

    @Test
    fun zipRoundTripPreservesProjectAndAssignsNewId() {
        val out = ByteArrayOutputStream()
        ProjectFileIO.writeZip(sampleProject(), out)
        val result = ProjectFileIO.readZip(ByteArrayInputStream(out.toByteArray()))
        assertTrue(result is ProjectFileIO.ImportResult.Ok)
        val ok = result as ProjectFileIO.ImportResult.Ok
        assertEquals("Round Trip", ok.project.name)
        assertEquals(1, ok.project.clips.size)
        assertNotEquals("orig-id", ok.project.id)
        assertEquals(listOf("content://media/1", "content://media/2"), ok.mediaRefs)
    }

    @Test
    fun readZipRejectsNonZip() {
        val r = ProjectFileIO.readZip(ByteArrayInputStream("hello".toByteArray()))
        assertTrue(r is ProjectFileIO.ImportResult.Error)
    }

    @Test
    fun mediaRefsDeduplicates() {
        val p = sampleProject().copy(
            clips = sampleProject().clips + sampleProject().clips.first().copy(id = "c2")
        )
        assertEquals(2, ProjectFileIO.mediaRefsOf(p).size)
    }
}
