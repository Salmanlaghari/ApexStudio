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
 * Fixed, deterministic clip-animation catalogue (Wave 4C).
 *
 * In/Out entries reuse the existing [AnimationPresetType] entrances —
 * Out entries store the *source entrance* id and are materialised with
 * [AnimationPresetMode.OUT], whose reversal logic turns any entrance
 * into its matching exit, so the Out grid is as rich as the In grid
 * with no new preset math. Combo entries pair an entrance at the clip
 * head with an exit at the clip tail, or tile a loop preset (Pulse /
 * Shake) across the whole clip.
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
        inEntry(AnimationPresetType.POP_FADE_IN, "Pop In"),
        inEntry(AnimationPresetType.SPRING_IN, "Spring In"),
        inEntry(AnimationPresetType.BLUR_IN, "Blur In"),
        inEntry(AnimationPresetType.SPIN_ZOOM_IN, "Spin Zoom In")
    )

    val outEntries: List<ClipAnimationEntry> = listOf(
        outEntry(AnimationPresetType.ZOOM_IN, "Zoom Out"),
        outEntry(AnimationPresetType.FADE_IN, "Fade Out"),
        outEntry(AnimationPresetType.SLIDE_LEFT, "Slide Right"),
        outEntry(AnimationPresetType.SLIDE_RIGHT, "Slide Left"),
        outEntry(AnimationPresetType.SLIDE_UP, "Slide Down"),
        outEntry(AnimationPresetType.POP_FADE_IN, "Pop Out"),
        outEntry(AnimationPresetType.SPRING_IN, "Spring Out"),
        outEntry(AnimationPresetType.BLUR_IN, "Blur Out"),
        outEntry(AnimationPresetType.SPIN_ZOOM_IN, "Spin Zoom Out")
    )

    val comboEntries: List<ClipAnimationEntry> = listOf(
        ClipAnimationEntry(COMBO_ZOOM_FADE, "Zoom Fade", ClipAnimationCategory.COMBO, AnimationPresetType.ZOOM_FADE_IN),
        ClipAnimationEntry(COMBO_SLIDE_FADE, "Slide Fade", ClipAnimationCategory.COMBO, AnimationPresetType.SLIDE_FADE_UP),
        ClipAnimationEntry(COMBO_POP_FADE, "Pop Fade", ClipAnimationCategory.COMBO, AnimationPresetType.POP_FADE_IN),
        ClipAnimationEntry(COMBO_SPIN_ZOOM, "Spin Zoom", ClipAnimationCategory.COMBO, AnimationPresetType.SPIN_ZOOM_IN),
        ClipAnimationEntry(COMBO_PULSE_LOOP, "Pulse", ClipAnimationCategory.COMBO, AnimationPresetType.PULSE),
        ClipAnimationEntry(COMBO_SHAKE_LOOP, "Shake", ClipAnimationCategory.COMBO, AnimationPresetType.SHAKE)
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
        COMBO_SPIN_ZOOM to AnimationPresetType.SPIN_ZOOM_IN
    )

    private val comboLoopTypes = mapOf(
        COMBO_PULSE_LOOP to AnimationPresetType.PULSE,
        COMBO_SHAKE_LOOP to AnimationPresetType.SHAKE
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
