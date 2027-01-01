package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.matchParentSize
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.closePhotoPropertiesPanel
import com.apexstudio.app.presentation.viewmodel.setClipOpacity
import com.apexstudio.app.presentation.viewmodel.setClipSpeed
import com.apexstudio.app.presentation.viewmodel.setClipVolume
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
    // Local drafts, reset whenever the clip or playhead changes so external
    // timeline edits are reflected; the slider commits through the VM which
    // updates the clip, and the draft re-syncs on the next change.
    var opacity by remember(clip.id, playheadMs) { mutableStateOf(baseOpacity) }
    var scale by remember(clip.id, playheadMs) { mutableStateOf(baseScale) }
    var speed by remember(clip.id, playheadMs) { mutableStateOf(baseSpeed) }
    var volume by remember(clip.id, playheadMs) { mutableStateOf(baseVolume) }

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
                    modifier = Modifier.matchParentSize()
                )
            }
        }

        PropSlider("Opacity", "${(opacity * 100).toInt()}%", opacity, 0f..1f) { opacity = it; vm.setClipOpacity(clip.id, it) }
        PropSlider("Scale", "${(scale * 100).toInt()}%", scale, 0.1f..8f) { scale = it; vm.setPhotoClipScaleAtPlayhead(clip.id, it) }
        PropSlider("Speed", "${"%.2f".format(speed)}x", speed, 0.1f..10f) { speed = it; vm.setClipSpeed(clip.id, it) }
        PropSlider("Volume", "${(volume * 100).toInt()}%", volume, 0f..1f) { volume = it; vm.setClipVolume(clip.id, it * 2f) }

        Text(
            text = "Changes apply at the playhead and persist to the project.",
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
    onChange: (Float) -> Unit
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
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = PhotoPropertiesTokens.Accent,
                inactiveTrackColor = Color(0xFF2A2140)
            ),
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}
