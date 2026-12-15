package com.apexstudio.app.data.gl

/**
 * Single-texture transition window (Prince, 15 Dec 2026: exported
 * video faded to black in the first half second and stayed black).
 *
 * A transition effect is only active inside
 * [startUs, startUs + durationUs). Before the window the frame is
 * untouched; after it the frame is ALSO untouched — the old code
 * clamped progress at 1.0 forever, and dissolve / fade-black /
 * wipe / slide shaders render pure black at progress 1, so every
 * frame after the window exported black.
 */
internal object TransitionWindowMath {
    fun isActive(presentationTimeUs: Long, startUs: Long, durationUs: Long): Boolean {
        if (durationUs <= 0L) return false
        val elapsed = presentationTimeUs - startUs
        return elapsed in 0 until durationUs
    }

    /** Progress inside the window; 0 before it, 1 at/after its end. */
    fun progress(presentationTimeUs: Long, startUs: Long, durationUs: Long): Float {
        if (durationUs <= 0L) return 0f
        val elapsed = presentationTimeUs - startUs
        if (elapsed <= 0L) return 0f
        if (elapsed >= durationUs) return 1f
        return elapsed.toFloat() / durationUs.toFloat()
    }
}
