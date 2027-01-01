package com.apexstudio.app.ui.screens.editor

import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.screens.editor.premium.PremiumTokens
import com.apexstudio.app.ui.theme.EditorPalette
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.util.TimeFormat
import kotlinx.coroutines.delay

/** Branded transport row beneath the preview, wired to the editor's real actions. */
@Composable
fun PlaybackControlBar(
    isPlaying: Boolean = false,
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    hasKeyframeAtPlayhead: Boolean = false,
    onTogglePlay: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onToggleKeyframe: () -> Unit = {},
    onFullscreenToggle: () -> Unit = {},
    canEditKeyframe: Boolean = true,
    currentTimeMs: Long = 0L,
    durationMs: Long = 0L,
    onPrevious: () -> Unit = {},
    onNext: () -> Unit = {},
    canNavigate: Boolean = true,
    showInlineKeyframe: Boolean = true,
    keyframeUnavailableDescription: String = "Keyframe editing unavailable",
    /**
     * Project frame rate. When > 0 the timecode shows frames
     * (MM:SS:FF); 0 keeps the legacy MM:SS readout. The transport
     * passes the project fps, so the editor always shows frames.
     */
    fps: Int = 0,
    /**
     * Show the "−1 frame" / "+1 frame" buttons flanking the play
     * controls. Driven by the Settings toggle (default on there);
     * defaults off here so bare callers keep the legacy row.
     */
    showFrameStepButtons: Boolean = false,
    /** Step one frame: false = back, true = forward. */
    onStepFrame: (Boolean) -> Unit = {},
    /** Optional long-press callback to open ready-made Animation / Keyframe Studio. */
    onOpenKeyframePanel: () -> Unit = {}
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(EditorLayoutMetrics.PlaybackBarHeight)
            // No clip layer on the BoxWithConstraints root: a clip here
            // swallowed transport clicks in Robolectric (5 tests). Shaped
            // background + aurora border give the same glass look.
            .background(EditorPalette.BgDeep)
            .testTag("editor-playback-controls")
    ) {
        val compact = maxWidth < 360.dp
        // With the frame-step buttons shown the row carries two extra
        // controls, so every button narrows a step to keep the transport
        // and side actions inside a 320dp phone without clipping.
        val iconWidth = when {
            showFrameStepButtons && compact -> 28.dp
            showFrameStepButtons -> 32.dp
            compact -> 40.dp
            else -> 42.dp
        }
        val playWidth = when {
            showFrameStepButtons && compact -> 44.dp
            showFrameStepButtons -> 44.dp
            compact -> 44.dp
            else -> 48.dp
        }
        val frameStepWidth = if (showFrameStepButtons && compact) 36.dp else if (compact) 42.dp else 50.dp
        val keyframeWidth = when {
            showFrameStepButtons && compact -> 32.dp
            showFrameStepButtons -> 40.dp
            else -> 48.dp
        }
        val transportWidth = iconWidth * 2 + playWidth +
            if (showFrameStepButtons) frameStepWidth * 2 else 0.dp
        val rightActionsWidth = keyframeWidth + iconWidth
        val transportOverlap = (transportWidth + rightActionsWidth * 2 - (maxWidth - 12.dp))
            .coerceAtLeast(0.dp)
        val transportShift = if (showFrameStepButtons && transportOverlap > 0.dp) {
            transportOverlap / 2 + 4.dp
        } else 0.dp
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = Color.White, fontWeight = FontWeight.SemiBold)) {
                    append(
                        if (fps > 0) frameTimecode(currentTimeMs, fps)
                        else TimeFormat.msToShort(currentTimeMs)
                    )
                }
                withStyle(SpanStyle(color = Color.White.copy(alpha = 0.72f), fontWeight = FontWeight.Medium)) {
                    append(
                        " / " + if (fps > 0) frameTimecode(durationMs, fps)
                        else TimeFormat.msToShort(durationMs)
                    )
                }
            },
            color = Color.White,
            // Reference layout: white timecode centered above the
            // transport controls. Glyphs sit lower in the 52dp bar so
            // the readout never overlaps them.
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 1.dp)
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("playback-timecode")
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 6.dp)
        ) {
            Row(
                modifier = Modifier.align(Alignment.Center).offset(x = -transportShift),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TransportIconButton(Icons.Default.SkipPrevious, "Previous clip boundary", canNavigate, onPrevious, buttonWidth = iconWidth)
                if (showFrameStepButtons) {
                    FrameStepButton(
                        label = "−1 frame",
                        description = "Previous frame",
                        testTag = "previous-frame",
                        enabled = canNavigate,
                        buttonWidth = frameStepWidth,
                        compact = compact,
                        onStep = { onStepFrame(false) }
                    )
                }
                TransportIconButton(
                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                    description = if (isPlaying) "Pause playback" else "Play playback",
                    enabled = canNavigate,
                    onClick = onTogglePlay,
                    buttonWidth = playWidth,
                    prominent = true
                )
                if (showFrameStepButtons) {
                    FrameStepButton(
                        label = "+1 frame",
                        description = "Next frame",
                        testTag = "next-frame",
                        enabled = canNavigate,
                        buttonWidth = frameStepWidth,
                        compact = compact,
                        onStep = { onStepFrame(true) }
                    )
                }
                TransportIconButton(Icons.Default.SkipNext, "Next clip boundary", canNavigate, onNext, buttonWidth = iconWidth)
            }
            Row(
                modifier = Modifier.align(Alignment.CenterEnd),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showInlineKeyframe) {
                    KeyframeDiamondAddButton(
                        hasKeyframeAtPlayhead = hasKeyframeAtPlayhead,
                        enabled = canEditKeyframe,
                        onClick = onToggleKeyframe,
                        onLongClick = onOpenKeyframePanel,
                        unavailableDescription = keyframeUnavailableDescription,
                        buttonWidth = keyframeWidth,
                    )
                } else {
                    Spacer(Modifier.width(keyframeWidth))
                }
                TransportIconButton(Icons.Default.Fullscreen, "Toggle fullscreen", true, onFullscreenToggle, buttonWidth = iconWidth, activeTint = Color(0xFF00E5DF))
            }
        }
    }
}

@Composable
private fun TransportIconButton(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    buttonWidth: Dp = 38.dp,
    prominent: Boolean = false,
    activeTint: Color? = null
) {
    Box(
        modifier = Modifier
            .size(width = buttonWidth, height = 44.dp)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { contentDescription = description },
        contentAlignment = Alignment.BottomCenter
    ) {
        if (prominent) {
            Box(
                modifier = Modifier
                    .padding(bottom = 2.dp)
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(if (enabled) Color.White else Color(0xFF5A5A5E)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = imageVector,
                    contentDescription = null,
                    tint = Color(0xFF0B0B0D),
                    modifier = Modifier.size(20.dp)
                )
            }
        } else {
            Icon(
                imageVector = imageVector,
                contentDescription = null,
                tint = when {
                    !enabled -> Color(0xFF7A7A80)
                    activeTint != null -> activeTint
                    else -> Color.White
                },
                modifier = Modifier
                    .padding(bottom = 5.dp)
                    .size(22.dp)
            )
        }
    }
}

/** MM:SS:FF at [fps]; past an hour the HH:MM:SS:FF form is kept whole. */
private fun frameTimecode(ms: Long, fps: Int): String {
    // Integer frame math: float division made 500ms at 60fps read
    // as frame 29 instead of 30.
    val safeMs = ms.coerceAtLeast(0L)
    val safeFps = fps.coerceAtLeast(1)
    val frames = ((safeMs % 1000L) * safeFps / 1000L).toInt()
    val totalSec = safeMs / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val sec = totalSec % 60L
    return if (h > 0L) "%02d:%02d:%02d:%02d".format(h, m, sec, frames)
    else "%02d:%02d:%02d".format(m, sec, frames)
}

/**
 * Plain-label frame-step button. A tap steps one frame (the click);
 * press-and-hold keeps stepping about every 90ms after a short
 * hold delay, driven by the pressed state of the interaction source.
 */
@Composable
private fun FrameStepButton(
    label: String,
    description: String,
    testTag: String,
    enabled: Boolean,
    buttonWidth: Dp,
    compact: Boolean,
    onStep: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val currentOnStep by rememberUpdatedState(onStep)
    LaunchedEffect(isPressed, enabled) {
        if (isPressed && enabled) {
            // Let a plain tap finish as a single click step first;
            // only a held press starts repeating.
            delay(400L)
            while (true) {
                currentOnStep()
                delay(90L)
            }
        }
    }
    Box(
        modifier = Modifier
            .size(width = buttonWidth, height = 44.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                onClick = onStep,
                role = Role.Button
            )
            .testTag(testTag)
            .semantics { contentDescription = description }
            .padding(vertical = 6.dp, horizontal = 1.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(EditorPalette.BgElevated)
            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (enabled) EditorPalette.TextSecondary else EditorPalette.TextMuted,
            fontSize = if (compact) 9.sp else 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            softWrap = false
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyframeDiamondAddButton(
    hasKeyframeAtPlayhead: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    unavailableDescription: String = "Keyframe editing unavailable",
    buttonWidth: Dp = 48.dp,
) {
    val cyan = Color(0xFF00E5DF)
    val strokeColor = when {
        !enabled -> Color(0xFF7A7A80)
        else -> cyan
    }
    val diamondBrush = Brush.linearGradient(
        colors = listOf(EditorPalette.Accent, EditorPalette.AccentSecondary)
    )
    val onAccent = EditorPalette.OnAccent
    Box(
        Modifier
            .size(width = buttonWidth, height = 44.dp)
            .combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
            .testTag("playback-keyframe-button")
            .semantics {
                contentDescription = if (!enabled) unavailableDescription
                else if (hasKeyframeAtPlayhead) "Remove keyframe" else "Add keyframe"
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        // Reference layout: flat cyan diamond-plus, no capsule box.
        Canvas(
            Modifier
                .padding(bottom = 5.dp)
                .size(22.dp)
        ) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.width * 0.44f
                val diamond = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                if (enabled && hasKeyframeAtPlayhead) {
                    drawPath(diamond, brush = diamondBrush)
                    val arm = r * 0.42f
                    drawLine(
                        color = onAccent,
                        start = Offset(cx - arm, cy),
                        end = Offset(cx + arm, cy),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    drawPath(
                        diamond,
                        color = strokeColor,
                        style = Stroke(width = 1.8.dp.toPx(), join = StrokeJoin.Round)
                    )
                    val arm = r * 0.40f
                    drawLine(
                        color = strokeColor,
                        start = Offset(cx - arm, cy),
                        end = Offset(cx + arm, cy),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = strokeColor,
                        start = Offset(cx, cy - arm),
                        end = Offset(cx, cy + arm),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
        }
    }
}

enum class SelectedLayerType { NONE, OVERLAY_V2, VIDEO_V1, TEXT_TXT, STICKER_STK, FX_LAYER, AUDIO_A1 }
