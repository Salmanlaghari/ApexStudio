package com.apexstudio.app.presentation.viewmodel

import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.captions.CaptionTranslationDownloadException
import com.apexstudio.app.data.captions.CaptionTranslationPlanner
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.TextOverlay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.coroutineContext

/**
 * Caption translation controller: on-device ML Kit Translate.
 *
 * Flow: the caption lane exists -> user picks source + target language ->
 * taps "Translate captions" -> if the language pack isn't on the device,
 * the UI shows a download confirmation (~30-50MB, device storage) and
 * NOTHING downloads until the user confirms -> translation runs as a
 * cancellable background job with per-segment progress -> successful
 * segments land on a NEW caption lane (`presetId == "caption_translated"`)
 * reusing the original segment timings; the original lane is untouched.
 * Partial failure keeps the successful segments and reports the rest.
 *
 * Guards mirror [EditorCaptionController]: a request id prevents stale
 * jobs from publishing, and a source snapshot re-verified at apply time
 * prevents a late result from overwriting captions that changed mid-job.
 */
data class CaptionTranslateUiState(
    val phase: CaptionTranslatePhase = CaptionTranslatePhase.IDLE,
    val progress01: Float = 0f,
    val message: String = "",
    /** Source selector value: a language code or "auto". */
    val sourceLanguage: String = CaptionTranslationPlanner.SOURCE_AUTO,
    val targetLanguage: String = "ur",
    val segmentsAdded: Int = 0,
    val segmentsFailed: Int = 0,
    val requestId: String? = null,
    // Pending-job bookkeeping, set when a translate tap is accepted and
    // consumed by the download-confirmation step.
    val pendingClipId: String? = null,
    val pendingSource: String? = null,
    val sourceAssumed: Boolean = false
)

enum class CaptionTranslatePhase {
    IDLE, NEEDS_DOWNLOAD_CONFIRM, DOWNLOADING, TRANSLATING, DONE, FAILED
}

private fun EditorViewModel.updateTranslateRequest(
    id: String,
    transform: (CaptionTranslateUiState) -> CaptionTranslateUiState
) {
    _captionTranslateUi.update { if (it.requestId == id) transform(it) else it }
}

fun EditorViewModel.setCaptionTranslateSource(code: String) {
    if (_captionTranslateUi.value.phase == CaptionTranslatePhase.DOWNLOADING ||
        _captionTranslateUi.value.phase == CaptionTranslatePhase.TRANSLATING
    ) return
    captionTranslateJob?.cancel()
    captionTranslateJob = null
    _captionTranslateUi.update {
        it.copy(
            sourceLanguage = code, phase = CaptionTranslatePhase.IDLE,
            progress01 = 0f, message = "", requestId = null, pendingClipId = null,
            pendingSource = null, sourceAssumed = false
        )
    }
}

fun EditorViewModel.setCaptionTranslateTarget(code: String) {
    if (_captionTranslateUi.value.phase == CaptionTranslatePhase.DOWNLOADING ||
        _captionTranslateUi.value.phase == CaptionTranslatePhase.TRANSLATING
    ) return
    captionTranslateJob?.cancel()
    captionTranslateJob = null
    _captionTranslateUi.update {
        it.copy(
            targetLanguage = code, phase = CaptionTranslatePhase.IDLE,
            progress01 = 0f, message = "", requestId = null, pendingClipId = null,
            pendingSource = null, sourceAssumed = false
        )
    }
}

fun EditorViewModel.cancelCaptionTranslation() {
    captionTranslateJob?.cancel()
    captionTranslateJob = null
    _captionTranslateUi.update {
        it.copy(
            phase = CaptionTranslatePhase.IDLE, progress01 = 0f,
            message = "Translation cancelled", requestId = null,
            pendingClipId = null, pendingSource = null
        )
    }
}

/**
 * Snapshot of the caption source: clip identity + timing fields + the
 * exact original-lane overlays the translation is derived from.
 */
internal data class CaptionTranslateSnapshot(val projectId: String, val clip: MediaClip) {
    fun matches(projectId: String, current: MediaClip): Boolean =
        this.projectId == projectId &&
            clip.id == current.id && clip.uri == current.uri && clip.type == current.type &&
            clip.durationMs == current.durationMs &&
            clip.trimStartMs == current.trimStartMs && clip.trimEndMs == current.trimEndMs &&
            clip.textOverlays.filter { it.presetId == CaptionTranslationPlanner.ORIGINAL_PRESET_ID } ==
            current.textOverlays.filter { it.presetId == CaptionTranslationPlanner.ORIGINAL_PRESET_ID }
}

/**
 * Entry point for the Translate button. Decides — via the pure planner —
 * whether translation can start now, needs a download confirmation, or
 * must stop with a message. Never starts a download itself.
 */
fun EditorViewModel.requestCaptionTranslation(clipId: String) {
    val phase = _captionTranslateUi.value.phase
    if (phase == CaptionTranslatePhase.DOWNLOADING ||
        phase == CaptionTranslatePhase.TRANSLATING
    ) return
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: run {
        _captionTranslateUi.update {
            it.copy(phase = CaptionTranslatePhase.FAILED, message = "Clip not found")
        }
        return
    }
    if (clip.textOverlays.none { it.presetId == CaptionTranslationPlanner.ORIGINAL_PRESET_ID }) {
        _captionTranslateUi.update {
            it.copy(
                phase = CaptionTranslatePhase.FAILED,
                message = "Generate captions first, then translate them."
            )
        }
        return
    }
    val ui = _captionTranslateUi.value
    val target = ui.targetLanguage
    val source = when (val decision = CaptionTranslationPlanner.resolveSource(ui.sourceLanguage)) {
        is CaptionTranslationPlanner.SourceDecision.Resolved -> decision.code
        CaptionTranslationPlanner.SourceDecision.Unsupported -> {
            _captionTranslateUi.update {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED,
                    message = "That caption language can't be translated on-device. " +
                        "Pick the caption language manually and try again."
                )
            }
            return
        }
    }
    val sourceAssumed = ui.sourceLanguage == CaptionTranslationPlanner.SOURCE_AUTO
    val targetName = CaptionTranslationPlanner.nameFor(target) ?: target

    when (CaptionTranslationPlanner.plan(source, target, alreadyDownloaded = true)) {
        CaptionTranslationPlanner.PlanDecision.SAME_LANGUAGE -> {
            _captionTranslateUi.update {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED,
                    message = "Captions are already in $targetName. Pick a different target language."
                )
            }
            return
        }
        CaptionTranslationPlanner.PlanDecision.UNSUPPORTED_TARGET -> {
            _captionTranslateUi.update {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED,
                    message = "$targetName isn't available for on-device translation."
                )
            }
            return
        }
        else -> Unit // downloaded-ness is checked inside the job below
    }

    captionTranslateJob?.cancel()
    val request = UUID.randomUUID().toString()
    val snapshot = CaptionTranslateSnapshot(project.id, clip)
    _captionTranslateUi.update {
        it.copy(
            phase = CaptionTranslatePhase.TRANSLATING, progress01 = 0f,
            message = "Checking language pack…", segmentsAdded = 0, segmentsFailed = 0,
            requestId = request, pendingClipId = clipId, pendingSource = source,
            sourceAssumed = sourceAssumed
        )
    }
    val engine = captionTranslateEngineFactory()
    captionTranslateJob = viewModelScope.launch {
        try {
            val downloaded = engine.isModelDownloaded(source, target)
            ensureActive()
            if (_captionTranslateUi.value.requestId != request) return@launch
            if (!downloaded) {
                // Stop and let the UI ask. The job ends here; the pack
                // downloads only via confirmCaptionTranslationDownload().
                updateTranslateRequest(request) {
                    it.copy(
                        phase = CaptionTranslatePhase.NEEDS_DOWNLOAD_CONFIRM,
                        progress01 = 0f,
                        message = "The $targetName language pack (~30–50MB, one-time) " +
                            "isn't on this device yet. Download it to translate?"
                    )
                }
                return@launch
            }
            runTranslation(request, snapshot, source, target, engine)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CaptionTranslate", "Language-pack check failed", e)
            updateTranslateRequest(request) {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED,
                    message = "Couldn't check the language pack on this device. Try again."
                )
            }
        } finally {
            withContext(NonCancellable) { engine.close() }
        }
    }
}

/** Called only from the download-confirmation card's Confirm button. */
fun EditorViewModel.confirmCaptionTranslationDownload() {
    val ui = _captionTranslateUi.value
    if (ui.phase != CaptionTranslatePhase.NEEDS_DOWNLOAD_CONFIRM) return
    val clipId = ui.pendingClipId ?: return
    val source = ui.pendingSource ?: return
    val target = ui.targetLanguage
    val project = _state.value.project ?: return
    val clip = project.clips.firstOrNull { it.id == clipId } ?: run {
        _captionTranslateUi.update {
            it.copy(phase = CaptionTranslatePhase.FAILED, message = "Clip not found")
        }
        return
    }
    val snapshot = CaptionTranslateSnapshot(project.id, clip)
    val request = ui.requestId ?: return
    updateTranslateRequest(request) {
        it.copy(phase = CaptionTranslatePhase.DOWNLOADING, progress01 = 0f, message = "Downloading language pack…")
    }
    val engine = captionTranslateEngineFactory()
    captionTranslateJob = viewModelScope.launch {
        try {
            engine.downloadModel(source, target)
            ensureActive()
            if (_captionTranslateUi.value.requestId != request) return@launch
            runTranslation(request, snapshot, source, target, engine)
        } catch (e: CaptionTranslationDownloadException) {
            updateTranslateRequest(request) {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED, progress01 = 0f,
                    message = e.message ?: "Couldn't download the language pack."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("CaptionTranslate", "Language-pack download failed", e)
            updateTranslateRequest(request) {
                it.copy(
                    phase = CaptionTranslatePhase.FAILED, progress01 = 0f,
                    message = "Couldn't download the language pack. Check your connection and try again."
                )
            }
        } finally {
            withContext(NonCancellable) { engine.close() }
        }
    }
}

/**
 * Translates the snapshot's caption groups segment-by-segment and applies
 * the successful ones as the clip's (single) translated lane. Runs inside
 * the caller's job; [engine] is closed by the caller's finally block.
 */
private suspend fun EditorViewModel.runTranslation(
    request: String,
    snapshot: CaptionTranslateSnapshot,
    source: String,
    target: String,
    engine: com.apexstudio.app.data.captions.CaptionTranslatorEngine
) {
    val sourceOverlays = snapshot.clip.textOverlays
        .filter { it.presetId == CaptionTranslationPlanner.ORIGINAL_PRESET_ID }
    val groups = CaptionTranslationPlanner.buildGroups(sourceOverlays)
    if (groups.isEmpty()) {
        updateTranslateRequest(request) {
            it.copy(
                phase = CaptionTranslatePhase.FAILED, progress01 = 0f,
                message = "No caption text to translate."
            )
        }
        return
    }
    updateTranslateRequest(request) {
        it.copy(
            phase = CaptionTranslatePhase.TRANSLATING, progress01 = 0f,
            message = "Translating 0/${groups.size}…"
        )
    }
    val translated = ArrayList<TextOverlay>(groups.size)
    var failed = 0
    groups.forEachIndexed { index, group ->
        coroutineContext.ensureActive()
        val text = try {
            engine.translate(source, target, group.sourceText)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        val overlay = CaptionTranslationPlanner.mapGroup(group, text, target)
        if (overlay == null) failed++ else translated += overlay
        val done = index + 1
        updateTranslateRequest(request) {
            it.copy(
                progress01 = done.toFloat() / groups.size,
                message = "Translating $done/${groups.size}…"
            )
        }
    }
    coroutineContext.ensureActive()
    if (_captionTranslateUi.value.requestId != request) return

    val targetName = CaptionTranslationPlanner.nameFor(target) ?: target
    if (translated.isEmpty()) {
        // All segments failed: keep any previous translated lane rather
        // than silently deleting it, and say so.
        updateTranslateRequest(request) {
            it.copy(
                phase = CaptionTranslatePhase.FAILED, progress01 = 0f,
                segmentsFailed = failed,
                message = "No captions could be translated. Check your connection and try again."
            )
        }
        return
    }
    val added = applyTranslatedCaptions(snapshot, translated)
    updateTranslateRequest(request) {
        when (added) {
            null -> it.copy(
                phase = CaptionTranslatePhase.FAILED, progress01 = 0f,
                message = "Captions changed while translating. Translate again; nothing was replaced."
            )
            else -> it.copy(
                phase = CaptionTranslatePhase.DONE, progress01 = 1f,
                segmentsAdded = added, segmentsFailed = failed,
                message = buildString {
                    append("Translated $added caption${if (added == 1) "" else "s"} to $targetName")
                    if (it.sourceAssumed) append(" (source assumed English — change it above if wrong)")
                    if (failed > 0) append(" · $failed couldn't be translated")
                }
            )
        }
    }
}

/**
 * Replaces the clip's translated lane with [overlays] as one undo step.
 * Returns the number applied, or null when the source snapshot no longer
 * matches (clip/captions changed mid-job — nothing is applied).
 */
internal fun EditorViewModel.applyTranslatedCaptions(
    snapshot: CaptionTranslateSnapshot,
    overlays: List<TextOverlay>
): Int? {
    val project = _state.value.project ?: return null
    val current = project.clips.firstOrNull { it.id == snapshot.clip.id } ?: return null
    if (!snapshot.matches(project.id, current)) return null
    if (overlays.isEmpty()) return 0
    pushUndo()
    updateClip(current.id) { c ->
        c.copy(
            textOverlays = c.textOverlays.filter {
                it.presetId != CaptionTranslationPlanner.TRANSLATED_PRESET_ID
            } + overlays
        )
    }
    return overlays.size
}

/** Removes the translated lane from a clip (keeps originals + manual text). */
fun EditorViewModel.clearTranslatedCaptions(clipId: String) {
    val clip = _state.value.project?.clips?.firstOrNull { it.id == clipId } ?: return
    if (clip.textOverlays.none { it.presetId == CaptionTranslationPlanner.TRANSLATED_PRESET_ID }) return
    pushUndo()
    updateClip(clipId) { c ->
        c.copy(
            textOverlays = c.textOverlays.filter {
                it.presetId != CaptionTranslationPlanner.TRANSLATED_PRESET_ID
            }
        )
    }
    _captionTranslateUi.update {
        it.copy(
            phase = CaptionTranslatePhase.IDLE, progress01 = 0f,
            message = "Translation removed", segmentsAdded = 0, segmentsFailed = 0
        )
    }
}

fun EditorViewModel.resetCaptionTranslateUi() {
    captionTranslateJob?.cancel()
    captionTranslateJob = null
    _captionTranslateUi.value = CaptionTranslateUiState()
}
