package com.apexstudio.app.data.template

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MaskKeyframe
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SpeedPoint
import com.apexstudio.app.domain.model.TextOverlay
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.domain.model.VideoMask

enum class SlideshowTransition { FADE, SLIDE, NONE }

data class SlideshowOptions(
    val photoMs: Long = 2000L,
    val zoom: Boolean = true,
    val transition: SlideshowTransition = SlideshowTransition.FADE,
    val addMusic: Boolean = false
)

data class TemplateSlotMedia(
    val uri: String,
    val name: String,
    val durationMs: Long,
    val isImage: Boolean,
    val aspect: Float
)

enum class TemplateTilePosition(
    val centerX: Float,
    val centerY: Float,
    val scale: Float
) {
    FULL(centerX = 0.5f, centerY = 0.5f, scale = 0.9f),
    TOP_LEFT(centerX = 0.25f, centerY = 0.25f, scale = 0.5f),
    TOP_RIGHT(centerX = 0.75f, centerY = 0.25f, scale = 0.5f),
    BOTTOM_RIGHT(centerX = 0.75f, centerY = 0.75f, scale = 0.5f),
    BOTTOM_LEFT(centerX = 0.25f, centerY = 0.75f, scale = 0.5f),
    LEFT_HALF(centerX = 0.25f, centerY = 0.5f, scale = 0.5f),
    RIGHT_HALF(centerX = 0.75f, centerY = 0.5f, scale = 0.5f),
    TOP_HALF(centerX = 0.5f, centerY = 0.25f, scale = 0.5f),
    BOTTOM_HALF(centerX = 0.5f, centerY = 0.75f, scale = 0.5f),
    CENTRE(centerX = 0.5f, centerY = 0.5f, scale = 0.6f)
}

data class EngineTemplateSlot(
    val startMs: Long,
    val durationMs: Long,
    val position: TemplateTilePosition,
    val revealMs: Long = 500,
    val speedEase: Boolean = true,
    val fadeOutAtEndMs: Long = 0,
    val zoomTo: Float = 1f,
    /** "any" | "video" | "image" — the media type this slot must be filled with. */
    val mediaType: String = "any"
)

data class TemplateTextSpec(
    val text: String,
    val x: Float,
    val y: Float,
    val sizeScale: Float,
    val startMs: Long,
    val endMs: Long,
    val letterSpacingEm: Float = 0f,
    val colorArgb: Long = 0xFFFFFFFFL
)

data class SlotTemplate(
    val id: String,
    val name: String,
    val category: String = "",
    val plainDescription: String,
    val aspectRatio: Float,
    val beatMs: Long = 500,
    val slots: List<EngineTemplateSlot>,
    val texts: List<TemplateTextSpec>,
    val totalDurationMs: Long,
    val slotsNeededText: String
)

object TemplateEngine {

    fun snapToBeat(ms: Long, beatMs: Long = 500): Long {
        if (ms <= 0L) return 0L
        if (beatMs <= 0L) return ms
        return ((ms + beatMs / 2L) / beatMs) * beatMs
    }

    val templates: List<SlotTemplate> = listOf(
        SlotTemplate(
            id = "travel_cinematic",
            name = "Travel Cinematic",
            category = "Travel",
            plainDescription = "A big opening clip, then four corner tiles appear one by one, then a big closing clip.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(startMs = 0, durationMs = 2000, position = TemplateTilePosition.FULL),
                EngineTemplateSlot(
                    startMs = 2000,
                    durationMs = 4500,
                    position = TemplateTilePosition.TOP_LEFT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 2500,
                    durationMs = 4000,
                    position = TemplateTilePosition.TOP_RIGHT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 3000,
                    durationMs = 3500,
                    position = TemplateTilePosition.BOTTOM_RIGHT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 3500,
                    durationMs = 3000,
                    position = TemplateTilePosition.BOTTOM_LEFT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(startMs = 6000, durationMs = 2000, position = TemplateTilePosition.FULL)
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "TRAVEL",
                    x = 0.18f,
                    y = 0.12f,
                    sizeScale = 0.55f,
                    startMs = 2000,
                    endMs = 6500
                ),
                TemplateTextSpec(
                    text = "CINEMATIC",
                    x = 0.82f,
                    y = 0.88f,
                    sizeScale = 0.55f,
                    startMs = 2000,
                    endMs = 6500
                ),
                TemplateTextSpec(
                    text = "MY JOURNEY",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.3f,
                    startMs = 500,
                    endMs = 2000,
                    letterSpacingEm = 0.3f
                )
            ),
            totalDurationMs = 8000,
            slotsNeededText = "Needs 6 clips or photos · 8 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "beat_montage",
            name = "Beat Montage",
            category = "Moments",
            plainDescription = "Eight full-screen clips, one after another on the beat.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(startMs = 0, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 500, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 1000, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 1500, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 2000, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 2500, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 3000, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150),
                EngineTemplateSlot(startMs = 3500, durationMs = 500, position = TemplateTilePosition.FULL, revealMs = 150)
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "BEAT",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.3f,
                    startMs = 0,
                    endMs = 1000,
                    letterSpacingEm = 0.2f
                )
            ),
            totalDurationMs = 4000,
            slotsNeededText = "Needs 8 clips or photos · 4 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "quadrant_collage",
            name = "Four Corners",
            category = "Food",
            plainDescription = "Four clips in the four corners, appearing one after another.",
            aspectRatio = 1f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(
                    startMs = 0,
                    durationMs = 5000,
                    position = TemplateTilePosition.TOP_LEFT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 500,
                    durationMs = 4500,
                    position = TemplateTilePosition.TOP_RIGHT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 1000,
                    durationMs = 4000,
                    position = TemplateTilePosition.BOTTOM_RIGHT,
                    fadeOutAtEndMs = 500
                ),
                EngineTemplateSlot(
                    startMs = 1500,
                    durationMs = 3500,
                    position = TemplateTilePosition.BOTTOM_LEFT,
                    fadeOutAtEndMs = 500
                )
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "FOUR MOMENTS",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.3f,
                    startMs = 2000,
                    endMs = 4500,
                    letterSpacingEm = 0.15f
                )
            ),
            totalDurationMs = 5000,
            slotsNeededText = "Needs 4 clips or photos · 5 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "slice_intro",
            name = "Slice Intro",
            category = "Fashion",
            plainDescription = "A full-screen opening, then two side-by-side clips.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(startMs = 0, durationMs = 1500, position = TemplateTilePosition.FULL),
                EngineTemplateSlot(startMs = 1500, durationMs = 2000, position = TemplateTilePosition.LEFT_HALF),
                EngineTemplateSlot(startMs = 2000, durationMs = 1500, position = TemplateTilePosition.RIGHT_HALF)
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "WATCH THIS",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.3f,
                    startMs = 300,
                    endMs = 1500,
                    letterSpacingEm = 0.2f
                )
            ),
            totalDurationMs = 3500,
            slotsNeededText = "Needs 3 clips or photos · 4 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "slideshow_classic",
            name = "Slideshow — Classic",
            category = "Nature",
            plainDescription = "Six full-screen photos or clips in a row, each slowly zooming in.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = List(6) { index ->
                EngineTemplateSlot(
                    startMs = index * 2000L,
                    durationMs = 2000,
                    position = TemplateTilePosition.FULL,
                    revealMs = 400,
                    fadeOutAtEndMs = 300,
                    zoomTo = 1.15f
                )
            },
            texts = listOf(
                TemplateTextSpec(
                    text = "MY SLIDESHOW",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.3f,
                    startMs = 0,
                    endMs = 2000,
                    letterSpacingEm = 0.2f
                )
            ),
            totalDurationMs = 12000,
            slotsNeededText = "Needs 6 clips or photos · 12 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "slideshow_beat",
            name = "Slideshow — Beat",
            category = "Food",
            plainDescription = "Eight full-screen photos or clips, one every second, with a gentle zoom.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = List(8) { index ->
                EngineTemplateSlot(
                    startMs = index * 1000L,
                    durationMs = 1000,
                    position = TemplateTilePosition.FULL,
                    revealMs = 200,
                    zoomTo = 1.08f
                )
            },
            texts = emptyList(),
            totalDurationMs = 8000,
            slotsNeededText = "Needs 8 clips or photos · 8 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "slideshow_story",
            name = "Slideshow — Story",
            category = "Nature",
            plainDescription = "Five full-screen photos or clips, each shown for three seconds with a slow zoom.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = List(5) { index ->
                EngineTemplateSlot(
                    startMs = index * 3000L,
                    durationMs = 3000,
                    position = TemplateTilePosition.FULL,
                    revealMs = 500,
                    fadeOutAtEndMs = 500,
                    zoomTo = 1.18f
                )
            },
            texts = emptyList(),
            totalDurationMs = 15000,
            slotsNeededText = "Needs 5 clips or photos · 15 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "lakhas_not_end_of_year",
            name = "Laghari — Not End of Year",
            category = "Sad Song",
            plainDescription = "Two full-screen clips with end-of-year words appearing one by one. All text can be edited in the editor.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(
                    startMs = 0,
                    durationMs = 9000,
                    position = TemplateTilePosition.FULL,
                    revealMs = 600,
                    fadeOutAtEndMs = 500,
                    zoomTo = 1.12f
                ),
                EngineTemplateSlot(
                    startMs = 9000,
                    durationMs = 9000,
                    position = TemplateTilePosition.FULL,
                    revealMs = 600,
                    zoomTo = 1.12f
                )
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "NOT THE END OF THE YEAR",
                    x = 0.5f,
                    y = 0.08f,
                    sizeScale = 0.7f,
                    startMs = 0,
                    endMs = 18000
                ),
                TemplateTextSpec(
                    text = "THE END",
                    x = 0.5f,
                    y = 0.5f,
                    sizeScale = 1.6f,
                    startMs = 2000,
                    endMs = 7000
                ),
                TemplateTextSpec(
                    text = "365/365",
                    x = 0.18f,
                    y = 0.30f,
                    sizeScale = 0.6f,
                    startMs = 9000,
                    endMs = 18000
                ),
                TemplateTextSpec(
                    text = "WELCOME",
                    x = 0.18f,
                    y = 0.38f,
                    sizeScale = 0.6f,
                    startMs = 9500,
                    endMs = 18000
                ),
                TemplateTextSpec(
                    text = "2026 → 2027",
                    x = 0.18f,
                    y = 0.46f,
                    sizeScale = 0.8f,
                    startMs = 10000,
                    endMs = 18000,
                    colorArgb = 0xFFFFC94DL
                ),
                TemplateTextSpec(
                    text = "A NEW BEGINNING",
                    x = 0.18f,
                    y = 0.54f,
                    sizeScale = 0.55f,
                    startMs = 10500,
                    endMs = 18000
                ),
                TemplateTextSpec(
                    text = "The end of\nhope\ndreams\npain\nlove\ntrust\nhappiness\nefforts\nexpectations\npatience\ninnocence\nfriendship\nloyalty\nfake smile\nwaiting\nregrets\nmy past\nmy old self",
                    x = 0.82f,
                    y = 0.45f,
                    sizeScale = 0.38f,
                    startMs = 3000,
                    endMs = 18000
                )
            ),
            totalDurationMs = 18000,
            slotsNeededText = "Needs 2 clips or photos · 18 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "urdu_ghazal",
            name = "Urdu Ghazal",
            category = "Urdu",
            plainDescription = "Classical ghazal pacing: reflective title over three full-screen frames.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = listOf(
                EngineTemplateSlot(startMs = 0, durationMs = 5000, position = TemplateTilePosition.FULL),
                EngineTemplateSlot(startMs = 5000, durationMs = 4000, position = TemplateTilePosition.FULL),
                EngineTemplateSlot(startMs = 9000, durationMs = 3000, position = TemplateTilePosition.FULL)
            ),
            texts = listOf(
                TemplateTextSpec(
                    text = "URDU GHAZAL", x = 0.5f, y = 0.30f, sizeScale = 1.3f,
                    startMs = 0, endMs = 12000, letterSpacingEm = 0.3f
                ),
                TemplateTextSpec(
                    text = "Each couplet a moment", x = 0.5f, y = 0.72f, sizeScale = 0.8f,
                    startMs = 3000, endMs = 9000
                )
            ),
            totalDurationMs = 12000,
            slotsNeededText = "Needs 3 clips or photos · 12 seconds · timing applied for you"
        ),
        SlotTemplate(
            id = "urdu_nazm",
            name = "Urdu Nazm",
            category = "Urdu",
            plainDescription = "Slow, poem-paced reveal across four full-screen frames.",
            aspectRatio = 9f / 16f,
            beatMs = 500,
            slots = List(4) { index ->
                EngineTemplateSlot(
                    startMs = index * 4000L,
                    durationMs = 4000,
                    position = TemplateTilePosition.FULL,
                    zoomTo = 1.1f
                )
            },
            texts = listOf(
                TemplateTextSpec(
                    text = "URDU NAZM", x = 0.5f, y = 0.25f, sizeScale = 1.3f,
                    startMs = 0, endMs = 16000, letterSpacingEm = 0.2f
                ),
                TemplateTextSpec(
                    text = "Words that linger", x = 0.5f, y = 0.75f, sizeScale = 0.9f,
                    startMs = 2000, endMs = 14000
                )
            ),
            totalDurationMs = 16000,
            slotsNeededText = "Needs 4 clips or photos · 16 seconds · timing applied for you"
        )
    )

    fun requiredMediaCount(template: SlotTemplate): Int = template.slots.size

    fun plainSummary(template: SlotTemplate): String {
        val seconds = template.totalDurationMs / 1000f
        val label = if (seconds % 1f == 0f) seconds.toInt().toString() else seconds.toString()
        return "Needs ${template.slots.size} clips or photos · $label seconds · timing applied for you"
    }

    /** All distinct categories present in the catalogue, sorted. "All" is prepended by the UI. */
    fun categories(): List<String> = templates.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()

    /** Templates in [category] (empty list for an unknown category). */
    fun templatesByCategory(category: String): List<SlotTemplate> = templates.filter { it.category == category }

    /** Pure filter predicate: [category] null or blank means "all". Unit-testable without Android. */
    fun filterByCategory(templates: List<SlotTemplate>, category: String?): List<SlotTemplate> {
        if (category == null || category.isBlank()) return templates
        return templates.filter { it.category == category }
    }

    /** Ordered slot durations for the metadata line (clips count + duration). */
    fun slotDurations(template: SlotTemplate): List<Long> = template.slots.map { it.durationMs }

    fun withSlideshowSettings(template: SlotTemplate, photoMs: Long, zoom: Boolean): SlotTemplate =
        withSlideshowOptions(template, SlideshowOptions(photoMs = photoMs, zoom = zoom), template.slots.size)

    /** Slideshow adapts to however many photos the user picked (1..20). */
    fun withSlideshowOptions(template: SlotTemplate, options: SlideshowOptions, mediaCount: Int): SlotTemplate {
        if (!template.id.startsWith("slideshow_")) return template
        val effectivePhotoMs = options.photoMs.coerceIn(1000L, 6000L)
        val count = mediaCount.coerceIn(1, 20)
        val total = count * effectivePhotoMs
        val baseZoom = template.slots.firstOrNull()?.zoomTo?.takeIf { it != 1f } ?: 1.15f
        return template.copy(
            slots = List(count) { index ->
                EngineTemplateSlot(
                    startMs = index * effectivePhotoMs,
                    durationMs = effectivePhotoMs,
                    position = TemplateTilePosition.FULL,
                    revealMs = when (options.transition) {
                        SlideshowTransition.FADE -> 400L
                        SlideshowTransition.SLIDE -> 350L
                        SlideshowTransition.NONE -> 0L
                    },
                    fadeOutAtEndMs = if (options.transition == SlideshowTransition.FADE) 300L else 0L,
                    zoomTo = if (options.zoom) baseZoom else 1f
                )
            },
            texts = template.texts.map { spec ->
                spec.copy(endMs = spec.endMs.coerceAtMost(total))
            },
            totalDurationMs = total
        )
    }

    fun buildClips(
        template: SlotTemplate,
        media: List<TemplateSlotMedia>,
        blackBackgroundUri: String
    ): List<MediaClip> {
        require(media.isNotEmpty()) { "At least one media item is required" }

        val texts: List<TextOverlay> = template.texts.mapIndexed { index, spec ->
            TextOverlay(
                id = template.id + "-text-" + index,
                text = spec.text,
                x = spec.x,
                y = spec.y,
                sizeScale = spec.sizeScale,
                colorArgb = spec.colorArgb,
                bgArgb = null,
                shadowColorArgb = 0xFF000000L,
                fontFamily = "sans",
                isBold = true,
                startMs = spec.startMs,
                endMs = spec.endMs,
                animationType = "FADE_IN",
                animationDurationMs = 500,
                outroAnimationType = "FADE_OUT",
                outroAnimationDurationMs = 500,
                letterSpacingEm = spec.letterSpacingEm,
                projectTextLayerId = template.id + "-text-" + index,
                rangeEndExclusive = true
            )
        }

        // Full-screen sequential templates (Beat Montage, Slideshows,
        // Laghari) must put the user's video on the MAIN track, full
        // frame. Building them as tiny overlay tiles over a black
        // background clip made the preview and the project thumbnail
        // black on device (Prince, 20 Dec 2026). Collage templates
        // with overlapping / non-FULL slots keep background + tiles.
        val sortedSlots = template.slots.sortedBy { it.startMs }
        val sequentialFullScreen = sortedSlots.isNotEmpty() &&
            sortedSlots.all { it.position == TemplateTilePosition.FULL } &&
            sortedSlots.zipWithNext().all { (prev, next) ->
                next.startMs >= prev.startMs + prev.durationMs
            }

        val backgroundClip = MediaClip(
            id = template.id + "-bg",
            name = "Template background",
            uri = blackBackgroundUri,
            durationMs = template.totalDurationMs,
            trimStartMs = 0,
            trimEndMs = template.totalDurationMs,
            thumbnail = null,
            trackIndex = 0,
            type = ClipType.IMAGE,
            timelineOffsetMs = 0,
            textOverlays = texts,
            videoFitMode = VideoFitMode.COVER
        )

        val slotClips: List<MediaClip> = template.slots.mapIndexed { index, slot ->
            val item = media[index % media.size]
            // Real slot contract: a slot declared as video/image must be filled
            // with matching media so the applied timeline never holds the wrong type.
            if (slot.mediaType != "any") {
                val wantsVideo = slot.mediaType == "video"
                if (item.isImage == wantsVideo) {
                    throw IllegalArgumentException(
                        "${template.id} slot $index requires ${slot.mediaType} media but " +
                            "'${item.name}' is ${if (item.isImage) "image" else "video"}"
                    )
                }
            }
            val slotDurationMs = snapToBeat(slot.durationMs, template.beatMs).coerceAtLeast(slot.durationMs)

            // If the source is shorter than the slot, trimEndMs is still the full slot
            // duration (durationMs is raised to at least the slot duration) so the tile
            // stays in place for the whole slot; the last frame effectively holds.
            val clipDurationMs = if (item.durationMs > 0L) {
                maxOf(item.durationMs, slotDurationMs)
            } else {
                slotDurationMs
            }

            val maskKeyframes: List<MaskKeyframe> = listOf(
                MaskKeyframe(
                    id = template.id + "-slot-" + index + "-mask-0",
                    timeMs = 0,
                    centerX = 0f,
                    centerY = 0.5f,
                    sizeX = 1f,
                    sizeY = 1f,
                    rotationDeg = 0f,
                    feather = 0.25f,
                    opacity = 1f,
                    invert = false
                ),
                MaskKeyframe(
                    id = template.id + "-slot-" + index + "-mask-1",
                    timeMs = slot.revealMs,
                    centerX = 1f,
                    centerY = 0.5f,
                    sizeX = 0.6f,
                    sizeY = 1f,
                    rotationDeg = 0f,
                    feather = 0f,
                    opacity = 1f,
                    invert = false
                )
            )

            val mask = VideoMask(
                shape = MaskShape.LINEAR,
                centerX = 0f,
                centerY = 0.5f,
                sizeX = 1f,
                sizeY = 1f,
                feather = 0.25f,
                invert = false,
                opacity = 1f,
                enabled = true,
                rotationDeg = 0f,
                maskKeyframes = maskKeyframes
            )

            // Sequential main-track slots must last exactly slotDurationMs:
            // a speed-ease curve changed every 500ms Beat Montage clip's
            // effective duration, broke the template total and blocked
            // transition preview (speed != 1). Collage tiles keep ease.
            val speedPoints: List<SpeedPoint> = if (!sequentialFullScreen && slot.speedEase && !item.isImage) {
                listOf(
                    SpeedPoint(timeFraction = 0f, speed = 1.6f),
                    SpeedPoint(timeFraction = 0.25f, speed = 1f),
                    SpeedPoint(timeFraction = 0.75f, speed = 1f),
                    SpeedPoint(timeFraction = 1f, speed = 0.73f)
                )
            } else {
                emptyList()
            }

            // Diagonal entry: tile slides in from top-left while the
            // wipe reveals it (mask shader ignores rotation, so the
            // diagonal motion comes from the transform track).
            // Reveal keyframes always start at scale 1f; when the slot
            // zooms, an end keyframe at slotDurationMs carries zoomTo.
            val hasZoom = slot.zoomTo != 1f
            val revealKeyframes: List<Keyframe> = listOf(
                Keyframe(id = template.id + "-slot-" + index + "-in-0", timeMs = 0, translateX = -0.08f, translateY = -0.08f, scale = 1f, rotationDeg = 0f, opacity = 1f),
                Keyframe(id = template.id + "-slot-" + index + "-in-1", timeMs = slot.revealMs, translateX = 0f, translateY = 0f, scale = 1f, rotationDeg = 0f, opacity = 1f)
            )
            val fadeKeyframes: List<Keyframe> = if (slot.fadeOutAtEndMs > 0L) {
                val fadeStartMs = (slotDurationMs - slot.fadeOutAtEndMs).coerceAtLeast(0L)
                val fadeStartScale = if (hasZoom && slotDurationMs > 0L) {
                    1f + (slot.zoomTo - 1f) * (fadeStartMs.toFloat() / slotDurationMs.toFloat())
                } else {
                    1f
                }
                listOf(
                    Keyframe(
                        id = template.id + "-slot-" + index + "-fade-0",
                        timeMs = fadeStartMs,
                        translateX = 0f,
                        translateY = 0f,
                        scale = fadeStartScale,
                        rotationDeg = 0f,
                        opacity = 1f
                    ),
                    Keyframe(
                        id = template.id + "-slot-" + index + "-fade-1",
                        timeMs = slotDurationMs,
                        translateX = 0f,
                        translateY = 0f,
                        // Merged with the zoom end: no duplicate time at slotDurationMs.
                        scale = slot.zoomTo,
                        rotationDeg = 0f,
                        opacity = 0f
                    )
                )
            } else if (hasZoom) {
                listOf(
                    Keyframe(
                        id = template.id + "-slot-" + index + "-zoom-1",
                        timeMs = slotDurationMs,
                        translateX = 0f,
                        translateY = 0f,
                        scale = slot.zoomTo,
                        rotationDeg = 0f,
                        opacity = 1f
                    )
                )
            } else {
                emptyList()
            }
            val combinedKeyframes: List<Keyframe> = if (sequentialFullScreen) {
                // Main-track clip: no diagonal reveal (it exposes black
                // edges) and no fade-to-black; only the zoom ramp.
                if (hasZoom) {
                    listOf(
                        Keyframe(id = template.id + "-slot-" + index + "-zoom-0", timeMs = 0, translateX = 0f, translateY = 0f, scale = 1f, rotationDeg = 0f, opacity = 1f),
                        Keyframe(id = template.id + "-slot-" + index + "-zoom-1", timeMs = slotDurationMs, translateX = 0f, translateY = 0f, scale = slot.zoomTo, rotationDeg = 0f, opacity = 1f)
                    )
                } else {
                    emptyList()
                }
            } else {
                (revealKeyframes + fadeKeyframes).sortedBy { it.timeMs }
            }
            val keyframes: List<Keyframe> = if (hasZoom) {
                // Merge any duplicate times (e.g. reveal ending exactly at the
                // slot end): the later keyframe wins, so no duplicate times remain.
                val merged = mutableListOf<Keyframe>()
                for (keyframe in combinedKeyframes) {
                    val existingIndex = merged.indexOfFirst { it.timeMs == keyframe.timeMs }
                    if (existingIndex >= 0) {
                        merged[existingIndex] = keyframe
                    } else {
                        merged.add(keyframe)
                    }
                }
                merged.sortedBy { it.timeMs }
            } else {
                combinedKeyframes
            }

            // A reused video advances through its own timeline slot
            // by slot (one video in Beat Montage plays 0-0.5s,
            // 0.5-1s, ... instead of repeating the first 0.5s),
            // wrapping inside the source when it runs out.
            val reuseIndex = index / media.size
            val trimStartMs = if (!item.isImage && reuseIndex > 0 && item.durationMs > slotDurationMs) {
                val maxStartMs = item.durationMs - slotDurationMs
                val desiredMs = reuseIndex * slotDurationMs
                if (desiredMs <= maxStartMs) desiredMs else desiredMs % (maxStartMs + 1L)
            } else {
                0L
            }
            MediaClip(
                id = template.id + "-slot-" + index,
                name = item.name,
                uri = item.uri,
                durationMs = clipDurationMs,
                trimStartMs = trimStartMs,
                trimEndMs = if (!item.isImage && item.durationMs in 1 until slotDurationMs) {
                    item.durationMs
                } else {
                    trimStartMs + slotDurationMs
                },
                thumbnail = null,
                trackIndex = if (sequentialFullScreen) 0 else minOf(index + 1, 9),
                type = if (sequentialFullScreen) {
                    if (item.isImage) ClipType.IMAGE else ClipType.VIDEO
                } else {
                    ClipType.OVERLAY
                },
                timelineOffsetMs = snapToBeat(slot.startMs, template.beatMs),
                // Source shorter than the slot: slow it to fill the slot
                // instead of leaving a black gap (trimEnd cannot pass the
                // source duration; export validation rejects that).
                speedMultiplier = if (sequentialFullScreen && !item.isImage &&
                    item.durationMs in 1 until slotDurationMs
                ) {
                    item.durationMs.toFloat() / slotDurationMs.toFloat()
                } else 1f,
                speedPoints = speedPoints,
                // No background clip carries the texts in sequential
                // full-screen mode, so each text is segmented onto
                // every main clip it overlaps, shifted to that clip's
                // relative clock (preview/export text timing is
                // clip-relative).
                textOverlays = if (sequentialFullScreen) {
                    val slotStartMs = slot.startMs
                    val slotEndMs = slot.startMs + slot.durationMs
                    texts.mapNotNull { overlay ->
                        if (overlay.startMs < slotEndMs && overlay.endMs > slotStartMs) {
                            val segStartMs = maxOf(overlay.startMs, slotStartMs) - slotStartMs
                            val segEndMs = minOf(overlay.endMs, slotEndMs) - slotStartMs
                            val segMs = (segEndMs - segStartMs).coerceAtLeast(1L)
                            // Intro only where the text actually starts and
                            // outro only where it ends; copying 500ms fade
                            // in+out onto every 500ms segment made BEAT
                            // flicker and never reach full opacity.
                            val isFirstSegment = overlay.startMs >= slotStartMs
                            val isLastSegment = overlay.endMs <= slotEndMs
                            overlay.copy(
                                id = overlay.id + "-slot-" + index,
                                startMs = segStartMs,
                                endMs = segEndMs,
                                animationType = if (isFirstSegment) overlay.animationType else "NONE",
                                animationDurationMs = if (isFirstSegment) {
                                    minOf(overlay.animationDurationMs, segMs / 3L)
                                } else 0L,
                                outroAnimationType = if (isLastSegment) overlay.outroAnimationType else "NONE",
                                outroAnimationDurationMs = if (isLastSegment) {
                                    minOf(overlay.outroAnimationDurationMs, segMs / 3L)
                                } else 0L
                            )
                        } else {
                            null
                        }
                    }
                } else {
                    emptyList()
                },
                pipX = slot.position.centerX,
                pipY = slot.position.centerY,
                pipScale = if (sequentialFullScreen || template.id.startsWith("slideshow_")) 1f else slot.position.scale,
                pipRotationDeg = 0f,
                pipOpacity = 1f,
                overlayAspect = if (sequentialFullScreen) {
                    template.aspectRatio
                } else {
                    item.aspect.coerceIn(minimumValue = 0.2f, maximumValue = 5f)
                },
                overlayVolume = if (sequentialFullScreen) 1f else 0f,
                mask = if (sequentialFullScreen) null else mask,
                keyframes = KeyframeTrack(keyframes = keyframes),
                clipAnimation = null,
                videoFitMode = if (sequentialFullScreen || template.id.startsWith("slideshow_")) VideoFitMode.COVER else VideoFitMode.FIT
            )
        }

        return if (sequentialFullScreen) slotClips else listOf(backgroundClip) + slotClips
    }
}
