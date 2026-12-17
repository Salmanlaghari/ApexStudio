package com.apexstudio.app.data.ar

/**
 * Maps every one of the 644 pack specs to real renderable parameters.
 *
 * One parametrized renderer serves preview (Compose Canvas overlay)
 * and export (GLSL in [ArFaceGlEffect]); both read the same
 * [AiArRenderParams] and the same detected face geometry, so a card
 * tap shows the same look in preview that export bakes.
 *
 * Mode comes from the category, variant from the effect's position in
 * its category (the pack is generated as style families), colour from
 * the spec accent, strength from the spec glow. Every effect therefore
 * renders visibly and differently; none is a placeholder card.
 */
enum class AiArRenderMode(val shaderValue: Float) {
    GLASSES(0f),
    BEAUTY(1f),
    BIG_EYES(2f),
    FACE_EYES(3f),
    FESTIVAL(4f),
    MASKS(5f),
    HAIR_MAKEUP(6f),
    DEPTH(7f),
    DISTORTION(8f),
    OVERLAY(9f),
    MOTION(10f)
}

data class AiArRenderParams(
    val mode: AiArRenderMode,
    /** 0..7 style variant inside the mode. */
    val variant: Int,
    val accentR: Float,
    val accentG: Float,
    val accentB: Float,
    val glow: Float,
    val motion: MotionControl
)

object AiArRenderMapper {

    fun paramsFor(spec: ArEffectSpec): AiArRenderParams {
        val mode = when (spec.category) {
            "glasses" -> AiArRenderMode.GLASSES
            "natural", "beauty_glow" -> AiArRenderMode.BEAUTY
            "big_eyes" -> AiArRenderMode.BIG_EYES
            "face_eyes" -> AiArRenderMode.FACE_EYES
            "festival" -> AiArRenderMode.FESTIVAL
            "masks_morph" -> AiArRenderMode.MASKS
            "hair_makeup" -> AiArRenderMode.HAIR_MAKEUP
            "depth_3d" -> AiArRenderMode.DEPTH
            "distortion_fun" -> AiArRenderMode.DISTORTION
            "ar_overlay" -> AiArRenderMode.OVERLAY
            "motion_control" -> AiArRenderMode.MOTION
            else -> AiArRenderMode.BEAUTY
        }
        // Variant: name keyword first (pack names carry the style),
        // otherwise the numeric suffix so neighbours differ.
        val variant = keywordVariant(spec) ?: (suffixNumber(spec.id) % 8)
        return AiArRenderParams(
            mode = mode,
            variant = variant,
            accentR = ((spec.accent shr 16) and 0xFF) / 255f,
            accentG = ((spec.accent shr 8) and 0xFF) / 255f,
            accentB = (spec.accent and 0xFF) / 255f,
            glow = spec.glow,
            motion = spec.motion
        )
    }

    private fun suffixNumber(id: String): Int =
        id.substringAfterLast('_').toIntOrNull() ?: 0

    private fun keywordVariant(spec: ArEffectSpec): Int? {
        val n = spec.name.lowercase()
        return when (spec.category) {
            "glasses" -> when {
                "aviator" in n -> 0
                "round" in n -> 1
                "cat eye" in n -> 6
                "square" in n -> 2
                "visor" in n -> 3
                "shield" in n -> 4
                "rimless" in n -> 5
                "butterfly" in n -> 7
                else -> null
            }
            "distortion_fun" -> when {
                "bulge" in n -> 0
                "pinch" in n -> 1
                "twist" in n -> 2
                "ripple" in n -> 3
                "wave" in n -> 4
                "mirror" in n -> 5
                "kaleido" in n -> 6
                "fisheye" in n -> 7
                else -> null
            }
            "ar_overlay" -> when {
                "heart" in n -> 0
                "bubble" in n -> 1
                "star" in n || "sparkle" in n -> 2
                "confetti" in n -> 3
                "snow" in n -> 4
                "petal" in n || "butterfl" in n -> 5
                else -> null
            }
            "masks_morph" -> when {
                "chrome" in n || "statue" in n -> 1
                "mesh" in n || "polygon" in n || "voxel" in n -> 2
                "clay" in n || "origami" in n || "paper" in n -> 3
                else -> null
            }
            "hair_makeup" -> when {
                "lip" in n -> 0
                "blush" in n -> 1
                "hair" in n || "bangs" in n || "ombre" in n -> 2
                "contour" in n || "highlight" in n -> 3
                else -> null
            }
            "motion_control" -> when (spec.motion) {
                MotionControl.BLINK -> 0
                MotionControl.HEAD_TILT -> 1
                MotionControl.NOD -> 2
                MotionControl.SMILE -> 3
                MotionControl.MOUTH_OPEN -> 4
                MotionControl.EYEBROW -> 5
                MotionControl.SHAKE -> 6
                MotionControl.HAND_WAVE -> 7
                MotionControl.NONE -> null
            }
            else -> null
        }
    }
}
