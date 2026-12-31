package com.apexstudio.app.data.animation

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import java.util.UUID

/**
 * 36 Professional Animation Presets — CapCut/TikTok style.
 *
 * Base presets: Zoom In/Out, Slide ×4, Rotate, Bounce, Shake, Fade ×2,
 * Pop, Pulse, Spin, Blur ×2, Crash Zoom, Mini Zoom Out, Drop In, Swing In,
 * Unfold, Whip Left/Right, Heartbeat, Rock Vertical, Pendulum, Float Glide.
 *
 * Combo presets (CapCut "Combo" style in/out animations): Zoom+Fade,
 * Slide+Bounce, Pop+Fade, Spin+Zoom, Slide+Fade, Tilt+Zoom,
 * Spring entrances with buttery overshoot.
 *
 * Each preset generates real, mathematically interpolated [KeyframeTrack] instances with
 * accurate timestamps and curves that render both in live preview and final video export.
 */
enum class AnimationPresetType(val displayName: String, val category: String) {
    ZOOM_IN("Zoom In", "In"),
    ZOOM_OUT("Zoom Out", "Out"),
    SLIDE_LEFT("Slide Left", "Slide"),
    SLIDE_RIGHT("Slide Right", "Slide"),
    SLIDE_UP("Slide Up", "Slide"),
    SLIDE_DOWN("Slide Down", "Slide"),
    ROTATE("Rotate", "Motion"),
    BOUNCE("Bounce", "Motion"),
    SHAKE("Shake", "Motion"),
    FADE_IN("Fade In", "Fade"),
    FADE_OUT("Fade Out", "Fade"),
    POP("Pop", "Pop"),
    PULSE("Pulse", "Loop"),
    SPIN("Spin", "Motion"),
    BLUR_IN("Blur In", "In"),
    BLUR_OUT("Blur Out", "Out"),
    // CapCut-style combo presets
    SPRING_IN("Spring In", "Combo"),
    ZOOM_FADE_IN("Zoom + Fade In", "Combo"),
    ZOOM_FADE_OUT("Zoom + Fade Out", "Combo"),
    SLIDE_BOUNCE_LEFT("Slide Bounce ←", "Combo"),
    SLIDE_BOUNCE_RIGHT("Slide Bounce →", "Combo"),
    POP_FADE_IN("Pop Fade In", "Combo"),
    SPIN_ZOOM_IN("Spin Zoom In", "Combo"),
    SLIDE_FADE_UP("Rise Fade Up", "Combo"),
    // Expanded real-keyframe presets
    SWING_IN("Swing In", "In"),
    ROCK_VERTICAL("Float Up/Down", "Loop"),
    PENDULUM("Pendulum", "Loop"),
    WHIP_LEFT("Whip Left", "In"),
    WHIP_RIGHT("Whip Right", "In"),
    DROP_IN("Drop In", "In"),
    UNFOLD("Unfold", "In"),
    HEARTBEAT("Heartbeat", "Loop"),
    FLOAT_GLIDE("Drift", "Loop"),
    CRASH_ZOOM("Crash Zoom", "In"),
    MINI_ZOOM_OUT("Mini Zoom", "In"),
    TILT_ZOOM_IN("Tilt Zoom", "Combo"),
}

object AnimationPresets {

    /**
     * Generate a real [KeyframeTrack] for a given animation preset spanning [startMs] to [endMs].
     */
    fun createTrack(
        type: AnimationPresetType,
        startMs: Long = 0L,
        durationMs: Long = 1000L
    ): KeyframeTrack {
        val safeDur = durationMs.coerceAtLeast(300L)
        val endMs = startMs + safeDur
        val midMs = startMs + safeDur / 2

        val keyframes: List<Keyframe> = when (type) {
            AnimationPresetType.ZOOM_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.4f, opacity = 0.5f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.ZOOM_OUT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.6f, opacity = 0.6f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.SLIDE_LEFT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = 1.0f, opacity = 0.7f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.SLIDE_RIGHT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = -1.0f, opacity = 0.7f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.SLIDE_UP -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateY = 1.0f, opacity = 0.7f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.SLIDE_DOWN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateY = -1.0f, opacity = 0.7f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.ROTATE -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = -180f, scale = 0.5f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 0f, scale = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.BOUNCE -> {
                val q1 = startMs + safeDur / 4
                val q2 = startMs + safeDur / 2
                val q3 = startMs + (safeDur * 3) / 4
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, translateY = -0.6f, curve = KeyframeCurve.EASE_IN),
                    Keyframe(UUID.randomUUID().toString(), q1, translateY = 0.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), q2, translateY = -0.2f, curve = KeyframeCurve.EASE_IN),
                    Keyframe(UUID.randomUUID().toString(), q3, translateY = 0.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0.0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.SHAKE -> {
                val step = safeDur / 6
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, translateX = 0f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), startMs + step, translateX = -0.08f, translateY = 0.04f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), startMs + step * 2, translateX = 0.08f, translateY = -0.04f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), startMs + step * 3, translateX = -0.05f, translateY = 0.02f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), startMs + step * 4, translateX = 0.05f, translateY = -0.02f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), startMs + step * 5, translateX = -0.02f, translateY = 0.01f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0f, translateY = 0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.FADE_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, opacity = 0.0f, curve = KeyframeCurve.EASE_IN_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.FADE_OUT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, opacity = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, opacity = 0.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.POP -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.1f, opacity = 0.2f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.PULSE -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                Keyframe(UUID.randomUUID().toString(), midMs, scale = 1.18f, curve = KeyframeCurve.EASE_IN_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.SPIN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = 0f, curve = KeyframeCurve.EASE_IN_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 360f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.BLUR_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.15f, opacity = 0.1f, effectIntensity = 1.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, effectIntensity = 0.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.BLUR_OUT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.0f, opacity = 1.0f, effectIntensity = 0.0f, curve = KeyframeCurve.EASE_IN),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 0.9f, opacity = 0.0f, effectIntensity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            // ---- CapCut-style combo presets ----
            AnimationPresetType.SPRING_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.3f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.SPRING)
            )

            AnimationPresetType.ZOOM_FADE_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.6f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN_OUT)
            )

            AnimationPresetType.ZOOM_FADE_OUT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.5f, opacity = 0.0f, curve = KeyframeCurve.EASE_IN_OUT)
            )

            AnimationPresetType.SLIDE_BOUNCE_LEFT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = 1.0f, opacity = 0.6f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.SLIDE_BOUNCE_RIGHT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = -1.0f, opacity = 0.6f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.POP_FADE_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.2f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.SPIN_ZOOM_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = -90f, scale = 0.4f, opacity = 0.3f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.SLIDE_FADE_UP -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateY = 0.5f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0.0f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN_OUT)
            )

            // ---- Expanded real-keyframe presets ----
            AnimationPresetType.SWING_IN -> {
                val t1 = startMs + (safeDur * 3) / 10
                val t2 = startMs + (safeDur * 6) / 10
                val t3 = startMs + (safeDur * 8) / 10
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = -18f, scale = 0.85f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), t1, rotationDeg = 10f, scale = 1.02f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), t2, rotationDeg = -5f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), t3, rotationDeg = 2f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.ROCK_VERTICAL -> {
                val q1 = startMs + safeDur / 4
                val q3 = startMs + (safeDur * 3) / 4
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, translateY = 0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q1, translateY = -0.06f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q3, translateY = 0.06f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.PENDULUM -> {
                val q1 = startMs + safeDur / 4
                val q3 = startMs + (safeDur * 3) / 4
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = 0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q1, rotationDeg = -8f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q3, rotationDeg = 8f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.WHIP_LEFT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = 1.25f, rotationDeg = 8f, scale = 1.15f, opacity = 0.35f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0f, rotationDeg = 0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.WHIP_RIGHT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, translateX = -1.25f, rotationDeg = -8f, scale = 1.15f, opacity = 0.35f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0f, rotationDeg = 0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.DROP_IN -> {
                val q1 = startMs + (safeDur * 45) / 100
                val q2 = startMs + (safeDur * 70) / 100
                val q3 = startMs + (safeDur * 86) / 100
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, translateY = -0.9f, scale = 1.1f, opacity = 0.0f, curve = KeyframeCurve.EASE_IN),
                    Keyframe(UUID.randomUUID().toString(), q1, translateY = 0.0f, scale = 0.96f, opacity = 1.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), q2, translateY = -0.14f, scale = 1.02f, opacity = 1.0f, curve = KeyframeCurve.EASE_IN),
                    Keyframe(UUID.randomUUID().toString(), q3, translateY = 0.0f, scale = 0.99f, opacity = 1.0f, curve = KeyframeCurve.EASE_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, translateY = 0.0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.UNFOLD -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 0.08f, rotationDeg = -18f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, rotationDeg = 0f, opacity = 1.0f, curve = KeyframeCurve.SPRING)
            )

            AnimationPresetType.HEARTBEAT -> {
                val b1 = startMs + (safeDur * 18) / 100
                val b2 = startMs + (safeDur * 34) / 100
                val b3 = startMs + (safeDur * 52) / 100
                val b4 = startMs + (safeDur * 72) / 100
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), b1, scale = 1.14f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), b2, scale = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), b3, scale = 1.22f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), b4, scale = 1.0f, curve = KeyframeCurve.LINEAR),
                    Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.FLOAT_GLIDE -> {
                val q1 = startMs + safeDur / 3
                val q2 = startMs + (safeDur * 2) / 3
                listOf(
                    Keyframe(UUID.randomUUID().toString(), startMs, translateX = 0f, translateY = 0f, scale = 1.0f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q1, translateX = 0.035f, translateY = -0.025f, scale = 1.05f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), q2, translateX = -0.035f, translateY = 0.02f, scale = 1.03f, curve = KeyframeCurve.EASE_IN_OUT),
                    Keyframe(UUID.randomUUID().toString(), endMs, translateX = 0f, translateY = 0f, scale = 1.0f, curve = KeyframeCurve.LINEAR)
                )
            }

            AnimationPresetType.CRASH_ZOOM -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 2.6f, opacity = 0.15f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )

            AnimationPresetType.MINI_ZOOM_OUT -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, scale = 1.18f, opacity = 0.7f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.LINEAR)
            )

            AnimationPresetType.TILT_ZOOM_IN -> listOf(
                Keyframe(UUID.randomUUID().toString(), startMs, rotationDeg = -14f, scale = 0.65f, opacity = 0.0f, curve = KeyframeCurve.EASE_OUT),
                Keyframe(UUID.randomUUID().toString(), endMs, rotationDeg = 0f, scale = 1.0f, opacity = 1.0f, curve = KeyframeCurve.OVERSHOOT)
            )
        }

        return KeyframeTrack(keyframes).sorted()
    }
}
