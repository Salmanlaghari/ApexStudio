package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.transform.FreeClipTransform
import com.apexstudio.app.domain.model.transform.persistFreeTransformToClip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The free-clip transform math used by the VM entry points: overlay clips write
 * back to their backwards-compatible pip* fields, main clips use the keyframe
 * track, and reset returns to the frame centre / 100% / 0°.
 *
 * The VM-side guards (selection/project state) are covered by the overlay-free
 * rejection assertions; the pure persistence contract is asserted here because
 * [persistFreeTransformToClip] is the single write path both preview and export
 * read from.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FreeTransformControllerTest {

    private fun overlayClip(
        pipX: Float,
        pipY: Float,
        pipScale: Float,
        pipRotationDeg: Float
    ): MediaClip = MediaClip(
        id = "ov",
        name = "overlay",
        uri = "file:///ov.mp4",
        durationMs = 1000L,
        trimEndMs = 1000L,
        type = ClipType.OVERLAY,
        trackIndex = 1,
        timelineOffsetMs = 0L,
        pipX = pipX,
        pipY = pipY,
        pipScale = pipScale,
        pipRotationDeg = pipRotationDeg
    )

    private fun mainClipWithKeyframe(scale: Float = 2f): MediaClip = MediaClip(
        id = "main",
        name = "main",
        uri = "file:///main.mp4",
        durationMs = 1000L,
        trimEndMs = 1000L,
        type = ClipType.VIDEO,
        trackIndex = 0,
        timelineOffsetMs = 0L,
        keyframes = KeyframeTrack(keyframes = listOf(Keyframe.identity(0L, "kf0").copy(scale = scale)))
    )

    @Test
    fun freeTransformOfOverlayClipIsIdentityAtBase() {
        val free = EditorViewModel().freeTransformOfClip(overlayClip(0.5f, 0.5f, 0.35f, 0f))
        assertEquals(0.5f, free.centerX, 1e-6f)
        assertEquals(0.5f, free.centerY, 1e-6f)
        assertEquals(1f, free.zoom, 1e-6f)
        assertEquals(0f, free.rawRotationDeg, 1e-6f)
    }

    @Test
    fun overlayFreeIdentityRoundTripsToTheSamePersistedBase() {
        val clip = overlayClip(0.3f, 0.6f, 0.3f, 0f)
        val applied = persistFreeTransformToClip(clip, EditorViewModel().freeTransformOfClip(clip), playheadMs = 0L)
        assertEquals(clip.pipX, applied.pipX, 1e-5f)
        assertEquals(clip.pipY, applied.pipY, 1e-5f)
        assertEquals(clip.pipScale, applied.pipScale, 1e-5f)
        assertEquals(clip.pipRotationDeg, applied.pipRotationDeg, 1e-5f)
    }

    @Test
    fun overlayFreeTransformAppliesZoomAndRotation() {
        val clip = overlayClip(0.5f, 0.5f, 0.3f, 0f)
        val applied = persistFreeTransformToClip(
            clip,
            EditorViewModel().freeTransformOfClip(clip).scale(2f).rotate(90f),
            playheadMs = 0L
        )
        assertEquals(0.5f, applied.pipX, 1e-5f)
        assertEquals(0.5f, applied.pipY, 1e-5f)
        assertEquals(0.6f, applied.pipScale, 1e-4f)
        assertEquals(90f, applied.pipRotationDeg, 1e-4f)
    }

    @Test
    fun resetFreeTransformReturnsToFrameCentreAndBaseScale() {
        val clip = overlayClip(0.25f, 0.75f, 0.4f, 120f)
        val applied = persistFreeTransformToClip(
            clip,
            EditorViewModel().freeTransformOfClip(clip).resetTransform(keepPosition = false),
            playheadMs = 0L
        )
        assertEquals(0.5f, applied.pipX, 1e-5f)
        assertEquals(0.5f, applied.pipY, 1e-5f)
        assertEquals(clip.pipScale, applied.pipScale, 1e-4f)
        assertEquals(clip.pipRotationDeg, applied.pipRotationDeg, 1e-5f)
    }

    @Test
    fun resetKeepingPositionKeepsThePan() {
        val clip = overlayClip(0.25f, 0.75f, 0.4f, 120f)
        val reset = EditorViewModel().freeTransformOfClip(clip).resetTransform(keepPosition = true)
        assertEquals(0.25f, reset.centerX, 1e-6f)
        assertEquals(0.75f, reset.centerY, 1e-6f)
        assertEquals(1f, reset.zoom, 1e-6f)
        assertEquals(0f, reset.rawRotationDeg, 1e-5f)
    }

    @Test
    fun nonOverlayClipHasNoOverlayFreeTransformPath() {
        val main = mainClipWithKeyframe()
        assertFalse(main.isOverlayLayerClip)
        assertFalse(EditorViewModel().applyOverlayClipFreeTransform("main", FreeClipTransform(), persist = false))
        assertFalse(EditorViewModel().applyOverlayClipFreeTransform("missing", FreeClipTransform(), persist = false))
    }

    @Test
    fun mainClipUsesKeyframeTrackBaseAndWritesBack() {
        val main = mainClipWithKeyframe()
        val free = EditorViewModel().freeTransformOfClip(main)
        assertEquals(2f, free.zoom, 1e-6f) // base scale is the persisted zoom
        val applied = persistFreeTransformToClip(
            main,
            // Main keyframes store absolute values, so this is a 2x gesture
            // applied to the existing 2x base scale.
            FreeClipTransform(centerX = 0.2f, centerY = 0.3f, zoom = 4f, rotationDeg = 45f),
            playheadMs = 0L
        )
        assertFalse(applied.keyframes == main.keyframes)
        val interpolated = applied.keyframes.interpolateAt(0L)
        assertEquals(0.2f, interpolated.translateX, 1e-5f)
        assertEquals(0.3f, interpolated.translateY, 1e-5f)
        assertEquals(4f, interpolated.scale, 1e-4f)
        assertEquals(45f, interpolated.rotationDeg, 1e-4f)
    }
}
