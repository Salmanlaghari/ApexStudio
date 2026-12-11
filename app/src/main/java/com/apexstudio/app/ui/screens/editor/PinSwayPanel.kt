package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.PinSwayMath
import com.apexstudio.app.domain.model.PinSwaySettings
import com.apexstudio.app.domain.model.PinSwayStyle
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Pin & Sway sheet. Plain words only: pins, sway styles, "how much
 * movement", "move over time". No keyframe/mesh/warp jargon — the
 * user taps the picture, picks how it should move, and watches it play.
 */
@Composable
fun PinSwayPanel(
    settings: PinSwaySettings?,
    selectedPinId: String?,
    moveOverTime: Boolean,
    isPlaying: Boolean,
    onSelectPin: (String?) -> Unit,
    onStyle: (PinSwayStyle) -> Unit,
    onAmount: (Float, Boolean) -> Unit,
    onSpeed: (Float, Boolean) -> Unit,
    onMoveOverTime: (Boolean) -> Unit,
    onRemovePin: () -> Unit,
    onClearPins: () -> Unit,
    onClearSpots: () -> Unit,
    onPreviewToggle: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .heightIn(max = 430.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    "Pin & Sway",
                    color = ApexPalette.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "Pin parts of the picture and make them sway gently.",
                    color = ApexPalette.TextPrimary.copy(alpha = 0.62f),
                    fontSize = 11.sp
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Default.Close,
                    contentDescription = "Close Pin and Sway",
                    tint = ApexPalette.TextSecondary.copy(alpha = 0.75f)
                )
            }
        }

        if (settings == null) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Add a video clip to the timeline first, then come back here " +
                    "to pin parts of it. Photo and overlay layers are not " +
                    "supported yet.",
                color = ApexPalette.TextPrimary.copy(alpha = 0.72f),
                fontSize = 12.sp
            )
            return@Column
        }

        val pins = settings.pins
        val selectedIndex = pins.indexOfFirst { it.id == selectedPinId }
        val selectedPin = pins.getOrNull(selectedIndex)

        Spacer(Modifier.height(8.dp))
        Text(
            when {
                pins.isEmpty() -> "Tap the picture above to drop your first pin."
                moveOverTime ->
                    "Move the time slider, then drag the chosen pin. " +
                        "It will glide between the spots you leave."
                else -> "Tap the picture to add a pin. Drag a pin to move it. " +
                    "Tap a pin to choose it."
            },
            color = ApexPalette.TextPrimary.copy(alpha = 0.72f),
            fontSize = 12.sp
        )

        if (pins.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                pins.forEachIndexed { index, pin ->
                    val selected = pin.id == selectedPinId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                                else ApexPalette.BgElevated
                            )
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onSelectPin(pin.id) }
                            .semantics { contentDescription = "Choose pin ${index + 1}" }
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Text(
                            "Pin ${index + 1}",
                            color = if (selected) MaterialTheme.colorScheme.primary
                            else ApexPalette.TextPrimary.copy(alpha = 0.82f),
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
            if (pins.size >= PinSwaySettings.MAX_PINS) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "That's the most pins one clip can hold (${PinSwaySettings.MAX_PINS}).",
                    color = ApexPalette.TextPrimary.copy(alpha = 0.56f),
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(12.dp))
            Text(
                if (selectedPin != null) "How should Pin ${selectedIndex + 1} move?"
                else "How should the pins move?",
                color = ApexPalette.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                PinSwayStyle.entries.forEach { style ->
                    val selected = selectedPin?.style == style
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (selected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.18f)
                                else ApexPalette.BgElevated
                            )
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable { onStyle(style) }
                            .semantics { contentDescription = "Sway style ${style.label}" }
                            .padding(horizontal = 11.dp, vertical = 8.dp)
                    ) {
                        Text(
                            style.label,
                            color = if (selected) MaterialTheme.colorScheme.secondary
                            else ApexPalette.TextPrimary.copy(alpha = 0.82f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
            val shownStyle = selectedPin?.style
            if (shownStyle != null) {
                Spacer(Modifier.height(5.dp))
                Text(
                    shownStyle.plainLine + ". Tap a style and it plays so you can see it.",
                    color = ApexPalette.TextPrimary.copy(alpha = 0.56f),
                    fontSize = 11.sp
                )
            }

            Spacer(Modifier.height(8.dp))
            PinSwaySliderRow(
                label = "How much movement",
                valueLabel = when {
                    settings.amount < 0.34f -> "Soft"
                    settings.amount < 0.72f -> "Medium"
                    else -> "Strong"
                },
                value = settings.amount,
                valueRange = 0f..1f,
                onValueChange = { onAmount(it, false) },
                onValueChangeFinished = { onAmount(settings.amount, true) }
            )
            PinSwaySliderRow(
                label = "Speed",
                valueLabel = when {
                    settings.speed < 0.8f -> "Slow"
                    settings.speed < 1.35f -> "Normal"
                    else -> "Fast"
                },
                value = settings.speed,
                valueRange = PinSwaySettings.MIN_SPEED..PinSwaySettings.MAX_SPEED,
                onValueChange = { onSpeed(it, false) },
                onValueChangeFinished = { onSpeed(settings.speed, true) }
            )

            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Move pin over time",
                        color = ApexPalette.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Leave the pin in different spots at different moments; " +
                            "it glides between them.",
                        color = ApexPalette.TextPrimary.copy(alpha = 0.56f),
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = moveOverTime,
                    onCheckedChange = onMoveOverTime,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.primary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                    )
                )
            }

            if (selectedPin != null && selectedPin.spots.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Pin ${selectedIndex + 1} remembers ${selectedPin.spots.size} " +
                            if (selectedPin.spots.size == 1) "spot" else "spots",
                        color = ApexPalette.TextPrimary.copy(alpha = 0.72f),
                        fontSize = 11.sp
                    )
                    OutlinedButton(onClick = onClearSpots) {
                        Text("Forget spots", fontSize = 11.sp)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onPreviewToggle) {
                    Icon(
                        if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.size(4.dp))
                    Text(if (isPlaying) "Pause" else "Preview", fontSize = 11.sp)
                }
                if (selectedPin != null) {
                    OutlinedButton(onClick = onRemovePin) {
                        Icon(
                            Icons.Default.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.size(4.dp))
                        Text("Remove pin", fontSize = 11.sp)
                    }
                }
                OutlinedButton(onClick = onClearPins) {
                    Text("Remove all", fontSize = 11.sp)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        Text(
            "Works on video clips. Photo and overlay layers are not supported yet.",
            color = ApexPalette.TextPrimary.copy(alpha = 0.45f),
            fontSize = 10.sp
        )
    }
}

@Composable
private fun PinSwaySliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit
) {
    Column {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = ApexPalette.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(valueLabel, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            modifier = Modifier.height(38.dp),
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}

/**
 * Pins drawn on the picture while the sheet is open. Tap empty picture
 * to add a pin, tap a pin to choose it, drag a pin to move it (or, in
 * "move over time" mode, to leave it in a spot at this moment).
 * Markers sit at the same [PinSwayMath] positions the warp uses, so
 * the marker rides the part of the picture it is pulling.
 */
@Composable
fun PinSwayCanvas(
    settings: PinSwaySettings,
    selectedPinId: String?,
    clipLocalMs: Long,
    onAddPin: (Float, Float) -> Unit,
    onSelectPin: (String?) -> Unit,
    onDragStart: () -> Unit,
    onDragPin: (pinId: String, x: Float, y: Float, persist: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentSettings by rememberUpdatedState(settings)
    val currentClipLocalMs by rememberUpdatedState(clipLocalMs)
    val currentOnAddPin by rememberUpdatedState(onAddPin)
    val currentOnSelectPin by rememberUpdatedState(onSelectPin)
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragPin by rememberUpdatedState(onDragPin)
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .semantics {
                contentDescription = "Pin and Sway picture. Tap to add a pin, drag a pin to move it."
            }
            .pointerInput(Unit) {
                val hitRadiusPx = 56.dp.toPx()
                awaitPointerEventScope {
                    while (true) {
                        val down = awaitPointerEvent().changes
                            .firstOrNull { it.pressed && !it.previousPressed }
                            ?: continue
                        // Consume the whole gesture: a tap here drops a
                        // pin, it must not also trigger tap-to-select /
                        // quick-controls on the preview underneath.
                        down.consume()
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        val frames = PinSwayMath.framesAt(
                            currentSettings, currentClipLocalMs
                        )
                        val candidateIndex = frames.indices.minByOrNull { i ->
                            val dx = frames[i].x * width - down.position.x
                            val dy = frames[i].y * height - down.position.y
                            dx * dx + dy * dy
                        }?.takeIf { i ->
                            val dx = frames[i].x * width - down.position.x
                            val dy = frames[i].y * height - down.position.y
                            dx * dx + dy * dy <= hitRadiusPx * hitRadiusPx
                        }
                        val candidateId = candidateIndex?.let {
                            currentSettings.pins.getOrNull(it)?.id
                        }
                        var dragging = false
                        var lastPosition = down.position
                        var up = false
                        while (!up) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id }
                                ?: break
                            lastPosition = change.position
                            change.consume()
                            if (!change.pressed) {
                                up = true
                            } else if (candidateId != null) {
                                val moved = (change.position - down.position).getDistance()
                                if (!dragging && moved > viewConfiguration.touchSlop) {
                                    dragging = true
                                    currentOnSelectPin(candidateId)
                                    currentOnDragStart()
                                }
                                if (dragging) {
                                    currentOnDragPin(
                                        candidateId,
                                        (change.position.x / width).coerceIn(0f, 1f),
                                        (change.position.y / height).coerceIn(0f, 1f),
                                        false
                                    )
                                }
                            }
                        }
                        val nx = (lastPosition.x / width).coerceIn(0f, 1f)
                        val ny = (lastPosition.y / height).coerceIn(0f, 1f)
                        when {
                            dragging && candidateId != null ->
                                currentOnDragPin(candidateId, nx, ny, true)
                            candidateId != null -> currentOnSelectPin(candidateId)
                            else -> currentOnAddPin(nx, ny)
                        }
                    }
                }
            }
    ) {
        val frames = PinSwayMath.framesAt(settings, clipLocalMs)
        settings.pins.forEachIndexed { index, pin ->
            val frame = frames.getOrNull(index) ?: return@forEachIndexed
            val centre = Offset(frame.x * size.width, frame.y * size.height)
            val selected = pin.id == selectedPinId
            // Home spot marker when the pin is away from home (swaying
            // or travelling), so the user can see where it belongs.
            val home = Offset(pin.x * size.width, pin.y * size.height)
            if ((centre - home).getDistance() > 6.dp.toPx()) {
                drawLine(
                    color = Color.White.copy(alpha = 0.55f),
                    start = home,
                    end = centre,
                    strokeWidth = 1.5.dp.toPx()
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.8f),
                    radius = 3.dp.toPx(),
                    center = home
                )
            }
            if (selected) {
                drawCircle(
                    color = primary.copy(alpha = 0.30f),
                    radius = 24.dp.toPx(),
                    center = centre
                )
            }
            drawCircle(
                color = if (selected) primary else secondary,
                radius = if (selected) 15.dp.toPx() else 13.dp.toPx(),
                center = centre
            )
            drawCircle(
                color = Color.White,
                radius = if (selected) 15.dp.toPx() else 13.dp.toPx(),
                center = centre,
                style = Stroke(width = 2.dp.toPx())
            )
            drawContext.canvas.nativeCanvas.apply {
                val paint = android.graphics.Paint().apply {
                    color = android.graphics.Color.WHITE
                    textSize = 13.dp.toPx()
                    isFakeBoldText = true
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                drawText(
                    "${index + 1}",
                    centre.x,
                    centre.y - (paint.descent() + paint.ascent()) / 2f,
                    paint
                )
            }
        }
    }
}
