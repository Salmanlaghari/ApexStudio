package com.apexstudio.app.domain.model.timeline

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

/** Direction of a beat-synchronised zoom pulse. */
enum class BeatZoomDirection { ZOOM_IN, ZOOM_OUT }

/**
 * Generates smooth zoom-in / zoom-out scale keyframes aligned to the project's
 * beat grid. Real detected beats ([markersMs]) win; with no analysis the grid
 * falls back to the project BPM so the feature still works offline. Both the
 * clip and the text overlay paths reuse the same generated keyframes, so
 * preview and export interpolate the same values.
 */
object BeatSyncZoom {
    const val DEFAULT_ZOOM_IN = 1.12f
    const val DEFAULT_ZOOM_OUT = 0.88f
    private const val MIN_SCALE = 0.1f
    private const val MAX_SCALE = 4f
    private const val MAX_PULSES = 120

    /** Project-time beat positions inside [rangeStartMs]..[rangeEndMs]. */
    fun beatTimes(
        markersMs: List<Long>,
        bpm: Int,
        rangeStartMs: Long,
        rangeEndMs: Long
    ): List<Long> {
        val start = rangeStartMs.coerceAtLeast(0L)
        val end = rangeEndMs.coerceAtLeast(start)
        if (end <= start) return listOf(start)
        val detected = markersMs.asSequence()
            .filter { it in start..end }
            .distinct()
            .sorted()
            .toList()
        if (detected.size >= 2) return detected
        val safeBpm = bpm.coerceIn(30, 300)
        val step = 60_000.0 / safeBpm.toDouble()
        val first = ceil(start / step).toLong()
        val last = floor(end / step).toLong()
        if (last < first) return listOf(start)
        val grid = (first..last).asSequence()
            .map { (it.toDouble() * step).roundToLong() }
            .filter { it in start..end }
            .distinct()
            .toList()
        return grid.ifEmpty { listOf(start) }
    }

    /** Safe target scale for [direction]: zooms in above 1x, zooms out below 1x. */
    fun amountFor(direction: BeatZoomDirection, amount: Float? = null): Float {
        val fallback = if (direction == BeatZoomDirection.ZOOM_IN) DEFAULT_ZOOM_IN else DEFAULT_ZOOM_OUT
        val safe = amount?.takeIf { it.isFinite() && it > 0f } ?: fallback
        return safe.coerceIn(MIN_SCALE, MAX_SCALE)
    }

    /**
     * Build smooth scale keys over [rangeStartMs]..[rangeEndMs]: every beat
     * hits the target zoom (in or out) and eases back to 1x before the next
     * beat. The first and last keys keep the clip's 1x baseline so the pulse
     * never starts or ends on a jump.
     */
    fun scaleKeyframes(
        rangeStartMs: Long,
        rangeEndMs: Long,
        beatsMs: List<Long>,
        direction: BeatZoomDirection,
        amount: Float? = null,
        curve: Curve = Curve.SMOOTH
    ): List<Keyframe<Float>> {
        val start = rangeStartMs.coerceAtLeast(0L)
        val end = rangeEndMs.coerceAtLeast(start)
        if (end <= start) return emptyList()
        val target = amountFor(direction, amount)
        val beats = beatsMs.filter { it in start..end }.distinct().sorted()
        if (beats.isEmpty()) return emptyList()
        val stride = ((beats.size + MAX_PULSES - 1) / MAX_PULSES).coerceAtLeast(1)
        val selected = beats.filterIndexed { index, _ -> index % stride == 0 }
        val keys = ArrayList<Keyframe<Float>>()
        fun add(timeMs: Long, scale: Float) {
            val t = timeMs.coerceIn(start, end)
            if (keys.isNotEmpty() && keys.last().timeMs == t) {
                keys[keys.lastIndex] = Keyframe(t, scale, curve)
            } else {
                keys.add(Keyframe(t, scale, curve))
            }
        }
        if (selected.first() > start) add(start, 1f)
        selected.forEachIndexed { index, beat ->
            val nextBeat = selected.getOrNull(index + 1) ?: end
            val interval = (nextBeat - beat).coerceAtLeast(1L)
            val settle = beat + (interval * 0.6f).toLong()
            add(beat, target)
            if (settle > beat && settle < end) add(settle, 1f)
        }
        if (keys.isEmpty()) add(start, target)
        if (keys.last().value != 1f && keys.last().timeMs < end) add(end, 1f)
        return keys.sortedBy(Keyframe<Float>::timeMs)
    }
}
