package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.script.*
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.domain.model.WatermarkSettings
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import kotlinx.coroutines.flow.update

data class SadSongUiState(
    val isOpen: Boolean = false,
    val lyrics: String = "",
    val audioPath: String = "",
    val audioDurationMs: Long = 0L,
    val selectedStock: List<StockItem> = emptyList(),
    val aspectRatio: ScriptAspectRatio = ScriptAspectRatio.PORTRAIT_9_16,
    val resolution: ScriptResolution = ScriptResolution.HD_1080P,
    val subtitleStyle: ScriptSubtitleStyle = ScriptSubtitleStyle(),
    val watermarkSettings: WatermarkSettings? = null
)

fun EditorViewModel.openSadSongModal() {
    _state.update { it.copy(sadSongOpen = true) }
}

fun EditorViewModel.closeSadSongModal() {
    _state.update { it.copy(sadSongOpen = false) }
}

fun EditorViewModel.applySadSongAutoVideo(
    lyrics: String,
    audioPath: String,
    audioDurationMs: Long,
    selectedStock: List<StockItem>,
    aspectRatio: ScriptAspectRatio,
    resolution: ScriptResolution,
    subtitleStyle: ScriptSubtitleStyle,
    watermarkSettings: WatermarkSettings?
): Boolean {
    val currentProject = _state.value.project ?: return false
    val built = SadSongAutoVideoEngine.buildComposition(
        lyrics = lyrics,
        audioPath = audioPath,
        audioDurationMs = audioDurationMs,
        selectedStockItems = selectedStock,
        aspectRatio = aspectRatio,
        resolution = resolution,
        watermarkSettings = watermarkSettings,
        subtitleStyle = subtitleStyle
    )
    if (built.clips.isEmpty()) return false

    pushUndo()
    updateExport {
        it.copy(
            aspectRatio = built.exportAspectLabel,
            resolution = built.resolution
        )
    }

    val updatedProject = currentProject.copy(
        clips = built.clips,
        audioTracks = currentProject.audioTracks + built.audioTracks,
        durationMs = built.totalDurationMs,
        videoAspectRatio = built.aspectRatio,
        resolution = built.resolution,
        watermark = watermarkSettings ?: currentProject.watermark
    ).syncSharedTimeline(
        refreshLegacyClipFields = true,
        refreshLegacyAudioFields = true,
        refreshLegacyTextStickerFields = true
    )

    _state.update { st ->
        st.clearedItemSelection().copy(
            project = updatedProject,
            durationMs = built.totalDurationMs,
            currentTimeMs = 0L,
            selectedClipId = built.clips.firstOrNull()?.id,
            selectedResolution = built.resolution,
            sadSongOpen = false
        )
    }
    return true
}
