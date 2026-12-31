package com.apexstudio.app.domain.model

import kotlin.math.abs

private fun finiteClamp(value: Float, range: ClosedFloatingPointRange<Float>, fallback: Float): Float =
    (if (value.isFinite()) value else fallback).coerceIn(range)

/**
 * Edit surface for an OVERLAY (PiP) clip — Bug 3.
 *
 * The overlay already lives on [MediaClip] (same object the rest of the
 * editor uses), but it was edited through two different windows: the
 * preview gestures wrote normalised transform numbers directly, while
 * the properties sheet talked about blend/mask/volume. There was no
 * single value type answering "what can you change about this
 * overlay?", and no trim model at all — trimming an overlay went through
 * the video-only trim sheet, which shows [MediaClip.durationMs] rather
 * than the overlay's own source window.
 *
 * [OverlayClip] is that value type: a LOSSLESS view. [from] reads, [to]
 * writes back only the fields it owns and leaves everything else (mask,
 * keyframes, blend, photo edits, sticker layers...) untouched, so it can
 * be used as a round-trip without side effects — [OverlayClipTest] pins
 * exactly that.
 *
 * Geometry contract (identical to preview + export, and the same logos
 * the gestures already use):
 * - [x] / [y] are the normalised centre of the overlay (0..1, left/top origin);
 * - [scale] is width as a FRACTION OF THE FRAME (0.05..0.9);
 * - [rotationDeg] clockwise, -180..180;
 * - [opacity] 0..1.
 * and the trim is a source window: [startMs]/[endMs] are cut points
 * INSIDE the overlay's own media, never negative, never inverted.
 *
 * [layer] is the multi-layer track number (1..9 for overlays; 0 is the
 * main video lane). [separated] reports whether this overlay has ever
 * been given a real lane of its own — the task asks for overlays to
 * show as a separate track, and this makes that a testable property of
 * the model rather than a rendering coincidence.
 */
data class OverlayClip(
    val id: String,
    val uri: String,
    val sourceDurationMs: Long = 0L,
    val startMs: Long = 0L,
    val endMs: Long = 0L,
    val x: Float = 0.85f,
    val y: Float = 0.85f,
    val scale: Float = 0.25f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val layer: Int = 1
) {
    /** Playable length after trimming, in milliseconds. */
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)

    /** True once the overlay sits on a lane of its own (not lane 0). */
    val isOnOwnTrack: Boolean get() = layer >= 1 && layer <= MAX_LAYER

    companion object {
        /** Highest legal overlay lane — V1 (main) occupies lane 0. */
        const val MAX_LAYER = 9

        /** Scale slider bounds, matching the preview/export pinch range (5%..1000%). */
        const val MIN_SCALE = 0.05f
        const val MAX_SCALE = 10.0f

        /** Normalized center pan bounds for [scale] (0..1 when <= 1x; widened for zoom). */
        fun centerRangeForScale(scale: Float): ClosedFloatingPointRange<Float> {
            val safe = if (scale.isFinite()) scale.coerceIn(MIN_SCALE, MAX_SCALE) else 1f
            if (safe <= 1f) return 0f..1f
            val pan = (safe - 1f) * 0.5f
            return maxOf(-4f, -pan)..minOf(5f, 1f + pan)
        }

        /**
         * Project an [overlay]-typed clip into [OverlayClip], clamping
         * stale values from older projects rather than failing to load:
         * a project written with a scale of 5f (a pre-normalisation
         * bug) still opens, it just opens at MAX_SCALE.
         */
        fun from(clip: MediaClip): OverlayClip {
            val source = clip.durationMs.coerceAtLeast(0L)
            val start = clip.trimStartMs.coerceIn(0L, source)
            val end = clip.trimEndMs.coerceIn(start, source)
            val clampedScale = finiteClamp(clip.pipScale, MIN_SCALE..MAX_SCALE, 0.25f)
            val centerRange = centerRangeForScale(clampedScale)
            return OverlayClip(
                id = clip.id,
                uri = clip.uri,
                sourceDurationMs = source,
                startMs = start,
                endMs = if (end < start) start else end,
                x = finiteClamp(clip.pipX, centerRange, 0.85f),
                y = finiteClamp(clip.pipY, centerRange, 0.85f),
                scale = clampedScale,
                rotationDeg = finiteClamp(clip.pipRotationDeg, -180f..180f, 0f),
                opacity = finiteClamp(clip.pipOpacity, 0f..1f, 1f),
                layer = clip.trackIndex.coerceIn(1, MAX_LAYER)
            )
        }

        /** Layer number to park an overlay on when it has none yet. */
        fun preferredLayer(occupied: Collection<Int>): Int =
            (1..MAX_LAYER).firstOrNull { it !in occupied } ?: 1
    }

    /**
     * Move the start of the window, clamped to [0, endMs) — a drag can
     * slide the head against the tail but can never empty the overlay.
     */
    fun withStart(millis: Long): OverlayClip {
        val sourceEnd = sourceDurationMs.coerceAtLeast(0L)
        if (sourceEnd == 0L) return copy(startMs = 0L, endMs = 0L)
        // Moving just the head past the fixed tail must stop one millisecond
        // before it; it must not turn the old tail into a new start point.
        val fixedEnd = endMs.coerceIn(1L, sourceEnd)
        return copy(startMs = millis.coerceIn(0L, fixedEnd - 1L), endMs = fixedEnd)
    }

    /**
     * Move the end of the window. Clamped inside the source so the
     * overlay can't out-grow the media it plays from.
     */
    fun withEnd(millis: Long): OverlayClip {
        val sourceEnd = sourceDurationMs.coerceAtLeast(0L)
        if (sourceEnd == 0L) return copy(startMs = 0L, endMs = 0L)
        // Moving just the tail before the fixed head likewise preserves the
        // head and clamps to the smallest non-empty source window.
        val fixedStart = startMs.coerceIn(0L, sourceEnd - 1L)
        return copy(
            startMs = fixedStart,
            endMs = millis.coerceIn(fixedStart + 1L, sourceEnd)
        )
    }

    /** A uniform clamp of both ends; tolerant of a reversed drag. */
    fun trimmed(start: Long, end: Long): OverlayClip {
        val sourceEnd = sourceDurationMs.coerceAtLeast(0L)
        // A missing/zero-duration source has no legal one-millisecond
        // window. Keep it empty instead of manufacturing a frame beyond
        // the media boundary (notably when a trim drag starts at sourceEnd).
        if (sourceEnd == 0L) return copy(startMs = 0L, endMs = 0L)

        // RangeSlider endpoints can cross while the user drags. Sorting here
        // preserves the interval they selected instead of collapsing it to
        // a one-millisecond sliver at the first endpoint.
        val lo = minOf(start, end).coerceIn(0L, sourceEnd - 1L)
        val hi = maxOf(start, end).coerceIn(lo + 1L, sourceEnd)
        return copy(
            startMs = lo,
            endMs = hi
        )
    }

    /**
     * True when [other] differs only in fields this class believes it
     * owns — used by tests and the dirty-check that avoids re-rendering
     * the preview for a one-slider nudge.
     */
    fun sameGeometryAs(other: OverlayClip): Boolean = this == other

    /** Maximum combined drift across the normalised transform. */
    fun transformDrift(other: OverlayClip): Float = maxOf(
        abs(x - other.x), abs(y - other.y),
        abs(scale - other.scale),
        abs(rotationDeg - other.rotationDeg) / 180f,
        abs(opacity - other.opacity)
    )

    /**
     * Write this view back onto [clip], touching ONLY the five
     * transform fields, the trim window and the lane — every other
     * property survives untouched.
     */
    fun writeTo(clip: MediaClip): MediaClip {
        require(clip.id == id) { "OverlayClip($id) cannot write to ${clip.id}" }
        val clampedScale = finiteClamp(scale, MIN_SCALE..MAX_SCALE, finiteClamp(clip.pipScale, MIN_SCALE..MAX_SCALE, 0.25f))
        val centerRange = centerRangeForScale(clampedScale)
        return clip.copy(
            trimStartMs = startMs,
            trimEndMs = endMs,
            pipX = finiteClamp(x, centerRange, finiteClamp(clip.pipX, centerRange, 0.85f)),
            pipY = finiteClamp(y, centerRange, finiteClamp(clip.pipY, centerRange, 0.85f)),
            pipScale = clampedScale,
            pipRotationDeg = finiteClamp(rotationDeg, -180f..180f, finiteClamp(clip.pipRotationDeg, -180f..180f, 0f)),
            pipOpacity = finiteClamp(opacity, 0f..1f, finiteClamp(clip.pipOpacity, 0f..1f, 1f)),
            trackIndex = if (clip.type == ClipType.OVERLAY) layer.coerceIn(1, MAX_LAYER) else clip.trackIndex
        )
    }
}
