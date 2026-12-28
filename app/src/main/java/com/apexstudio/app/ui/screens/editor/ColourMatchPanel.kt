package com.apexstudio.app.ui.screens.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Compare
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.colormatch.ColorMatchFrameReader
import com.apexstudio.app.data.colormatch.ColorMatchMath
import com.apexstudio.app.data.colormatch.ColorMatchPresetStore
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.ColorMatchProfile
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyColorMatchToSelectedClip
import com.apexstudio.app.presentation.viewmodel.applyColorMatchToTimeline
import com.apexstudio.app.presentation.viewmodel.colorMatchTargetClip
import com.apexstudio.app.presentation.viewmodel.flushColorMatchEdit
import com.apexstudio.app.presentation.viewmodel.removeColorMatchFromClip
import com.apexstudio.app.presentation.viewmodel.removeColorMatchFromTimeline
import com.apexstudio.app.presentation.viewmodel.setColorMatchIntensityOnClip
import com.apexstudio.app.presentation.viewmodel.setColorMatchIntensityTimeline
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/** A reference the user picked, already reduced to LAB stats + palette. */
private data class ReferenceSelection(
    val bitmap: Bitmap,
    val stats: ColorMatchMath.LabStats,
    val swatches: List<Int>,
    val label: String
)

/**
 * Adjust -> Colour Match.
 *
 * Two reference sources: a gallery image, or a frame from any project
 * clip. The reference is reduced to LAB mean/std, and the selected clip
 * is graded toward that palette by the shared AdjustmentsGlEffect shader
 * (preview == export). Intensity 0 gives back the original frame, the
 * grade saves inside the clip's own project config, and the result can
 * be applied to the whole timeline or saved as a preset / `.cube` LUT.
 */
@Composable
internal fun ColourMatchCard(state: EditorState, vm: EditorViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val target = state.colorMatchTargetClip()
    val clips = state.project?.clips.orEmpty()

    val clipProfile = target?.gpuFilterConfig?.colorMatch
    val timelineProfile = state.adjustments.colorMatch
    var timelineWide by remember { mutableStateOf(timelineProfile != null && clipProfile == null) }
    val activeProfile = if (timelineWide) timelineProfile else clipProfile
    val activeIntensity = if (timelineWide) {
        state.adjustments.colorMatchIntensity
    } else {
        target?.gpuFilterConfig?.colorMatchIntensity ?: 1f
    }

    var intensity by remember(activeProfile?.id, timelineWide) { mutableFloatStateOf(activeIntensity) }
    var reference by remember { mutableStateOf<ReferenceSelection?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var before by remember { mutableStateOf(false) }
    var savedPresets by remember { mutableStateOf(ColorMatchPresetStore.load(context)) }

    fun applyIntensity(value: Float) {
        intensity = value
        if (before) return
        if (timelineWide) vm.setColorMatchIntensityTimeline(value) else vm.setColorMatchIntensityOnClip(value)
    }

    fun finishIntensity() {
        if (!before) vm.flushColorMatchEdit()
    }

    fun loadReference(selection: ReferenceSelection) {
        reference = selection
        status = null
    }

    fun analyzeImage(uri: Uri) {
        scope.launch {
            busy = true
            status = "Reading reference image…"
            val selection = try {
                withContext(Dispatchers.IO) { imageSelection(context, uri) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                null
            }
            busy = false
            if (selection == null) {
                status = "Couldn't read that image — try another one."
            } else {
                loadReference(selection)
            }
        }
    }

    fun analyzeClipRef(clip: MediaClip) {
        scope.launch {
            busy = true
            status = "Reading clip frames…"
            val selection = try {
                withContext(Dispatchers.IO) { clipReferenceSelection(context, clip) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                null
            }
            busy = false
            if (selection == null) {
                val still = withContext(Dispatchers.IO) {
                    ColorMatchFrameReader.isStillClip(context, clip)
                }
                status = if (still) {
                    "Couldn't read that photo — try another one."
                } else {
                    "Couldn't read frames from that clip."
                }
            } else {
                loadReference(selection)
            }
        }
    }

    val pickImage = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) analyzeImage(uri) }

    fun applyMatch() {
        val chosen = reference ?: run {
            status = "Choose a reference first."
            return
        }
        val clip = target ?: run {
            status = "Select a clip first."
            return
        }
        scope.launch {
            busy = true
            before = false
            status = "Matching the clip to the reference…"
            val source = try {
                withContext(Dispatchers.IO) { clipSourceStats(context, clip) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Throwable) {
                null
            }
            if (source == null) {
                busy = false
                val still = withContext(Dispatchers.IO) {
                    ColorMatchFrameReader.isStillClip(context, clip)
                }
                status = if (still) {
                    "Couldn't read this photo — nothing changed."
                } else {
                    "Couldn't read this clip's frames — nothing changed."
                }
                return@launch
            }
            val profile = ColorMatchMath.buildProfile(
                source = source,
                reference = chosen.stats,
                referenceLabel = chosen.label,
                swatches = chosen.swatches,
                id = UUID.randomUUID().toString(),
                name = "Match • ${chosen.label.take(24)}"
            )
            val strength = intensity.coerceIn(0f, 1f)
            val applied = if (timelineWide) {
                vm.applyColorMatchToTimeline(profile, strength)
            } else {
                vm.applyColorMatchToSelectedClip(profile, strength)
            }
            busy = false
            status = if (applied) {
                "Applied to ${if (timelineWide) "the whole timeline" else clip.name.ifBlank { "the clip" }}. " +
                    "Intensity 0% returns the original."
            } else {
                "Select a clip first."
            }
        }
    }

    fun savePreset() {
        val profile = activeProfile ?: run {
            status = "Apply a match first, then save it."
            return
        }
        savedPresets = ColorMatchPresetStore.save(context, profile)
        status = "Preset saved: ${profile.name}"
    }

    fun exportLut() {
        val profile = activeProfile ?: run {
            status = "Apply a match first, then export its LUT."
            return
        }
        val stamp = SimpleDateFormat("HHmm", Locale.US).format(Date())
        val file = ColorMatchPresetStore.exportCube(
            context,
            profile,
            if (before) 0f else intensity,
            "colour_match_${stamp}_${profile.id.take(4)}"
        )
        status = if (file != null) {
            "LUT saved: colour_match_luts/${file.name}"
        } else {
            "Couldn't write the LUT file."
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("colour_match_panel")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Compare, contentDescription = null, tint = ApexPalette.NeonCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Colour Match", color = ApexPalette.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ColourChip("This clip", !timelineWide, testTag = "colour_match_scope_clip") {
                    timelineWide = false
                }
                ColourChip("Whole timeline", timelineWide, testTag = "colour_match_scope_timeline") {
                    timelineWide = true
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(
            "Match this clip's palette to a reference image or a project frame. Real LAB grade.",
            color = ApexPalette.TextTertiary,
            fontSize = 9.sp
        )
        Spacer(Modifier.height(6.dp))

        // Reference source
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(ApexPalette.BgElevated)
                    .border(1.dp, ApexPalette.BorderGlass, RoundedCornerShape(14.dp))
                    .clickable(enabled = !busy) {
                        pickImage.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
                    .testTag("colour_match_pick_image")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = ApexPalette.NeonCyan, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Reference image", color = ApexPalette.TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            if (reference != null) {
                Text(reference!!.label, color = ApexPalette.TextSecondary, fontSize = 9.sp, maxLines = 1)
            }
        }

        if (clips.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            Text("Or use a project frame", color = ApexPalette.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(
                    clips.filter {
                        it.id != target?.id && it.uri.isNotBlank() &&
                            it.type != ClipType.AUDIO && it.type != ClipType.SFX
                    },
                    key = { it.id }
                ) { clip ->
                    ColourChip(
                        label = clip.name.ifBlank { "Clip" },
                        selected = reference?.label == clip.name,
                        testTag = "colour_match_clip_${clip.id}"
                    ) { analyzeClipRef(clip) }
                }
            }
        }

        reference?.let { selection ->
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    bitmap = selection.bitmap.asImageBitmap(),
                    contentDescription = "Reference preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 84.dp, height = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, ApexPalette.NeonCyan.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Reference palette", color = ApexPalette.TextSecondary, fontSize = 9.sp)
                    Spacer(Modifier.height(3.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        selection.swatches.forEach { argb ->
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(0.5.dp, ApexPalette.BorderGlass, CircleShape)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(6.dp))

        ColourToolSlider(
            label = "Intensity",
            valueText = "${(intensity * 100).toInt()}%",
            value = intensity,
            range = 0f..1f,
            onChange = { applyIntensity(it) },
            onReset = {
                applyIntensity(0f)
                finishIntensity()
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ColourChip(
                label = if (before) "Showing before" else "Before",
                selected = before,
                testTag = "colour_match_before"
            ) {
                before = !before
                val value = if (before) 0f else intensity
                if (timelineWide) {
                    vm.setColorMatchIntensityTimeline(value, persist = !before)
                } else {
                    vm.setColorMatchIntensityOnClip(value, persist = !before)
                }
            }
            ColourChip(label = "Remove", selected = false, testTag = "colour_match_remove") {
                before = false
                if (timelineWide) vm.removeColorMatchFromTimeline() else vm.removeColorMatchFromClip()
                status = "Colour match removed — original colours are back."
            }
            Spacer(Modifier.weight(1f))
            Text(
                if (busy) "Working…" else "${(intensity * 100).toInt()}%",
                color = ApexPalette.NeonCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(Modifier.height(6.dp))

        ColourApplyButton(
            label = when {
                busy -> "Working…"
                activeProfile != null -> "Re-match to the reference"
                else -> "Apply colour match"
            },
            enabled = !busy && reference != null && target != null
        ) { applyMatch() }

        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ColourChip("Save preset", selected = false, testTag = "colour_match_save_preset") { savePreset() }
            ColourChip("Export .cube LUT", selected = false, testTag = "colour_match_export_lut") { exportLut() }
        }

        if (savedPresets.isNotEmpty()) {
            Spacer(Modifier.height(5.dp))
            Text("Saved matches", color = ApexPalette.TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(savedPresets, key = { it.id }) { preset ->
                    ColourChip(
                        label = preset.name,
                        selected = activeProfile?.id == preset.id,
                        testTag = "colour_match_saved_${preset.id}"
                    ) {
                        val applied = if (timelineWide) {
                            vm.applyColorMatchToTimeline(preset, intensity)
                        } else {
                            vm.applyColorMatchToSelectedClip(preset, intensity)
                        }
                        status = if (applied) "Preset applied: ${preset.name}" else "Select a clip first."
                    }
                }
            }
        }

        status?.let { message ->
            Spacer(Modifier.height(5.dp))
            Text(message, color = ApexPalette.NeonAmber, fontSize = 9.sp)
        }

        if (activeProfile != null) {
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Reference: ${activeProfile.referenceLabel.ifBlank { "saved stats" }} • skin protected",
                    color = ApexPalette.TextTertiary,
                    fontSize = 9.sp,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(ApexPalette.BgElevated)
                        .clickable {
                            before = false
                            if (timelineWide) vm.removeColorMatchFromTimeline() else vm.removeColorMatchFromClip()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Remove colour match", tint = ApexPalette.TextSecondary, modifier = Modifier.size(12.dp))
                }
            }
        }
    }
}

// ---------- Analysis helpers (real pixel reads, no placeholders) ----------

private suspend fun imageSelection(context: Context, uri: Uri): ReferenceSelection? {
    val bitmap = ColorMatchFrameReader.readImageBitmap(context, uri.toString()) ?: return null
    val pixels = ColorMatchFrameReader.samplePixels(bitmap)
    val stats = ColorMatchMath.statsFromPixels(pixels)
    if (stats == null) {
        if (!bitmap.isRecycled) bitmap.recycle()
        return null
    }
    val swatches = ColorMatchMath.paletteFromPixels(pixels)
    val label = runCatching { uri.lastPathSegment?.substringAfterLast('/') }.getOrNull()
        ?.takeIf { it.isNotBlank() } ?: "Image"
    return ReferenceSelection(bitmap, stats, swatches, label)
}

private suspend fun clipReferenceSelection(context: Context, clip: MediaClip): ReferenceSelection? {
    val frames = ColorMatchFrameReader.sampleClipFrames(context, clip)
    if (frames.isEmpty()) return null
    val stats = ColorMatchMath.mergeStats(frames.mapNotNull { frame ->
        val pixels = ColorMatchFrameReader.samplePixels(frame)
        if (pixels.isEmpty()) null else ColorMatchMath.statsFromPixels(pixels)
    })
    if (stats == null) {
        frames.forEach { if (!it.isRecycled) it.recycle() }
        return null
    }
    val hero = frames[frames.size / 2]
    // Keep the hero frame for the preview; release the other frames.
    frames.filter { it !== hero }.forEach { if (!it.isRecycled) it.recycle() }
    val swatches = ColorMatchMath.paletteFromPixels(ColorMatchFrameReader.samplePixels(hero))
    val fallback = if (ColorMatchFrameReader.isStillClip(context, clip)) "Photo" else "Clip frame"
    return ReferenceSelection(hero, stats, swatches, clip.name.ifBlank { fallback })
}

/** LAB stats of the selected clip or photo, i.e. the "source" side of the transfer. */
private suspend fun clipSourceStats(context: Context, clip: MediaClip): ColorMatchMath.LabStats? {
    val frames = ColorMatchFrameReader.sampleClipFrames(context, clip)
    if (frames.isEmpty()) return null
    return try {
        ColorMatchMath.mergeStats(frames.mapNotNull { frame ->
            val pixels = ColorMatchFrameReader.samplePixels(frame)
            if (pixels.isEmpty()) null else ColorMatchMath.statsFromPixels(pixels)
        })
    } finally {
        frames.forEach { if (!it.isRecycled) it.recycle() }
    }
}
