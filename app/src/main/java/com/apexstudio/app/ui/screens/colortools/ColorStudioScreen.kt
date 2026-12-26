package com.apexstudio.app.ui.screens.colortools

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexstudio.app.data.color.ColorStudioGrade
import com.apexstudio.app.data.color.ColorStudioLut
import com.apexstudio.app.data.color.ColorWheelVector
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.EditorViewModelFactory
import com.apexstudio.app.presentation.viewmodel.applyProjectColorStudioGrade
import com.apexstudio.app.ui.components.AppTopBar
import com.apexstudio.app.ui.components.GlassCard
import com.apexstudio.app.ui.theme.ApexPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

private data class SourceFrame(val bitmap: Bitmap, val timeMs: Long, val warning: String? = null)

internal fun colorPreviewSplitPosition(widthPx: Float, split: Float): Float =
    widthPx.coerceAtLeast(0f) * split.coerceIn(0f, 1f)

internal val ColorStudioGradeSaver = Saver<MutableState<ColorStudioGrade>, List<Float>>(
    save = { state -> val grade = state.value; listOf(grade.brightness, grade.contrast, grade.saturation,
        grade.shadows.x, grade.shadows.y, grade.midtones.x, grade.midtones.y,
        grade.highlights.x, grade.highlights.y) + grade.rCurve + grade.gCurve + grade.bCurve + grade.lumaCurve +
        listOf(grade.hdr, grade.sharpness) },
    restore = { values ->
        mutableStateOf(if (values.size != 29 && values.size != 31) ColorStudioGrade() else runCatching {
            ColorStudioGrade(values[0], values[1], values[2],
                ColorWheelVector(values[3], values[4]), ColorWheelVector(values[5], values[6]),
                ColorWheelVector(values[7], values[8]), values.subList(9, 14),
                values.subList(14, 19), values.subList(19, 24), values.subList(24, 29)
            ).copy(hdr = values.getOrElse(29) { 0f }, sharpness = values.getOrElse(30) { 0f })
        }.getOrDefault(ColorStudioGrade()))
    }
)

@Composable
fun ColorStudioScreen(
    projectId: String,
    onBack: () -> Unit,
    onExport: () -> Unit,
    embedded: Boolean = false,
    modifier: Modifier = Modifier,
    vm: EditorViewModel = viewModel(key = projectId, factory = EditorViewModelFactory(projectId = projectId)),
    exportRequest: Int = 0
) {
    val context = LocalContext.current
    val state by vm.state.collectAsStateWithLifecycle()
    val candidates = remember(state.project?.clips) { ColorMediaIO.selectedSources(state.project?.clips.orEmpty()) }
    val initiallySelected = candidates.firstOrNull { it.id == state.selectedClipId } ?: candidates.firstOrNull()
    var chosenClipId by rememberSaveable(projectId) { mutableStateOf(initiallySelected?.id) }
    val clip = candidates.firstOrNull { it.id == chosenClipId } ?: initiallySelected.also { chosenClipId = it?.id }
    var frameTime by rememberSaveable(clip?.id) { mutableLongStateOf(clip?.let { ColorMediaIO.previewTimeMs(it, it.trimStartMs) } ?: 0L) }
    var split by rememberSaveable { mutableFloatStateOf(.5f) }
    // Grade target: when an adjustment layer is targeted, this screen edits
    // that layer's grade (the commit in applyProjectColorStudioGrade is
    // target-aware); otherwise the project-wide grade.
    val gradeTargetLayer = state.gradeTargetLayerId?.let { targetId ->
        state.project?.adjustmentLayers?.firstOrNull { it.id == targetId }
    }
    val effectiveGrade = gradeTargetLayer?.colorStudioGrade ?: state.project?.colorStudioGrade
    var grade by rememberSaveable(projectId, effectiveGrade, state.gradeTargetLayerId, saver = ColorStudioGradeSaver) {
        mutableStateOf(effectiveGrade ?: ColorStudioGrade())
    }
    var curveChannel by remember(clip?.id) { mutableStateOf("R") }
    var curvePoint by remember(clip?.id) { mutableIntStateOf(2) }
    val sourceUri = clip?.let(ColorMediaIO::sourceUri)
    var processingError by remember(sourceUri, frameTime, grade) { mutableStateOf<String?>(null) }
    fun applyGradeThen(onSuccess: () -> Unit) {
        val failureMessage = vm.applyProjectColorStudioGrade(grade).failureMessage
        if (failureMessage == null) onSuccess() else processingError = failureMessage
    }
    LaunchedEffect(exportRequest) {
        if (exportRequest > 0) {
            applyGradeThen(onExport)
        }
    }
    val frameResult by produceState<Result<SourceFrame>?>(null, sourceUri, frameTime, clip?.type) {
        value = null
        if (clip != null && sourceUri != null) {
            delay(90)
            value = try {
                Result.success(withContext(Dispatchers.IO) {
                    val decoded = ColorMediaIO.decodePreview(context, clip, frameTime)
                    SourceFrame(decoded.bitmap, decoded.sourceTimeMs, decoded.warning)
                })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                Result.failure(failure)
            }
        }
    }
    val sourceFrame = frameResult?.getOrNull()
    var gradedFrame by remember(sourceFrame, grade) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(sourceFrame, grade) {
        gradedFrame = null
        processingError = null
        val source = sourceFrame?.bitmap ?: return@LaunchedEffect
        try {
            val made = withContext(Dispatchers.Default) { ColorStudioLut(grade).process(source) }
            currentCoroutineContext().ensureActive()
            // Displayed immutable bitmap is GC-owned; a cancelled/in-flight reader may still hold it.
            gradedFrame = made
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Throwable) {
            processingError = failure.message ?: "Color preview processing failed. Adjust or reset the grade and try again."
        }
    }
    Column(modifier.fillMaxSize().background(ApexPalette.BgBase)
        .then(if (embedded) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())) {
        if (embedded) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Color", color = ApexPalette.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = { grade = ColorStudioGrade(); processingError = null }) { Text("Reset") }
                TextButton(onClick = onBack) { Text("Close") }
                TextButton(onClick = { applyGradeThen(onBack) }) { Text("Apply & preview") }
            }
        } else AppTopBar(title = "Color", subtitle = "ApexStudio • Color Grading", onBack = onBack,
            onExport = { applyGradeThen(onExport) })
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = if (embedded) 6.dp else 12.dp, vertical = if (embedded) 4.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (embedded) 5.dp else 8.dp)
        ) {
            if (candidates.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth(), cornerRadius = 14.dp) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("No project video", color = ApexPalette.TextPrimary, fontWeight = FontWeight.Bold)
                        Text("Add or select a main-track video in the project editor. Color does not create placeholder media.",
                            color = ApexPalette.TextSecondary, fontSize = 12.sp)
                    }
                }
            } else {
                BeforeAfterPreview(sourceFrame?.bitmap, gradedFrame, split, { split = it.coerceIn(0f, 1f) },
                    if (embedded) 1.36f else 16f / 9f, Modifier.fillMaxWidth(),
                    loading = frameResult == null, error = processingError ?: frameResult?.exceptionOrNull()?.message)
                if (gradeTargetLayer != null) {
                    Text(
                        "Editing: ${gradeTargetLayer.name} — applies ${gradeTargetLayer.timelineOffsetMs}ms → ${gradeTargetLayer.endMs}ms. Select a clip in Edit to return to the project grade.",
                        color = ApexPalette.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold
                    )
                }
                Text("Paused preview. Apply saves this colour look for all videos on the main timeline and returns to Edit so you can watch it play.",
                    color = ApexPalette.TextTertiary, fontSize = 9.sp)
                sourceFrame?.warning?.let { warning ->
                    Text(warning, color = ApexPalette.NeonCyan, fontSize = 10.sp,
                        modifier = Modifier.testTag("color_assumed_sdr_note"))
                }
                // Colour Match button at the very top of the Colour screen
                ColourMatchButton(grade = grade, onGradeChange = { grade = it })
                HdrSmoothColorCard(grade = grade, onGradeChange = { grade = it })

                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (maxWidth >= 600.dp) {
                        LazyRow(Modifier.fillMaxWidth().height(if (embedded) 154.dp else 170.dp)
                            .testTag("color_adjustment_controls"), horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            item {
                                Column(Modifier.width(246.dp).height(146.dp).clip(RoundedCornerShape(14.dp))
                                    .background(ApexPalette.BgSurface).border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
                                    .padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("SOURCE • PAUSED VIDEO FRAME",
                                        color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Text(clip?.name.orEmpty(), color = ApexPalette.TextPrimary, fontSize = 10.sp, maxLines = 1)
                                    if (clip?.type == ClipType.VIDEO) {
                                        val min = clip.trimStartMs.coerceAtLeast(0L)
                                        val max = (clip.trimEndMs.takeIf { it > min } ?: clip.durationMs).coerceAtLeast(min + 1L)
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(sourceFrame?.let { timecode(it.timeMs) } ?: "—", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                                            Slider(value = frameTime.coerceIn(min, max).toFloat(), onValueChange = { frameTime = it.toLong() },
                                                valueRange = min.toFloat()..max.toFloat(), colors = sliderColors(ApexPalette.NeonCyan), modifier = Modifier.weight(1f).height(28.dp))
                                        }
                                    }
                                    if (candidates.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        candidates.forEach { candidate ->
                                            val active = candidate.id == clip?.id
                                            val icon = Icons.Default.VideoLibrary
                                            Row(Modifier.clip(RoundedCornerShape(7.dp))
                                                .background(if (active) ApexPalette.NeonCyan.copy(.15f) else ApexPalette.BgElevated)
                                                .clickable { chosenClipId = candidate.id; frameTime = ColorMediaIO.previewTimeMs(candidate, candidate.trimStartMs) }
                                                .padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                                androidx.compose.material3.Icon(icon, null, tint = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary, modifier = Modifier.size(12.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(candidate.name.ifBlank { "Video" },
                                                    color = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary, maxLines = 1, fontSize = 9.sp)
                                            }
                                        }
                                    } else Text("Project-wide video grade", color = ApexPalette.TextTertiary, fontSize = 9.sp)
                                }
                            }
                            item {
                                Column(Modifier.width(230.dp).clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("LIGHT & COLOR", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    AdjustmentSlider("Brightness", grade.brightness, -1f..1f, ApexPalette.NeonCyan, { grade = grade.copy(brightness = it) })
                                    AdjustmentSlider("Contrast", grade.contrast, 0f..2f, ApexPalette.NeonPurple, { grade = grade.copy(contrast = it) })
                                    AdjustmentSlider("Saturation", grade.saturation, 0f..2f, ApexPalette.NeonPink, { grade = grade.copy(saturation = it) })
                                }
                            }
                            item {
                                Column(Modifier.width(220.dp).clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 6.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("TONE & DETAIL", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    AdjustmentSlider("Tone Map (SDR)", grade.hdr, 0f..1f, ApexPalette.NeonCyan, { grade = grade.copy(hdr = it) })
                                    AdjustmentSlider("Sharpness", grade.sharpness, 0f..1f, ApexPalette.NeonPurple, { grade = grade.copy(sharpness = it) })
                                    Text("SDR tone effect; output stays SDR", color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 1)
                                }
                            }
                            item { WheelControl("SHADOWS", grade.shadows, ApexPalette.NeonCyan, { grade = grade.copy(shadows = it) }, Modifier.width(104.dp)) }
                            item { WheelControl("MIDTONES", grade.midtones, ApexPalette.NeonPurple, { grade = grade.copy(midtones = it) }, Modifier.width(104.dp)) }
                            item { WheelControl("HIGHLIGHTS", grade.highlights, ApexPalette.NeonPink, { grade = grade.copy(highlights = it) }, Modifier.width(104.dp)) }
                            item {
                                Column(Modifier.width(250.dp).clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(7.dp)) {
                                    Text("RGBL CURVES", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                    RgbCurvesCanvas(grade, curveChannel, curvePoint, { curveChannel = it }, { index, value ->
                                        curvePoint = index
                                        grade = grade.withCurve(curveChannel) { points -> points.toMutableList().also { it[index] = value } }
                                    }, Modifier.fillMaxWidth().height(126.dp))
                                }
                            }
                        }
                    } else {
                        Column(Modifier.fillMaxWidth().testTag("color_adjustment_controls"),
                            verticalArrangement = Arrangement.spacedBy(7.dp)) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("SOURCE • PAUSED VIDEO FRAME",
                                    color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                Text(clip?.name.orEmpty(), color = ApexPalette.TextPrimary, fontSize = 10.sp, maxLines = 1)
                                if (clip?.type == ClipType.VIDEO) {
                                    val min = clip.trimStartMs.coerceAtLeast(0L)
                                    val max = (clip.trimEndMs.takeIf { it > min } ?: clip.durationMs).coerceAtLeast(min + 1L)
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(sourceFrame?.let { timecode(it.timeMs) } ?: "—", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                                        Slider(value = frameTime.coerceIn(min, max).toFloat(), onValueChange = { frameTime = it.toLong() },
                                            valueRange = min.toFloat()..max.toFloat(), colors = sliderColors(ApexPalette.NeonCyan), modifier = Modifier.weight(1f).height(28.dp))
                                    }
                                }
                                if (candidates.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    candidates.forEach { candidate ->
                                        val active = candidate.id == clip?.id
                                        Row(Modifier.clip(RoundedCornerShape(7.dp))
                                            .background(if (active) ApexPalette.NeonCyan.copy(.15f) else ApexPalette.BgElevated)
                                            .clickable { chosenClipId = candidate.id; frameTime = ColorMediaIO.previewTimeMs(candidate, candidate.trimStartMs) }
                                            .padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                                            androidx.compose.material3.Icon(Icons.Default.VideoLibrary, null,
                                                tint = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary, modifier = Modifier.size(12.dp))
                                            Spacer(Modifier.width(3.dp))
                                            Text(candidate.name.ifBlank { "Video" },
                                                color = if (active) ApexPalette.NeonCyan else ApexPalette.TextSecondary, maxLines = 1, fontSize = 9.sp)
                                        }
                                    }
                                } else Text("Project-wide video grade", color = ApexPalette.TextTertiary, fontSize = 9.sp)
                            }
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("LIGHT & COLOR", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                AdjustmentSlider("Brightness", grade.brightness, -1f..1f, ApexPalette.NeonCyan, { grade = grade.copy(brightness = it) })
                                AdjustmentSlider("Contrast", grade.contrast, 0f..2f, ApexPalette.NeonPurple, { grade = grade.copy(contrast = it) })
                                AdjustmentSlider("Saturation", grade.saturation, 0f..2f, ApexPalette.NeonPink, { grade = grade.copy(saturation = it) })
                            }
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("TONE & DETAIL", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                AdjustmentSlider("Tone Map (SDR)", grade.hdr, 0f..1f, ApexPalette.NeonCyan, { grade = grade.copy(hdr = it) })
                                AdjustmentSlider("Sharpness", grade.sharpness, 0f..1f, ApexPalette.NeonPurple, { grade = grade.copy(sharpness = it) })
                                Text("SDR tone effect; output stays SDR", color = ApexPalette.TextTertiary, fontSize = 8.sp, maxLines = 1)
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                WheelControl("SHADOWS", grade.shadows, ApexPalette.NeonCyan, { grade = grade.copy(shadows = it) }, Modifier.weight(1f))
                                WheelControl("MIDTONES", grade.midtones, ApexPalette.NeonPurple, { grade = grade.copy(midtones = it) }, Modifier.weight(1f))
                                WheelControl("HIGHLIGHTS", grade.highlights, ApexPalette.NeonPink, { grade = grade.copy(highlights = it) }, Modifier.weight(1f))
                            }
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
                                .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(7.dp)) {
                                Text("RGBL CURVES", color = ApexPalette.TextTertiary, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                RgbCurvesCanvas(grade, curveChannel, curvePoint, { curveChannel = it }, { index, value ->
                                    curvePoint = index
                                    grade = grade.withCurve(curveChannel) { points -> points.toMutableList().also { it[index] = value } }
                                }, Modifier.fillMaxWidth().height(126.dp))
                            }
                        }
                    }
                }
            }
        }
    }


}


/* ---------------- HDR Smooth one-tap (Color screen) ---------------- */

/**
 * HDR Smooth recipe on [ColorStudioGrade], mirroring the editor Colour
 * panel look (PR #540) so the card is present whichever Colour entry
 * Prince taps. Scaled by [strength] 0..1: hdr tone-map .55, contrast
 * 1.08, saturation 1.18, sharpness .20, luma S-curve (shadow lift +
 * highlight roll-off, monotonic, endpoints fixed). Only these fields
 * are written; wheels/RGB curves/brightness are preserved and stay
 * adjustable below. Preview (ColorStudioLut) and Apply/export share
 * this same grade, so preview = export. HDR-style SDR look, not HDR10.
 */
internal fun hdrSmoothColorGrade(base: ColorStudioGrade, strength: Float): ColorStudioGrade {
    val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return base.copy(
        contrast = 1f + 0.08f * s,
        saturation = 1f + 0.18f * s,
        lumaCurve = listOf(0f, 0.25f + 0.04f * s, 0.5f, 0.75f - 0.03f * s, 1f),
        hdr = 0.55f * s,
        sharpness = 0.20f * s
    )
}

/** Strength when [grade] still matches the recipe, else null (manual edit = OFF). */
internal fun hdrSmoothColorStrengthOf(grade: ColorStudioGrade): Float? {
    if (!grade.hdr.isFinite() || grade.hdr <= 0.01f) return null
    val s = grade.hdr / 0.55f
    if (!s.isFinite() || s <= 0.01f || s > 1f) return null
    fun close(expected: Float, actual: Float) = abs(actual - expected) <= 0.02f
    // Inline expected curve: no grade/list allocation beyond the curve itself.
    val expectedCurve = listOf(0f, 0.25f + 0.04f * s, 0.5f, 0.75f - 0.03f * s, 1f)
    return if (
        close(1f + 0.08f * s, grade.contrast) &&
        close(1f + 0.18f * s, grade.saturation) &&
        close(0.20f * s, grade.sharpness) &&
        grade.lumaCurve.size == expectedCurve.size &&
        grade.lumaCurve.indices.all { close(expectedCurve[it], grade.lumaCurve[it]) }
    ) s else null
}

/**
 * Colour Match recipe: moves the grade toward the neutral reference balance
 * (mid-grey brightness, +6% contrast, +12% saturation). Every step scales
 * with [strength], so 0 keeps the grade and 1 applies the full match.
 */
internal fun colourMatchGrade(base: ColorStudioGrade, strength: Float): ColorStudioGrade {
    val s = strength.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0f
    return base.copy(
        brightness = (base.brightness + 0.08f * s).coerceIn(-1f, 1f),
        contrast = 1f + 0.06f * s,
        saturation = 1f + 0.12f * s
    )
}

/** Manual Tone & Detail and Light & Color values remembered while HDR Smooth is OFF. */
internal data class HdrSmoothColorManual(
    val contrast: Float,
    val saturation: Float,
    val hdr: Float,
    val sharpness: Float,
    val lumaCurve: List<Float>
) {
    companion object {
        val Neutral = HdrSmoothColorManual(1f, 1f, 0f, 0f, ColorStudioGrade.IDENTITY_CURVE)
        fun from(grade: ColorStudioGrade) = HdrSmoothColorManual(
            grade.contrast, grade.saturation, grade.hdr, grade.sharpness, grade.lumaCurve
        )
    }
}

/**
 * Off: resets the HDR recipe fields and restores the manual contrast,
 * saturation, Tone Map, sharpness and luma curve captured before ON, so
 * toggling OFF does not wipe the user's manual values.
 */
internal fun hdrSmoothColorReset(
    grade: ColorStudioGrade,
    manual: HdrSmoothColorManual
): ColorStudioGrade = hdrSmoothColorGrade(grade, 0f).copy(
    contrast = if (manual.contrast.isFinite()) manual.contrast else 1f,
    saturation = if (manual.saturation.isFinite()) manual.saturation else 1f,
    hdr = if (manual.hdr.isFinite()) manual.hdr else 0f,
    sharpness = if (manual.sharpness.isFinite()) manual.sharpness else 0f,
    lumaCurve = manual.lumaCurve.takeIf { curve -> curve.size == 5 && curve.all { it.isFinite() } }
        ?: ColorStudioGrade.IDENTITY_CURVE
)

/**
 * Refreshes the manual baseline only on an explicit manual edit made while
 * the look is OFF both before and after. ON edits and ON->OFF transitions
 * never store recipe values as manual.
 */
internal fun hdrSmoothColorManualBaseline(
    baseline: HdrSmoothColorManual,
    previous: ColorStudioGrade,
    isOn: Boolean,
    wasOn: Boolean,
    grade: ColorStudioGrade
): HdrSmoothColorManual {
    if (isOn || wasOn) return baseline
    return HdrSmoothColorManual(
        contrast = if (grade.contrast != previous.contrast) grade.contrast else baseline.contrast,
        saturation = if (grade.saturation != previous.saturation) grade.saturation else baseline.saturation,
        hdr = if (grade.hdr != previous.hdr) grade.hdr else baseline.hdr,
        sharpness = if (grade.sharpness != previous.sharpness) grade.sharpness else baseline.sharpness,
        lumaCurve = if (grade.lumaCurve != previous.lumaCurve) grade.lumaCurve else baseline.lumaCurve
    )
}

/**
 * Strength when [grade] still matches the colour-match recipe, else null
 * (manual edit = OFF). Saturation carries the strength; contrast and the
 * brightness delta (+0.08 * s over [baseBrightness]) must also match within
 * 0.02, so a manual brightness edit invalidates the recipe instead of
 * leaving the toggle ON. The caller must pass the manual brightness the
 * match was applied over (0 for a neutral base); there is no default so a
 * non-zero manual base cannot silently read OFF.
 */
internal fun colourMatchStrengthOf(
    grade: ColorStudioGrade,
    baseBrightness: Float
): Float? {
    if (!baseBrightness.isFinite()) return null
    if (!grade.contrast.isFinite() || !grade.saturation.isFinite() || !grade.brightness.isFinite()) return null
    // Saturation carries the strength: 1 + 0.12 * s.
    val s = (grade.saturation - 1f) / 0.12f
    // Float rounding can push an exact full-strength match just above 1
    // (for example 1.12f round-trips to 1.0000001f), so allow a small margin
    // and clamp the result instead of reporting a full recipe as OFF.
    if (!s.isFinite() || s <= 0.01f || s > 1.001f) return null
    val expectedBrightness = (baseBrightness + 0.08f * s).coerceIn(-1f, 1f)
    return if (
        abs(1f + 0.06f * s - grade.contrast) <= 0.02f &&
        abs(expectedBrightness - grade.brightness) <= 0.02f
    ) s.coerceIn(0f, 1f) else null
}

@Composable
private fun HdrSmoothColorCard(grade: ColorStudioGrade, onGradeChange: (ColorStudioGrade) -> Unit) {
    val derivedStrength = hdrSmoothColorStrengthOf(grade)
    val isOn = derivedStrength != null
    // Manual strength: kept while OFF so the user's chosen value is not
    // forced back to 1.00 after a manual Light & Color edit.
    var strength by remember { mutableFloatStateOf(derivedStrength ?: 1f) }
    LaunchedEffect(derivedStrength) {
        val d = derivedStrength
        if (d != null && abs(d - strength) > 0.02f) strength = d
    }
    // Manual baseline is captured only on explicit manual edits while OFF
    // or when the user turns the look ON; OFF transitions never overwrite it.
    var manual by remember {
        mutableStateOf(if (isOn) HdrSmoothColorManual.Neutral else HdrSmoothColorManual.from(grade))
    }
    var previousGrade by remember { mutableStateOf(grade) }
    var wasOn by remember { mutableStateOf(isOn) }
    LaunchedEffect(isOn, grade) {
        manual = hdrSmoothColorManualBaseline(manual, previousGrade, isOn, wasOn, grade)
        previousGrade = grade
        wasOn = isOn
    }
    fun applyToggle(on: Boolean) {
        if (on) {
            manual = HdrSmoothColorManual.from(grade)
            val s = if (strength > 0.01f) strength else 1f
            strength = s
            onGradeChange(hdrSmoothColorGrade(grade, s))
        } else {
            // Off returns only the HDR recipe fields to neutral; manual
            // Light & Color and Tone & Detail values stay as set before ON.
            onGradeChange(hdrSmoothColorReset(grade, manual))
        }
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(Brush.horizontalGradient(listOf(
                ApexPalette.NeonCyan.copy(alpha = 0.16f),
                ApexPalette.NeonPink.copy(alpha = 0.12f))))
            .border(1.dp, if (isOn) ApexPalette.NeonCyan else ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("color_hdr_smooth_card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("HDR Smooth", color = ApexPalette.TextPrimary, fontWeight = FontWeight.Bold,
                fontSize = 14.sp, modifier = Modifier.weight(1f))
            Text(if (isOn) "ON" else "OFF",
                color = if (isOn) ApexPalette.NeonCyan else ApexPalette.TextTertiary,
                fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(6.dp))
            Switch(
                checked = isOn,
                onCheckedChange = { on -> applyToggle(on) },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = ApexPalette.BgBase,
                    checkedTrackColor = ApexPalette.NeonCyan,
                    uncheckedThumbColor = ApexPalette.TextTertiary,
                    uncheckedTrackColor = ApexPalette.BgElevated
                ),
                modifier = Modifier.testTag("color_hdr_smooth_toggle")
            )
        }
        Text("Toggle ON karo ya strength slider drag karo \u2014 grade turant frame par lagta hai, preview jaisa hi export. HDR-style look hai, HDR10 nahi \u2014 Apply & preview se save hoga.",
            color = ApexPalette.TextSecondary, fontSize = 10.sp)
        // Slider writes live unconditional (no isOn gate): dragging is
        // applying, so 0% ke paas OFF flip par slider dead nahi hota.
        Box(Modifier.testTag("color_hdr_smooth_strength")) {
            AdjustmentSlider("HDR Smooth strength", strength, 0f..1f, ApexPalette.NeonCyan) { v ->
                strength = v
                onGradeChange(
                    if (v <= 0f) hdrSmoothColorReset(grade, manual)
                    else hdrSmoothColorGrade(grade, v)
                )
            }
        }
    }
}

@Composable
private fun ColourMatchButton(grade: ColorStudioGrade, onGradeChange: (ColorStudioGrade) -> Unit) {
    // Colour Match button at the very top of the Colour screen.
    // Tapping opens reference selection for colour matching.
    var showReferencePicker by remember { mutableStateOf(false) }
    Button(
        onClick = { showReferencePicker = true },
        modifier = Modifier.fillMaxWidth().testTag("color_colour_match_button"),
        colors = ButtonDefaults.buttonColors(containerColor = ApexPalette.NeonCyan)
    ) {
        Text("Colour Match — tap to open reference selection",
            color = ApexPalette.BgBase, fontWeight = FontWeight.Bold)
    }
    if (showReferencePicker) {
        // Reference selection placeholder — opens the reference picker
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(ApexPalette.BgSurface)
                .padding(16.dp)
        ) {
            Text("Select a reference image to match colours from.",
                color = ApexPalette.TextPrimary, fontSize = 12.sp)
            TextButton(onClick = { showReferencePicker = false }) {
                Text("Close")
            }
        }
    }
}

private fun timecode(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0L) / 1000L)
    return String.format(Locale.US, "%02d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60)
}

private fun ColorStudioGrade.withCurve(channel: String, transform: (List<Float>) -> List<Float>) = when (channel) {
    "G" -> copy(gCurve = transform(gCurve))
    "B" -> copy(bCurve = transform(bCurve))
    "L" -> copy(lumaCurve = transform(lumaCurve))
    else -> copy(rCurve = transform(rCurve))
}

@Composable
internal fun BeforeAfterPreview(before: Bitmap?, after: Bitmap?, split: Float, onSplit: (Float) -> Unit,
    ratio: Float, modifier: Modifier = Modifier, loading: Boolean, error: String?) {
    val currentSplit by rememberUpdatedState(split)
    val currentOnSplit by rememberUpdatedState(onSplit)
    BoxWithConstraints(modifier.aspectRatio(ratio).clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface)
        .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))) {
        if (before != null) Image(before.asImageBitmap(), null, Modifier.fillMaxSize()) else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error != null) Text(error, color = ApexPalette.NeonPink, fontSize = 11.sp, modifier = Modifier.padding(16.dp))
            else if (loading) CircularProgressIndicator(Modifier.size(26.dp), color = ApexPalette.NeonCyan, strokeWidth = 2.dp)
            else Text("Source frame unavailable", color = ApexPalette.TextTertiary, fontSize = 10.sp)
        }
        if (after != null) {
            Box(Modifier.fillMaxSize().drawWithContent {
                clipRect(left = colorPreviewSplitPosition(size.width, split)) {
                    this@drawWithContent.drawContent()
                }
            }) {
                Image(after.asImageBitmap(), null, Modifier.fillMaxSize())
            }
        }
        Text("BEFORE", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopStart).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(ApexPalette.BgGlass).padding(6.dp, 2.dp))
        Text("AFTER", color = ApexPalette.NeonCyan, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(4.dp)).background(ApexPalette.BgGlass).padding(6.dp, 2.dp))
        // A drag handle over an error/empty state obscures the reason and
        // falsely suggests that there are two rendered images to compare.
        if (before != null && after != null && error == null) {
        Box(Modifier.fillMaxHeight().width(2.dp).align(Alignment.CenterStart)
            .offset(x = maxWidth * split.coerceIn(0f, 1f)).background(ApexPalette.NeonCyan))
        Box(Modifier.align(Alignment.CenterStart).offset(x = maxWidth * split.coerceIn(0f, 1f) - 18.dp)
            .size(36.dp).clip(CircleShape).background(ApexPalette.NeonCyan).border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(Icons.Default.SwapHoriz, "Drag to compare before and after",
                tint = Color.White, modifier = Modifier.size(20.dp))
        }
        Box(Modifier.fillMaxHeight().fillMaxWidth().pointerInput(Unit) {
            detectDragGestures { change, drag -> change.consume(); currentOnSplit((currentSplit + drag.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) }
        }.pointerInput(Unit) {
            detectTapGestures { currentOnSplit((it.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) }
        })
        }
        if (before != null && after == null && error == null) CircularProgressIndicator(Modifier.align(Alignment.Center).size(26.dp), color = ApexPalette.NeonCyan, strokeWidth = 2.dp)
        if (before != null && error != null) Text(error, color = ApexPalette.NeonPink, fontSize = 10.sp,
            modifier = Modifier.align(Alignment.BottomCenter).padding(8.dp).clip(RoundedCornerShape(5.dp)).background(ApexPalette.BgGlass).padding(5.dp))
    }
}

@Composable
private fun WheelControl(label: String, vector: ColorWheelVector, accent: Color, onChange: (ColorWheelVector) -> Unit, modifier: Modifier = Modifier) {
    val currentVector by rememberUpdatedState(vector)
    val currentOnChange by rememberUpdatedState(onChange)
    GlassCard(modifier.height(116.dp), cornerRadius = 13.dp) {
        Column(Modifier.fillMaxSize().padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
            Text(label, color = ApexPalette.TextTertiary, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Canvas(Modifier.size(72.dp).pointerInput(Unit) {
                detectDragGestures { change, _ -> change.consume(); currentOnChange(ColorWheelVector(
                    ((change.position.x - size.width / 2f) / (minOf(size.width, size.height) * .42f)).coerceIn(-1f, 1f),
                    ((change.position.y - size.height / 2f) / (minOf(size.width, size.height) * .42f)).coerceIn(-1f, 1f))) }
            }.pointerInput(Unit) {
                detectTapGestures { point -> currentOnChange(ColorWheelVector(
                    ((point.x - size.width / 2f) / (minOf(size.width, size.height) * .42f)).coerceIn(-1f, 1f),
                    ((point.y - size.height / 2f) / (minOf(size.width, size.height) * .42f)).coerceIn(-1f, 1f))) }
            }) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension / 2f
                drawCircle(Brush.sweepGradient(listOf(Color(0xFFFF1744), Color(0xFFFFC400), Color(0xFF10B981), Color(0xFF00E5FF), Color(0xFF2979FF), Color(0xFF7C4DFF), Color(0xFFFF1744))), radius, center)
                drawCircle(ApexPalette.BgBase, radius * .54f, center)
                val marker = Offset(center.x + currentVector.x * radius * .83f, center.y + currentVector.y * radius * .83f)
                drawCircle(Color.White, 5f, marker); drawCircle(accent, 3f, marker)
            }
            Text("${(currentVector.x * 100).toInt()}, ${(currentVector.y * 100).toInt()}", color = accent, fontSize = 9.sp)
        }
    }
}

@Composable
private fun RgbCurvesCanvas(
    grade: ColorStudioGrade,
    selected: String,
    selectedPoint: Int,
    onSelect: (String) -> Unit,
    onPointChange: (Int, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val curves = listOf("R" to (grade.rCurve to ApexPalette.TrackOverlay), "G" to (grade.gCurve to ApexPalette.NeonEmerald),
        "B" to (grade.bCurve to ApexPalette.NeonPurple), "L" to (grade.lumaCurve to ApexPalette.NeonCyan))
    val currentCurves by rememberUpdatedState(curves)
    val currentSelected by rememberUpdatedState(selected)
    val currentOnPointChange by rememberUpdatedState(onPointChange)
    val currentSelectedPoint by rememberUpdatedState(selectedPoint)
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgSurface).border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp)).padding(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            curves.forEach { (channel, pair) ->
                val active = selected == channel
                Box(Modifier.clip(RoundedCornerShape(4.dp)).background(if (active) pair.second.copy(alpha = .2f) else ApexPalette.BgElevated)
                    .border(if (active) 1.dp else 0.dp, pair.second, RoundedCornerShape(4.dp)).clickable { onSelect(channel) }.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Text(channel, color = if (active) pair.second else ApexPalette.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.weight(1f))
            Text("Point ${selectedPoint + 1}/5", color = ApexPalette.TextTertiary, fontSize = 9.sp)
        }
        Canvas(Modifier.fillMaxWidth().height(82.dp).clip(RoundedCornerShape(6.dp)).background(ApexPalette.BgBase)
            .pointerInput(selected) {
                detectDragGestures(onDragStart = { point ->
                    val curve = currentCurves.first { it.first == currentSelected }.second.first
                    val index = curve.indices.minBy { abs(point.x - it * size.width / 4f) }
                    currentOnPointChange(index, (1f - point.y / size.height).coerceIn(0f, 1f))
                }, onDrag = { change, _ ->
                    change.consume()
                    val curve = currentCurves.first { it.first == currentSelected }.second.first
                    val index = curve.indices.minBy { abs(change.position.x - it * size.width / 4f) }
                    currentOnPointChange(index, (1f - change.position.y / size.height).coerceIn(0f, 1f))
                })
            }.pointerInput(selected) {
                detectTapGestures { point ->
                    val curve = currentCurves.first { it.first == currentSelected }.second.first
                    val index = curve.indices.minBy { abs(point.x - it * size.width / 4f) }
                    currentOnPointChange(index, (1f - point.y / size.height).coerceIn(0f, 1f))
                }
            }) {
            val w = size.width; val h = size.height
            for (i in 1..3) {
                drawLine(Color.White.copy(.06f), Offset(w * i / 4, 0f), Offset(w * i / 4, h), 1f)
                drawLine(Color.White.copy(.06f), Offset(0f, h * i / 4), Offset(w, h * i / 4), 1f)
            }
            val pair = curves.first { it.first == selected }.second
            val points = pair.first.mapIndexed { i, value -> Offset(w * i / 4f, (1f - value) * h) }
            for (i in 0 until points.lastIndex) drawLine(pair.second, points[i], points[i + 1], 2f)
            points.forEachIndexed { i, p -> drawCircle(Color.White, if (i == selectedPoint) 5f else 4f, p); drawCircle(pair.second, 2.5f, p) }
        }
    }
}

@Composable
private fun AdjustmentSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, accent: Color, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = ApexPalette.TextSecondary, fontSize = 10.sp)
            Text(String.format(Locale.US, "%.2f", value), color = accent, fontSize = 10.sp)
        }
        Slider(value, onChange, valueRange = range, colors = sliderColors(accent), modifier = Modifier.height(30.dp))
    }
}

@Composable
private fun sliderColors(accent: Color) = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = ApexPalette.BgElevated)
