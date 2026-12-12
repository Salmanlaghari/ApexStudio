package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.ClipType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateEngineTest {

    private val fakeMedia: List<TemplateSlotMedia> = (0 until 6).map { index ->
        TemplateSlotMedia(
            uri = "media://clip-$index",
            name = "Clip $index",
            durationMs = 10000,
            isImage = false,
            aspect = 0.5625f
        )
    }

    private val travel: SlotTemplate =
        TemplateEngine.templates.first { template -> template.id == "travel_cinematic" }

    private val beat: SlotTemplate =
        TemplateEngine.templates.first { template -> template.id == "beat_montage" }

    @Test
    fun snapToBeatRoundsToNearestMultipleAndNeverNegative() {
        assertEquals(0L, TemplateEngine.snapToBeat(ms = 0, beatMs = 500))
        assertEquals(0L, TemplateEngine.snapToBeat(ms = -300, beatMs = 500))
        assertEquals(0L, TemplateEngine.snapToBeat(ms = 249, beatMs = 500))
        assertEquals(500L, TemplateEngine.snapToBeat(ms = 250, beatMs = 500))
        assertEquals(500L, TemplateEngine.snapToBeat(ms = 260, beatMs = 500))
        assertEquals(1000L, TemplateEngine.snapToBeat(ms = 1249, beatMs = 500))
        assertEquals(1500L, TemplateEngine.snapToBeat(ms = 1250, beatMs = 500))
        assertEquals(2000L, TemplateEngine.snapToBeat(ms = 2000, beatMs = 500))
    }

    @Test
    fun travelTemplateHasSixSlotsWithExpectedTiming() {
        assertEquals(6, travel.slots.size)
        assertEquals(6, TemplateEngine.requiredMediaCount(template = travel))
        assertEquals(8000L, travel.totalDurationMs)
        assertEquals(9f / 16f, travel.aspectRatio)

        val hero = travel.slots[0]
        assertEquals(TemplateTilePosition.FULL, hero.position)
        assertEquals(0L, hero.startMs)
        assertEquals(2000L, hero.durationMs)

        val closing = travel.slots[5]
        assertEquals(TemplateTilePosition.FULL, closing.position)
        assertEquals(6000L, closing.startMs)
        assertEquals(2000L, closing.durationMs)
        assertEquals(8000L, closing.startMs + closing.durationMs)
    }

    @Test
    fun travelQuadrantsRunClockwiseAndFadeOutEndingAt6500() {
        val quadrants = travel.slots.subList(1, 5)
        assertEquals(TemplateTilePosition.TOP_LEFT, quadrants[0].position)
        assertEquals(TemplateTilePosition.TOP_RIGHT, quadrants[1].position)
        assertEquals(TemplateTilePosition.BOTTOM_RIGHT, quadrants[2].position)
        assertEquals(TemplateTilePosition.BOTTOM_LEFT, quadrants[3].position)

        assertEquals(2000L, quadrants[0].startMs)
        assertEquals(2500L, quadrants[1].startMs)
        assertEquals(3000L, quadrants[2].startMs)
        assertEquals(3500L, quadrants[3].startMs)

        quadrants.forEach { slot ->
            assertEquals(500L, slot.fadeOutAtEndMs)
            assertEquals(6500L, slot.startMs + slot.durationMs)
        }
    }

    @Test
    fun allFourTemplatesExistWithExpectedShapes() {
        assertEquals(4, TemplateEngine.templates.size)

        assertEquals(8, beat.slots.size)
        assertEquals(4000L, beat.totalDurationMs)
        beat.slots.forEachIndexed { index, slot ->
            assertEquals(TemplateTilePosition.FULL, slot.position)
            assertEquals(index * 500L, slot.startMs)
            assertEquals(500L, slot.durationMs)
            assertEquals(150L, slot.revealMs)
            assertTrue(slot.speedEase)
        }

        val collage = TemplateEngine.templates.first { template -> template.id == "quadrant_collage" }
        assertEquals(1f, collage.aspectRatio)
        assertEquals(4, collage.slots.size)
        assertEquals(5000L, collage.totalDurationMs)

        val slice = TemplateEngine.templates.first { template -> template.id == "slice_intro" }
        assertEquals(3, slice.slots.size)
        assertEquals(TemplateTilePosition.FULL, slice.slots[0].position)
        assertEquals(TemplateTilePosition.LEFT_HALF, slice.slots[1].position)
        assertEquals(TemplateTilePosition.RIGHT_HALF, slice.slots[2].position)
    }

    @Test
    fun buildClipsStartsWithBlackBackgroundClip() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )

        assertEquals(7, clips.size)
        val background = clips[0]
        assertEquals("travel_cinematic-bg", background.id)
        assertEquals("Template background", background.name)
        assertEquals("black://background", background.uri)
        assertEquals(ClipType.IMAGE, background.type)
        assertEquals(0, background.trackIndex)
        assertEquals(0L, background.timelineOffsetMs)
        assertEquals(8000L, background.durationMs)
        assertEquals(8000L, background.trimEndMs)
    }

    @Test
    fun buildClipsStaircaseLanesAscendWithStartOrder() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )
        val slotClips = clips.drop(1)

        assertEquals(listOf(1, 2, 3, 4, 5, 6), slotClips.map { clip -> clip.trackIndex })
        assertEquals(
            listOf(0L, 2000L, 2500L, 3000L, 3500L, 6000L),
            slotClips.map { clip -> clip.timelineOffsetMs }
        )
        slotClips.forEach { clip -> assertEquals(ClipType.OVERLAY, clip.type) }

        val byStart = slotClips.sortedBy { clip -> clip.timelineOffsetMs }
        val lanesByStart = byStart.map { clip -> clip.trackIndex }
        assertEquals(lanesByStart.sorted(), lanesByStart)
    }

    @Test
    fun slotClipsHaveDiagonalMaskKeyframesFromZeroToReveal() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )

        clips.drop(1).forEach { clip ->
            val mask = clip.mask
            assertNotNull(mask)
            assertEquals(com.apexstudio.app.domain.model.MaskShape.LINEAR, mask?.shape)
            assertEquals(0f, mask?.rotationDeg)
            assertEquals(2, mask?.maskKeyframes?.size)

            val first = mask?.maskKeyframes?.get(0)
            val last = mask?.maskKeyframes?.get(1)
            assertEquals(0L, first?.timeMs)
            assertEquals(0f, first?.centerX)
            assertEquals(0f, first?.rotationDeg)
            assertEquals(500L, last?.timeMs)
            assertEquals(1f, last?.centerX)
            assertEquals(0f, last?.rotationDeg)
            assertEquals(0.6f, last?.sizeX)
        }
    }

    @Test
    fun slotClipsHaveSpeedEasePointsForVideosAndFadeKeyframes() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )

        val hero = clips[1]
        assertEquals(4, hero.speedPoints.size)
        assertEquals(1.6f, hero.speedPoints[0].speed)
        assertEquals(0f, hero.speedPoints[0].timeFraction)
        assertEquals(0.7f, hero.speedPoints[3].speed)
        assertEquals(1f, hero.speedPoints[3].timeFraction)
        assertEquals(2, hero.keyframes.keyframes.size) // diagonal slide-in

        val quadrant = clips[2]
        assertEquals(4, quadrant.keyframes.keyframes.size) // slide-in + fade-out
        assertEquals(4000L, quadrant.keyframes.keyframes[2].timeMs)
        assertEquals(1f, quadrant.keyframes.keyframes[2].opacity)
        assertEquals(4500L, quadrant.keyframes.keyframes[3].timeMs)
        assertEquals(0f, quadrant.keyframes.keyframes[3].opacity)
    }

    @Test
    fun imageMediaGetsNoSpeedPoints() {
        val images = listOf(
            TemplateSlotMedia(
                uri = "media://photo",
                name = "Photo",
                durationMs = 3000,
                isImage = true,
                aspect = 1f
            )
        )
        val clips = TemplateEngine.buildClips(
            template = beat,
            media = images,
            blackBackgroundUri = "black://background"
        )
        assertTrue(clips[1].speedPoints.isEmpty())
    }

    @Test
    fun textsAreAttachedToBackgroundWithTiming() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )
        val texts = clips[0].textOverlays

        assertEquals(3, texts.size)

        val journey = texts.first { overlay -> overlay.text == "MY JOURNEY" }
        assertEquals(500L, journey.startMs)
        assertEquals(2000L, journey.endMs)
        assertEquals(1.3f, journey.sizeScale)
        assertEquals("travel_cinematic-text-2", journey.projectTextLayerId)
        assertTrue(journey.rangeEndExclusive)
        assertTrue(journey.isBold)
        assertEquals("FADE_IN", journey.animationType)
        assertEquals("FADE_OUT", journey.outroAnimationType)
        assertEquals(0xFFFFFFFFL, journey.colorArgb)

        val travelText = texts.first { overlay -> overlay.text == "TRAVEL" }
        assertEquals(2000L, travelText.startMs)
        assertEquals(6500L, travelText.endMs)
        assertEquals(0.55f, travelText.sizeScale)

        val cinematic = texts.first { overlay -> overlay.text == "CINEMATIC" }
        assertEquals(2000L, cinematic.startMs)
        assertEquals(6500L, cinematic.endMs)
    }

    @Test
    fun mediaCyclesWhenFewerItemsThanSlots() {
        val clips = TemplateEngine.buildClips(
            template = beat,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )

        assertEquals(9, clips.size)
        assertEquals("media://clip-0", clips[1].uri)
        assertEquals("media://clip-5", clips[6].uri)
        assertEquals("media://clip-0", clips[7].uri)
        assertEquals("media://clip-1", clips[8].uri)
        assertEquals("travel_cinematic-bg", clips[0].id.replace("beat_montage", "travel_cinematic"))
        assertEquals("beat_montage-slot-0", clips[1].id)
        assertEquals("beat_montage-slot-7", clips[8].id)
    }

    @Test
    fun singleMediaItemIsReusedForEverySlot() {
        val single = listOf(fakeMedia[0])
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = single,
            blackBackgroundUri = "black://background"
        )
        assertTrue(clips.drop(1).all { clip -> clip.uri == "media://clip-0" })
    }

    @Test
    fun pipGeometryMatchesSlotPositions() {
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = fakeMedia,
            blackBackgroundUri = "black://background"
        )

        val hero = clips[1]
        assertEquals(0.5f, hero.pipX)
        assertEquals(0.5f, hero.pipY)
        assertEquals(0.9f, hero.pipScale)

        val topLeft = clips[2]
        assertEquals(0.25f, topLeft.pipX)
        assertEquals(0.25f, topLeft.pipY)
        assertEquals(0.5f, topLeft.pipScale)
        assertEquals(0.5625f, topLeft.overlayAspect)
        assertEquals(0f, topLeft.overlayVolume)
    }

    @Test
    fun shortMediaTrimClampsToSource() {
        val shortMedia = listOf(
            TemplateSlotMedia(
                uri = "media://short",
                name = "Short",
                durationMs = 1000,
                isImage = false,
                aspect = 0.5625f
            )
        )
        val clips = TemplateEngine.buildClips(
            template = travel,
            media = shortMedia,
            blackBackgroundUri = "black://background"
        )
        assertEquals(1000L, clips[2].trimEndMs) // clamped to source, never past EOF
        assertEquals(4500L, clips[2].durationMs)
    }

    @Test
    fun plainSummaryIsPlainLanguage() {
        assertEquals(
            "Needs 6 clips or photos · 8 seconds · timing applied for you",
            TemplateEngine.plainSummary(template = travel)
        )
        assertFalse(TemplateEngine.plainSummary(template = beat).contains("slot"))
    }
}
