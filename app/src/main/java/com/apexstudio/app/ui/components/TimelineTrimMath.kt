package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.SpeedCurveMath
import kotlin.math.roundToLong

/**
 * Round-2 (TR-6): still-image clips (main-track photos and freeze
 * frames) have a SYNTHETIC duration — there is no source media to run
 * out of, so CapCut lets their edges extend freely. Their span is
 * capped only by this sanity bound (10 minutes), never by the
 * imported default length. Overlay PiP images are NOT included: the
 * clip model does not persist overlay media kind, so an overlay's
 * still-ness cannot be proven here (see PR notes).
 */
internal const val MAX_SYNTHETIC_CLIP_SPAN_MS = 600_000L

// Text/sticker items are not MediaClips (ClipType has no TEXT/STICKER
// value; they are TextOverlay/ProjectSticker models with their own
// range setters). IMAGE clips are synthetic, and so are still-image
// OVERLAY clips (Prince, 11 Dec: an image overlay could not be
// dragged past its 5s import length — its type is OVERLAY, so the
// IMAGE-only check capped it like a video). Video overlays keep the
// hard source-length bound.
private val STILL_IMAGE_EXTENSIONS = setOf(
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff"
)

private fun String.fileExtension(): String =
    substringBefore('?').substringBefore('#')
        .substringAfterLast('/').substringAfterLast('.', "").lowercase()

internal fun MediaClip.hasSyntheticDuration(): Boolean =
    type == ClipType.IMAGE ||
        (type == ClipType.OVERLAY &&
            (name.fileExtension() in STILL_IMAGE_EXTENSIONS ||
                uri.fileExtension() in STILL_IMAGE_EXTENSIONS))

/**
 * Map a horizontal timeline/output-time drag to a source head boundary.
 *
 * The timeline is laid out using a clip's effective (speed-ramped) output
 * duration, so treating pointer milliseconds as source milliseconds makes
 * trim handles drift under a speed curve. Instead, find the source boundary
 * whose newly-normalized curve produces the requested output-duration change.
 * Positive deltas trim more from the head; negative deltas expand it.
 */
internal fun timelineTrimStartForOutputDeltaMs(
    clip: MediaClip,
    outputDeltaMs: Long,
    minimumSpanMs: Long = 100L
): Long {
    val duration = clip.durationMs.coerceAtLeast(0L)
    val end = clip.trimEndMs.coerceIn(0L, maxOf(duration, clip.trimEndMs))
    val minSpan = minimumSpanMs.coerceAtLeast(1L).coerceAtMost(end.coerceAtLeast(1L))
    val maxStart = (end - minSpan).coerceAtLeast(0L)
    // TR-6: a synthetic clip's head may extend BEFORE source 0; the
    // negative start is the extension request and trimClip normalizes
    // it into a longer durationMs/trimEndMs (trimStart stays >= 0 in
    // persisted state). Video heads still stop at source 0.
    val minStart = if (clip.hasSyntheticDuration()) {
        end - MAX_SYNTHETIC_CLIP_SPAN_MS
    } else 0L
    val currentStart = clip.trimStartMs.coerceIn(minStart, maxStart)
    if (outputDeltaMs == 0L) return currentStart
    constantMainSourceDelta(clip, outputDeltaMs)?.let { sourceDelta ->
        return addSaturated(currentStart, sourceDelta).coerceIn(minStart, maxStart)
    }
    val targetDuration = subtractSaturated(
        clip.copy(trimStartMs = currentStart, trimEndMs = end).effectiveDurationMs(),
        outputDeltaMs
    )

    fun outputDuration(start: Long) = clip.copy(trimStartMs = start, trimEndMs = end).effectiveDurationMs()
    val minDuration = outputDuration(maxStart)
    val maxDuration = outputDuration(minStart)
    val target = targetDuration.coerceIn(minDuration, maxDuration)

    // Output duration decreases monotonically as the source head advances.
    var low = minStart
    var high = maxStart
    while (low < high) {
        val mid = low + (high - low) / 2L
        if (outputDuration(mid) > target) low = mid + 1L else high = mid
    }
    return closestBoundary(low, if (low > 0L) low - 1L else low, target, ::outputDuration)
}

/** Positive deltas extend the source tail; negative deltas trim it earlier. */
internal fun timelineTrimEndForOutputDeltaMs(
    clip: MediaClip,
    outputDeltaMs: Long,
    minimumSpanMs: Long = 100L
): Long {
    val duration = clip.durationMs.coerceAtLeast(0L)
    val start = clip.trimStartMs.coerceIn(0L, maxOf(duration, clip.trimStartMs))
    val minSpan = minimumSpanMs.coerceAtLeast(1L)
    // TR-6: synthetic clips extend past their imported length up to
    // the span cap; video tails still stop at the source end.
    val bound = if (clip.hasSyntheticDuration()) {
        start + MAX_SYNTHETIC_CLIP_SPAN_MS
    } else duration
    val minEnd = if (start > bound - minSpan) bound else start + minSpan
    val maxEnd = bound.coerceAtLeast(minEnd)
    val currentEnd = clip.trimEndMs.coerceIn(minEnd, maxEnd)
    if (outputDeltaMs == 0L) return currentEnd
    constantMainSourceDelta(clip, outputDeltaMs)?.let { sourceDelta ->
        return addSaturated(currentEnd, sourceDelta).coerceIn(minEnd, maxEnd)
    }
    val targetDuration = addSaturated(
        clip.copy(trimStartMs = start, trimEndMs = currentEnd).effectiveDurationMs(),
        outputDeltaMs
    )

    fun outputDuration(end: Long) = clip.copy(trimStartMs = start, trimEndMs = end).effectiveDurationMs()
    val minDuration = outputDuration(minEnd)
    val maxDuration = outputDuration(maxEnd)
    val target = targetDuration.coerceIn(minDuration, maxDuration)

    // Output duration increases monotonically as the source tail advances.
    var low = minEnd
    var high = maxEnd
    while (low < high) {
        val mid = low + (high - low) / 2L
        if (outputDuration(mid) < target) low = mid + 1L else high = mid
    }
    return closestBoundary(low, if (low > minEnd) low - 1L else low, target, ::outputDuration)
}

/**
 * T2a (TR-4): duration readout formatting for the trim bubble. Seconds with
 * one decimal, e.g. 3500ms -> "3.5s". Negative/invalid input clamps to 0.
 */
internal fun formatTrimDuration(durationMs: Long): String {
    val tenths = (durationMs.coerceAtLeast(0L) + 50L) / 100L
    return "${tenths / 10}.${tenths % 10}s"
}

/**
 * T2a (TR-4): should the trim bubble extend LEFT from its edge anchor
 * (instead of right) so it stays inside the visible window?
 * - End edge: always — the bubble extends back over the clip.
 * - Start edge: only when the edge sits in the right half of the window
 *   (otherwise it extends right, over the clip).
 * An empty/unknown window (end <= start) falls back to inward anchoring
 * (start edge extends right, end edge extends left).
 */
internal fun trimBubbleAnchorLeft(
    edgePx: Float,
    visibleWindowPx: Pair<Int, Int>,
    isStartEdge: Boolean
): Boolean {
    if (!isStartEdge) return true
    val (startPx, endPx) = visibleWindowPx
    if (endPx <= startPx) return false
    return edgePx > (startPx + endPx) / 2f
}

/** T2a (TR-4): signed delta for the trim bubble, e.g. +500ms -> "+0.5s". */
internal fun formatTrimDelta(deltaMs: Long): String {
    if (deltaMs == 0L) return "0.0s"
    val sign = if (deltaMs > 0L) "+" else "-"
    return sign + formatTrimDuration(if (deltaMs > 0L) deltaMs else -deltaMs)
}

/** Convert an 8 dp hit radius into milliseconds, with safe bounds for invalid or extreme scales. */
internal fun beatSnapThresholdMs(msToDp: Float, density: Float): Long {
    val pixelsPerMs = msToDp * density
    if (!msToDp.isFinite() || !density.isFinite() || !pixelsPerMs.isFinite() || pixelsPerMs <= 0f) {
        return 1L
    }
    return (8f / pixelsPerMs).coerceIn(1f, MAX_BEAT_SNAP_THRESHOLD_MS.toFloat()).roundToLong()
}

internal fun snapToBeatTime(
    timeMs: Long,
    beatsMs: List<Long>,
    enabled: Boolean,
    thresholdMs: Long
): Long {
    if (!enabled || thresholdMs < 0L) return timeMs
    var closest = timeMs
    var closestDistance = thresholdMs
    var found = false
    for (beatMs in beatsMs) {
        if (beatMs < 0L) continue
        val distance = absoluteTimeDistance(beatMs, timeMs)
        if (distance <= closestDistance && (!found || distance < closestDistance || beatMs < closest)) {
            closest = beatMs
            closestDistance = distance
            found = true
        }
    }
    return if (found) closest else timeMs
}

/**
 * Snap a video tail in project time, then invert the speed curve to the source
 * trim boundary using the same output-duration math as a manual trim drag.
 */
internal fun snapVideoTrimEndToBeat(
    clip: MediaClip,
    trimStartMs: Long,
    requestedEndMs: Long,
    timelineStartMs: Long,
    beatMarkersMs: List<Long>,
    enabled: Boolean,
    thresholdMs: Long
): Long {
    if (!enabled || beatMarkersMs.isEmpty()) return requestedEndMs
    val baseClip = clip.copy(trimStartMs = trimStartMs)
    val requestedClip = baseClip.copy(trimEndMs = requestedEndMs)
    val rawTimelineEnd = addSaturated(timelineStartMs, requestedClip.effectiveDurationMs())
    val snappedTimelineEnd = snapToBeatTime(rawTimelineEnd, beatMarkersMs, enabled, thresholdMs)
    if (snappedTimelineEnd == rawTimelineEnd) return requestedEndMs

    val targetDurationMs = subtractSaturated(snappedTimelineEnd, timelineStartMs)
    val outputDeltaMs = subtractSaturated(targetDurationMs, baseClip.effectiveDurationMs())
    return timelineTrimEndForOutputDeltaMs(baseClip, outputDeltaMs)
}

/** Avoid choosing an arbitrary edge of a rounded output-duration plateau at constant speed. */
private fun constantMainSourceDelta(clip: MediaClip, outputDeltaMs: Long): Long? {
    if (clip.type != ClipType.VIDEO || clip.trackIndex != 0 ||
        SpeedCurveMath.sanitize(clip.speedPoints).size >= 2) return null
    return (outputDeltaMs.toDouble() * SpeedCurveMath.sanitizeConstantSpeed(clip.speedMultiplier))
        .roundToLong()
}

private inline fun closestBoundary(
    first: Long,
    second: Long,
    targetDuration: Long,
    outputDuration: (Long) -> Long
): Long = if (
    absoluteDifference(outputDuration(first), targetDuration) <=
    absoluteDifference(outputDuration(second), targetDuration)
) first else second

private fun absoluteDifference(a: Long, b: Long): Long =
    if (a >= b) a - b else b - a

private fun absoluteTimeDistance(a: Long, b: Long): Long {
    val distance = if (a >= b) a - b else b - a
    return if (distance < 0L) Long.MAX_VALUE else distance
}

private fun addSaturated(a: Long, b: Long): Long = when {
    b > 0L && a > Long.MAX_VALUE - b -> Long.MAX_VALUE
    b < 0L && a < Long.MIN_VALUE - b -> Long.MIN_VALUE
    else -> a + b
}

private fun subtractSaturated(a: Long, b: Long): Long = when {
    b < 0L && a > Long.MAX_VALUE + b -> Long.MAX_VALUE
    b > 0L && a < Long.MIN_VALUE + b -> Long.MIN_VALUE
    else -> a - b
}

private const val MAX_BEAT_SNAP_THRESHOLD_MS = 5_000L
