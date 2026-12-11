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
        val outroDurationMs: Long
    ) {
        fun clamped(): Candidate = copy(
            introDurationMs = introDurationMs.coerceIn(MIN_INTRO_MS, MAX_INTRO_MS),
            outroDurationMs = outroDurationMs.coerceIn(MIN_OUTRO_MS, MAX_OUTRO_MS)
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
        outroDurationMs = overlay.outroAnimationDurationMs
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
     * Fits [candidate]'s durations to a segment of [segmentMs]:
     * the intro/outro spans together may take at most 70% of the
     * segment (the rest stays readable), each side keeps its slider
     * minimum, and a "NONE" side is left alone. A loop intro has no
     * span — it runs the whole window and its duration only sets
     * the period — so only the outro counts against the budget and
     * the loop speed is never rescaled. Segments shorter than the
     * combined minimums cannot fit at all; both sides drop to their
     * minimums (the fastest the engine allows) instead of
     * pretending a hold remains. Pure scaling — types never change.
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
        val scale = budget.toFloat() / wanted.toFloat()
        return c.copy(
            introDurationMs = if (introWanted == 0L) c.introDurationMs
                else (introWanted * scale).toLong().coerceIn(MIN_INTRO_MS, MAX_INTRO_MS),
            outroDurationMs = if (outroWanted == 0L) c.outroDurationMs
                else (outroWanted * scale).toLong().coerceIn(MIN_OUTRO_MS, MAX_OUTRO_MS)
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
        // With no outro the text would stay fully visible through
        // the blank gap and snap back at the loop restart, so the
        // preview (only the preview) fades it out across the gap.
        val gapFade = c.outroType == "NONE"
        return overlay.copy(
            startMs = windowStart,
            endMs = windowStart + cycle,
            rangeEndExclusive = true,
            animationType = c.introType,
            animationDurationMs = c.introDurationMs,
            outroAnimationType = if (gapFade) "FADE_OUT" else c.outroType,
            outroAnimationDurationMs = if (gapFade) GAP_MS else c.outroDurationMs,
            animationWindowStartMs = windowStart,
            animationWindowEndMs = windowStart + cycle - if (gapFade) 0L else GAP_MS
        )
    }

    /** Applies a candidate to an overlay copy (the Apply write). */
    fun appliedTo(overlay: TextOverlay, candidate: Candidate): TextOverlay {
        val c = candidate.clamped()
        return overlay.copy(
            animationType = c.introType,
            animationDurationMs = c.introDurationMs,
            outroAnimationType = c.outroType,
            outroAnimationDurationMs = c.outroDurationMs
        )
    }
}
