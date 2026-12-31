package com.apexstudio.app.data.video

enum class EnhanceRangeMode { TRIM, FULL }

/**
 * User choices for enhancement. Every field changes real processing:
 * [rangeMode] picks the kept trim vs the full source, [fpsCap] caps the
 * output/kept frame rate, [output4k] widens the ESPCN process box (and the
 * output/bitrate caps) toward 4K instead of HD, [scale] is the upscale
 * factor (3 = bundled ESPCN AI model; 2 / 4 = client-side scaler fallback)
 * and [addAsNew] keeps the original asset untouched by writing a new clip.
 */
data class EnhanceOptions(
    val rangeMode: EnhanceRangeMode = EnhanceRangeMode.TRIM,
    val fpsCap: Int = 30,
    val output4k: Boolean = false,
    /** Upscale factor: 2, 3 (ESPCN AI) or 4. Default 3 = bundled AI model. */
    val scale: Int = 3,
    /** When true the original clip is left untouched and a new enhanced clip is added. Default true. */
    val addAsNew: Boolean = true
) {
    fun normalized(): EnhanceOptions = copy(
        fpsCap = if (fpsCap == 60) 60 else 30,
        scale = when (scale) { 2 -> 2; 4 -> 4; else -> 3 },
        addAsNew = addAsNew
    )

    /** Human scale label used by the UI. */
    fun scaleLabel(): String = when (scale) {
        2 -> "2× (client-side)"
        3 -> "3× (AI model)"
        4 -> "4× (client-side)"
        else -> "3× (AI model)"
    }

    /** True when the bundled ESPCN AI model does the work (3× only). */
    fun isAiModel(): Boolean = scale == 3
}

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

    /** FULL ignores the trim (0..source, capped at [maxMs]); TRIM is [effectiveRange]. */
    fun chosenRange(
        sourceDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        options: EnhanceOptions = EnhanceOptions(),
        maxMs: Long = 300_000L
    ): Range {
        if (sourceDurationMs <= 0L) return Range(0L, 0L)
        return if (options.normalized().rangeMode == EnhanceRangeMode.FULL) {
            val endMs = if (maxMs > 0L) minOf(sourceDurationMs, maxMs) else sourceDurationMs
            Range(0L, endMs.coerceAtLeast(1L).coerceAtMost(sourceDurationMs))
        } else {
            effectiveRange(sourceDurationMs, trimStartMs, trimEndMs, maxMs)
        }
    }

    /**
     * Estimated seconds remaining from elapsed time and fractional progress.
     * Null when progress is 0 (or done) or no time has elapsed yet — there is
     * not enough signal for an honest ETA.
     */
    fun etaSeconds(elapsedMs: Long, progress01: Float): Long? {
        if (elapsedMs <= 0L || progress01 <= 0f || progress01 >= 1f) return null
        val totalMs = elapsedMs.toDouble() / progress01.toDouble()
        val remainingMs = totalMs - elapsedMs.toDouble()
        if (remainingMs <= 0.0) return 0L
        return (remainingMs / 1000.0).let { kotlin.math.ceil(it).toLong() }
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

    /** Plan note for an explicit [EnhanceOptions] choice: range, fps cap, and HD/4K output. */
    fun plainPlanNote(
        sourceDurationMs: Long,
        trimStartMs: Long,
        trimEndMs: Long,
        sourceFps: Int,
        options: EnhanceOptions
    ): String {
        if (sourceDurationMs <= 0L) return "Ready to enhance."
        val opts = options.normalized()
        val range = chosenRange(sourceDurationMs, trimStartMs, trimEndMs, opts)
        val sentences = mutableListOf<String>()

        if (opts.rangeMode == EnhanceRangeMode.FULL) {
            sentences.add(
                "The full video will be enhanced " +
                    "(${formatDurationMs(range.startMs)} to ${formatDurationMs(range.endMs)})."
            )
        } else if (range.startMs > 0L || range.endMs < sourceDurationMs) {
            sentences.add(
                "Only the kept part will be enhanced " +
                    "(${formatDurationMs(range.startMs)} to ${formatDurationMs(range.endMs)})."
            )
        }

        if (range.durationMs >= 300_000L && (opts.rangeMode == EnhanceRangeMode.FULL ||
                trimEndMs - trimStartMs > 300_000L || sourceDurationMs > 300_000L)) {
            // Capped by chosenRange at 5 minutes when the chosen span was longer.
            val chosenSpan = if (opts.rangeMode == EnhanceRangeMode.FULL) sourceDurationMs
                else (trimEndMs - trimStartMs).coerceAtLeast(0L)
            if (chosenSpan > 300_000L) {
                sentences.add(
                    "Only the first 5 minutes will be enhanced " +
                        "(${formatDurationMs(range.startMs)} to ${formatDurationMs(range.endMs)})."
                )
            }
        }

        sentences.add(
            if (sourceFps > opts.fpsCap) "It will be processed at ${opts.fpsCap} fps."
            else "It will be processed at up to ${opts.fpsCap} fps."
        )
        sentences.add(
            if (opts.output4k) "Output will be 4K."
            else "Output will be HD."
        )
        sentences.add("${opts.scaleLabel()} upscale.")

        return sentences.joinToString(" ")
    }

    private fun formatDurationMs(durationMs: Long): String {
        val safeMs = durationMs.coerceAtLeast(0L)
        val totalSeconds = safeMs / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return "%d:%02d".format(minutes, seconds)
    }
}
