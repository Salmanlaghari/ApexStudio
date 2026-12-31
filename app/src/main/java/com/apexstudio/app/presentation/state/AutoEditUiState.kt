package com.apexstudio.app.presentation.state

import com.apexstudio.app.data.audio.AutoEditSensitivity
import com.apexstudio.app.domain.model.ReelsSafeZonePlatform

enum class AutoEditCutStatus { PENDING, APPLIED, REJECTED }

/** One suggested dead-pause cut shown in the Auto Edit list / marker strip. */
data class AutoEditCutSuggestion(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val status: AutoEditCutStatus = AutoEditCutStatus.PENDING
) {
    val durationMs: Long get() = endMs - startMs
}

/** Ephemeral AI Auto Edit panel state (never persisted with the project). */
data class AutoEditUiState(
    val analyzing: Boolean = false,
    val message: String? = null,
    val notice: String? = null,
    val targetClipId: String? = null,
    val targetClipName: String? = null,
    val clipDurationMs: Long = 0L,
    val sensitivity: AutoEditSensitivity = AutoEditSensitivity.MEDIUM,
    val customThresholdDb: Float? = null,
    val customMinPauseMs: Long? = null,
    val removeSilences: Boolean = true,
    val beatZoomPunch: Boolean = false,
    val beatZoomAmount: Float = 1.12f,
    val captions: Boolean = false,
    val suggestions: List<AutoEditCutSuggestion> = emptyList(),
    val hasAnalyzed: Boolean = false,
    val safeZonePlatform: ReelsSafeZonePlatform = ReelsSafeZonePlatform.REELS,
    val showSafeZoneGuide: Boolean = false
)
