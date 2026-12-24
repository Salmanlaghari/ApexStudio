package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.media.MediaAnalyzer
import com.apexstudio.app.domain.model.AudioTrack
import com.apexstudio.app.domain.model.ClipTransition
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoFitMode
import java.util.UUID
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

fun EditorViewModel.openStockLibrary() = _state.update { it.copy(stockLibraryOpen = true) }
fun EditorViewModel.closeStockLibrary() = _state.update { it.copy(stockLibraryOpen = false) }
fun EditorViewModel.openUpscaleSheet() = _state.update { it.copy(upscaleSheetOpen = true) }
fun EditorViewModel.closeUpscaleSheet() = _state.update { it.copy(upscaleSheetOpen = false) }

internal data class StockClipAddResult(
    val clips: List<MediaClip>,
    val durationMs: Long
)

/**
 * Pure add-stock math. The stock clip becomes a MAIN-track clip (track 0)
 * with COVER framing, so it fills the composition instead of landing as a
 * tiny corner PiP. Generated preview/sample clips are removed. Main-track
 * layout is cumulative by list order, so the new clip is appended after the
 * existing main clips; [durationMs] is the probed real source duration.
 */
internal fun addStockClipToClips(
    clips: List<MediaClip>,
    audioTracks: List<AudioTrack>,
    transitions: List<ClipTransition>,
    name: String,
    uri: String,
    isVideo: Boolean,
    durationMs: Long
): StockClipAddResult {
    val effectiveDuration = durationMs.coerceAtLeast(1L)
    val cleanClips = clips.filterNot { isGeneratedSampleClip(it) }
    val mainEndMs = cleanClips.filter(::isMainTrack).sumOf { it.effectiveDurationMs() }
    val clip = MediaClip(
        id = UUID.randomUUID().toString(),
        name = name.ifBlank { if (isVideo) "Stock video" else "Stock image" },
        uri = uri,
        durationMs = effectiveDuration,
        trimStartMs = 0L,
        trimEndMs = effectiveDuration,
        trackIndex = 0,
        type = if (isVideo) ClipType.VIDEO else ClipType.IMAGE,
        timelineOffsetMs = mainEndMs,
        videoFitMode = VideoFitMode.COVER
    )
    val updatedClips = cleanClips + clip
    return StockClipAddResult(
        clips = updatedClips,
        durationMs = computeTimelineDurationMs(updatedClips, audioTracks, transitions)
    )
}

/**
 * Adds a downloaded stock file to the MAIN track with crop-to-fill and the
 * real source duration. The previous implementation added a 28% corner PiP
 * (or a FIT-contained main clip) and never refreshed the timeline total.
 */
fun EditorViewModel.addDownloadedMediaClip(
    name: String,
    filePath: String,
    isVideo: Boolean,
    durationMs: Long = 0L
) {
    val knownDuration = durationMs.takeIf { it > 0L }
    if (knownDuration != null) {
        addDownloadedMediaClipResolved(name, filePath, isVideo, knownDuration)
        return
    }
    val ctx = context
    if (ctx == null) {
        // No context to probe with (headless/tests): conservative default.
        addDownloadedMediaClipResolved(name, filePath, isVideo, if (isVideo) 10_000L else 5_000L)
        return
    }
    viewModelScope.launch {
        val probed = if (isVideo) {
            MediaAnalyzer().getMediaDuration(filePath, ctx)
        } else {
            0L
        }
        addDownloadedMediaClipResolved(
            name,
            filePath,
            isVideo,
            probed.coerceAtLeast(1L).takeIf { it > 0L } ?: if (isVideo) 10_000L else 5_000L
        )
    }
}

private fun EditorViewModel.addDownloadedMediaClipResolved(
    name: String,
    filePath: String,
    isVideo: Boolean,
    durationMs: Long
) {
    val project = _state.value.project ?: return
    val result = addStockClipToClips(
        clips = project.clips,
        audioTracks = project.audioTracks,
        transitions = project.transitions,
        name = name,
        uri = filePath,
        isVideo = isVideo,
        durationMs = durationMs
    )
    val newClip = result.clips.last()
    pushUndo()
    _state.update { st ->
        val p = st.project ?: return@update st
        st.clearedItemSelection().copy(
            project = p.copy(clips = result.clips, durationMs = result.durationMs),
            durationMs = result.durationMs,
            selectedClipId = newClip.id,
            selectedOverlayClipId = null,
            stockLibraryOpen = false,
            upscaleSheetOpen = false
        )
    }
    // Recompute the total from the real clips and clamp the playhead into it.
    refreshTimelineDuration()
    if (isVideo) loadClipThumbnails(newClip)
}