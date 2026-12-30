package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.video.EnhanceOptions
import com.apexstudio.app.data.video.EnhanceRangeMath
import com.apexstudio.app.data.video.VideoUpscaleEngine
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/** Progress for the existing-project-video enhancement action. */
data class VideoUpscaleUiState(
    val processing: Boolean = false,
    val progress01: Float = 0f,
    val message: String = "",
    val outputUri: String? = null,
    /** Estimated seconds remaining, or null until progress gives an honest ETA. */
    val etaSec: Long? = null
)

/** Full-snapshot commit rule: selection, project, and every clip field must still match. */
internal fun videoUpscaleCanCommit(
    expectedProjectId: String,
    expectedClip: MediaClip,
    currentProjectId: String?,
    selectedClipId: String?,
    currentClip: MediaClip?
): Boolean = currentProjectId == expectedProjectId && selectedClipId == expectedClip.id &&
    currentClip != null && currentClip == expectedClip && currentClip.type == ClipType.VIDEO && currentClip.trackIndex == 0

/**
 * Start offline upscaling of the exact selected V1 VIDEO snapshot.
 * - scale 3 = bundled ESPCN AI model; scale 2 / 4 = client-side scaler fallback.
 * - When [addAsNew] is true (the default) the original clip is left untouched and
 *   a new enhanced clip is appended to the project; preview/export use the new clip
 *   only after the user switches to it. When false, the processed file replaces the
 *   clip's media URI (existing behaviour).
 * Trim values are intentions left untouched; the engine renders the chosen range
 * ([options]: kept trim part or full video, capped at 5 minutes) at the chosen
 * fps cap and HD/4K output box, preserving original audio and timestamps.
 */
fun EditorViewModel.applyExistingVideoUpscale(
    projectId: String,
    expectedClip: MediaClip,
    options: EnhanceOptions = EnhanceOptions(),
    addAsNew: Boolean = true
) {
    val opts = options.normalized()
    val context = context?.applicationContext ?: run {
            _videoUpscaleUi.value = VideoUpscaleUiState(message = "The editor is not ready. Try again.")
        return
    }
    synchronized(this) {
        val project = _state.value.project
        val current = project?.clips?.firstOrNull { it.id == expectedClip.id }
        if (!videoUpscaleCanCommit(projectId, expectedClip, project?.id, _state.value.selectedClipId, current)) {
            _videoUpscaleUi.value = VideoUpscaleUiState(message = "Choose a video on the main track first.")
            return
        }
        if (expectedClip.uri.isBlank() || expectedClip.durationMs <= 0L || expectedClip.trimStartMs < 0L ||
            expectedClip.trimEndMs <= expectedClip.trimStartMs || expectedClip.trimEndMs > expectedClip.durationMs) {
            _videoUpscaleUi.value = VideoUpscaleUiState(message = "This video cannot be opened. Choose another video.")
            return
        }
        // No dead end for long sources: the chosen range (kept trim part, or
        // the full video when FULL is picked) is enhanced, capped at the
        // first 5 minutes of that range.
        val enhanceRange = EnhanceRangeMath.chosenRange(
            expectedClip.durationMs, expectedClip.trimStartMs, expectedClip.trimEndMs,
            opts, VideoUpscaleEngine.MAX_DURATION_MS
        )
        videoUpscaleJob?.cancel()
        val outputDir = context.getExternalFilesDir("video_upscale") ?: File(context.filesDir, "video_upscale")
        val output = File(outputDir, "espcn_${UUID.randomUUID()}.mp4")
        lateinit var request: Job
        request = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            var rendered: File? = null
            var committed = false
            val startedAtMs = android.os.SystemClock.elapsedRealtime()
            publishVideoUpscale(request) { VideoUpscaleUiState(processing = true, message = "Preparing your video…") }
            try {
                rendered = VideoUpscaleEngine.process(
                    context = context,
                    sourceUri = expectedClip.uri,
                    outputFile = output,
                    onProgress = { progress ->
                        val clamped = progress.coerceIn(0f, 1f)
                        val elapsedMs = android.os.SystemClock.elapsedRealtime() - startedAtMs
                        val etaSec = EnhanceRangeMath.etaSeconds(elapsedMs, clamped)
                        publishVideoUpscale(request) {
                            it.copy(
                                progress01 = clamped,
                                etaSec = etaSec,
                                message = videoUpscaleProgressMessage(clamped, etaSec)
                            )
                        }
                    },
                    rangeStartMs = enhanceRange.startMs,
                    rangeEndMs = enhanceRange.endMs,
                    allowPublish = {
                        synchronized(this@applyExistingVideoUpscale) {
                            val latest = _state.value
                            val projectNow = latest.project
                            val clipNow = projectNow?.clips?.firstOrNull { it.id == expectedClip.id }
                            videoUpscaleJob === request && request.isActive &&
                                videoUpscaleCanCommit(projectId, expectedClip, projectNow?.id, latest.selectedClipId, clipNow)
                        }
                    },
                    options = opts
                )
                withContext(Dispatchers.Main.immediate) {
                    synchronized(this@applyExistingVideoUpscale) {
                        val latest = _state.value
                        val currentProject = latest.project
                        val currentClip = currentProject?.clips?.firstOrNull { it.id == expectedClip.id }
                        if (videoUpscaleJob !== request || !request.isActive) return@synchronized
                        if (!videoUpscaleCanCommit(projectId, expectedClip, currentProject?.id, latest.selectedClipId, currentClip)) {
                            _videoUpscaleUi.value = VideoUpscaleUiState(message = "The selected video changed. Nothing was changed.")
                            return@synchronized
                        }
                        pushUndo()
                        if (addAsNew) {
                            // Keep the original asset untouched: append a new clip
                            // pointing at the enhanced render. The original clip
                            // stays in the project and can be restored with Undo.
                            val enhanced = expectedClip.copy(
                                id = java.util.UUID.randomUUID().toString(),
                                name = "${expectedClip.name} (enhanced)",
                                uri = rendered!!.toURI().toString(),
                                durationMs = enhanceRange.durationMs,
                                trimStartMs = 0L,
                                trimEndMs = enhanceRange.durationMs,
                                trackIndex = expectedClip.trackIndex
                            )
                            updateProjectClips { clips -> clips + enhanced }
                        } else {
                            updateClip(expectedClip.id) { clip ->
                                clip.copy(
                                    uri = rendered!!.toURI().toString(),
                                    durationMs = enhanceRange.durationMs,
                                    trimStartMs = 0L,
                                    trimEndMs = enhanceRange.durationMs
                                )
                            }
                        }
                        committed = true
                        _videoUpscaleUi.value = VideoUpscaleUiState(
                            progress01 = 1f,
                            message = if (addAsNew) "Enhanced video added as a new clip." else "Enhanced video ready.",
                            outputUri = rendered!!.toURI().toString(),
                            etaSec = null
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Fallback: never a dead end — apply sharpen/clarity grade
                // (preview=export via gpuFilterConfig) and say plainly why
                // the full enhance could not run.
                withContext(Dispatchers.Main.immediate) {
                    synchronized(this@applyExistingVideoUpscale) {
                        val clipNow = _state.value.project?.clips?.firstOrNull { it.id == expectedClip.id }
                        if (videoUpscaleJob === request && clipNow == expectedClip) {
                            pushUndo()
                            updateClip(expectedClip.id) { clip ->
                                clip.copy(gpuFilterConfig = clip.gpuFilterConfig.copy(
                                    sharpness = 0.6f, clarity = 0.4f,
                                    contrast = 1.08f, saturation = 1.12f, vibrance = 0.25f
                                ))
                            }
                        }
                    }
                }
                publishVideoUpscale(request) {
                    VideoUpscaleUiState(message = videoUpscaleFailureMessage(failure) +
                        " Sharpen + colour grade laga diya hai.")
                }
            } finally {
                if (!committed) {
                    rendered?.delete()
                    output.delete() // also covers cancellation after atomic rename but before return assignment.
                }
                if (videoUpscaleJob === request) {
                    videoUpscaleJob = null
                    if (!committed && request.isCancelled) {
                        _videoUpscaleUi.value = VideoUpscaleUiState(message = "Enhancement cancelled.")
                    }
                }
            }
        }
        videoUpscaleJob = request
        _videoUpscaleUi.value = VideoUpscaleUiState(processing = true, message = "Starting enhancement…")
        request.start()
    }
}

/** Replace the project's clip list (undoable, persisted). */
internal fun EditorViewModel.updateProjectClips(transform: (List<MediaClip>) -> List<MediaClip>) {
    _state.update { state ->
        val project = state.project ?: return@update state
        val next = transform(project.clips)
        if (next == project.clips) return@update state
        state.copy(project = project.copy(clips = next).syncSharedTimeline(refreshLegacyClipFields = true))
    }
    persistProject()
}

/** "Enhancing video… 42%" plus " • about 1m 05s left" when an ETA is available. */
internal fun videoUpscaleProgressMessage(progress01: Float, etaSec: Long?): String {
    val percent = (progress01.coerceIn(0f, 1f) * 100f).toInt()
    val base = "Enhancing video… $percent%"
    if (etaSec == null) return base
    val etaText = if (etaSec >= 60L) {
        val minutes = etaSec / 60L
        val seconds = etaSec % 60L
        if (seconds == 0L) "about ${minutes}m left" else "about ${minutes}m ${seconds}s left"
    } else {
        "about ${etaSec}s left"
    }
    return "$base • $etaText"
}

/** Cancel the active request; incomplete/stale output files are removed before returning. */
fun EditorViewModel.cancelExistingVideoUpscale() {
    val active = videoUpscaleJob
    videoUpscaleJob = null
    active?.cancel()
    _videoUpscaleUi.value = VideoUpscaleUiState(message = "Enhancement cancelled.")
}

internal fun videoUpscaleFailureMessage(failure: Throwable): String {
    val reason = failure.message.orEmpty().lowercase()
    return when {
        "audio" in reason || "aac" in reason -> "Choose a silent video or one with AAC audio."
        "duration" in reason || "5 minutes" in reason ->
            "Only the kept part (up to 5 minutes) is enhanced — trim the clip and try again."
        "frame" in reason -> "Couldn't enhance this video. Try again or choose another video."
        "640" in reason || "dimension" in reason || "resolution" in reason ->
            "Video bohat bara hai is phone ke liye enhance karne ko."
        "space" in reason || "storage" in reason -> "Free up storage space, then try again."
        else -> "Couldn't enhance this video. Try another video."
    }
}

private fun EditorViewModel.publishVideoUpscale(
    request: Job,
    transform: (VideoUpscaleUiState) -> VideoUpscaleUiState
) {
    if (videoUpscaleJob !== request || !request.isActive) return
    _videoUpscaleUi.value = transform(_videoUpscaleUi.value)
}
