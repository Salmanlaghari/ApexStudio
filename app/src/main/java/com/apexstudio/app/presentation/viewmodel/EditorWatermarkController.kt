package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.WatermarkAnimation
import com.apexstudio.app.domain.model.WatermarkKind
import com.apexstudio.app.domain.model.WatermarkPosition
import com.apexstudio.app.domain.model.WatermarkPresets
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.domain.model.WATERMARK_NONE_ID
import kotlinx.coroutines.flow.update

/**
 * Watermark tool state machine. Every mutation snapshots undo, writes the
 * project-level [com.apexstudio.app.domain.model.Project.watermark], and
 * persists, so preview/export and save/load all share one source of truth.
 */

internal fun EditorViewModel.updateWatermarkSettings(
    persist: Boolean = true,
    transform: (WatermarkSettings) -> WatermarkSettings
) {
    _state.update { state ->
        val project = state.project ?: return@update state
        val next = transform(project.watermark.sanitized())
        if (next == project.watermark) return@update state
        state.copy(project = project.copy(watermark = next))
    }
    if (persist) persistProject()
}

internal fun EditorViewModel.setWatermarkEnabled(enabled: Boolean) {
    updateWatermarkSettings { it.copy(enabled = enabled) }
}

/** Applies the global Settings > Watermark choices to the open project. */
internal fun EditorViewModel.applyWatermarkPrefs(
    prefs: com.apexstudio.app.ui.screens.settings.WatermarkPrefs
) {
    updateWatermarkSettings { current -> prefs.toSettings(current) }
}

internal fun EditorViewModel.setWatermarkPreset(presetId: String) {
    val preset = WatermarkPresets.find(presetId)
    if (preset == null) return
    updateWatermarkSettings { current ->
        current.copy(
            presetId = preset.id,
            kind = preset.kind,
            position = preset.position,
            size = preset.defaultSize,
            opacity = preset.defaultOpacity,
            padding = preset.defaultPadding,
            // Enabling a real preset turns the layer on; picking None turns it off.
            enabled = preset.id != WATERMARK_NONE_ID
        )
    }
}

internal fun EditorViewModel.setWatermarkText(text: String) {
    updateWatermarkSettings { it.copy(text = text.trim().takeIf { it.isNotEmpty() } ?: "ApexStudio") }
}

internal fun EditorViewModel.setWatermarkKind(kind: String) {
    updateWatermarkSettings { it.copy(kind = kind) }
}

internal fun EditorViewModel.setWatermarkPngDesign(designId: String?) {
    updateWatermarkSettings { it.copy(pngDesignId = designId) }
}

internal fun EditorViewModel.setWatermarkCustomPng(uri: String?) {
    updateWatermarkSettings { it.copy(customPngUri = uri) }
}

internal fun EditorViewModel.setWatermarkLogo(logoUri: String?) {
    updateWatermarkSettings { it.copy(customPngUri = logoUri) }
}

internal fun EditorViewModel.setWatermarkSize(size: Float) {
    updateWatermarkSettings { it.copy(size = size.coerceIn(WatermarkSettings.SIZE_MIN, WatermarkSettings.SIZE_MAX)) }
}

internal fun EditorViewModel.setWatermarkOpacity(opacity: Float) {
    updateWatermarkSettings {
        it.copy(opacity = opacity.coerceIn(WatermarkSettings.OPACITY_MIN, WatermarkSettings.OPACITY_MAX))
    }
}

internal fun EditorViewModel.setWatermarkPosition(position: String) {
    updateWatermarkSettings { it.copy(position = position) }
}

internal fun EditorViewModel.setWatermarkPadding(padding: Float) {
    updateWatermarkSettings {
        it.copy(padding = padding.coerceIn(WatermarkSettings.PADDING_MIN, WatermarkSettings.PADDING_MAX))
    }
}

internal fun EditorViewModel.setWatermarkAnimation(animation: String) {
    updateWatermarkSettings { it.copy(animation = animation) }
}

internal fun EditorViewModel.setWatermarkAnimationDurationMs(ms: Long) {
    updateWatermarkSettings {
        it.copy(animationDurationMs = ms.coerceIn(
            WatermarkSettings.ANIMATION_DURATION_MIN_MS,
            WatermarkSettings.ANIMATION_DURATION_MAX_MS
        ))
    }
}

internal fun EditorViewModel.setWatermarkAnimationSpeed(speed: Float) {
    updateWatermarkSettings {
        it.copy(animationSpeed = speed.coerceIn(
            WatermarkSettings.ANIMATION_SPEED_MIN,
            WatermarkSettings.ANIMATION_SPEED_MAX
        ))
    }
}

internal fun EditorViewModel.toggleWatermark() {
    updateWatermarkSettings { it.copy(enabled = !it.enabled) }
}

/** Current watermark settings for the open project, or defaults when no project is loaded. */
internal fun EditorViewModel.currentWatermarkSettings(): WatermarkSettings {
    return _state.value.project?.watermark?.sanitized() ?: WatermarkSettings()
}

/** The preset currently applied (falls back to None when the project has no project). */
internal fun EditorViewModel.currentWatermarkPreset(): com.apexstudio.app.domain.model.WatermarkPreset {
    val preset = WatermarkPresets.find(currentWatermarkSettings().presetId)
    return preset ?: WatermarkPresets.all.first()
}

internal fun EditorViewModel.openWatermarkPanel() {
    _state.update { it.copy(watermarkPanelOpen = true) }
}

internal fun EditorViewModel.closeWatermarkPanel() {
    _state.update { it.copy(watermarkPanelOpen = false) }
}

/** Watermark animation entries exposed to the UI. */
internal val WatermarkAnimations: List<WatermarkAnimation>
    get() = listOf(
        WatermarkAnimation.NONE,
        WatermarkAnimation.FADE,
        WatermarkAnimation.SLIDE,
        WatermarkAnimation.PULSE,
        WatermarkAnimation.SHIMMER,
        WatermarkAnimation.BOUNCE
    )

internal fun WatermarkAnimation.valueFor(settings: WatermarkSettings): WatermarkAnimation =
    WatermarkAnimation.valueOf(settings.animation.uppercase())
