package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import java.util.UUID
import kotlinx.coroutines.flow.update

fun EditorViewModel.openStockLibrary() = _state.update { it.copy(stockLibraryOpen = true) }
fun EditorViewModel.closeStockLibrary() = _state.update { it.copy(stockLibraryOpen = false) }
fun EditorViewModel.openUpscaleSheet() = _state.update { it.copy(upscaleSheetOpen = true) }
fun EditorViewModel.closeUpscaleSheet() = _state.update { it.copy(upscaleSheetOpen = false) }

/** Adds a downloaded stock file to the timeline at the playhead. */
fun EditorViewModel.addDownloadedMediaClip(name: String, filePath: String, isVideo: Boolean, durationMs: Long = 5_000L) {
    val project = _state.value.project ?: return
    val playhead = livePlayheadMs().coerceAtLeast(0L)
    pushUndo()
    val hasMain = project.clips.any { it.type == ClipType.VIDEO && it.trackIndex == 0 }
    val clip = if (!hasMain) {
        MediaClip(
            id = UUID.randomUUID().toString(), name = name, uri = filePath,
            durationMs = durationMs, trimStartMs = 0L, trimEndMs = durationMs,
            trackIndex = 0, type = if (isVideo) ClipType.VIDEO else ClipType.IMAGE,
            timelineOffsetMs = 0L
        )
    } else {
        val layer = project.clips.maxOfOrNull { it.trackIndex }?.plus(1)?.coerceIn(1, 9) ?: 1
        MediaClip(
            id = UUID.randomUUID().toString(), name = name, uri = filePath,
            durationMs = durationMs, trimStartMs = 0L, trimEndMs = durationMs,
            trackIndex = layer, type = ClipType.OVERLAY,
            timelineOffsetMs = playhead,
            pipX = 0.82f, pipY = 0.18f, pipScale = 0.28f // PIP default chhota corner mein, poori screen nahi, overlayVolume = if (isVideo) 1f else 0f
        )
    }
    _state.update { st ->
        val p = st.project ?: return@update st
        st.clearedItemSelection().copy(
            project = p.copy(clips = p.clips + clip),
            selectedClipId = clip.id,
            selectedOverlayClipId = if (clip.type == ClipType.OVERLAY) clip.id else null,
            stockLibraryOpen = false, upscaleSheetOpen = false
        )
    }
    persistProject()
}
