package com.apexstudio.app.data.segmentation

/**
 * Pure pacing / sizing rules for the live background-removal preview.
 *
 * Why this exists (device bug, 11 Dec 2026): the preview used to
 * launch a brand-new frame grab + segmentation every 120 ms bucket
 * via `produceState`, cancelling the previous launch. Cancellation
 * cannot stop the blocking work underneath
 * (`MediaMetadataRetriever.getScaledFrameAtTime` with OPTION_CLOSEST
 * decodes from the previous keyframe and routinely takes far longer
 * than 120 ms on a mid-range phone), and `runCatching` swallowed the
 * CancellationException, so the "cancelled" grabs kept running as
 * zombies. Within a second, many retrievers were decoding at once,
 * competing with the preview player for CPU and hardware codec
 * instances: the cutout stopped updating (frozen picture) while the
 * player's audio — cheap to decode — kept playing.
 *
 * The fix has three parts, and the rules for two of them live here
 * so they are JVM-testable:
 * 1. Single-flight, conflated requests (see
 *    BackgroundRemovalMatteOverlay): at most one grab/segment cycle
 *    runs at a time; newer playhead positions replace the pending
 *    request instead of queueing behind it.
 * 2. Adaptive pacing ([paceDelayMs]): after a cycle, wait in
 *    proportion to how long the cycle took, so the matte worker can
 *    never monopolise the CPU/codec the player needs.
 * 3. Cheap frame source while playing: capture the frame the player
 *    is already displaying (TextureView) instead of opening a second
 *    decoder; the retriever remains the paused/fallback path.
 */
object MattePreviewPacer {

    /** Fastest cutout refresh while playing, even if a cycle is instant. */
    const val PLAYING_MIN_PACE_MS = 50L

    /** Longest pause between cycles while playing (slow-device ceiling). */
    const val PLAYING_MAX_PACE_MS = 400L

    /** Longest side of a captured preview frame while playing. */
    const val PLAYING_CAPTURE_MAX_SIDE_PX = 512

    /** Longest side of a retriever grab used as the playing fallback. */
    const val PLAYING_FALLBACK_MAX_SIDE_PX = 480

    /**
     * How long to wait after a finished cycle before starting the
     * next one. Paused work (seek/scrub/settings change) is never
     * paced — the user is waiting for that exact frame. While
     * playing, the wait is half the measured cycle time, clamped:
     * a 40 ms cycle refreshes about every 90 ms (~11 fps cutout), a
     * 200 ms cycle every 300 ms, and a pathological 2 s retriever
     * grab still leaves the player at least 400 ms of clear air
     * between grabs instead of a continuous decoder pile-up.
     */
    fun paceDelayMs(cycleDurationMs: Long, isPlaying: Boolean): Long {
        if (!isPlaying) return 0L
        val proportional = cycleDurationMs.coerceAtLeast(0L) / 2L
        return proportional.coerceIn(PLAYING_MIN_PACE_MS, PLAYING_MAX_PACE_MS)
    }

    /**
     * Size to capture a [viewWidth]x[viewHeight] preview surface at,
     * longest side capped at [maxSidePx], aspect preserved, never
     * upscaled. Null when the surface has no usable size yet.
     */
    fun captureSize(viewWidth: Int, viewHeight: Int, maxSidePx: Int): Pair<Int, Int>? {
        if (viewWidth <= 0 || viewHeight <= 0 || maxSidePx <= 0) return null
        val longest = maxOf(viewWidth, viewHeight)
        if (longest <= maxSidePx) return viewWidth to viewHeight
        val scale = maxSidePx.toFloat() / longest.toFloat()
        val w = (viewWidth * scale).toInt().coerceAtLeast(1)
        val h = (viewHeight * scale).toInt().coerceAtLeast(1)
        return w to h
    }

    /**
     * True when (almost) every sampled pixel is near-black. Used to
     * detect a TextureView capture that returned an empty/black
     * surface (some devices do this before the first frame or after
     * a surface switch) so the caller can fall back to a retriever
     * grab for that cycle instead of publishing a black cutout.
     * Letterbox bars alone never trip this: the picture area would
     * have to be black too. A genuinely black scene also trips it —
     * the cost is one paced retriever grab, not a freeze.
     */
    fun isMostlyBlack(argbPixels: IntArray): Boolean {
        if (argbPixels.isEmpty()) return true
        // Captures are capped at PLAYING_CAPTURE_MAX_SIDE_PX, so the
        // frame is at most ~512x512 and 4096 samples cover it densely
        // (one sample per ~64 pixels worst case) — a real picture
        // area cannot hide between samples.
        val stride = maxOf(1, argbPixels.size / 4096)
        var sampled = 0
        var nearBlack = 0
        var i = 0
        while (i < argbPixels.size) {
            val px = argbPixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            if (r <= NEAR_BLACK && g <= NEAR_BLACK && b <= NEAR_BLACK) nearBlack++
            sampled++
            i += stride
        }
        // >= 99.5% of samples near-black.
        return nearBlack * 200 >= sampled * 199
    }

    private const val NEAR_BLACK = 8
}
