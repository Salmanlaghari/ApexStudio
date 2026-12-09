package com.apexstudio.app.data.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

/**
 * [TtsSynthesizer] backed by the device's stock TextToSpeech engine.
 * Owned by EditorViewModel (created lazily, shut down in onCleared());
 * the panel never touches the engine directly. Stock installed voices
 * only: network-required voices are filtered out of [listVoices].
 */
class AndroidTtsSynthesizer(context: Context?) : TtsSynthesizer {

    private val appContext: Context? = context?.applicationContext
    private val lock = Any()

    @Volatile private var tts: TextToSpeech? = null
    @Volatile private var initDeferred: CompletableDeferred<TtsInitResult>? = null
    @Volatile private var ready: Boolean = false
    @Volatile private var shutDown: Boolean = false

    private val pending = ConcurrentHashMap<String, (TtsSynthesisResult) -> Unit>()

    override suspend fun initialize(): TtsInitResult {
        if (shutDown) return TtsInitResult.EngineUnavailable
        if (ready) return TtsInitResult.Ready
        val ctx = appContext ?: return TtsInitResult.EngineUnavailable

        val deferred = synchronized(lock) {
            if (ready) return TtsInitResult.Ready
            initDeferred ?: CompletableDeferred<TtsInitResult>().also { created ->
                initDeferred = created
                try {
                    val engine = TextToSpeech(ctx) { status ->
                        val result = if (status == TextToSpeech.SUCCESS) {
                            ready = true
                            TtsInitResult.Ready
                        } else {
                            TtsInitResult.EngineUnavailable
                        }
                        created.complete(result)
                    }
                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) = Unit
                        override fun onDone(utteranceId: String?) {
                            val id = utteranceId ?: return
                            pending.remove(id)?.invoke(
                                TtsSynthesisResult.Success(File(""))
                            )
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            onError(utteranceId, TextToSpeech.ERROR)
                        }

                        override fun onError(utteranceId: String?, errorCode: Int) {
                            val id = utteranceId ?: return
                            pending.remove(id)?.invoke(
                                TtsSynthesisResult.Failed("engine error $errorCode")
                            )
                        }
                    })
                    tts = engine
                } catch (e: Exception) {
                    created.complete(TtsInitResult.InitFailed)
                }
            }
        }
        // A broken engine may never fire OnInitListener; never hang.
        return withTimeoutOrNull(INIT_TIMEOUT_MS) { deferred.await() }
            ?: TtsInitResult.InitFailed
    }

    override suspend fun listVoices(): List<TtsVoice> {
        val engine = tts
        if (!ready || engine == null) return emptyList()
        val voices = try {
            engine.voices?.mapNotNull { voice ->
                if (voice.isNetworkConnectionRequired) return@mapNotNull null
                TtsVoice(
                    id = voice.name,
                    locale = voice.locale,
                    displayName = voice.locale.getDisplayName(voice.locale),
                    isNetworkRequired = false,
                    quality = voice.quality
                )
            }
        } catch (e: Exception) {
            null
        }
        if (!voices.isNullOrEmpty()) {
            return voices.sortedWith(
                compareBy<TtsVoice> { it.displayName }.thenByDescending { it.quality }
            )
        }
        // Some OEM engines populate availableLanguages before voices.
        return try {
            engine.availableLanguages.orEmpty()
                .map { locale ->
                    TtsVoice(
                        id = "locale:${locale.toLanguageTag()}",
                        locale = locale,
                        displayName = locale.getDisplayName(locale)
                    )
                }
                .sortedBy { it.displayName }
        } catch (e: Exception) {
            emptyList()
        }
    }

    override fun availabilityFor(locale: Locale): TtsAvailability {
        val engine = tts
        if (!ready || engine == null) return TtsAvailability.Unknown
        return try {
            TtsAvailabilityMapper.map(engine.isLanguageAvailable(locale))
        } catch (e: Exception) {
            TtsAvailability.Unknown
        }
    }

    override suspend fun synthesize(
        text: String,
        voiceId: String?,
        destination: File
    ): TtsSynthesisResult {
        val engine = tts
        if (!ready || engine == null || shutDown) {
            return TtsSynthesisResult.Failed("engine not ready")
        }
        destination.parentFile?.mkdirs()
        if (destination.exists()) destination.delete()

        // Resolve the chosen voice; fall back to the engine default
        // rather than failing the whole generation.
        try {
            val allVoices = engine.voices.orEmpty()
            val chosen = when {
                voiceId == null -> null
                voiceId.startsWith("locale:") ->
                    allVoices.firstOrNull {
                        it.locale.toLanguageTag() == voiceId.removePrefix("locale:")
                    }
                else -> allVoices.firstOrNull { it.name == voiceId }
            }
            if (chosen != null) {
                if (engine.setVoice(chosen) == TextToSpeech.ERROR) {
                    engine.language = chosen.locale
                }
            }
        } catch (e: Exception) {
            // Voice resolution is best-effort; default voice still works.
        }

        val utteranceId = "apex_tts_${UUID.randomUUID()}"
        return suspendCancellableCoroutine { cont ->
            pending[utteranceId] = { result ->
                // Replace the placeholder file carried by onDone with the
                // real destination the caller asked for.
                val mapped = if (result is TtsSynthesisResult.Success) {
                    TtsSynthesisResult.Success(destination)
                } else {
                    result
                }
                if (cont.isActive) cont.resume(mapped)
            }
            cont.invokeOnCancellation {
                pending.remove(utteranceId)
                try {
                    engine.stop()
                } catch (e: Exception) {
                    // Engine may already be gone; cancellation still stands.
                }
            }
            val queued = try {
                engine.synthesizeToFile(text, null, destination, utteranceId)
            } catch (e: Exception) {
                TextToSpeech.ERROR
            }
            if (queued != TextToSpeech.SUCCESS) {
                pending.remove(utteranceId)
                if (cont.isActive) {
                    cont.resume(TtsSynthesisResult.Failed("synthesizeToFile rejected"))
                }
            }
        }
    }

    override fun stop() {
        try {
            tts?.stop()
        } catch (e: Exception) {
            // Ignore: stopping a dead engine is a no-op.
        }
    }

    override fun shutdown() {
        synchronized(lock) {
            if (shutDown) return
            shutDown = true
            ready = false
            pending.clear()
            try {
                tts?.stop()
                tts?.shutdown()
            } catch (e: Exception) {
                // Ignore: shutdown must never crash onCleared().
            }
            tts = null
        }
    }

    private companion object {
        const val INIT_TIMEOUT_MS = 10_000L
    }
}
