package com.apexstudio.app.presentation.viewmodel

import com.apexstudio.app.data.script.ScriptAspectRatio
import com.apexstudio.app.data.script.ScriptResolution
import com.apexstudio.app.data.script.ScriptScene
import com.apexstudio.app.data.script.ScriptSubtitleStyle
import com.apexstudio.app.data.script.ScriptToVideoEngine
import com.apexstudio.app.data.tts.MediaMetadataDurationProber
import com.apexstudio.app.data.tts.NarratorVoicePrefs
import com.apexstudio.app.data.tts.TtsGenerationOutcome
import com.apexstudio.app.data.tts.TtsOutputFiles
import com.apexstudio.app.data.tts.TtsSynthesisCoordinator
import com.apexstudio.app.domain.model.GpuFilterConfig
import com.apexstudio.app.domain.model.timeline.syncSharedTimeline
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

fun EditorViewModel.openScriptToVideo() {
    _state.update { it.copy(scriptToVideoOpen = true, ttsErrorMessage = null) }
    loadTtsVoices()
}

fun EditorViewModel.closeScriptToVideo() {
    stopTtsVoicePreview()
    _state.update { it.copy(scriptToVideoOpen = false) }
}

fun EditorViewModel.savedNarratorVoiceId(): String? =
    context?.let { NarratorVoicePrefs.getSavedVoiceId(it) } ?: _state.value.ttsSelectedVoiceId

internal suspend fun EditorViewModel.synthesizeScriptSceneVoice(
    text: String,
    voiceId: String?
): TtsGenerationOutcome {
    val ctx = context ?: return TtsGenerationOutcome.EngineUnavailable
    val projectId = _state.value.project?.id ?: "script_project"
    val dir = TtsOutputFiles.directory(ctx.filesDir, projectId)
    val destination = TtsOutputFiles.newFile(
        dir,
        System.currentTimeMillis(),
        UUID.randomUUID().toString().take(8)
    )
    val synthesizer = requireTtsSynthesizer()
    val coordinator = TtsSynthesisCoordinator(synthesizer, MediaMetadataDurationProber())
    val outcome = withTimeoutOrNull(90_000L) {
        coordinator.generate(text.trim(), voiceId, destination)
    }
    if (outcome == null) {
        synthesizer.stop()
        destination.delete()
        return TtsGenerationOutcome.Cancelled
    }
    return outcome
}

/**
 * Applies the completed Script-to-Video scenes onto the active [Project] so
 * live preview and MP4 export render the exact same clips, narrator audio,
 * word-level subtitles, aspect ratio, and resolution.
 */
fun EditorViewModel.applyScriptToVideo(
    scenes: List<ScriptScene>,
    subtitleStyle: ScriptSubtitleStyle,
    aspectRatio: ScriptAspectRatio,
    resolution: ScriptResolution,
    targetDurationMs: Long,
    filterConfig: GpuFilterConfig
): Boolean {
    val currentProject = _state.value.project ?: return false
    val built = ScriptToVideoEngine.buildComposition(
        scenes = scenes,
        subtitleStyle = subtitleStyle,
        aspectRatio = aspectRatio,
        resolution = resolution,
        targetDurationMs = targetDurationMs,
        filterConfig = filterConfig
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
        audioTracks = currentProject.audioTracks + built.audioTracks.filter { newTrack -> currentProject.audioTracks.none { it.id == newTrack.id } },
        durationMs = built.totalDurationMs,
        videoAspectRatio = built.aspectRatio,
        resolution = built.resolution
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
            scriptToVideoOpen = false
        )
    }
    // Keep the separate mixer mirror coherent with the project audio tracks
    // (the same list the preview and export both read).
    _audio.update { it.copy(tracks = updatedProject.audioTracks) }
    refreshTimelineDuration()
    seekTo(0L)
    built.clips.forEach { loadClipThumbnails(it) }
    return true
}
