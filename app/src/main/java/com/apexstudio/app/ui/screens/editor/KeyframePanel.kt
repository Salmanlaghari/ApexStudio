package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.EasingPresets
import com.apexstudio.app.domain.model.KeyframeCurve
import com.apexstudio.app.domain.model.KeyframeCurveMath
import com.apexstudio.app.domain.model.KeyframeParam
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.AnimatedTransform
import com.apexstudio.app.domain.model.timeline.BeatZoomDirection
import com.apexstudio.app.domain.model.timeline.KeyframeRuntime
import com.apexstudio.app.domain.model.timeline.KeyframeSpeedPreset
import com.apexstudio.app.presentation.viewmodel.MediaClipPipScale
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.theme.ApexThemeTokens
import com.apexstudio.app.util.TimeFormat
import androidx.compose.ui.text.style.TextAlign

enum class KeyframePropertyFilter(val label: String) {
    ALL("All"),
    POSITION("Position"),
    SCALE("Scale"),
    ROTATION("Rotation"),
    OPACITY("Opacity"),
    VOLUME("Volume"),
    EFFECT("FX / Filter"),
    SATURATION("Saturation");

    @Composable
    @ReadOnlyComposable
    fun color(): Color = when (this) {
        ALL, POSITION -> ApexPalette.NeonCyan
        SCALE -> ApexPalette.TrackVideo
        ROTATION -> ApexPalette.NeonPurple
        OPACITY -> ApexPalette.NeonEmerald
        VOLUME -> Color(0xFF10B981)
        EFFECT -> Color(0xFFF59E0B)
        SATURATION -> Color(0xFF22D3EE)
    }
}

/**
 * Interactive Keyframe Editor for Apex Studio.
 *
 * Features:
 * 1. Timeline ruler with interactive diamond markers for all keyframes.
 * 2. Draggable keyframes along ruler to dynamically adjust timeMs.
 * 3. Property filter tabs: Position, Scale, Rotation, Opacity, All.
 * 4. Add keyframe at playhead with current interpolated values.
 * 5. Value sliders (playhead model: they show the interpolated value
 *    AT THE PLAYHEAD, and a change auto-generates a keyframe there —
 *    CapCut behaviour) + easing curve selectors for the active keyframe.
 * 6. Visual playhead indicator synchronized with player.
 *
 * [onUpsertParam] is the CapCut-style auto-keyframe callback: a slider
 * change at the playhead upserts one parameter there (no manual "+"
 * needed once the track has keyframes). Required (no silent-drop
 * fallback): every slider change must reach the upsert.
 */
@Composable
fun KeyframePanel(
    track: KeyframeTrack,
    playheadMs: Long,
    clipDurationMs: Long = 10_000L,
    canAdd: Boolean = true,
    onAdd: (Long) -> Unit,
    onUpdate: (Keyframe) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
    onClose: () -> Unit,
    onUpsertParam: (KeyframeParam, Float) -> Unit,
    onPaste: ((Keyframe, Long) -> Unit)? = null,
    atPlayheadTransform: AnimatedTransform? = null,
    selectedKeyframeTimeMs: Long? = null,
    openCurveEditorOnOpen: Boolean = false,
    onCurveEditorDismiss: () -> Unit = {},
    initialPropertyFilter: KeyframePropertyFilter = KeyframePropertyFilter.ALL,
    /** True when the filter's property carries keyframes on the edited clip — renders the yellow dot signal. */
    propertyHasKeyframes: (KeyframePropertyFilter) -> Boolean = { false },
    onPreviewCurve: (Keyframe) -> Unit = {},
    onCommitCurve: ((Keyframe, Keyframe) -> Unit)? = null,
    onDragStart: () -> Unit = {},
    onSeek: (Long) -> Unit = {},
    /** Beat-sync zoom: applies smooth zoom pulses on the detected beats or BPM grid. */
    onBeatZoom: ((BeatZoomDirection) -> Unit)? = null
) {
    val theme = ApexThemeTokens.current
    val sorted = remember(track) { track.sorted().keyframes }
    // Latest diamonds for drag gestures: pointerInput closures outlive a
    // drag, so reading the captured kf would restart from a stale time.
    val latestSorted by rememberUpdatedState(sorted)
    var copiedKeyframe by remember { mutableStateOf<Keyframe?>(null) }
    var selectedKeyframeId by remember(sorted, selectedKeyframeTimeMs) {
        val anchorMs = selectedKeyframeTimeMs ?: playheadMs
        mutableStateOf(sorted.minByOrNull { kotlin.math.abs(it.timeMs - anchorMs) }?.id)
    }
    var curveEditorOpen by remember(openCurveEditorOnOpen, selectedKeyframeTimeMs) {
        mutableStateOf(openCurveEditorOnOpen)
    }
    var propertyFilter by remember(initialPropertyFilter) { mutableStateOf(initialPropertyFilter) }
    val effectiveDuration = clipDurationMs.coerceAtLeast(1000L)

    val activeKeyframe = sorted.firstOrNull { it.id == selectedKeyframeId }
        ?: sorted.firstOrNull()

    // CapCut-style playhead model: the sliders below show the
    // interpolated value AT THE PLAYHEAD, and a change auto-generates
    // a keyframe there (upsert) once the track has keyframes — no
    // manual "+" needed. The inspector (curve chips, Delete) still
    // operates on the SELECTED keyframe.
    val atPlayhead = atPlayheadTransform ?: track.interpolateAt(playheadMs)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(300.dp)
            .testTag("keyframe-panel-root")
            .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .background(ApexPalette.BgElevated)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        // This compact header remains pinned while the cards below scroll sideways.
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().height(38.dp)
        ) {
            Icon(Icons.Default.Animation, contentDescription = null, tint = ApexPalette.NeonCyan, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(6.dp))
            Text("Keyframe Studio", color = ApexPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.weight(1f))
            IconButton(
                onClick = {
                    val prev = sorted.filter { it.timeMs < playheadMs }.maxByOrNull { it.timeMs }
                    if (prev != null) { selectedKeyframeId = prev.id; onSeek(prev.timeMs) }
                },
                enabled = sorted.any { it.timeMs < playheadMs },
                modifier = Modifier.size(38.dp)
            ) { Icon(Icons.Default.FastRewind, contentDescription = "Prev keyframe", tint = ApexPalette.TextSecondary, modifier = Modifier.size(17.dp)) }
            IconButton(
                onClick = {
                    val next = sorted.filter { it.timeMs > playheadMs }.minByOrNull { it.timeMs }
                    if (next != null) { selectedKeyframeId = next.id; onSeek(next.timeMs) }
                },
                enabled = sorted.any { it.timeMs > playheadMs },
                modifier = Modifier.size(38.dp)
            ) { Icon(Icons.Default.FastForward, contentDescription = "Next keyframe", tint = ApexPalette.TextSecondary, modifier = Modifier.size(17.dp)) }
            IconButton(onClick = onClose, modifier = Modifier.size(40.dp)) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = ApexPalette.TextSecondary, modifier = Modifier.size(20.dp))
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().height(30.dp).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            KeyframePropertyFilter.values().forEach { filter ->
                val active = propertyFilter == filter
                val hasDots = propertyHasKeyframes(filter)
                Box(
                    modifier = Modifier.clip(RoundedCornerShape(7.dp))
                        .background(if (active) filter.color().copy(alpha = 0.22f) else ApexPalette.BgBase)
                        .border(1.dp, if (active) filter.color() else ApexPalette.BorderGlass, RoundedCornerShape(7.dp))
                        .clickable { propertyFilter = filter }
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(filter.label, color = if (active) filter.color() else ApexPalette.TextSecondary,
                            fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        if (hasDots) {
                            Box(
                                modifier = Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFFBBF24))
                            )
                        }
                    }
                }
            }
        }

        var rulerWidthPx by remember { mutableFloatStateOf(1f) }
        var rulerHeightPx by remember { mutableFloatStateOf(1f) }
        val density = LocalDensity.current

        Row(
            modifier = Modifier.fillMaxWidth().weight(1f).horizontalScroll(rememberScrollState()).testTag("keyframe-panel-cards"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Timeline and pin actions have their own reachable card.
            Column(
                modifier = Modifier.width(280.dp).fillMaxHeight().keyframePanelCard().padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Text("Timeline · ${sorted.size} pins", color = ApexPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Box(
                    modifier = Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(8.dp))
                        .background(ApexPalette.BgBase).border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                        .onSizeChanged { rulerWidthPx = it.width.toFloat(); rulerHeightPx = it.height.toFloat() }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        var t = 0L
                        while (t <= effectiveDuration) {
                            val x = (t.toFloat() / effectiveDuration) * size.width
                            drawLine(theme.textPrimary.copy(alpha = 0.12f), Offset(x, 0f), Offset(x, size.height), 1f)
                            t += 1000L
                        }
                    }
                    val playheadX = (playheadMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f) * rulerWidthPx
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawLine(theme.primary, Offset(playheadX, 0f), Offset(playheadX, size.height), 2f)
                    }
                    sorted.forEach { kf ->
                        val isSelected = kf.id == selectedKeyframeId
                        val kfXPx = (kf.timeMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f) * rulerWidthPx
                        Box(
                            modifier = Modifier.offset {
                                IntOffset((kfXPx - 14.dp.toPx()).toInt(), ((rulerHeightPx - 28.dp.toPx()) / 2f).toInt())
                            }.size(28.dp)
                                .pointerInput(kf.id, effectiveDuration, rulerWidthPx) {
                                    // Keyframe Fix Pack: accumulate the TOTAL
                                    // drag from the gesture start (the old
                                    // code applied each event's delta to the
                                    // original time, so the diamond jumped
                                    // back), snap magnetically to the
                                    // playhead / other diamonds / bounds,
                                    // and record one undo entry per drag.
                                    var totalDragPx = 0f
                                    var startTimeMs = kf.timeMs
                                    detectHorizontalDragGestures(
                                        onDragStart = {
                                            totalDragPx = 0f
                                            startTimeMs = latestSorted
                                                .firstOrNull { it.id == kf.id }?.timeMs
                                                ?: kf.timeMs
                                            selectedKeyframeId = kf.id
                                            onDragStart()
                                        },
                                        onHorizontalDrag = { change, dragAmount ->
                                            change.consume()
                                            totalDragPx += dragAmount
                                            selectedKeyframeId = kf.id
                                            val rawMs = KeyframeRuntime.dragTargetMs(
                                                startTimeMs, totalDragPx,
                                                rulerWidthPx, effectiveDuration
                                            )
                                            val snappedMs = KeyframeRuntime.snapMs(
                                                rawMs,
                                                KeyframeRuntime.snapCandidates(
                                                    track, playheadMs, 0L,
                                                    effectiveDuration, kf.id
                                                ),
                                                thresholdMs = 120L
                                            )
                                            val latest = latestSorted
                                                .firstOrNull { it.id == kf.id } ?: kf
                                            onUpdate(latest.copy(timeMs = snappedMs))
                                        }
                                    )
                                }.clickable {
                                    selectedKeyframeId = kf.id
                                    curveEditorOpen = true
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(modifier = Modifier.size(if (isSelected) 14.dp else 10.dp).graphicsLayer(rotationZ = 45f)
                                .background(if (isSelected) ApexPalette.NeonCyan else propertyFilter.color())
                                .border(if (isSelected) 2.dp else 1.dp, if (isSelected) Color.White else Color.Black.copy(alpha = 0.5f), RoundedCornerShape(2.dp)))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                        .background(if (canAdd) ApexPalette.NeonCyan else ApexPalette.BorderGlass)
                        .clickable(enabled = canAdd) { onAdd(playheadMs) }.padding(horizontal = 7.dp, vertical = 7.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.Black, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("Add @ ${TimeFormat.msToShort(playheadMs)}", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (activeKeyframe != null) {
                        IconButton(onClick = { onRemove(activeKeyframe.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete selected keyframe", tint = ApexPalette.Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                    if (sorted.isNotEmpty()) {
                        Text("Clear", color = ApexPalette.TextTertiary, fontSize = 10.sp,
                            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { onClear() }.padding(6.dp))
                    }
                }
                Text("Select or drag a pin to edit its time", color = ApexPalette.TextTertiary, fontSize = 10.sp)
            }

            Column(
                Modifier.width(220.dp).fillMaxHeight().keyframePanelCard().padding(9.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("Pin actions", color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                KeyframeAction("Copy selected", activeKeyframe != null) { copiedKeyframe = activeKeyframe }
                KeyframeAction("Paste at playhead", copiedKeyframe != null && canAdd && onPaste != null) {
                    copiedKeyframe?.let { onPaste?.invoke(it, playheadMs) }
                }
                KeyframeAction("Reset selected", activeKeyframe != null) {
                    activeKeyframe?.let { onUpdate(Keyframe.identity(it.timeMs, it.id).copy(saturation = 1f)) }
                }
                Text("Copy keeps all pin values. Paste creates or replaces the pin at the playhead.",
                    color = ApexPalette.TextTertiary, fontSize = 10.sp)
            }

            if (onBeatZoom != null) {
                Column(
                    Modifier.width(210.dp).fillMaxHeight().keyframePanelCard().padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Beat sync zoom", color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("Smooth zoom pulses on every beat. Uses detected beats, or the BPM grid when none are analysed.",
                        color = ApexPalette.TextTertiary, fontSize = 10.sp)
                    KeyframeAction("Beat Zoom In", enabled = true) {
                        onBeatZoom.invoke(BeatZoomDirection.ZOOM_IN)
                    }
                    KeyframeAction("Beat Zoom Out", enabled = true) {
                        onBeatZoom.invoke(BeatZoomDirection.ZOOM_OUT)
                    }
                }
            }

            if (activeKeyframe == null) {
                Column(Modifier.width(280.dp).fillMaxHeight().keyframePanelCard().padding(12.dp), verticalArrangement = Arrangement.Center) {
                    Text("No keyframes on this clip. Tap Add at the playhead to pin transform values.", color = ApexPalette.TextTertiary, fontSize = 12.sp)
                }
            } else {
                val sliderCard: @Composable (String, @Composable ColumnScope.() -> Unit) -> Unit = { title, content ->
                    Column(Modifier.width(280.dp).fillMaxHeight().keyframePanelCard().padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text("Changes set values at playhead", color = ApexPalette.TextTertiary, fontSize = 9.sp)
                        content()
                    }
                }
                if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.SCALE || propertyFilter == KeyframePropertyFilter.ROTATION) {
                    sliderCard("Transform") {
                        if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.SCALE) EnhancedKeyframeSlider(
                            label = "Scale", value = atPlayhead.scale, range = MediaClipPipScale.MIN..MediaClipPipScale.MAX, unit = "x", color = ApexPalette.TrackVideo,
                            quickChips = listOf(0.5f to "0.5x", 1f to "1x", 2f to "2x", 4f to "4x", 6f to "6x", 10f to "10x"), step = 0.05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.SCALE, it) })
                        if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.ROTATION) EnhancedKeyframeSlider(
                            label = "Rotation", value = atPlayhead.rotationDeg, range = -360f..360f, unit = "°", color = ApexPalette.NeonPurple,
                            quickChips = listOf(-180f to "-180°", -90f to "-90°", 0f to "0° Reset", 90f to "90°", 180f to "180°", 360f to "360°"), step = 5f, defaultValue = 0f,
                            onValueChange = { onUpsertParam(KeyframeParam.ROTATION, it) })
                    }
                }
                if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.POSITION) {
                    sliderCard("Position") {
                        val posRange = if (atPlayhead.scale > 1f) {
                            MediaClipPipScale.centerBoundsForScale(atPlayhead.scale)
                        } else -1f..1f
                        EnhancedKeyframeSlider(label = "X", value = atPlayhead.translateX, range = posRange, color = ApexPalette.NeonCyan,
                            quickChips = listOf(-0.5f to "Left", 0f to "Center", 0.5f to "Right"), step = 0.05f, defaultValue = 0f,
                            onValueChange = { onUpsertParam(KeyframeParam.TRANSLATE_X, it) })
                        EnhancedKeyframeSlider(label = "Y", value = atPlayhead.translateY, range = posRange, color = ApexPalette.NeonCyan,
                            quickChips = listOf(-0.5f to "Top", 0f to "Center", 0.5f to "Bottom"), step = 0.05f, defaultValue = 0f,
                            onValueChange = { onUpsertParam(KeyframeParam.TRANSLATE_Y, it) })
                    }
                }
                if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.OPACITY || propertyFilter == KeyframePropertyFilter.SATURATION) {
                    sliderCard("Appearance") {
                        if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.OPACITY) EnhancedKeyframeSlider(
                            label = "Opacity", value = atPlayhead.opacity, range = 0f..1f, unit = "%", displayMultiplier = 100f, color = ApexPalette.NeonEmerald,
                            quickChips = listOf(0f to "0% Fade", .25f to "25%", .5f to "50%", .75f to "75%", 1f to "100% Solid"), step = .05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.OPACITY, it) })
                        if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.SATURATION) EnhancedKeyframeSlider(
                            label = "Saturation", value = atPlayhead.saturation ?: 1f, range = 0f..3f, unit = "%", displayMultiplier = 100f, color = Color(0xFF22D3EE),
                            quickChips = listOf(0f to "0% B&W", .5f to "50%", 1f to "100% Normal", 1.5f to "150%", 2f to "200%"), step = .05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.SATURATION, it) })
                    }
                }
                if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.VOLUME) {
                    sliderCard("Audio") {
                        EnhancedKeyframeSlider(label = "Volume", value = atPlayhead.volume, range = 0f..1f, unit = "%", displayMultiplier = 100f, color = Color(0xFF10B981),
                            quickChips = listOf(0f to "Mute", .5f to "50%", 1f to "100%"), step = .05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.VOLUME, it) })
                    }
                }
                if (propertyFilter == KeyframePropertyFilter.ALL || propertyFilter == KeyframePropertyFilter.EFFECT) {
                    sliderCard("Effects") {
                        EnhancedKeyframeSlider(label = "Light Shift", value = atPlayhead.filterIntensity, range = 0f..2f, unit = "x", color = Color(0xFFFBBF24),
                            quickChips = listOf(0f to "Off", 1f to "Normal", 1.5f to "High"), step = .05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.FILTER_INTENSITY, it) })
                        EnhancedKeyframeSlider(label = "FX Intensity", value = atPlayhead.effectIntensity, range = 0f..1f, unit = "%", displayMultiplier = 100f, color = Color(0xFFF59E0B),
                            quickChips = listOf(0f to "0%", .5f to "50%", 1f to "100%"), step = .05f, defaultValue = 1f,
                            onValueChange = { onUpsertParam(KeyframeParam.EFFECT_INTENSITY, it) })
                    }
                }

                // The selected pin's interpolation and Bezier preview remain editable in their own sideways card.
                Column(Modifier.width(280.dp).fillMaxHeight().keyframePanelCard().padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Selected · ${TimeFormat.formatMs(activeKeyframe.timeMs)}", color = ApexPalette.NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Interpolation curve", color = ApexPalette.TextSecondary, fontSize = 10.sp)
                        Spacer(Modifier.weight(1f))
                        Text(curveLabel(activeKeyframe.curve), color = ApexPalette.NeonCyan, fontSize = 10.sp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        KeyframeSpeedPreset.entries.forEach { preset ->
                            val selected = preset.matches(activeKeyframe)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) ApexPalette.NeonCyan else Color(0xFF13131F))
                                    .border(
                                        1.dp,
                                        if (selected) ApexPalette.NeonCyan else ApexPalette.BorderGlass,
                                        RoundedCornerShape(6.dp)
                                    )
                                    .clickable { onUpdate(preset.applyTo(activeKeyframe)) }
                                    .testTag("keyframe-speed-${preset.name.lowercase()}")
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = preset.label,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(Color(0xFF13131F))
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(8.dp)).clickable { curveEditorOpen = true }.padding(8.dp)) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width; val h = size.height
                            drawLine(Color(0xFF2E2E3E), Offset(0f, h / 2f), Offset(w, h / 2f), 1f)
                            val path = Path()
                            for (i in 0..60) {
                                val t = i / 60f
                                val eased = curveProgress(activeKeyframe, t)
                                val px = t * w; val py = h - eased * h
                                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                            }
                            drawPath(path, theme.primary, style = Stroke(width = 2.5f))
                            drawCircle(theme.textPrimary, 4f, Offset(0f, h)); drawCircle(theme.primary, 4f, Offset(w, 0f))
                        }
                        Text("Curve badlo — tap karo", color = ApexPalette.TextSecondary, fontSize = 9.sp, modifier = Modifier.align(Alignment.TopStart))
                    }
                }
            }
        }
    }
    if (curveEditorOpen && activeKeyframe != null) {
        CurveEditorBottomSheet(
            keyframe = activeKeyframe,
            onPreview = onPreviewCurve,
            onCommit = { original, edited ->
                if (onCommitCurve != null) onCommitCurve(original, edited)
                else if (edited != original) onUpdate(edited)
            },
            onCancel = onPreviewCurve,
            onDismiss = {
                curveEditorOpen = false
                onCurveEditorDismiss()
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CurveEditorBottomSheet(
    keyframe: Keyframe,
    onPreview: (Keyframe) -> Unit,
    onCommit: (Keyframe, Keyframe) -> Unit,
    onCancel: (Keyframe) -> Unit,
    onDismiss: () -> Unit
) {
    val theme = ApexThemeTokens.current
    val original = remember(keyframe.id) { keyframe }
    var editing by remember(keyframe.id) { mutableStateOf(keyframe) }
    var activeHandle by remember(keyframe.id) { mutableStateOf(0) }
    val latestEditing by rememberUpdatedState(editing)
    val publishEdit by rememberUpdatedState<(Keyframe) -> Unit>({ updated ->
        editing = updated
        onPreview(updated)
    })
    val graphPaddingPx = with(LocalDensity.current) { 14.dp.toPx() }
    val handleRadiusPx = with(LocalDensity.current) { 12.dp.toPx() }
    val hitRadiusPx = with(LocalDensity.current) { 26.dp.toPx() }
    val curves = KeyframeCurve.values().toList()

    ModalBottomSheet(
        onDismissRequest = {
            if (editing != original) onCancel(original)
            onDismiss()
        },
        containerColor = ApexPalette.BgElevated,
        contentColor = ApexPalette.TextPrimary,
        modifier = Modifier.testTag("curve-editor-bottom-sheet")
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Curve — speed graph", color = ApexPalette.TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                "Gol handle ko drag karo — speed tez/dheemi hogi. Preview live badlega, Done dabane par is keyframe segment par lag jayega.",
                color = ApexPalette.TextSecondary, fontSize = 12.sp
            )
            Box(
                Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(10.dp))
                    .background(ApexPalette.BgBase).border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(10.dp))
            ) {
                Canvas(
                    Modifier.fillMaxSize().testTag("curve-editor-graph")
                        .pointerInput(keyframe.id) {
                            detectDragGestures(
                                onDragStart = { touch ->
                                    // Prince fix: handle kahin se bhi pakro —
                                    // qareeb wala handle chalega, curve khud
                                    // BEZIER ho jayegi (pehle linear par drag
                                    // bilkul kaam nahi karta tha).
                                    val viewport = CurveGraphViewport(
                                        size.width.toFloat(), size.height.toFloat(), graphPaddingPx, graphPaddingPx
                                    )
                                    val controls = latestEditing.bezierControls()
                                    val first = viewport.point(controls.cp1X, controls.cp1Y)
                                    val second = viewport.point(controls.cp2X, controls.cp2Y)
                                    activeHandle =
                                        if ((touch - first).getDistance() <= (touch - second).getDistance()) 1 else 2
                                    if (latestEditing.curve != KeyframeCurve.BEZIER) {
                                        publishEdit(
                                            latestEditing.copy(
                                                curve = KeyframeCurve.BEZIER,
                                                bezierCp1X = controls.cp1X, bezierCp1Y = controls.cp1Y,
                                                bezierCp2X = controls.cp2X, bezierCp2Y = controls.cp2Y
                                            )
                                        )
                                    }
                                },
                                onDrag = { change, _ ->
                                    if (activeHandle != 0) {
                                        change.consume()
                                        val viewport = CurveGraphViewport(
                                            size.width.toFloat(), size.height.toFloat(), graphPaddingPx, graphPaddingPx
                                        )
                                        val position = viewport.values(change.position)
                                        val controls = latestEditing.bezierControls()
                                        val updated = if (activeHandle == 1) {
                                            latestEditing.copy(
                                                curve = KeyframeCurve.BEZIER,
                                                bezierCp1X = position.x.coerceIn(0f, 1f),
                                                bezierCp1Y = position.y.coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX),
                                                bezierCp2X = controls.cp2X,
                                                bezierCp2Y = controls.cp2Y
                                            )
                                        } else {
                                            latestEditing.copy(
                                                curve = KeyframeCurve.BEZIER,
                                                bezierCp1X = controls.cp1X,
                                                bezierCp1Y = controls.cp1Y,
                                                bezierCp2X = position.x.coerceIn(0f, 1f),
                                                bezierCp2Y = position.y.coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX)
                                            )
                                        }
                                        publishEdit(updated)
                                    }
                                },
                                onDragEnd = { activeHandle = 0 },
                                onDragCancel = { activeHandle = 0 }
                            )
                        }
                ) {
                    val viewport = CurveGraphViewport(size.width, size.height, graphPaddingPx, graphPaddingPx)
                    val bottomLeft = viewport.point(0f, 0f)
                    val topRight = viewport.point(1f, 1f)
                    val gridColor = theme.border.copy(alpha = 0.55f)
                    for (index in 0..4) {
                        val fraction = index / 4f
                        val x = viewport.point(fraction, 0f).x
                        val y = viewport.point(0f, fraction).y
                        drawLine(gridColor, Offset(x, topRight.y), Offset(x, bottomLeft.y), 1f)
                        drawLine(gridColor, Offset(viewport.left, y), Offset(viewport.right, y), 1f)
                    }
                    drawLine(theme.textSecondary.copy(alpha = 0.7f), Offset(viewport.left, bottomLeft.y), Offset(viewport.right, bottomLeft.y), 1.4f)
                    drawLine(theme.textSecondary.copy(alpha = 0.7f), Offset(viewport.left, topRight.y), Offset(viewport.right, topRight.y), 1.4f)

                    val path = Path()
                    for (index in 0..80) {
                        val t = index / 80f
                        val point = viewport.point(t, curveProgress(editing, t))
                        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
                    }
                    drawPath(path, theme.primary, style = Stroke(width = 3f))

                    run {
                        val controls = editing.bezierControls()
                        val cp1 = viewport.point(controls.cp1X, controls.cp1Y)
                        val cp2 = viewport.point(controls.cp2X, controls.cp2Y)
                        drawLine(theme.secondary.copy(alpha = 0.85f), bottomLeft, cp1, 1.5f)
                        drawLine(ApexPalette.NeonEmerald.copy(alpha = 0.85f), topRight, cp2, 1.5f)
                        drawCircle(theme.secondary, handleRadiusPx, cp1)
                        drawCircle(ApexPalette.NeonEmerald, handleRadiusPx, cp2)
                    }
                    drawCircle(Color.White, 5.dp.toPx(), bottomLeft)
                    drawCircle(theme.primary, 5.dp.toPx(), topRight)
                }
            }
            Text(
                "Dono gol handle drag karo (kahin se bhi pakro, qareeb wala chalega). Upar = tez, neeche = dheema.",
                color = ApexPalette.TextTertiary, fontSize = 10.sp
            )
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                curves.forEach { curve ->
                    val active = curve == editing.curve
                    Box(
                        Modifier.width(82.dp).clip(RoundedCornerShape(8.dp))
                            .background(if (active) ApexPalette.NeonCyan.copy(alpha = .2f) else ApexPalette.BgBase)
                            .border(1.dp, if (active) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                            .clickable { publishEdit(editing.copy(curve = curve)) }
                            .testTag("curve-option-${curve.name.lowercase()}")
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(curveLabel(curve), color = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary,
                            fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
                    }
                }
            }
            Text(
                "Graph presets",
                color = Color(0xFF8E9BB5),
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EasingPresets.all.forEach { preset ->
                    val active = editing.curve == KeyframeCurve.BEZIER &&
                        kotlin.math.abs((editing.bezierCp1X ?: Float.NaN) - preset.cp1X) < 0.001f &&
                        kotlin.math.abs((editing.bezierCp1Y ?: Float.NaN) - preset.cp1Y) < 0.001f &&
                        kotlin.math.abs((editing.bezierCp2X ?: Float.NaN) - preset.cp2X) < 0.001f &&
                        kotlin.math.abs((editing.bezierCp2Y ?: Float.NaN) - preset.cp2Y) < 0.001f
                    Box(
                        Modifier
                            .width(82.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) ApexPalette.NeonCyan else ApexPalette.BgBase)
                            .border(1.dp, if (active) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                            .clickable {
                                publishEdit(
                                    editing.copy(
                                        curve = KeyframeCurve.BEZIER,
                                        bezierCp1X = preset.cp1X,
                                        bezierCp1Y = preset.cp1Y,
                                        bezierCp2X = preset.cp2X,
                                        bezierCp2Y = preset.cp2Y
                                    )
                                )
                            }
                            .testTag("easing-preset-${preset.id}")
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            preset.label,
                            color = if (active) Color.Black else Color.White,
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(ApexPalette.BgBase)
                        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(8.dp))
                        .clickable {
                            publishEdit(editing.copy(
                                curve = KeyframeCurve.LINEAR,
                                bezierCp1X = null, bezierCp1Y = null,
                                bezierCp2X = null, bezierCp2Y = null
                            ))
                        }.padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("curve-reset")
                ) {
                    Text("Reset curve", color = ApexPalette.TextSecondary, fontSize = 12.sp)
                }
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(ApexPalette.NeonPurple.copy(alpha = 0.18f))
                        .border(1.dp, ApexPalette.NeonPurple.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                        .clickable {
                            if (editing != original) onCommit(original, editing)
                            onDismiss()
                        }.padding(horizontal = 22.dp, vertical = 10.dp)
                        .testTag("curve-done"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Done", color = ApexPalette.NeonPurple, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private const val BEZIER_Y_MIN = -0.35f
private const val BEZIER_Y_MAX = 1.35f

private data class BezierControls(val cp1X: Float, val cp1Y: Float, val cp2X: Float, val cp2Y: Float)

private fun Keyframe.bezierControls(): BezierControls {
    val custom = bezierCp1X?.isFinite() == true && bezierCp1Y?.isFinite() == true &&
        bezierCp2X?.isFinite() == true && bezierCp2Y?.isFinite() == true
    return if (custom) {
        BezierControls(
            bezierCp1X!!.coerceIn(0f, 1f), bezierCp1Y!!.coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX),
            bezierCp2X!!.coerceIn(0f, 1f), bezierCp2Y!!.coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX)
        )
    } else {
        BezierControls(1f / 3f, 0f, 2f / 3f, 1f)
    }
}

private data class CurveGraphViewport(
    val width: Float,
    val height: Float,
    val horizontalPadding: Float,
    val verticalPadding: Float
) {
    val left: Float get() = horizontalPadding.coerceAtMost(width * 0.4f)
    val right: Float get() = (width - horizontalPadding).coerceAtLeast(left + 1f)
    val top: Float get() = verticalPadding.coerceAtMost(height * 0.4f)
    val bottom: Float get() = (height - verticalPadding).coerceAtLeast(top + 1f)

    fun point(x: Float, y: Float): Offset = Offset(
        x = left + x.coerceIn(0f, 1f) * (right - left),
        y = top + (BEZIER_Y_MAX - y.coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX)) /
            (BEZIER_Y_MAX - BEZIER_Y_MIN) * (bottom - top)
    )

    fun values(position: Offset): Offset = Offset(
        x = ((position.x - left) / (right - left)).coerceIn(0f, 1f),
        y = (BEZIER_Y_MAX - (position.y - top) / (bottom - top) * (BEZIER_Y_MAX - BEZIER_Y_MIN))
            .coerceIn(BEZIER_Y_MIN, BEZIER_Y_MAX)
    )
}

private fun curveLabel(curve: KeyframeCurve): String = when (curve) {
    KeyframeCurve.LINEAR -> "Linear"
    KeyframeCurve.BEZIER -> "Bezier"
    KeyframeCurve.EASE_IN -> "Ease In"
    KeyframeCurve.EASE_OUT -> "Ease Out"
    KeyframeCurve.EASE_IN_OUT -> "Ease In-Out"
    KeyframeCurve.HOLD -> "Hold"
    KeyframeCurve.SPRING -> "Spring"
    KeyframeCurve.OVERSHOOT -> "Overshoot"
    KeyframeCurve.BOUNCE -> "Bounce"
    KeyframeCurve.ELASTIC -> "Elastic"
    KeyframeCurve.CUBE_IN -> "Cube In"
    KeyframeCurve.CUBE_OUT -> "Cube Out"
    KeyframeCurve.CUBE_IN_OUT -> "Cube In-Out"
}

private fun curveProgress(keyframe: Keyframe, fraction: Float): Float = KeyframeCurveMath.evaluate(
    fraction,
    keyframe.curve,
    keyframe.bezierCp1X,
    keyframe.bezierCp1Y,
    keyframe.bezierCp2X,
    keyframe.bezierCp2Y
)

@Composable
private fun KeyframeAction(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(7.dp))
            .background(if (enabled) ApexPalette.NeonPurple.copy(alpha = .25f) else ApexPalette.BgElevated)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (enabled) ApexPalette.TextPrimary else ApexPalette.TextTertiary, fontSize = 11.sp)
    }
}

@Composable
private fun Modifier.keyframePanelCard(): Modifier = this
    .clip(RoundedCornerShape(11.dp))
    .background(ApexPalette.BgBase)
    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(11.dp))

@Composable
private fun EnhancedKeyframeSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String = "",
    displayMultiplier: Float = 1f,
    color: Color,
    quickChips: List<Pair<Float, String>> = emptyList(),
    step: Float = 0.05f,
    defaultValue: Float = 1f,
    onValueChange: (Float) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
    ) {
        // Label + Decrement + Slider + Increment + Value + Reset
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                color = ApexPalette.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(68.dp)
            )

            // Step Nudge -
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1E2232))
                    .border(1.dp, Color(0xFF2E344A), RoundedCornerShape(4.dp))
                    .clickable {
                        val next = (value - step).coerceIn(range.start, range.endInclusive)
                        onValueChange(next)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Remove, contentDescription = "Step Down", tint = Color(0xFFCBD5E1), modifier = Modifier.size(12.dp))
            }

            Spacer(Modifier.width(4.dp))

            Slider(
                value = value,
                onValueChange = onValueChange,
                valueRange = range,
                colors = SliderDefaults.colors(
                    thumbColor = color,
                    activeTrackColor = color,
                    inactiveTrackColor = ApexPalette.BorderGlass
                ),
                modifier = Modifier.weight(1f)
            )

            Spacer(Modifier.width(4.dp))

            // Step Nudge +
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFF1E2232))
                    .border(1.dp, Color(0xFF2E344A), RoundedCornerShape(4.dp))
                    .clickable {
                        val next = (value + step).coerceIn(range.start, range.endInclusive)
                        onValueChange(next)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Add, contentDescription = "Step Up", tint = Color(0xFFCBD5E1), modifier = Modifier.size(12.dp))
            }

            Spacer(Modifier.width(6.dp))

            // Formatted Value Display
            val formatted = if (displayMultiplier != 1f) {
                "${(value * displayMultiplier).toInt()}$unit"
            } else if (unit == "°") {
                "${value.toInt()}$unit"
            } else {
                "${String.format(java.util.Locale.US, "%.2f", value)}$unit"
            }
            Text(
                text = formatted,
                color = color,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                modifier = Modifier.width(46.dp)
            )

            // Reset to Default button
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .clickable { onValueChange(defaultValue) },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset", tint = Color(0xFF64748B), modifier = Modifier.size(13.dp))
            }
        }

        // Quick Preset Chips
        if (quickChips.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 68.dp, top = 2.dp, bottom = 4.dp)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                quickChips.forEach { (chipVal, chipLabel) ->
                    val isChipActive = kotlin.math.abs(value - chipVal) < 0.02f
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isChipActive) color.copy(alpha = 0.25f) else Color(0xFF161924))
                            .border(1.dp, if (isChipActive) color else Color(0xFF262C3E), RoundedCornerShape(4.dp))
                            .clickable { onValueChange(chipVal) }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = chipLabel,
                            color = if (isChipActive) color else Color(0xFF94A3B8),
                            fontSize = 9.sp,
                            fontWeight = if (isChipActive) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}
