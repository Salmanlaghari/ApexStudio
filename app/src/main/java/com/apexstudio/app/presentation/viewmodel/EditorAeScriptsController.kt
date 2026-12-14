package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.script.AeScriptPreset
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.Keyframe
import com.apexstudio.app.domain.model.KeyframeTrack
import java.util.UUID
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.update

fun EditorViewModel.openAeScripts() = _state.update { it.copy(aeScriptsOpen = true) }
fun EditorViewModel.closeAeScripts() = _state.update { it.copy(aeScriptsOpen = false) }
fun EditorViewModel.openNovaTools() = _state.update { it.copy(novaToolsOpen = true) }
fun EditorViewModel.closeNovaTools() = _state.update { it.copy(novaToolsOpen = false) }

private fun key(timeMs: Long, x: Float = 0f, y: Float = 0f, scale: Float = 1f,
                rotation: Float = 0f, opacity: Float = 1f) = Keyframe(
    id = UUID.randomUUID().toString(), timeMs = timeMs,
    translateX = x, translateY = y, scale = scale, rotationDeg = rotation, opacity = opacity
)

/** Keyframe track implementing each original expression preset. */
fun aePresetKeyframes(preset: AeScriptPreset): List<Keyframe> = when (preset) {
    AeScriptPreset.WIGGLE -> (0..12).map { i ->
        key(i * 160L, x = 0.03f * sin(i * 2.4f), y = 0.03f * cos(i * 1.9f), rotation = 2f * sin(i * 1.7f))
    }
    AeScriptPreset.WIGGLE_SOFT -> (0..12).map { i ->
        key(i * 220L, x = 0.012f * sin(i * 1.6f), y = 0.012f * cos(i * 1.3f))
    }
    AeScriptPreset.LOOP_OUT, AeScriptPreset.PULSE -> listOf(
        key(0, scale = 1f), key(500, scale = 1.12f), key(1000, scale = 1f),
        key(1500, scale = 1.12f), key(2000, scale = 1f)
    )
    AeScriptPreset.BOUNCE -> listOf(
        key(0, y = -0.25f, opacity = 0f), key(350, y = 0f, opacity = 1f),
        key(550, y = -0.08f), key(750, y = 0f), key(900, y = -0.03f), key(1050, y = 0f)
    )
    AeScriptPreset.FADE_IN -> listOf(key(0, opacity = 0f), key(800, opacity = 1f))
    AeScriptPreset.FADE_OUT -> listOf(key(0, opacity = 1f), key(1200, opacity = 1f), key(2000, opacity = 0f))
    AeScriptPreset.TYPEWRITER -> listOf(key(0, opacity = 0f), key(100, opacity = 1f))
    AeScriptPreset.SPIN -> listOf(key(0, rotation = 0f), key(2000, rotation = 360f))
    AeScriptPreset.FLOAT -> (0..8).map { i -> key(i * 400L, y = 0.025f * sin(i * 0.785f)) }
    AeScriptPreset.SLIDE_IN -> listOf(key(0, x = -0.5f, opacity = 0f), key(600, x = 0f, opacity = 1f))
    AeScriptPreset.ZOOM_POP -> listOf(
        key(0, scale = 0.3f, opacity = 0f), key(350, scale = 1.15f, opacity = 1f), key(550, scale = 1f)
    )
    AeScriptPreset.KEN_BURNS -> listOf(
        key(0, x = -0.035f, y = 0.018f, scale = 1.02f),
        key(700, x = -0.01f, y = 0.005f, scale = 1.10f),
        key(1400, x = 0.012f, y = -0.008f, scale = 1.18f),
        key(2000, x = 0.035f, y = -0.018f, scale = 1.25f)
    )
    AeScriptPreset.SLIDESHOW_ZOOM -> listOf(
        key(0, scale = 1f),
        key(1000, scale = 1.09f),
        key(2000, scale = 1.18f)
    )
    AeScriptPreset.TITLE_REVEAL -> listOf(
        key(0, scale = 0.80f, opacity = 0f),
        key(350, scale = 1.12f, opacity = 1f),
        key(600, scale = 1f, opacity = 1f),
        key(2000, scale = 1f, opacity = 1f)
    )
    AeScriptPreset.GLITCH_SHAKE -> listOf(
        key(0, x = 0f, y = 0f, rotation = 0f),
        key(90, x = 0.028f, y = -0.014f, rotation = 1.4f),
        key(180, x = -0.024f, y = 0.018f, rotation = -1.2f),
        key(270, x = 0.032f, y = 0.010f, rotation = 0.9f, scale = 1.03f),
        key(360, x = -0.018f, y = -0.020f, rotation = -0.8f),
        key(450, x = 0.014f, y = 0.012f, rotation = 0.5f, scale = 1.01f),
        key(540, x = 0f, y = 0f, rotation = 0f, scale = 1f),
        key(900, x = 0.020f, y = -0.010f, rotation = 1f),
        key(990, x = -0.022f, y = 0.014f, rotation = -1f),
        key(1080, x = 0f, y = 0f, rotation = 0f)
    )
    AeScriptPreset.HEARTBEAT_ZOOM -> listOf(
        key(0, scale = 1f),
        key(180, scale = 1.07f),
        key(360, scale = 1f),
        key(520, scale = 1.12f),
        key(750, scale = 1f),
        key(1180, scale = 1.07f),
        key(1360, scale = 1f),
        key(1520, scale = 1.12f),
        key(1750, scale = 1f),
        key(2000, scale = 1f)
    )
    AeScriptPreset.SLOW_PUSH -> listOf(
        key(0, x = 0f, y = 0f, scale = 1f),
        key(1000, x = 0.008f, y = -0.004f, scale = 1.06f),
        key(2000, x = 0.015f, y = -0.008f, scale = 1.12f)
    )
}

/**
 * One-tap AE expression preset on the selected clip (or main clip at
 * playhead). Real keyframes — preview and export sample the same track.
 */
fun EditorViewModel.applyAeScriptPreset(preset: AeScriptPreset, strength: Float = 1f, speed: Float = 1f) {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    pushUndo()
    if (preset == AeScriptPreset.TYPEWRITER) {
        val overlay = target.textOverlays.firstOrNull()
        if (overlay != null) {
            updateTextOverlay(target.id, overlay.id) {
                it.copy(animationType = "TYPEWRITER", animationDurationMs = 1600L)
            }
            _state.update { it.copy(aeScriptsOpen = false) }
            persistProject()
            return
        }
    }
    val fitToClip = context?.getSharedPreferences("advanced_settings", android.content.Context.MODE_PRIVATE)
        ?.getBoolean("fit_presets", true) ?: true
    val s = strength.coerceIn(0.1f, 2f)
    val keys = aePresetKeyframes(preset).map { k ->
        k.copy(
            translateX = k.translateX * s,
            translateY = k.translateY * s,
            scale = 1f + (k.scale - 1f) * s,
            rotationDeg = k.rotationDeg * s
        )
    }
    val stretched = if (fitToClip && keys.isNotEmpty()) {
        val span = keys.maxOf { it.timeMs }.coerceAtLeast(1L)
        val targetSpan = target.effectiveDurationMs().coerceIn(500L, 10_000L)
        keys.map { it.copy(timeMs = (it.timeMs * targetSpan / span / speed.coerceIn(0.25f, 3f)).toLong()) }
    } else keys.map { it.copy(timeMs = (it.timeMs / speed.coerceIn(0.25f, 3f)).toLong()) }
    updateClip(target.id) { it.copy(keyframes = KeyframeTrack(stretched)) }
    _state.update { it.copy(aeScriptsOpen = false, selectedClipId = target.id) }
    persistProject()
}

/** Colorize: deterministic warm colourisation look on selected/main clip. */
fun EditorViewModel.applyColorize(strength: Float) {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == _state.value.selectedClipId && it.type == ClipType.VIDEO }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    pushUndo()
    val s = strength.coerceIn(0f, 1f)
    updateClip(target.id) { clip ->
        clip.copy(
            projectVideoEffectId = "colorize-warm",
            gpuFilterConfig = clip.gpuFilterConfig.copy(
                saturation = 1f + 0.5f * s, vibrance = 0.4f * s, temperature = 5000f + 1500f * s
            )
        )
    }
    persistProject()
}

/** Depth: on-device 2.5D parallax (slow zoom + pan keyframes). No cloud. */
fun EditorViewModel.applyDepthParallax() {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == _state.value.selectedClipId }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    pushUndo()
    val dur = target.effectiveDurationMs().coerceIn(1000L, 8000L)
    updateClip(target.id) {
        it.copy(keyframes = KeyframeTrack(listOf(
            key(0, x = -0.03f, scale = 1.08f),
            key(dur / 2, x = 0f, y = -0.015f, scale = 1.16f),
            key(dur, x = 0.03f, scale = 1.24f)
        )))
    }
    _state.update { it.copy(novaToolsOpen = false, selectedClipId = target.id) }
    persistProject()
}

/** Split the selected main clip into [parts] equal pieces. */
fun EditorViewModel.splitClipIntoParts(parts: Int) {
    val project = _state.value.project ?: return
    val target = project.clips.firstOrNull { it.id == _state.value.selectedClipId && it.trackIndex == 0 }
        ?: project.clips.firstOrNull { it.type == ClipType.VIDEO && it.trackIndex == 0 } ?: return
    val n = parts.coerceIn(2, 12)
    val span = target.trimEndMs - target.trimStartMs
    if (span < n * 200L) return
    pushUndo()
    val piece = span / n
    val pieces = (0 until n).map { i ->
        val start = target.trimStartMs + i * piece
        val end = if (i == n - 1) target.trimEndMs else start + piece
        target.copy(
            id = if (i == 0) target.id else UUID.randomUUID().toString(),
            name = "${target.name} · ${i + 1}/$n",
            trimStartMs = start, trimEndMs = end,
            timelineOffsetMs = target.timelineOffsetMs + i * piece
        )
    }
    _state.update { st ->
        val p = st.project ?: return@update st
        val clips = p.clips.flatMap { if (it.id == target.id) pieces else listOf(it) }
        st.copy(project = p.copy(clips = clips), novaToolsOpen = false, selectedClipId = pieces.first().id)
    }
    persistProject()
}
