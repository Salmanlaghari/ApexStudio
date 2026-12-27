package com.apexstudio.app.ui.components

import com.apexstudio.app.domain.model.MediaClip

/**
 * Pure midpoint-based slot math for split-clip drag reordering across slots `0..N`
 * (slot 0 = before first clip, slot N = after last clip).
 */
object ClipReorderMath {

    /**
     * Given the dragged clip's horizontal center [dragCenterX] and ordered clip bounds
     * `(leftPx, widthPx)` keyed by clip index `0 until clipCount`, returns the insertion
     * slot in `0..clipCount`.
     */
    fun insertionSlotForCenter(
        dragCenterX: Float,
        clipCount: Int,
        boundsByIndex: Map<Int, Pair<Float, Float>>
    ): Int {
        if (clipCount <= 0) return 0
        var slot = 0
        for (idx in 0 until clipCount) {
            val bounds = boundsByIndex[idx] ?: break
            val midpoint = bounds.first + bounds.second / 2f
            if (dragCenterX >= midpoint) {
                slot = idx + 1
            } else {
                break
            }
        }
        return slot.coerceIn(0, clipCount)
    }

    /**
     * Moves the element at [fromIndex] to insertion slot [targetSlot] in `0..list.size`,
     * preserving every segment's fields (trim, speed, effects, keyframes, text).
     */
    fun <T> moveToSlot(list: List<T>, fromIndex: Int, targetSlot: Int): List<T> {
        if (fromIndex !in list.indices) return list
        val clampedSlot = targetSlot.coerceIn(0, list.size)
        val adjustedDest = if (clampedSlot > fromIndex) clampedSlot - 1 else clampedSlot
        if (adjustedDest == fromIndex) return list
        val mutable = list.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(adjustedDest.coerceIn(0, mutable.size), moved)
        return mutable
    }

    /**
     * Moves a contiguous group of indices [sourceIndices] to insertion slot [targetSlot]
     * in `0..list.size`, preserving relative order within the group.
     */
    fun <T> moveRangeToSlot(list: List<T>, sourceIndices: List<Int>, targetSlot: Int): List<T> {
        val valid = sourceIndices.distinct().filter { it in list.indices }.sorted()
        if (valid.isEmpty()) return list
        val clampedSlot = targetSlot.coerceIn(0, list.size)
        val removedBeforeSlot = valid.count { it < clampedSlot }
        val movedItems = valid.map { list[it] }
        val movedSet = valid.toSet()
        val remaining = list.filterIndexed { index, _ -> index !in movedSet }.toMutableList()
        val dest = (clampedSlot - removedBeforeSlot).coerceIn(0, remaining.size)
        remaining.addAll(dest, movedItems)
        return remaining
    }

    /**
     * Recomputes contiguous `timelineOffsetMs` values for main-track clips in their new
     * order while leaving non-main-track clips untouched.
     */
    fun recomputeMainTrackOffsets(
        clips: List<MediaClip>,
        isMainTrack: (MediaClip) -> Boolean
    ): List<MediaClip> {
        var cursorMs = clips.firstOrNull(isMainTrack)?.timelineOffsetMs ?: 0L // preserve leading offset/gaps
        return clips.map { clip ->
            if (isMainTrack(clip)) {
                if (clip.timelineOffsetMs > cursorMs) cursorMs = clip.timelineOffsetMs // keep intentional gap                val updated = if (clip.timelineOffsetMs == cursorMs) clip else clip.copy(timelineOffsetMs = cursorMs)
                cursorMs += clip.effectiveDurationMs().coerceAtLeast(1L)
                updated
            } else {
                clip
            }
        }
    }

    /**
     * Horizontal push/shift offset in pixels for a non-dragged neighbour clip at [index]
     * while the clip at [origIndex] is being dragged toward insertion slot [targetSlot].
     */
    fun visualShiftPx(
        index: Int,
        origIndex: Int,
        targetSlot: Int,
        draggedWidthPx: Float
    ): Float {
        if (origIndex < 0 || index == origIndex || targetSlot < 0 || draggedWidthPx <= 0f) return 0f
        val destIndex = if (targetSlot > origIndex) targetSlot - 1 else targetSlot
        return when {
            destIndex > origIndex && index in (origIndex + 1)..destIndex -> -draggedWidthPx
            destIndex < origIndex && index in destIndex until origIndex -> draggedWidthPx
            else -> 0f
        }
    }
}
