package com.apexstudio.app.ui.components

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.apexstudio.app.domain.model.DashMagnifier
import kotlin.math.roundToLong

/** Height of one Dash Magnifier lane sub-row (same rhythm as adjustment). */
internal const val DASH_LANE_ROW_HEIGHT_DP = 32

fun dashLaneRowCount(segments: List<DashMagnifier.Segment>): Int =
    timelineLaneRowCount(
        timelineLaneRowIndices(
            segments.map { TimelineLaneSpan(it.projectStartMs, it.projectEndMs) }
        )
    )

private enum class DashDragMode { MOVE, TRIM_START, TRIM_END }

/**
 * The Dash Magnifier lane: one purple, trimmable segment per dash effect
 * row, sitting with the other effect lanes below the main strip.
 * Tap = select + open Adjust; drag body = move inside its clip;
 * drag edges (12dp) = trim. The segment is a view of the clip's ranged
 * workspace-effect row — trimming here rewrites that row's source range,
 * so preview and export follow exactly.
 */
@Composable
fun TimelineDashMagnifierLane(
    segments: List<DashMagnifier.Segment>,
    selectedClipId: String?,
    selectedEffectIndex: Int,
    msToDp: Float,
    onSelectSegment: (clipId: String, effectIndex: Int) -> Unit,
    onMoveSegment: (clipId: String, effectIndex: Int, deltaSourceMs: Long) -> Unit,
    onTrimSegment: (clipId: String, effectIndex: Int, startMs: Long, endMs: Long) -> Unit,
    onScrub: (Long) -> Unit = {},
    onScrubActiveChange: (Boolean) -> Unit = {},
    visibleWindowProvider: () -> Pair<Int, Int> = { 0 to 0 },
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    var trimBubble by remember { mutableStateOf<LaneTrimBubble?>(null) }
    val rowIndices = remember(segments) {
        timelineLaneRowIndices(
            segments.map { TimelineLaneSpan(it.projectStartMs, it.projectEndMs) }
        )
    }
    val rowCount = timelineLaneRowCount(rowIndices)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height((rowCount * DASH_LANE_ROW_HEIGHT_DP + 4).dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1B1035))
            .semantics { contentDescription = "Dash Magnifier lane" }
            .testTag("timeline-dash-lane")
    ) {
        segments.forEachIndexed { index, segment ->
            val row = rowIndices.getOrElse(index) { 0 }
            DashSegmentBlock(
                segment = segment,
                isSelected = segment.clipId == selectedClipId &&
                    segment.effectIndex == selectedEffectIndex,
                msToDp = msToDp,
                density = density,
                topDp = row * DASH_LANE_ROW_HEIGHT_DP + 2,
                onSelect = { onSelectSegment(segment.clipId, segment.effectIndex) },
                onMove = { deltaSourceMs ->
                    onMoveSegment(segment.clipId, segment.effectIndex, deltaSourceMs)
                },
                onTrim = { startMs, endMs ->
                    onTrimSegment(segment.clipId, segment.effectIndex, startMs, endMs)
                },
                onScrub = onScrub,
                onScrubActiveChange = onScrubActiveChange,
                onTrimBubble = { trimBubble = it },
                onTrimBubbleEnd = { trimBubble = null }
            )
        }
        trimBubble?.let { bubble ->
            TrimDurationBubble(
                durationMs = bubble.durationMs,
                deltaMs = bubble.deltaMs,
                anchorLeft = trimBubbleAnchorLeft(
                    bubble.edgeMs * msToDp * density,
                    visibleWindowProvider(),
                    isStartEdge = bubble.isStartEdge
                ),
                modifier = Modifier
                    .offset(
                        x = (bubble.edgeMs * msToDp).dp,
                        y = (bubble.topYDp - 20).dp
                    )
                    .zIndex(50f)
            )
        }
    }
}

@Composable
private fun DashSegmentBlock(
    segment: DashMagnifier.Segment,
    isSelected: Boolean,
    msToDp: Float,
    density: Float,
    topDp: Int,
    onSelect: () -> Unit,
    onMove: (Long) -> Unit,
    onTrim: (Long, Long) -> Unit,
    onScrub: (Long) -> Unit,
    onScrubActiveChange: (Boolean) -> Unit,
    onTrimBubble: (LaneTrimBubble) -> Unit,
    onTrimBubbleEnd: () -> Unit
) {
    var dragMode by remember { mutableStateOf<DashDragMode?>(null) }
    var dragAccumPx by remember { mutableStateOf(0f) }
    val effect = segment.effect
    val projectDurationMs = (segment.projectEndMs - segment.projectStartMs).coerceAtLeast(1L)
    val sourceDurationMs = (effect.endMs - effect.startMs).coerceAtLeast(1L)
    // Project-ms drags convert to source-ms through the segment's own
    // speed ratio, so a sped-up clip trims at the rate the eye sees.
    val sourcePerProjectMs = sourceDurationMs.toDouble() / projectDurationMs.toDouble()

    fun dragDeltaProjectMs(): Long =
        if (msToDp > 0f && density > 0f) {
            (dragAccumPx / (msToDp * density)).roundToLong()
        } else {
            0L
        }

    fun dragDeltaSourceMs(): Long =
        (dragDeltaProjectMs() * sourcePerProjectMs).roundToLong()

    val startX = (segment.projectStartMs * msToDp).dp
    val widthDp = ((projectDurationMs * msToDp).dp).coerceAtLeast(24.dp)
    Box(
        modifier = Modifier
            .offset(x = startX, y = topDp.dp)
            .width(widthDp)
            .height((DASH_LANE_ROW_HEIGHT_DP - 4).dp)
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (effect.enabled) Color(0xFF7C3AED).copy(alpha = 0.85f)
                else Color(0xFF4A4458).copy(alpha = 0.6f)
            )
            .border(
                if (isSelected) 2.dp else 1.dp,
                if (isSelected) Color.White else Color(0xFFB79CFF),
                RoundedCornerShape(6.dp)
            )
            .clickable(onClick = onSelect)
            .pointerInput(segment.clipId, segment.effectIndex, msToDp) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val edgePx = 12.dp.toPx()
                        dragMode = when {
                            offset.x <= edgePx -> DashDragMode.TRIM_START
                            offset.x >= size.width - edgePx -> DashDragMode.TRIM_END
                            else -> DashDragMode.MOVE
                        }
                        dragAccumPx = 0f
                        if (dragMode != DashDragMode.MOVE) onScrubActiveChange(true)
                        onSelect()
                    },
                    onDragEnd = {
                        when (dragMode) {
                            DashDragMode.MOVE -> onMove(dragDeltaSourceMs())
                            DashDragMode.TRIM_START -> {
                                val newStart = effect.startMs + dragDeltaSourceMs()
                                onScrub(segment.projectStartMs + dragDeltaProjectMs())
                                onScrubActiveChange(false)
                                onTrim(newStart, effect.endMs)
                            }
                            DashDragMode.TRIM_END -> {
                                val newEnd = effect.endMs + dragDeltaSourceMs()
                                onScrub(segment.projectEndMs + dragDeltaProjectMs())
                                onScrubActiveChange(false)
                                onTrim(effect.startMs, newEnd)
                            }
                            null -> Unit
                        }
                        onTrimBubbleEnd()
                        dragMode = null
                        dragAccumPx = 0f
                    },
                    onDragCancel = {
                        if (dragMode != null && dragMode != DashDragMode.MOVE) {
                            onScrubActiveChange(false)
                        }
                        onTrimBubbleEnd()
                        dragMode = null
                        dragAccumPx = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragAccumPx += dragAmount.x
                        val deltaProjectMs = dragDeltaProjectMs()
                        when (dragMode) {
                            DashDragMode.TRIM_START -> {
                                val edgeMs = segment.projectStartMs + deltaProjectMs
                                onScrub(edgeMs.coerceAtLeast(0L))
                                onTrimBubble(
                                    LaneTrimBubble(
                                        durationMs = (projectDurationMs - deltaProjectMs)
                                            .coerceAtLeast(DashMagnifier.MIN_SEGMENT_MS),
                                        deltaMs = -deltaProjectMs,
                                        isStartEdge = true,
                                        edgeMs = edgeMs,
                                        topYDp = topDp
                                    )
                                )
                            }
                            DashDragMode.TRIM_END -> {
                                val edgeMs = segment.projectEndMs + deltaProjectMs
                                onScrub(edgeMs.coerceAtLeast(0L))
                                onTrimBubble(
                                    LaneTrimBubble(
                                        durationMs = (projectDurationMs + deltaProjectMs)
                                            .coerceAtLeast(DashMagnifier.MIN_SEGMENT_MS),
                                        deltaMs = deltaProjectMs,
                                        isStartEdge = false,
                                        edgeMs = edgeMs,
                                        topYDp = topDp
                                    )
                                )
                            }
                            else -> Unit
                        }
                    }
                )
            }
            .padding(horizontal = 6.dp)
            .testTag("timeline-dash-segment-${segment.clipId}-${segment.effectIndex}")
            .semantics {
                contentDescription = "Dash Magnifier segment, tap to adjust"
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Mini dashed lens: the same mark the picker thumbnail shows.
            Canvas(Modifier.size(14.dp).padding(end = 4.dp)) {
                val r = size.minDimension / 2f - 1.5.dp.toPx()
                drawCircle(
                    color = Color.White,
                    radius = r,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(
                        width = 1.6.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(3.dp.toPx(), 2.2.dp.toPx()), 0f
                        )
                    )
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = r * 0.45f,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
            Text(
                text = "Dash Magnifier" + if (effect.enabled) "" else " (off)",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
