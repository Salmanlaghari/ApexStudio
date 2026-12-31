package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay

/**
 * Deterministic "Animation Assist" for text overlays: fixed rules
 * only, no generative AI. It (a) fits intro/outro durations to the
 * text segment so the animation never swallows the readable hold,
 * (b) suggests one sensible intro/outro pair for the overlay's
 * style category and length, and (c) builds the ephemeral preview
 * overlay the canvas renders while the user is choosing — the
 * project itself is untouched until Apply.
 *
 * Preview = export parity: the preview overlay is sampled by the
 * exact same [TextAnimEngine.compute] the export bake uses, at a
 * synthetic phase inside one intro → hold → outro cycle (see
 * [previewOverlayAt]).
 */
object TextAnimationAssist {

    /** One candidate animation set (what the preview shows / Apply writes). */
    data class Candidate(
        val introType: String,
        val outroType: String,
        val introDurationMs: Long,
        val outroDurationMs: Long,
        val staggerMode: String = "WHOLE",
        val staggerAmount: Float = 0.6f,
        /** Manual per-text strength 0..1 (0 = static), persisted with the project. */
        val intensity: Float = 1f,
        /** Manual per-text travel direction where the preset supports it, persisted with the project. */
        val direction: String? = null
    ) {
        fun clamped(): Candidate = copy(
            introDurationMs = introDurationMs.coerceIn(MIN_INTRO_MS, MAX_INTRO_MS),
            outroDurationMs = outroDurationMs.coerceIn(MIN_OUTRO_MS, MAX_OUTRO_MS),
            staggerMode = staggerMode.uppercase().takeIf { it in setOf("WHOLE", "WORD", "CHAR") } ?: "WHOLE",
            staggerAmount = staggerAmount.coerceIn(0f, 1f),
            intensity = intensity.coerceIn(0f, 1f)
        )

        val isLoop: Boolean get() = isLoopIntro(introType)
    }

    /** A suggestion plus the honest, rule-based reason for it. */
    data class Suggestion(val candidate: Candidate, val reason: String)

    const val MIN_INTRO_MS = 200L
    const val MAX_INTRO_MS = 2_500L
    const val MIN_OUTRO_MS = 150L
    const val MAX_OUTRO_MS = 2_500L

    /** Readable hold kept between intro end and outro start in a preview cycle. */
    const val HOLD_MS = 700L

    /** Blank beat at the end of a preview cycle so the loop restart reads clearly. */
    const val GAP_MS = 350L

    fun isLoopIntro(type: String): Boolean =
        TextAnimEngine.normalizeIntro(type) in setOf("PULSE", "BOUNCE")

    fun candidateOf(overlay: TextOverlay): Candidate = Candidate(
        introType = TextAnimEngine.normalizeIntro(overlay.animationType),
        outroType = TextAnimEngine.normalizeOutro(overlay.outroAnimationType),
        introDurationMs = overlay.animationDurationMs,
        outroDurationMs = overlay.outroAnimationDurationMs,
        staggerMode = overlay.staggerMode,
        staggerAmount = overlay.staggerAmount,
        intensity = overlay.animationIntensity,
        direction = overlay.animationDirection
    ).clamped()

    /**
     * Length of the window the animation must fit inside: the
     * overlay's own start/end when finite, else [fallbackMs]
     * (clip/timeline length supplied by the caller).
     */
    fun segmentMs(overlay: TextOverlay, fallbackMs: Long): Long {
        val own = if (overlay.endMs != Long.MAX_VALUE && overlay.endMs > overlay.startMs) {
            overlay.endMs - overlay.startMs
        } else {
            0L
        }
        return (if (own > 0L) own else fallbackMs).coerceAtLeast(1L)
    }

    /**
     * Fits [candidate]'s durations to a segment of [segmentMs].
     * Contract: whenever the segment can hold them, the intro/outro
     * spans together take at most 70% of the segment (the rest
     * stays readable) and each side keeps its slider minimum. The
     * one exception is a segment too short for the combined
     * minimums themselves (the engine floors intro/outro at
     * 200/150ms, so no smaller span exists): both sides drop to
     * their minimums — the fastest possible — rather than
     * pretending a hold remains. A "NONE" side is left alone, and
     * a loop intro has no span (it runs the whole window; its
     * duration only sets the period), so only the outro counts
     * against the budget and loop speed is never rescaled. Pure
     * scaling — types never change.
     */
    fun fitToSegment(candidate: Candidate, segmentMs: Long): Candidate {
        val c = candidate.clamped()
        val segment = segmentMs.coerceAtLeast(1L)
        val budget = segment * 7L / 10L
        val introWanted = if (c.introType == "NONE" || c.isLoop) 0L else c.introDurationMs
        val outroWanted = if (c.outroType == "NONE") 0L else c.outroDurationMs
        val wanted = introWanted + outroWanted
        if (wanted <= budget) return c
        val minimums = (if (introWanted > 0L) MIN_INTRO_MS else 0L) +
            (if (outroWanted > 0L) MIN_OUTRO_MS else 0L)
        if (budget <= minimums) {
            return c.copy(
                introDurationMs = if (introWanted > 0L) MIN_INTRO_MS else c.introDurationMs,
                outroDurationMs = if (outroWanted > 0L) MIN_OUTRO_MS else c.outroDurationMs
            )
        }
        // Scale proportionally, but a side clamped up to its
        // minimum takes that much of the budget and the other side
        // absorbs the remainder — the total never exceeds budget
        // (budget > minimums is guaranteed by the branch above).
        val scale = budget.toFloat() / wanted.toFloat()
        var introMs = if (introWanted == 0L) 0L
            else (introWanted * scale).toLong().coerceAtLeast(MIN_INTRO_MS)
        var outroMs = if (outroWanted == 0L) 0L
            else (outroWanted * scale).toLong().coerceAtLeast(MIN_OUTRO_MS)
        if (introMs + outroMs > budget) {
            val excess = introMs + outroMs - budget
            val outroRoom = (outroMs - MIN_OUTRO_MS).coerceAtLeast(0L)
            val outroCut = minOf(excess, outroRoom)
            outroMs -= outroCut
            introMs -= (excess - outroCut)
        }
        return c.copy(
            introDurationMs = if (introWanted == 0L) c.introDurationMs else introMs,
            outroDurationMs = if (outroWanted == 0L) c.outroDurationMs else outroMs
        )
    }

    /**
     * One fixed-rule suggestion for [overlay] on a segment of
     * [segmentMs]. Rules, in order: captions/long text stay calm,
     * very short segments get a quick fade, then the style category
     * (from the applied preset id) picks the pair. Durations are
     * fitted to the segment before returning.
     */
    fun suggest(overlay: TextOverlay, segmentMs: Long): Suggestion {
        val preset = overlay.presetId.orEmpty().lowercase()
        val textLength = overlay.text.trim().length
        val (intro, outro, reason) = when {
            preset == "caption_auto" || overlay.captionStyleId != null ->
                Triple("FADE_IN", "FADE_OUT", "Captions read best with a calm fade")
            textLength > 60 ->
                Triple("FADE_IN", "FADE_OUT", "Long text stays readable with a gentle fade")
            segmentMs < 1_500L ->
                Triple("FADE_IN", "FADE_OUT", "Short segment — a quick fade leaves the most reading time")
            preset.containsAny("neon", "cyber", "gaming", "electric") ->
                Triple("POP_SPRING", "SHRINK", "Neon/gaming styles suit a springy pop")
            preset.containsAny("luxury", "gold", "cinematic", "elegant") ->
                Triple("BLUR_IN", "BLUR_OUT", "Luxury/cinematic styles suit a soft blur reveal")
            preset.containsAny("comic", "pop", "fun", "kids") ->
                Triple("BOUNCE", "FADE_OUT", "Comic styles suit a playful bounce loop")
            preset.containsAny("broadcast", "news", "lower_third", "lower-third") ->
                Triple("SLIDE_LEFT", "SLIDE_LEFT_OUT", "Broadcast titles slide in and out sideways")
            preset.containsAny("minimal", "clean", "simple") ->
                Triple("SLIDE_UP", "SLIDE_DOWN", "Minimal styles suit a quiet rise and sink")
            overlay.text.trimStart().startsWith("\"") || overlay.text.trimStart().startsWith("“") ->
                Triple("TYPEWRITER", "FADE_OUT", "Quotes read well typed out letter by letter")
            textLength <= 18 ->
                Triple("POP_SPRING", "FADE_OUT", "Short titles can afford a springy entrance")
            else ->
                Triple("SLIDE_UP", "FADE_OUT", "A rising entrance works for most titles")
        }
        // Base durations scale gently with the segment, then fit.
        val baseIntro = (segmentMs / 4L).coerceIn(400L, 1_000L)
        val baseOutro = (segmentMs / 5L).coerceIn(300L, 800L)
        val fitted = fitToSegment(
            Candidate(intro, outro, baseIntro, baseOutro), segmentMs
        )
        return Suggestion(fitted, reason)
    }

    private fun String.containsAny(vararg needles: String): Boolean =
        needles.any { contains(it) }

    /**
     * One full preview cycle: intro, readable hold, outro, blank
     * gap. Loop intros show at least two loop periods (the intro
     * duration slider sets the loop period — see TextAnimEngine)
     * before the outro plays.
     */
    fun cycleMs(candidate: Candidate): Long {
        val c = candidate.clamped()
        val introSpan = when {
            c.introType == "NONE" -> 0L
            c.isLoop -> (loopPeriodMs(c) * 2L).coerceAtLeast(1_200L)
            else -> c.introDurationMs
        }
        val outroSpan = if (c.outroType == "NONE") 0L else c.outroDurationMs
        return introSpan + HOLD_MS + outroSpan + GAP_MS
    }

    /**
     * Inverse of [loopPeriodMs]: the intro duration that yields
     * [periodMs], so the Animations-tab slider can control the
     * loop period directly (what the label says is what moves).
     */
    fun introDurationForLoopPeriod(candidate: Candidate, periodMs: Long): Long =
        when (TextAnimEngine.normalizeIntro(candidate.introType)) {
            "PULSE" -> (periodMs * 2L / 3L).coerceIn(MIN_INTRO_MS, MAX_INTRO_MS)
            "BOUNCE" -> (periodMs * 8L / 9L).coerceIn(MIN_INTRO_MS, MAX_INTRO_MS)
            else -> periodMs.coerceIn(MIN_INTRO_MS, MAX_INTRO_MS)
        }

    /** Loop period the engine derives from the intro duration slider. */
    fun loopPeriodMs(candidate: Candidate): Long =
        when (TextAnimEngine.normalizeIntro(candidate.introType)) {
            // 800ms (the long-standing default duration) maps to the
            // historical fixed periods: PULSE 1200ms, BOUNCE 900ms.
            "PULSE" -> candidate.introDurationMs.coerceAtLeast(MIN_INTRO_MS) * 3L / 2L
            "BOUNCE" -> candidate.introDurationMs.coerceAtLeast(MIN_INTRO_MS) * 9L / 8L
            else -> candidate.introDurationMs
        }

    /**
     * The overlay copy the canvas renders for one preview frame.
     *
     * The renderer samples the overlay at the real playhead
     * ([anchorTimeMs], clip-output time) and hides it outside its
     * start/end window, so the copy's window is shifted to put the
     * playhead exactly [phaseMs] into the preview cycle. Sampling
     * this copy at [anchorTimeMs] therefore equals sampling a plain
     * candidate overlay at [phaseMs] — the same [TextAnimEngine]
     * math export bakes, looping on the actual text over the video
     * regardless of where the playhead sits. Position, style,
     * keyframes and caption identity are the overlay's own.
     */
    fun previewOverlayAt(
        overlay: TextOverlay,
        candidate: Candidate,
        phaseMs: Long,
        anchorTimeMs: Long
    ): TextOverlay {
        val c = candidate.clamped()
        val cycle = cycleMs(c)
        val phase = ((phaseMs % cycle) + cycle) % cycle
        val windowStart = anchorTimeMs - phase
        // No synthesized outro: preview must sample exactly what
        // Apply writes (preview = export parity). With outro NONE
        // the gap is a visible rest beat, then the intro restarts —
        // the loop point reads as a restart, not a promised fade.
        return overlay.copy(
            startMs = windowStart,
            endMs = windowStart + cycle,
            rangeEndExclusive = true,
            animationType = c.introType,
            animationDurationMs = c.introDurationMs,
            outroAnimationType = c.outroType,
            outroAnimationDurationMs = c.outroDurationMs,
            staggerMode = c.staggerMode,
            staggerAmount = c.staggerAmount,
            animationIntensity = c.intensity,
            animationDirection = c.direction,
            animationWindowStartMs = windowStart,
            animationWindowEndMs = windowStart + cycle - GAP_MS
        )
    }

    /** Applies a candidate to an overlay copy (the Apply write). */
    fun appliedTo(overlay: TextOverlay, candidate: Candidate): TextOverlay {
        val c = candidate.clamped()
        return overlay.copy(
            animationType = c.introType,
            animationDurationMs = c.introDurationMs,
            outroAnimationType = c.outroType,
            outroAnimationDurationMs = c.outroDurationMs,
            staggerMode = c.staggerMode,
            staggerAmount = c.staggerAmount,
            // Manual per-text options, persisted with the project.
            animationIntensity = c.intensity,
            animationDirection = c.direction
        )
    }
}
