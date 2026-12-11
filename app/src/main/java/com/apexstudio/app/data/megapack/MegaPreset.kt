package com.apexstudio.app.data.megapack

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeTrack
import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Mega Pack preset schema (Beyond-Nova Phase 1).
 *
 * One serialisable preset that can carry, in any combination:
 * - TRANSFORM KEYFRAMES (position / scale / rotation / opacity) — the
 *   piece the old per-type preset systems lacked. Keyframes are stored
 *   RELATIVE to the preset's own timeline (0..[durationMs]) and are
 *   re-based onto a clip when applied, then evaluated by the exact same
 *   [KeyframeTrack] engine as hand-placed keyframes, so preview and
 *   export render identically by construction.
 * - A colour grade as adjustment DELTAS (same semantics and field
 *   scales as `PackLoader.AdjustPreset`: contrast/saturation are deltas
 *   around a 1.0 baseline, warmth/tint are unit deltas).
 * - A workspace FX id (an existing `FxPreset`) plus its intensity.
 * - A filter-animation template id (existing `FilterAnimationTemplate`)
 *   that animates the clip's filter intensity with real keyframes.
 * - A transition id (existing `TransitionLibrary`) + duration, applied
 *   to the boundary after the selected clip.
 * - A text-style id (existing `TextStyleGallery`) for TEXTS presets.
 * - A crop/frame preset id (existing `VideoCropPreset`) for FRAMES.
 *
 * The schema is the on-disk format of `.apexpreset` files (Phase 2):
 * unknown fields are ignored by the lenient import parser and every
 * field has a default, so old files keep loading as the schema grows.
 * All shipped content is ORIGINAL to ApexStudio — names, values and
 * keyframe patterns are authored here, never copied from other apps.
 */
enum class MegaCategory(val label: String) {
    SHAKES("Shakes"),
    TRANSITIONS("Transitions"),
    EFFECTS("Effects"),
    CCS("CCs"),
    TEXTS("Texts"),
    FRAMES("Frames")
}

/** One transform keyframe on the preset's own relative timeline. */
@Serializable
data class MegaKeyframe(
    val timeMs: Long,
    val translateX: Float = 0f,
    val translateY: Float = 0f,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    /** [KeyframeCurve] name; unknown names fall back to LINEAR. */
    val curve: String = "LINEAR"
) {
    fun toDomain(atMs: Long): Keyframe = Keyframe(
        // Fresh random IDs, matching AnimationPresets' own convention:
        // every apply builds a brand-new track, undo is snapshot-based
        // (not ID-based), and deterministic IDs could collide across
        // clips/tracks when the same preset is applied more than once.
        id = UUID.randomUUID().toString(),
        timeMs = atMs,
        translateX = translateX,
        translateY = translateY,
        scale = scale,
        rotationDeg = rotationDeg,
        opacity = opacity,
        curve = runCatching { KeyframeCurve.valueOf(curve) }.getOrDefault(KeyframeCurve.LINEAR)
    )
}

/** Colour-grade deltas; identical semantics to `PackLoader.AdjustPreset`. */
@Serializable
data class MegaGrade(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val warmth: Float = 0f,
    val tint: Float = 0f,
    // AE CC glossy-grade extras (default 0 = old files unchanged).
    val clarity: Float = 0f,
    val sharpness: Float = 0f,
    val vignette: Float = 0f,
    val vibrance: Float = 0f,
    val blacks: Float = 0f
)

@Serializable
data class MegaPreset(
    val id: String,
    val name: String,
    val category: MegaCategory,
    val description: String = "",
    /** Plain-language sub-group inside a category (CC pack groups
     *  like "Warm & Golden"); empty for ungrouped presets. */
    val group: String = "",
    /** Length of the preset's own timeline; transform keyframes span it. */
    val durationMs: Long = 900L,
    val keyframes: List<MegaKeyframe> = emptyList(),
    val grade: MegaGrade? = null,
    val fxId: String? = null,
    val fxIntensity: Float = 0.85f,
    val filterAnimationId: String? = null,
    val transitionId: String? = null,
    val transitionDurationMs: Long = 500L,
    val textStyleId: String? = null,
    val framePresetId: String? = null,
    /** True for presets that arrived via `.apexpreset` import. */
    val isUserImported: Boolean = false
) {
    val hasTransformKeyframes: Boolean get() = keyframes.isNotEmpty()

    /**
     * Copy with the colour grade scaled by [factor] (0 = no look,
     * 1 = full look) — the CC intensity slider. Non-grade payloads
     * are untouched.
     */
    fun scaledGrade(factor: Float): MegaPreset {
        val g = grade ?: return this
        val f = factor.coerceIn(0f, 1f)
        return copy(
            grade = MegaGrade(
                brightness = g.brightness * f, contrast = g.contrast * f,
                saturation = g.saturation * f, highlights = g.highlights * f,
                shadows = g.shadows * f, warmth = g.warmth * f, tint = g.tint * f,
                clarity = g.clarity * f, sharpness = g.sharpness * f,
                vignette = g.vignette * f, vibrance = g.vibrance * f,
                blacks = g.blacks * f
            )
        )
    }

    /**
     * Re-base the preset's relative keyframes onto a clip starting at
     * [startMs] (project time), scaled so the preset spans exactly
     * [spanMs]. Returns a sorted track ready to store on a clip — the
     * same shape `AnimationPresets.createTrack` produces.
     */
    fun toKeyframeTrack(startMs: Long, spanMs: Long): KeyframeTrack {
        val span = spanMs.coerceAtLeast(1L)
        val base = durationMs.coerceAtLeast(1L)
        val keys = keyframes.map { k ->
            // Defensive clamp: imported .apexpreset files are untrusted,
            // so out-of-range times are pulled into the span rather than
            // corrupting the track. Shipped presets are test-validated
            // to stay within [0, durationMs].
            val rel = (k.timeMs.coerceIn(0L, base).toDouble() / base * span).toLong()
            k.toDomain(startMs + rel)
        }
        return KeyframeTrack(keys).sorted()
    }
}

/** Envelope written to / read from `.apexpreset` files (Phase 2). */
@Serializable
data class ApexPresetFile(
    val format: String = FORMAT,
    val version: Int = 1,
    val presets: List<MegaPreset> = emptyList()
) {
    companion object { const val FORMAT = "apexpreset" }
}
