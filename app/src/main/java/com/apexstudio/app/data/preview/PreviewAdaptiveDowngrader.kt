package com.apexstudio.app.data.preview

/**
 * Adaptive preview downgrader (gap report §3).
 *
 * Counts dropped frames over a sliding 2-second window. More than
 * [DROP_THRESHOLD] dropped frames inside the window steps the preview
 * down one tier and then holds for [HOLD_MS] before any further step,
 * so quality degrades predictably instead of oscillating.
 *
 * There is deliberately NO step-up here: recovery happens when the
 * caller calls [reset] because the base inputs changed (effects ended,
 * thermal cleared, a different clip/track layout was selected). That
 * keeps the state machine latch-like and predictable.
 *
 * Pure Kotlin with an injected clock — fully JVM-testable. All public
 * entry points are synchronized: the dropped-frame callback arrives on
 * a Media3 analytics thread while the UI reads [currentTier] on main.
 */
class PreviewAdaptiveDowngrader(
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) {
    companion object {
        const val WINDOW_MS = 2_000L
        const val DROP_THRESHOLD = 3
        const val HOLD_MS = 10_000L
    }

    /** Number of downgrade steps currently latched (0 = none). */
    private var steps: Int = 0
    private var holdUntilMs: Long = 0L
    private val window = ArrayDeque<Pair<Long, Int>>()

    /** Steps are relative to whatever the base tier is at resolve time. */
    val downgradeSteps: Int
        @Synchronized get() = steps

    /**
     * Feed a dropped-frame delta (as reported by Media3
     * `AnalyticsListener.onDroppedVideoFrames`). Returns true when a
     * downgrade step was applied. Steps are relative: the caller adds
     * them to the current base tier (floored at TIER_360), so a step
     * always means "one tier below whatever is playing now".
     */
    @Synchronized
    fun onDroppedFrames(count: Int, currentTierOrdinal: Int): Boolean {
        if (count <= 0) return false
        val now = nowMs()
        window.addLast(now to count)
        prune(now)
        if (now < holdUntilMs) return false
        if (currentTierOrdinal >= PreviewTier.TIER_360.ordinal) return false
        val droppedInWindow = window.sumOf { it.second }
        if (droppedInWindow <= DROP_THRESHOLD) return false
        steps++
        holdUntilMs = now + HOLD_MS
        window.clear()
        return true
    }

    /** Clear the latch and the window (base inputs changed). */
    @Synchronized
    fun reset() {
        steps = 0
        holdUntilMs = 0L
        window.clear()
    }

    private fun prune(now: Long) {
        while (window.isNotEmpty() && now - window.first().first > WINDOW_MS) {
            window.removeFirst()
        }
    }
}
