package com.apexstudio.app.ui.screens.editor.premium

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MovieFilter
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.sin

/* ============================== PREVIEW ============================== */

/**
 * Floating 16:9 preview. The junction renders a real A/B blend: no black band.
 * [progress] is the dissolve midpoint (0..1) and matches the compositor's
 * progressAt() so preview and export stay in parity.
 */
@Composable
fun PremiumPreviewArea(
    progress: Float,
    modifier: Modifier = Modifier,
    label: String = "DISS · CROSS DISSOLVE · 0.50"
) {
    Column(modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = PremiumTokens.V2PreviewMarginH)
                .height(330.dp)
                .border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(PremiumTokens.V2PreviewRadius))
                .background(Color.Transparent, RoundedCornerShape(PremiumTokens.V2PreviewRadius))
        ) {
            Canvas(Modifier.fillMaxSize()) { drawDissolveScene(progress) }

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .background(PremiumTokens.Cyan, CircleShape)
                    .padding(horizontal = 11.dp, vertical = 6.dp)
            ) {
                Text("Preview = Export", color = Color(0xFF04121A), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
            }
            Text(
                label,
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 9.sp,
                letterSpacing = 1.2.sp,
                modifier = Modifier.align(Alignment.BottomStart).padding(14.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(2.dp).background(PremiumTokens.AuroraWide))
    }
}

private fun DrawScope.drawDissolveScene(progress: Float) {
    val w = size.width
    val h = size.height
    val split = w * 0.5f

    // A — warm mountain sunset
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF2A1B4A), Color(0xFF7B3F6B), Color(0xFFE8925B), Color(0xFFF7C98B)),
            startY = 0f, endY = h
        ),
        size = Size(split, h)
    )
    drawCircle(
        brush = Brush.radialGradient(
            listOf(Color(0xFFFFE9B0), Color(0xFFFF9E6D), Color.Transparent),
            radius = 90.dp.toPx()
        ),
        radius = 43.dp.toPx(),
        center = Offset(w * 0.26f, h * 0.58f)
    )
    val mountains = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.72f)
        lineTo(w * 0.14f, h * 0.55f)
        lineTo(w * 0.26f, h * 0.72f)
        lineTo(w * 0.40f, h * 0.47f)
        lineTo(w * 0.52f, h * 0.78f)
        lineTo(split, h * 0.78f)
        lineTo(split, h)
        close()
    }
    drawPath(mountains, Brush.verticalGradient(listOf(Color(0xFF3A2450), Color(0xFF160F26))))

    // B — teal city night
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color(0xFF04121F), Color(0xFF0A3A52), Color(0xFF0E6B7A), Color(0xFF19A8B8)),
            startY = 0f, endY = h
        ),
        topLeft = Offset(split, 0f),
        size = Size(w - split, h)
    )
    val bars = listOf(0.42f, 0.30f, 0.55f, 0.36f, 0.60f, 0.34f, 0.52f, 0.40f, 0.58f)
    val barW = (w - split) / (bars.size * 1.35f)
    bars.forEachIndexed { i, frac ->
        val x = split + i * barW * 1.35f + barW * 0.2f
        drawRect(
            Color(0xFF062534),
            Offset(x, h - h * frac),
            Size(barW, h * frac)
        )
    }
    drawRect(
        Brush.horizontalGradient(listOf(Color.Transparent, Color(0xFF7FF6FF), Color.Transparent)),
        Offset(split, h * 0.38f),
        Size(w - split, 3.dp.toPx())
    )

    // Dissolve band: real A/B overlap, never a black gap.
    val band = 60.dp.toPx()
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Color.White.copy(alpha = 0.10f + progress * 0.06f), Color.Transparent),
            startX = split - band, endX = split + band
        ),
        Offset(split - band, 0f),
        Size(band * 2, h)
    )
}

/* ============================== TRANSPORT ============================== */

@Composable
fun PremiumTransport(
    timecode: String,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    canUndo: Boolean = true,
    canRedo: Boolean = true,
    onPlay: () -> Unit = {},
    onPreviousFrame: () -> Unit = {},
    onNextFrame: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onFullscreen: () -> Unit = {},
    onKeyframe: () -> Unit = {},
    hasKeyframeAtPlayhead: Boolean = false
) {
    Row(
        modifier = modifier.premiumGlass(
            shape = RoundedCornerShape(PremiumTokens.RadiusCard),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 8.dp)
        ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier.size(38.dp).background(PremiumTokens.Aurora, RoundedCornerShape(14.dp)).clickable(onClick = onPlay),
            Alignment.Center
        ) {
            Icon(
                if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (isPlaying) "Pause playback" else "Play playback",
                Modifier.size(20.dp), PremiumTokens.OnGradient
            )
        }

        PremiumIconButton(Icons.Rounded.SkipPrevious, "Previous frame", onPreviousFrame)
        PremiumIconButton(Icons.Rounded.SkipNext, "Next frame", onNextFrame)

        Column(Modifier.padding(start = 4.dp)) {
            Text("PROJECT CLOCK", color = PremiumTokens.TextTertiary, fontSize = 9.sp, letterSpacing = 1.sp)
            Text(timecode, color = PremiumTokens.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.weight(1f))
        PremiumIconButton(Icons.Rounded.Undo, "Undo", onUndo, enabled = canUndo)
        PremiumIconButton(Icons.Rounded.Redo, "Redo", onRedo, enabled = canRedo)
        // Fullscreen lives in the header view-mode box; a second copy here
        // pushed the Keyframe pill off the right edge on a 360dp phone
        // (Prince, 20 Dec 2026). onFullscreen stays for API compatibility.

        // CapCut diamond: tap toggles a keyframe at the playhead on the
        // selected clip; filled = a keyframe already sits at the playhead.
        Row(
            modifier = Modifier
                .border(1.dp, PremiumTokens.Violet.copy(alpha = 0.5f), RoundedCornerShape(PremiumTokens.RadiusSmall))
                .background(
                    if (hasKeyframeAtPlayhead) PremiumTokens.Violet
                    else PremiumTokens.Violet.copy(alpha = 0.12f),
                    RoundedCornerShape(PremiumTokens.RadiusSmall)
                )
                .clickable(onClick = onKeyframe)
                .testTag("keyframe-diamond-toggle")
                .semantics {
                    contentDescription = if (hasKeyframeAtPlayhead)
                        "Remove keyframe at playhead" else "Add keyframe at playhead"
                }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                Modifier.size(9.dp)
                    .graphicsLayer { rotationZ = 45f }
                    .background(
                        if (hasKeyframeAtPlayhead) Color.White else PremiumTokens.Violet,
                        RoundedCornerShape(2.dp)
                    )
            )
            Text(
                "Keyframe",
                color = if (hasKeyframeAtPlayhead) Color.White else Color(0xFFC4B5FD),
                fontSize = 9.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false
            )
        }
    }
}

@Composable
private fun PremiumIconButton(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true
) {
    Box(
        Modifier
            .size(30.dp)
            .border(1.dp, PremiumTokens.Hairline, RoundedCornerShape(PremiumTokens.RadiusSmall))
            .background(Color.White.copy(alpha = 0.03f), RoundedCornerShape(PremiumTokens.RadiusSmall))
            .clickable(enabled = enabled, onClick = onClick),
        Alignment.Center
    ) {
        Icon(
            imageVector, description, Modifier.size(18.dp),
            if (enabled) PremiumTokens.TextSecondary else PremiumTokens.TextTertiary
        )
    }
}

/* ============================== TIMELINE ============================== */

/** Deterministic waveform so the design never depends on decoded audio. */
private fun barHeight(i: Int): Float = 0.25f + abs(sin(i * 1.73f) * 0.62f) + abs(sin(i * 0.41f) * 0.13f)

/** (left fraction, width fraction, fill, selected) for one video clip. */
private data class Quad(val left: Float, val width: Float, val brush: Brush, val selected: Boolean)

@Composable
fun PremiumTimeline(
    modifier: Modifier = Modifier,
    playheadFraction: Float = 0.5f,
    handleSeconds: String = "0.25s"
) {
    Column(
        modifier = modifier.premiumGlass(
            shape = RoundedCornerShape(PremiumTokens.RadiusPanel),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp)
        )
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("TIMELINE", color = PremiumTokens.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.border(1.dp, PremiumTokens.HairlineStrong, CircleShape).padding(horizontal = 10.dp, vertical = 5.dp)) {
                Text("3 tracks", color = PremiumTokens.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .border(1.dp, PremiumTokens.Emerald.copy(alpha = 0.35f), CircleShape)
                    .background(PremiumTokens.Emerald.copy(alpha = 0.10f), CircleShape)
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) { Text("No black frames", color = Color(0xFF6EE7B7), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold) }
        }

        Spacer(Modifier.height(8.dp))

        Box(Modifier.fillMaxWidth().padding(horizontal = PremiumTokens.V2TimelinePanelPadding).height(300.dp)) {
            Canvas(Modifier.fillMaxSize()) { drawPremiumTracks(playheadFraction) }
            Text("V1 · VIDEO", color = PremiumTokens.TextTertiary, fontSize = 8.sp, letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 34.dp, start = 8.dp))
            Text("A1 · AUDIO", color = PremiumTokens.TextTertiary, fontSize = 8.sp, letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 126.dp, start = 8.dp))
            Text("T1 · TEXT / STICKERS", color = PremiumTokens.TextTertiary, fontSize = 8.sp, letterSpacing = 1.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 200.dp, start = 8.dp))
            Text(handleSeconds, color = Color(0xFFB9A5FF), fontSize = 7.sp,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 46.dp, start = 92.dp))
            Text(handleSeconds, color = Color(0xFFB9A5FF), fontSize = 7.sp,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 46.dp, end = 82.dp))
            Text("DREAM BIG", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 226.dp, start = 62.dp))
            Text("STICKER", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.align(Alignment.TopStart).padding(top = 226.dp, start = 240.dp))
        }

        PremiumTransitionInspector()

        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PremiumClipTool.entries.forEach { tool ->
                val active = tool == PremiumClipTool.SPLIT
                Box(
                    Modifier
                        .weight(1f)
                        .background(
                            if (active) PremiumTokens.Aurora else Brush.linearGradient(listOf(Color.White.copy(alpha = 0.025f), Color.White.copy(alpha = 0.025f))),
                            RoundedCornerShape(PremiumTokens.RadiusSmall)
                        )
                        .then(if (!active) Modifier.border(1.dp, PremiumTokens.Hairline, RoundedCornerShape(PremiumTokens.RadiusSmall)) else Modifier)
                        .padding(vertical = 8.dp),
                    Alignment.Center
                ) {
                    Text(tool.label, color = if (active) PremiumTokens.OnGradient else PremiumTokens.TextSecondary,
                        fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private fun DrawScope.drawPremiumTracks(playheadFraction: Float) {
    val w = size.width
    val h = size.height
    val card = CornerRadius(12.dp.toPx())
    val trackFill = Color.White.copy(alpha = 0.022f)
    val outline = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())

    // Ruler
    for (i in 0..10) {
        val x = w * i / 10f
        drawLine(Color.White.copy(alpha = 0.22f), Offset(x, 18.dp.toPx()), Offset(x, 26.dp.toPx()), 1.dp.toPx())
    }
    drawLine(PremiumTokens.Hairline, Offset(0f, 26.dp.toPx()), Offset(w, 26.dp.toPx()), 1.dp.toPx())

    // Track backgrounds: (top, height)
    val lanes = listOf(
        32.dp.toPx() to 88.dp.toPx(),
        126.dp.toPx() to 62.dp.toPx(),
        200.dp.toPx() to 58.dp.toPx()
    )
    lanes.forEach { (top, height) ->
        drawRoundRect(trackFill, Offset(0f, top), Size(w, height), card)
        drawRoundRect(PremiumTokens.Hairline, Offset(0f, top), Size(w, height), card, style = outline)
    }

    // V1 clips: (left fraction, width fraction, fill, selected)
    val clips = listOf(
        Quad(0.02f, 0.24f, Brush.linearGradient(listOf(Color(0xFF3B2154), Color(0xFFC97A5A), Color(0xFFF5C98A))), false),
        Quad(0.28f, 0.28f, Brush.linearGradient(listOf(Color(0xFF06344A), Color(0xFF0E8BA0), Color(0xFF56E1E8))), true),
        Quad(0.58f, 0.18f, Brush.linearGradient(listOf(Color(0xFF2A1B4A), Color(0xFF7C4DFF), Color(0xFFFF9ED2))), false),
        Quad(0.78f, 0.18f, Brush.linearGradient(listOf(Color(0xFF0B3D2E), Color(0xFF2FA37B), Color(0xFFB6F2C1))), false)
    )
    clips.forEach { c ->
        val top = 32.dp.toPx() + 12.dp.toPx()
        val height = 64.dp.toPx()
        drawRoundRect(c.brush, Offset(w * c.left, top), Size(w * c.width, height), CornerRadius(9.dp.toPx()))
        if (c.selected) {
            drawRoundRect(PremiumTokens.AuroraWide, Offset(w * c.left, top), Size(w * c.width, height),
                CornerRadius(9.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            // Trim handles
            drawRoundRect(PremiumTokens.Aurora, Offset(w * c.left, top + 17.dp.toPx()), Size(7.dp.toPx(), 30.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(PremiumTokens.Aurora, Offset(w * (c.left + c.width) - 7.dp.toPx(), top + 17.dp.toPx()), Size(7.dp.toPx(), 30.dp.toPx()), CornerRadius(3.dp.toPx()))
            // Keyframe diamonds
            listOf(0.24f, 0.62f).forEach { f ->
                rotate(45f, Offset(w * c.left + w * c.width * f, top + height - 14.dp.toPx())) {
                    drawRect(Color(0xFFC4B5FD), Offset(w * c.left + w * c.width * f - 4.dp.toPx(), top + height - 18.dp.toPx()), Size(9.dp.toPx(), 9.dp.toPx()))
                }
            }
        }
    }

    // Handle micro-bars around DISS (0.25s + 0.25s)
    val junction = w * 0.56f
    drawRoundRect(PremiumTokens.Violet.copy(alpha = 0.85f), Offset(junction - 34.dp.toPx(), 40.dp.toPx()), Size(30.dp.toPx(), 5.dp.toPx()), CornerRadius(3.dp.toPx()))
    drawRoundRect(PremiumTokens.Violet.copy(alpha = 0.85f), Offset(junction + 4.dp.toPx(), 40.dp.toPx()), Size(30.dp.toPx(), 5.dp.toPx()), CornerRadius(3.dp.toPx()))

    // A1 waveform
    val waveTop = 126.dp.toPx() + 4.dp.toPx()
    val waveH = 54.dp.toPx()
    val bars = 74
    val step = w / bars
    for (i in 0 until bars) {
        val bh = waveH * barHeight(i).coerceAtMost(1f)
        drawRoundRect(
            Brush.verticalGradient(listOf(Color(0xFF34D399), Color(0xFF0EA5A4))),
            Offset(i * step + step * 0.15f, waveTop + (waveH - bh) / 2f),
            Size(step * 0.7f, bh),
            CornerRadius(2.dp.toPx())
        )
    }

    // T1 segments
    val segTop = 200.dp.toPx() + 14.dp.toPx()
    drawRoundRect(Brush.horizontalGradient(listOf(PremiumTokens.Violet.copy(alpha = 0.55f), PremiumTokens.Magenta.copy(alpha = 0.4f))),
        Offset(w * 0.08f, segTop), Size(w * 0.30f, 34.dp.toPx()), CornerRadius(8.dp.toPx()))
    drawRoundRect(Brush.horizontalGradient(listOf(PremiumTokens.Magenta.copy(alpha = 0.5f), PremiumTokens.Violet.copy(alpha = 0.4f))),
        Offset(w * 0.42f, segTop), Size(w * 0.20f, 34.dp.toPx()), CornerRadius(8.dp.toPx()))

    // Zoom controls
    listOf(w - 64.dp.toPx(), w - 32.dp.toPx()).forEach { x ->
        drawRoundRect(Color.White.copy(alpha = 0.05f), Offset(x, h - 32.dp.toPx()), Size(26.dp.toPx(), 26.dp.toPx()), CornerRadius(9.dp.toPx()))
    }

    // Playhead (cyan → white → violet glow)
    val px = w * playheadFraction
    drawLine(Brush.verticalGradient(listOf(PremiumTokens.Cyan, Color.White, PremiumTokens.Violet)),
        Offset(px, 0f), Offset(px, h), PremiumTokens.V2PlayheadWidth.toPx())
    rotate(45f, Offset(px, 0f)) {
        drawRect(PremiumTokens.Cyan, Offset(px - 6.dp.toPx(), -6.dp.toPx()), Size(12.dp.toPx(), 12.dp.toPx()))
    }

    // DISS diamond at the junction — the exact spot that used to go black.
    val center = Offset(px, 32.dp.toPx() + 44.dp.toPx())
    rotate(45f, center) {
        drawRoundRect(PremiumTokens.Aurora, Offset(center.x - 11.dp.toPx(), center.y - 11.dp.toPx()),
            Size(22.dp.toPx(), 22.dp.toPx()), CornerRadius(5.dp.toPx()))
    }
}

@Composable
private fun PremiumTransitionInspector() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, PremiumTokens.Hairline, RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.025f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(Modifier.background(PremiumTokens.Aurora, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) {
            Text("DISS", color = PremiumTokens.OnGradient, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
        }
        Column(Modifier.weight(1f)) {
            Text("Cross Dissolve · 500 ms", color = PremiumTokens.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("A/B blend · handles 0.25s + 0.25s · Fade to Black / Flash to White are the only solid midpoints",
                color = PremiumTokens.TextTertiary, fontSize = 9.sp, lineHeight = 12.sp)
        }
        listOf("Preview", "Export").forEach {
            Box(Modifier.border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(8.dp)).padding(horizontal = 9.dp, vertical = 6.dp)) {
                Text(it, color = PremiumTokens.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/* ============================== DOCK ============================== */

@Composable
fun PremiumDock(
    selected: PremiumDockTool,
    onSelect: (PremiumDockTool) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .premiumGlass(
                shape = RoundedCornerShape(PremiumTokens.RadiusDock),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            )
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PremiumDockTool.entries.forEach { tool ->
            val active = tool == selected
            Column(
                modifier = Modifier.width(if (tool == PremiumDockTool.AUTO_TEMPLATE) 68.dp else 50.dp).clickable { onSelect(tool) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .then(if (active) Modifier.border(1.dp, PremiumTokens.AuroraWide, RoundedCornerShape(13.dp)) else Modifier.border(1.dp, PremiumTokens.HairlineStrong, RoundedCornerShape(13.dp)))
                        .background(Color.White.copy(alpha = 0.035f), RoundedCornerShape(13.dp)),
                    Alignment.Center
                ) {
                    Icon(
                        dockIcon(tool), tool.label, Modifier.size(21.dp),
                        if (active) Color(0xFF8FF6FF) else PremiumTokens.TextSecondary
                    )
                }
                Text(tool.label, color = if (active) Color(0xFF8FF6FF) else PremiumTokens.TextSecondary,
                    fontSize = 8.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            }
        }
    }
}

private fun dockIcon(tool: PremiumDockTool): androidx.compose.ui.graphics.vector.ImageVector = when (tool) {
    PremiumDockTool.MEDIA -> Icons.Rounded.Image
    PremiumDockTool.AUDIO -> Icons.Rounded.GraphicEq
    PremiumDockTool.AUDIO_MIX -> Icons.Rounded.GraphicEq
    PremiumDockTool.TEXT -> Icons.Rounded.TextFields
    PremiumDockTool.CAPTIONS -> Icons.Rounded.Subtitles
    PremiumDockTool.TRANSITION -> Icons.Rounded.SwapHoriz
    PremiumDockTool.BACKGROUND -> Icons.Rounded.Wallpaper
    PremiumDockTool.OVERLAY -> Icons.Rounded.Layers
    PremiumDockTool.STICKERS -> Icons.Rounded.Star
    PremiumDockTool.FX -> Icons.Rounded.Tune
    PremiumDockTool.AUTO_TEMPLATE -> Icons.Filled.MovieFilter
    PremiumDockTool.FILTERS -> Icons.Rounded.ColorLens
    PremiumDockTool.MAGIC -> Icons.Filled.AutoFixHigh
    PremiumDockTool.COLOUR -> Icons.Outlined.Palette
    PremiumDockTool.ADJUST -> Icons.Rounded.Tune
    PremiumDockTool.MORE -> Icons.Rounded.MoreHoriz
}
