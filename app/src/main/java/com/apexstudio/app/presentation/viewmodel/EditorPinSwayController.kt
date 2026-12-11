package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipTimeMapping
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.PinSpot
import com.apexstudio.app.domain.model.PinSwaySettings
import com.apexstudio.app.domain.model.PinSwayStyle
import com.apexstudio.app.domain.model.SpeedCurveMath
import com.apexstudio.app.domain.model.SwayPin
import kotlinx.coroutines.flow.update

// ---------------------------------------------------------------------------
// Pin & Sway — "Pin parts of the picture and make them sway gently."
//
// Pins live on the clip (MediaClip.pinSway), so they persist with the
// project, ride the autosave, and undo like every other clip edit:
// discrete actions push one undo entry, a drag pushes one at gesture
// start and streams persist=false updates until release.
//
// Scope in this version: main-track VIDEO clips only. That is the one
// layer kind whose preview already runs the same GL effect chain as
// export, so the warp the user sees is the warp that bakes. Photo and
// overlay layers are honestly not offered yet (the panel says so)
// instead of previewing one thing and exporting another.
// ---------------------------------------------------------------------------

/** True for clips Pin & Sway can edit in this version. */
fun MediaClip.isPinSwayTarget(): Boolean = type == ClipType.VIDEO && trackIndex == 0

/**
 * Open Pin & Sway from a top-level tool button. Keeps an eligible
 * selection; otherwise selects the first main video clip so the tool
 * is never a dead button. With no video clip at all the panel still
 * opens and explains what to add first.
 */
fun EditorViewModel.openPinSwayPanelTopLevel() {
    val state = _state.value
    val selected = state.project?.clips?.firstOrNull { it.id == state.selectedClipId }
    if (selected?.isPinSwayTarget() != true) {
        state.project?.clips?.firstOrNull { it.isPinSwayTarget() }?.let { selectClip(it.id) }
    }
    // Land the playhead inside the target clip so the picture the user
    // taps is the clip being pinned (the canvas only shows there).
    val clips = _state.value.project?.clips.orEmpty()
    val target = clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?.takeIf { it.isPinSwayTarget() }
    if (target != null) {
        val startMs = SpeedCurveMath.timelineStartMsForClip(clips, target)
        val endMs = startMs + ClipTimeMapping.mainClipDurationMs(target)
        if (livePlayheadMs() !in startMs until endMs.coerceAtLeast(startMs + 1L)) {
            seekTo(startMs)
        }
    }
    _state.update { it.copy(pinSwayPanelOpen = true) }
}

fun EditorViewModel.closePinSwayPanel() =
    _state.update { it.copy(pinSwayPanelOpen = false, pinSwayMoveOverTime = false) }

fun EditorViewModel.selectSwayPin(pinId: String?) =
    _state.update { it.copy(pinSwaySelectedPinId = pinId) }

fun EditorViewModel.setPinSwayMoveOverTime(enabled: Boolean) =
    _state.update { it.copy(pinSwayMoveOverTime = enabled) }

/** Clip-local output time of the playhead — the clock pin spots use. */
internal fun EditorViewModel.pinSwayClipLocalMs(clip: MediaClip): Long =
    ClipTimeMapping.outputAtProjectTime(
        _state.value.project?.clips.orEmpty(), clip, livePlayheadMs()
    ).coerceAtLeast(0L)

/** One undo entry for a whole drag gesture; call on drag start. */
fun EditorViewModel.beginPinSwayGesture() = pushUndo()

private fun EditorViewModel.updatePinSway(
    clipId: String,
    persist: Boolean = true,
    transform: (PinSwaySettings) -> PinSwaySettings
) {
    updateClip(clipId, persist = persist) { clip ->
        if (!clip.isPinSwayTarget()) clip
        else clip.copy(pinSway = transform(clip.pinSway.sanitized()).sanitized())
    }
}

/**
 * Drop a new pin where the user tapped. New pins start on "Gentle
 * breeze" so the effect is visible immediately; the user can switch
 * the selected pin to Still to hold that part steady.
 */
fun EditorViewModel.addSwayPin(clipId: String, x: Float, y: Float) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (!clip.isPinSwayTarget()) return
    if (clip.pinSway.pins.size >= PinSwaySettings.MAX_PINS) return
    pushUndo()
    val pin = SwayPin(
        id = java.util.UUID.randomUUID().toString(),
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f)
    )
    updatePinSway(clipId) { it.copy(pins = it.pins + pin) }
    selectSwayPin(pin.id)
}

/**
 * Drag a pin to ([x], [y]) in frame space.
 *
 * Normal mode moves the pin's home spot. "Move over time" mode instead
 * remembers this spot at the current playhead moment — move the time
 * slider, drag again, and the pin glides between remembered spots.
 * Spots within 150 ms of an existing one replace it, so nudging a
 * spot never stacks duplicates (same window the keyframe tools use).
 */
fun EditorViewModel.moveSwayPin(
    clipId: String,
    pinId: String,
    x: Float,
    y: Float,
    persist: Boolean = true
) {
    val state = _state.value
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (!clip.isPinSwayTarget()) return
    val recordSpot = state.pinSwayMoveOverTime
    val atMs = if (recordSpot) pinSwayClipLocalMs(clip) else 0L
    updatePinSway(clipId, persist = persist) { settings ->
        settings.copy(pins = settings.pins.map { pin ->
            if (pin.id != pinId) pin
            else if (!recordSpot) {
                pin.copy(x = x.coerceIn(0f, 1f), y = y.coerceIn(0f, 1f))
            } else {
                val spot = PinSpot(
                    timeMs = atMs,
                    dx = (x - pin.x).coerceIn(
                        -PinSwaySettings.MAX_SPOT_OFFSET, PinSwaySettings.MAX_SPOT_OFFSET
                    ),
                    dy = (y - pin.y).coerceIn(
                        -PinSwaySettings.MAX_SPOT_OFFSET, PinSwaySettings.MAX_SPOT_OFFSET
                    )
                )
                val kept = pin.spots.filterNot { kotlin.math.abs(it.timeMs - atMs) <= 150L }
                pin.copy(spots = (kept + spot).sortedBy { it.timeMs })
            }
        })
    }
}

fun EditorViewModel.removeSwayPin(clipId: String, pinId: String) {
    pushUndo()
    updatePinSway(clipId) { it.copy(pins = it.pins.filterNot { pin -> pin.id == pinId }) }
    if (_state.value.pinSwaySelectedPinId == pinId) selectSwayPin(null)
}

fun EditorViewModel.clearSwayPins(clipId: String) {
    pushUndo()
    updatePinSway(clipId) { it.copy(pins = emptyList()) }
    selectSwayPin(null)
}

/** One-tap sway style for the selected pin (or every pin when none is selected). */
fun EditorViewModel.setSwayPinStyle(clipId: String, pinId: String?, style: PinSwayStyle) {
    pushUndo()
    updatePinSway(clipId) { settings ->
        settings.copy(pins = settings.pins.map { pin ->
            if (pinId == null || pin.id == pinId) pin.copy(style = style) else pin
        })
    }
}

/** Forget a pin's remembered spots; its sway style keeps working. */
fun EditorViewModel.clearSwayPinSpots(clipId: String, pinId: String) {
    pushUndo()
    updatePinSway(clipId) { settings ->
        settings.copy(pins = settings.pins.map { pin ->
            if (pin.id == pinId) pin.copy(spots = emptyList()) else pin
        })
    }
}

/** "How much movement" slider (persist=false while sliding). */
fun EditorViewModel.setPinSwayAmount(clipId: String, amount: Float, persist: Boolean = true) =
    updatePinSway(clipId, persist = persist) { it.copy(amount = amount.coerceIn(0f, 1f)) }

/** "Speed" slider (persist=false while sliding). */
fun EditorViewModel.setPinSwaySpeed(clipId: String, speed: Float, persist: Boolean = true) =
    updatePinSway(clipId, persist = persist) {
        it.copy(speed = speed.coerceIn(PinSwaySettings.MIN_SPEED, PinSwaySettings.MAX_SPEED))
    }
