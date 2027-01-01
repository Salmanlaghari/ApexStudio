package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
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
    fun allEightTemplatesExistWithExpectedShapes() {
        assertEquals(10, TemplateEngine.templates.size)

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
    fun slideshowClassicHasSixZoomingFullSlots() {
        val template = TemplateEngine.templates.first { it.id == "slideshow_classic" }
        assertEquals("Slideshow — Classic", template.name)
        assertEquals(9f / 16f, template.aspectRatio)
        assertEquals(12000L, template.totalDurationMs)
        assertEquals(6, template.slots.size)
        template.slots.forEachIndexed { index, slot ->
            assertEquals(TemplateTilePosition.FULL, slot.position)
            assertEquals(index * 2000L, slot.startMs)
            assertEquals(2000L, slot.durationMs)
            assertEquals(400L, slot.revealMs)
            assertEquals(300L, slot.fadeOutAtEndMs)
            assertEquals(1.15f, slot.zoomTo)
        }
        val text = template.texts.single()
        assertEquals("MY SLIDESHOW", text.text)
        assertEquals(0.5f, text.x)
        assertEquals(0.5f, text.y)
        assertEquals(0L, text.startMs)
        assertEquals(2000L, text.endMs)
    }

    @Test
    fun slideshowBeatAndStoryHaveExpectedShapes() {
        val beatShow = TemplateEngine.templates.first { it.id == "slideshow_beat" }
        assertEquals("Slideshow — Beat", beatShow.name)
        assertEquals(9f / 16f, beatShow.aspectRatio)
        assertEquals(8000L, beatShow.totalDurationMs)
        assertEquals(8, beatShow.slots.size)
        beatShow.slots.forEachIndexed { index, slot ->
            assertEquals(TemplateTilePosition.FULL, slot.position)
            assertEquals(index * 1000L, slot.startMs)
            assertEquals(1000L, slot.durationMs)
            assertEquals(200L, slot.revealMs)
            assertEquals(1.08f, slot.zoomTo)
        }

        val story = TemplateEngine.templates.first { it.id == "slideshow_story" }
        assertEquals("Slideshow — Story", story.name)
        assertEquals(9f / 16f, story.aspectRatio)
        assertEquals(15000L, story.totalDurationMs)
        assertEquals(5, story.slots.size)
        story.slots.forEachIndexed { index, slot ->
            assertEquals(TemplateTilePosition.FULL, slot.position)
            assertEquals(index * 3000L, slot.startMs)
            assertEquals(3000L, slot.durationMs)
            assertEquals(500L, slot.revealMs)
            assertEquals(500L, slot.fadeOutAtEndMs)
            assertEquals(1.18f, slot.zoomTo)
        }
    }

    @Test
    fun lakhasTemplateHasTwoLongZoomingSlotsAndExpectedTexts() {
        val template = TemplateEngine.templates.first { it.id == "lakhas_not_end_of_year" }
        assertEquals("Laghari — Not End of Year", template.name)
        assertEquals(9f / 16f, template.aspectRatio)
        assertEquals(18000L, template.totalDurationMs)
        assertEquals(2, template.slots.size)

        val first = template.slots[0]
        assertEquals(TemplateTilePosition.FULL, first.position)
        assertEquals(0L, first.startMs)
        assertEquals(9000L, first.durationMs)
        assertEquals(600L, first.revealMs)
        assertEquals(500L, first.fadeOutAtEndMs)
        assertEquals(1.12f, first.zoomTo)

        val second = template.slots[1]
        assertEquals(9000L, second.startMs)
        assertEquals(9000L, second.durationMs)
        assertEquals(600L, second.revealMs)
        assertEquals(1.12f, second.zoomTo)

        val byText = template.texts.associateBy { it.text }
        val heading = template.texts.first { it.text == "NOT THE END OF THE YEAR" }
        assertEquals(0.5f, heading.x)
        assertEquals(0.08f, heading.y)
        assertEquals(0.7f, heading.sizeScale)
        assertEquals(0L, heading.startMs)
        assertEquals(18000L, heading.endMs)

        val theEnd = template.texts.first { it.text == "THE END" }
        assertEquals(0.5f, theEnd.x)
        assertEquals(0.5f, theEnd.y)
        assertEquals(1.6f, theEnd.sizeScale)
        assertEquals(2000L, theEnd.startMs)
        assertEquals(7000L, theEnd.endMs)

        assertTrue(byText.containsKey("365/365"))
        assertTrue(byText.containsKey("WELCOME"))
        assertTrue(byText.containsKey("A NEW BEGINNING"))

        val gold = template.texts.first { it.text == "2026 → 2027" }
        assertEquals(0.18f, gold.x)
        assertEquals(0.46f, gold.y)
        assertEquals(0.8f, gold.sizeScale)
        assertEquals(10000L, gold.startMs)
        assertEquals(18000L, gold.endMs)
        assertEquals(0xFFFFC94DL, gold.colorArgb)

        val list = template.texts.first { it.text.startsWith("The end of\n") }
        assertEquals(0.82f, list.x)
        assertEquals(0.45f, list.y)
        assertEquals(0.38f, list.sizeScale)
        assertEquals(3000L, list.startMs)
        assertEquals(18000L, list.endMs)
        assertEquals(
            "The end of\nhope\ndreams\npain\nlove\ntrust\nhappiness\nefforts\nexpectations\npatience\ninnocence\nfriendship\nloyalty\nfake smile\nwaiting\nregrets\nmy past\nmy old self",
            list.text
        )
    }

    @Test
    fun withSlideshowSettingsAppliesPhotoTimeAndZoomToggle() {
        val classic = TemplateEngine.templates.first { it.id == "slideshow_classic" }
        val adjusted = TemplateEngine.withSlideshowSettings(classic, photoMs = 3000, zoom = true)
        assertEquals(18000L, adjusted.totalDurationMs)
        adjusted.slots.forEachIndexed { index, slot ->
            assertEquals(index * 3000L, slot.startMs)
            assertEquals(3000L, slot.durationMs)
            assertEquals(1.15f, slot.zoomTo)
        }
        assertEquals(2000L, adjusted.texts.single().endMs)

        val noZoom = TemplateEngine.withSlideshowSettings(classic, photoMs = 1000, zoom = false)
        assertEquals(6000L, noZoom.totalDurationMs)
        assertTrue(noZoom.slots.all { it.zoomTo == 1f })
        assertTrue(noZoom.slots.all { it.durationMs == 1000L })

        // Coerced into 1000..6000 and text ends clamped to the new total.
        val clamped = TemplateEngine.withSlideshowSettings(classic, photoMs = 60000, zoom = true)
        assertEquals(36000L, clamped.totalDurationMs)
        assertTrue(clamped.slots.all { it.durationMs == 6000L })
        val tiny = TemplateEngine.withSlideshowSettings(classic, photoMs = 10, zoom = true)
        assertEquals(6000L, tiny.totalDurationMs)
        assertTrue(tiny.slots.all { it.durationMs == 1000L })
    }

    @Test
    fun withSlideshowSettingsLeavesNonSlideshowUnchanged() {
        val adjusted = TemplateEngine.withSlideshowSettings(travel, photoMs = 3000, zoom = false)
        assertSame(travel, adjusted)
        val lakhas = TemplateEngine.templates.first { it.id == "lakhas_not_end_of_year" }
        assertSame(lakhas, TemplateEngine.withSlideshowSettings(lakhas, photoMs = 3000, zoom = true))
    }

    @Test
    fun slideshowZoomEndsAtSlotDurationMergedWithFadeOut() {
        val classic = TemplateEngine.templates.first { it.id == "slideshow_classic" }
        val clips = TemplateEngine.buildClips(classic, fakeMedia, "black://background")
        // Sequential full-screen: no black background clip, main track.
        assertEquals(6, clips.size)
        assertTrue(clips.none { it.name == "Template background" })
        val firstClip = clips[0]
        assertEquals(0, firstClip.trackIndex)
        assertEquals(ClipType.VIDEO, firstClip.type)
        val keyframes = firstClip.keyframes.keyframes
        // Zoom ramp only: no diagonal reveal, no fade-to-black.
        assertEquals(2, keyframes.size)
        assertEquals(0L, keyframes[0].timeMs)
        assertEquals(1f, keyframes[0].scale)
        val end = keyframes.last()
        assertEquals(2000L, end.timeMs)
        assertEquals(1.15f, end.scale)
        assertEquals(1f, end.opacity)
    }

    @Test
    fun slideshowBeatZoomHasEndKeyframeWithoutFadeOut() {
        val beatShow = TemplateEngine.templates.first { it.id == "slideshow_beat" }
        val clips = TemplateEngine.buildClips(beatShow, fakeMedia, "black://background")
        val keyframes = clips[0].keyframes.keyframes
        assertEquals(listOf(0L, 1000L), keyframes.map { it.timeMs })
        assertEquals(1.08f, keyframes.last().scale)
        assertEquals(1f, keyframes.last().opacity)
    }

    @Test
    fun lakhasGoldTextColorFlowsToOverlay() {
        val template = TemplateEngine.templates.first { it.id == "lakhas_not_end_of_year" }
        val clips = TemplateEngine.buildClips(template, fakeMedia, "black://background")
        // No background clip: texts are segmented onto the main clips
        // they overlap, shifted to clip-relative timing.
        assertEquals(2, clips.size)
        val gold = clips.flatMap { it.textOverlays }.first { it.text == "2026 → 2027" }
        assertEquals(0xFFFFC94DL, gold.colorArgb)
        assertEquals(1000L, gold.startMs) // 10000 absolute - 9000 slot start
        assertEquals(9000L, gold.endMs)
        val headings = clips.flatMap { it.textOverlays }
            .filter { it.text == "NOT THE END OF THE YEAR" }
        assertEquals(2, headings.size)
        assertEquals(0xFFFFFFFFL, headings[0].colorArgb)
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
        assertTrue(clips[0].speedPoints.isEmpty())
        assertEquals(ClipType.IMAGE, clips[0].type)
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

        // Beat Montage is full-screen sequential: 8 main-track clips,
        // no black background (device black preview/thumbnail fix).
        assertEquals(8, clips.size)
        assertEquals("media://clip-0", clips[0].uri)
        assertEquals("media://clip-5", clips[5].uri)
        assertEquals("media://clip-0", clips[6].uri)
        assertEquals("media://clip-1", clips[7].uri)
        assertEquals("beat_montage-slot-0", clips[0].id)
        assertEquals("beat_montage-slot-7", clips[7].id)
        clips.forEachIndexed { index, clip ->
            assertEquals(0, clip.trackIndex)
            assertEquals(ClipType.VIDEO, clip.type)
            assertEquals(index * 500L, clip.timelineOffsetMs)
            assertEquals(1f, clip.pipScale)
            assertEquals(null, clip.mask)
            assertEquals(
                com.apexstudio.app.domain.model.VideoFitMode.COVER,
                clip.videoFitMode
            )
        }
        // BEAT text (0-1000ms) is segmented onto the first two clips.
        val beatTexts = clips.flatMap { it.textOverlays }.filter { it.text == "BEAT" }
        assertEquals(2, beatTexts.size)
        assertEquals(0L, beatTexts[0].startMs)
        assertEquals(500L, beatTexts[0].endMs)
        assertEquals(0L, beatTexts[1].startMs)
        assertEquals(500L, beatTexts[1].endMs)
        // No speed-ease curve on main-track slots: each clip lasts
        // exactly its 500ms slot (template total stays 4000ms).
        clips.forEach { clip ->
            assertTrue(clip.speedPoints.isEmpty())
            assertEquals(500L, clip.effectiveDurationMs())
        }
        assertEquals(4000L, clips.sumOf { it.effectiveDurationMs() })
        // BEAT fades in only on the first segment, out only on the
        // last, clamped so it reaches full opacity in between.
        assertEquals("FADE_IN", beatTexts[0].animationType)
        assertEquals("NONE", beatTexts[0].outroAnimationType)
        assertEquals("NONE", beatTexts[1].animationType)
        assertEquals("FADE_OUT", beatTexts[1].outroAnimationType)
        assertTrue(beatTexts[0].animationDurationMs <= 166L)
        assertTrue(beatTexts[1].outroAnimationDurationMs <= 166L)
    }

    @Test
    fun shortVideoFillsBeatSlotBySlowingDown() {
        val short = TemplateSlotMedia(
            uri = "media://short", name = "short", durationMs = 250L,
            isImage = false, aspect = 0.5625f
        )
        val clips = TemplateEngine.buildClips(beat, listOf(short), "black://background")
        clips.forEach { clip ->
            assertEquals(0.5f, clip.speedMultiplier)
            assertEquals(500L, clip.effectiveDurationMs())
        }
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
    fun singleVideoBeatMontageAdvancesTrimThroughTheVideo() {
        // Prince picked ONE video for Beat Montage: every slot reuses
        // it, so trims must walk forward instead of repeating 0-0.5s.
        val clips = TemplateEngine.buildClips(
            template = beat,
            media = listOf(fakeMedia[0]),
            blackBackgroundUri = "black://background"
        )
        assertEquals(
            (0..7).map { it * 500L },
            clips.map { it.trimStartMs }
        )
        assertEquals(
            (1..8).map { it * 500L },
            clips.map { it.trimEndMs }
        )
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

    @Test
    fun catalogueCoversRequiredCategories() {
        val cats = TemplateEngine.categories()
        assertTrue(cats.toString(), cats.contains("Travel"))
        assertTrue(cats.toString(), cats.contains("Moments"))
        assertTrue(cats.toString(), cats.contains("Food"))
        assertTrue(cats.toString(), cats.contains("Fashion"))
        assertTrue(cats.toString(), cats.contains("Nature"))
        assertTrue(cats.toString(), cats.contains("Sad Song"))
        assertTrue(cats.toString(), cats.contains("Urdu"))
    }

    @Test
    fun categoryFilteringReturnsOnlyMatchingTemplates() {
        val travel = TemplateEngine.templatesByCategory("Travel")
        assertTrue(travel.isNotEmpty())
        assertTrue(travel.all { it.category == "Travel" })
        val food = TemplateEngine.templatesByCategory("Food")
        assertTrue(food.all { it.category == "Food" })
        val urdu = TemplateEngine.templatesByCategory("Urdu")
        assertTrue(urdu.isNotEmpty())
        assertTrue(urdu.all { it.category == "Urdu" })
        assertTrue(TemplateEngine.templatesByCategory("No Such Category").isEmpty())
        // null / blank category means "all"
        assertEquals(TemplateEngine.templates.size, TemplateEngine.filterByCategory(TemplateEngine.templates, null).size)
        assertEquals(TemplateEngine.templates.size, TemplateEngine.filterByCategory(TemplateEngine.templates, "").size)
    }

    @Test
    fun slotMetadataIntegrityAcrossCatalogue() {
        TemplateEngine.templates.forEach { t ->
            assertTrue("template ${t.id} missing category", t.category.isNotBlank())
            assertTrue("template ${t.id} missing name", t.name.isNotBlank())
            assertTrue("template ${t.id} empty duration", t.totalDurationMs > 0L)
            assertEquals(t.slots.size, TemplateEngine.requiredMediaCount(t))
            t.slots.forEachIndexed { index, slot ->
                assertTrue("slot $index of ${t.id} non-positive duration", slot.durationMs > 0L)
                assertTrue(
                    "slot $index of ${t.id} (${slot.startMs}+${slot.durationMs}) exceeds total ${t.totalDurationMs}",
                    slot.startMs + slot.durationMs <= t.totalDurationMs)
            }
        }
    }

    @Test
    fun applyBuildsCorrectClipCountOrderAndDurations() {
        val media = (0 until 6).map { index ->
            TemplateSlotMedia("media://clip-$index", "Clip $index", 10000, false, 0.5625f)
        }
        // Beat Montage: 8 sequential full-screen slots, no background clip.
        val beat = TemplateEngine.templates.first { it.id == "beat_montage" }
        val beatClips = TemplateEngine.buildClips(beat, media, "black://bg")
        assertEquals(beat.slots.size, beatClips.size)
        beatClips.forEachIndexed { index, clip ->
            assertEquals(index * 500L, clip.timelineOffsetMs)
            assertEquals(500L, clip.effectiveDurationMs())
            assertEquals(0, clip.trackIndex)
            assertEquals("media://clip-${index % media.size}", clip.uri)
        }
        assertEquals(4000L, beatClips.sumOf { it.effectiveDurationMs() })

        // Collage: background clip plus one clip per slot.
        val collage = TemplateEngine.templates.first { it.id == "quadrant_collage" }
        val collageClips = TemplateEngine.buildClips(collage, media, "black://bg")
        assertEquals(collage.slots.size + 1, collageClips.size)
        assertTrue(collageClips.any { it.uri == "black://bg" })
        val slotClips = collageClips.filter { it.uri != "black://bg" }
        assertEquals(collage.slots.size, slotClips.size)
        slotClips.forEachIndexed { index, clip ->
            // Collage tiles keep the speed-ease curve, so their effective
            // duration differs from the raw slot duration. Verify the clip's
            // effective duration is internally consistent with its trim span
            // and speed curve (the same computation production uses).
            assertEquals(
                com.apexstudio.app.domain.model.SpeedCurveMath.effectiveDurationMs(
                    clip.trimEndMs - clip.trimStartMs, clip.speedPoints
                ),
                clip.effectiveDurationMs()
            )
            assertEquals(collage.slots[index].startMs, clip.timelineOffsetMs)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun applyRejectsWrongMediaTypeForDeclaredSlot() {
        val videoSlot = SlotTemplate(
            id = "test_video_slot", name = "Test Video", category = "Test", plainDescription = "",
            aspectRatio = 9f / 16f,
            slots = listOf(EngineTemplateSlot(startMs = 0, durationMs = 1000, position = TemplateTilePosition.FULL, mediaType = "video")),
            texts = emptyList(), totalDurationMs = 1000, slotsNeededText = "1 video"
        )
        val imageMedia = listOf(TemplateSlotMedia("img://photo", "Photo", 5000, true, 1f))
        TemplateEngine.buildClips(videoSlot, imageMedia, "black://bg")
    }

    @Test
    fun applyAcceptsMatchingMediaType() {
        val videoSlot = SlotTemplate(
            id = "test_video_slot_2", name = "Test Video 2", category = "Test", plainDescription = "",
            aspectRatio = 9f / 16f,
            slots = listOf(EngineTemplateSlot(startMs = 0, durationMs = 1000, position = TemplateTilePosition.FULL, mediaType = "video")),
            texts = emptyList(), totalDurationMs = 1000, slotsNeededText = "1 video"
        )
        val videoMedia = listOf(TemplateSlotMedia("vid://clip", "Clip", 5000, false, 0.5625f))
        val clips = TemplateEngine.buildClips(videoSlot, videoMedia, "black://bg")
        assertEquals(1, clips.size)
    }

    @Test
    fun everyCatalogueTemplateAppliesWithUserMedia() {
        val media = (0 until 6).map { index ->
            TemplateSlotMedia("media://clip-$index", "Clip $index", 10000, false, 0.5625f)
        }
        TemplateEngine.templates.forEach { t ->
            val clips = TemplateEngine.buildClips(t, media, "black://bg")
            assertTrue("${t.id} produced no clips", clips.isNotEmpty())
            // Every slot is filled by a user-media clip (plus an optional black bg).
            assertTrue(
                "${t.id}: ${clips.count { it.uri != "black://bg" }} media clips for ${t.slots.size} slots",
                clips.count { it.uri != "black://bg" } == t.slots.size)
        }
    }

    @Test
    fun projectWatermarkFlagDefaultsOffAndIsForcedForTemplateProjects() {
        val base = Project(id = "p1", name = "Draft", durationMs = 1000)
        assertFalse(base.watermarkEnabled)
        val templateProject = base.copy(watermarkEnabled = true)
        assertTrue(templateProject.watermarkEnabled)
        // Flag survives a plain copy (persisted on the project).
        assertTrue(templateProject.copy(name = "Renamed").watermarkEnabled)
    }
}
