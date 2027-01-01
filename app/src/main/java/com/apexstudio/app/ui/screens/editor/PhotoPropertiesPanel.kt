package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.commitClipOpacityLive
import com.apexstudio.app.presentation.viewmodel.commitClipScaleLive
import com.apexstudio.app.presentation.viewmodel.commitClipSpeedLive
import com.apexstudio.app.presentation.viewmodel.commitClipVolumeLive
import com.apexstudio.app.presentation.viewmodel.closePhotoPropertiesPanel
import com.apexstudio.app.presentation.viewmodel.setClipOpacityKeyframeLive
import com.apexstudio.app.presentation.viewmodel.setClipSpeedLive
import com.apexstudio.app.presentation.viewmodel.setClipVolumeLive
import com.apexstudio.app.presentation.viewmodel.setPhotoClipScaleAtPlayhead

/** Premium purple tokens for the Photo Properties side panel. */
private object PhotoPropertiesTokens {
    val Surface = Color(0xFF171226)
    val Border = Color(0xFF3A2E63)
    val Accent = Color(0xFF8B5CF6)   // premium purple
    val AccentSoft = Color(0xFF2A2140)
}

/**
 * Photo Properties side panel for the selected IMAGE / still-overlay clip.
 * Opacity, Scale (zoom), Speed and Volume sliders plus a PiP frame preview.
 * Writes through the same VM functions the timeline/toolbar use.
 */
@Composable
fun PhotoPropertiesPanel(
    state: EditorState,
    vm: EditorViewModel,
    clip: MediaClip
) {
    if (!state.photoPropertiesPanelOpen) return
    val playheadMs = state.playerPositionMs
    // Effective transform from the clip's keyframe track (or identity when
    // a photo has no keyframes yet), so sliders show the real current value.
    val transform = clip.keyframes.interpolateAt(playheadMs)
    val baseOpacity = transform.opacity.coerceIn(0f, 1f)
    val baseScale = transform.scale.coerceIn(0.1f, 8f)
    val baseSpeed = clip.speedMultiplier.coerceIn(0.1f, 10f)
    val baseVolume = (clip.volume.coerceIn(0f, 2f) / 2f).coerceIn(0f, 1f)
    // Local drafts keyed on the clip ONLY (not the playhead) so a playing
    // timeline does not snap the slider back mid-drag. Values re-sync
    // explicitly when the clip changes or when the user finishes a drag.
    var opacity by remember(clip.id) { mutableStateOf(baseOpacity) }
    var scale by remember(clip.id) { mutableStateOf(baseScale) }
    var speed by remember(clip.id) { mutableStateOf(baseSpeed) }
    var volume by remember(clip.id) { mutableStateOf(baseVolume) }

    // Re-sync drafts when the selected clip changes.
    LaunchedEffect(clip.id) {
        opacity = baseOpacity
        scale = baseScale
        speed = baseSpeed
        volume = baseVolume
    }

    Column(
        modifier = Modifier
            .widthIn(max = 300.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(PhotoPropertiesTokens.Surface)
            .border(1.dp, PhotoPropertiesTokens.Border, RoundedCornerShape(18.dp))
            .padding(14.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Photo Properties",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                Icons.Filled.Close,
                contentDescription = "Close",
                tint = Color(0xFFB9B0D6),
                modifier = Modifier
                    .size(22.dp)
                    .clickable { vm.closePhotoPropertiesPanel() }
            )
        }

        // PiP frame preview: the photo framed inside a PiP-style border so
        // scale/position effects read before committing.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(PhotoPropertiesTokens.AccentSoft),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize(0.8f)
                    .clip(RoundedCornerShape(10.dp))
                    .border(2.dp, PhotoPropertiesTokens.Accent, RoundedCornerShape(10.dp))
            ) {
                AsyncImage(
                    model = clip.uri,
                    contentDescription = "Photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Opacity: live keyframe update per drag tick, commit on release.
        PropSlider(
            label = "Opacity",
            valueLabel = "${(opacity * 100).toInt()}%",
            value = opacity,
            valueRange = 0f..1f,
            onChange = { newValue ->
                opacity = newValue
                vm.setClipOpacityKeyframeLive(clip.id, newValue, playheadMs)
            },
            onCommit = {
                vm.commitClipOpacityLive(clip.id)
            }
        )
        // Scale: live update at the panel's playhead (not the VM's live
        // playhead), commit on release.
        PropSlider(
            label = "Scale",
            valueLabel = "${(scale * 100).toInt()}%",
            value = scale,
            valueRange = 0.1f..8f,
            onChange = { newValue ->
                scale = newValue
                vm.setPhotoClipScaleAtPlayhead(clip.id, newValue, playheadMs)
            },
            onCommit = {
                vm.commitClipScaleLive(clip.id)
            }
        )
        // Speed: live non-persisting update per tick, commit on release.
        PropSlider(
            label = "Speed",
            valueLabel = "${"%.2f".format(speed)}x",
            value = speed,
            valueRange = 0.1f..10f,
            onChange = { newValue ->
                speed = newValue
                vm.setClipSpeedLive(clip.id, newValue)
            },
            onCommit = {
                vm.commitClipSpeedLive(clip.id)
            }
        )
        // Volume: live non-persisting update per tick, commit on release.
        PropSlider(
            label = "Volume",
            valueLabel = "${(volume * 100).toInt()}%",
            value = volume,
            valueRange = 0f..1f,
            onChange = { newValue ->
                volume = newValue
                vm.setClipVolumeLive(clip.id, newValue * 2f)
            },
            onCommit = {
                vm.commitClipVolumeLive(clip.id)
            }
        )

        Text(
            text = "Values apply at the playhead and persist when you release a slider.",
            color = Color(0xFF9C93B8),
            fontSize = 11.sp
        )
    }
}

@Composable
private fun PropSlider(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
    onCommit: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(text = valueLabel, color = PhotoPropertiesTokens.Accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            valueRange = valueRange,
            onValueChange = onChange,
            onValueChangeFinished = onCommit,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PhotoPropertiesTokens.Accent,
                inactiveTrackColor = Color(0xFF2A2140)
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}
