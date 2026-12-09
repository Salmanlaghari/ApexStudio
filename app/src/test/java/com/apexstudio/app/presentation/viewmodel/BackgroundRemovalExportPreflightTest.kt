package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.BackgroundRemovalSettings
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.EditorState
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Export must fail closed while background removal (preview-only,
 * PR-A) is on — the matte must never be silently dropped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackgroundRemovalExportPreflightTest {

    private val plain = MediaClip("v", "Video", "file:///video.mp4", 5000, trimEndMs = 5000)
    private val removing = plain.copy(
        id = "r",
        name = "Removing",
        backgroundRemoval = BackgroundRemovalSettings(enabled = true)
    )

    private fun projectOf(vararg clips: MediaClip) = Project("p", "Project", 5000, clips = clips.toList())

    @Test
    fun `no block when removal is off everywhere`() {
        assertNull(backgroundRemovalExportBlockReason(projectOf(plain)))
    }

    @Test
    fun `block names the clip when removal is on for a main-track video`() {
        val reason = backgroundRemovalExportBlockReason(projectOf(removing))
        assertNotNull(reason)
        assertTrue(reason!!.contains("Removing"))
        assertTrue(reason.contains("preview-only"))
    }

    @Test
    fun `no block for removal on non-main tracks or non-video clips`() {
        val overlay = removing.copy(id = "o", type = ClipType.OVERLAY, trackIndex = 1)
        val offTrack = removing.copy(id = "t", trackIndex = 2)
        val image = removing.copy(id = "i", type = ClipType.IMAGE)
        assertNull(backgroundRemovalExportBlockReason(projectOf(plain, overlay, offTrack, image)))
    }

    @Test
    fun `no block when the main track is hidden`() {
        assertNull(backgroundRemovalExportBlockReason(projectOf(removing), hiddenVideoLayers = setOf(0)))
    }

    @Test
    fun `whole-project visual preflight surfaces the block`() {
        val state = EditorState(project = projectOf(removing))
        val reason = projectVisualScopeUnsupportedReason(state)
        assertNotNull(reason)
        assertTrue(reason!!.contains("Background removal"))
    }
}
