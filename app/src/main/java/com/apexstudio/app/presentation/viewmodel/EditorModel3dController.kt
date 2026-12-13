package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.layer.Model3dKind
import com.apexstudio.app.data.layer.Model3dMath
import com.apexstudio.app.data.layer.Model3dRenderer
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.OverlayBlend
import com.apexstudio.app.domain.model.PinSpot
import com.apexstudio.app.domain.model.PinSwaySettings
import com.apexstudio.app.domain.model.PinSwayStyle
import com.apexstudio.app.domain.model.SwayPin
import java.util.UUID
import kotlinx.coroutines.flow.update

/** Adds a rotating 3D model overlay clip (rendered on-device). */
suspend fun EditorViewModel.addModel3dLayer(kind: Model3dKind, colorArgb: Int, onProgress: (Float) -> Unit = {}) {
    val ctx = context ?: return
    val file = Model3dRenderer.renderRotatingClip(ctx, kind, colorArgb, onProgress)
    addNovaArtLayer("3D · ${kind.label}", file.absolutePath, OverlayBlend.NORMAL, 0.55f)
}

/**
 * Bones: a joint chain of warp pins down the selected clip with wave
 * spots (amplitude grows toward the tip) — skeletal bend/sway using
 * the same GL warp in preview and export.
 */
fun EditorViewModel.applyBonesChain(joints: Int = 5) {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    pushUndo()
    val n = joints.coerceIn(3, 8)
    val positions = Model3dMath.boneChain(n, 0.5f, 0.15f, 0.7f, 90f)
    val pins = positions.mapIndexed { i, (x, y) ->
        SwayPin(
            id = UUID.randomUUID().toString(), x = x, y = y,
            style = if (i == 0) PinSwayStyle.STILL else PinSwayStyle.WAVE,
            spots = Model3dMath.boneWaveSpots(i, n).map { (t, dx, dy) -> PinSpot(t, dx, dy) }
        )
    }
    updateClip(target.id) {
        it.copy(pinSway = PinSwaySettings(pins = pins, amount = 0.7f, speed = 1f).sanitized())
    }
    _state.update { it.copy(novaLayersOpen = false, selectedClipId = target.id) }
    persistProject()
}
