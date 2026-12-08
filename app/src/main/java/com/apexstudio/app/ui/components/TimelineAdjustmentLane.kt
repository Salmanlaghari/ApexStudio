package com.apexstudio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.AdjustmentLayerClip
import kotlin.math.roundToLong

/** Height of one adjustment-lane sub-row. */
internal const val ADJUSTMENT_LANE_ROW_HEIGHT_DP = 26

/**
 * Row compaction for the adjustment lane: layers are assigned rows greedily
 * in list order (index 0 = bottom of the grade stack). Non-overlapping layers
 * share a row; overlapping layers stack into additional rows. Returns the row
 * index per layer (parallel to [layers]).
 */
fun adjustmentLaneRowIndices(layers: List<AdjustmentLayerClip>): List<Int> {
    val rowEnds = mutableListOf<Long>()
    return layers.map { layer ->
        var row = rowEnds.indexOfFirst { end -> layer.timelineOffsetMs >= end }
        if (row < 0) {
            rowEnds.add(layer.endMs)
            row = rowEnds.lastIndex
        } else {
            rowEnds[row] = layer.endMs
        }
        row
    }
}

fun adjustmentLaneRowCount(layers: List<AdjustmentLayerClip>): Int =
    (adjustmentLaneRowIndices(layers).maxOrNull() ?: -1) + 1

private enum class AdjDragMode { MOVE, TRIM_START, TRIM_END }

/**
 * The dedicated adjustment lane, rendered above the video tracks inside the
 * timeline's scrollable track area (same `msToDp` scale as clips).
 * Blocks: tap = select; drag body = move; drag edges (12dp) = trim.
 * Locked blocks ignore drags but stay selectable for inspection.
 */
@Composable
fun TimelineAdjustmentLane(
    layers: List<AdjustmentLayerClip>,
    hiddenLayerIds: Set<String>,
    lockedLayerIds: Set<String>,
    selectedLayerId: String?,
    msToDp: Float,
    onSelectLayer: (String) -> Unit,
    onMoveLayer: (String, Long) -> Unit,
    onTrimLayer: (String, Long, Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    val rowIndices = remember(layers) { adjustmentLaneRowIndices(layers) }
    val rowCount = (rowIndices.maxOrNull() ?: -1) + 1
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height((rowCount * ADJUSTMENT_LANE_ROW_HEIGHT_DP + 4).dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1B1035))
            .semantics { contentDescription = "Adjustment lane" }
    ) {
        Text(
            text = "ADJUSTMENT",
            color = Color(0xFFB79CFF),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(start = 6.dp, top = 2.dp)
        )
        layers.forEachIndexed { index, layer ->
            val row = rowIndices.getOrElse(index) { 0 }
            AdjustmentLayerBlock(
                layer = layer,
                isHidden = layer.id in hiddenLayerIds,
                isLocked = layer.id in lockedLayerIds,
                isSelected = layer.id == selectedLayerId,
                msToDp = msToDp,
                density = density,
                topDp = row * ADJUSTMENT_LANE_ROW_HEIGHT_DP + 2,
                onSelect = { onSelectLayer(layer.id) },
                onMove = { offsetMs -> onMoveLayer(layer.id, offsetMs) },
                onTrim = { offsetMs, durationMs -> onTrimLayer(layer.id, offsetMs, durationMs) }
            )
        }
    }
}

@Composable
private fun AdjustmentLayerBlock(
    layer: AdjustmentLayerClip,
    isHidden: Boolean,
    isLocked: Boolean,
    isSelected: Boolean,
    msToDp: Float,
    density: Float,
    topDp: Int,
    onSelect: () -> Unit,
    onMove: (Long) -> Unit,
    onTrim: (Long, Long) -> Unit
) {
    var dragMode by remember { mutableStateOf<AdjDragMode?>(null) }
    var dragAccumPx by remember { mutableStateOf(0f) }
    val startX = (layer.timelineOffsetMs * msToDp).dp
    val widthDp = ((layer.durationMs * msToDp).dp).coerceAtLeast(24.dp)
    val borderColor = when {
        isSelected -> Color(0xFFD6C2FF)
        isHidden -> Color(0xFF5A4A86)
        else -> Color(0xFF8B6FE8)
    }
    Box(
        modifier = Modifier
            .offset(x = startX, y = topDp.dp)
            .width(widthDp)
            .height((ADJUSTMENT_LANE_ROW_HEIGHT_DP - 4).dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (layer.enabled) Color(0xFF6D4BD8).copy(alpha = if (isHidden) 0.25f else 0.75f)
                else Color(0xFF4A4458).copy(alpha = 0.6f)
            )
            .border(
                if (isSelected) 2.dp else 1.dp,
                borderColor,
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onSelect)
            .then(
                if (isLocked) Modifier else Modifier.pointerInput(layer.id, msToDp) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            val edgePx = 12.dp.toPx()
                            dragMode = when {
                                offset.x <= edgePx -> AdjDragMode.TRIM_START
                                offset.x >= size.width - edgePx -> AdjDragMode.TRIM_END
                                else -> AdjDragMode.MOVE
                            }
                            dragAccumPx = 0f
                            onSelect()
                        },
                        onDragEnd = {
                            val deltaMs = if (msToDp > 0f && density > 0f) {
                                (dragAccumPx / (msToDp * density)).roundToLong()
                            } else 0L
                            when (dragMode) {
                                AdjDragMode.MOVE -> onMove(layer.timelineOffsetMs + deltaMs)
                                AdjDragMode.TRIM_START -> {
                                    val newOffset = (layer.timelineOffsetMs + deltaMs)
                                        .coerceIn(0L, layer.endMs - 100L)
                                    onTrim(newOffset, layer.endMs - newOffset)
                                }
                                AdjDragMode.TRIM_END -> onTrim(
                                    layer.timelineOffsetMs,
                                    (layer.durationMs + deltaMs).coerceAtLeast(100L)
                                )
                                null -> Unit
                            }
                            dragMode = null
                            dragAccumPx = 0f
                        },
                        onDragCancel = {
                            dragMode = null
                            dragAccumPx = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragAccumPx += dragAmount.x
                        }
                    )
                }
            )
            .padding(horizontal = 6.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = layer.name,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (isLocked) {
                Icon(
                    Icons.Default.Lock,
                    contentDescription = "Locked",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp).padding(start = 3.dp)
                )
            }
            if (isHidden) {
                Icon(
                    Icons.Default.VisibilityOff,
                    contentDescription = "Hidden",
                    tint = Color.White,
                    modifier = Modifier.size(11.dp).padding(start = 3.dp)
                )
            }
        }
    }
}
