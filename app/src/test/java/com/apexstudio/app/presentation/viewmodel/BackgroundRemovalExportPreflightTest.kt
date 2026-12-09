package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.BackgroundRemovalSettings
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.presentation.state.EditorState
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * PR-B regression: background removal no longer blocks export. The
 * preflight must stay silent for BG-enabled projects — the matte is
 * baked before the export runs (see MatteExportBake.kt), so there
 * is nothing left to fail closed about at preflight time.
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
        assertNull(projectVisualScopeUnsupportedReason(EditorState(project = projectOf(plain))))
    }

    @Test
    fun `no block when removal is on for a main-track video`() {
        assertNull(projectVisualScopeUnsupportedReason(EditorState(project = projectOf(removing))))
    }

    @Test
    fun `no block when removal is on alongside a plain clip`() {
        assertNull(projectVisualScopeUnsupportedReason(EditorState(project = projectOf(plain, removing))))
    }
}
