package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.timeline.KeyframeSpeedPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * End-to-end ViewModel + Export + Persistence regression tests for
 * Overlay + Keyframe + Timeline Layers:
 * - overlay add stacking order (ascending trackIndex, export matches preview)
 * - duplicate preserves offset, transform, and keyframes on a new track + undo/redo
 * - 1000% (10.0x) zoom clamp & pan outside 0..1 when zoomed
 * - remove/trim/split undo/redo
 * - keyframe interpolation across scale, position, rotation, opacity
 * - JSON project save/reopen round-trip preserves overlays & keyframes
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@OptIn(ExperimentalCoroutinesApi::class)
class OverlayKeyframeTimelineRegressionTest {
    private val mainDispatcher = UnconfinedTestDispatcher()
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun mainClip() = MediaClip(
        id = "main",
        name = "main",
        uri = "file:///main.mp4",
        durationMs = 20_000L,
        trimEndMs = 20_000L,
        type = ClipType.VIDEO,
        trackIndex = 0
    )

    private fun overlayClip(
        id: String,
        trackIndex: Int = 1,
        offsetMs: Long = 1_000L,
        scale: Float = 0.6f,
        keyframes: List<Keyframe> = emptyList()
    ) = MediaClip(
        id = id,
        name = id,
        uri = "file:///$id.png",
        durationMs = 10_000L,
        trimEndMs = 10_000L,
        type = ClipType.OVERLAY,
        trackIndex = trackIndex,
        timelineOffsetMs = offsetMs,
        pipX = 0.5f,
        pipY = 0.5f,
        pipScale = scale,
        pipRotationDeg = 15f,
        pipOpacity = 0.8f,
        keyframes = KeyframeTrack(keyframes)
    )

    private fun vmWith(vararg clips: MediaClip) = EditorViewModel().also { vm ->
        vm._state.update {
            it.copy(
                project = Project(
                    id = "proj-okt",
                    name = "OKT Test",
                    durationMs = 20_000L,
                    clips = clips.toList()
                ),
                durationMs = 20_000L,
                selectedClipId = clips.firstOrNull()?.id,
                selectedOverlayClipId = clips.firstOrNull { c -> c.isOverlayLayerClip }?.id
            )
        }
    }

    @Test
    fun nextOverlayImportLayerAssignsAscendingSeparateTracks() {
        val occupied = mutableListOf<Int>()
        val first = nextOverlayImportLayer(null, occupied)
        occupied += first
        val second = nextOverlayImportLayer(null, occupied)
        occupied += second
        val third = nextOverlayImportLayer(null, occupied)
        assertEquals(listOf(1, 2, 3), listOf(first, second, third))
    }

    @Test
    fun buildPipOverlayExportConfigsSortsAscendingByTrackIndexSoNewerOverlayDrawsOnTop() {
        val late = overlayClip("ov-top", trackIndex = 3, offsetMs = 0L)
        val mid = overlayClip("ov-mid", trackIndex = 2, offsetMs = 0L)
        val early = overlayClip("ov-base", trackIndex = 1, offsetMs = 0L)
        val configs = buildPipOverlayExportConfigs(
            clips = listOf(mainClip(), late, early, mid),
            hiddenVideoLayers = emptySet()
        )
        assertEquals(
            listOf("file:///ov-base.png", "file:///ov-mid.png", "file:///ov-top.png"),
            configs.map { it.uri }
        )
    }

    @Test
    fun duplicateOverlayClipCreatesNewTrackPreservingTransformAndKeyframesWithUndoRedo() {
        val kfs = listOf(
            KeyframeSpeedPreset.SMOOTH.applyTo(
                Keyframe(id = "k1", timeMs = 1_000L, translateX = 0.5f, translateY = 0.5f, scale = 0.6f, opacity = 1f)
            ),
            KeyframeSpeedPreset.BOUNCE.applyTo(
                Keyframe(id = "k2", timeMs = 4_000L, translateX = 0.5f, translateY = 0.5f, scale = 2.5f, rotationDeg = 45f, opacity = 0.9f)
            )
        )
        val original = overlayClip("ov1", trackIndex = 1, offsetMs = 2_000L, scale = 0.6f, keyframes = kfs)
        val vm = vmWith(mainClip(), original)

        vm.duplicateOverlayClip("ov1")

        val afterDup = vm.state.value.project!!.clips.filter { it.isOverlayLayerClip }
        assertEquals(2, afterDup.size)
        val copy = afterDup.first { it.id != "ov1" }
        assertNotEquals(original.trackIndex, copy.trackIndex)
        assertTrue("Duplicate trackIndex must be higher (on top)", copy.trackIndex > original.trackIndex)
        assertEquals(original.timelineOffsetMs, copy.timelineOffsetMs)
        assertEquals(original.pipX, copy.pipX, 0.0001f)
        assertEquals(original.pipY, copy.pipY, 0.0001f)
        assertEquals(original.pipScale, copy.pipScale, 0.0001f)
        assertEquals(original.pipRotationDeg, copy.pipRotationDeg, 0.0001f)
        assertEquals(original.pipOpacity, copy.pipOpacity, 0.0001f)
        assertEquals(2, copy.keyframes.keyframes.size)
        assertEquals(KeyframeCurve.BOUNCE, copy.keyframes.keyframes[1].curve)
        assertEquals(copy.id, vm.state.value.selectedOverlayClipId)

        vm.undo()
        assertEquals(1, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })
        vm.redo()
        assertEquals(2, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })
    }

    @Test
    fun overlayZoomReaches1000PercentAndAllowsPanningBeyondUnitBounds() {
        val ov = overlayClip("ov1", trackIndex = 1, scale = 0.6f)
        val vm = vmWith(mainClip(), ov)

        vm.scaleOverlayClip("ov1", 12.0f, persist = true)
        val scaled = vm.state.value.project!!.clips.first { it.id == "ov1" }
        assertEquals(10.0f, scaled.pipScale, 0.001f)

        vm.moveOverlayClip("ov1", dx = -3.0f, dy = 3.0f, persist = true)
        val moved = vm.state.value.project!!.clips.first { it.id == "ov1" }
        assertEquals(-2.5f, moved.pipX, 0.001f)
        assertEquals(3.5f, moved.pipY, 0.001f)
    }

    @Test
    fun removeTrimAndSplitOverlayWorkWithUndoRedo() {
        val ov = overlayClip("ov1", trackIndex = 1, offsetMs = 1_000L, scale = 0.6f)
        val vm = vmWith(mainClip(), ov)

        vm.trimClip("ov1", startMs = 1_000L, endMs = 7_000L)
        assertEquals(1_000L, vm.state.value.project!!.clips.first { it.id == "ov1" }.trimStartMs)
        vm.undo()
        assertEquals(0L, vm.state.value.project!!.clips.first { it.id == "ov1" }.trimStartMs)

        vm.splitClip("ov1", atMs = 4_000L)
        assertEquals(2, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })
        vm.undo()
        assertEquals(1, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })

        vm.removeOverlayClip("ov1")
        assertEquals(0, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })
        vm.undo()
        assertEquals(1, vm.state.value.project!!.clips.count { it.isOverlayLayerClip })
    }

    @Test
    fun keyframeInterpolationAnimatesPositionScaleRotationAndOpacity() {
        val track = KeyframeTrack(
            listOf(
                Keyframe(
                    id = "a", timeMs = 0L,
                    translateX = 0.5f, translateY = 0.5f,
                    scale = 0.5f, rotationDeg = 0f, opacity = 0.2f,
                    curve = KeyframeCurve.LINEAR
                ),
                Keyframe(
                    id = "b", timeMs = 2_000L,
                    translateX = 0.9f, translateY = 0.3f,
                    scale = 2.5f, rotationDeg = 180f, opacity = 1.0f,
                    curve = KeyframeCurve.LINEAR
                )
            )
        )
        val mid = track.interpolateAt(1_000L)
        assertEquals(0.7f, mid.translateX, 0.001f)
        assertEquals(0.4f, mid.translateY, 0.001f)
        assertEquals(1.5f, mid.scale, 0.001f)
        assertEquals(90f, mid.rotationDeg, 0.1f)
        assertEquals(0.6f, mid.opacity, 0.001f)
    }

    @Test
    fun projectJsonRoundTripPreservesZoomedOverlayAndKeyframes() {
        val kf1 = KeyframeSpeedPreset.SLOW.applyTo(
            Keyframe(id = "k1", timeMs = 0L, translateX = 0.5f, translateY = 0.5f, scale = 0.6f, opacity = 1f)
        )
        val kf2 = KeyframeSpeedPreset.BOUNCE.applyTo(
            Keyframe(id = "k2", timeMs = 3_000L, translateX = -1.2f, translateY = 1.4f, scale = 4.5f, rotationDeg = 90f, opacity = 0.7f)
        )
        val project = Project(
            id = "rt",
            name = "Round Trip",
            durationMs = 20_000L,
            clips = listOf(mainClip(), overlayClip("ov-rt", trackIndex = 2, scale = 4.5f, keyframes = listOf(kf1, kf2)).copy(pipX = -1.2f))
        )
        val encoded = json.encodeToString(Project.serializer(), project)
        val decoded = json.decodeFromString(Project.serializer(), encoded)
        val ov = decoded.clips.first { it.id == "ov-rt" }
        assertEquals(2, ov.trackIndex)
        assertEquals(4.5f, ov.pipScale, 0.0001f)
        assertEquals(-1.2f, ov.pipX, 0.0001f)
        assertEquals(2, ov.keyframes.keyframes.size)
        assertEquals(KeyframeCurve.BEZIER, ov.keyframes.keyframes[0].curve)
        assertEquals(KeyframeSpeedPreset.SLOW.cp1X!!, ov.keyframes.keyframes[0].bezierCp1X!!, 0.0001f)
        assertEquals(KeyframeCurve.BOUNCE, ov.keyframes.keyframes[1].curve)
    }
}
