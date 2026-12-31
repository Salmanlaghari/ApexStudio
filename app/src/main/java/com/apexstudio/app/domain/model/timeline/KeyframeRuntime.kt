package com.apexstudio.app.domain.model.timeline

import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.KeyframeTrack
import kotlin.math.abs

/**
 * Keyframe Fix Pack v1.1, adapted to ApexStudio's real models.
 *
 * The pack assumed a `timeline.model` / `clip.tracks` / `RenderGraph`
 * structure that does not exist in this repo: keyframes already live on
 * [KeyframeTrack] (legacy project model) mirrored into the typed timeline,
 * the panel already exists, and preview + export already sample through
 * `KeyframeAnimationEffect` every frame. What was actually missing/broken:
 *
 * 1. BOUNCE / ELASTIC curves fell into the typed-timeline branch, whose
 *    [Curve] only has LINEAR/SMOOTH/EASE_IN/EASE_OUT, so those two curves
 *    silently rendered as smooth. [trackRequiresLegacyCurvePath] is now the
 *    single decision used by the render effect (preview AND export).
 * 2. Diamond drag applied each gesture event's delta to the ORIGINAL
 *    keyframe time (stale capture), so the diamond never accumulated.
 *    [dragTargetMs] accumulates from the gesture start.
 * 3. Diamond drag had no magnetic snap and no undo entry.
 *    [snapCandidates]/[snapMs] + a drag-start undo snapshot fix both.
 *
 * Storage stays project-absolute (existing schema, serializer and both
 * render clocks depend on it); clip-local semantics are preserved by
 * shifting keys with the clip on move ([shiftTrack], wired in
 * `moveVideoClipsWithKeyframes`). [migrateAbsoluteToClipLocal] /
 * [migrateClipLocalToAbsolute] convert between the two spaces for
 * importers; the caller carries the coordinate-space flag, which is what
 * makes migration idempotent.
 */

/** The 8 CapCut-style curve presets, mapped onto the real [KeyframeCurve]. */
enum class KeyframeCurvePreset(val label: String, val curve: KeyframeCurve) {
    LINEAR("Linear", KeyframeCurve.LINEAR),
    EASE_IN("Ease In", KeyframeCurve.EASE_IN),
    EASE_OUT("Ease Out", KeyframeCurve.EASE_OUT),
    EASE_IN_OUT("Ease In Out", KeyframeCurve.EASE_IN_OUT),
    SMOOTH_BEZIER("Smooth (Bezier)", KeyframeCurve.BEZIER),
    SPRING("Spring", KeyframeCurve.SPRING),
    BOUNCE("Bounce", KeyframeCurve.BOUNCE),
    HOLD("Hold", KeyframeCurve.HOLD)
}

/**
 * Plain-language manual easing/speed presets shared by preview, export, and UI.
 * Every preset maps directly to a real [KeyframeCurve] (and Bezier handles where
 * applicable) evaluated by [com.apexstudio.app.domain.model.KeyframeCurveMath].
 */
enum class KeyframeSpeedPreset(
    val label: String,
    val curve: KeyframeCurve,
    val cp1X: Float? = null,
    val cp1Y: Float? = null,
    val cp2X: Float? = null,
    val cp2Y: Float? = null
) {
    SLOW("Slow", KeyframeCurve.BEZIER, 0.80f, 0.0f, 0.90f, 0.40f),
    NORMAL("Normal", KeyframeCurve.LINEAR),
    FAST("Fast", KeyframeCurve.BEZIER, 0.10f, 0.90f, 0.20f, 1.0f),
    SMOOTH("Smooth", KeyframeCurve.BEZIER, 0.42f, 0.0f, 0.58f, 1.0f),
    BOUNCE("Bounce", KeyframeCurve.BOUNCE);

    /** Apply this preset to [keyframe] so preview and export use the exact same curve. */
    fun applyTo(keyframe: Keyframe): Keyframe = keyframe.copy(
        curve = curve,
        bezierCp1X = cp1X,
        bezierCp1Y = cp1Y,
        bezierCp2X = cp2X,
        bezierCp2Y = cp2Y
    )

    /** True when [keyframe] currently uses this preset's exact curve and handles. */
    fun matches(keyframe: Keyframe): Boolean {
        if (keyframe.curve != curve) return false
        if (curve != KeyframeCurve.BEZIER) return true
        return abs((keyframe.bezierCp1X ?: Float.NaN) - (cp1X ?: Float.NaN)) < 0.001f &&
            abs((keyframe.bezierCp1Y ?: Float.NaN) - (cp1Y ?: Float.NaN)) < 0.001f &&
            abs((keyframe.bezierCp2X ?: Float.NaN) - (cp2X ?: Float.NaN)) < 0.001f &&
            abs((keyframe.bezierCp2Y ?: Float.NaN) - (cp2Y ?: Float.NaN)) < 0.001f
    }
}

object KeyframeRuntime {

    /**
     * True when [curve] cannot be represented by the typed timeline's
     * 4-value [Curve] and must be sampled from the legacy [KeyframeTrack]
     * (which carries the exact curve + Bezier controls). BOUNCE and
     * ELASTIC were missing from this decision before — that is the bug
     * this pack fixes.
     */
    fun requiresLegacyCurvePath(curve: KeyframeCurve): Boolean = when (curve) {
        KeyframeCurve.LINEAR,
        KeyframeCurve.EASE_IN,
        KeyframeCurve.EASE_OUT -> false
        KeyframeCurve.EASE_IN_OUT,
        KeyframeCurve.BEZIER,
        KeyframeCurve.HOLD,
        KeyframeCurve.SPRING,
        KeyframeCurve.OVERSHOOT,
        KeyframeCurve.BOUNCE,
        KeyframeCurve.ELASTIC,
        KeyframeCurve.CUBE_IN,
        KeyframeCurve.CUBE_OUT,
        KeyframeCurve.CUBE_IN_OUT -> true
    }

    fun trackRequiresLegacyCurvePath(track: KeyframeTrack): Boolean =
        track.keyframes.any { requiresLegacyCurvePath(it.curve) }

    // ------------------------------------------------------------------ time

    /** Absolute project time -> clip-local time (never negative). */
    fun toClipLocalMs(absoluteMs: Long, clipStartMs: Long): Long =
        (absoluteMs - clipStartMs.coerceAtLeast(0L)).coerceAtLeast(0L)

    /** Clip-local time -> absolute project time (overflow-safe). */
    fun toAbsoluteMs(localMs: Long, clipStartMs: Long): Long {
        val local = localMs.coerceAtLeast(0L)
        val start = clipStartMs.coerceAtLeast(0L)
        return if (start > Long.MAX_VALUE - local) Long.MAX_VALUE else start + local
    }

    /**
     * Convert an absolute-time track to clip-local. Idempotent: pass
     * [alreadyClipLocal] = true once converted (the caller owns the
     * coordinate-space marker) and the track is returned unchanged.
     */
    fun migrateAbsoluteToClipLocal(
        track: KeyframeTrack,
        clipStartMs: Long,
        alreadyClipLocal: Boolean
    ): KeyframeTrack {
        if (alreadyClipLocal || clipStartMs <= 0L) return track.sorted()
        return KeyframeTrack(
            track.keyframes.map { it.copy(timeMs = toClipLocalMs(it.timeMs, clipStartMs)) }
        ).sorted()
    }

    fun migrateClipLocalToAbsolute(track: KeyframeTrack, clipStartMs: Long): KeyframeTrack {
        if (clipStartMs <= 0L) return track.sorted()
        return KeyframeTrack(
            track.keyframes.map { it.copy(timeMs = toAbsoluteMs(it.timeMs, clipStartMs)) }
        ).sorted()
    }

    /** Shift every key by [deltaMs] — clip move keeps each key's clip-local offset. */
    fun shiftTrack(track: KeyframeTrack, deltaMs: Long): KeyframeTrack {
        if (deltaMs == 0L) return track.sorted()
        return KeyframeTrack(
            track.keyframes.map { kf ->
                val t = when {
                    deltaMs > 0L ->
                        if (kf.timeMs > Long.MAX_VALUE - deltaMs) Long.MAX_VALUE
                        else kf.timeMs + deltaMs
                    kf.timeMs < -deltaMs -> 0L
                    else -> kf.timeMs + deltaMs
                }
                kf.copy(timeMs = t.coerceAtLeast(0L))
            }
        ).sorted()
    }

    // ------------------------------------------------------------------ snap

    /**
     * Magnetic snap targets: playhead and clip bounds only. Other
     * diamonds are deliberately NOT targets: dropping a key exactly on
     * another key's time deletes that key in the shared track and leaves
     * the legacy mirror stale (Kilo #524).
     */
    fun snapCandidates(
        track: KeyframeTrack,
        playheadMs: Long,
        clipStartMs: Long,
        clipEndMs: Long,
        excludeKeyframeId: String? = null
    ): List<Long> {
        val start = clipStartMs.coerceAtLeast(0L)
        val end = clipEndMs.coerceAtLeast(start)
        return sortedSetOf(start, end, playheadMs.coerceIn(start, end)).toList()
    }

    /** Nearest candidate within [thresholdMs], else [candidateMs] unchanged. */
    fun snapMs(candidateMs: Long, candidates: List<Long>, thresholdMs: Long): Long {
        val candidate = candidateMs.coerceAtLeast(0L)
        if (thresholdMs <= 0L) return candidate
        var best = candidate
        var bestDelta = Long.MAX_VALUE
        for (c in candidates) {
            val delta = abs(c.coerceAtLeast(0L) - candidate)
            if (delta <= thresholdMs && delta < bestDelta) {
                best = c.coerceAtLeast(0L)
                bestDelta = delta
            }
        }
        return best
    }

    // ------------------------------------------------------------- frame step

    fun frameDurationMs(fps: Int): Long = if (fps <= 0) 16L else (1000L / fps).coerceAtLeast(1L)

    fun stepFrames(timeMs: Long, fps: Int, frames: Int): Long =
        (timeMs + frameDurationMs(fps) * frames).coerceAtLeast(0L)

    fun snapToFrame(timeMs: Long, fps: Int): Long {
        val duration = frameDurationMs(fps)
        val t = timeMs.coerceAtLeast(0L)
        val remainder = t % duration
        return if (remainder * 2L >= duration) t - remainder + duration else t - remainder
    }

    // --------------------------------------------------------------- auto-key

    enum class AutoKeyDecision { MANUAL_FIRST, UPDATE_NEAR, INSERT_NEW }

    /**
     * CapCut auto-key rule: the first keyframe is manual; after that a
     * value change within [windowMs] of an existing key updates it, and a
     * change elsewhere inserts a new key at the playhead.
     */
    fun autoKeyDecision(
        track: KeyframeTrack,
        timeMs: Long,
        windowMs: Long = 150L
    ): AutoKeyDecision {
        if (track.keyframes.isEmpty()) return AutoKeyDecision.MANUAL_FIRST
        val near = track.keyframes.any { abs(it.timeMs - timeMs) <= windowMs }
        return if (near) AutoKeyDecision.UPDATE_NEAR else AutoKeyDecision.INSERT_NEW
    }

    /** Where an auto-key write lands; null when the first key must be manual. */
    fun autoKeyTargetMs(track: KeyframeTrack, timeMs: Long, windowMs: Long = 150L): Long? =
        when (autoKeyDecision(track, timeMs, windowMs)) {
            AutoKeyDecision.MANUAL_FIRST -> null
            AutoKeyDecision.UPDATE_NEAR ->
                track.keyframes.minByOrNull { abs(it.timeMs - timeMs) }?.timeMs ?: timeMs
            AutoKeyDecision.INSERT_NEW -> timeMs.coerceAtLeast(0L)
        }

    // ------------------------------------------------------------------- drag

    /**
     * Diamond drag target from the TOTAL drag distance since gesture
     * start. (Applying each event's delta to the original time — the old
     * panel code — makes the diamond jump back on every event.)
     */
    fun dragTargetMs(
        startTimeMs: Long,
        totalDragPx: Float,
        rulerWidthPx: Float,
        durationMs: Long
    ): Long {
        val duration = durationMs.coerceAtLeast(0L)
        if (rulerWidthPx <= 0f || !totalDragPx.isFinite()) {
            return startTimeMs.coerceIn(0L, duration)
        }
        val deltaMs = (totalDragPx / rulerWidthPx * duration.toFloat()).toLong()
        return (startTimeMs + deltaMs).coerceIn(0L, duration)
    }

    // ----------------------------------------------------------------- params

    fun withParam(keyframe: Keyframe, param: KeyframeParam, value: Float): Keyframe =
        when (param) {
            KeyframeParam.TRANSLATE_X -> keyframe.copy(translateX = value)
            KeyframeParam.TRANSLATE_Y -> keyframe.copy(translateY = value)
            KeyframeParam.SCALE -> keyframe.copy(scale = value)
            KeyframeParam.ROTATION -> keyframe.copy(rotationDeg = value)
            KeyframeParam.OPACITY -> keyframe.copy(opacity = value)
            KeyframeParam.VOLUME -> keyframe.copy(volume = value)
            KeyframeParam.EFFECT_INTENSITY -> keyframe.copy(effectIntensity = value)
            KeyframeParam.FILTER_INTENSITY -> keyframe.copy(filterIntensity = value)
            KeyframeParam.SATURATION -> keyframe.copy(saturation = value)
        }

    fun paramValue(keyframe: Keyframe, param: KeyframeParam): Float = when (param) {
        KeyframeParam.TRANSLATE_X -> keyframe.translateX
        KeyframeParam.TRANSLATE_Y -> keyframe.translateY
        KeyframeParam.SCALE -> keyframe.scale
        KeyframeParam.ROTATION -> keyframe.rotationDeg
        KeyframeParam.OPACITY -> keyframe.opacity
        KeyframeParam.VOLUME -> keyframe.volume
        KeyframeParam.EFFECT_INTENSITY -> keyframe.effectIntensity
        KeyframeParam.FILTER_INTENSITY -> keyframe.filterIntensity
        KeyframeParam.SATURATION -> keyframe.saturation ?: 1f
    }

    /** TRANSFORM step params for the GLES matrix builder (preview = export). */
    fun transformParams(t: AnimatedTransform): Map<String, Float> = linkedMapOf(
        "x" to t.translateX,
        "y" to t.translateY,
        "scale" to t.scale,
        "rotation" to t.rotationDeg,
        "opacity" to t.opacity,
        "volume" to t.volume,
        "effectIntensity" to t.effectIntensity,
        "filterIntensity" to t.filterIntensity,
        "saturation" to (t.saturation ?: 1f)
    )
}

/** Removes only the opacity key at [timeMs]; every other property key stays. */
fun VideoClip.removeOpacityKeyframeAt(timeMs: Long): VideoClip =
    copy(opacityKeyframes = opacityKeyframes.removeKeyframeAt(timeMs))

/** Clip-local time -> project-absolute time (overflow-safe). */
fun VideoClip.toProjectTimeMs(clipLocalMs: Long): Long =
    KeyframeRuntime.toAbsoluteMs(clipLocalMs, inMs)

/** Project-absolute time -> clip-local time, clamped to the clip window. */
fun VideoClip.toClipLocalMs(projectMs: Long): Long {
    val local = KeyframeRuntime.toClipLocalMs(projectMs, inMs)
    return local.coerceAtMost((outMs - inMs).coerceAtLeast(0L))
}
