package com.apexstudio.app.data.template

import com.apexstudio.app.data.gl.PackedFrameGuard

/**
 * ONE math module for the 512-template system.
 *
 * Gallery preview and the applied project both read slot windows from here,
 * so the tap-preview clock and the editor/export timeline cannot drift.
 * Progress uses [PackedFrameGuard.progressAt], the exact function used by
 * the packed transition shader.
 *
 * Transitions are rendered as a clip in-animation over the opaque backdrop
 * (see [clipAnimationPresetFor]), never through the packed junction
 * compositor and never over black: the backdrop image clip is always under
 * the video slots.
 */
object ApexTemplateMath {

    /** Cumulative [startMs, endMs) windows of the template's clip slots. */
    fun slotWindows(template: ApexTemplate): List<TemplateWindow> {
        var cursor = 0L
        return template.clipSlots.map { slot ->
            val end = cursor + slot.durationMs
            TemplateWindow(cursor, end).also { cursor = end }
        }
    }

    data class TemplateWindow(val startMs: Long, val endMs: Long) {
        val durationMs: Long get() = endMs - startMs
    }

    /** The exact shader progress function. */
    fun progressAt(projectTimeMs: Long, startMs: Long, durationMs: Long): Float =
        PackedFrameGuard.progressAt(projectTimeMs, startMs, durationMs.coerceAtLeast(1L))

    /** Which slot owns a project time (outside the template = null). */
    fun slotIndexAt(template: ApexTemplate, projectTimeMs: Long): Int? {
        if (projectTimeMs < 0L || projectTimeMs >= template.totalDurationMs) return null
        return slotWindows(template)
            .indexOfFirst { projectTimeMs >= it.startMs && projectTimeMs < it.endMs }
            .takeIf { it >= 0 }
    }

    /**
     * Canonical identity of everything that affects rendered pixels/sound.
     * Gallery preview and the applied project share this signature, so they
     * cannot drift on any pixel- or sound-affecting field.
     */
    fun planSignature(template: ApexTemplate): String = buildString {
        append("v3|").append(template.id).append('|').append(template.aspectRatio).append('|')
        append(template.musicTrack.id).append('@').append(template.musicTrack.bpm)
            .append('@').append(template.musicTrack.durationMs).append('|')
        append(template.themeBackground.wallpaperAssetId).append('@')
        append(template.themeBackground.sha256).append('@')
        append(template.themeBackground.fallbackStartArgb).append('@')
        append(template.themeBackground.fallbackEndArgb).append('@')
        append(template.themeBackground.inset).append('|')
        append(template.textStyle.fontFamily).append('@')
        append(template.textStyle.titleAnimation).append('@')
        append(template.textStyle.subtitleAnimation).append('@')
        append(template.textStyle.sampleTitle).append('@')
        append(template.textStyle.sampleSubtitle).append('@')
        append(template.textStyle.titleColorArgb).append('@')
        append(template.textStyle.subtitleColorArgb).append('|')
        template.clipSlots.forEach { s ->
            append(s.durationMs).append(':').append(s.transition).append(':')
            append(s.transitionDurationMs).append(':').append(s.effect).append(':')
            append(s.effectIntensity).append(':').append(s.filter).append(':')
            append(s.filterIntensity).append(':').append(s.speed).append(';')
        }
    }

    /**
     * Packed-transition id -> real clip in-animation preset
     * (AnimationPresetType names that ClipAnimationPresets accepts as an
     * IN preset: FADE_IN / SLIDE_LEFT / SLIDE_RIGHT / SLIDE_UP / BLUR_IN /
     * ZOOM_IN / POP_FADE_IN). The slot fades/slides/zooms in over the
     * opaque backdrop, so no frame is ever black.
     */
    fun clipAnimationPresetFor(transition: String): String = when (transition) {
        "wipe_left", "wipe", "slide_left", "slide" -> "SLIDE_LEFT"
        "wipe_right", "slide_right" -> "SLIDE_RIGHT"
        "wipe_up", "slide_up", "wipe_down" -> "SLIDE_UP"
        "zoom_blur", "blur", "cross_blur" -> "BLUR_IN"
        "zoom", "zoom_push" -> "ZOOM_IN"
        "glitch" -> "POP_FADE_IN"
        // cross_dissolve / cross / dissolve / light_leak / doorway /
        // circle / radial_wipe / clock_wipe / pixelize / crosswarp and
        // anything unknown: fade in over the backdrop.
        else -> "FADE_IN"
    }
}
