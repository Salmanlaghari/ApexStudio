package com.apexstudio.app.presentation.viewmodel

enum class MotionTrackingStatus {
    IDLE,
    /** Waiting for the user to tap the object in the preview. */
    PICKING,
    RUNNING,
    DONE,
    OBJECT_LOST,
    FAILED,
}

data class MotionTrackingUiState(
    val status: MotionTrackingStatus = MotionTrackingStatus.IDLE,
    val progress: Float = 0f,
    val message: String = "",
    val stickerId: String? = null,
) {
    val isRunning: Boolean get() = status == MotionTrackingStatus.RUNNING
    val isPicking: Boolean get() = status == MotionTrackingStatus.PICKING
}
