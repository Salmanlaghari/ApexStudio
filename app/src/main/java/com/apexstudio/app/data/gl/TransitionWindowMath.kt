package com.apexstudio.app.data.gl

import kotlin.math.abs

/**
 * Single transition contract shared by preview, export and the picker
 * (Prince, 18 Dec 2026 Transition Fix pack, adapted into the existing
 * 254-transition system — no parallel renderer/exporter).
 *
 * Root causes this contract closes:
 *  - Junction black: a transition window must only ever mix real pixels
 *    from clip A and clip B. Texture 0 is never sampled
 *    ([isSampleableTexture]); a missing half falls back to the other
 *    half's real frame (packed shader alpha fallback), never to black.
 *  - Solid black/white is intentional ONLY at the midpoint of
 *    fade-to-black / flash-to-white designs ([solidKind]); every other
 *    transition has [solidWeight] 0 at every progress.
 *  - Handle/gap black: the effective duration is clamped to the real
 *    overlap handles of both clips; below [MIN_DURATION_MS] the honest
 *    result is a hard cut ([resolveDurationMs] returns 0), not a black
 *    window. Plan entries stay contiguous, so no gap window exists.
 *
 * Preview and export already share one resolver
 * (ProjectTransitionTimeline) and one mix (PackedTransitionGlEffect /
 * TransitionCompositeMath); this object is the shared classification
 * and duration rule they and the picker all read, so they cannot
 * diverge. The picker renderer keeps its single shared EGL context.
 */
internal object TransitionWindowMath {

    /** Below this effective overlap a transition is a hard cut, never black. */
    const val MIN_DURATION_MS = 80L

    /** Longest transition window the resolver will ever plan. */
    const val MAX_DURATION_MS = 3_000L

    /**
     * Effective transition duration for [requestedMs] between a clip of
     * [fromDurationMs] and a clip of [toDurationMs], or 0 for a hard cut.
     *
     * The window lives entirely inside both clips' real footage: at
     * most half of each clip (the existing overlap model), at most
     * [MAX_DURATION_MS], and if what remains is under
     * [MIN_DURATION_MS] there is not enough real footage to blend —
     * hard cut instead of sampling empty/black time at the junction.
     */
    fun resolveDurationMs(requestedMs: Long, fromDurationMs: Long, toDurationMs: Long): Long {
        if (requestedMs <= 0L || fromDurationMs <= 0L || toDurationMs <= 0L) return 0L
        val effective = minOf(
            requestedMs.coerceAtMost(MAX_DURATION_MS),
            fromDurationMs / 2L,
            toDurationMs / 2L
        )
        return if (effective < MIN_DURATION_MS) 0L else effective
    }

    /** Solid colour a transition may show at its midpoint, by design only. */
    enum class SolidKind { NONE, BLACK, WHITE }

    /**
     * Classifies [transitionTypeId] (builtin id or `glpro_<shader id>`).
     * Only fade-to-black and flash-to-white designs have a solid
     * midpoint; `glpro_fadecolor` defaults to a black `uColor`, so it
     * is a fade-to-black design. Everything else is [SolidKind.NONE]
     * and must never show solid black/white.
     */
    fun solidKind(transitionTypeId: String): SolidKind =
        when (transitionTypeId.lowercase().removePrefix("glpro_")) {
            "fade_black", "dip_black", "fadecolor" -> SolidKind.BLACK
            "fade_white", "flash", "dip_white" -> SolidKind.WHITE
            else -> SolidKind.NONE
        }

    /**
     * Solid-colour weight at [progress]: triangle, 0 at both edges and
     * 1 at the midpoint, and 0 at every progress for non-solid
     * transitions (the pack's `uSolid` rule).
     */
    fun solidWeight(transitionTypeId: String, progress: Float): Float {
        if (solidKind(transitionTypeId) == SolidKind.NONE) return 0f
        val p = progress.coerceIn(0f, 1f)
        return (1f - abs(p - 0.5f) * 2f).coerceIn(0f, 1f)
    }

    /**
     * True when an all-black (or all-white) frame at [progress] is the
     * transition's intended midpoint design, not a missing-frame bug.
     * The picker uses this so its black-frame guard rejects broken
     * renders without rejecting fade-to-black itself.
     */
    fun isIntentionalSolidFrame(transitionTypeId: String, progress: Float): Boolean =
        // Weight >= 0.69 is the midpoint window (progress ~0.35..0.65)
        // where a solid design is at/near full black or white. This is
        // the production consumer of [solidWeight]: the builtin shader
        // branches 5/6 implement the same triangle in GLSL, and the
        // picker guard reads it here so both agree on the midpoint.
        solidWeight(transitionTypeId, progress) >= 0.69f

    /** Texture 0 is never a valid sampler; sampling it returns black. */
    fun isSampleableTexture(textureId: Int): Boolean = textureId != 0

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
