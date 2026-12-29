package com.apexstudio.app.data.animation

import com.apexstudio.app.domain.model.ClipAnimationSettings
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import java.util.UUID

/** Panel category for a fixed clip-animation preset (CapCut-style). */
enum class ClipAnimationCategory(val label: String) {
    IN("In"),
    OUT("Out"),
    COMBO("Combo")
}

/**
 * One tile in the Animation panel grid.
 *
 * [id] is what gets persisted in [ClipAnimationSettings]: an
 * [AnimationPresetType.name] for In/Out entries, a stable snake_case id
 * for Combo entries. [artType] drives the tile's canvas pictogram.
 */
data class ClipAnimationEntry(
    val id: String,
    val label: String,
    val category: ClipAnimationCategory,
    val artType: AnimationPresetType
)

/**
 * Fixed, deterministic clip-animation catalogue (Wave 4C + Expanded Pack).
 *
 * In/Out entries reuse the existing [AnimationPresetType] entrances —
 * Out entries store the *source entrance* id and are materialised with
 * [AnimationPresetMode.OUT], whose reversal logic turns any entrance
 * into its matching exit, so the Out grid is as rich as the In grid
 * with no new preset math. Combo entries pair an entrance at the clip
 * head with an exit at the clip tail, or tile a loop preset across
 * the whole clip.
 *
 * Everything here is a pure function of the stored settings and the
 * clip's timeline edges: the render path ([KeyframeAnimationEffect])
 * samples these sub-tracks per frame, so preview and export can never
 * diverge, and trim/move/speed edits re-anchor the windows for free.
 */
object ClipAnimationPresets {

    // Combo ids (stable — persisted in project files, never rename).
    const val COMBO_ZOOM_FADE = "zoom_fade"
    const val COMBO_SLIDE_FADE = "slide_fade"
    const val COMBO_POP_FADE = "pop_fade"
    const val COMBO_SPIN_ZOOM = "spin_zoom"
    const val COMBO_PULSE_LOOP = "pulse_loop"
    const val COMBO_SHAKE_LOOP = "shake_loop"
    const val COMBO_SWING = "swing_combo"
    const val COMBO_TILT_ZOOM = "tilt_zoom_combo"
    const val COMBO_BOUNCE_LEFT = "bounce_slide_left"
    const val COMBO_BOUNCE_RIGHT = "bounce_slide_right"
    const val COMBO_CRASH_ZOOM = "crash_zoom_combo"
    const val COMBO_UNFOLD = "unfold_combo"
    const val COMBO_ROCK_VERTICAL_LOOP = "rock_vertical_loop"
    const val COMBO_PENDULUM_LOOP = "pendulum_loop"
    const val COMBO_HEARTBEAT_LOOP = "heartbeat_loop"
    const val COMBO_FLOAT_GLIDE_LOOP = "float_glide_loop"

    private fun inEntry(type: AnimationPresetType, label: String) =
        ClipAnimationEntry(type.name, label, ClipAnimationCategory.IN, type)

    private fun outEntry(type: AnimationPresetType, label: String) =
        ClipAnimationEntry(type.name, label, ClipAnimationCategory.OUT, type)

    val inEntries: List<ClipAnimationEntry> = listOf(
        inEntry(AnimationPresetType.ZOOM_IN, "Zoom In"),
        inEntry(AnimationPresetType.FADE_IN, "Fade In"),
        inEntry(AnimationPresetType.SLIDE_LEFT, "Slide Left"),
        inEntry(AnimationPresetType.SLIDE_RIGHT, "Slide Right"),
        inEntry(AnimationPresetType.SLIDE_UP, "Slide Up"),
        inEntry(AnimationPresetType.SLIDE_DOWN, "Slide Down"),
        inEntry(AnimationPresetType.POP_FADE_IN, "Pop In"),
        inEntry(AnimationPresetType.SPRING_IN, "Spring In"),
        inEntry(AnimationPresetType.BLUR_IN, "Blur In"),
        inEntry(AnimationPresetType.SPIN_ZOOM_IN, "Spin Zoom"),
        inEntry(AnimationPresetType.ZOOM_FADE_IN, "Zoom Fade"),
        inEntry(AnimationPresetType.MINI_ZOOM_OUT, "Mini Zoom"),
        inEntry(AnimationPresetType.CRASH_ZOOM, "Crash Zoom"),
        inEntry(AnimationPresetType.DROP_IN, "Drop In"),
        inEntry(AnimationPresetType.SWING_IN, "Swing In"),
        inEntry(AnimationPresetType.UNFOLD, "Unfold"),
        inEntry(AnimationPresetType.WHIP_LEFT, "Whip Left"),
        inEntry(AnimationPresetType.WHIP_RIGHT, "Whip Right"),
        inEntry(AnimationPresetType.SLIDE_BOUNCE_LEFT, "Bounce Left"),
        inEntry(AnimationPresetType.SLIDE_BOUNCE_RIGHT, "Bounce Right"),
        inEntry(AnimationPresetType.ROTATE, "Rotate In"),
        inEntry(AnimationPresetType.BOUNCE, "Bounce In"),
        inEntry(AnimationPresetType.POP, "Pop"),
        inEntry(AnimationPresetType.SPIN, "Spin In"),
        inEntry(AnimationPresetType.TILT_ZOOM_IN, "Tilt Zoom")
    )

    val outEntries: List<ClipAnimationEntry> = listOf(
        outEntry(AnimationPresetType.ZOOM_IN, "Zoom Out"),
        outEntry(AnimationPresetType.FADE_IN, "Fade Out"),
        outEntry(AnimationPresetType.SLIDE_LEFT, "Slide Right"),
        outEntry(AnimationPresetType.SLIDE_RIGHT, "Slide Left"),
        outEntry(AnimationPresetType.SLIDE_UP, "Slide Down"),
        outEntry(AnimationPresetType.SLIDE_DOWN, "Slide Up"),
        outEntry(AnimationPresetType.POP_FADE_IN, "Pop Out"),
        outEntry(AnimationPresetType.SPRING_IN, "Spring Out"),
        outEntry(AnimationPresetType.BLUR_IN, "Blur Out"),
        outEntry(AnimationPresetType.SPIN_ZOOM_IN, "Spin Zoom"),
        outEntry(AnimationPresetType.ZOOM_FADE_IN, "Zoom Fade"),
        outEntry(AnimationPresetType.MINI_ZOOM_OUT, "Mini Zoom"),
        outEntry(AnimationPresetType.CRASH_ZOOM, "Crash Out"),
        outEntry(AnimationPresetType.DROP_IN, "Rise Out"),
        outEntry(AnimationPresetType.SWING_IN, "Swing Out"),
        outEntry(AnimationPresetType.UNFOLD, "Fold Out"),
        outEntry(AnimationPresetType.WHIP_LEFT, "Whip Right"),
        outEntry(AnimationPresetType.WHIP_RIGHT, "Whip Left"),
        outEntry(AnimationPresetType.SLIDE_BOUNCE_LEFT, "Bounce Out ←"),
        outEntry(AnimationPresetType.SLIDE_BOUNCE_RIGHT, "Bounce Out →"),
        outEntry(AnimationPresetType.ROTATE, "Rotate Out"),
        outEntry(AnimationPresetType.SPIN, "Spin Out"),
        outEntry(AnimationPresetType.TILT_ZOOM_IN, "Tilt Out")
    )

    val comboEntries: List<ClipAnimationEntry> = listOf(
        ClipAnimationEntry(COMBO_ZOOM_FADE, "Zoom Fade", ClipAnimationCategory.COMBO, AnimationPresetType.ZOOM_FADE_IN),
        ClipAnimationEntry(COMBO_SLIDE_FADE, "Slide Fade", ClipAnimationCategory.COMBO, AnimationPresetType.SLIDE_FADE_UP),
        ClipAnimationEntry(COMBO_POP_FADE, "Pop Fade", ClipAnimationCategory.COMBO, AnimationPresetType.POP_FADE_IN),
        ClipAnimationEntry(COMBO_SPIN_ZOOM, "Spin Zoom", ClipAnimationCategory.COMBO, AnimationPresetType.SPIN_ZOOM_IN),
        ClipAnimationEntry(COMBO_SWING, "Swing", ClipAnimationCategory.COMBO, AnimationPresetType.SWING_IN),
        ClipAnimationEntry(COMBO_TILT_ZOOM, "Tilt Zoom", ClipAnimationCategory.COMBO, AnimationPresetType.TILT_ZOOM_IN),
        ClipAnimationEntry(COMBO_BOUNCE_LEFT, "Bounce Left", ClipAnimationCategory.COMBO, AnimationPresetType.SLIDE_BOUNCE_LEFT),
        ClipAnimationEntry(COMBO_BOUNCE_RIGHT, "Bounce Right", ClipAnimationCategory.COMBO, AnimationPresetType.SLIDE_BOUNCE_RIGHT),
        ClipAnimationEntry(COMBO_CRASH_ZOOM, "Crash Zoom", ClipAnimationCategory.COMBO, AnimationPresetType.CRASH_ZOOM),
        ClipAnimationEntry(COMBO_UNFOLD, "Unfold", ClipAnimationCategory.COMBO, AnimationPresetType.UNFOLD),
        ClipAnimationEntry(COMBO_PULSE_LOOP, "Pulse", ClipAnimationCategory.COMBO, AnimationPresetType.PULSE),
        ClipAnimationEntry(COMBO_HEARTBEAT_LOOP, "Heartbeat", ClipAnimationCategory.COMBO, AnimationPresetType.HEARTBEAT),
        ClipAnimationEntry(COMBO_SHAKE_LOOP, "Shake", ClipAnimationCategory.COMBO, AnimationPresetType.SHAKE),
        ClipAnimationEntry(COMBO_PENDULUM_LOOP, "Pendulum", ClipAnimationCategory.COMBO, AnimationPresetType.PENDULUM),
        ClipAnimationEntry(COMBO_ROCK_VERTICAL_LOOP, "Float", ClipAnimationCategory.COMBO, AnimationPresetType.ROCK_VERTICAL),
        ClipAnimationEntry(COMBO_FLOAT_GLIDE_LOOP, "Drift", ClipAnimationCategory.COMBO, AnimationPresetType.FLOAT_GLIDE)
    )

    fun entriesFor(category: ClipAnimationCategory): List<ClipAnimationEntry> = when (category) {
        ClipAnimationCategory.IN -> inEntries
        ClipAnimationCategory.OUT -> outEntries
        ClipAnimationCategory.COMBO -> comboEntries
    }

    /** Combo id -> the entrance type used for both its head and tail sub-tracks. */
    private val comboPairTypes = mapOf(
        COMBO_ZOOM_FADE to AnimationPresetType.ZOOM_FADE_IN,
        COMBO_SLIDE_FADE to AnimationPresetType.SLIDE_FADE_UP,
        COMBO_POP_FADE to AnimationPresetType.POP_FADE_IN,
        COMBO_SPIN_ZOOM to AnimationPresetType.SPIN_ZOOM_IN,
        COMBO_SWING to AnimationPresetType.SWING_IN,
        COMBO_TILT_ZOOM to AnimationPresetType.TILT_ZOOM_IN,
        COMBO_BOUNCE_LEFT to AnimationPresetType.SLIDE_BOUNCE_LEFT,
        COMBO_BOUNCE_RIGHT to AnimationPresetType.SLIDE_BOUNCE_RIGHT,
        COMBO_CRASH_ZOOM to AnimationPresetType.CRASH_ZOOM,
        COMBO_UNFOLD to AnimationPresetType.UNFOLD
    )

    private val comboLoopTypes = mapOf(
        COMBO_PULSE_LOOP to AnimationPresetType.PULSE,
        COMBO_SHAKE_LOOP to AnimationPresetType.SHAKE,
        COMBO_HEARTBEAT_LOOP to AnimationPresetType.HEARTBEAT,
        COMBO_PENDULUM_LOOP to AnimationPresetType.PENDULUM,
        COMBO_ROCK_VERTICAL_LOOP to AnimationPresetType.ROCK_VERTICAL,
        COMBO_FLOAT_GLIDE_LOOP to AnimationPresetType.FLOAT_GLIDE
    )

    /**
     * Materialise [settings] into windowed sub-tracks for a clip placed
     * at [clipStartMs]..[clipEndMs] (project-global ms).
     *
     * Each returned pair is a track plus the inclusive window in which
     * it may be sampled. [KeyframeTrack.interpolateAt] clamps to its
     * endpoints outside its keyframe range, so callers MUST only sample
     * a sub-track inside its window — outside, the preset contributes
     * identity (nothing). Unknown/corrupt ids yield no sub-track:
     * rendering must never crash on a bad persisted string.
     */
    fun createSubTracks(
        settings: ClipAnimationSettings,
        clipStartMs: Long,
        clipEndMs: Long
    ): List<Pair<KeyframeTrack, LongRange>> {
        val clipLength = (clipEndMs - clipStartMs).coerceAtLeast(0L)
        if (clipLength == 0L || !settings.hasAnyPreset) return emptyList()
        // Single-preset invariant (see ClipAnimationSettings.normalized):
        // persisted data may carry several slots; only the
        // highest-priority one (In > Out > Combo) materialises.
        val settings = settings.normalized()
        val duration = settings.durationMs
            .coerceIn(AnimationPresetOptions.MIN_DURATION_MS, AnimationPresetOptions.MAX_DURATION_MS)
        val intensity = settings.intensity
            .coerceIn(AnimationPresetOptions.MIN_INTENSITY, AnimationPresetOptions.MAX_INTENSITY)

        settings.inPreset?.let { id ->
            val type = presetTypeOrNull(id) ?: return@let
            val dur = minOf(duration, clipLength)
            val track = AnimationPresetOptions.createTrack(
                type, AnimationPresetMode.IN, dur, intensity, startMs = clipStartMs
            )
            return listOf(track to (clipStartMs..clipStartMs + dur))
        }
        settings.outPreset?.let { id ->
            val type = presetTypeOrNull(id) ?: return@let
            val dur = minOf(duration, clipLength)
            val track = AnimationPresetOptions.createTrack(
                type, AnimationPresetMode.OUT, dur, intensity, startMs = clipEndMs - dur
            )
            return listOf(track to (clipEndMs - dur..clipEndMs))
        }
        settings.comboPreset?.let { id ->
            comboPairTypes[id]?.let { type ->
                // Head and tail windows never overlap: each is capped
                // at half the clip, and on a clip shorter than the
                // minimum duration they simply meet in the middle.
                val dur = minOf(duration, clipLength / 2).coerceAtLeast(1L)
                val head = AnimationPresetOptions.createTrack(
                    type, AnimationPresetMode.IN, dur, intensity, startMs = clipStartMs
                )
                val tail = AnimationPresetOptions.createTrack(
                    type, AnimationPresetMode.OUT, dur, intensity, startMs = clipEndMs - dur
                )
                return listOf(
                    head to (clipStartMs..clipStartMs + dur),
                    tail to (clipEndMs - dur..clipEndMs)
                )
            }
            comboLoopTypes[id]?.let { type ->
                val track = tileLoopTrack(type, duration, intensity, clipStartMs, clipEndMs)
                return listOf(track to (clipStartMs..clipEndMs))
            }
        }
        return emptyList()
    }

    /**
     * Tile a cyclic preset's keyframes across the whole clip. Cycles
     * are [cycleMs] long (the user's chosen duration); the final frame
     * of the clip is pinned to an explicit identity keyframe so the
     * loop ends clean instead of freezing mid-pose.
     */
    private fun tileLoopTrack(
        type: AnimationPresetType,
        cycleMs: Long,
        intensity: Float,
        clipStartMs: Long,
        clipEndMs: Long
    ): KeyframeTrack {
        val clipLength = clipEndMs - clipStartMs
        val cycle = AnimationPresets.createTrack(type, startMs = 0L, durationMs = cycleMs)
            .keyframes
        if (cycle.isEmpty()) return KeyframeTrack()
        val frames = buildList {
            var cycleStart = 0L
            while (cycleStart < clipLength) {
                cycle.forEachIndexed { index, frame ->
                    // Skip seam duplicates: the previous cycle already
                    // ends on the pose this cycle starts from.
                    if (cycleStart > 0L && index == 0) return@forEachIndexed
                    val at = cycleStart + frame.timeMs
                    if (at < clipLength) {
                        add(
                            frame.copy(
                                id = UUID.randomUUID().toString(),
                                timeMs = clipStartMs + at
                            ).scaledByIntensity(intensity)
                        )
                    }
                }
                cycleStart += cycleMs
            }
            // Pin the exact end of the clip to identity.
            add(
                Keyframe(
                    id = UUID.randomUUID().toString(),
                    timeMs = clipEndMs,
                    curve = com.apexstudio.app.domain.model.KeyframeCurve.LINEAR
                )
            )
        }
        return KeyframeTrack(frames).sorted()
    }

    /** Same amplitude scaling AnimationPresetOptions applies to its tracks. */
    private fun Keyframe.scaledByIntensity(value: Float): Keyframe = copy(
        translateX = translateX * value,
        translateY = translateY * value,
        scale = 1f + (scale - 1f) * value,
        rotationDeg = rotationDeg * value,
        opacity = (1f + (opacity - 1f) * value).coerceIn(0f, 1f),
        effectIntensity = effectIntensity,
        filterIntensity = filterIntensity,
        volume = 1f + (volume - 1f) * value
    )

    private fun presetTypeOrNull(id: String): AnimationPresetType? =
        runCatching { AnimationPresetType.valueOf(id) }.getOrNull()
}
