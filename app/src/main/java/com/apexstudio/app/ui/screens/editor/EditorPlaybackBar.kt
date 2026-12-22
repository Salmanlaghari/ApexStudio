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
            .background(PremiumTokens.GlassFill, RoundedCornerShape(topStart = PremiumTokens.RadiusCard, topEnd = PremiumTokens.RadiusCard))
            .border(1.dp, PremiumTokens.Aurora, RoundedCornerShape(topStart = PremiumTokens.RadiusCard, topEnd = PremiumTokens.RadiusCard))
            .testTag("editor-playback-controls")
    ) {
        val compact = maxWidth < 360.dp
        // With the frame-step buttons shown the row carries two extra
        // controls, so every button narrows a step to keep the whole
        // row (undo/redo, clip boundaries, play, keyframe, fullscreen)
        // inside a 320dp phone without clipping.
        val iconWidth = when {
            showFrameStepButtons && compact -> 28.dp
            showFrameStepButtons -> 32.dp
            compact -> 40.dp
            else -> 42.dp
        }
        val playWidth = when {
            showFrameStepButtons && compact -> 38.dp
            showFrameStepButtons -> 44.dp
            compact -> 44.dp
            else -> 48.dp
        }
        val frameStepWidth = if (compact) 42.dp else 50.dp
        val keyframeWidth = when {
            showFrameStepButtons && compact -> 32.dp
            showFrameStepButtons -> 40.dp
            else -> 48.dp
        }
        val sideBalanceWidth = if (showFrameStepButtons) 0.dp else 48.dp - iconWidth

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = EditorPalette.TextPrimary, fontWeight = FontWeight.SemiBold)) {
                    append(
                        if (fps > 0) frameTimecode(currentTimeMs, fps)
                        else TimeFormat.msToShort(currentTimeMs)
                    )
                }
                withStyle(SpanStyle(color = EditorPalette.TextSecondary)) {
                    append(
                        " / " + if (fps > 0) frameTimecode(durationMs, fps)
                        else TimeFormat.msToShort(durationMs)
                    )
                }
            },
            color = EditorPalette.TextPrimary,
            // Round-2 (RU-4): the current/total readout is the
            // primary numeric time display — 8-9sp was illegible at
            // arm's length. (Update-rate source is PH-5, deferred.)
            fontSize = 9.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(EditorPalette.BgSurface)
                .border(1.dp, PremiumTokens.Aurora, RoundedCornerShape(7.dp))
                .padding(horizontal = 6.dp, vertical = 1.dp)
                .testTag("playback-timecode")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .align(Alignment.BottomCenter)
                .padding(horizontal = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(sideBalanceWidth))
                TransportIconButton(Icons.AutoMirrored.Filled.Undo, "Undo", canUndo, onUndo, buttonWidth = iconWidth)
                TransportIconButton(Icons.AutoMirrored.Filled.Redo, "Redo", canRedo, onRedo, buttonWidth = iconWidth)
            }
            Row(
                modifier = Modifier.weight(1f),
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showInlineKeyframe && canEditKeyframe) {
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
                TransportIconButton(Icons.Default.Fullscreen, "Toggle fullscreen", true, onFullscreenToggle, buttonWidth = iconWidth)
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
    prominent: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(width = buttonWidth, height = 44.dp)
            .clickable(enabled = enabled, onClick = onClick, role = Role.Button)
            .semantics { contentDescription = description }
            .padding(2.dp)
            .clip(if (prominent) CircleShape else RoundedCornerShape(8.dp))
            .then(if (prominent) Modifier
                .background(PremiumTokens.Aurora, CircleShape)
                .border(1.dp, PremiumTokens.HairlineStrong, CircleShape) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = imageVector,
            contentDescription = null,
            tint = when {
                !enabled -> EditorPalette.TextMuted
                prominent -> PremiumTokens.OnGradient
                else -> EditorPalette.TextSecondary
            },
            modifier = Modifier.size(if (prominent) 21.dp else 19.dp)
        )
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
            .background(Color.White.copy(alpha = 0.035f))
            .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(8.dp)),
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
    val pillBg = when {
        !enabled -> Color(0xFF141720).copy(alpha = 0.55f)
        hasKeyframeAtPlayhead -> EditorPalette.NeonCyan.copy(alpha = 0.16f)
        else -> Color(0xFF161C29)
    }
    val pillBorder = when {
        !enabled -> Color(0xFF252B3B).copy(alpha = 0.6f)
        hasKeyframeAtPlayhead -> EditorPalette.NeonCyan.copy(alpha = 0.85f)
        else -> Color(0xFF324059)
    }
    val strokeColor = when {
        !enabled -> EditorPalette.TextMuted
        hasKeyframeAtPlayhead -> Color.White
        else -> EditorPalette.NeonCyan
    }
    val diamondBrush = Brush.linearGradient(
        colors = listOf(Color(0xFF00E5FF), Color(0xFF6366F1))
    )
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
        contentAlignment = Alignment.Center
    ) {
        // Modern CapCut-style glassmorphic capsule with glowing rounded diamond
        Box(
            modifier = Modifier
                .size(width = (buttonWidth - 6.dp).coerceIn(26.dp, 36.dp), height = 28.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(pillBg)
                .border(1.dp, pillBorder, RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(18.dp)) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.width * 0.43f
                val diamond = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + r, cy)
                    lineTo(cx, cy + r)
                    lineTo(cx - r, cy)
                    close()
                }
                if (enabled && hasKeyframeAtPlayhead) {
                    drawPath(diamond, brush = diamondBrush)
                    drawPath(
                        diamond,
                        color = Color.White,
                        style = Stroke(width = 1.4.dp.toPx(), join = StrokeJoin.Round)
                    )
                    // Subtle crisp minus bar inside filled diamond
                    val arm = r * 0.42f
                    drawLine(
                        color = Color(0xFF061018),
                        start = Offset(cx - arm, cy),
                        end = Offset(cx + arm, cy),
                        strokeWidth = 1.8.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                } else {
                    drawPath(
                        diamond,
                        color = strokeColor,
                        style = Stroke(width = 1.6.dp.toPx(), join = StrokeJoin.Round)
                    )
                    val arm = r * 0.38f
                    drawLine(
                        color = strokeColor,
                        start = Offset(cx - arm, cy),
                        end = Offset(cx + arm, cy),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = strokeColor,
                        start = Offset(cx, cy - arm),
                        end = Offset(cx, cy + arm),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

enum class SelectedLayerType { NONE, OVERLAY_V2, VIDEO_V1, TEXT_TXT, STICKER_STK, FX_LAYER, AUDIO_A1 }
