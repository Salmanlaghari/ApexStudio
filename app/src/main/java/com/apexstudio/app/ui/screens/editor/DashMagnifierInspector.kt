package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.DashMagnifier
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.beginDashMagnifierEdit
import com.apexstudio.app.presentation.viewmodel.closeDashMagnifierInspector
import com.apexstudio.app.presentation.viewmodel.deleteDashMagnifier
import com.apexstudio.app.presentation.viewmodel.updateDashMagnifier
import com.apexstudio.app.ui.theme.EditorPalette
import kotlin.math.roundToInt

/**
 * Dash Magnifier Adjust controls, shared by every surface that edits the
 * effect (Featured picker, effect stack row, Visual tab, timeline-segment
 * inspector) so the four manual sliders behave identically everywhere:
 * Factor / Vertical / Horizontal / Blur, each 0-100 with a value bubble,
 * plus Reset. Nothing here is a fixed default the user cannot change.
 */
@Composable
internal fun DashMagnifierSliders(
    effect: WorkspaceEffect,
    onEffectChange: (WorkspaceEffect) -> Unit,
    onGestureStart: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var gestureActive by remember { mutableStateOf(false) }
    fun beginGesture() {
        if (!gestureActive) {
            gestureActive = true
            onGestureStart()
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        DashSlider(
            label = "Factor",
            value01 = effect.dashFactor,
            testTag = "dash-slider-factor",
            onChange = { beginGesture(); onEffectChange(effect.copy(dashFactor = it)) },
            onFinished = { gestureActive = false }
        )
        DashSlider(
            label = "Vertical",
            value01 = effect.dashVertical,
            testTag = "dash-slider-vertical",
            onChange = { beginGesture(); onEffectChange(effect.copy(dashVertical = it)) },
            onFinished = { gestureActive = false }
        )
        DashSlider(
            label = "Horizontal",
            value01 = effect.dashHorizontal,
            testTag = "dash-slider-horizontal",
            onChange = { beginGesture(); onEffectChange(effect.copy(dashHorizontal = it)) },
            onFinished = { gestureActive = false }
        )
        DashSlider(
            label = "Blur",
            value01 = effect.dashBlur,
            testTag = "dash-slider-blur",
            onChange = { beginGesture(); onEffectChange(effect.copy(dashBlur = it)) },
            onFinished = { gestureActive = false }
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Factor = lens size + zoom · Blur = lens ke bahar ka blur",
                color = EditorPalette.TextSecondary, fontSize = 10.sp,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = {
                    onGestureStart()
                    onEffectChange(DashMagnifier.withDefaults(effect))
                },
                modifier = Modifier.testTag("dash-reset")
            ) { Text("Reset", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun DashSlider(
    label: String,
    value01: Float,
    testTag: String,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    val value100 = (value01.coerceIn(0f, 1f) * 100f).roundToInt()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label, color = EditorPalette.TextSecondary, fontSize = 12.sp,
            modifier = Modifier.width(76.dp)
        )
        Slider(
            value = value01.coerceIn(0f, 1f),
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f).testTag(testTag)
                .semantics { contentDescription = "Dash Magnifier $label" }
        )
        // Value bubble: the exact 0-100 number, always visible.
        Box(
            Modifier
                .width(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(EditorPalette.BgElevated)
                .border(1.dp, EditorPalette.NeonPurple, RoundedCornerShape(10.dp))
                .padding(horizontal = 6.dp, vertical = 3.dp)
                .testTag("$testTag-value"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "$value100", color = EditorPalette.TextPrimary,
                fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Demo thumbnail for the picker row: a drawn mini scene with the dashed
 * lens over it (magnified centre mark, blurred-looking edges). It depicts
 * the effect honestly; the Visual-tab card uses the rendered CPU-mirror
 * thumbnail of the user's own frame.
 */
@Composable
internal fun DashMagnifierThumbnail(modifier: Modifier = Modifier) {
    Canvas(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF2E7D8A), Color(0xFF7C3AED))
                )
            )
            .testTag("dash-thumbnail")
            .semantics { contentDescription = "Dash Magnifier demo" }
    ) {
        // Simple scene lines so the lens has something to magnify.
        val horizon = size.height * 0.68f
        drawLine(
            Color.White.copy(alpha = 0.35f),
            Offset(0f, horizon), Offset(size.width, horizon),
            strokeWidth = 1.5.dp.toPx()
        )
        drawCircle(
            Color(0xFFFFD166).copy(alpha = 0.8f),
            radius = size.minDimension * 0.10f,
            center = Offset(size.width * 0.78f, size.height * 0.24f)
        )
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = size.minDimension * 0.36f
        drawCircle(
            Color.White.copy(alpha = 0.16f), radius = radius, center = center
        )
        drawCircle(
            color = Color.White,
            radius = radius,
            center = center,
            style = Stroke(
                width = 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(
                    floatArrayOf(4.dp.toPx(), 3.dp.toPx()), 0f
                )
            )
        )
        // Magnified centre detail.
        drawCircle(
            Color.White.copy(alpha = 0.75f),
            radius = radius * 0.34f, center = center,
            style = Stroke(width = 1.4.dp.toPx())
        )
        drawLine(
            Color.White.copy(alpha = 0.75f),
            Offset(center.x - radius * 0.34f, center.y),
            Offset(center.x + radius * 0.34f, center.y),
            strokeWidth = 1.4.dp.toPx()
        )
    }
}

/**
 * Bottom-sheet Adjust inspector for the tapped Dash Magnifier segment.
 * Hosted from [AdjustmentLayerInspectorOverlay] (the always-composed
 * inspector host) so the editor structure stays untouched; selection and
 * sheet visibility are separate, like the adjustment inspector.
 */
@Composable
internal fun DashMagnifierInspectorOverlay(state: EditorState, vm: EditorViewModel) {
    if (!state.dashInspectorOpen) return
    val clipId = state.selectedDashClipId ?: return
    val effectIndex = state.selectedDashEffectIndex
    val clip = state.project?.clips?.firstOrNull { it.id == clipId } ?: return
    val effect = clip.workspaceEffects.getOrNull(effectIndex) ?: return
    if (!DashMagnifier.isDash(effect)) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF161D2E))
                .clickable(enabled = false) {}
                .padding(16.dp)
                .testTag("dash-inspector"),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DashMagnifierThumbnail(Modifier.size(36.dp))
                Column(
                    Modifier.weight(1f).padding(horizontal = 10.dp)
                ) {
                    Text(
                        "Dash Magnifier — Adjust",
                        color = Color(0xFFD6C2FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Segment ${(effect.endMs - effect.startMs) / 1000f}s · " +
                            "timeline par kinare drag karke trim karo",
                        color = EditorPalette.TextSecondary, fontSize = 11.sp
                    )
                }
                IconButton(
                    onClick = { vm.closeDashMagnifierInspector() },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Close Dash Magnifier adjust",
                        tint = Color(0xFFD6C2FF),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            DashMagnifierSliders(
                effect = effect,
                onEffectChange = { next ->
                    vm.updateDashMagnifier(clipId, effectIndex) { next }
                },
                onGestureStart = { vm.beginDashMagnifierEdit() }
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Enabled", color = Color.White, fontSize = 12.sp)
                Switch(
                    checked = effect.enabled,
                    onCheckedChange = { enabled ->
                        vm.beginDashMagnifierEdit()
                        vm.updateDashMagnifier(clipId, effectIndex) {
                            it.copy(enabled = enabled)
                        }
                    },
                    modifier = Modifier.testTag("dash-inspector-enabled")
                )
                Button(
                    onClick = { vm.closeDashMagnifierInspector() },
                    modifier = Modifier.testTag("dash-inspector-done")
                ) { Text("Done") }
                OutlinedButton(
                    onClick = { vm.deleteDashMagnifier(clipId, effectIndex) },
                    modifier = Modifier.testTag("dash-inspector-delete")
                ) { Text("Delete") }
                TextButton(onClick = { vm.closeDashMagnifierInspector() }) {
                    Text("Close")
                }
            }
            Text(
                "Preview aur export mein bilkul yahi lens chalega — " +
                    "segment ke bahar effect nahi lagega.",
                color = Color(0xFF9FB0CC), fontSize = 11.sp
            )
        }
    }
}
