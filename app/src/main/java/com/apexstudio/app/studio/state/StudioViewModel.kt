package com.apexstudio.app.studio.state

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StudioViewModel : ViewModel() {

    private val _state = MutableStateFlow(StudioUiState())
    val state: StateFlow<StudioUiState> = _state.asStateFlow()

    private var playbackJob: Job? = null
    private var exportJob: Job? = null
    private var noticeJob: Job? = null
    private var nextId = 100

    private fun freshId(prefix: String): String = "${prefix}_${nextId++}"

    fun selectTab(tab: StudioTab) {
        if (tab != StudioTab.VIDEO_EDITOR) pausePlayback()
        _state.update { it.copy(activeTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query) }
    }

    fun addClipFromLibrary(item: MediaLibraryClip) {
        _state.update { s ->
            val start = s.clips.maxOfOrNull { it.endSec } ?: 0f
            val newClip = TimelineClip(
                id = freshId("tl"),
                libraryId = item.id,
                name = item.name,
                imageRes = item.imageRes,
                startSec = start,
                durationSec = (item.durationSec * 0.45f).coerceIn(5f, 12f),
                color = item.color,
            )
            s.copy(
                clips = s.clips + newClip,
                selectedClipId = newClip.id,
                playheadSec = newClip.startSec,
            )
        }
        showNotice("Added ${item.name} to timeline")
    }

    fun selectClip(clipId: String) {
        _state.update { s ->
            val target = s.clips.firstOrNull { it.id == clipId } ?: return@update s
            s.copy(
                selectedClipId = clipId,
                playheadSec = target.startSec.coerceIn(0f, s.totalDurationSec),
            )
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        if (current.isPlaying) {
            pausePlayback()
        } else {
            val restart = current.playheadSec >= current.totalDurationSec - 0.15f
            _state.update {
                it.copy(
                    isPlaying = true,
                    playheadSec = if (restart) 0f else it.playheadSec,
                )
            }
            playbackJob?.cancel()
            playbackJob = viewModelScope.launch {
                val tickMs = 50L
                while (true) {
                    delay(tickMs)
                    var stop = false
                    _state.update { s ->
                        if (!s.isPlaying) {
                            stop = true
                            return@update s
                        }
                        val activeSpeed = s.clipAtPlayhead?.speed ?: 1f
                        val next = s.playheadSec + (tickMs / 1000f) * activeSpeed
                        if (next >= s.totalDurationSec) {
                            stop = true
                            s.copy(playheadSec = s.totalDurationSec, isPlaying = false)
                        } else {
                            s.copy(playheadSec = next)
                        }
                    }
                    if (stop) break
                }
            }
        }
    }

    fun pausePlayback() {
        playbackJob?.cancel()
        playbackJob = null
        _state.update { if (it.isPlaying) it.copy(isPlaying = false) else it }
    }

    fun seekTo(seconds: Float) {
        _state.update { s ->
            s.copy(playheadSec = seconds.coerceIn(0f, s.totalDurationSec))
        }
    }

    fun updateSelectedClip(transform: (TimelineClip) -> TimelineClip) {
        _state.update { s ->
            val targetId = s.selectedClip?.id ?: return@update s
            s.copy(
                clips = s.clips.map { if (it.id == targetId) transform(it) else it }
            )
        }
    }

    fun setClipOpacity(value: Float) = updateSelectedClip { it.copy(opacity = value.coerceIn(0.1f, 1f)) }
    fun setClipScale(value: Float) = updateSelectedClip { it.copy(scale = value.coerceIn(0.5f, 2f)) }
    fun setClipRotation(deg: Float) = updateSelectedClip { it.copy(rotationDeg = deg.coerceIn(-180f, 180f)) }
    fun setClipSpeed(speed: Float) = updateSelectedClip { it.copy(speed = speed) }
    fun setClipFilter(preset: VideoFilterPreset) = updateSelectedClip { it.copy(filter = preset) }
    fun setClipTransition(transition: TransitionStyle) = updateSelectedClip { it.copy(transition = transition) }

    fun toggleTool(tool: EditorTool) {
        when (tool) {
            EditorTool.SPLIT -> splitSelectedClipAtPlayhead()
            else -> _state.update { s ->
                s.copy(activeTool = if (s.activeTool == tool) null else tool)
            }
        }
    }

    fun dismissToolDrawer() {
        _state.update { it.copy(activeTool = null) }
    }

    fun splitSelectedClipAtPlayhead() {
        val s = _state.value
        val target = s.clipAtPlayhead ?: return
        val splitPoint = s.playheadSec
        val inside = splitPoint > target.startSec + 0.8f && splitPoint < target.endSec - 0.8f
        val cutSec = if (inside) splitPoint else target.startSec + target.durationSec * 0.5f
        if (target.durationSec < 2.2f) {
            showNotice("Clip is too short to split")
            return
        }
        val firstDur = cutSec - target.startSec
        val secondDur = target.endSec - cutSec
        val partA = target.copy(durationSec = firstDur)
        val partB = target.copy(
            id = freshId("tl"),
            name = "${target.name} (B)",
            startSec = cutSec,
            durationSec = secondDur,
        )
        _state.update { state ->
            val rebuilt = state.clips.flatMap { c ->
                if (c.id == target.id) listOf(partA, partB) else listOf(c)
            }
            state.copy(
                clips = rebuilt,
                selectedClipId = partB.id,
                playheadSec = cutSec,
            )
        }
        showNotice("Split ${target.name} at ${formatTimeSec(cutSec)}")
    }

    fun trimSelectedClip(deltaSec: Float) {
        _state.update { s ->
            val target = s.selectedClip ?: return@update s
            val newDur = (target.durationSec + deltaSec).coerceIn(2f, 24f)
            val idx = s.clips.indexOfFirst { it.id == target.id }
            if (idx < 0) return@update s
            val updated = s.clips.toMutableList()
            updated[idx] = target.copy(durationSec = newDur)
            // Keep clips packed cleanly without gaps.
            var cursor = 0f
            for (i in updated.indices) {
                updated[i] = updated[i].copy(startSec = cursor)
                cursor += updated[i].durationSec
            }
            s.copy(
                clips = updated,
                playheadSec = s.playheadSec.coerceIn(0f, cursor.coerceAtLeast(1f)),
            )
        }
    }

    fun addTextOverlay(label: String) {
        val text = label.trim().ifEmpty { "NEW TITLE" }.uppercase()
        _state.update { s ->
            val item = TextOverlayItem(
                id = freshId("txt"),
                text = text,
                startSec = s.playheadSec.coerceAtMost((s.totalDurationSec - 3f).coerceAtLeast(0f)),
                durationSec = 5f,
            )
            s.copy(textOverlays = s.textOverlays + item)
        }
        showNotice("Added text \"$text\"")
    }

    fun removeTextOverlay(id: String) {
        _state.update { s -> s.copy(textOverlays = s.textOverlays.filterNot { it.id == id }) }
    }

    fun toggleMusicMute() {
        _state.update { s ->
            s.copy(audioTracks = s.audioTracks.map { it.copy(muted = !it.muted) })
        }
    }

    fun addMusicBed(title: String) {
        _state.update { s ->
            val newTrack = AudioTrackItem(
                id = freshId("a"),
                title = title,
                startSec = 0f,
                durationSec = s.totalDurationSec,
                volume = 0.8f,
            )
            s.copy(audioTracks = listOf(newTrack))
        }
        showNotice("Music set to $title")
    }

    fun setSticker(badge: StickerBadge?) {
        _state.update { s -> s.copy(activeSticker = if (s.activeSticker == badge) null else badge) }
    }

    private fun showNotice(message: String) {
        noticeJob?.cancel()
        _state.update { it.copy(editorNotice = message) }
        noticeJob = viewModelScope.launch {
            delay(2200L)
            _state.update { if (it.editorNotice == message) it.copy(editorNotice = null) else it }
        }
    }

    // --- Export Screen ---

    fun updateExportBaseName(name: String) {
        _state.update { s ->
            s.copy(exportConfig = s.exportConfig.copy(baseName = name, completed = false))
        }
    }

    fun setExportFormat(format: ExportFormat) {
        _state.update { s ->
            s.copy(exportConfig = s.exportConfig.copy(format = format, completed = false))
        }
    }

    fun setExportResolution(res: ExportResolution) {
        _state.update { s ->
            s.copy(exportConfig = s.exportConfig.copy(resolution = res, completed = false))
        }
    }

    fun setExportFps(fps: Int) {
        _state.update { s ->
            s.copy(exportConfig = s.exportConfig.copy(fps = fps, completed = false))
        }
    }

    fun setExportQuality(quality: ExportQuality) {
        _state.update { s ->
            s.copy(exportConfig = s.exportConfig.copy(quality = quality, completed = false))
        }
    }

    fun startExport() {
        val current = _state.value.exportConfig
        if (current.isExporting) return
        exportJob?.cancel()
        _state.update { s ->
            s.copy(
                exportConfig = s.exportConfig.copy(
                    isExporting = true,
                    progress = 0f,
                    completed = false,
                    statusText = "Preparing timeline frames…",
                )
            )
        }
        exportJob = viewModelScope.launch {
            val steps = 40
            val speedDelayMs = when (current.resolution) {
                ExportResolution.HD_720 -> 40L
                ExportResolution.FHD_1080 -> 55L
                ExportResolution.UHD_4K -> 75L
            }
            for (i in 1..steps) {
                delay(speedDelayMs)
                val p = i.toFloat() / steps.toFloat()
                val stage = when {
                    p < 0.25f -> "Preparing timeline frames…"
                    p < 0.72f -> "Encoding ${current.resolution.label} · ${current.fps} fps…"
                    p < 0.94f -> "Muxing audio track…"
                    else -> "Finalizing ${current.fileName}…"
                }
                _state.update { s ->
                    s.copy(
                        exportConfig = s.exportConfig.copy(
                            progress = p,
                            statusText = stage,
                        )
                    )
                }
            }
            _state.update { s ->
                s.copy(
                    exportConfig = s.exportConfig.copy(
                        isExporting = false,
                        progress = 1f,
                        completed = true,
                        statusText = "Export complete",
                    )
                )
            }
        }
    }

    fun resetExportStatus() {
        exportJob?.cancel()
        _state.update { s ->
            s.copy(
                exportConfig = s.exportConfig.copy(
                    isExporting = false,
                    progress = 0f,
                    completed = false,
                    statusText = "",
                )
            )
        }
    }

    // --- Photo Edit Screen ---

    fun updatePhotoAdjustments(transform: (PhotoAdjustments) -> PhotoAdjustments) {
        _state.update { s ->
            s.copy(photoAdjustments = transform(s.photoAdjustments).copy(savedAtLabel = null))
        }
    }

    fun setPhotoSplit(fraction: Float) {
        _state.update { s ->
            s.copy(photoAdjustments = s.photoAdjustments.copy(splitFraction = fraction.coerceIn(0.06f, 0.94f)))
        }
    }

    fun savePhotoEdit() {
        val stamp = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        _state.update { s ->
            s.copy(photoAdjustments = s.photoAdjustments.copy(savedAtLabel = "Saved at $stamp"))
        }
    }

    fun resetPhotoEdit() {
        _state.update { s ->
            s.copy(photoAdjustments = PhotoAdjustments())
        }
    }

    override fun onCleared() {
        super.onCleared()
        playbackJob?.cancel()
        exportJob?.cancel()
        noticeJob?.cancel()
    }
}
