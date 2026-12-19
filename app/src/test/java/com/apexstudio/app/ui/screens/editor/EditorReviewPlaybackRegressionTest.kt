package com.apexstudio.app.ui.screens.editor

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import com.apexstudio.app.data.media.TimelineThumbnailCacheKey
import com.apexstudio.app.domain.model.*
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.*
import java.lang.reflect.Proxy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorReviewPlaybackRegressionTest {
    private val first = MediaClip("first", "First", "file:///first.mp4", 6_000L,
        trimStartMs = 1_000L, trimEndMs = 6_000L)
    private val second = first.copy(id = "second", uri = "file:///second.mp4", speedMultiplier = 2f)
    private val clips = listOf(first, second)

    /** A Player API recorder; these tests validate binding order, not decoder behavior. */
    private class RecordingPlayer {
        var item: MediaItem? = null
        var rate = PlaybackParameters(1.7f)
        var playbackState = Player.STATE_ENDED
        var positionMs = 0L
        val calls = mutableListOf<String>()
        var seek: Long? = null
        var itemStartPositionMs: Long? = null
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "setMediaItem" -> {
                    item = args!![0] as MediaItem
                    itemStartPositionMs = args.getOrNull(1) as? Long
                    calls += "item"; null
                }
                "prepare" -> { calls += "prepare"; null }
                "setPlaybackParameters" -> { rate = args!![0] as PlaybackParameters; calls += "rate"; null }
                "seekTo" -> { seek = args!![0] as Long; calls += "seek"; null }
                "setPlayWhenReady" -> { calls += "ready:${args!![0]}"; null }
                "getCurrentMediaItem" -> item
                "getPlaybackState" -> playbackState
                "getCurrentPosition" -> positionMs
                "play" -> { calls += "play"; null }
                "pause" -> { calls += "pause"; null }
                else -> error("Unexpected Player call ${method.name}")
            }
        } as Player
    }

    @Test fun previewReadinessRequiresAFrameFromTheCurrentlyBoundSource() {
        assertFalse(isPreviewFrameReadyForSource("clip-b", "clip-a", 4L, 3L, isImage = false, hasPlayer = true))
        assertTrue(isPreviewFrameReadyForSource("clip-b", "clip-b", 4L, 3L, isImage = false, hasPlayer = true))
        assertFalse(isPreviewFrameReadyForSource("clip-b", "clip-b", 3L, 3L, isImage = false, hasPlayer = true))
        assertFalse(isPreviewFrameReadyForSource(null, null, 0L, 0L, isImage = false, hasPlayer = true))
        assertTrue(isPreviewFrameReadyForSource(null, null, 0L, 0L, isImage = false, hasPlayer = true, isTransitionFrameRendered = true))
        assertTrue(isPreviewFrameReadyForSource("still", null, 0L, 0L, isImage = true, hasPlayer = false))
        // Frame rendered before the bind baseline was captured, player
        // still READY on that source: ready, never a latched spinner.
        assertTrue(isPreviewFrameReadyForSource("clip-b", "clip-b", 3L, 3L, isImage = false, hasPlayer = true, playerReadyForSource = true))
        assertFalse(isPreviewFrameReadyForSource("clip-b", "clip-a", 3L, 3L, isImage = false, hasPlayer = true, playerReadyForSource = true))
    }

    @Test fun firstFrameWatchdogTargetsAStalledMainVideoEvenWhileBuffering() {
        fun shouldWatch(
            clipType: ClipType? = ClipType.VIDEO,
            hasPlayer: Boolean = true,
            isMainPlayer: Boolean = true,
            firstFrameRendered: Boolean = false,
            isTransitionPreview: Boolean = false,
            playerError: String? = null,
        ) = shouldWatchForPreviewFrameStall(
            clipType = clipType,
            hasPlayer = hasPlayer,
            isMainPlayer = isMainPlayer,
            firstFrameRendered = firstFrameRendered,
            isTransitionPreview = isTransitionPreview,
            playerError = playerError,
        )

        // The stall states themselves (BUFFERING / not READY) must be
        // watched — gating on READY is what let the spinner latch forever.
        assertTrue(shouldWatch())
        assertFalse(shouldWatch(clipType = ClipType.IMAGE))
        assertFalse(shouldWatch(hasPlayer = false))
        assertFalse(shouldWatch(isMainPlayer = false))
        assertFalse(shouldWatch(firstFrameRendered = true))
        assertFalse(shouldWatch(isTransitionPreview = true))
        assertFalse(shouldWatch(playerError = "decoder error"))
    }

    @Test fun stallTrackerFallsBackToRawBeforeGivingUpWhenEffectsAreActive() {
        val tracker = PreviewStallTracker(timeoutMs = 1_000L)
        tracker.begin("clip-a", nowMs = 0L)
        assertEquals(PreviewStallAction.NONE, tracker.evaluate(999L, effectsActive = true))
        assertEquals(PreviewStallAction.FALLBACK_TO_RAW, tracker.evaluate(1_000L, effectsActive = true))
        tracker.onFallbackApplied(nowMs = 1_000L)
        assertEquals(PreviewStallAction.NONE, tracker.evaluate(1_999L, effectsActive = true))
        // One self re-prepare before any error UI / Retry tap.
        assertEquals(PreviewStallAction.REPREPARE, tracker.evaluate(2_000L, effectsActive = true))
        tracker.onReprepareApplied(nowMs = 2_000L)
        assertEquals(PreviewStallAction.NONE, tracker.evaluate(2_999L, effectsActive = true))
        assertEquals(PreviewStallAction.SHOW_ERROR, tracker.evaluate(3_000L, effectsActive = true))
    }

    @Test fun stallTrackerSkipsRawFallbackWhenNoEffectsAreActive() {
        val tracker = PreviewStallTracker(timeoutMs = 1_000L)
        tracker.begin("clip-a", nowMs = 0L)
        assertEquals(PreviewStallAction.REPREPARE, tracker.evaluate(1_000L, effectsActive = false))
        tracker.onReprepareApplied(nowMs = 1_000L)
        assertEquals(PreviewStallAction.SHOW_ERROR, tracker.evaluate(2_000L, effectsActive = false))
    }

    @Test fun stallTrackerStopsOnceAFrameRendersAndResetsPerSource() {
        val tracker = PreviewStallTracker(timeoutMs = 1_000L)
        tracker.begin("clip-a", nowMs = 0L)
        tracker.frameRendered("clip-a")
        assertEquals(PreviewStallAction.NONE, tracker.evaluate(60_000L, effectsActive = true))

        // Re-beginning the same source keeps the original clock.
        tracker.begin("clip-a", nowMs = 0L)
        tracker.begin("clip-a", nowMs = 900L)
        assertEquals(PreviewStallAction.FALLBACK_TO_RAW, tracker.evaluate(1_000L, effectsActive = true))
        tracker.onFallbackApplied(nowMs = 1_000L)

        // A new source gets a fresh two-stage budget.
        tracker.begin("clip-b", nowMs = 5_000L)
        assertEquals(PreviewStallAction.NONE, tracker.evaluate(5_999L, effectsActive = true))
        assertEquals(PreviewStallAction.FALLBACK_TO_RAW, tracker.evaluate(6_000L, effectsActive = true))
    }

    @Test fun decoderAndFrameFailuresFallBackToRawPreviewOnce() {
        // Prince, 14 Dec 2026: Laghari Pack filter tap -> paused
        // re-prepare -> MediaCodec decoder-init failure
        // (640x368 @ 59.97fps, format_supported=YES) showed a raw
        // "Video Load Error" dump. Decoder failures must get the
        // same raw fallback as frame-processing failures, once.
        val recoverable = listOf(
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_INIT_FAILED,
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODING_FAILED,
            androidx.media3.common.PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED,
            androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSING_FAILED,
            androidx.media3.common.PlaybackException.ERROR_CODE_VIDEO_FRAME_PROCESSOR_INIT_FAILED,
        )
        recoverable.forEach { code ->
            assertEquals(
                PreviewErrorAction.RAW_FALLBACK,
                previewErrorAction(code, alreadyRawFallback = false)
            )
            // Raw source already failed: plain error, no re-prepare loop.
            assertEquals(
                PreviewErrorAction.SHOW_PLAIN_ERROR,
                previewErrorAction(code, alreadyRawFallback = true)
            )
            val message = previewPlainErrorMessage(code)
            assertFalse(message.contains("MediaCodec"))
            assertFalse(message.contains("format="))
        }
        assertEquals(
            PreviewErrorAction.SHOW_PLAIN_ERROR,
            previewErrorAction(
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                alreadyRawFallback = false
            )
        )
        assertEquals(
            "The video couldn't be played in preview. Tap Retry.",
            previewPlainErrorMessage(
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND
            )
        )
    }

    @Test fun beautyEditsTargetVideoClipAndSliderValuesAreLiveUniforms() {
        // Prince, 14 Dec 2026: Glow/Lips/Teeth/Warmth stuck at 0%.
        // A selected adjustment layer swallowed the beauty writes
        // while preview renders the main video clip's config.
        val adjustment = first.copy(id = "adj", type = ClipType.IMAGE, trackIndex = 1)
        val overlay = first.copy(id = "ov", type = ClipType.OVERLAY, trackIndex = 2)
        val clips = listOf(adjustment, overlay, first, second)
        assertEquals(first, resolveGpuFilterTargetClip(clips, "adj"))
        assertEquals(first, resolveGpuFilterTargetClip(clips, "ov"))
        assertEquals(second, resolveGpuFilterTargetClip(clips, "second"))
        assertEquals(first, resolveGpuFilterTargetClip(clips, null))

        // Beauty values are live uniforms: changing Glow/Lips/Teeth/
        // Warmth must not change the structural preview key (no GL
        // chain reinstall / decoder re-prepare per slider tick),
        // while beauty on/off still does.
        val glow = GpuFilterConfig(beauty = BeautySettings(glow = 0.65f))
        val lipsTeethWarmth = GpuFilterConfig(
            beauty = BeautySettings(lips = 0.5f, teeth = 0.35f, warmth = 0.4f)
        )
        assertEquals(
            gpuFilterConfigPreviewKey(glow),
            gpuFilterConfigPreviewKey(lipsTeethWarmth)
        )
        assertFalse(
            gpuFilterConfigPreviewKey(glow) ==
                gpuFilterConfigPreviewKey(GpuFilterConfig())
        )
    }

    @Test fun itemBindingResetsOldCurveRateEvenWhenNextConstantMultiplierMatches() {
        val recorder = RecordingPlayer()
        val next = second.copy(speedMultiplier = 1f)
        bindEditorPreviewItem(recorder.player, MediaItem.Builder().setUri(next.uri).setMediaId(next.id).build(),
            next, listOf(first, next), 6_000L, true)
        assertEquals(1f, recorder.rate.speed, 0f)
        // Atomic bind (RealFix): start position travels with the item,
        // no separate seekTo decoder restart at the junction.
        assertEquals(2_000L, recorder.itemStartPositionMs)
        assertNull(recorder.seek)
        assertEquals(listOf("item", "prepare", "rate", "ready:true"), recorder.calls)
        val bad = next.copy(speedMultiplier = Float.NaN)
        bindEditorPreviewItem(recorder.player, MediaItem.fromUri(bad.uri), bad, listOf(bad), 0L, false)
        assertEquals(SpeedCurveMath.sanitizeConstantSpeed(Float.NaN), recorder.rate.speed, 0f)
        assertEquals("ready:false", recorder.calls.last())
    }

    @Test fun replayWaitsForFirstItemBindingInsteadOfSeekingOrPlayingLastItem() {
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(second.id).build()
        resumeEditorPreview(recorder.player, clips, 0L)
        assertEquals(listOf("pause"), recorder.calls)
        assertNull(recorder.seek)
        recorder.calls.clear()
        recorder.item = MediaItem.Builder().setMediaId(first.id).build()
        resumeEditorPreview(recorder.player, clips, 0L)
        assertEquals(1_000L, recorder.seek)
        assertEquals(listOf("seek", "play"), recorder.calls)
    }

    @Test fun endedSourceBeforeProjectEndSeeksMappedPositionNotTrimHead() {
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(second.id).build()
        resumeEditorPreview(recorder.player, clips, 6_000L)
        assertEquals(3_000L, recorder.seek)
        assertEquals(listOf("seek", "play"), recorder.calls)
    }

    @Test fun alignedResumeSeeksEndedSourceEvenInsideTolerance() {
        // Kilo PR #536: align branch must not skip the ENDED seek when the
        // stale position happens to sit inside the 250ms tolerance —
        // play() alone does not restart an ended player.
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(second.id).build()
        recorder.playbackState = Player.STATE_ENDED
        recorder.positionMs = 3_000L
        resumeEditorPreview(recorder.player, clips, 6_000L, alignToProjectPosition = true)
        assertEquals(3_000L, recorder.seek)
        assertEquals(listOf("seek", "play"), recorder.calls)
    }

    @Test fun revealAfterTransitionFailoverAlignsSourceClockToLiveProjectTime() {
        // 1.0.3 / 98da9d7a device regression: while transitionPreviewReady
        // was true the source ExoPlayer sat paused at 1000ms while the
        // composition drove the project to 6000ms. Revealing it without a
        // seek made the project clock jump back -> "video hung".
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(second.id).build()
        recorder.playbackState = Player.STATE_READY
        recorder.positionMs = 1_000L
        assertTrue(
            reconcileSourcePreviewPosition(
                recorder.player, clips, 6_000L, playing = true
            )
        )
        assertEquals(3_000L, recorder.seek)
        assertEquals(listOf("seek", "ready:true"), recorder.calls)
    }

    @Test fun revealWithoutDriftDoesNotRestartDecoder() {
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(first.id).build()
        recorder.playbackState = Player.STATE_READY
        recorder.positionMs = 1_000L
        assertTrue(reconcileSourcePreviewPosition(recorder.player, clips, 0L, playing = true))
        assertNull(recorder.seek)
    }

    @Test fun revealLeavesGenuineRebindToTheBindingEffect() {
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(first.id).build()
        recorder.playbackState = Player.STATE_READY
        assertFalse(reconcileSourcePreviewPosition(recorder.player, clips, 6_000L, playing = true))
        assertEquals(emptyList<String>(), recorder.calls)
    }

    @Test fun photoAtProjectStartDoesNotReplayAnOldVideo() {
        val recorder = RecordingPlayer()
        recorder.item = MediaItem.Builder().setMediaId(second.id).build()
        resumeEditorPreview(recorder.player, listOf(first.copy(type = ClipType.IMAGE), second), 0L)
        assertEquals(listOf("pause"), recorder.calls)
    }

    @Test fun playAtOrBeyondEndResetsAllProjectClocksWithoutChangingSelectionOrLayers() {
        val audio = AudioTrack("music", "Music", first.uri, trimEndMs = 9_000L, sourceDurationMs = 9_000L)
        val project = Project("p", "Project", 9_000L, clips = clips, audioTracks = listOf(audio))
        for (position in listOf(9_000L, 9_100L)) {
            val vm = EditorViewModel()
            vm._state.value = EditorState(project = project, selectedClipId = second.id,
                durationMs = 9_000L, playerPositionMs = 8_900L, currentTimeMs = 8_900L)
            vm._playerPosition.value = position
            vm.setPlaying(true)
            assertTrue(vm.state.value.isPlaying)
            assertEquals(0L, vm.playerPositionFlow.value)
            assertEquals(0L, vm.state.value.playerPositionMs)
            assertEquals(0L, vm.state.value.currentTimeMs)
            assertEquals(first.id, timelinePreviewClip(clips, vm.playerPositionFlow.value)?.id)
            assertEquals(second.id, vm.state.value.selectedClipId)
            assertEquals(project, vm.state.value.project)
        }
    }

    @Test fun playBeforeEndPreservesLivePosition() {
        val vm = EditorViewModel()
        vm._state.value = EditorState(durationMs = 9_000L, playerPositionMs = 5_000L)
        vm._playerPosition.value = 5_050L
        vm.setPlaying(true)
        assertEquals(5_050L, vm.playerPositionFlow.value)
    }

    @Test fun previewSelectionAndFilmstripResolveTheSameClipAndSourceFrameAtThePlayhead() {
        val positionMs = 5_500L
        val preview = requireNotNull(timelinePreviewClip(clips, positionMs))
        val selectedState = EditorState(
            project = Project("p", "Project", 9_000L, clips = clips),
            selectedClipId = preview.id,
            durationMs = 9_000L,
            playerPositionMs = positionMs,
        )
        val clipRelativeOutputMs = ClipTimeMapping.outputAtProjectTime(clips, preview, positionMs)
        val thumbnail = TimelineThumbnailCacheKey.from(preview, clipRelativeOutputMs, 160, 90)

        assertEquals("second", preview.id)
        assertEquals(preview.id, selectedState.selectedClipId)
        assertEquals(preview.uri, thumbnail.uri)
        assertEquals(2_000L, thumbnail.sourceTimeMs)
    }

    @Test fun selectedPhotoKeyframeActionUsesOnlyTheActivePhotoAtTheLivePlayhead() {
        val photo = first.copy(id = "photo", uri = "file:///photo.jpg", type = ClipType.IMAGE,
            trimStartMs = 0L, trimEndMs = 6_000L)
        val project = Project("photo-project", "Photo", 6_000L, clips = listOf(photo))
        val state = EditorState(project = project, selectedClipId = photo.id,
            durationMs = 6_000L, playerPositionMs = 2_500L)

        assertEquals(photo, selectedKeyframeVideo(state))
        assertNull("An inactive playhead cannot keyframe the selected photo",
            selectedKeyframeVideo(state.copy(playerPositionMs = 6_000L)))
        assertNull("A hidden photo layer cannot be edited",
            selectedKeyframeVideo(state.copy(hiddenVideoLayers = setOf(0))))
        assertNull("No selection must never fall back to a preview clip",
            selectedKeyframeVideo(state.copy(selectedClipId = null)))

        val vm = EditorViewModel()
        vm._state.value = state
        vm._playerPosition.value = 2_500L
        vm.toggleKeyframeAtPlayheadFor(photo.id)
        assertEquals(listOf(2_500L), vm.state.value.project!!.clips.single().keyframes.keyframes.map { it.timeMs })

        vm.toggleKeyframeAtPlayheadFor(photo.id)
        assertTrue(vm.state.value.project!!.clips.single().keyframes.keyframes.isEmpty())
    }

    @Test fun selectedImageOverlayKeyframeRequiresThePlayheadInsideItsRange() {
        val imageOverlay = first.copy(id = "image-overlay", type = ClipType.IMAGE, trackIndex = 1,
            timelineOffsetMs = 2_000L, trimStartMs = 0L, trimEndMs = 1_000L)
        val project = Project("overlay-photo-project", "Overlay photo", 6_000L, clips = listOf(imageOverlay))
        val state = EditorState(project = project, selectedClipId = imageOverlay.id,
            durationMs = 6_000L, playerPositionMs = 2_500L)

        assertEquals(imageOverlay, selectedKeyframeVideo(state))
        assertNull(selectedKeyframeVideo(state.copy(playerPositionMs = 1_999L)))
        assertNull(selectedKeyframeVideo(state.copy(playerPositionMs = 3_000L)))
        assertNull(selectedKeyframeVideo(state.copy(playerPositionMs = 2_500L, hiddenVideoLayers = setOf(1))))
        val endingAtZero = imageOverlay.copy(id = "negative-image-overlay", timelineOffsetMs = -1_000L)
        assertNull(selectedKeyframeVideo(state.copy(project = project.copy(clips = listOf(endingAtZero)),
            selectedClipId = endingAtZero.id, playerPositionMs = 0L)))
    }

    @Test fun keyframeControlsRequireActiveSelectedVideoAndRespectBoundariesAndHiddenTracks() {
        val state = EditorState(project = Project("p", "Project", 9_000L, clips = clips),
            selectedClipId = first.id, playerPositionMs = 4_999L)
        assertEquals(first, selectedKeyframeVideo(state))
        assertNull(selectedKeyframeVideo(state.copy(playerPositionMs = 5_000L)))
        assertEquals(second, selectedKeyframeVideo(state.copy(selectedClipId = second.id, playerPositionMs = 5_000L)))
        assertNull(selectedKeyframeVideo(state.copy(selectedClipId = second.id, playerPositionMs = 7_500L)))
        assertNull(selectedKeyframeVideo(state.copy(hiddenVideoLayers = setOf(0))))
        val overlay = first.copy(id = "pip", type = ClipType.OVERLAY, trackIndex = 1,
            timelineOffsetMs = 2_000L, trimStartMs = 0L, trimEndMs = 1_000L)
        val overlayState = state.copy(project = state.project!!.copy(clips = clips + overlay), selectedClipId = overlay.id)
        assertNull(selectedKeyframeVideo(overlayState.copy(playerPositionMs = 1_999L)))
        assertEquals(overlay, selectedKeyframeVideo(overlayState.copy(playerPositionMs = 2_000L)))
        assertNull(selectedKeyframeVideo(overlayState.copy(playerPositionMs = 3_000L)))
        assertNull(selectedKeyframeVideo(overlayState.copy(playerPositionMs = 2_000L, hiddenVideoLayers = setOf(1))))
        assertNull(selectedKeyframeVideo(overlayState.copy(playerPositionMs = 2_000L, selectedTextOverlayId = "text")))
    }

    @Test
    fun `shouldAutoRetryRawFallback false when playing even retries zero`() {
        assertFalse(shouldAutoRetryRawFallback(true, 0, true))
        assertFalse(shouldAutoRetryRawFallback(true, 1, true))
    }

    @Test
    fun `shouldAutoRetryRawFallback true when paused retries less than two`() {
        assertTrue(shouldAutoRetryRawFallback(true, 0, false))
        assertTrue(shouldAutoRetryRawFallback(true, 1, false))
    }

    @Test
    fun `shouldAutoRetryRawFallback false when retries exhausted`() {
        assertFalse(shouldAutoRetryRawFallback(true, 2, false))
        assertFalse(shouldAutoRetryRawFallback(true, 5, false))
    }

    @Test
    fun `shouldAutoRetryRawFallback false when raw inactive`() {
        assertFalse(shouldAutoRetryRawFallback(false, 0, false))
        assertFalse(shouldAutoRetryRawFallback(false, 0, true))
    }
}
