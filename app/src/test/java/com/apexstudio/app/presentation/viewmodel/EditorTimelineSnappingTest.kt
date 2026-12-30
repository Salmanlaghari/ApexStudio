package com.apexstudio.app.presentation.viewmodel

import android.net.Uri
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.Project
import com.apexstudio.app.domain.model.SpeedPoint
import com.apexstudio.app.domain.model.timeline.Keyframe as SharedKeyframe
import com.apexstudio.app.domain.model.timeline.OverlayItem
import com.apexstudio.app.domain.model.timeline.OverlayTrack
import com.apexstudio.app.domain.model.timeline.Timeline
import com.apexstudio.app.domain.model.timeline.Transform
import kotlinx.coroutines.flow.update
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

import com.apexstudio.app.domain.model.timeline.sharedVideoClip
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorTimelineSnappingTest {
    private fun clip(id: String, durationMs: Long) = MediaClip(
        id = id, name = id, uri = "file:///$id.mp4", type = ClipType.VIDEO,
        durationMs = durationMs, trimEndMs = durationMs
    )

    private fun editor(vararg clips: MediaClip) = EditorViewModel().apply {
        _state.update {
            it.copy(project = Project(id = "snap", name = "Snap", clips = clips.toList(), durationMs = 0L),
                magneticSnapping = true, snapToBeat = false)
        }
    }

    private fun speed(rate: Float) = listOf(SpeedPoint(0f, rate), SpeedPoint(1f, rate))

    @Test fun mainCutPointsUseTrimmedOutputDurationRatherThanSourceDuration() {
        val first = clip("first", 12_000L).copy(trimStartMs = 2_000L, speedPoints = speed(2f))
        val second = clip("second", 4_000L)
        val vm = editor(first, second)
        assertEquals(5_000L, vm.findMagneticSnapPoint(4_930L))
        assertEquals(9_000L, vm.findMagneticSnapPoint(9_060L))
        assertEquals(10_030L, vm.findMagneticSnapPoint(10_030L))
    }

    @Test fun interspersedOverlaysUseTheirPlacementWithoutShiftingLaterMainCuts() {
        val overlay = clip("overlay", 8_000L).copy(type = ClipType.OVERLAY,
            trackIndex = 1, timelineOffsetMs = 20_000L, speedPoints = speed(0.5f))
        val vm = editor(clip("first", 4_000L), overlay, clip("second", 6_000L))
        assertEquals(10_000L, vm.findMagneticSnapPoint(10_080L))
        assertEquals(20_000L, vm.findMagneticSnapPoint(19_920L))
        assertEquals(36_000L, vm.findMagneticSnapPoint(36_080L))
        assertEquals(12_020L, vm.findMagneticSnapPoint(12_020L))
    }

    @Test fun movingClipCanExcludeItsOwnBoundariesFromSnapCandidates() {
        val overlay = clip("overlay", 8_000L).copy(
            type = ClipType.OVERLAY,
            trackIndex = 1,
            timelineOffsetMs = 20_000L
        )
        val vm = editor(clip("main", 4_000L), overlay)

        assertEquals(20_080L, vm.findMagneticSnapPoint(20_080L, 150L, excludeClipId = "overlay"))
        assertEquals(20_000L, vm.findMagneticSnapPoint(20_080L))
    }

    @Test fun absoluteKeyframesAreNotOffsetAgainForLaterClips() {
        val second = clip("second", 10_000L).copy(keyframes = KeyframeTrack(listOf(
            Keyframe(id = "absolute", timeMs = 13_000L)
        )))
        val vm = editor(clip("first", 10_000L), second)
        assertEquals(13_000L, vm.findMagneticSnapPoint(13_080L))
        assertEquals(23_080L, vm.findMagneticSnapPoint(23_080L))
    }

    @Test fun sub100msMainClipsKeepTheirActualCutInsteadOfInventingDuration() {
        val vm = editor(clip("short", 40L), clip("next", 500L))
        assertEquals(40L, vm.findMagneticSnapPoint(42L, 5L))
        assertEquals(540L, vm.findMagneticSnapPoint(542L, 5L))
    }

    @Test fun beatOnlyModeAndDisabledModeRespectTheirToggles() {
        val vm = editor(clip("main", 1_000L))
        vm._state.update { it.copy(magneticSnapping = false, snapToBeat = true,
            beatMarkersMs = listOf(2_000L)) }
        assertEquals(2_000L, vm.findMagneticSnapPoint(2_080L))
        assertEquals(1_080L, vm.findMagneticSnapPoint(1_080L))
        vm._state.update { it.copy(snapToBeat = false) }
        assertEquals(2_080L, vm.findMagneticSnapPoint(2_080L))
        assertEquals(2_080L, vm.findNearestBeat(2_080L))
    }

    @Test fun invalidBeatMarkersAndExtremeDifferencesCannotOverflowNearestChoice() {
        val vm = editor()
        vm._state.update { it.copy(snapToBeat = true,
            beatMarkersMs = listOf(Long.MIN_VALUE, Long.MAX_VALUE, 1_000L)) }
        assertEquals(1_000L, vm.findNearestBeat(1_080L))
        assertEquals(Long.MAX_VALUE, vm.findNearestBeat(Long.MAX_VALUE - 1L))
        vm._state.update { it.copy(beatSnapThresholdMs = -1L) }
        assertEquals(1_080L, vm.findNearestBeat(1_080L))
        assertEquals(-1L, vm.findNearestBeat(-1L))
    }

    @Test fun cumulativeAndOverlayEndsSaturateInsteadOfWrapping() {
        val overlay = clip("overlay", 1_000L).copy(type = ClipType.OVERLAY,
            trackIndex = 1, timelineOffsetMs = Long.MAX_VALUE - 100L)
        val vm = editor(clip("long", Long.MAX_VALUE - 1_000L), clip("last", 2_000L), overlay)
        assertEquals(Long.MAX_VALUE, vm.findMagneticSnapPoint(Long.MAX_VALUE - 1L, 5L))
        assertEquals(500L, vm.findMagneticSnapPoint(500L, 5L))
    }

    @Test fun equidistantSnapCandidatesPreferEarlierTimelinePoint() {
        val vm = editor()
        vm._state.update { it.copy(snapToBeat = true, beatMarkersMs = listOf(1_100L, 900L)) }
        assertEquals(900L, vm.findNearestBeat(1_000L))
        assertEquals(900L, vm.findMagneticSnapPoint(1_000L))
    }

    @Test fun sharedTimelineKeyframesParticipateInMagneticSnapping() {
        val vm = editor(clip("main", 10_000L))
        val sharedClip = com.apexstudio.app.domain.model.timeline.VideoClip(
            id = "main",
            uri = android.net.Uri.parse("file:///main.mp4"),
            inMs = 0L,
            outMs = 10_000L,
            opacityKeyframes = listOf(
                com.apexstudio.app.domain.model.timeline.Keyframe(6_200L, 0.5f)
            )
        )
        vm._state.update { state ->
            val project = state.project!!
            state.copy(project = project.copy(timeline = com.apexstudio.app.domain.model.timeline.Timeline(
                tracks = listOf(com.apexstudio.app.domain.model.timeline.VideoTrack(
                    id = "v1", lane = 0, clips = listOf(sharedClip)
                ))
            )))
        }

        assertEquals(6_200L, vm.findMagneticSnapPoint(6_250L, 100L))
    }

    @Test fun clipOffsetCommitAppliesMagneticToggleAndZoomScaledTolerance() {
        val overlay = clip("overlay", 2_000L).copy(
            type = ClipType.OVERLAY,
            trackIndex = 1,
            timelineOffsetMs = 12_000L
        )
        val vm = editor(clip("main", 4_000L), overlay)

        vm.setClipTimelineOffset("overlay", 4_080L)
        assertEquals(4_000L, vm._state.value.project!!.clips.single { it.id == "overlay" }.timelineOffsetMs)

        vm.toggleMagneticSnapping()
        vm.setClipTimelineOffset("overlay", 4_080L)
        assertEquals(4_080L, vm._state.value.project!!.clips.single { it.id == "overlay" }.timelineOffsetMs)
    }

    @Test fun movingGroupedKeyframedOverlaysRebasesLegacyAndTypedAnimationTogether() {
        fun legacyClip(id: String, offsetMs: Long, endMs: Long, groupId: String?) = clip(id, 8_000L).copy(
            type = ClipType.OVERLAY,
            trackIndex = 1,
            timelineOffsetMs = offsetMs,
            groupId = groupId,
            keyframes = KeyframeTrack(listOf(
                Keyframe(
                    id = "$id-start",
                    timeMs = offsetMs,
                    scale = 1f,
                    opacity = 0f,
                    bezierCp1X = 0.2f
                ),
                Keyframe(id = "$id-end", timeMs = endMs, scale = 3f, opacity = 1f)
            ))
        )

        fun typedClip(id: String, startMs: Long, endMs: Long) = OverlayItem.Video(
            id = id,
            uri = Uri.parse("file:///$id.mp4"),
            inMs = startMs,
            outMs = endMs,
            transform = Transform(scaleKeyframes = listOf(
                SharedKeyframe(startMs, 1f), SharedKeyframe(endMs, 3f)
            )),
            opacityKeyframes = listOf(
                SharedKeyframe(startMs, 0f), SharedKeyframe(endMs, 1f)
            ),
            lutKeyframes = listOf(SharedKeyframe(startMs + 1_000L, 0.25f))
        )

        val first = legacyClip("overlay", 6_000L, 10_000L, "group")
        val second = legacyClip("grouped", 8_000L, 12_000L, "group")
        val untouched = legacyClip("untouched", 1_000L, 5_000L, null)
        val vm = editor(first, second, untouched)
        vm._state.update { state ->
            state.copy(
                magneticSnapping = false,
                project = state.project!!.copy(timeline = Timeline(tracks = listOf(
                    OverlayTrack(
                        id = "overlay-lane",
                        lane = 1,
                        items = listOf(
                            typedClip("overlay", 6_000L, 10_000L),
                            typedClip("grouped", 8_000L, 12_000L),
                            typedClip("untouched", 1_000L, 5_000L)
                        )
                    )
                )))
            )
        }

        val initialValue = vm._state.value.project!!.sharedVideoClip("overlay")!!
            .transform.scaleAt(8_000L)
        vm.setClipTimelineOffset("overlay", 12_000L)

        var project = vm._state.value.project!!
        assertEquals(12_000L, project.clips.single { it.id == "overlay" }.timelineOffsetMs)
        assertEquals(14_000L, project.clips.single { it.id == "grouped" }.timelineOffsetMs)
        assertEquals(
            listOf(12_000L, 16_000L),
            project.clips.single { it.id == "overlay" }.keyframes.keyframes.map { it.timeMs }
        )
        assertEquals(0.2f, project.clips.single { it.id == "overlay" }.keyframes.keyframes.first().bezierCp1X!!)
        var typed = project.sharedVideoClip("overlay")!!
        assertEquals(12_000L, typed.inMs)
        assertEquals(16_000L, typed.outMs)
        assertEquals(listOf(12_000L, 16_000L), typed.transform.scaleKeyframes.map { it.timeMs })
        assertEquals(listOf(13_000L), typed.lutKeyframes.map { it.timeMs })
        assertEquals(initialValue, typed.transform.scaleAt(14_000L), 0.0001f)
        assertEquals(
            listOf(14_000L, 18_000L),
            project.clips.single { it.id == "grouped" }.keyframes.keyframes.map { it.timeMs }
        )
        assertEquals(
            listOf(1_000L, 5_000L),
            project.clips.single { it.id == "untouched" }.keyframes.keyframes.map { it.timeMs }
        )

        vm.shiftClipTimelineOffset("overlay", -30_000L)
        project = vm._state.value.project!!
        assertEquals(0L, project.clips.single { it.id == "overlay" }.timelineOffsetMs)
        assertEquals(2_000L, project.clips.single { it.id == "grouped" }.timelineOffsetMs)
        assertEquals(
            listOf(0L, 4_000L),
            project.clips.single { it.id == "overlay" }.keyframes.keyframes.map { it.timeMs }
        )
        typed = project.sharedVideoClip("overlay")!!
        assertEquals(listOf(0L, 4_000L), typed.transform.scaleKeyframes.map { it.timeMs })
        assertEquals(1_000L, typed.lutKeyframes.single().timeMs)
        assertEquals(initialValue, typed.transform.scaleAt(2_000L), 0.0001f)
        assertEquals(
            listOf(2_000L, 6_000L),
            project.clips.single { it.id == "grouped" }.keyframes.keyframes.map { it.timeMs }
        )
        assertEquals(
            listOf(1_000L, 5_000L),
            project.clips.single { it.id == "untouched" }.keyframes.keyframes.map { it.timeMs }
        )
    }

    @Test fun clearKeyframesAlsoClearsMaskAndDrawingKeysWithoutRemovingTheirContent() {
        val base = clip("main", 1_000L)
        val typed = com.apexstudio.app.domain.model.timeline.VideoClip(
            id = "main",
            uri = android.net.Uri.parse("file:///main.mp4"),
            inMs = 0L,
            outMs = 1_000L,
            mask = com.apexstudio.app.domain.model.timeline.Mask.Shape(
                kind = com.apexstudio.app.domain.model.timeline.Mask.Kind.RECTANGLE,
                rect = android.graphics.RectF(0f, 0f, 1f, 1f),
                keyframes = listOf(com.apexstudio.app.domain.model.timeline.Keyframe(
                    300L, android.graphics.RectF(0f, 0f, 0.5f, 0.5f)
                ))
            ),
            drawingLayer = com.apexstudio.app.domain.model.timeline.DrawingLayer(
                globalAlphaKeyframes = listOf(com.apexstudio.app.domain.model.timeline.Keyframe(400L, 0.5f)),
                strokes = listOf(com.apexstudio.app.domain.model.timeline.Stroke(
                    points = listOf(androidx.compose.ui.geometry.Offset(0.1f, 0.2f)),
                    color = androidx.compose.ui.graphics.Color.White,
                    width = 2f,
                    tool = com.apexstudio.app.domain.model.timeline.Tool.PEN,
                    startMs = 0L,
                    alphaKeyframes = listOf(com.apexstudio.app.domain.model.timeline.Keyframe(500L, 0.7f))
                ))
            )
        )
        val vm = editor(base)
        vm._state.update { state ->
            val project = state.project!!
            state.copy(project = project.copy(timeline = com.apexstudio.app.domain.model.timeline.Timeline(
                tracks = listOf(com.apexstudio.app.domain.model.timeline.VideoTrack(
                    id = "v1", lane = 0, clips = listOf(typed)
                ))
            )))
        }

        vm.clearKeyframes("main")

        val result = vm._state.value.project!!.sharedVideoClip("main")!!
        assertTrue(result.transform.positionKeyframes.isEmpty())
        assertTrue(result.transform.scaleKeyframes.isEmpty())
        assertTrue(result.transform.rotationKeyframes.isEmpty())
        assertTrue(result.opacityKeyframes.isEmpty())
        assertTrue(result.volumeKeyframes.isEmpty())
        assertTrue(result.panKeyframes.isEmpty())
        assertTrue(result.filterKeyframes.isEmpty())
        assertTrue(result.effectIntensityKeyframes.isEmpty())
        assertTrue(result.lutKeyframes.isEmpty())
        assertTrue(result.saturationKeyframes.isEmpty())
        assertTrue(result.mask is com.apexstudio.app.domain.model.timeline.Mask.Shape)
        assertTrue((result.mask as com.apexstudio.app.domain.model.timeline.Mask.Shape).keyframes.isEmpty())
        assertEquals(1, result.drawingLayer!!.strokes.size)
        assertTrue(result.drawingLayer!!.globalAlphaKeyframes.isEmpty())
        assertTrue(result.drawingLayer!!.strokes.single().alphaKeyframes.isEmpty())
    }
}
