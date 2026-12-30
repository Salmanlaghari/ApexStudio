package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.broll.LyricBrollLine
import com.apexstudio.app.data.broll.LyricBrollPlanner
import com.apexstudio.app.data.script.ScriptToVideoEngine
import com.apexstudio.app.data.stock.StockItem
import com.apexstudio.app.data.stock.StockMediaApi
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.VideoFitMode
import com.apexstudio.app.presentation.state.LyricBrollLineUi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Lyric-aware B-Roll suggestions.
 *
 * Lines come from the project's existing caption overlays (the caption engine
 * data). Mood/keyword detection is [LyricBrollPlanner]; clips are fetched via
 * the existing #673 free stock client [StockMediaApi] and ranked with
 * [ScriptToVideoEngine.rankStockMatches]. Nothing is applied until the user
 * picks a real clip; applied clips are normal OVERLAY/PiP [MediaClip]s on the
 * shared Project timeline, so preview and export render the same thing.
 */
fun EditorViewModel.openLyricBrollPanel() {
    refreshLyricBrollLines()
    _state.update { it.copy(lyricBrollPanelOpen = true) }
}

fun EditorViewModel.closeLyricBrollPanel() = _state.update { it.copy(lyricBrollPanelOpen = false) }

/** Rebuilds the line list from the current caption/lyric overlays, keeping applied choices. */
fun EditorViewModel.refreshLyricBrollLines() {
    val project = _state.value.project ?: return
    val previous = _state.value.lyricBrollLines
    val lines: List<LyricBrollLine> = LyricBrollPlanner.extractLyricLines(project.clips)
    val uiLines = lines.map { line ->
        val old = previous.firstOrNull { it.text == line.text && it.startMs == line.startMs }
        val match = LyricBrollPlanner.detectMood(line.text)
        val appliedClipId = old?.appliedClipId?.takeIf { id -> project.clips.any { it.id == id } }
        LyricBrollLineUi(
            index = line.index,
            text = line.text,
            startMs = line.startMs,
            endMs = line.endMs,
            moodLabel = match.moodLabel,
            detectedKeywords = match.matchedKeywords,
            query = old?.query?.takeIf { it.isNotBlank() } ?: match.suggestedQuery,
            results = old?.results.orEmpty(),
            error = old?.error,
            appliedClipId = appliedClipId,
            appliedTitle = if (appliedClipId != null) old?.appliedTitle else null,
            appliedAttribution = if (appliedClipId != null) old?.appliedAttribution else null
        )
    }
    _state.update { it.copy(lyricBrollLines = uiLines) }
}

private fun EditorViewModel.updateLyricLine(index: Int, transform: (LyricBrollLineUi) -> LyricBrollLineUi) {
    _state.update { state ->
        state.copy(lyricBrollLines = state.lyricBrollLines.map { line ->
            if (line.index == index) transform(line) else line
        })
    }
}

/** User edits the search query for one lyric line (no search runs until they tap Search). */
fun EditorViewModel.lyricBrollSetQuery(index: Int, query: String) {
    updateLyricLine(index) { it.copy(query = query) }
}

/** Searches the existing free stock video source for one lyric line. No fake fallback clips. */
fun EditorViewModel.searchLyricBrollLine(index: Int) {
    viewModelScope.launch {
        searchLyricBrollLineSuspend(index)
    }
}

/** Suspend variant used both for single-line search and concurrent multi-line search. */
private suspend fun EditorViewModel.searchLyricBrollLineSuspend(index: Int) {
    val line = _state.value.lyricBrollLines.firstOrNull { it.index == index } ?: return
    val query = line.query.trim()
    if (query.isBlank()) {
        updateLyricLine(index) { it.copy(error = "Type a search word, for example: rain, night, city.") }
        return
    }
    if (line.loading) return
    updateLyricLine(index) { it.copy(loading = true, error = null, results = emptyList()) }
    try {
        val apiItems = withContext(Dispatchers.IO) {
            StockMediaApi.searchVideos(query, fallbackToNature = false)
        }
        val ranked = ScriptToVideoEngine.rankStockMatches(query, apiItems, limit = 12)
        val results = ranked.ifEmpty { apiItems.take(12) }
        updateLyricLine(index) { current ->
            current.copy(
                loading = false,
                results = results,
                error = if (results.isEmpty()) {
                    "No free stock clip matched \"$query\". Edit the search word and tap Search again."
                } else null
            )
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        updateLyricLine(index) {
            it.copy(
                loading = false,
                results = emptyList(),
                error = "Could not reach free stock: ${failure.message?.take(80) ?: "check your internet connection"}. Tap Search to retry."
            )
        }
    } finally {
        updateLyricLine(index) { it.copy(loading = false) }
    }
}

/** Fetches suggestions for every lyric line concurrently instead of one by one. */
fun EditorViewModel.searchAllLyricBrollLines() {
    val indices = _state.value.lyricBrollLines.map { it.index }
    if (indices.isEmpty()) return
    viewModelScope.launch {
        coroutineScope {
            indices.map { idx ->
                async { searchLyricBrollLineSuspend(idx) }
            }.awaitAll()
        }
    }
}

private fun brollFileExtension(item: StockItem): String {
    val ext = item.downloadUrl.substringBefore('?').substringBefore('#')
        .substringAfterLast('.', "").lowercase()
    return if (ext in setOf("mp4", "webm", "ogv")) ext else "mp4"
}

/**
 * Downloads the chosen real stock clip and places it on the timeline as an
 * OVERLAY (PiP) clip covering this lyric line. The overlay lane works in
 * preview and export through the existing PiP overlay pipeline. One undo step
 * covers add + replace.
 */
fun EditorViewModel.applyLyricBrollClip(index: Int, item: StockItem, fitToLine: Boolean = true) {
    val ctx = context
    val project = _state.value.project
    val line = _state.value.lyricBrollLines.firstOrNull { it.index == index }
    if (project == null || line == null) return
    if (ctx == null) {
        updateLyricLine(index) { it.copy(error = "Open this project in the editor to download a B-Roll clip.") }
        return
    }
    if (!item.isVideo) {
        updateLyricLine(index) { it.copy(error = "Choose a video clip for B-Roll. Images are not placed as B-Roll clips.") }
        return
    }
    updateLyricLine(index) { it.copy(loading = true, error = null) }
    viewModelScope.launch {
        try {
            val dest = withContext(Dispatchers.IO) {
                val dir = File(ctx.filesDir, "stock").apply { mkdirs() }
                val file = File(dir, "broll_${item.id.hashCode()}.${brollFileExtension(item)}")
                if (!file.exists() || file.length() <= 0L) {
                    val streamUrl = StockMediaApi.resolveVideoDownloadUrl(item, preferHd = false)
                    StockMediaApi.download(streamUrl, file)
                }
                if (!file.exists() || file.length() <= 0L) {
                    throw IllegalStateException("The free clip download produced an empty file.")
                }
                file
            }
            val currentProject = _state.value.project
            val currentLine = _state.value.lyricBrollLines.firstOrNull { it.index == index }
            if (currentProject == null || currentLine == null) return@launch
            val lineDurationMs = currentLine.durationMs.coerceAtLeast(500L)
            val sourceDurationMs = item.durationSec
                ?.takeIf { it.isFinite() && it > 0.0 }
                ?.let { (it * 1000.0).toLong() }
                ?.coerceAtLeast(500L)
                ?: lineDurationMs
            val playDurationMs = if (fitToLine) minOf(sourceDurationMs, lineDurationMs) else sourceDurationMs
            val attribution = buildString {
                append(item.creator.ifBlank { "Unknown creator" })
                append(" • ").append(item.license.ifBlank { "See source" })
                append(" • ").append(item.source.ifBlank { "Free stock" })
            }
            val overlayClip = MediaClip(
                id = UUID.randomUUID().toString(),
                name = "${item.title.take(40)} — $attribution",
                uri = dest.absolutePath,
                durationMs = sourceDurationMs.coerceAtLeast(playDurationMs),
                trimStartMs = 0L,
                trimEndMs = playDurationMs,
                trackIndex = 1,
                type = ClipType.OVERLAY,
                timelineOffsetMs = currentLine.startMs,
                pipX = 0.5f,
                pipY = 0.5f,
                pipScale = 0.55f,
                overlayAspect = 16f / 9f,
                overlayVolume = 0f,
                videoFitMode = VideoFitMode.COVER
            )
            val previousClipId = currentLine.appliedClipId
            val keptClips = currentProject.clips.filterNot { it.id == previousClipId || it.id == overlayClip.id }
            val updatedClips = keptClips + overlayClip
            val duration = computeTimelineDurationMs(updatedClips, currentProject.audioTracks, currentProject.transitions)
            pushUndo()
            _state.update { state ->
                val p = state.project ?: return@update state
                state.copy(
                    project = p.copy(clips = updatedClips, durationMs = duration),
                    durationMs = duration,
                    selectedClipId = overlayClip.id,
                    selectedOverlayClipId = overlayClip.id,
                    lyricBrollLines = state.lyricBrollLines.map { uiLine ->
                        if (uiLine.index == index) {
                            uiLine.copy(
                                loading = false,
                                error = null,
                                appliedClipId = overlayClip.id,
                                appliedTitle = item.title,
                                appliedAttribution = attribution
                            )
                        } else uiLine
                    }
                )
            }
            persistProject(
                refreshLegacyClipFields = true,
                refreshLegacyTextStickerFields = true
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            updateLyricLine(index) {
                it.copy(
                    loading = false,
                    error = "Could not download this clip: ${failure.message?.take(80) ?: "check your internet connection"}. Try another clip or tap Apply again."
                )
            }
        } finally {
            updateLyricLine(index) { it.copy(loading = false) }
        }
    }
}

/** Removes the applied B-Roll clip for a line using the normal undoable clip delete. */
fun EditorViewModel.removeLyricBrollClip(index: Int) {
    val line = _state.value.lyricBrollLines.firstOrNull { it.index == index } ?: return
    val clipId = line.appliedClipId ?: return
    if (_state.value.project?.clips?.any { it.id == clipId } == true) {
        deleteClip(clipId)
    }
    updateLyricLine(index) {
        it.copy(appliedClipId = null, appliedTitle = null, appliedAttribution = null, error = null)
    }
}
