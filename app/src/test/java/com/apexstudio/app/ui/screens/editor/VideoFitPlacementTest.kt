package com.apexstudio.app.ui.screens.editor

import com.apexstudio.app.data.export.compositionFitScales
import com.apexstudio.app.data.export.ProjectTransitionTimeline
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.presentation.viewmodel.withImportedMainVideoFitDefault
import org.junit.Assert.assertEquals
import org.junit.Test

class VideoFitPlacementTest {
    @Test
    fun `legacy clip defaults to fit while imported clip state can persist cover`() {
        assertEquals(VideoFitMode.FIT, MediaClip("legacy", "legacy", "uri", 1_000L, trimEndMs = 1_000L).videoFitMode)
        assertEquals(VideoFitMode.COVER, MediaClip(
            "new", "new", "uri", 1_000L, trimEndMs = 1_000L,
            videoFitMode = VideoFitMode.COVER
        ).videoFitMode)
    }

    @Test
    fun `only imported main-track video and image clips receive cover default`() {
        val video = MediaClip("video", "video", "uri", 1_000L, trimEndMs = 1_000L)
        val image = video.copy(id = "image", type = ClipType.IMAGE)
        val overlay = video.copy(id = "overlay", type = ClipType.OVERLAY, trackIndex = 1)
        assertEquals(VideoFitMode.COVER, withImportedMainVideoFitDefault(video).videoFitMode)
        // Stock photos must fill the frame by default too, not letterbox.
        assertEquals(VideoFitMode.COVER, withImportedMainVideoFitDefault(image).videoFitMode)
        assertEquals(VideoFitMode.FIT, withImportedMainVideoFitDefault(overlay).videoFitMode)
    }

    @Test
    fun `framing target includes main image so the fit control reaches photos`() {
        val image = MediaClip(
            "img", "photo.jpg", "file:///photo.jpg", 5_000L, trimEndMs = 5_000L,
            type = ClipType.IMAGE, videoFitMode = VideoFitMode.FIT
        )
        val video = MediaClip(
            "vid", "vid.mp4", "file:///vid.mp4", 5_000L, trimEndMs = 5_000L,
            type = ClipType.VIDEO, videoFitMode = VideoFitMode.COVER
        )
        val clips = listOf(image, video)
        val plan = ProjectTransitionTimeline.build(clips)
        assertEquals("Fit/Cover framing must target the main photo at 1s", image, framingClipForPreview(plan, clips, 1_000L))
        assertEquals("Fit/Cover framing must target the main video at 6s", video, framingClipForPreview(plan, clips, 6_000L))
    }

    @Test
    fun `stock photo default cover fills portrait composition in landscape project`() {
        val (fitX, fitY) = compositionFitScales(4f / 5f, 9f / 16f, VideoFitMode.FIT)
        val (coverX, coverY) = compositionFitScales(4f / 5f, 9f / 16f, VideoFitMode.COVER)
        // FIT contains the 4:5 photo (width-limited); COVER fills the 9:16 frame (height-limited).
        assertEquals(1f, fitX, 0f)
        assertEquals((9f / 16f) / (4f / 5f), fitY, 0.0001f)
        assertEquals((4f / 5f) / (9f / 16f), coverX, 0.0001f)
        assertEquals(1f, coverY, 0f)
    }

    @Test
    fun `portrait video fit preserves full image and cover fills landscape composition`() {
        val (fitX, fitY) = compositionFitScales(9f / 16f, 16f / 9f, VideoFitMode.FIT)
        val (coverX, coverY) = compositionFitScales(9f / 16f, 16f / 9f, VideoFitMode.COVER)
        assertEquals(9f / 16f / (16f / 9f), fitX, 0.0001f)
        assertEquals(1f, fitY, 0f)
        assertEquals(1f, coverX, 0f)
        assertEquals((16f / 9f) / (9f / 16f), coverY, 0.0001f)
    }

    @Test
    fun `landscape video fit preserves full image and cover fills portrait composition`() {
        val (fitX, fitY) = compositionFitScales(16f / 9f, 9f / 16f, VideoFitMode.FIT)
        val (coverX, coverY) = compositionFitScales(16f / 9f, 9f / 16f, VideoFitMode.COVER)
        assertEquals(1f, fitX, 0f)
        assertEquals((9f / 16f) / (16f / 9f), fitY, 0.0001f)
        assertEquals((16f / 9f) / (9f / 16f), coverX, 0.0001f)
        assertEquals(1f, coverY, 0f)
    }

    @Test
    fun `square source uses contain letterbox and cover crop without distortion`() {
        val (fitX, fitY) = compositionFitScales(1f, 16f / 9f, VideoFitMode.FIT)
        val (coverX, coverY) = compositionFitScales(1f, 16f / 9f, VideoFitMode.COVER)
        assertEquals(9f / 16f, fitX, 0.0001f)
        assertEquals(1f, fitY, 0f)
        assertEquals(1f, coverX, 0f)
        assertEquals(16f / 9f, coverY, 0.0001f)

        val fitBounds = previewContentBounds(1_600f, 900f, 1f, isCoverMode = false)!!
        val coverBounds = previewContentBounds(1_600f, 900f, 1f, isCoverMode = true)!!
        assertEquals(350f, fitBounds.left, 0.01f)
        assertEquals(1_250f, fitBounds.right, 0.01f)
        assertEquals(0f, coverBounds.left, 0f)
        assertEquals(1_600f, coverBounds.right, 0f)
    }
}
