package com.apexstudio.app.data.megapack

import kotlin.math.abs

/**
 * Pure thumbnail plan for one [MegaPreset] (Mega Pack image
 * thumbnails, device-feedback round 2).
 *
 * The browser tiles used to show gradient blocks / sparklines, which
 * do not tell the user what a preset actually does to a picture.
 * Every tile now renders a real IMAGE: the preset's own payload
 * applied to a sample frame (the selected clip's frame when one is
 * available, otherwise the bundled sample portrait). This file is
 * the Android-free half of that feature — it decides WHICH visual
 * treatment a preset gets, so the decision is unit-testable and the
 * bitmap renderer ([MegaPresetThumbnails]) stays a dumb executor.
 *
 * Treatments are honest approximations of the shipping engines:
 * - GRADE applies the preset's colour matrix to the sample.
 * - MOTION_GHOST draws the sample at the shake's peak keyframe
 *   transform with translucent ghosts at neighbouring keyframes,
 *   i.e. the motion blur / offset the shake produces.
 * - FX_* families approximate the named shader family (glitch slice
 *   displacement, pixel blocks, scanlines, false colour, glow…).
 * - TRANSITION_* composites the sample with a grade-shifted copy of
 *   itself ("next shot") through the transition's reveal shape at
 *   mid-progress.
 * - TEXT_STYLE renders "Aa" in the gallery style over the sample.
 * - FRAME_WINDOW shows the sample inside the frame's aspect window
 *   over a darkened surround.
 */
enum class MegaThumbTreatment {
    GRADE,
    MOTION_GHOST,
    FX_GLOW,
    FX_GLITCH,
    FX_PIXEL,
    FX_BLUR,
    FX_COLOR,
    FX_TEXTURE,
    FX_VIGNETTE,
    FX_EDGE,
    FX_STROBE,
    TRANSITION_DISSOLVE,
    TRANSITION_FADE_BLACK,
    TRANSITION_FADE_WHITE,
    TRANSITION_WIPE,
    TRANSITION_CIRCLE,
    TRANSITION_GLITCH,
    TRANSITION_ZOOM,
    TRANSITION_WARP,
    TEXT_STYLE,
    FRAME_WINDOW
}

data class MegaThumbPlan(
    val treatment: MegaThumbTreatment,
    /** Peak-motion keyframe for MOTION_GHOST (null otherwise). */
    val peakKeyframe: MegaKeyframe? = null,
    /** Neighbour keyframes drawn as translucent ghosts. */
    val ghostKeyframes: List<MegaKeyframe> = emptyList()
)

object MegaThumbPlans {

    /** Tile bitmap geometry: 16:9, small enough for a 231-item grid. */
    const val THUMB_WIDTH = 320
    const val THUMB_HEIGHT = 180

    /**
     * Hard memory bound for rendered tile bitmaps. One tile is
     * 320*180*4 = 230,400 bytes, so 12 MiB holds ~54 tiles — more
     * than two full screens of the 2-column grid — while keeping the
     * whole 231-preset catalogue from ever being resident at once
     * (that would be ~53 MB).
     */
    const val CACHE_MAX_BYTES = 12 * 1024 * 1024

    fun thumbBytes(): Int = THUMB_WIDTH * THUMB_HEIGHT * 4

    /** Cache key: preset identity + which sample frame it was rendered on. */
    fun cacheKey(presetId: String, sampleKey: String): String = "$sampleKey|$presetId"

    fun planFor(preset: MegaPreset): MegaThumbPlan = when {
        preset.framePresetId != null -> MegaThumbPlan(MegaThumbTreatment.FRAME_WINDOW)
        preset.textStyleId != null -> MegaThumbPlan(MegaThumbTreatment.TEXT_STYLE)
        preset.transitionId != null ->
            MegaThumbPlan(transitionTreatment(preset.transitionId))
        preset.fxId != null -> MegaThumbPlan(fxTreatment(preset.fxId))
        preset.hasTransformKeyframes -> motionPlan(preset)
        // Grade-only presets (CCs) and any imported preset whose only
        // payload is a grade land here; a payload-less import still
        // gets the plain sample rather than a blank tile.
        else -> MegaThumbPlan(MegaThumbTreatment.GRADE)
    }

    private fun motionPlan(preset: MegaPreset): MegaThumbPlan {
        val keys = preset.keyframes
        // Peak = largest combined displacement from rest, counting
        // scale/rotation pulses so zoom/roll shakes peak correctly.
        val peak = keys.maxByOrNull { k ->
            abs(k.translateX) + abs(k.translateY) +
                abs(k.scale - 1f) * 0.5f + abs(k.rotationDeg) * 0.01f +
                abs(k.opacity - 1f) * 0.25f
        }
        val ghosts = if (peak == null) emptyList() else {
            val idx = keys.indexOf(peak)
            listOfNotNull(keys.getOrNull(idx - 2), keys.getOrNull(idx + 2))
                .filter { it !== peak }
        }
        return MegaThumbPlan(MegaThumbTreatment.MOTION_GHOST, peak, ghosts)
    }

    /** Shader-family classification for the shipping FxPreset ids. */
    fun fxTreatment(fxId: String): MegaThumbTreatment {
        val id = fxId.lowercase(java.util.Locale.ROOT)
        return when {
            id.contains("vignette") -> MegaThumbTreatment.FX_VIGNETTE
            id.contains("strobe") -> MegaThumbTreatment.FX_STROBE
            id.contains("edge") -> MegaThumbTreatment.FX_EDGE
            id.contains("pixel") || id.contains("comic") || id.contains("dots") ->
                MegaThumbTreatment.FX_PIXEL
            id.contains("glitch") || id.contains("rgb") || id.contains("datamosh") ||
                id.contains("pixel_sort") || id.contains("digital_drop") ||
                id.contains("bad_tv") || id.contains("vhs") || id.contains("jitter") ->
                MegaThumbTreatment.FX_GLITCH
            id.contains("grain") || id.contains("scanline") || id.contains("interlace") ||
                id.contains("dust") || id.contains("scratch") || id.contains("film_damage") ->
                MegaThumbTreatment.FX_TEXTURE
            id.contains("thermal") || id.contains("sepia") || id.contains("bleach") ||
                id.contains("technicolor") || id.contains("cross_process") ||
                id.contains("solarize") || id.contains("phosphor") ->
                MegaThumbTreatment.FX_COLOR
            id.contains("blur") || id.contains("ghost") || id.contains("prism") ||
                id.contains("chromatic") || id.contains("tilt_shift") ||
                id.contains("streak") || id.contains("shake") ->
                MegaThumbTreatment.FX_BLUR
            // bloom / halation / glow / flare / leak / bokeh / sparkle /
            // sun_beam / anamorphic and anything unknown: a glow wash is
            // the least misleading generic FX still.
            else -> MegaThumbTreatment.FX_GLOW
        }
    }

    /** Reveal-shape classification for TransitionLibrary + packed ids. */
    fun transitionTreatment(transitionId: String): MegaThumbTreatment {
        val id = transitionId.lowercase(java.util.Locale.ROOT)
        return when {
            id.contains("fade_black") -> MegaThumbTreatment.TRANSITION_FADE_BLACK
            id.contains("fade_white") -> MegaThumbTreatment.TRANSITION_FADE_WHITE
            id.contains("glitch") || id.contains("pixel") || id.contains("chess") ||
                id.contains("hexa") || id.contains("grid") || id.contains("mosaic") ||
                id.contains("polka") -> MegaThumbTreatment.TRANSITION_GLITCH
            id.contains("circle") || id.contains("heart") || id.contains("star") ||
                id.contains("clock") -> MegaThumbTreatment.TRANSITION_CIRCLE
            id.contains("zoom") || id.contains("flyeye") || id.contains("kaleido") ||
                id.contains("pinwheel") -> MegaThumbTreatment.TRANSITION_ZOOM
            id.contains("wipe") || id.contains("slide") || id.contains("squeeze") ||
                id.contains("swap") || id.contains("blind") || id.contains("doorway") ||
                id.contains("bowtie") -> MegaThumbTreatment.TRANSITION_WIPE
            id.contains("dissolve") || id.contains("perlin") || id.contains("luma") ||
                id.contains("morph") || id.contains("light_leak") ->
                MegaThumbTreatment.TRANSITION_DISSOLVE
            // crosswarp / ripple / waterdrop / displacement / wind / burn /
            // fold / bookflip / bounce / cube / rolls / radial …
            else -> MegaThumbTreatment.TRANSITION_WARP
        }
    }
}
