package com.apexstudio.app.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.tts.NarratorVoicePrefs
import com.apexstudio.app.data.tts.TtsAvailability
import com.apexstudio.app.data.tts.TtsGenerationOutcome
import com.apexstudio.app.data.tts.TtsInitResult
import com.apexstudio.app.data.tts.TtsOutputFiles
import com.apexstudio.app.data.tts.TtsSynthesisCoordinator
import com.apexstudio.app.data.tts.TtsTextValidator
import com.apexstudio.app.data.tts.MediaMetadataDurationProber
import com.apexstudio.app.domain.model.AudioTrack
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/**
 * TTS Voiceover (Wave 2): stock device voices only — no voice cloning,
 * no network TTS. The generated WAV lands in filesDir and is inserted
 * through the normal addAudioTrack path (Kind.SFX = the A2 voice lane),
 * so waveform, trim, volume, auto-duck and LUFS handling are unchanged.
 */

fun EditorViewModel.openTtsPanel() {
    _state.update { it.copy(ttsPanelOpen = true, ttsErrorMessage = null) }
    loadTtsVoices()
}

fun EditorViewModel.closeTtsPanel() {
    ttsGenerationJob?.cancel()
    ttsGenerationJob = null
    stopTtsVoicePreview()
    ttsSynthesizer?.stop()
    _state.update { it.copy(ttsPanelOpen = false, ttsGenerating = false) }
}

fun EditorViewModel.selectTtsVoice(voiceId: String) {
    context?.let { NarratorVoicePrefs.saveVoiceId(it, voiceId) }
    _state.update { it.copy(ttsSelectedVoiceId = voiceId, ttsErrorMessage = null) }
}

internal fun EditorViewModel.loadTtsVoices() {
    viewModelScope.launch {
        val synthesizer = requireTtsSynthesizer()
        if (synthesizer.initialize() != TtsInitResult.Ready) {
            _state.update {
                it.copy(ttsInitFailed = true, ttsVoices = emptyList(), ttsAvailability = emptyMap())
            }
            return@launch
        }
        val allVoices = synthesizer.listVoices()
        val availability = allVoices.associate { voice ->
            voice.id to synthesizer.availabilityFor(voice.locale)
        }
        // NotSupported voices are never shown; MissingData voices stay
        // visible but disabled, with an install-voice-data affordance.
        val visible = allVoices.filter { availability[it.id] != TtsAvailability.NotSupported }
        val savedVoiceId = context?.let { NarratorVoicePrefs.getSavedVoiceId(it) }
        _state.update { state ->
            val selected = state.ttsSelectedVoiceId?.takeIf { id ->
                visible.any { it.id == id && availability[id] == TtsAvailability.Available }
            } ?: savedVoiceId?.takeIf { id ->
                visible.any { it.id == id && availability[id] == TtsAvailability.Available }
            } ?: visible.firstOrNull { availability[it.id] == TtsAvailability.Available }?.id
            state.copy(
                ttsInitFailed = false,
                ttsVoices = visible,
                ttsAvailability = availability,
                ttsSelectedVoiceId = selected,
                ttsErrorMessage = if (visible.isEmpty()) {
                    "No voices are available on this device."
                } else {
                    state.ttsErrorMessage
                }
            )
        }
    }
}

fun EditorViewModel.generateTtsVoiceover(text: String) {
    if (_state.value.ttsGenerating) return

    when (val validation = TtsTextValidator.validate(text)) {
        is TtsTextValidator.Result.Invalid -> {
            _state.update {
                it.copy(
                    ttsErrorMessage = when (validation.reason) {
                        TtsTextValidator.InvalidReason.Empty -> "Enter some text first."
                        TtsTextValidator.InvalidReason.TooLong ->
                            "Keep it to ${TtsTextValidator.MAX_TEXT_LENGTH} characters or less."
                    }
                )
            }
            return
        }
        is TtsTextValidator.Result.Valid -> Unit
    }

    val ctx = context
    val project = _state.value.project
    if (ctx == null || project == null) {
        _state.update { it.copy(ttsErrorMessage = "Text-to-speech is unavailable right now.") }
        return
    }
    // Validate against the availability map directly, and drop a stale
    // voice id that is no longer in the current voice list (fall back
    // to the engine default voice instead of synthesizing with it).
    val selectedVoiceId = _state.value.ttsSelectedVoiceId?.takeIf { id ->
        _state.value.ttsVoices.any { it.id == id }
    }
    if (selectedVoiceId != null &&
        _state.value.ttsAvailability[selectedVoiceId] == TtsAvailability.MissingData
    ) {
        _state.update {
            it.copy(ttsErrorMessage = "Voice data for this language isn't installed. Install voice data, then try again.")
        }
        return
    }

    val trimmed = text.trim()
    val dir = TtsOutputFiles.directory(ctx.filesDir, project.id)
    val destination = TtsOutputFiles.newFile(
        dir,
        System.currentTimeMillis(),
        UUID.randomUUID().toString().take(8)
    )
    val synthesizer = requireTtsSynthesizer()
    val coordinator = TtsSynthesisCoordinator(synthesizer, MediaMetadataDurationProber())

    _state.update { it.copy(ttsGenerating = true, ttsErrorMessage = null) }
    ttsGenerationJob = viewModelScope.launch {
        try {
        val outcome = withTimeoutOrNull(GENERATION_TIMEOUT_MS) {
            coordinator.generate(trimmed, selectedVoiceId, destination)
        }
        if (outcome == null) {
            // Timed out: stop the engine and drop the partial file.
            synthesizer.stop()
            destination.delete()
        }
        _state.update { it.copy(ttsGenerating = false) }
        when (outcome) {
            is TtsGenerationOutcome.Success -> {
                addAudioTrack(
                    name = trimmed.take(40),
                    uri = outcome.file.absolutePath,
                    kind = AudioTrack.Kind.SFX,
                    sourceDurationMs = outcome.durationMs
                )
                _state.update { it.copy(ttsPanelOpen = false, ttsErrorMessage = null) }
            }
            is TtsGenerationOutcome.InvalidText -> {
                _state.update { it.copy(ttsErrorMessage = "Enter some text first.") }
            }
            TtsGenerationOutcome.EngineUnavailable -> {
                _state.update {
                    it.copy(
                        ttsInitFailed = true,
                        ttsErrorMessage = "No text-to-speech engine is available on this device."
                    )
                }
            }
            is TtsGenerationOutcome.SynthesisFailed -> {
                _state.update {
                    it.copy(ttsErrorMessage = "Couldn't generate the voiceover. Please try again.")
                }
            }
            TtsGenerationOutcome.InvalidOutput -> {
                _state.update {
                    it.copy(ttsErrorMessage = "The generated audio was invalid. Please try again.")
                }
            }
            TtsGenerationOutcome.Cancelled, null -> {
                _state.update {
                    it.copy(ttsErrorMessage = if (outcome == null) {
                        "Generation timed out. Please try again."
                    } else {
                        it.ttsErrorMessage
                    })
                }
            }
        }
        } finally {
            _state.update { it.copy(ttsGenerating = false) }
            ttsGenerationJob = null
        }
    }
}

private const val GENERATION_TIMEOUT_MS = 90_000L

private const val VOICE_PREVIEW_SAMPLE_TEXT = "Welcome to ApexStudio. This is a live preview of this narrator voice."
private const val VOICE_PREVIEW_TIMEOUT_MS = 20_000L

/** Stops any in-flight live TTS voice demo and releases its MediaPlayer and temp file. */
fun EditorViewModel.stopTtsVoicePreview() {
    ttsPreviewJob?.cancel()
    ttsPreviewJob = null
    val player = ttsPreviewPlayer
    ttsPreviewPlayer = null
    if (player != null) {
        runCatching { if (player.isPlaying) player.stop() }
        runCatching { player.release() }
    }
    ttsPreviewFile?.let { f -> runCatching { f.delete() } }
    ttsPreviewFile = null
    _state.update { it.copy(ttsPreviewingVoiceId = null) }
}

/**
 * Selects [voiceId] and plays a real live spoken sample synthesized through
 * the device TTS engine (no fake beep or pre-recorded clip).
 */
fun EditorViewModel.previewTtsVoice(voiceId: String, sampleText: String = VOICE_PREVIEW_SAMPLE_TEXT) {
    selectTtsVoice(voiceId)
    val ctx = context
    if (ctx == null) {
        _state.update { it.copy(ttsPreviewingVoiceId = null, ttsPreviewError = "Voice preview unavailable right now.") }
        return
    }
    if (_state.value.ttsAvailability[voiceId] == TtsAvailability.MissingData) {
        _state.update {
            it.copy(
                ttsPreviewingVoiceId = null,
                ttsPreviewError = "Voice data for this voice is not installed on this device."
            )
        }
        return
    }
    stopTtsVoicePreview()
    _state.update { it.copy(ttsPreviewingVoiceId = voiceId, ttsPreviewError = null) }
    val previewDir = java.io.File(ctx.cacheDir, "tts_preview").apply { mkdirs() }
    val destination = java.io.File(previewDir, "demo_${UUID.randomUUID().toString().take(8)}.wav")
    ttsPreviewFile = destination
    val synthesizer = requireTtsSynthesizer()
    val coordinator = TtsSynthesisCoordinator(synthesizer, MediaMetadataDurationProber())
    ttsPreviewJob = viewModelScope.launch {
        try {
            val outcome = withTimeoutOrNull(VOICE_PREVIEW_TIMEOUT_MS) {
                coordinator.generate(sampleText, voiceId, destination)
            }
            if (outcome == null) {
                synthesizer.stop()
                destination.delete()
                _state.update {
                    it.copy(ttsPreviewingVoiceId = null, ttsPreviewError = "Voice preview timed out.")
                }
                return@launch
            }
            when (outcome) {
                is TtsGenerationOutcome.Success -> {
                    val mp = android.media.MediaPlayer()
                    ttsPreviewPlayer = mp
                    try {
                        mp.setDataSource(outcome.file.absolutePath)
                        mp.setOnCompletionListener { player ->
                            runCatching { player.release() }
                            if (ttsPreviewPlayer === player) ttsPreviewPlayer = null
                            runCatching { outcome.file.delete() }
                            if (ttsPreviewFile === outcome.file) ttsPreviewFile = null
                            _state.update { st ->
                                if (st.ttsPreviewingVoiceId == voiceId) st.copy(ttsPreviewingVoiceId = null) else st
                            }
                        }
                        mp.setOnErrorListener { player, _, _ ->
                            runCatching { player.release() }
                            if (ttsPreviewPlayer === player) ttsPreviewPlayer = null
                            runCatching { outcome.file.delete() }
                            if (ttsPreviewFile === outcome.file) ttsPreviewFile = null
                            _state.update {
                                it.copy(
                                    ttsPreviewingVoiceId = null,
                                    ttsPreviewError = "Could not play the voice sample on this device."
                                )
                            }
                            true
                        }
                        mp.prepare()
                        mp.start()
                    } catch (t: Throwable) {
                        runCatching { mp.release() }
                        if (ttsPreviewPlayer === mp) ttsPreviewPlayer = null
                        runCatching { outcome.file.delete() }
                        _state.update {
                            it.copy(
                                ttsPreviewingVoiceId = null,
                                ttsPreviewError = "Could not play demo: ${t.message ?: "audio error"}."
                            )
                        }
                    }
                }
                TtsGenerationOutcome.EngineUnavailable -> {
                    _state.update {
                        it.copy(
                            ttsInitFailed = true,
                            ttsPreviewingVoiceId = null,
                            ttsPreviewError = "No on-device TTS engine available."
                        )
                    }
                }
                is TtsGenerationOutcome.SynthesisFailed -> {
                    _state.update {
                        it.copy(
                            ttsPreviewingVoiceId = null,
                            ttsPreviewError = "Voice demo failed: ${outcome.reason}"
                        )
                    }
                }
                TtsGenerationOutcome.InvalidOutput,
                is TtsGenerationOutcome.InvalidText,
                TtsGenerationOutcome.Cancelled -> {
                    _state.update {
                        it.copy(
                            ttsPreviewingVoiceId = null,
                            ttsPreviewError = "Could not generate a sample for this voice."
                        )
                    }
                }
            }
        } catch (c: kotlinx.coroutines.CancellationException) {
            runCatching { destination.delete() }
            throw c
        }
    }
}
