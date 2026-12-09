package com.apexstudio.app.data.captions

import com.google.android.gms.tasks.Task
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Seam for on-device caption translation. The controller depends only on
 * this interface (tests substitute a fake — ML Kit never runs on the
 * JVM). [MlKitCaptionTranslatorEngine] is the only implementation and the
 * only place ML Kit Translate is touched.
 *
 * One engine instance serves one translation job: it owns at most one
 * [Translator] client, created for a single language pair, and the owner
 * must call [close] when the job ends.
 */
interface CaptionTranslatorEngine {
    /** True when both the source and target language packs are on-device. */
    suspend fun isModelDownloaded(source: String, target: String): Boolean

    /**
     * Downloads the language pack(s) for the pair via ML Kit model
     * management. Only ever called after the user explicitly confirmed
     * the download in the UI.
     * @throws CaptionTranslationDownloadException on any failure.
     */
    suspend fun downloadModel(source: String, target: String)

    /**
     * Translates one segment. Throws on failure — the caller counts the
     * segment as failed and continues with the rest.
     */
    suspend fun translate(source: String, target: String, text: String): String

    /** Releases the underlying translator client. Safe to call twice. */
    fun close()
}

/** The language pack download failed (network, storage, Play services…). */
class CaptionTranslationDownloadException :
    Exception("Couldn't download the language pack. Check your connection and available storage, then try again.")

/** A single segment could not be translated. */
class CaptionTranslationSegmentException :
    Exception("A caption couldn't be translated.")

class MlKitCaptionTranslatorEngine : CaptionTranslatorEngine {

    private var client: Translator? = null
    private var clientPair: Pair<String, String>? = null

    private fun clientFor(source: String, target: String): Translator {
        val existing = client
        if (existing != null && clientPair == source to target) return existing
        existing?.close()
        val sourceTag = TranslateLanguage.fromLanguageTag(source)
            ?: throw CaptionTranslationSegmentException()
        val targetTag = TranslateLanguage.fromLanguageTag(target)
            ?: throw CaptionTranslationSegmentException()
        val created = Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(sourceTag)
                .setTargetLanguage(targetTag)
                .build()
        )
        client = created
        clientPair = source to target
        return created
    }

    override suspend fun isModelDownloaded(source: String, target: String): Boolean {
        val manager = RemoteModelManager.getInstance()
        val sourceReady = awaitTask(
            manager.isModelDownloaded(TranslateRemoteModel.Builder(source).build())
        )
        if (!sourceReady) return false
        return awaitTask(
            manager.isModelDownloaded(TranslateRemoteModel.Builder(target).build())
        )
    }

    override suspend fun downloadModel(source: String, target: String) {
        try {
            // Idempotent: a no-op for packs already on the device, so a
            // raced or repeated confirmation is harmless.
            awaitTask(
                clientFor(source, target)
                    .downloadModelIfNeeded(DownloadConditions.Builder().build())
            )
        } catch (e: CaptionTranslationSegmentException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw CaptionTranslationDownloadException()
        }
    }

    override suspend fun translate(source: String, target: String, text: String): String {
        try {
            return awaitTask(clientFor(source, target).translate(text))
        } catch (e: CaptionTranslationSegmentException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // MlKitException and anything else: this segment failed; the
            // caller counts it and continues with the remaining segments.
            throw CaptionTranslationSegmentException()
        }
    }

    override fun close() {
        client?.close()
        client = null
        clientPair = null
    }

    /**
     * Hand-rolled Task await, following the ArFaceEngine precedent (the
     * tree does not carry kotlinx-coroutines-play-services).
     *
     * Note on cancellation: cancelling the awaiting coroutine does NOT
     * cancel an in-flight ML Kit download — the pack may still finish
     * downloading in the background. That is benign (the next attempt
     * finds it ready), so UI copy never promises a cancelled download.
     */
    private suspend fun <T> awaitTask(task: Task<T>): T =
        suspendCancellableCoroutine { continuation ->
            task.addOnCompleteListener { completed ->
                if (continuation.isCancelled) return@addOnCompleteListener
                if (completed.isSuccessful) {
                    continuation.resume(completed.result)
                } else {
                    continuation.resumeWithException(
                        completed.exception ?: IllegalStateException("ML Kit task failed")
                    )
                }
            }
        }
}
