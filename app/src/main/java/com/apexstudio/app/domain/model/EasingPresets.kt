package com.apexstudio.app.domain.model

/**
 * A named one-tap easing graph preset for the keyframe curve editor.
 *
 * Applying a preset sets the keyframe curve to [KeyframeCurve.BEZIER] with
 * these four cubic-bezier control-point coordinates, so the editor's
 * draggable bezier handles immediately reflect the chosen graph.
 */
data class EasingPreset(
    val id: String,
    val label: String,
    val cp1X: Float,
    val cp1Y: Float,
    val cp2X: Float,
    val cp2Y: Float
)

/**
 * Library of named easing graph presets.
 *
 * One-tap graph presets applied as a [KeyframeCurve.BEZIER] curve with
 * the preset's control points. All x values are in 0..1 and all y values
 * are in -0.35..1.35, allowing overshoot and anticipation effects.
 */
object EasingPresets {
    val all: List<EasingPreset> = listOf(
        EasingPreset("smooth", "Smooth", 0.42f, 0f, 0.58f, 1f),
        EasingPreset("gentle-out", "Gentle Out", 0.25f, 0.1f, 0.25f, 1f),
        EasingPreset("sharp-in", "Sharp In", 0.55f, 0f, 1f, 0.45f),
        EasingPreset("whip", "Whip", 0.7f, 0f, 0.2f, 1f),
        EasingPreset("snap", "Snap", 0.85f, 0f, 0.15f, 1f),
        EasingPreset("soft-pop", "Soft Pop", 0.34f, 1.3f, 0.64f, 1f),
        EasingPreset("deep-pop", "Deep Pop", 0.3f, 1.35f, 0.5f, 1f),
        EasingPreset("dip", "Dip", 0.5f, -0.3f, 0.5f, 1f),
        EasingPreset("s-curve-pro", "S-Curve Pro", 0.65f, 0f, 0.35f, 1f),
        EasingPreset("fast-start", "Fast Start", 0.1f, 0.9f, 0.2f, 1f),
        EasingPreset("slow-burn", "Slow Burn", 0.8f, 0.1f, 0.9f, 0.4f),
        EasingPreset("butter", "Butter", 0.45f, 0.05f, 0.55f, 0.95f)
    )
}
