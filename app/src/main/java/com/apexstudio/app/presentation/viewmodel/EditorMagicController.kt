package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.magic.MagicEnhanceConfig
import com.apexstudio.app.data.magic.MagicPreset
import kotlinx.coroutines.flow.update

/**
 * Magic Studio state mutations: real HDR tone mapping, pixel-to-pixel edge-preserving
 * denoising, HD unsharp sharpening, 14 curated color grades, Before/After compare,
 * and target export FPS syncing into [EditorViewModel.export].
 */
fun EditorViewModel.openMagicPanel() = _state.update {
    it.copy(magicPanelOpen = true)
}

fun EditorViewModel.closeMagicPanel() = _state.update {
    it.copy(magicPanelOpen = false, magicCompareMode = false)
}

fun EditorViewModel.applyMagicPreset(preset: MagicPreset) {
    val clean = preset.config.sanitized().copy(enabled = true, presetId = preset.id)
    _state.update { s ->
        val updatedProject = s.project?.copy(magicConfig = clean, fps = clean.targetFps)
        s.copy(
            magicConfig = clean,
            project = updatedProject
        )
    }
    _export.update { it.copy(settings = it.settings.copy(frameRate = clean.targetFps)) }
    persistProject()
}

fun EditorViewModel.updateMagicConfig(config: MagicEnhanceConfig) {
    val clean = config.sanitized()
    _state.update { s ->
        val updatedProject = s.project?.copy(magicConfig = clean, fps = clean.targetFps)
        s.copy(
            magicConfig = clean,
            project = updatedProject
        )
    }
    _export.update { it.copy(settings = it.settings.copy(frameRate = clean.targetFps)) }
    // Commit to undo history only once the user releases the slider, not
    // on every drag tick (preview stays live via the GL uniforms).
    persistProject()
}

/** Drag-time update: keeps the Magic preview live (GL uniforms read the
 * config every frame) without thrashing the undo history. History is
 * committed on release via [updateMagicConfig]. */
fun EditorViewModel.updateMagicConfigPreview(config: MagicEnhanceConfig) {
    val clean = config.sanitized()
    _state.update { s ->
        val updatedProject = s.project?.copy(magicConfig = clean, fps = clean.targetFps)
        s.copy(
            magicConfig = clean,
            project = updatedProject
        )
    }
    _export.update { it.copy(settings = it.settings.copy(frameRate = clean.targetFps)) }
}

fun EditorViewModel.setMagicTargetFps(fps: Int) {
    val safeFps = if (fps in listOf(30, 60, 90, 120)) fps else 60
    _state.update { s ->
        val updatedCfg = s.magicConfig.copy(targetFps = safeFps).sanitized()
        val updatedProject = s.project?.copy(magicConfig = updatedCfg, fps = safeFps)
        s.copy(magicConfig = updatedCfg, project = updatedProject)
    }
    _export.update { it.copy(settings = it.settings.copy(frameRate = safeFps)) }
    persistProject()
}

fun EditorViewModel.toggleMagicCompare() = _state.update {
    it.copy(magicCompareMode = !it.magicCompareMode)
}

fun EditorViewModel.setMagicCompareSplit(split: Float) = _state.update {
    it.copy(magicCompareSplit = split.coerceIn(0.08f, 0.92f))
}

fun EditorViewModel.resetMagicConfig() {
    val defaultCfg = MagicEnhanceConfig()
    _state.update { s ->
        s.copy(
            magicConfig = defaultCfg,
            magicCompareMode = false,
            magicCompareSplit = 0.5f,
            project = s.project?.copy(magicConfig = defaultCfg)
        )
    }
    persistProject()
}
