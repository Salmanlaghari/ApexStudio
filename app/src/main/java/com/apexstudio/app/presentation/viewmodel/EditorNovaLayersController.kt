package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.layer.NovaElement
import com.apexstudio.app.data.layer.NovaLayerMath
import com.apexstudio.app.data.layer.NovaLayerRenderer
import com.apexstudio.app.data.layer.NovaShape
import com.apexstudio.app.data.layer.NovaTitleTemplate
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.OverlayBlend
import java.util.UUID
import kotlinx.coroutines.flow.update

fun EditorViewModel.openNovaLayers() = _state.update { it.copy(novaLayersOpen = true) }
fun EditorViewModel.closeNovaLayers() = _state.update { it.copy(novaLayersOpen = false) }

/**
 * Adds a shape / solid / light / null layer as an overlay clip at the
 * playhead (4 seconds, edge-drag to change). Existing overlay
 * tap-to-edit, keyframes, blend, opacity and export all apply.
 */
fun EditorViewModel.addNovaArtLayer(name: String, filePath: String, blend: OverlayBlend, scale: Float, opacity: Float = 1f) {
    val project = _state.value.project ?: return
    val playhead = livePlayheadMs().coerceAtLeast(0L)
    pushUndo()
    val layer = project.clips.maxOfOrNull { it.trackIndex }?.plus(1)?.coerceIn(1, 9) ?: 1
    val clip = MediaClip(
        id = UUID.randomUUID().toString(),
        name = name,
        uri = filePath,
        durationMs = 4_000L,
        trimStartMs = 0L,
        trimEndMs = 4_000L,
        trackIndex = layer,
        type = ClipType.OVERLAY,
        timelineOffsetMs = playhead,
        pipX = 0.5f, pipY = 0.5f, pipScale = scale, pipOpacity = opacity,
        overlayAspect = 1f, overlayBlend = blend, overlayVolume = 0f
    )
    _state.update { st ->
        val p = st.project ?: return@update st
        st.clearedItemSelection().copy(
            project = p.copy(clips = p.clips + clip),
            selectedClipId = clip.id, selectedOverlayClipId = clip.id,
            novaLayersOpen = false
        )
    }
    persistProject()
}

fun EditorViewModel.addNovaShape(shape: NovaShape, colorArgb: Int) {
    val ctx = context ?: return
    val file = NovaLayerRenderer.renderShape(ctx, shape, colorArgb)
    addNovaArtLayer("Shape · ${shape.label}", file.absolutePath, OverlayBlend.NORMAL, 0.4f)
}

fun EditorViewModel.addNovaElement(element: NovaElement, colorArgb: Int) {
    val ctx = context ?: return
    when (element) {
        NovaElement.SOLID -> addNovaArtLayer(
            "Solid colour", NovaLayerRenderer.renderSolid(ctx, colorArgb).absolutePath,
            OverlayBlend.NORMAL, 1f
        )
        NovaElement.LIGHT -> addNovaArtLayer(
            "Light glow", NovaLayerRenderer.renderLight(ctx, colorArgb).absolutePath,
            OverlayBlend.SCREEN, 0.9f, opacity = 0.85f
        )
        NovaElement.NULL_LAYER -> addNovaArtLayer(
            "Null layer", NovaLayerRenderer.renderNull(ctx).absolutePath,
            OverlayBlend.NORMAL, 0.3f, opacity = 0f
        )
        NovaElement.CAMERA -> applyNovaCamera("zoom-in")
    }
}

/** Camera element: zoom/pan keyframes on the main clip at the playhead. */
fun EditorViewModel.applyNovaCamera(kind: String) {
    val project = _state.value.project ?: return
    val playhead = livePlayheadMs().coerceAtLeast(0L)
    val main = project.clips.firstOrNull {
        it.type == ClipType.VIDEO && it.trackIndex == 0 &&
            playhead >= it.timelineOffsetMs &&
            playhead < it.timelineOffsetMs + it.effectiveDurationMs()
    } ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    pushUndo()
    val localStart = (playhead - main.timelineOffsetMs).coerceAtLeast(0L)
    val keys = NovaLayerMath.cameraKeyframes(kind).map { (t, scale, panX) ->
        Keyframe(
            id = UUID.randomUUID().toString(),
            timeMs = localStart + t,
            translateX = panX, scale = scale
        )
    }
    updateClip(main.id) { it.copy(keyframes = KeyframeTrack(keys)) }
    _state.update { it.copy(novaLayersOpen = false, selectedClipId = main.id) }
    persistProject()
}

/** Original title templates built on the real text engine. */
fun EditorViewModel.addNovaTitleTemplate(template: NovaTitleTemplate) {
    val project = _state.value.project ?: return
    val main = project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    addTextOverlay(main.id, text = "Your Title", x = 0.5f, y = 0.5f)
    val overlayId = _state.value.selectedTextOverlayId ?: return
    val (anim, color, glow) = when (template) {
        NovaTitleTemplate.GLITCH_INTRO -> Triple("SHAKE", 0xFFFFFFFFL, 0xFF00E5FFL)
        NovaTitleTemplate.NEON_SIGN -> Triple("FADE", 0xFFFF4FD8L, 0xFFFF4FD8L)
        NovaTitleTemplate.LIGHT_SWEEP -> Triple("SLIDE_LEFT", 0xFFFFD54FL, 0xFFFFFFFFL)
    }
    updateTextOverlay(main.id, overlayId) { ov ->
        ov.copy(animationType = anim, colorArgb = color, glowColorArgb = glow, glowBlurScale = 1.6f)
    }
    _state.update { it.copy(novaLayersOpen = false) }
    persistProject()
}
