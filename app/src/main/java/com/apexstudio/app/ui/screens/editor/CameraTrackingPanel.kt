package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditLocationAlt
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.CameraSubjectCandidate
import com.apexstudio.app.domain.model.CameraTrackingMath
import com.apexstudio.app.domain.model.CameraTrackingSettings
import com.apexstudio.app.domain.model.FaceEffectStyle
import com.apexstudio.app.domain.model.TrackingSubjectSource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private val CtSurface = Color(0xFF0E171D)
private val CtCard = Color(0xFF14222D)
private val CtBorder = Color(0xFF22323B)
private val CtCyan = Color(0xFF00E5DF)
private val CtBlue = Color(0xFF2E9BFF)
private val CtViolet = Color(0xFF9C5CE6)
private val CtWarm = Color(0xFFFFF4DC)
private val CtTextPrimary = Color(0xFFEAF6F8)
private val CtTextMuted = Color(0xFF8CA5B5)

/**
 * Interactive overlay rendered over the preview frame while Camera Tracking is open.
 * Shows real detected subjects (frontal faces, side profiles, edge-of-frame bodies) for
 * tap-to-select, plus tap-to-place manual keyframe correction.
 */
@Composable
fun CameraTrackingPreviewOverlay(
    settings: CameraTrackingSettings,
    clipLocalMs: Long,
    candidates: List<CameraSubjectCandidate>,
    selectedCandidateId: Int?,
    manualAdjustMode: Boolean,
    onSelectCandidate: (CameraSubjectCandidate) -> Unit,
    onManualKeyframeTap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val frame = CameraTrackingMath.interpolateAt(settings, clipLocalMs)

    Box(
        modifier = modifier
            .pointerInput(candidates, manualAdjustMode, settings.enabled) {
                detectTapGestures { offset ->
                    val w = size.width.toFloat().coerceAtLeast(1f)
                    val h = size.height.toFloat().coerceAtLeast(1f)
                    val nx = (offset.x / w).coerceIn(0f, 1f)
                    val ny = (offset.y / h).coerceIn(0f, 1f)
                    if (manualAdjustMode) {
                        onManualKeyframeTap(nx, ny)
                    } else {
                        // Pick tapped candidate (even side-profile or at frame edge).
                        val hit = candidates.firstOrNull { it.box.contains(nx, ny, pad = 0.04f) }
                        if (hit != null) onSelectCandidate(hit)
                    }
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Draw detected multi-person candidate boxes when not actively adjusting manually.
            if (!manualAdjustMode && candidates.isNotEmpty()) {
                for (c in candidates) {
                    val isSelected = c.subjectId == selectedCandidateId
                    val rectColor = if (isSelected) CtCyan else Color.White.copy(alpha = 0.65f)
                    val strokeWidth = if (isSelected) 3.dp.toPx() else 1.8.dp.toPx()
                    val dash = if (isSelected) null else PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    val left = c.box.left * w
                    val top = c.box.top * h
                    val bw = c.box.width * w
                    val bh = c.box.height * h
                    drawRoundRect(
                        color = rectColor,
                        topLeft = Offset(left, top),
                        size = Size(bw, bh),
                        cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                        style = Stroke(width = strokeWidth, pathEffect = dash),
                    )
                }
            }

            // Draw manual keyframe reticle when manual adjust mode is active.
            if (manualAdjustMode) {
                val cx = (if (settings.hasTrackData) frame.outputSubjectCenterX else 0.5f).coerceIn(0.05f, 0.95f) * w
                val cy = (if (settings.hasTrackData) frame.outputSubjectCenterY else 0.45f).coerceIn(0.05f, 0.95f) * h
                drawCircle(
                    color = CtCyan.copy(alpha = 0.85f),
                    radius = 22.dp.toPx(),
                    center = Offset(cx, cy),
                    style = Stroke(width = 2.5.dp.toPx()),
                )
                drawLine(CtCyan, Offset(cx - 32.dp.toPx(), cy), Offset(cx + 32.dp.toPx(), cy), strokeWidth = 2.dp.toPx())
                drawLine(CtCyan, Offset(cx, cy - 32.dp.toPx()), Offset(cx, cy + 32.dp.toPx()), strokeWidth = 2.dp.toPx())
            }
        }
    }
}

/** One-click Camera Tracking & Face Effect control sheet matching ApexStudio's dark cyan design. */
@Composable
fun CameraTrackingPanel(
    clipId: String?,
    settings: CameraTrackingSettings,
    analyzing: Boolean,
    progress: Float,
    message: String,
    candidates: List<CameraSubjectCandidate>,
    selectedCandidateId: Int?,
    manualAdjustMode: Boolean,
    onTrackOneClick: () -> Unit,
    onCancelTracking: () -> Unit,
    onRescanSubjects: () -> Unit,
    onSelectCandidate: (CameraSubjectCandidate) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onSmoothingChange: (Float, Boolean) -> Unit,
    onZoomChange: (Float, Boolean) -> Unit,
    onEffectStyleChange: (FaceEffectStyle) -> Unit,
    onEffectIntensityChange: (Float, Boolean) -> Unit,
    onToggleManualAdjust: () -> Unit,
    onReset: () -> Unit,
    onClose: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "face_effect_grid_anim")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "effect_phase",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(CtSurface)
            .border(1.dp, CtBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .verticalScroll(rememberScrollState())
            .testTag("camera_tracking_panel"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(CtCyan.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.CenterFocusStrong,
                        contentDescription = null,
                        tint = CtCyan,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Column {
                    Text(
                        text = "Camera Tracking",
                        color = CtTextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    val sourceText = when {
                        analyzing -> "Analyzing clip…"
                        !settings.hasTrackData -> "Face + side profile + body"
                        settings.primarySource == TrackingSubjectSource.POSE_PROFILE -> "Locked · Side Profile"
                        settings.primarySource == TrackingSubjectSource.POSE_BODY -> "Locked · Body Fallback"
                        settings.primarySource == TrackingSubjectSource.TEMPLATE -> "Locked · Appearance"
                        settings.usedPoseFallback -> "Locked · Face + Side/Body"
                        else -> "Locked · Face"
                    }
                    Text(
                        text = sourceText,
                        color = if (settings.isActive) CtCyan else CtTextMuted,
                        fontSize = 11.sp,
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = settings.enabled,
                    onCheckedChange = onEnabledChange,
                    enabled = clipId != null && settings.hasTrackData,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = CtSurface,
                        checkedTrackColor = CtCyan,
                        uncheckedTrackColor = CtBorder,
                    ),
                    modifier = Modifier.testTag("camera_tracking_toggle"),
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).testTag("camera_tracking_close"),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close camera tracking", tint = CtTextMuted)
                }
            }
        }

        if (clipId == null) {
            Text(
                text = "Select a main-track video clip to track a person or face.",
                color = CtTextMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            return@Column
        }

        // One-Click Track button or Cancel during analysis
        if (analyzing) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(CtCard)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Tracking subject… ${(progress * 100).roundToInt()}%",
                        color = CtTextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    OutlinedButton(
                        onClick = onCancelTracking,
                        modifier = Modifier.testTag("camera_tracking_cancel"),
                    ) {
                        Text("Cancel", color = CtCyan, fontSize = 12.sp)
                    }
                }
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = CtCyan,
                    trackColor = CtBorder,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onTrackOneClick,
                    colors = ButtonDefaults.buttonColors(containerColor = CtCyan, contentColor = CtSurface),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("camera_tracking_one_click"),
                ) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (settings.hasTrackData) "Re-Track Subject" else "One-Click Track",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    )
                }
                OutlinedButton(
                    onClick = onRescanSubjects,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("camera_tracking_rescan"),
                ) {
                    Icon(Icons.Filled.PersonSearch, contentDescription = "Detect people in frame", tint = CtCyan, modifier = Modifier.size(18.dp))
                }
            }
        }

        if (message.isNotBlank() && !analyzing) {
            Text(
                text = message,
                color = if (message.startsWith("No person") || message.startsWith("Could not")) {
                    Color(0xFFFFB74D)
                } else CtCyan,
                fontSize = 12.sp,
            )
        }

        // Multi-person subject selector (works for frontal, side profile, edge of frame)
        if (candidates.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (candidates.size > 1) "Select Person (${candidates.size} detected)" else "Detected Subject",
                    color = CtTextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { candidate ->
                        val active = candidate.subjectId == selectedCandidateId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) CtCyan.copy(alpha = 0.18f) else CtCard)
                                .border(1.dp, if (active) CtCyan else CtBorder, RoundedCornerShape(10.dp))
                                .clickable { onSelectCandidate(candidate) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("camera_tracking_subject_${candidate.subjectId}"),
                        ) {
                            Text(
                                text = candidate.label,
                                color = if (active) CtCyan else CtTextPrimary,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
            }
        }

        // Face Effect 4x2 grid matching Prince's reference
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Face Effect",
                color = CtTextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
            val rows = FaceEffectStyle.entries.chunked(4)
            rows.forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowItems.forEach { style ->
                        val selected = settings.effectStyle == style
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) CtCyan.copy(alpha = 0.14f) else CtCard)
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) CtCyan else CtBorder,
                                    shape = RoundedCornerShape(12.dp),
                                )
                                .clickable { onEffectStyleChange(style) }
                                .padding(6.dp)
                                .testTag("face_effect_${style.id}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            FaceEffectPreviewTile(
                                style = style,
                                phase = animPhase,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF091015)),
                            )
                            Text(
                                text = style.label,
                                color = if (selected) CtCyan else CtTextPrimary,
                                fontSize = 10.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }

        // Manual controls: Smoothing, Zoom, Effect Intensity
        CtSliderRow(
            label = "Smoothing",
            value = settings.smoothing,
            valueLabel = "${(settings.smoothing * 100).roundToInt()}%",
            testTag = "camera_tracking_smoothing",
            onValueChange = { onSmoothingChange(it, false) },
            onValueChangeFinished = { onSmoothingChange(settings.smoothing, true) },
        )
        val zoomFactor = CameraTrackingMath.zoomFactorFor(settings.zoomAmount)
        CtSliderRow(
            label = "Camera Zoom",
            value = settings.zoomAmount,
            valueLabel = String.format("%.2fx", zoomFactor),
            testTag = "camera_tracking_zoom",
            onValueChange = { onZoomChange(it, false) },
            onValueChangeFinished = { onZoomChange(settings.zoomAmount, true) },
        )
        CtSliderRow(
            label = "Effect Intensity",
            value = settings.effectIntensity,
            valueLabel = "${(settings.effectIntensity * 100).roundToInt()}%",
            testTag = "camera_tracking_intensity",
            onValueChange = { onEffectIntensityChange(it, false) },
            onValueChangeFinished = { onEffectIntensityChange(settings.effectIntensity, true) },
        )

        // Manual keyframe correction & Reset
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = onToggleManualAdjust,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("camera_tracking_manual_keyframe"),
            ) {
                Icon(
                    Icons.Filled.EditLocationAlt,
                    contentDescription = null,
                    tint = if (manualAdjustMode) CtCyan else CtTextPrimary,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (manualAdjustMode) "Tap Frame to Pin" else "Manual Keyframe",
                    color = if (manualAdjustMode) CtCyan else CtTextPrimary,
                    fontSize = 12.sp,
                )
            }
            OutlinedButton(
                onClick = onReset,
                enabled = settings.hasTrackData || manualAdjustMode,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp).testTag("camera_tracking_reset"),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = "Reset camera tracking", tint = CtTextMuted, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Reset", color = CtTextMuted, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun CtSliderRow(
    label: String,
    value: Float,
    valueLabel: String,
    testTag: String,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, color = CtTextPrimary, fontSize = 12.sp)
            Text(valueLabel, color = CtCyan, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            colors = SliderDefaults.colors(
                thumbColor = CtCyan,
                activeTrackColor = CtCyan,
                inactiveTrackColor = CtBorder,
            ),
            modifier = Modifier.fillMaxWidth().testTag(testTag),
        )
    }
}

/** Procedural animated preview tile mirroring each real GL face effect shader. */
@Composable
private fun FaceEffectPreviewTile(
    style: FaceEffectStyle,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.52f
        val r = minOf(w, h) * 0.28f

        // Subtle head silhouette anchor inside each tile
        drawCircle(color = Color.White.copy(alpha = 0.14f), radius = r * 0.72f, center = Offset(cx, cy))

        when (style) {
            FaceEffectStyle.FACE_TRACKING -> {
                val b = r * 1.25f
                val l = b * 0.42f
                val s = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                drawLine(CtCyan, Offset(cx - b, cy - b), Offset(cx - b + l, cy - b), s.width)
                drawLine(CtCyan, Offset(cx - b, cy - b), Offset(cx - b, cy - b + l), s.width)
                drawLine(CtCyan, Offset(cx + b, cy - b), Offset(cx + b - l, cy - b), s.width)
                drawLine(CtCyan, Offset(cx + b, cy - b), Offset(cx + b, cy - b + l), s.width)
                drawLine(CtCyan, Offset(cx - b, cy + b), Offset(cx - b + l, cy + b), s.width)
                drawLine(CtCyan, Offset(cx - b, cy + b), Offset(cx - b, cy + b - l), s.width)
                drawLine(CtCyan, Offset(cx + b, cy + b), Offset(cx + b - l, cy + b), s.width)
                drawLine(CtCyan, Offset(cx + b, cy + b), Offset(cx + b, cy + b - l), s.width)
                drawCircle(CtCyan.copy(alpha = 0.65f + 0.35f * sin(phase * 2f * PI.toFloat())), 2.5.dp.toPx(), Offset(cx, cy))
            }
            FaceEffectStyle.STUDIO_FLASH -> {
                val pulse = 0.55f + 0.45f * sin(phase * 2f * PI.toFloat())
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(CtWarm.copy(alpha = 0.9f * pulse), CtCyan.copy(alpha = 0.25f * pulse), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r * 2.1f,
                    ),
                    radius = r * 2.1f,
                    center = Offset(cx, cy),
                )
            }
            FaceEffectStyle.ELECTRIC_SCAN -> {
                val y = cy - r * 1.2f + r * 2.4f * phase
                drawRect(
                    color = CtCyan.copy(alpha = 0.35f),
                    topLeft = Offset(cx - r * 1.2f, cy - r * 1.2f),
                    size = Size(r * 2.4f, r * 2.4f),
                    style = Stroke(1.dp.toPx()),
                )
                drawLine(CtCyan, Offset(cx - r * 1.3f, y), Offset(cx + r * 1.3f, y), strokeWidth = 2.5.dp.toPx())
                drawLine(CtWarm, Offset(cx - r * 1.1f, y), Offset(cx + r * 1.1f, y), strokeWidth = 1.dp.toPx())
            }
            FaceEffectStyle.SOUND_WAVE -> {
                for (i in 0..2) {
                    val p = (phase + i * 0.33f) % 1f
                    drawCircle(
                        color = (if (i % 2 == 0) CtCyan else CtViolet).copy(alpha = (1f - p) * 0.9f),
                        radius = r * (0.65f + p * 1.25f),
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.8.dp.toPx()),
                    )
                }
            }
            FaceEffectStyle.GLOW_BLUR -> {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(CtCyan.copy(alpha = 0.15f), CtCyan.copy(alpha = 0.6f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = r * 1.8f,
                    ),
                    radius = r * 1.8f,
                    center = Offset(cx, cy),
                )
                drawCircle(CtWarm.copy(alpha = 0.55f), r * 0.85f, Offset(cx, cy), style = Stroke(1.8.dp.toPx()))
            }
            FaceEffectStyle.ELECTRICITY -> {
                val path = Path()
                val pts = 16
                for (i in 0..pts) {
                    val ang = (i.toFloat() / pts) * 2f * PI.toFloat()
                    val j = sin(ang * 5f + phase * 18f) * r * 0.22f
                    val px = cx + cos(ang) * (r * 1.15f + j)
                    val py = cy + sin(ang) * (r * 1.15f + j)
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
                drawPath(path, CtBlue, style = Stroke(2.dp.toPx()))
                drawPath(path, CtWarm.copy(alpha = 0.7f), style = Stroke(0.8.dp.toPx()))
            }
            FaceEffectStyle.LIGHTNING -> {
                val dx = sin(phase * 12f) * r * 0.2f
                val bolt = Path().apply {
                    moveTo(cx - r * 0.7f + dx, 4.dp.toPx())
                    lineTo(cx - r * 0.3f, cy - r * 0.3f)
                    lineTo(cx - r * 0.8f, cy + r * 0.1f)
                    lineTo(cx - r * 0.35f - dx, h - 4.dp.toPx())
                }
                drawPath(bolt, CtBlue, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                drawPath(bolt, CtWarm, style = Stroke(1.dp.toPx(), cap = StrokeCap.Round))
            }
            FaceEffectStyle.ELECTRIC_FLAME -> {
                val flame = Path().apply {
                    moveTo(cx, cy - r * 1.55f - sin(phase * 10f) * 3.dp.toPx())
                    cubicTo(cx + r * 1.2f, cy - r * 0.3f, cx + r * 1.1f, cy + r * 1.2f, cx, cy + r * 1.2f)
                    cubicTo(cx - r * 1.1f, cy + r * 1.2f, cx - r * 1.2f, cy - r * 0.3f, cx, cy - r * 1.55f - sin(phase * 10f) * 3.dp.toPx())
                }
                drawPath(
                    flame,
                    brush = Brush.verticalGradient(listOf(CtWarm, CtCyan, CtViolet)),
                    style = Stroke(width = 2.4.dp.toPx()),
                )
            }
        }
    }
}
