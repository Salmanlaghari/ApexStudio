package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.VideoFitMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlinx.coroutines.flow.update

/**
 * Verifies the real ViewModel add path: the generated preview sample must not
 * survive, the stock clip lands on the main track at COVER with its real
 * duration, the timeline total is recomputed, and the playhead is clamped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StockAddDurationTest {
    @Test
    fun `adding stock removes sample recomputes total and clamps playhead`() {
        val vm = EditorViewModel()
        val sample = MediaClip(
            "sample", "Sample_V1.mp4", "file:///data/apex_sample_cinematic.mp4",
            10_000L, trimEndMs = 10_000L, type = ClipType.VIDEO, trackIndex = 0
        )
        val real = MediaClip(
            "real", "real.mp4", "file:///real.mp4", 3_000L, trimEndMs = 3_000L,
            type = ClipType.VIDEO, trackIndex = 0
        )
        val project = Project("p", "Free Stock", 10_000L, clips = listOf(sample, real))
        vm._state.update {
            it.copy(
                project = project,
                durationMs = 10_000L,
                playerPositionMs = 8_000L,
                currentTimeMs = 8_000L
            )
        }
        // The live playhead mirror must match the state mirror (as it does
        // in production) so refreshTimelineDuration clamps from 8s -> 5s.
        vm._playerPosition.value = 8_000L

        // Explicit duration skips the on-device probe in tests; production
        // probes the downloaded file before this call.
        vm.addDownloadedMediaClip("Stock photo", "file:///stock.jpg", isVideo = false, durationMs = 2_000L)

        val state = vm.state.value
        val clips = state.project!!.clips
        assertTrue("generated sample leaked into the project", clips.none { isGeneratedSampleClip(it) })
        val stock = clips.single { it.name == "Stock photo" }
        assertEquals(0, stock.trackIndex)
        assertEquals(ClipType.IMAGE, stock.type)
        assertEquals(VideoFitMode.COVER, stock.videoFitMode)
        assertEquals(2_000L, stock.durationMs)
        // real 3s + stock 2s = 5s (the 10s sample must not extend the total).
        assertEquals(5_000L, state.durationMs)
        assertEquals(5_000L, state.project!!.durationMs)
        // playhead was 8s; it is clamped to the true 5s total.
        assertEquals(5_000L, state.playerPositionMs)
        assertEquals(5_000L, state.currentTimeMs)
    }
}