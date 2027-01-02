package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.update

/** In-memory layer clipboard (copy layer / copy style). */
object LayerClipboard {
    var clip: MediaClip? = null
}

private fun EditorViewModel.selectedLayer(): MediaClip? =
    _state.value.project?.clips?.firstOrNull { it.id == _state.value.selectedClipId }

fun EditorViewModel.selectAllLayers() {
    val project = _state.value.project ?: return
    _state.update {
        it.copy(multiSelectMode = true, selectedClipIds = project.clips.map { c -> c.id }.toSet())
    }
}

fun EditorViewModel.copySelectedLayer() {
    LayerClipboard.clip = selectedLayer()
}

fun EditorViewModel.pasteLayer() {
    val source = LayerClipboard.clip ?: return
    val project = _state.value.project ?: return
    pushUndo()
    val layer = project.clips.maxOfOrNull { it.trackIndex }?.plus(1)?.coerceIn(1, 9) ?: 1
    val pasted = source.copy(
        id = UUID.randomUUID().toString(),
        name = source.name + " copy",
        trackIndex = if (source.type == ClipType.OVERLAY) layer else source.trackIndex,
        timelineOffsetMs = livePlayheadMs().coerceAtLeast(0L)
    )
    _state.update { st ->
        val p = st.project ?: return@update st
        st.clearedItemSelection().copy(
            project = p.copy(clips = p.clips + pasted),
            selectedClipId = pasted.id, novaLayersOpen = false
        )
    }
    persistProject()
}

/** Paste only the style (look/effects/transform) onto the selected layer. */
fun EditorViewModel.pasteLayerStyle() {
    val source = LayerClipboard.clip ?: return
    val target = selectedLayer() ?: return
    pushUndo()
    updateClip(target.id) { clip ->
        clip.copy(
            projectVideoEffectId = source.projectVideoEffectId,
            gpuFilterConfig = source.gpuFilterConfig,
            workspaceEffects = source.workspaceEffects,
            pipOpacity = source.pipOpacity,
            pipRotationDeg = source.pipRotationDeg,
            overlayBlend = source.overlayBlend,
            mask = source.mask
        )
    }
    persistProject()
}

/** Solo: hide every other overlay layer; tap again via eye toggles. */
fun EditorViewModel.soloSelectedLayer() {
    val target = selectedLayer() ?: return
    val project = _state.value.project ?: return
    val others = project.clips.filter { it.type == ClipType.OVERLAY && it.id != target.id }
        .map { it.trackIndex }.toSet()
    pushUndo()
    _state.update { s ->
        // Write BOTH the session state and the persisted project fields
        // (same contract as toggleVideoLayerVisibility) so solo survives
        // an app restart instead of silently vanishing on reload.
        s.copy(
            project = s.project?.copy(hiddenVideoLayers = others),
            hiddenVideoLayers = others,
            novaLayersOpen = false
        )
    }
    persistProject()
}

fun EditorViewModel.lockSelectedLayer() {
    val target = selectedLayer() ?: return
    pushUndo()
    _state.update { s ->
        val locked = s.lockedVideoLayers + target.trackIndex
        s.copy(
            project = s.project?.copy(lockedVideoLayers = locked),
            lockedVideoLayers = locked
        )
    }
    persistProject()
}

fun EditorViewModel.unlockAllLayers() {
    pushUndo()
    _state.update { s ->
        s.copy(
            project = s.project?.copy(
                lockedVideoLayers = emptySet(),
                hiddenVideoLayers = emptySet()
            ),
            lockedVideoLayers = emptySet(),
            hiddenVideoLayers = emptySet()
        )
    }
    persistProject()
}

/** Save selected layer as a reusable template file in app storage. */
fun EditorViewModel.saveLayerAsTemplate(): String? {
    val target = selectedLayer() ?: return null
    val ctx = context ?: return null
    val dir = File(ctx.filesDir, "layer_templates").apply { mkdirs() }
    val file = File(dir, target.name.replace(Regex("[^A-Za-z0-9 _-]"), "").ifBlank { "layer" } + ".apexpreset")
    file.writeText(
        """{"kind":"layer-template","name":"${target.name}","type":"${target.type}","effect":"${target.projectVideoEffectId ?: ""}","opacity":${target.pipOpacity},"blend":"${target.overlayBlend}"}"""
    )
    LayerClipboard.clip = target
    return file.absolutePath
}
