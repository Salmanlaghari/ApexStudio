package com.apexstudio.app.presentation.state

import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime

/**
 * Keyframe Fix Pack v1.1 (adapted): pure keyframe edit commands over the
 * real [KeyframeTrack], with an undo/redo stack. The editor's own
 * snapshot undo remains the project-level history; this stack is the
 * track-level command model the panel gestures map onto (add / drag-move
 * with snap / delete / curve / auto-key param upsert), unit-tested in
 * KeyframeLogicTest.
 */
sealed interface KeyframeCommand {
    fun apply(track: KeyframeTrack): KeyframeTrack

    /** Insert [keyframe]; same id replaces, an occupied time is rejected. */
    data class Add(val keyframe: Keyframe) : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack =
            if (track.keyframes.any { it.id != keyframe.id && it.timeMs == keyframe.timeMs }) track
            else KeyframeTrack(
                track.keyframes.filterNot { it.id == keyframe.id } + keyframe
            ).sorted()
    }

    data class Remove(val keyframeId: String) : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack =
            if (track.keyframes.none { it.id == keyframeId }) track
            else KeyframeTrack(track.keyframes.filterNot { it.id == keyframeId }).sorted()
    }

    /** Drag-move with optional magnetic snap (playhead / other diamonds / bounds). */
    data class Move(
        val keyframeId: String,
        val toMs: Long,
        val snapCandidates: List<Long> = emptyList(),
        val snapThresholdMs: Long = 0L
    ) : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack {
            val target = track.keyframes.firstOrNull { it.id == keyframeId } ?: return track
            val finalMs = KeyframeRuntime.snapMs(toMs, snapCandidates, snapThresholdMs)
            if (target.timeMs == finalMs) return track
            // Never land on another key's time (duplicate timestamps).
            if (track.keyframes.any { it.id != keyframeId && it.timeMs == finalMs }) return track
            return KeyframeTrack(
                track.keyframes.filterNot { it.id == keyframeId } +
                    target.copy(timeMs = finalMs)
            ).sorted()
        }
    }

    data class SetCurve(val keyframeId: String, val curve: KeyframeCurve) : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack =
            if (track.keyframes.none { it.id == keyframeId }) track
            else KeyframeTrack(
                track.keyframes.map { if (it.id == keyframeId) it.copy(curve = curve) else it }
            ).sorted()
    }

    /** Auto-key write of one parameter onto an existing key. */
    data class UpsertParam(
        val keyframeId: String,
        val param: KeyframeParam,
        val value: Float
    ) : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack =
            if (track.keyframes.none { it.id == keyframeId } || !value.isFinite()) track
            else KeyframeTrack(
                track.keyframes.map {
                    if (it.id == keyframeId) KeyframeRuntime.withParam(it, param, value) else it
                }
            ).sorted()
    }

    data object Clear : KeyframeCommand {
        override fun apply(track: KeyframeTrack): KeyframeTrack =
            if (track.keyframes.isEmpty()) track else KeyframeTrack()
    }
}

/** Track-level undo/redo. No-op commands do not burn a history entry. */
class KeyframeUndoStack(private val maxDepth: Int = 50) {
    private val undoStack = ArrayDeque<KeyframeTrack>()
    private val redoStack = ArrayDeque<KeyframeTrack>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun execute(command: KeyframeCommand, track: KeyframeTrack): KeyframeTrack {
        val next = command.apply(track)
        if (next == track) return track
        undoStack.addLast(track)
        while (undoStack.size > maxDepth.coerceAtLeast(1)) undoStack.removeFirst()
        redoStack.clear()
        return next
    }

    fun undo(track: KeyframeTrack): KeyframeTrack {
        val previous = undoStack.removeLastOrNull() ?: return track
        redoStack.addLast(track)
        return previous
    }

    fun redo(track: KeyframeTrack): KeyframeTrack {
        val next = redoStack.removeLastOrNull() ?: return track
        undoStack.addLast(track)
        return next
    }
}
