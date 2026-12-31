package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.ProjectAudioEffects
import com.apexstudio.app.domain.model.TextOverlay
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProjectTemplateStoreTest {

    private fun sampleProject(): Project = Project(
        id = "proj-1",
        name = "Summer Reel",
        durationMs = 6_000L,
        resolution = "1080P",
        fps = 60,
        clips = listOf(
            MediaClip(
                id = "c1",
                name = "Intro",
                uri = "content://video/1",
                durationMs = 3_000L,
                trimStartMs = 0L,
                trimEndMs = 3_000L,
                speedMultiplier = 1.5f,
                textOverlays = listOf(TextOverlay.of(text = "Hello", id = "ov1")),
            ),
            MediaClip(
                id = "c2",
                name = "Outro",
                uri = "content://video/2",
                durationMs = 3_000L,
                trimStartMs = 0L,
                trimEndMs = 3_000L,
                timelineOffsetMs = 3_000L,
            ),
        ),
        audioTracks = listOf(AudioTrack(id = "a1", name = "Music", uri = "content://audio/1", volume = 0.6f)),
        audioEffects = ProjectAudioEffects(lowEQ = 200, reverbEnabled = true, reverbPreset = 2),
    )

    @Test
    fun `captureFrom and encode-decode round-trip cleanly with blank name fallback`() {
        val project = sampleProject()
        val tpl = UserProjectTemplateStore.captureFrom(project, rawName = "   ", id = "tpl-1", nowMs = 42L)
        assertEquals("Summer Reel Template", tpl.name)
        assertEquals(2, tpl.clipSlots.size)
        assertEquals(1, tpl.audioSlots.size)
        assertEquals(200.toShort(), tpl.audioEffects.lowEQ)

        val decoded = UserProjectTemplateStore.decode(UserProjectTemplateStore.encode(tpl))
        assertEquals(tpl, decoded)
    }

    @Test
    fun `toEditableProject creates fresh IDs preserves structure and uses replacement URIs`() {
        val tpl = UserProjectTemplateStore.captureFrom(sampleProject(), rawName = "Reel V2", id = "tpl-2")
        var counter = 0
        val rebuilt = UserProjectTemplateStore.toEditableProject(
            template = tpl,
            replacementUris = listOf("content://new/1", "content://new/2"),
            idProvider = { "gen-${++counter}" },
            nowMs = 99L,
        )
        assertNotEquals("tpl-2", rebuilt.id)
        assertEquals("Reel V2", rebuilt.name)
        assertEquals(2, rebuilt.clips.size)
        assertEquals("content://new/1", rebuilt.clips[0].uri)
        assertEquals(1.5f, rebuilt.clips[0].speedMultiplier, 0.0001f)
        assertEquals("Hello", rebuilt.clips[0].textOverlays.first().text)
        assertNotEquals("ov1", rebuilt.clips[0].textOverlays.first().id)
        assertEquals(tpl.audioEffects, rebuilt.audioEffects)
    }

    @Test
    fun `file store saves lists newest first and deletes templates`() {
        val dir = Files.createTempDirectory("user_tpl_test").toFile()
        try {
            val older = UserProjectTemplateStore.captureFrom(sampleProject(), "Older", id = "t1", nowMs = 10L)
            val newer = UserProjectTemplateStore.captureFrom(sampleProject(), "Newer", id = "t2", nowMs = 20L)
            UserProjectTemplateStore.saveToDir(dir, older)
            UserProjectTemplateStore.saveToDir(dir, newer)
            assertEquals(listOf("t2", "t1"), UserProjectTemplateStore.listFromDir(dir).map { it.id })
            assertTrue(UserProjectTemplateStore.deleteFromDir(dir, "t1"))
            assertEquals(listOf("t2"), UserProjectTemplateStore.listFromDir(dir).map { it.id })
        } finally {
            dir.deleteRecursively()
        }
    }
}
