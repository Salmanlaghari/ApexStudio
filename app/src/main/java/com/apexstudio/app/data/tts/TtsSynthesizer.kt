package com.apexstudio.app.data.tts

import java.io.File
import java.util.Locale

/**
 * One installed, on-device TTS voice. Only stock device voices are ever
 * surfaced: network-required voices are filtered out by implementations,
 * and there is no voice cloning or generative synthesis anywhere.
 */
data class TtsVoice(
    /** Stable engine voice name (android.speech.tts.Voice.getName()). */
    val id: String,
    val locale: Locale,
    val displayName: String,
    val isNetworkRequired: Boolean = false,
    val quality: Int = 0
)

sealed interface TtsInitResult {
    data object Ready : TtsInitResult
    /** No usable TTS engine on the device (or it reported an init error). */
    data object EngineUnavailable : TtsInitResult
    data object InitFailed : TtsInitResult
}

/** UI-facing availability of one voice/language, mapped from engine codes. */
enum class TtsAvailability { Available, MissingData, NotSupported, Unknown }

sealed interface TtsSynthesisResult {
    data class Success(val file: File) : TtsSynthesisResult
    data class Failed(val reason: String) : TtsSynthesisResult
    data object Cancelled : TtsSynthesisResult
}

/**
 * Abstraction over the device text-to-speech engine so the validation /
 * insertion orchestration ([TtsSynthesisCoordinator]) is JVM-testable
 * with a fake. The production implementation is [AndroidTtsSynthesizer].
 */
interface TtsSynthesizer {
    /** Completes the engine's async init. Idempotent. */
    suspend fun initialize(): TtsInitResult

    /** Installed offline voices; empty until [initialize] returns Ready. */
    suspend fun listVoices(): List<TtsVoice>

    /** Availability of [locale]; Unknown when the engine is not ready. */
    fun availabilityFor(locale: Locale): TtsAvailability

    /** Renders [text] with voice [voiceId] (null = engine default) to [destination]. */
    suspend fun synthesize(text: String, voiceId: String?, destination: File): TtsSynthesisResult

    /** Cancels any in-flight utterance. */
    fun stop()

    /** Releases the engine. Idempotent; called from ViewModel.onCleared(). */
    fun shutdown()
}
