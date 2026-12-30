package com.apexstudio.app.data.audio

import com.apexstudio.app.ai.audio.AudioIntelligence

/** User-chosen sensitivity preset for dead-pause detection. Higher = more cuts. */
enum class AutoEditSensitivity(val label: String, val thresholdDb: Float, val minPauseMs: Long) {
    LOW("Low", -52f, 750L),
    MEDIUM("Medium", -45f, 450L),
    HIGH("High", -38f, 250L)
}

/** Manual controls: threshold dB, minimum pause length, kept audio around cuts, merge gap. */
data class AutoEditSilenceSettings(
    val sensitivity: AutoEditSensitivity = AutoEditSensitivity.MEDIUM,
    val thresholdDb: Float? = null,
    val minPauseMs: Long? = null,
    val edgeKeepMs: Long = 80L,
    val mergeGapMs: Long = 140L,
    val minKeptMs: Long = 120L
) {
    val effectiveThresholdDb: Float get() = thresholdDb ?: sensitivity.thresholdDb
    val effectiveMinPauseMs: Long get() = minPauseMs ?: sensitivity.minPauseMs
}

/** One dead-pause cut suggestion, relative to the analysed clip output start. */
data class AutoEditSilenceCut(val startMs: Long, val endMs: Long) {
    val durationMs: Long get() = endMs - startMs
}

/**
 * Pure silence-cut suggestion planner for AI Auto Edit.
 *
 * Reuses [AudioIntelligence.findSilence] (the existing silence/non-silent
 * interval analysis) and turns its active intervals into dead-pause cut
 * suggestions inside [windowStartMs]..[windowEndMs]. Suggestions shorter
 * than the minimum pause are dropped, pauses separated by a tiny sound blip
 * are merged, and a clip that is entirely silence returns no cuts (never a
 * cut that deletes the whole clip).
 */
object AutoEditSilencePlanner {
    fun plan(
        pcm: FloatArray,
        sampleRateHz: Int,
        windowStartMs: Long,
        windowEndMs: Long,
        settings: AutoEditSilenceSettings = AutoEditSilenceSettings()
    ): List<AutoEditSilenceCut> {
        if (pcm.isEmpty() || sampleRateHz <= 0) return emptyList()
        val windowStart = windowStartMs.coerceAtLeast(0L)
        val windowEnd = windowEndMs.coerceAtLeast(windowStart)
        if (windowEnd <= windowStart) return emptyList()

        val minPauseMs = settings.effectiveMinPauseMs.coerceAtLeast(1L)
        val edgeKeepMs = settings.edgeKeepMs.coerceAtLeast(0L)
        val mergeGapMs = settings.mergeGapMs.coerceAtLeast(0L)
        val thresholdDb = settings.effectiveThresholdDb
            .takeIf { it.isFinite() }
            ?.coerceIn(-80f, -5f)
            ?: AutoEditSensitivity.MEDIUM.thresholdDb

        val rate = sampleRateHz.toLong()
        val startSample = (windowStart * rate / 1_000L).coerceIn(0L, pcm.size.toLong())
        val endSample = (windowEnd * rate / 1_000L).coerceIn(startSample, pcm.size.toLong())
        if (endSample <= startSample) return emptyList()

        // Existing silence analysis: returns active (non-silent) intervals with padding.
        val active = AudioIntelligence.findSilence(
            pcm = pcm,
            sampleRateHz = sampleRateHz,
            thresholdDb = thresholdDb,
            minSilenceMs = minPauseMs,
            paddingMs = edgeKeepMs
        )

        fun relativeMs(sample: Long): Long = ((sample - startSample) * 1_000L / rate)

        val gaps = ArrayList<AutoEditSilenceCut>()
        var cursor = startSample
        for (interval in active.sortedBy { it.startSample }) {
            val s = interval.startSample.toLong().coerceIn(startSample, endSample)
            val e = interval.endSampleExclusive.toLong().coerceIn(startSample, endSample)
            if (e <= cursor) continue
            if (s > cursor) gaps += AutoEditSilenceCut(relativeMs(cursor), relativeMs(s))
            cursor = maxOf(cursor, e)
        }
        if (cursor < endSample) gaps += AutoEditSilenceCut(relativeMs(cursor), relativeMs(endSample))

        // Merge pauses separated by a short sound blip (click / breath / noise).
        val merged = ArrayList<AutoEditSilenceCut>()
        for (gap in gaps) {
            val last = merged.lastOrNull()
            if (last != null && gap.startMs - last.endMs <= mergeGapMs) {
                merged[merged.lastIndex] = AutoEditSilenceCut(last.startMs, gap.endMs)
            } else {
                merged += gap
            }
        }

        val windowDurationMs = endSample - startSample to rate
        val totalDurationMs = (windowDurationMs.first * 1_000L) / windowDurationMs.second
        val filtered = merged.filter { cut ->
            cut.durationMs >= minPauseMs && cut.startMs >= 0L && cut.endMs <= totalDurationMs + 1L && cut.endMs > cut.startMs
        }
        // Never suggest cuts that would remove the whole clip (or leave almost nothing).
        val removedMs = filtered.sumOf { it.durationMs }
        if (totalDurationMs - removedMs < settings.minKeptMs.coerceAtLeast(1L)) return emptyList()
        return filtered
    }
}
