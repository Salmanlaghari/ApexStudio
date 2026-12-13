package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.template.ProjectVideoPresets
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.projectVideoTemplateBlockReason
import com.apexstudio.app.presentation.viewmodel.applyProjectVideoTemplate
import com.apexstudio.app.presentation.viewmodel.applyProjectVideoTextMotion
import com.apexstudio.app.presentation.viewmodel.applyProjectVideoEffect
import com.apexstudio.app.presentation.viewmodel.applyCleanHdRecipe
import com.apexstudio.app.presentation.viewmodel.applyProCleanRecipe
import com.apexstudio.app.presentation.viewmodel.clearProCleanRecipe
import com.apexstudio.app.presentation.viewmodel.applyProjectVideoTextTemplate
import com.apexstudio.app.presentation.viewmodel.clearProjectVideoEffect
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private data class CapturedProjectVideoTarget(
    val projectId: String,
    val clip: MediaClip,
    val allowUnselectedMainTrackTarget: Boolean,
)

/** A frozen target prevents a delayed selection from editing a different clip or project. */
@Composable
fun ProjectVideoPresetsOverlay(
    vm: EditorViewModel,
    onClose: () -> Unit,
) {
    val target = remember { vm.state.value.let { state ->
        state.project?.let { project ->
            val selected = project.clips.firstOrNull { it.id == state.selectedClipId }
                ?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
            val preview = timelinePreviewClip(project.clips, state.playerPositionMs)
                ?.takeIf { it.type == ClipType.VIDEO && it.trackIndex == 0 }
            (selected ?: preview)?.let { clip ->
                CapturedProjectVideoTarget(project.id, clip, allowUnselectedMainTrackTarget = selected == null)
            }
        }
    } }
    var feedback by remember { mutableStateOf<String?>(null) }
    // Clean HD target: the SELECTED clip — main-track video OR an
    // overlay video (the other sections stay main-track-only by their
    // own rules; Clean HD's engines render on both).
    val cleanHdTarget = remember { vm.state.value.let { state ->
        state.project?.let { project ->
            project.clips.firstOrNull { it.id == state.selectedClipId }
                ?.takeIf { it.type == ClipType.VIDEO || it.type == ClipType.OVERLAY }
                ?.let { clip -> CapturedProjectVideoTarget(project.id, clip, allowUnselectedMainTrackTarget = false) }
        }
    } }
    var cleanHdFeedback by remember { mutableStateOf<String?>(null) }
    var proCleanFeedback by remember { mutableStateOf<String?>(null) }
    val liveState by vm.state.collectAsState()
    val appliedEffectId = cleanHdTarget?.let { t ->
        liveState.project?.clips?.firstOrNull { it.id == t.clip.id }?.projectVideoEffectId
    }
    val templateBlockReason = target?.clip?.let(::projectVideoTemplateBlockReason)
    val videoEligible = target?.clip?.let { it.type == ClipType.VIDEO && it.trackIndex == 0 && it.uri.isNotBlank() &&
        it.durationMs > 0L && it.trimStartMs >= 0L && it.trimEndMs > it.trimStartMs && it.trimEndMs <= it.durationMs } == true
    fun finish(applied: Boolean) {
        if (applied) onClose()
        else feedback = "Nothing changed. Select a current project video and reopen this panel."
    }
    ProjectVideoPresetsPanel(
        eligible = videoEligible,
        templateEligible = videoEligible && templateBlockReason == null,
        targetName = target?.clip?.name,
        feedback = feedback,
        templateBlockReason = templateBlockReason,
        onTextTemplate = { id -> finish(target?.let {
            vm.applyProjectVideoTextTemplate(
                it.projectId, it.clip, id,
                allowUnselectedMainTrackTarget = it.allowUnselectedMainTrackTarget,
            )
        } == true) },
        onVideoEffect = { id -> finish(target?.let {
            vm.applyProjectVideoEffect(
                it.projectId, it.clip, id,
                allowUnselectedMainTrackTarget = it.allowUnselectedMainTrackTarget,
            )
        } == true) },
        onClose = onClose,
        onVideoTemplate = { id -> finish(target?.let {
            vm.applyProjectVideoTemplate(
                it.projectId, it.clip, id,
                allowUnselectedMainTrackTarget = it.allowUnselectedMainTrackTarget,
            )
        } == true) },
        onTextMotion = { id -> finish(target?.let {
            vm.applyProjectVideoTextMotion(
                it.projectId, it.clip, id,
                allowUnselectedMainTrackTarget = it.allowUnselectedMainTrackTarget,
            )
        } == true) },
        onCleanHd = { id ->
            cleanHdFeedback = cleanHdTarget?.let { t ->
                if (id == CLEAR_CLEAN_HD) {
                    vm.clearProjectVideoEffect(t.projectId, t.clip) ?: "Look removed."
                } else {
                    vm.applyCleanHdRecipe(t.projectId, t.clip, id)
                }
            } ?: "Select a video clip first"
        },
        onProClean = { id ->
            proCleanFeedback = cleanHdTarget?.let { t ->
                if (id == CLEAR_PRO_CLEAN) vm.clearProCleanRecipe(t.projectId, t.clip)
                else vm.applyProCleanRecipe(t.projectId, t.clip, id)
            } ?: "Select a video clip first"
        },
        proCleanFeedback = proCleanFeedback,
        cleanHdEligible = cleanHdTarget != null,
        cleanHdTargetName = cleanHdTarget?.clip?.name,
        cleanHdFeedback = cleanHdFeedback,
        appliedEffectId = appliedEffectId
    )
}

/** onCleanHd sentinel: remove the look instead of applying a recipe. */
internal const val CLEAR_CLEAN_HD = "__clear_clean_hd__"

/** onProClean sentinel: remove the combo instead of applying a variant. */
internal const val CLEAR_PRO_CLEAN = "__clear_pro_clean__"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProjectVideoPresetsPanel(
    eligible: Boolean,
    targetName: String?,
    feedback: String?,
    onTextTemplate: (String) -> Unit,
    onVideoEffect: (String) -> Unit,
    onClose: () -> Unit,
    onVideoTemplate: (String) -> Unit = {},
    onTextMotion: (String) -> Unit = {},
    templateEligible: Boolean = eligible,
    templateBlockReason: String? = null,
    onCleanHd: (String) -> Unit = {},
    onProClean: (String) -> Unit = {},
    proCleanFeedback: String? = null,
    cleanHdEligible: Boolean = false,
    cleanHdTargetName: String? = null,
    cleanHdFeedback: String? = null,
    appliedEffectId: String? = null
) {
    ModalBottomSheet(onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Project video tools", style = MaterialTheme.typography.titleLarge)
            Text("Fixed local editing choices; no text or prompt input. Color presets are deterministic, not AI.",
                style = MaterialTheme.typography.bodySmall)
            Text(if (eligible) "Target video: $targetName"
                else "Select an existing main-track video clip in this project. Still images, audio and overlays are not supported.")
            Text("Video Templates · Fixed Combo", style = MaterialTheme.typography.titleMedium)
            Text(when {
                templateEligible -> "Warm Story creates 3 timed shots; Cool Moment creates 4. Each applies its named look and title, and one undo restores the original clip."
                templateBlockReason != null -> templateBlockReason
                else -> "Select a valid main-track video to apply a montage."
            }, style = MaterialTheme.typography.bodySmall)
            ProjectVideoPresets.videoTemplates.forEach { preset ->
                OutlinedButton(onClick = { onVideoTemplate(preset.id) }, enabled = templateEligible,
                    modifier = Modifier.fillMaxWidth().testTag("video_template_${preset.id}")) {
                    Text(preset.label)
                }
            }
            Text("Text Templates · Fixed Titles", style = MaterialTheme.typography.titleMedium)
            Text("Choose a ready-made title. Its words and style are fixed.", style = MaterialTheme.typography.bodySmall)
            ProjectVideoPresets.textTemplates.forEach { preset ->
                OutlinedButton(onClick = { onTextTemplate(preset.id) }, enabled = eligible,
                    modifier = Modifier.fillMaxWidth().testTag("video_text_template_${preset.id}")) {
                    Text(preset.label)
                }
            }
            Text("Text Motion · Fixed Title", style = MaterialTheme.typography.titleMedium)
            Text("Adds the fixed YOUR STORY title with a selected entrance motion; no text entry.", style = MaterialTheme.typography.bodySmall)
            ProjectVideoPresets.textMotions.forEach { motion ->
                OutlinedButton(onClick = { onTextMotion(motion.id) }, enabled = eligible,
                    modifier = Modifier.fillMaxWidth().testTag("video_text_motion_${motion.id}")) {
                    Text(motion.label)
                }
            }
            Text("Video Filters", style = MaterialTheme.typography.titleMedium)
            Text("Applies a fixed effect to this clip only, without replacing the source file. Undo restores the previous edit.", style = MaterialTheme.typography.bodySmall)
            Text("Natural HD, Daylight and Vivid mix RGB pixel colors using the same renderer in preview and export. HD is a color look, not recovered detail, HDR or a resolution upgrade.",
                style = MaterialTheme.typography.bodySmall)
            ProjectVideoPresets.effects.forEach { preset ->
                OutlinedButton(onClick = { onVideoEffect(preset.id) }, enabled = eligible,
                    modifier = Modifier.fillMaxWidth().testTag("video_effect_${preset.id}")) {
                    Text(preset.label)
                }
            }
            Text("Video Enhance · Deterministic Color", style = MaterialTheme.typography.titleMedium)
            Text("A fixed contrast, saturation and exposure color matrix; it changes color, not resolution or recovered detail.",
                style = MaterialTheme.typography.bodySmall)
            ProjectVideoPresets.videoEnhancements.forEach { preset ->
                OutlinedButton(onClick = { onVideoEffect(preset.id) }, enabled = eligible,
                    modifier = Modifier.fillMaxWidth().testTag("video_enhancement_${preset.id}")) {
                    Text(preset.label)
                }
            }
            Text("Pro Clean · Colour Combo Pack", style = MaterialTheme.typography.titleMedium)
            Text("One tap, pro-editor combo: white-balance + clean blacks + skin-safe colour, plus shadow/highlight, vibrance, clarity and real unsharp sharpness on main-track clips, and the export HD Video upscale inside its envelope. Deterministic colour only — no AI, nothing is generated.",
                style = MaterialTheme.typography.bodySmall)
            Text(
                if (cleanHdEligible) "Pro Clean target: $cleanHdTargetName"
                else "Select a video clip (main track or overlay) to use Pro Clean.",
                style = MaterialTheme.typography.bodySmall
            )
            // Horizontal rail (Prince, 13 Dec): video preview stays
            // visible above; tap a card and the look shows live.
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(com.apexstudio.app.data.template.ProCleanRecipes.recipes) { recipe ->
                    val applied = appliedEffectId == recipe.effectId
                    OutlinedButton(onClick = { onProClean(recipe.id) }, enabled = cleanHdEligible,
                        modifier = Modifier.width(150.dp).testTag("pro_clean_${recipe.id}")) {
                        Column {
                            Text(if (applied) "✓ ${recipe.label}" else recipe.label)
                            Text(if (applied) "Applied — video par dikh raha hai" else recipe.description,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (cleanHdEligible) {
                TextButton(onClick = { onProClean(CLEAR_PRO_CLEAN) }) { Text("Remove Pro Clean from this clip") }
            }
            proCleanFeedback?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text("Clean HD · One-Tap Looks", style = MaterialTheme.typography.titleMedium)
            Text("One tap: a fixed clean-HD colour recipe on the selected clip, plus the export HD Video upscale for main-track clips inside its envelope. Deterministic colour only — no AI, nothing is generated.",
                style = MaterialTheme.typography.bodySmall)
            Text(
                if (cleanHdEligible) "Clean HD target: $cleanHdTargetName"
                else "Select a video clip (main track or overlay) to use Clean HD.",
                style = MaterialTheme.typography.bodySmall
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(com.apexstudio.app.data.template.CleanHdRecipes.recipes) { recipe ->
                    val applied = appliedEffectId == recipe.effectId
                    OutlinedButton(onClick = { onCleanHd(recipe.id) }, enabled = cleanHdEligible,
                        modifier = Modifier.width(150.dp).testTag("clean_hd_${recipe.id}")) {
                        Column {
                            Text(if (applied) "✓ ${recipe.label}" else recipe.label)
                            Text(if (applied) "Applied — video par dikh raha hai" else recipe.description,
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (cleanHdEligible) {
                TextButton(onClick = { onCleanHd(CLEAR_CLEAN_HD) }) { Text("Remove look from this clip") }
            }
            cleanHdFeedback?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            feedback?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = onClose) { Text("Close") }
        }
    }
}
