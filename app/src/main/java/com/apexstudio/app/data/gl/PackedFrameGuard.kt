package com.apexstudio.app.data.gl

import kotlin.math.abs

/**
 * Single source of truth for the packed 2W x H transition frame.
 *
 * The compositor clears its packed texture to TRANSPARENT BLACK every frame
 * (ProjectTransitionCompositorSettings clears to (0,0,0,0), hidden inputs get
 * alphaScale 0). Therefore a half's alpha — not its RGB — is the only reliable
 * signal that a real decoded frame arrived there.
 *
 * Before this guard, when both halves were empty (both decoders starved at a
 * junction while Media3's MultipleInputVideoGraph waits for EVERY registered
 * input to have a queued frame), the builtin shader fell through to
 * mix(a,b,p) with a=b=(0,0,0,0) and forced alpha 1.0 -> an opaque BLACK frame
 * for the whole transition window, then the picture returned. The GL Pro
 * rewrite wrapper had the same hole in its else branch.
 *
 * Policy (used by the real shaders and mirrored by the CPU picker):
 *  - BOTH_PRESENT : run the selected transition normally.
 *  - ONLY_A / ONLY_B : show the present half's real frame (freeze fallback).
 *  - BOTH_MISSING : draw the retained last output frame (never black).
 *
 * Fade-to-black (builtin uType 5) and flash-to-white (uType 6) are the ONLY
 * branches allowed to produce a solid midpoint. That is design, not a bug.
 */
internal object PackedFrameGuard {

    /** Alpha at/above this value means the half received a decoded frame. */
    const val FRAME_ALPHA_THRESHOLD = 0.5f

    enum class State { BOTH_PRESENT, ONLY_A, ONLY_B, BOTH_MISSING }

    fun stateOf(aAlpha: Float, bAlpha: Float): State {
        val a = aAlpha >= FRAME_ALPHA_THRESHOLD
        val b = bAlpha >= FRAME_ALPHA_THRESHOLD
        return when {
            a && b -> State.BOTH_PRESENT
            a -> State.ONLY_A
            b -> State.ONLY_B
            else -> State.BOTH_MISSING
        }
    }

    fun needsLastFrame(state: State): Boolean = state == State.BOTH_MISSING

    /** Builtin shader branch indices that intentionally have a solid midpoint. */
    val SOLID_MIDPOINT_TYPES = setOf(5, 6) // 5 = fade_black/dip_black, 6 = fade_white/flash

    fun hasSolidMidpoint(typeIndex: Int): Boolean = typeIndex in SOLID_MIDPOINT_TYPES

    /**
     * ONE progress function for both preview and export. The old code computed
     * progress in PackedTransitionProgram from presentationTimeUs/1000 and the
     * picker computed its own float step; using this everywhere keeps the two
     * clocks identical. Half-open window: [startMs, startMs + durationMs).
     */
    fun progressAt(projectTimeMs: Long, startMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        val elapsed = projectTimeMs - startMs
        if (elapsed <= 0L) return 0f
        if (elapsed >= durationMs) return 1f
        return elapsed.toFloat() / durationMs.toFloat()
    }

    fun isActive(projectTimeMs: Long, startMs: Long, durationMs: Long): Boolean {
        if (durationMs <= 0L) return false
        val elapsed = projectTimeMs - startMs
        return elapsed in 0 until durationMs
    }

    /**
     * Overlap can never exceed the real footage available on either side.
     * ProjectTransitionTimeline uses half of each clip's duration as its handle;
     * the picker's buildBoundedTransitionPreviewSample uses the same clamp.
     * This helper is the shared, testable form of that rule.
     */
    fun clampedOverlapMs(requestedMs: Long, fromHandleMs: Long, toHandleMs: Long): Long =
        minOf(requestedMs.coerceAtLeast(0L), fromHandleMs.coerceAtLeast(0L), toHandleMs.coerceAtLeast(0L))

    /** True when two clocks report the same frame position (preview == export smoke check). */
    fun clocksMatch(previewMs: Long, exportMs: Long, toleranceMs: Long = 33L): Boolean =
        abs(previewMs - exportMs) <= toleranceMs

    /**
     * The legacy single-item export path (ExportEngine.kt, "4. Transitions")
     * has only ONE decoded frame; GlTransitionAdapterEffect fed a 1x1 BLACK
     * texture as uTo during the window, so every GL Pro shader dipped to black.
     * Only explicit dip/black shaders may keep that behaviour; everything else
     * degrades to a hard cut (pass-through), which is honest and never black.
     */
    fun isLegacyDipToBlack(glId: String): Boolean {
        // Exact allowlist only: substring matching admitted dip_white
        // (a WHITE design) and would admit future ids like black_hole.
        // fadecolor defaults to a black uColor, so it is included.
        val id = glId.lowercase().removePrefix("glpro_")
            .replace("_", "").replace("-", "")
        return id in LEGACY_DIP_TO_BLACK_IDS
    }

    private val LEGACY_DIP_TO_BLACK_IDS = setOf(
        "fadecolor", "dipblack", "fadeblack", "diptoblack",
        "simpleblackfade", "blackfade"
    )
}
