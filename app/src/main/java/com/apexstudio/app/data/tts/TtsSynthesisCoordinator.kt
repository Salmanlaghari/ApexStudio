package com.apexstudio.app.data.tts

import java.io.File

/** Outcome of one validate → synthesize → verify → probe run. */
sealed interface TtsGenerationOutcome {
    data class Success(val file: File, val durationMs: Long) : TtsGenerationOutcome
    data class InvalidText(val reason: TtsTextValidator.InvalidReason) : TtsGenerationOutcome
    data object EngineUnavailable : TtsGenerationOutcome
    data class SynthesisFailed(val reason: String) : TtsGenerationOutcome
    /** The engine claimed success but the file is missing/empty/unprobeable. */
    data object InvalidOutput : TtsGenerationOutcome
    data object Cancelled : TtsGenerationOutcome
}

/**
 * Pure orchestration over [TtsSynthesizer] + [WavDurationProber].
 * Guarantees: invalid text never reaches the engine, and a partial or
 * broken WAV is always deleted and never reported as success, so the
 * caller can never insert a silent/broken clip.
 */
class TtsSynthesisCoordinator(
    private val synthesizer: TtsSynthesizer,
    private val prober: WavDurationProber
) {
    suspend fun generate(text: String, voiceId: String?, destination: File): TtsGenerationOutcome {
        val validation = TtsTextValidator.validate(text)
        if (validation is TtsTextValidator.Result.Invalid) {
            return TtsGenerationOutcome.InvalidText(validation.reason)
        }
        val validText = (validation as TtsTextValidator.Result.Valid).text

        if (synthesizer.initialize() != TtsInitResult.Ready) {
            return TtsGenerationOutcome.EngineUnavailable
        }

        destination.parentFile?.mkdirs()
        return when (val result = synthesizer.synthesize(validText, voiceId, destination)) {
            is TtsSynthesisResult.Success -> {
                if (!destination.exists() || destination.length() <= 0L) {
                    destination.delete()
                    TtsGenerationOutcome.InvalidOutput
                } else {
                    val durationMs = prober.probe(destination)
                    if (durationMs == null || durationMs <= 0L) {
                        destination.delete()
                        TtsGenerationOutcome.InvalidOutput
                    } else {
                        TtsGenerationOutcome.Success(destination, durationMs)
                    }
                }
            }
            is TtsSynthesisResult.Failed -> {
                destination.delete()
                TtsGenerationOutcome.SynthesisFailed(result.reason)
            }
            TtsSynthesisResult.Cancelled -> {
                destination.delete()
                TtsGenerationOutcome.Cancelled
            }
        }
    }
}
