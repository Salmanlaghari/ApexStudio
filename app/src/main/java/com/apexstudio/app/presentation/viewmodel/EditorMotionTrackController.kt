package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.ai.AiCancellationToken
import com.apexstudio.app.ai.motiontracking.LocalMotionTrackAnalyzer
import com.apexstudio.app.ai.motiontracking.MotionTrackPathProcessor
import com.apexstudio.app.ai.motiontracking.TrackEndReason
import com.apexstudio.app.ai.motiontracking.TrackSeedKind
import com.apexstudio.app.ai.safety.GlobalModerationEnforcement
import com.apexstudio.app.ai.motiontracking.MotionTrackResult
import com.apexstudio.app.domain.model.timeline.XY
import com.apexstudio.app.domain.model.timeline.sharedStickerItem
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import com.apexstudio.app.domain.model.timeline.updateSharedStickerItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Motion tracking flow (Wave 3): pick mode → tap in preview → on-device tracking job →
 * generated keyframes written onto the sticker through the shared-timeline update path, so
 * they are ordinary keyframes (selectable, nudgeable, deletable) in the existing UI.
 * One job at a time; starting a new pick cancels any running job. Cancel writes nothing;
 * object-lost keeps the keyframes measured up to the loss point.
 */

/** Enter pick mode for [stickerId]; the next preview tap starts tracking. */
fun EditorViewModel.beginMotionTrackingPick(stickerId: String) {
    cancelMotionTracking()
    val project = _state.value.project ?: return
    val sticker = (project.stickers + project.clips.flatMap { it.stickers })
        .firstOrNull { it.id == stickerId } ?: return
    when (val resolved = MotionTrackTimeMapper.resolve(project, sticker, _state.value.currentTimeMs)) {
        is MotionTrackTimeMapper.Result.Refused ->
            _motionTracking.value = MotionTrackingUiState(
                status = MotionTrackingStatus.FAILED,
                message = resolved.reason,
                stickerId = stickerId,
            )
        is MotionTrackTimeMapper.Result.Ok ->
            _motionTracking.value = MotionTrackingUiState(
                status = MotionTrackingStatus.PICKING,
                message = "Tap the object to track",
                stickerId = stickerId,
            )
    }
}

/** Called with the normalised (0..1) tap point from the preview overlay. */
fun EditorViewModel.onMotionTrackingTap(point: XY) {
    val uiState = _motionTracking.value
    if (!uiState.isPicking) return
    val stickerId = uiState.stickerId ?: return
    val project = _state.value.project ?: return
    val sticker = (project.stickers + project.clips.flatMap { it.stickers })
        .firstOrNull { it.id == stickerId }
    if (sticker == null) {
        _motionTracking.value = MotionTrackingUiState(
            status = MotionTrackingStatus.FAILED,
            message = "That sticker could not be found.",
        )
        return
    }
    val anchorMs = _state.value.currentTimeMs
    val resolved = when (val result = MotionTrackTimeMapper.resolve(project, sticker, anchorMs)) {
        is MotionTrackTimeMapper.Result.Refused -> {
            _motionTracking.value = MotionTrackingUiState(
                status = MotionTrackingStatus.FAILED,
                message = result.reason,
                stickerId = stickerId,
            )
            return
        }
        is MotionTrackTimeMapper.Result.Ok -> result.resolved
    }
    val appContext = context?.applicationContext
    if (appContext == null) {
        _motionTracking.value = MotionTrackingUiState(
            status = MotionTrackingStatus.FAILED,
            message = "The editor context is unavailable.",
            stickerId = stickerId,
        )
        return
    }

    val token = AiCancellationToken()
    motionTrackToken = token
    _motionTracking.value = MotionTrackingUiState(
        status = MotionTrackingStatus.RUNNING,
        progress = 0f,
        message = "Tracking…",
        stickerId = stickerId,
    )
    motionTrackJob = viewModelScope.launch {
        try {
            val result = GlobalModerationEnforcement.withExistingProjectVideoMotionTracking(resolved.clip) {
                LocalMotionTrackAnalyzer().analyze(
                    context = appContext,
                    entry = resolved.entry,
                    rangeStartOutputMs = resolved.rangeStartOutputMs,
                    rangeEndOutputMs = resolved.rangeEndOutputMs,
                    seedPoint = point,
                    cancellation = token,
                ) { progress ->
                    viewModelScope.launch {
                        if (motionTrackToken === token) {
                            _motionTracking.update { state ->
                                if (state.isRunning) state.copy(progress = progress.coerceIn(0f, 1f)) else state
                            }
                        }
                    }
                }
            }
            if (motionTrackToken !== token) return@launch
            applyMotionTrackResult(stickerId, resolved, result)
        } catch (e: CancellationException) {
            if (motionTrackToken === token) {
                _motionTracking.value = MotionTrackingUiState(
                    status = MotionTrackingStatus.IDLE,
                    stickerId = stickerId,
                )
            }
        } catch (e: Exception) {
            if (motionTrackToken === token) {
                _motionTracking.value = MotionTrackingUiState(
                    status = MotionTrackingStatus.FAILED,
                    message = e.message ?: "Tracking failed. Try again.",
                    stickerId = stickerId,
                )
            }
        }
    }
}

private fun EditorViewModel.applyMotionTrackResult(
    stickerId: String,
    resolved: MotionTrackTimeMapper.Resolved,
    result: MotionTrackResult,
) {
    when (result.endReason) {
        TrackEndReason.SEED_FAILED -> {
            _motionTracking.value = MotionTrackingUiState(
                status = MotionTrackingStatus.FAILED,
                message = "Couldn't identify an object there — try tapping a distinct object.",
                stickerId = stickerId,
            )
            return
        }
        TrackEndReason.CANCELLED -> {
            _motionTracking.value = MotionTrackingUiState(status = MotionTrackingStatus.IDLE, stickerId = stickerId)
            return
        }
        TrackEndReason.COMPLETED, TrackEndReason.OBJECT_LOST -> Unit
    }
    val smoothed = MotionTrackPathProcessor.smooth(result.samples)
    if (smoothed.size < 2) {
        _motionTracking.value = MotionTrackingUiState(
            status = MotionTrackingStatus.FAILED,
            message = "Not enough of the object could be followed to place keyframes.",
            stickerId = stickerId,
        )
        return
    }
    val thinned = MotionTrackPathProcessor.thin(smoothed)
    val project = _state.value.project ?: return
    val synced = project.syncSharedTimeline(importLegacyAnimation = true)
    val item = synced.sharedStickerItem(stickerId)
    if (item == null) {
        _motionTracking.value = MotionTrackingUiState(
            status = MotionTrackingStatus.FAILED,
            message = "That sticker could not be found.",
            stickerId = stickerId,
        )
        return
    }
    val rangeStartStickerMs = resolved.rangeStartOutputMs + resolved.stickerClockOffsetMs
    val rangeEndStickerMs = resolved.rangeEndOutputMs + resolved.stickerClockOffsetMs
    val baseScale = item.scaleAt(rangeStartStickerMs)
    val emitted = MotionTrackPathProcessor.emit(thinned, baseScale, resolved.stickerClockOffsetMs)

    pushUndo()
    val updated = synced.updateSharedStickerItem(stickerId) { current ->
        current.copy(
            positionKeyframes = MotionTrackPathProcessor.mergeKeyframesInRange(
                current.positionKeyframes, emitted.position, rangeStartStickerMs, rangeEndStickerMs,
            ),
            scaleKeyframes = if (emitted.scale.isEmpty()) {
                current.scaleKeyframes
            } else {
                MotionTrackPathProcessor.mergeKeyframesInRange(
                    current.scaleKeyframes, emitted.scale, rangeStartStickerMs, rangeEndStickerMs,
                )
            },
        )
    }
    _state.update { state ->
        if (state.project?.id == project.id) state.copy(project = updated) else state
    }
    persistProject(refreshLegacyTextStickerFields = true)

    val message = when {
        result.endReason == TrackEndReason.OBJECT_LOST -> {
            val lostProjectMs = resolved.clipTimelineStartMs +
                (result.lostAtOutputMs ?: resolved.rangeEndOutputMs)
            "Object lost around ${lostProjectMs / 1000.0}s — tracking stopped; " +
                "the keyframes up to there were kept. Move the playhead and track again to continue."
        }
        result.seedKind == TrackSeedKind.TEMPLATE_ONLY ->
            "Tracked by following the tapped region — check the result and nudge keyframes as needed."
        result.usedTemplate ->
            "Tracking complete. Some frames were followed by region matching; check the keyframes."
        else -> "Tracking complete — ${emitted.position.size} keyframes added."
    }
    _motionTracking.value = MotionTrackingUiState(
        status = if (result.endReason == TrackEndReason.OBJECT_LOST) {
            MotionTrackingStatus.OBJECT_LOST
        } else {
            MotionTrackingStatus.DONE
        },
        progress = 1f,
        message = message,
        stickerId = stickerId,
    )
}

fun EditorViewModel.cancelMotionTracking() {
    motionTrackToken?.cancel()
    motionTrackToken = null
    motionTrackJob?.cancel()
    motionTrackJob = null
    if (_motionTracking.value.isRunning || _motionTracking.value.isPicking) {
        _motionTracking.value = MotionTrackingUiState(status = MotionTrackingStatus.IDLE)
    }
}

fun EditorViewModel.dismissMotionTrackingMessage() {
    _motionTracking.value = MotionTrackingUiState(status = MotionTrackingStatus.IDLE)
}
