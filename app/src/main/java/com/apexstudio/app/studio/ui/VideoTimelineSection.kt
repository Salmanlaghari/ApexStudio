package com.apexstudio.app.studio.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.studio.state.EditorTool
import com.apexstudio.app.studio.state.StudioUiState
import com.apexstudio.app.studio.theme.BodyFontFamily
import com.apexstudio.app.studio.theme.MonoFontFamily
import com.apexstudio.app.studio.theme.StudioColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Bottom multi-track timeline featuring:
 * - Editing toolbar (Split, Trim, Text, Music, Filters, Stickers, Transitions)
 * - Scrubbable ruler (0s, 5s, 10s, 15s, 20s...)
 * - Video track with selectable coloured clips
 * - Audio track with real procedural Canvas waveform
 * - Text track with overlay blocks
 * - Moving violet-to-cyan playhead
 */
@Composable
fun VideoTimelineSection(
    state: StudioUiState,
    onSelectClip: (String) -> Unit,
    onSeek: (Float) -> Unit,
    onToolClick: (EditorTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val totalSec = state.totalDurationSec.coerceAtLeast(20f)
    val selectedId = state.selectedClip?.id

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border)
    ) {
        // Editing toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            EditorTool.entries.forEach { tool ->
                val isActive = state.activeTool == tool
                val icon = when (tool) {
                    EditorTool.SPLIT -> Icons.Rounded.ContentCut
                    EditorTool.TRIM -> Icons.Rounded.Tune
                    EditorTool.TEXT -> Icons.Rounded.Title
                    EditorTool.MUSIC -> Icons.Rounded.MusicNote
                    EditorTool.FILTERS -> Icons.Rounded.AutoAwesome
                    EditorTool.STICKERS -> Icons.Rounded.SentimentSatisfiedAlt
                    EditorTool.TRANSITIONS -> Icons.Rounded.SwapHoriz
                }
                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (isActive) StudioColors.Violet.copy(alpha = 0.24f)
                            else StudioColors.PanelElevated
                        )
                        .border(
                            1.dp,
                            if (isActive) StudioColors.Cyan else StudioColors.Border,
                            RoundedCornerShape(9.dp),
                        )
                        .clickable { onToolClick(tool) }
                        .padding(horizontal = 10.dp, vertical = 7.dp)
                        .testTag("tool_${tool.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tool.label,
                        tint = if (isActive) StudioColors.Cyan else StudioColors.TextPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = tool.label,
                        fontFamily = BodyFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.5.sp,
                        color = if (isActive) StudioColors.Cyan else StudioColors.TextPrimary,
                        maxLines = 1,
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(StudioColors.Border)
        )

        // Tracks + scrubbable ruler
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
            // Fixed left track labels
            Column(
                modifier = Modifier.width(56.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Spacer(modifier = Modifier.height(18.dp))
                TrackLabel("Video", StudioColors.Violet)
                TrackLabel("Audio", StudioColors.CyanMuted)
                TrackLabel("Text", StudioColors.Amber)
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Right interactive timeline canvas area
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .pointerInput(totalSec) {
                        detectTapGestures { offset ->
                            val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeek(frac * totalSec)
                        }
                    }
                    .pointerInput(totalSec) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                            onSeek(frac * totalSec)
                        }
                    }
            ) {
                val trackWidthDp = maxWidth
                val pxWidth = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val playheadFraction = (state.playheadSec / totalSec).coerceIn(0f, 1f)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    // Ruler ticks (0s 5s 10s 15s 20s...)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(18.dp),
                    ) {
                        val tickStep = 5
                        var t = 0
                        while (t <= totalSec.toInt()) {
                            val frac = (t / totalSec).coerceIn(0f, 0.96f)
                            Column(
                                modifier = Modifier.offset {
                                    IntOffset((frac * pxWidth).roundToInt(), 0)
                                }
                            ) {
                                Text(
                                    text = "${t}s",
                                    fontFamily = MonoFontFamily,
                                    fontSize = 9.5.sp,
                                    color = StudioColors.TextMuted,
                                    maxLines = 1,
                                )
                                Box(
                                    modifier = Modifier
                                        .width(1.dp)
                                        .height(4.dp)
                                        .background(StudioColors.BorderStrong)
                                )
                            }
                            t += tickStep
                        }
                    }

                    // Video track with selectable coloured clips
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.InputBg)
                    ) {
                        state.clips.forEach { clip ->
                            val isSelected = clip.id == selectedId
                            val startFrac = (clip.startSec / totalSec).coerceIn(0f, 1f)
                            val widthFrac = (clip.durationSec / totalSec).coerceIn(0.05f, 1f - startFrac)
                            val clipWidth = (trackWidthDp * widthFrac).coerceAtLeast(24.dp)
                            Box(
                                modifier = Modifier
                                    .offset(x = trackWidthDp * startFrac)
                                    .width(clipWidth)
                                    .fillMaxHeight()
                                    .padding(horizontal = 1.5.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(clip.color.copy(alpha = if (isSelected) 0.48f else 0.30f))
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) StudioColors.Cyan else clip.color.copy(alpha = 0.7f),
                                        shape = RoundedCornerShape(7.dp),
                                    )
                                    .clickable { onSelectClip(clip.id) }
                                    .padding(horizontal = 7.dp)
                                    .testTag("timeline_clip_${clip.id}"),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = clip.name,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.5.sp,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Audio track with Canvas waveform
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.InputBg),
                    ) {
                        state.audioTracks.forEach { track ->
                            val alpha = if (track.muted) 0.25f else 0.85f
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 2.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioColors.CyanMuted.copy(alpha = 0.16f))
                                    .border(
                                        1.dp,
                                        StudioColors.CyanMuted.copy(alpha = if (track.muted) 0.25f else 0.55f),
                                        RoundedCornerShape(6.dp),
                                    ),
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp, vertical = 4.dp)) {
                                    val barCount = 56
                                    val step = size.width / barCount
                                    val midY = size.height / 2f
                                    for (i in 0 until barCount) {
                                        val amp = (0.28f + 0.65f * abs(sin(i * 0.53f) * sin(i * 0.19f + 0.8f))) *
                                            (if (track.muted) 0.2f else 1f)
                                        val halfH = midY * amp
                                        val x = i * step + step * 0.5f
                                        drawLine(
                                            color = StudioColors.Cyan.copy(alpha = alpha),
                                            start = Offset(x, midY - halfH),
                                            end = Offset(x, midY + halfH),
                                            strokeWidth = 2.2f,
                                            cap = StrokeCap.Round,
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .padding(horizontal = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.GraphicEq,
                                        contentDescription = null,
                                        tint = StudioColors.Cyan.copy(alpha = alpha),
                                        modifier = Modifier.size(12.dp),
                                    )
                                    Text(
                                        text = if (track.muted) "${track.title} (Muted)" else track.title,
                                        fontFamily = BodyFontFamily,
                                        fontSize = 10.sp,
                                        color = StudioColors.TextPrimary.copy(alpha = alpha),
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }

                    // Text track
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(26.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.InputBg),
                    ) {
                        state.textOverlays.forEach { txt ->
                            val startFrac = (txt.startSec / totalSec).coerceIn(0f, 0.94f)
                            val widthFrac = (txt.durationSec / totalSec).coerceIn(0.08f, 1f - startFrac)
                            Box(
                                modifier = Modifier
                                    .offset(x = trackWidthDp * startFrac)
                                    .width((trackWidthDp * widthFrac).coerceAtLeast(36.dp))
                                    .fillMaxHeight()
                                    .padding(horizontal = 1.5.dp, vertical = 2.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(StudioColors.Amber.copy(alpha = 0.25f))
                                    .border(1.dp, StudioColors.Amber.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart,
                            ) {
                                Text(
                                    text = txt.text,
                                    fontFamily = BodyFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 9.5.sp,
                                    color = Color(0xFFFDE68A),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // Moving violet-to-cyan playhead line + top handle
                val playheadX = (playheadFraction * pxWidth).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(playheadX - 6, 0) }
                        .width(12.dp)
                        .height(126.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val head = Path().apply {
                            moveTo(cx - 6f, 0f)
                            lineTo(cx + 6f, 0f)
                            lineTo(cx + 6f, 7f)
                            lineTo(cx, 13f)
                            lineTo(cx - 6f, 7f)
                            close()
                        }
                        drawPath(head, StudioColors.Cyan)
                        drawLine(
                            brush = StudioColors.AccentGradientDiagonal,
                            start = Offset(cx, 12f),
                            end = Offset(cx, size.height),
                            strokeWidth = 2.5f,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrackLabel(label: String, accent: Color) {
    val h = when (label) {
        "Video" -> 34.dp
        "Audio" -> 30.dp
        else -> 26.dp
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(h)
            .clip(RoundedCornerShape(6.dp))
            .background(StudioColors.PanelElevated)
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accent)
        )
        Text(
            text = label,
            fontFamily = BodyFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 10.sp,
            color = StudioColors.TextSecondary,
            maxLines = 1,
        )
    }
}
