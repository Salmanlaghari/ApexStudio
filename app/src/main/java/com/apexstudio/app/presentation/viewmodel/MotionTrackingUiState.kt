package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.timeline.XY

enum class MotionTrackingStatus {
    IDLE,
    /** Waiting for the user to tap the object in the preview. */
    PICKING,
    RUNNING,
    DONE,
    OBJECT_LOST,
    FAILED
}

/** What the tracked object is attached to ("follow" target). */
sealed class TrackingTarget {
    /** A sticker on the main track or an overlay layer. */
    data class Sticker(val stickerId: String) : TrackingTarget()
    /**
     * A text overlay on a clip. Position keyframes are written to that
     * overlay so the text follows the tracked object.
     */
    data class TextOverlay(val clipId: String, val overlayId: String) : TrackingTarget()
}

data class MotionTrackingUiState(
    val status: MotionTrackingStatus = MotionTrackingStatus.IDLE,
    val progress: Float = 0f,
    val message: String = "",
    /** Sticker being tracked (legacy/single-target mode). */
    val stickerId: String? = null,
    /** The follow target; null when not tracking. */
    val target: TrackingTarget? = null,
    /** Normalised seed point (0..1) the user tapped, for the pick UI. */
    val seedPoint: XY? = null,
) {
    val isRunning: Boolean get() = status == MotionTrackingStatus.RUNNING
    val isPicking: Boolean get() = status == MotionTrackingStatus.PICKING
    val targetLabel: String get() = when (val t = target) {
        is TrackingTarget.Sticker -> "Sticker"
        is TrackingTarget.TextOverlay -> "Text overlay"
        null -> ""
    }
}
