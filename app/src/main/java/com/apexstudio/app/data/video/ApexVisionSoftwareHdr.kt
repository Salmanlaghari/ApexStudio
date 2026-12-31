package com.apexstudio.app.data.video

import kotlin.math.roundToInt

/**
 * Apex Vision — software/simulated HDR tone mapping for small / low-end phones.
 *
 * Honest labelling: this is a software tone-map (shadow lift + highlight roll-off),
 * NOT hardware HDR / HDR10 / Dolby Vision. The label string and any export metadata
 * must never misrepresent it as hardware HDR.
 *
 * The curve is a composition of two endpoint-preserving, monotonic stages:
 *   - shadow lift:  x + lift * x * (1 - x)      (lifts low/mid, f(0)=0, f(1)=1)
 *   - highlight roll-off: x ^ (1 / (1 + roll))  (compresses highs, f(0)=0, f(1)=1)
 * both monotonic on [0,1], so the composition and its strength-lerp against identity
 * are monotonic with fixed endpoints. Pure, allocation-free math with no per-pixel
 * Kotlin loops in the hot path — intended to run in a shader / ColorMatrix / LUT.
 */
object ApexVisionSoftwareHdr {
    /** Honest user-facing label — always software/simulated HDR. */
    const val LABEL = "Apex Vision (Software HDR)"
    /** Content description / export metadata must never say hardware HDR / HDR10 / Dolby Vision. */
    const val SOURCE_NOTE = "Software tone map (Apex Vision) — simulated HDR, not hardware HDR."

    /** Monotonic shadow-lift curve on [0,1], f(0)=0, f(1)=1. [lift] in [0,1]. */
    @JvmName("shadowLift")
    internal fun shadowLiftCurve(x: Float, lift: Float): Float {
        val t = x.coerceIn(0f, 1f)
        val l = lift.coerceIn(0f, 1f)
        return (t + l * t * (1f - t)).coerceIn(0f, 1f)
    }

    /** Monotonic highlight roll-off curve on [0,1], f(0)=0, f(1)=1. [roll] in [0,1]. */
    @JvmName("highlightRollOff")
    internal fun highlightRollOffCurve(x: Float, roll: Float): Float {
        val t = x.coerceIn(0f, 1f)
        val r = roll.coerceIn(0f, 1f)
        val exponent = 1f / (1f + r) // in [0.5, 1]; >1 compresses mids/highlights
        return Math.pow(t.toDouble(), exponent.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    /**
     * Tone-map a linear luma in [0,1]. [strength] blends identity with the lifted +
     * rolled-off curve (0 = original, 1 = full effect). Monotonic, f(0)=0, f(1)=1.
     */
    fun toneMap(luma: Float, strength: Float, shadowLift: Float, highlightRollOff: Float): Float {
        val t = luma.coerceIn(0f, 1f)
        val s = strength.coerceIn(0f, 1f)
        val lifted = shadowLiftCurve(t, shadowLift)
        val rolled = highlightRollOffCurve(lifted, highlightRollOff)
        val effected = rolled
        return (t + s * (effected - t)).coerceIn(0f, 1f)
    }

    /** 8-bit LUT entry count for cached software-HDR LUTs (256 = one byte per level). */
    const val LUT_SIZE = 256

    /**
     * Builds a cached 256-entry 8-bit LUT for the given strength/lift/roll so the hot
     * path never evaluates Math.pow per frame. Caller caches/reuses this array.
     */
    fun buildLut(strength: Float, shadowLift: Float, highlightRollOff: Float): FloatArray {
        val lut = FloatArray(LUT_SIZE)
        val step = 1f / (LUT_SIZE - 1)
        for (i in 0 until LUT_SIZE) {
            lut[i] = toneMap(i * step, strength, shadowLift, highlightRollOff)
        }
        return lut
    }

    /** Applies a pre-built LUT to an 8-bit luma value (0..255), allocation-free. */
    fun applyLut(lut: FloatArray, luma0to255: Int): Float {
        val idx = luma0to255.coerceIn(0, LUT_SIZE - 1)
        return lut[idx].coerceIn(0f, 1f)
    }
}
