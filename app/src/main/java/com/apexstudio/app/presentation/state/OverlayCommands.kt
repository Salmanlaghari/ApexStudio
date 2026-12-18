package com.apexstudio.app.presentation.state

import com.apexstudio.app.data.text.OverlayCompositor
import com.apexstudio.app.data.text.TextAnimationEngine
import com.apexstudio.app.domain.model.TextOverlay

/**
 * Text & Overlay Fix Pack v1.2 (adapted): pure overlay edit commands over
 * the real text-overlay list (add / remove / duplicate / reorder z /
 * text / animation / opacity / caption words), with undo/redo. The
 * editor's snapshot undo remains project-level history; this is the
 * track-level command model, unit-tested in TextOverlayLogicTest.
 * Overlay state persists inside the project snapshot because
 * [TextOverlay] is @Serializable (captionWords included).
 */
sealed interface OverlayCommand {
    fun apply(overlays: List<TextOverlay>): List<TextOverlay>

    data class Add(val overlay: TextOverlay) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> =
            if (overlays.any { it.id == overlay.id }) overlays
            else overlays + overlay.withCaptionWords()
    }

    data class Remove(val overlayId: String) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> =
            overlays.filterNot { it.id == overlayId }
    }

    data class Duplicate(val overlayId: String, val newId: String) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> {
            val source = overlays.firstOrNull { it.id == overlayId } ?: return overlays
            if (overlays.any { it.id == newId }) return overlays
            return overlays + OverlayCompositor.duplicateText(source, newId).withCaptionWords()
        }
    }

    /** Move one layer in z-order (list order = paint order). */
    data class Reorder(val overlayId: String, val toIndex: Int) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> {
            val from = overlays.indexOfFirst { it.id == overlayId }
            if (from < 0) return overlays
            val mutable = overlays.toMutableList()
            val item = mutable.removeAt(from)
            mutable.add(toIndex.coerceIn(0, mutable.size), item)
            return mutable
        }
    }

    data class SetText(val overlayId: String, val text: String) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> =
            overlays.map {
                if (it.id == overlayId) it.copy(text = text, captionWords = emptyList())
                    .withCaptionWords()
                else it
            }
    }

    data class SetAnimation(
        val overlayId: String,
        val animationType: String,
        val durationMs: Long
    ) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> =
            overlays.map {
                if (it.id == overlayId) it.copy(
                    animationType = animationType,
                    animationDurationMs = durationMs.coerceAtLeast(50L)
                ) else it
            }
    }

    data class SetOpacity(val overlayId: String, val opacity: Float) : OverlayCommand {
        override fun apply(overlays: List<TextOverlay>): List<TextOverlay> =
            if (!opacity.isFinite()) overlays
            else overlays.map {
                if (it.id == overlayId) it.copy(opacity = opacity.coerceIn(0f, 1f)) else it
            }
    }
}

class OverlayUndoStack(private val maxDepth: Int = 50) {
    private val undoStack = ArrayDeque<List<TextOverlay>>()
    private val redoStack = ArrayDeque<List<TextOverlay>>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun execute(command: OverlayCommand, overlays: List<TextOverlay>): List<TextOverlay> {
        val next = command.apply(overlays)
        if (next == overlays) return overlays
        undoStack.addLast(overlays)
        while (undoStack.size > maxDepth.coerceAtLeast(1)) undoStack.removeFirst()
        redoStack.clear()
        return next
    }

    fun undo(overlays: List<TextOverlay>): List<TextOverlay> {
        val previous = undoStack.removeLastOrNull() ?: return overlays
        redoStack.addLast(overlays)
        return previous
    }

    fun redo(overlays: List<TextOverlay>): List<TextOverlay> {
        val next = redoStack.removeLastOrNull() ?: return overlays
        undoStack.addLast(overlays)
        return next
    }
}

/** Populate persisted karaoke words from the visible window when absent. */
internal fun TextOverlay.withCaptionWords(): TextOverlay =
    if (captionWords.isNotEmpty() || endMs == Long.MAX_VALUE) this
    else copy(
        captionWords = TextAnimationEngine.splitIntoWords(
            text, startMs, (endMs - startMs).coerceAtLeast(0L)
        )
    )
