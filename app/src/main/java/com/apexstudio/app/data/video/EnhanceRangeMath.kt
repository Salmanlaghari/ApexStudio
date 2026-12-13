package com.apexstudio.app.data.video

object EnhanceRangeMath {

    data class Range(val startMs: Long, val endMs: Long) {
        val durationMs: Long
            get() = (endMs - startMs).coerceAtLeast(0L)
    }

    fun effectiveRange(
        sourceDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        maxDurationMs: Long = 300_000L
    ): Range {
        if (sourceDurationMs <= 0L) return Range(0L, 0L)

        var startMs = trimStartMs.coerceIn(0L, sourceDurationMs)
        var endMs = trimEndMs.coerceIn(0L, sourceDurationMs)

        if (endMs <= startMs) {
            startMs = 0L
            endMs = sourceDurationMs
        }

        if (maxDurationMs > 0L && endMs - startMs > maxDurationMs) {
            endMs = startMs + maxDurationMs
        }

        if (endMs <= startMs) {
            endMs = (startMs + 1L).coerceAtMost(sourceDurationMs)
            if (endMs <= startMs) {
                startMs = 0L
                endMs = sourceDurationMs
            }
        }

        return Range(startMs, endMs)
    }

    fun outputFps(sourceFps: Int, maxFps: Int = 30): Int {
        val cap = maxFps.coerceAtLeast(1)
        if (sourceFps <= 0) return cap
        return sourceFps.coerceIn(1, cap)
    }

    fun shouldKeepFrame(ptsUs: Long, nextKeepPtsUs: Long): Boolean =
        ptsUs >= nextKeepPtsUs

    fun nextKeepPtsUs(keptPtsUs: Long, outputFps: Int): Long {
        val fps = if (outputFps <= 0) 30 else outputFps
        return keptPtsUs + 1_000_000L / fps
    }

    fun plainPlanNote(
        sourceDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        sourceFps: Int
    ): String {
        if (sourceDurationMs <= 0L) return "Ready to enhance."

        val clampedStartMs = trimStartMs.coerceIn(0L, sourceDurationMs)
        val clampedEndMs = trimEndMs.coerceIn(0L, sourceDurationMs)
        val hasValidTrim = clampedEndMs > clampedStartMs
        val isTrimShorterThanSource = hasValidTrim &&
            (clampedStartMs > 0L || clampedEndMs < sourceDurationMs)
        val cappedDurationMs = if (hasValidTrim) {
            clampedEndMs - clampedStartMs
        } else {
            sourceDurationMs
        }
        val isCapped = cappedDurationMs > 300_000L
        val keptEffectiveEndMs = if (hasValidTrim) clampedEndMs else sourceDurationMs

        val sentences = mutableListOf<String>()

        if (isTrimShorterThanSource) {
            sentences.add(
                "Only the kept part will be enhanced " +
                    "(${formatDurationMs(clampedStartMs)} to ${formatDurationMs(keptEffectiveEndMs)})."
            )
        }

        if (isCapped) {
            val effective = effectiveRange(
                sourceDurationMs = sourceDurationMs,
                trimStartMs = trimStartMs,
                trimEndMs = trimEndMs
            )
            sentences.add(
                "Only the first 5 minutes of the kept part will be enhanced " +
                    "(${formatDurationMs(effective.startMs)} to ${formatDurationMs(effective.endMs)})."
            )
        }

        if (sourceFps > 30) {
            sentences.add("It will be processed at 30 fps.")
        }

        return if (sentences.isEmpty()) {
            "Ready to enhance."
        } else {
            sentences.joinToString(" ")
        }
    }

    private fun formatDurationMs(durationMs: Long): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }
}
