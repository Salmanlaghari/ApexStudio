package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * "Pin & Sway" — pin parts of the picture and make them sway gently.
 *
 * The user taps the picture to drop pins. Each pin gently pulls the
 * picture around it (a smooth, deterministic warp — no AI, no physics
 * engine, the same maths on every frame). A pin can:
 *  - follow a ready-made sway style ([PinSwayStyle]), and/or
 *  - travel between spots the user remembered at chosen moments
 *    ([PinSpot]s — the plain-language form of keyframes).
 *
 * A "Still" pin does not move itself; it holds its part of the picture
 * steady while neighbours sway around it.
 *
 * Coordinates are normalised frame space (0..1, x from the left, y from
 * the top) — the same space the preview canvas, the preview GL effect
 * and the export GL effect all use, so what the user drags is what
 * bakes into the exported video.
 *
 * Time is clip-local output time: milliseconds from the start of the
 * clip on the timeline. Preview and export both map their frame clocks
 * into this domain before sampling, exactly like mask keyframes.
 */
@Serializable
enum class PinSwayStyle(val label: String, val plainLine: String) {
    STILL("Still", "Holds this part steady"),
    BREEZE("Gentle breeze", "Slow, soft drifting"),
    BOUNCE("Bounce", "Light up-and-down hops"),
    WAVE("Wave", "Rolls across the picture")
}

/**
 * One remembered spot for a pin: at [timeMs] (clip-local) the pin sits
 * [dx]/[dy] away from its home spot, as fractions of the frame
 * width/height. Between spots the pin glides smoothly; before the
 * first and after the last spot it stays put.
 */
@Serializable
data class PinSpot(
    val timeMs: Long,
    val dx: Float = 0f,
    val dy: Float = 0f
)

/** One pin on the picture. [x]/[y] is its home spot (0..1 frame space). */
@Serializable
data class SwayPin(
    val id: String,
    val x: Float,
    val y: Float,
    val style: PinSwayStyle = PinSwayStyle.BREEZE,
    val spots: List<PinSpot> = emptyList()
)

/**
 * All pins on one clip plus the two plain controls: [amount] "how much
 * movement" (0..1) and [speed] (0.25..2, 1 = normal). Defaults are
 * deliberately gentle so the first pin already looks good.
 */
@Serializable
data class PinSwaySettings(
    val pins: List<SwayPin> = emptyList(),
    val amount: Float = DEFAULT_AMOUNT,
    val speed: Float = DEFAULT_SPEED
) {
    /** True when rendering this would move any pixel. */
    val hasMovement: Boolean
        get() = pins.any { pin ->
            pin.style != PinSwayStyle.STILL ||
                pin.spots.any { it.dx != 0f || it.dy != 0f }
        }

    /**
     * Clamp stale/hand-edited values instead of failing to load: a
     * project written by a newer build (more pins, wilder numbers)
     * still opens, just tamed to what this build can render.
     */
    fun sanitized(): PinSwaySettings = copy(
        pins = pins.take(MAX_PINS).map { pin ->
            pin.copy(
                x = finiteClamp(pin.x, 0f, 1f, 0.5f),
                y = finiteClamp(pin.y, 0f, 1f, 0.5f),
                spots = pin.spots
                    .map { spot ->
                        spot.copy(
                            timeMs = spot.timeMs.coerceAtLeast(0L),
                            dx = finiteClamp(spot.dx, -MAX_SPOT_OFFSET, MAX_SPOT_OFFSET, 0f),
                            dy = finiteClamp(spot.dy, -MAX_SPOT_OFFSET, MAX_SPOT_OFFSET, 0f)
                        )
                    }
                    .sortedBy { it.timeMs }
            )
        },
        amount = finiteClamp(amount, 0f, 1f, DEFAULT_AMOUNT),
        speed = finiteClamp(speed, MIN_SPEED, MAX_SPEED, DEFAULT_SPEED)
    )

    companion object {
        /** Shader uniform arrays are sized to this; the UI stops here too. */
        const val MAX_PINS = 8
        const val DEFAULT_AMOUNT = 0.5f
        const val DEFAULT_SPEED = 1f
        const val MIN_SPEED = 0.25f
        const val MAX_SPEED = 2f

        /** A remembered spot may pull at most this far from home. */
        const val MAX_SPOT_OFFSET = 0.25f
    }
}

private fun finiteClamp(value: Float, min: Float, max: Float, fallback: Float): Float =
    (if (value.isFinite()) value else fallback).coerceIn(min, max)

/** Where one pin is on one frame: current spot plus its pull from home. */
data class PinFrame(
    val x: Float,
    val y: Float,
    val dx: Float,
    val dy: Float
)

/**
 * The deterministic heart of Pin & Sway, shared by the preview canvas
 * (pin markers), the preview GL warp and the export GL warp. Pure
 * maths: same settings + same time = same picture, every run.
 */
object PinSwayMath {

    /**
     * Pin positions/pulls at clip-local [timeMs]. Index in the result
     * matches index in [PinSwaySettings.pins] (phase variation is
     * derived from position + index, so pins never move in lockstep).
     */
    fun framesAt(settings: PinSwaySettings, timeMs: Long): List<PinFrame> {
        val clean = settings.sanitized()
        val tSec = timeMs.coerceAtLeast(0L) / 1000.0 * clean.speed
        // Gentle by design: even at full amount a pin pulls ~5% of the
        // frame width, so faces/objects bend instead of tearing.
        val amp = 0.010 + clean.amount * 0.040
        return clean.pins.mapIndexed { index, pin ->
            val sway = swayOffset(pin, index, tSec, amp)
            val manual = manualOffset(pin, timeMs.coerceAtLeast(0L))
            val dx = (sway.first + manual.first).toFloat()
            val dy = (sway.second + manual.second).toFloat()
            PinFrame(
                x = (pin.x + dx).coerceIn(-0.1f, 1.1f),
                y = (pin.y + dy).coerceIn(-0.1f, 1.1f),
                dx = dx,
                dy = dy
            )
        }
    }

    private fun swayOffset(
        pin: SwayPin,
        index: Int,
        tSec: Double,
        amp: Double
    ): Pair<Double, Double> {
        if (pin.style == PinSwayStyle.STILL || amp <= 0.0) return 0.0 to 0.0
        val phase = index * 1.7 + pin.x * 2.1 + pin.y * 1.3
        return when (pin.style) {
            PinSwayStyle.STILL -> 0.0 to 0.0
            PinSwayStyle.BREEZE -> {
                val dx = amp * sin(2.0 * PI * 0.35 * tSec + phase)
                val dy = amp * 0.45 * sin(2.0 * PI * 0.23 * tSec + phase * 1.3)
                dx to dy
            }
            PinSwayStyle.BOUNCE -> {
                // Hops upward and lands softly; a whisper of sideways
                // drift keeps it from looking mechanical.
                val dy = -amp * abs(sin(PI * 1.1 * tSec + phase))
                val dx = amp * 0.25 * sin(2.0 * PI * 0.55 * tSec + phase)
                dx to dy
            }
            PinSwayStyle.WAVE -> {
                // Phase depends on where the pin sits, so the roll
                // visibly travels across the picture.
                val dx = amp * sin(2.0 * PI * 0.6 * tSec - pin.y * 2.0 * PI)
                val dy = amp * 0.6 * cos(2.0 * PI * 0.6 * tSec - pin.x * 2.0 * PI)
                dx to dy
            }
        }
    }

    /**
     * Glide between remembered spots with a smoothstep ease (slow at
     * each spot, quicker in between — like a hand moving the pin).
     */
    private fun manualOffset(pin: SwayPin, timeMs: Long): Pair<Double, Double> {
        val spots = pin.spots
        if (spots.isEmpty()) return 0.0 to 0.0
        val first = spots.first()
        if (timeMs <= first.timeMs) return first.dx.toDouble() to first.dy.toDouble()
        val last = spots.last()
        if (timeMs >= last.timeMs) return last.dx.toDouble() to last.dy.toDouble()
        val nextIndex = spots.indexOfFirst { it.timeMs >= timeMs }
        val next = spots[nextIndex]
        val prev = spots[nextIndex - 1]
        val span = (next.timeMs - prev.timeMs).coerceAtLeast(1L)
        val raw = (timeMs - prev.timeMs).toDouble() / span.toDouble()
        val eased = raw * raw * (3.0 - 2.0 * raw)
        return (prev.dx + (next.dx - prev.dx) * eased) to
            (prev.dy + (next.dy - prev.dy) * eased)
    }
}
