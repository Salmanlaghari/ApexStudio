package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.video.VideoUpscaleEngine
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoUpscaleControllerPolicyTest {
    @Test fun acceptsOnlyBoundedLandscapeOrPortraitX3Sources() {
        val landscape = VideoUpscaleEngine.validateSource(640, 360, 179_466)
        assertEquals(1920, landscape.outputWidth)
        assertEquals(1080, landscape.outputHeight)

        val portrait = VideoUpscaleEngine.validateSource(360, 640, 179_466)
        assertEquals(1080, portrait.outputWidth)
        assertEquals(1920, portrait.outputHeight)
        VideoUpscaleEngine.validateSource(640, 360, VideoUpscaleEngine.MAX_DURATION_MS)

        // Big phone videos fit-downscale into the ESPCN box, not rejected.
        val bigPortrait = VideoUpscaleEngine.validateSource(1080, 1920, 1_000)
        assertEquals(1080, bigPortrait.outputWidth)
        assertEquals(1920, bigPortrait.outputHeight)
        val bigLandscape = VideoUpscaleEngine.validateSource(1920, 1080, 1_000)
        assertEquals(1920, bigLandscape.outputWidth)
        assertEquals(1080, bigLandscape.outputHeight)
        assertInvalid { VideoUpscaleEngine.validateSource(640, 360, VideoUpscaleEngine.MAX_DURATION_MS + 1L) }
        // Faster than 30 fps is processed at 30 fps, not rejected.
        VideoUpscaleEngine.validateSource(640, 360, 1_000, frameRate = 60)
        VideoUpscaleEngine.validateSource(640, 360, VideoUpscaleEngine.MAX_DURATION_MS, frameRate = 60)
        assertInvalid { VideoUpscaleEngine.validateSource(641, 361, 1_000) } // odd dims
    }

    @Test fun sourceDurationPreflightExplainsOwnersClipAndBoundaryBeforeAnyProcessing() {
        assertEquals(null, VideoUpscaleEngine.sourceDurationBlockReason(30_000L))
        assertEquals(null, VideoUpscaleEngine.sourceDurationBlockReason(179_466L))
        assertEquals(null, VideoUpscaleEngine.sourceDurationBlockReason(VideoUpscaleEngine.MAX_DURATION_MS))
        val reason = VideoUpscaleEngine.sourceDurationBlockReason(VideoUpscaleEngine.MAX_DURATION_MS + 1L)!!
        assertTrue(reason.contains("This video is 05:00.001 long"))
        assertTrue(reason.contains("05:00 or shorter"))
        assertTrue(reason.contains("timeline trim will not shorten the source"))
    }

    @Test fun engineFailuresAreMappedToShortActionableMessages() {
        assertTrue(videoUpscaleFailureMessage(IllegalArgumentException("AAC audio only")).contains("silent video or one with AAC"))
        assertTrue(videoUpscaleFailureMessage(IllegalArgumentException("Video exceeds the 9,000-frame processing limit")).contains("Try again"))
        assertTrue(videoUpscaleFailureMessage(IllegalStateException("native codec failure")).contains("Try another video"))
    }

    @Test fun selectedMainVideoCommitRequiresExactProjectAndClipSnapshot() {
        val clip = MediaClip(
            id = "video-1", name = "source.mp4", uri = "content://media/source/1",
            durationMs = 10_000, trimStartMs = 1_000, trimEndMs = 8_000,
            type = ClipType.VIDEO, trackIndex = 0
        )
        assertTrue(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, clip))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-2", clip.id, clip))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", "another-clip", clip))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, clip.copy(uri = "content://media/replaced")))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, clip.copy(trimStartMs = 0)))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, clip.copy(type = ClipType.IMAGE)))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, clip.copy(trackIndex = 1)))
        assertFalse(videoUpscaleCanCommit("project-1", clip, "project-1", clip.id, null))
    }

    private fun assertInvalid(block: () -> Unit) {
        try { block() } catch (_: IllegalArgumentException) { return }
        throw AssertionError("Expected input to exceed the upscale processing policy")
    }
}
