package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.transform.FreeClipTransform
import com.apexstudio.app.domain.model.transform.normalizeRotationDeg
import com.apexstudio.app.domain.model.transform.percentToZoom
import com.apexstudio.app.domain.model.transform.zoomToPercent
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.applyOverlayClipFreeTransform
import com.apexstudio.app.presentation.viewmodel.mainClipFreeTransform
import com.apexstudio.app.presentation.viewmodel.setSelectedClipFreeTransform
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/**
 * Free-clip transform panel (pinch zoom + two-finger rotate + X/Y position).
 *
 * Shows the unified free transform of the selected clip: X/Y position,
 * zoom %, and rotation degrees. Each value is editable via a text field
 * and a slider, and changes are streamed live through the ViewModel.
 *
 * - Centre snap: snaps X and/or Y to the frame centre (0.5) when within
 *   [SNAP_TOLERANCE], shown by the snap guide in the preview canvas.
 * - Reset: returns zoom/rotation to base (100% / 0°), optionally keeping
 *   the current pan position.
 *
 * Backed by [FreeClipTransform] session state; persisted through the
 * existing pip* / keyframe-track fields so preview and export agree.
 */
@Composable
fun FreeTransformPanel(
    clip: MediaClip?,
    vm: EditorViewModel,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val palette = MaterialTheme.colorScheme

    // Read the current free transform from the ViewModel.
    val freeTransform: FreeClipTransform = if (isOverlay) {
        clip?.let { com.apexstudio.app.domain.model.transform.FreeClipTransform(
            centerX = it.pipX,
            centerY = it.pipY,
            zoom = 1f,
            rotationDeg = it.pipRotationDeg,
            rawRotationDeg = it.pipRotationDeg,
            pivotX = 0.5f,
            pivotY = 0.5f,
            positionInitialized = true
        ) }
    } else {
        vm.mainClipFreeTransform()
    } ?: FreeClipTransform()

    // Local editable state, bidirectional with the gesture/VM.
    var posX by remember { mutableStateOf(freeTransform.centerX) }
    var posY by remember { mutableStateOf(freeTransform.centerY) }
    var zoomPercent by remember { mutableStateOf(zoomToPercent(freeTransform.zoom)) }
    var rotationDeg by remember { mutableStateOf(freeTransform.rotationWrappedDeg) }

    // Re-sync local state when the clip/transform changes externally.
    LaunchedEffect(clip, freeTransform) {
        posX = freeTransform.centerX
        posY = freeTransform.centerY
        zoomPercent = zoomToPercent(freeTransform.zoom)
        rotationDeg = freeTransform.rotationWrappedDeg
    }

    fun applyNumeric() {
        val next = FreeClipTransform(
            centerX = posX,
            centerY = posY,
            zoom = percentToZoom(zoomPercent),
            rotationDeg = normalizeRotationDeg(rotationDeg),
            rawRotationDeg = normalizeRotationDeg(rotationDeg),
            pivotX = 0.5f,
            pivotY = 0.5f,
            positionInitialized = true
        )
        if (isOverlay) {
            clip?.let { vm.applyOverlayClipFreeTransform(it.id, next, persist = true) }
        } else {
            vm.setSelectedClipFreeTransform(next, persist = true)
        }
    }

    fun snapToCentre(keepOther: Boolean = false) {
        val base = freeTransform
        val next = FreeClipTransform(
            centerX = if (keepOther) base.centerX else 0.5f,
            centerY = if (keepOther) base.centerY else 0.5f,
            zoom = base.zoom,
            rotationDeg = base.rotationDeg,
            rawRotationDeg = base.rawRotationDeg,
            pivotX = base.pivotX,
            pivotY = base.pivotY,
            positionInitialized = true
        )
        if (isOverlay) {
            clip?.let { vm.applyOverlayClipFreeTransform(it.id, next, persist = true) }
        } else {
            vm.setSelectedClipFreeTransform(next, persist = true)
        }
        posX = next.centerX
        posY = next.centerY
    }

    fun resetTransform(keepPosition: Boolean) {
        val next = freeTransform.resetTransform(keepPosition = keepPosition)
        if (isOverlay) {
            clip?.let { vm.applyOverlayClipFreeTransform(it.id, next, persist = true) }
        } else {
            vm.setSelectedClipFreeTransform(next, persist = true)
        }
        posX = next.centerX
        posY = next.centerY
        zoomPercent = zoomToPercent(next.zoom)
        rotationDeg = next.rotationWrappedDeg
    }

    val snapX = com.apexstudio.app.domain.model.transform.isSnap(posX, 0.5f)
    val snapY = com.apexstudio.app.domain.model.transform.isSnap(posY, 0.5f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
            .testTag("free-transform-panel")
    ) {
        Text(
            text = "Free Transform",
            style = MaterialTheme.typography.titleMedium,
            color = palette.onSurface,
            modifier = Modifier.padding(bottom = 12.dp)
        )

        // X position
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "X position",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(80.dp)
            )
            TextField(
                value = TextFieldValue(text = posX.toString()),
                onValueChange = { posX = it.text.toFloatOrNull() ?: posX },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            if (snapX) {
                Text(
                    text = "X position Centre",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.NeonCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Y position
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Y position",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(80.dp)
            )
            TextField(
                value = TextFieldValue(text = posY.toString()),
                onValueChange = { posY = it.text.toFloatOrNull() ?: posY },
                modifier = Modifier.weight(1f),
                singleLine = true
            )
            if (snapY) {
                Text(
                    text = "Y position Centre",
                    style = MaterialTheme.typography.bodySmall,
                    color = ApexPalette.NeonCyan
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Zoom %
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Zoom %",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(80.dp)
            )
            Slider(
                value = zoomPercent,
                onValueChange = { zoomPercent = it },
                valueRange = 5f..800f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Text(
                text = "${"%.0f".format(zoomPercent)}%",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Rotation degrees
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Rotation",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(80.dp)
            )
            Slider(
                value = rotationDeg,
                onValueChange = { rotationDeg = it },
                valueRange = 0f..360f,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
            )
            Text(
                text = "${"%.0f".format(rotationDeg)}°",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onSurface,
                modifier = Modifier.width(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TextButton(
                onClick = { snapToCentre(keepOther = false) },
                modifier = Modifier.testTag("free-transform-snap-centre")
            ) {
                Text(text = "Centre Snap")
            }
            TextButton(
                onClick = { resetTransform(keepPosition = true) },
                modifier = Modifier.testTag("free-transform-reset-keep-pos")
            ) {
                Text(text = "Reset (keep position)")
            }
            TextButton(
                onClick = { resetTransform(keepPosition = false) },
                modifier = Modifier.testTag("free-transform-reset-full")
            ) {
                Text(text = "Reset All")
            }
            TextButton(
                onClick = { applyNumeric() },
                modifier = Modifier.testTag("free-transform-apply")
            ) {
                Text(text = "Apply")
            }
        }
    }
}
