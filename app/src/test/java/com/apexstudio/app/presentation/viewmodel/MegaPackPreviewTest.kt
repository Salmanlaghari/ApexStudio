package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.megapack.MegaPack
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.timeline.animationTransformAt
import com.apexstudio.app.domain.model.timeline.sharedVideoClip
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.ui.screens.editor.previewStallWatchdogFirstFrameRendered
import com.apexstudio.app.ui.screens.editor.shouldAttachTransitionSurface
import com.apexstudio.app.ui.screens.editor.shouldShowRenderingPreviewOverlay
import com.apexstudio.app.ui.screens.editor.transitionPreviewFirstFrameTimeoutMs
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Mega Pack live preview + device-bug regressions (Prince, 10 Dec 2026):
 * preview must not mutate the project, cancel restores transport,
 * apply persists once and plays from the window, and applying a shake
 * writes keyframes the preview sampler actually reads at peak.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MegaPackPreviewTest {

    private fun vmWithProject(): EditorViewModel {
        val clip = MediaClip(
            id = "main-1", name = "Main", uri = "file:///main.mp4",
            durationMs = 20_000L, trimStartMs = 0L, trimEndMs = 10_000L,
            trackIndex = 0, type = ClipType.VIDEO, timelineOffsetMs = 0L
        )
        val next = clip.copy(id = "main-2", timelineOffsetMs = 10_000L)
        val vm = EditorViewModel()
        vm._state.value = EditorState(
            project = Project(
                id = "p1", name = "P", durationMs = 20_000L,
                clips = listOf(clip, next)
            ),
            durationMs = 20_000L,
            selectedClipId = "main-1",
            playerPositionMs = 4_000L,
            isPlaying = false
        )
        vm._playerPosition.value = 4_000L
        return vm
    }

    @Test
    fun previewDoesNotMutateProjectAndCancelRestoresTransport() {
        val vm = vmWithProject()
        val before = vm._state.value.project
        val bass = MegaPack.presets.first { it.id == "shk_bass_tremor" }
        assertNull(vm.previewMegaPreset(bass))
        val preview = vm._state.value.megaPreview
        assertNotNull(preview)
        assertEquals(before, vm._state.value.project)
        assertFalse(vm._state.value.canUndo)
        assertTrue(vm._state.value.isPlaying)
        assertEquals(0L, preview!!.windowStartMs)
        vm.cancelMegaPreview()
        assertNull(vm._state.value.megaPreview)
        assertEquals(before, vm._state.value.project)
        assertFalse(vm._state.value.isPlaying)
        assertEquals(4_000L, vm._state.value.playerPositionMs)
    }

    @Test
    fun replacingPreviewKeepsOriginalReturnPoint() {
        val vm = vmWithProject()
        val bass = MegaPack.presets.first { it.id == "shk_bass_tremor" }
        val grade = MegaPack.presets.first { it.grade != null && !it.hasTransformKeyframes }
        assertNull(vm.previewMegaPreset(bass))
        assertNull(vm.previewMegaPreset(grade))
        assertEquals(4_000L, vm._state.value.megaPreview!!.returnPlayheadMs)
        vm.cancelMegaPreview()
        assertEquals(4_000L, vm._state.value.playerPositionMs)
    }

    @Test
    fun applyPreviewPersistsOnceAndPlaysFromWindow() {
        val vm = vmWithProject()
        val bass = MegaPack.presets.first { it.id == "shk_bass_tremor" }
        assertNull(vm.previewMegaPreset(bass))
        assertNull(vm.applyMegaPreview())
        assertNull(vm._state.value.megaPreview)
        val clip = vm._state.value.project!!.clips.first { it.id == "main-1" }
        assertTrue(clip.keyframes.keyframes.isNotEmpty())
        assertTrue(vm._state.value.canUndo)
        assertTrue(vm._state.value.isPlaying)
        assertEquals(0L, vm._state.value.playerPositionMs)
    }

    @Test
    fun appliedShakeKeyframesAreSampledByPreviewPathAtPeak() {
        val vm = vmWithProject()
        val bass = MegaPack.presets.first { it.id == "shk_bass_tremor" }
        assertNull(vm.applyMegaPreset(bass))
        val project = vm._state.value.project!!
        val clip = project.clips.first { it.id == "main-1" }
        // Apply seeks to the window and plays (paused rest frame was
        // the "Applied but no motion" bug).
        assertTrue(vm._state.value.isPlaying)
        // Legacy track peak is visibly non-zero.
        val peak = clip.keyframes.keyframes.maxOf {
            maxOf(abs(it.translateX), abs(it.translateY))
        }
        assertTrue("peak translate $peak too small to see", peak >= 0.02f)
        // The typed shared clip the preview sampler reads carries the
        // same animation and samples non-zero at the peak time.
        val shared = project.sharedVideoClip("main-1")
        assertNotNull(shared)
        val peakTime = clip.keyframes.keyframes.maxByOrNull {
            maxOf(abs(it.translateX), abs(it.translateY))
        }!!.timeMs
        val sampled = shared!!.animationTransformAt(peakTime)
        assertTrue(
            "sampled transform at peak must move: $sampled",
            maxOf(abs(sampled.translateX), abs(sampled.translateY)) >= 0.01f
        )
    }

    @Test
    fun everyShakePeaksVisibly() {
        val shakes = MegaPack.presets.filter { it.hasTransformKeyframes }
        assertTrue(shakes.isNotEmpty())
        for (preset in shakes) {
            val peak = preset.keyframes.maxOf { kf ->
                maxOf(
                    abs(kf.translateX), abs(kf.translateY),
                    abs(kf.scale - 1f), abs(kf.rotationDeg) / 90f,
                    abs(kf.opacity - 1f)
                )
            }
            assertTrue("${preset.id} peak $peak invisible on phone preview", peak >= 0.015f)
        }
    }

    @Test
    fun previewWindowMath() {
        val bass = MegaPack.presets.first { it.id == "shk_bass_tremor" }
        assertEquals(0L to 1_300L, megaPreviewWindow(bass, 0L, 10_000L))
        val transition = MegaPack.presets.first { it.transitionId != null }
        val (start, end) = megaPreviewWindow(transition, 0L, 10_000L)
        assertTrue(start < 10_000L && end > 10_000L)
        val grade = MegaPack.presets.first { it.grade != null && it.transitionId == null && !it.hasTransformKeyframes }
        assertEquals(2_000L to 5_000L, megaPreviewWindow(grade, 2_000L, 10_000L))
    }

    @Test
    fun transitionTimeoutScalesWithEntriesAndCaps() {
        assertEquals(12_000L, transitionPreviewFirstFrameTimeoutMs(0))
        assertTrue(transitionPreviewFirstFrameTimeoutMs(4) > 12_000L)
        assertEquals(30_000L, transitionPreviewFirstFrameTimeoutMs(100))
    }

    @Test
    fun transitionSurfaceAttachesBeforeFirstFrame() {
        // Surface must attach as soon as the player exists, before any
        // first-frame callback can fire (black-after-Apply regression).
        assertTrue(shouldAttachTransitionSurface(eligible = true, failed = false, hasPlayer = true))
        assertFalse(shouldAttachTransitionSurface(eligible = false, failed = false, hasPlayer = true))
        assertFalse(shouldAttachTransitionSurface(eligible = true, failed = true, hasPlayer = true))
        assertFalse(shouldAttachTransitionSurface(eligible = true, failed = false, hasPlayer = false))
    }

    @Test
    fun renderingOverlaySuppressedDuringPlaybackBoundaryCrossing() {
        assertTrue(shouldShowRenderingPreviewOverlay(false, isPlaying = false, everRenderedFrame = false))
        assertTrue(shouldShowRenderingPreviewOverlay(false, isPlaying = true, everRenderedFrame = false))
        assertFalse(shouldShowRenderingPreviewOverlay(false, isPlaying = true, everRenderedFrame = true))
        assertFalse(shouldShowRenderingPreviewOverlay(true, isPlaying = false, everRenderedFrame = true))
        // Paused seek after a frame was already rendered: ExoPlayer may not
        // re-fire onRenderedFirstFrame, so the scrim must not latch on.
        assertFalse(shouldShowRenderingPreviewOverlay(false, isPlaying = false, everRenderedFrame = true))
    }

    @Test
    fun previewStallWatchdogPausedSeekWatchesRawStatePlaybackBoundarySuppresses() {
        // Paused seek, frame already rendered: scrim hidden, but the
        // watchdog must still watch the raw first-frame state (armed).
        assertEquals(
            false,
            previewStallWatchdogFirstFrameRendered(
                firstFrameRendered = false,
                isPlaying = false,
                everRenderedFrame = true,
            ),
        )
        // Playing across a clip boundary: last frame stays up and the
        // player is progressing, so the watchdog stays suppressed.
        assertEquals(
            true,
            previewStallWatchdogFirstFrameRendered(
                firstFrameRendered = false,
                isPlaying = true,
                everRenderedFrame = true,
            ),
        )
        // First-ever bind: watch the raw state, paused or playing.
        assertEquals(
            false,
            previewStallWatchdogFirstFrameRendered(
                firstFrameRendered = false,
                isPlaying = false,
                everRenderedFrame = false,
            ),
        )
        assertEquals(
            false,
            previewStallWatchdogFirstFrameRendered(
                firstFrameRendered = false,
                isPlaying = true,
                everRenderedFrame = false,
            ),
        )
        // First frame rendered: nothing to watch.
        assertEquals(
            true,
            previewStallWatchdogFirstFrameRendered(
                firstFrameRendered = true,
                isPlaying = false,
                everRenderedFrame = false,
            ),
        )
    }
}
