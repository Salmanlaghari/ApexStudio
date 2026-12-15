package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip

/** Timeline interval used to keep overlapping items legible within a layer lane. */
internal data class TimelineLaneSpan(val startMs: Long, val endMs: Long)

/**
 * Assigns each interval to the first available visual subrow. Items retain
 * input order, while non-overlapping items share a row and overlapping ones
 * are independently tappable instead of obscuring one another.
 */
internal fun timelineLaneRowIndices(
    spans: List<TimelineLaneSpan>,
    stackOrder: Boolean = false
): List<Int> {
    // Har row ke spans yaad rakho: stackOrder mein processing start
    // time ke order mein nahi hoti, sirf end-time check ghalat row
    // dega. Asal overlap check dono modes mein sahi hai.
    val rowSpans = mutableListOf<MutableList<Pair<Long, Long>>>()
    val placements = IntArray(spans.size)
    // stackOrder (text/banner layers): list ka aakhri = sab se upar
    // wala layer = sab se upar wali row. Pehle rows sirf start time
    // se banti theen, is liye drag-reorder screen par nazar hi nahi
    // aata tha (Prince, 15 Dec 2026: push/drag nahi ho raha).
    val order = if (stackOrder) spans.indices.reversed()
    else spans.indices.sortedWith(compareBy<Int> { spans[it].startMs }.thenBy { spans[it].endMs })
    order.forEach { index ->
        val span = spans[index]
        val start = span.startMs.coerceAtLeast(0L)
        val minimumEnd = if (start == Long.MAX_VALUE) Long.MAX_VALUE else start + 1L
        val end = span.endMs.coerceAtLeast(minimumEnd)
        val row = rowSpans.indexOfFirst { placed ->
            placed.none { (placedStart, placedEnd) -> start < placedEnd && placedStart < end }
        }.let { if (it < 0) rowSpans.size else it }
        if (row == rowSpans.size) rowSpans += mutableListOf(start to end)
        else rowSpans[row] += start to end
        placements[index] = row
    }
    return placements.toList()
}

internal fun timelineLaneRowCount(rowIndices: List<Int>): Int =
    (rowIndices.maxOrNull() ?: -1) + 1

/**
 * Project-level indexes used by timeline lanes. Building these once keeps
 * layer rendering proportional to project size rather than rescanning all
 * clips for every lane/text overlay during composition.
 */
internal data class TimelineLayerContentIndex(
    val videoByLayer: Map<Int, List<MediaClip>>,
    val textOwnerByOverlayId: Map<String, String>,
) {
    companion object {
        fun from(clips: List<MediaClip>): TimelineLayerContentIndex {
            val layers = linkedMapOf<Int, MutableList<MediaClip>>()
            val textOwners = linkedMapOf<String, String>()
            clips.forEach { clip ->
                if (clip.type == ClipType.VIDEO || clip.type == ClipType.IMAGE || clip.type == ClipType.OVERLAY) {
                    layers.getOrPut(clip.trackIndex.coerceIn(0, 9)) { mutableListOf() }.add(clip)
                }
                // Preserve the previous first-match behavior if malformed or
                // legacy project data contains duplicate overlay IDs.
                clip.textOverlays.forEach { overlay -> textOwners.putIfAbsent(overlay.id, clip.id) }
            }
            return TimelineLayerContentIndex(
                videoByLayer = layers.mapValues { (_, layerClips) -> layerClips.toList() },
                textOwnerByOverlayId = textOwners,
            )
        }
    }
}
