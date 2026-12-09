package com.apexstudio.app.data.animation

import com.apexstudio.app.domain.model.timeline.Curve
import com.apexstudio.app.domain.model.timeline.Keyframe
import kotlin.math.roundToLong

/**
 * Deterministic, fixed filter-animation templates (Wave 4, Workstream D).
 *
 * A template scales a clip's filter intensity over the clip's normalised
 * duration. Applying one GENERATES real [Keyframe]s on the clip's existing
 * `filterKeyframes` track (values are ABSOLUTE intensities:
 * `clip.filterIntensity * multiplier`), so the result is editable in the
 * existing keyframe UI and renders through the exact same
 * `filterIntensityAt(projectMs)` sampling in preview and export — parity
 * by construction. No generative AI, no cloud, no new assets.
 *
 * Note on stored values: keyframes are absolute, like manual keyframes.
 * Raising the base `filterIntensity` afterwards does not rescale stored
 * keys (same behaviour as hand-placed keyframes today).
 */
enum class FilterAnimationTemplate(val id: String, val label: String) {
    NONE("none", "None"),
    FADE_IN("fade_in", "Fade In"),
    FADE_OUT("fade_out", "Fade Out"),
    RAMP_UP("ramp_up", "Ramp Up"),
    RAMP_DOWN("ramp_down", "Ramp Down"),
    PULSE("pulse", "Pulse"),
    FULL("full", "Full");

    /** (normalised time fraction -> intensity multiplier) control points. */
    val points: List<Pair<Float, Float>>
        get() = when (this) {
            NONE, FULL -> listOf(0f to 1f, 1f to 1f)
            FADE_IN -> listOf(0f to 0f, 0.30f to 1f, 1f to 1f)
            FADE_OUT -> listOf(0f to 1f, 0.70f to 1f, 1f to 0f)
            RAMP_UP -> listOf(0f to 0f, 1f to 1f)
            RAMP_DOWN -> listOf(0f to 1f, 1f to 0f)
            PULSE -> listOf(0f to 0.35f, 0.25f to 1f, 0.50f to 0.35f, 0.75f to 1f, 1f to 0.35f)
        }

    companion object {
        fun byId(id: String?): FilterAnimationTemplate? = entries.firstOrNull { it.id == id }
    }
}

object FilterAnimationTemplates {

    /** Smoothstep interpolation between the template's control points. */
    fun multiplierAt(template: FilterAnimationTemplate, fraction: Float): Float {
        val points = template.points
        val f = fraction.coerceIn(0f, 1f)
        if (f <= points.first().first) return points.first().second
        if (f >= points.last().first) return points.last().second
        val upper = points.indexOfFirst { it.first >= f }.coerceAtLeast(1)
        val (f0, v0) = points[upper - 1]
        val (f1, v1) = points[upper]
        if (f1 <= f0) return v1
        val t = (f - f0) / (f1 - f0)
        val smooth = t * t * (3f - 2f * t)
        return v0 + (v1 - v0) * smooth
    }

    /**
     * Real keyframes for [template] spanning the clip's project-time range
     * [inMs]..[outMs], with absolute values `baseIntensity * multiplier`.
     * NONE and FULL produce no keyframes (constant intensity — FULL keeps
     * the base value and avoids forcing segment-split export). Degenerate
     * ranges produce an empty list; duplicate rounded times collapse with
     * the later point winning.
     */
    fun keyframesFor(
        template: FilterAnimationTemplate,
        inMs: Long,
        outMs: Long,
        baseIntensity: Float
    ): List<Keyframe<Float>> {
        if (template == FilterAnimationTemplate.NONE || template == FilterAnimationTemplate.FULL) {
            return emptyList()
        }
        if (outMs <= inMs) return emptyList()
        val base = if (baseIntensity.isFinite()) baseIntensity else 1f
        val span = (outMs - inMs).toDouble()
        val byTime = linkedMapOf<Long, Keyframe<Float>>()
        for ((fraction, multiplier) in template.points) {
            val timeMs = (inMs + fraction.toDouble() * span).roundToLong().coerceIn(inMs, outMs)
            byTime[timeMs] = Keyframe(
                timeMs = timeMs,
                value = (base * multiplier).coerceIn(0f, 1f),
                curve = Curve.SMOOTH
            )
        }
        return byTime.values.sortedBy { it.timeMs }
    }

    /**
     * Effective intensity for the PER-CLIP GPU filter stage.
     *
     * The project LUT stage already multiplies its own base by the absolute
     * `filterIntensityAt(projectMs)`. The GPU stage has a different base
     * ([gpuBase]), so it must scale by the RATIO of the animated absolute
     * value to the clip base — otherwise a constant template would silently
     * re-scale the GPU look. With no keyframes, or a zero/invalid clip
     * base, the GPU stage keeps its constant intensity. Preview and export
     * both call this with their own frame clock; the sampled values are
     * identical, so the rendered intensity-over-time matches.
     */
    fun effectiveGpuFilterIntensity(
        gpuBase: Float,
        clipBase: Float,
        absoluteAt: Float,
        hasKeyframes: Boolean
    ): Float {
        if (!hasKeyframes) return gpuBase
        if (!clipBase.isFinite() || clipBase <= 0f) return gpuBase
        if (!absoluteAt.isFinite()) return gpuBase
        val ratio = (absoluteAt / clipBase).coerceIn(0f, 2f)
        return (gpuBase * ratio).coerceIn(0f, 1f)
    }
}
