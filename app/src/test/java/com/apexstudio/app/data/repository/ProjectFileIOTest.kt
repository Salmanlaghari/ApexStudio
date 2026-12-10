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
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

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
    fun readZipRejectsOversizedProjectEntry() {
        // 40 MB of one repeated byte compresses to almost nothing but must
        // be rejected on inflation, not loaded into memory.
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"format":"apexproj","version":1,"projectId":"orig-id","mediaRefs":["content://media/1","content://media/2"]}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("project.json"))
            val chunk = ByteArray(1024 * 1024) { 'a'.code.toByte() }
            repeat(40) { zip.write(chunk) }
            zip.closeEntry()
        }
        val r = ProjectFileIO.readZip(ByteArrayInputStream(bytes.toByteArray()))
        assertTrue(r is ProjectFileIO.ImportResult.Error)
    }

    @Test
    fun readZipRejectsManifestProjectMismatch() {
        val projectJson = kotlinx.serialization.json.Json { encodeDefaults = true }
            .encodeToString(com.apexstudio.app.domain.model.Project.serializer(), sampleProject())
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write("""{"format":"apexproj","version":1,"projectId":"someone-else","mediaRefs":["content://media/1","content://media/2"]}""".toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("project.json"))
            zip.write(projectJson.toByteArray())
            zip.closeEntry()
        }
        val r = ProjectFileIO.readZip(ByteArrayInputStream(bytes.toByteArray()))
        assertTrue(r is ProjectFileIO.ImportResult.Error)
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
