package com.apexstudio.app.data.ar

import kotlin.math.abs
import kotlin.math.sin

/**
 * Motion-control signal mapping from the pack, kept as pure logic.
 *
 * Honest limit: ApexStudio's editor has no per-frame face-tracking
 * stream (face geometry is detected once per clip on a representative
 * frame, see BeautyFaceCache), so a live blink/smile trigger cannot be
 * read during preview/export yet. The renderers therefore drive the
 * motion effects with a time-based pulse whose pattern follows the
 * effect's motion type; this mapper is the contract a future
 * per-frame tracker will feed.
 */
data class MotionFrame(
    val blink: Float = 0f,
    val mouthOpen: Float = 0f,
    val smile: Float = 0f,
    val headTilt: Float = 0f,
    val nod: Float = 0f,
    val eyebrow: Float = 0f,
    val shakeEnergy: Float = 0f,
    val handWave: Float = 0f,
    val timeMs: Long = 0L
)

object MotionControlMapper {

    fun signal(control: MotionControl, f: MotionFrame): Float = when (control) {
        MotionControl.NONE -> 1f
        MotionControl.BLINK -> 1f - f.blink
        MotionControl.HEAD_TILT -> abs(f.headTilt)
        MotionControl.SMILE -> f.smile
        MotionControl.MOUTH_OPEN -> f.mouthOpen
        MotionControl.EYEBROW -> f.eyebrow
        MotionControl.SHAKE -> f.shakeEnergy
        MotionControl.NOD -> abs(f.nod)
        MotionControl.HAND_WAVE -> f.handWave
    }

    /** Live parameter values for one effect at one frame. */
    fun resolve(e: ArEffectSpec, f: MotionFrame, intensity: Float): Map<String, Float> {
        val s = signal(e.motion, f) * e.sensitivity * intensity.coerceIn(0f, 1f)
        val base = mutableMapOf<String, Float>()
        base["uScale"] = 1f + .18f * s
        base["uGlow"] = (e.glow + .35f * s).coerceIn(0f, 1f)
        base["uOpacity"] = if (e.trigger == "ON_EVENT") s.coerceIn(0f, 1f)
        else intensity.coerceIn(0f, 1f)
        if (e.motion == MotionControl.SHAKE) {
            base["uJitter"] = sin(f.timeMs * .05f) * .04f * s
        }
        return base
    }

    fun requiresFaceMesh(e: ArEffectSpec) = e.mesh && e.anchor != ArAnchor.SCREEN
}
