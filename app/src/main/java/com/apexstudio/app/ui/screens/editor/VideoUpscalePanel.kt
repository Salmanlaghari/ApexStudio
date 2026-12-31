package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.video.EnhanceOptions
import com.apexstudio.app.data.video.EnhanceRangeMode
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.VideoUpscaleUiState
import com.apexstudio.app.presentation.viewmodel.applyExistingVideoUpscale
import com.apexstudio.app.presentation.viewmodel.cancelExistingVideoUpscale
import com.apexstudio.app.presentation.viewmodel.selectClip
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

@Composable
fun VideoUpscaleOverlay(vm: EditorViewModel, onClose: () -> Unit) {
    val editor by vm.state.collectAsState()
    val progress by vm.videoUpscaleUi.collectAsState()
    // Captured target changes only through the explicit source-choice action below.
    var target by remember {
        val project = vm.state.value.project
        mutableStateOf(project?.clips?.firstOrNull { it.id == vm.state.value.selectedClipId }
            ?.let { project.id to it })
    }
    // The overlay owns the enhance choices; every chip changes real processing.
    var enhanceOptions by remember { mutableStateOf(EnhanceOptions()) }
    val clip = target?.second
    val mainVideo = timelinePreviewClip(editor.project?.clips.orEmpty(), editor.playerPositionMs)
        ?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
    val eligible = clip != null && clip.type == ClipType.VIDEO && clip.trackIndex == 0 &&
        editor.project?.id == target?.first && editor.selectedClipId == clip.id &&
        editor.project?.clips?.firstOrNull { it.id == clip.id } == clip
    VideoUpscalePanel(eligible, progress,
        onApply = { opts -> target?.let { vm.applyExistingVideoUpscale(it.first, it.second, opts, opts.addAsNew) } },
        onCancel = vm::cancelExistingVideoUpscale,
        onClose = { if (progress.processing) vm.cancelExistingVideoUpscale(); onClose() },
        sourceDurationMs = clip?.durationMs,
        trimStartMs = clip?.trimStartMs ?: 0L,
        trimEndMs = clip?.trimEndMs ?: (clip?.durationMs ?: 0L),
        onChooseMainVideo = mainVideo?.let { source -> {
            editor.project?.let { project ->
                vm.selectClip(source.id)
                target = project.id to source
            }
        } },
        mainVideoName = mainVideo?.name,
        options = enhanceOptions,
        onOptionsChange = { enhanceOptions = it.normalized() })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoUpscalePanel(
    eligible: Boolean,
    progress: VideoUpscaleUiState,
    onApply: (EnhanceOptions) -> Unit,
    onCancel: () -> Unit,
    onClose: () -> Unit,
    sourceDurationMs: Long? = null,
    trimStartMs: Long = 0L,
    trimEndMs: Long = 0L,
    onChooseMainVideo: (() -> Unit)? = null,
    mainVideoName: String? = null,
    options: EnhanceOptions = EnhanceOptions(),
    onOptionsChange: ((EnhanceOptions) -> Unit)? = null,
) {
    // Overlay-held state wins; local state only backs direct/internal use.
    var localOptions by remember { mutableStateOf(EnhanceOptions()) }
    val effectiveOptions = (onOptionsChange != null).let { if (it) options.normalized() else localOptions }
    fun updateOptions(next: EnhanceOptions) {
        val normalized = next.normalized()
        if (onOptionsChange != null) onOptionsChange(normalized) else localOptions = normalized
    }
    val planNote = sourceDurationMs?.let {
        com.apexstudio.app.data.video.EnhanceRangeMath.plainPlanNote(
            it, trimStartMs, trimEndMs, 0, effectiveOptions
        )
    }
    // Upscale factor: 3 = bundled ESPCN AI model; 2 / 4 = client-side fallback scaler.
    var upscaleScale by remember { mutableStateOf(3) }
    // Keep the original asset untouched by default: add the enhanced render as a new clip.
    var addAsNew by remember { mutableStateOf(true) }
    ModalBottomSheet(onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = ApexPalette.BgSurface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Video enhancement", style = MaterialTheme.typography.titleLarge)
            if (!eligible && !progress.processing) Text("Choose a video on the main track. Processing starts only when you tap Enhance.")
            if (!eligible && !progress.processing && onChooseMainVideo != null) {
                TextButton(onClick = onChooseMainVideo, modifier = Modifier.testTag("choose_main_video_upscale")) {
                    Text("Use preview video: ${mainVideoName.orEmpty()}")
                }
            }
            planNote?.let { Text(it, modifier = Modifier.testTag("video_upscale_plan_note")) }
            if (progress.outputUri != null) {
                Card(modifier = Modifier.fillMaxWidth().testTag("video_upscale_result")) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Enhanced video ready", style = MaterialTheme.typography.titleMedium)
                        Text("Preview the new version. Undo can restore the original.",
                            style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().testTag("review_project_video_upscale")) {
                            Text("Review video")
                        }
                    }
                }
            }

            Text("Range", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = effectiveOptions.rangeMode == EnhanceRangeMode.TRIM,
                    onClick = { updateOptions(effectiveOptions.copy(rangeMode = EnhanceRangeMode.TRIM)) },
                    label = { Text("Trim part") },
                    modifier = Modifier.testTag("enhance_range_trim")
                )
                FilterChip(
                    selected = effectiveOptions.rangeMode == EnhanceRangeMode.FULL,
                    onClick = { updateOptions(effectiveOptions.copy(rangeMode = EnhanceRangeMode.FULL)) },
                    label = { Text("Full video") },
                    modifier = Modifier.testTag("enhance_range_full")
                )
            }

            Text("Frame rate", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = effectiveOptions.fpsCap == 30,
                    onClick = { updateOptions(effectiveOptions.copy(fpsCap = 30)) },
                    label = { Text("30 fps") },
                    modifier = Modifier.testTag("enhance_fps_30")
                )
                FilterChip(
                    selected = effectiveOptions.fpsCap == 60,
                    onClick = { updateOptions(effectiveOptions.copy(fpsCap = 60)) },
                    label = { Text("60 fps") },
                    modifier = Modifier.testTag("enhance_fps_60")
                )
            }

            Text("Output quality", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !effectiveOptions.output4k,
                    onClick = { updateOptions(effectiveOptions.copy(output4k = false)) },
                    label = { Text("HD") },
                    modifier = Modifier.testTag("enhance_output_hd")
                )
                FilterChip(
                    selected = effectiveOptions.output4k,
                    onClick = { updateOptions(effectiveOptions.copy(output4k = true)) },
                    label = { Text("4K") },
                    modifier = Modifier.testTag("enhance_output_4k")
                )
            }

            Text("Upscale factor", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val scales = listOf(2 to "2×", 3 to "3×", 4 to "4×")
                scales.forEach { (factor, label) ->
                    val ai = factor == 3
                    FilterChip(
                        selected = upscaleScale == factor,
                        onClick = { upscaleScale = factor },
                        label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (ai) "$label (AI model)" else "$label (client-side)")
                                if (!ai) Text(" · fallback", style = MaterialTheme.typography.labelSmall)
                            }
                        },
                        modifier = Modifier.testTag("enhance_scale_$factor")
                    )
                }
            }
            Text(
                "3× uses the bundled ESPCN AI model. 2× / 4× use the on-device scaler (no model, no network).",
                style = MaterialTheme.typography.bodySmall,
                color = ApexPalette.TextSecondary
            )

            if (effectiveOptions.rangeMode == EnhanceRangeMode.FULL &&
                effectiveOptions.fpsCap == 60 && effectiveOptions.output4k) {
                Text(
                    "Full video + 60 fps + 4K bohat slow ho sakta hai. " +
                        "Agar 5 minute lamba video hai to bahut time lagega.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("video_upscale_slow_warning")
                )
            }

            Text("Create a sharper 3× version of this video. Preview and export will use it after processing; the original stays available with Undo.")
            if (effectiveOptions.output4k) {
                Text("Works with videos up to 1280×720 (portrait up to 720×1280). Output is up to 4K (portrait equivalent). Audio must be silent or AAC.",
                    style = MaterialTheme.typography.bodySmall)
            } else {
                Text("Works with videos up to 640×360 (portrait up to 360×640). Output is up to 1080p (portrait equivalent). Audio must be silent or AAC.",
                    style = MaterialTheme.typography.bodySmall)
            }
            Text(
                if (effectiveOptions.rangeMode == EnhanceRangeMode.FULL) {
                    "The full video is enhanced (up to 5 minutes of it). Videos faster than ${effectiveOptions.fpsCap} fps are processed at ${effectiveOptions.fpsCap} fps. Progress and Cancel are available."
                } else {
                    "Only the part you kept on the timeline is enhanced (up to 5 minutes of it). Videos faster than ${effectiveOptions.fpsCap} fps are processed at ${effectiveOptions.fpsCap} fps. Progress and Cancel are available."
                },
                style = MaterialTheme.typography.bodySmall
            )
            if (progress.processing) {
                Text(progress.message.ifBlank { "Enhancing video…" }, modifier = Modifier.testTag("video_upscale_status"))
                LinearProgressIndicator(
                    progress = { progress.progress01.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().testTag("video_upscale_progress")
                )
                val percent = (progress.progress01.coerceIn(0f, 1f) * 100f).toInt()
                progress.etaSec?.let { eta ->
                    Text(
                        "$percent% • ${formatEta(eta)} left",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("video_upscale_eta")
                    )
                } ?: Text(
                    "$percent%",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("video_upscale_eta")
                )
            } else if (progress.outputUri == null && progress.message.isNotBlank()) {
                Text(progress.message, modifier = Modifier.testTag("video_upscale_status"))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Switch(
                    checked = addAsNew,
                    onCheckedChange = { addAsNew = it },
                    colors = androidx.compose.material3.SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF7F52FF),
                        checkedTrackColor = Color(0xFF7F52FF).copy(alpha = 0.5f)
                    )
                )
                Column {
                    Text(
                        if (addAsNew) "Add as new clip (keep original)" else "Replace original clip",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ApexPalette.TextPrimary
                    )
                    Text(
                        if (addAsNew) "Original asset stays untouched; Undo restores it."
                            else "The enhanced render replaces this clip's media.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ApexPalette.TextSecondary
                    )
                }
            }

            Button(
                onClick = {
                    onApply(effectiveOptions.copy(scale = upscaleScale, addAsNew = addAsNew))
                },
                enabled = eligible && !progress.processing && progress.outputUri == null,
                modifier = Modifier.fillMaxWidth().testTag("apply_project_video_upscale")
            ) { Text("Enhance video") }
            if (progress.processing) OutlinedButton(onClick = onCancel,
                modifier = Modifier.fillMaxWidth().testTag("cancel_project_video_upscale")) { Text("Cancel processing") }
            TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Close") }
        }
    }
}

private fun formatEta(etaSec: Long): String =
    if (etaSec >= 60L) {
        val minutes = etaSec / 60L
        val seconds = etaSec % 60L
        if (seconds == 0L) "about ${minutes}m" else "about ${minutes}m ${seconds}s"
    } else {
        "about ${etaSec}s"
    }
