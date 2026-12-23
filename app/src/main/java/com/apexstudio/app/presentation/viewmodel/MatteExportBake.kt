package com.apexstudio.app.presentation.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.segmentation.MatteClipBaker
import com.apexstudio.app.data.segmentation.MediaPipeMatteProvider
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.sanitized
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Matte export bake orchestration (PR-B), shared by the
 * selected-clip and whole-project export routes so they cannot
 * diverge. Mirrors the photo-export pattern in
 * [startPhotoExport]: prepare temp files in a coroutine, hand them
 * to the engine, await the terminal state, delete the temps in
 * `finally`. Run-token guarded like the photo export.
 */

/**
 * Bakes every clip in [clips] sequentially through ONE shared
 * [MediaPipeMatteProvider] (created here, closed here — the baker
 * never closes a provider it does not own). Sequential baking keeps
 * a single set of codec instances and frame buffers alive at a time.
 *
 * Returns clipId → baked file. On any failure the files baked so
 * far are deleted and the exception rethrown; the caller owns the
 * returned files and must delete them after the export terminates.
 */
internal class MatteExportCoordinator(context: Context) {

    private val appContext = context.applicationContext

    suspend fun bakeAll(
        clips: List<MediaClip>,
        onProgress: (Float) -> Unit = {}
    ): Map<String, File> {
        val provider = try {
            MediaPipeMatteProvider.create(appContext)
        } catch (e: Exception) {
            throw IllegalStateException(
                "Background removal could not be prepared for export. Nothing was exported.", e
            )
        }
        val dir = File(appContext.cacheDir, "matte_bake").apply { mkdirs() }
        val baked = LinkedHashMap<String, File>()
        try {
            val totalMs = clips.sumOf { it.durationMs.coerceAtLeast(1L) }.coerceAtLeast(1L)
            var doneMs = 0L
            for (clip in clips) {
                val safeId = clip.id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }
                    .take(24)
                    .ifBlank { "clip" }
                // createTempFile leaves an empty placeholder; the
                // baker publishes onto a non-existent path, so the
                // placeholder must go first.
                val out = File.createTempFile("matte_${safeId}_", ".mp4", dir)
                out.delete()
                try {
                    MatteClipBaker.bake(
                        appContext, clip.uri, provider, out,
                        onProgress = { fraction ->
                            onProgress(((doneMs + fraction * clip.durationMs) / totalMs).coerceIn(0f, 1f))
                        },
                        // PR-C: the clip's edge controls bake with the
                        // same values the preview shows.
                        settings = clip.backgroundRemoval.sanitized(),
                        bodyEffect = clip.bodyEffect.sanitized()
                    )
                } catch (e: Exception) {
                    out.delete()
                    throw e
                }
                baked[clip.id] = out
                doneMs += clip.durationMs
            }
            onProgress(1f)
            return baked
        } catch (e: Exception) {
            baked.values.forEach { try { it.delete() } catch (_: Exception) {} }
            throw e
        } finally {
            provider.close()
        }
    }
}

/** User-facing message for a bake failure; bake exceptions already carry readable text. */
internal fun matteBakeErrorMessage(e: Exception): String =
    e.message ?: "Background removal could not be prepared for export. Nothing was exported."

/**
 * Awaits the engine's next terminal state after a start call,
 * ignoring the state that predates it (same subtlety as the photo
 * export). Throws on a 30-minute timeout after cancelling the
 * engine, so a stuck export cannot leak the temp files.
 */
private suspend fun awaitMatteEngineTerminal(
    engine: ExportEngine,
    previous: ExportEngine.ExportProgressState
) {
    val completed = withTimeoutOrNull(30L * 60L * 1000L) {
        engine.exportState.first { current -> current !== previous && !current.isExporting }
        true
    }
    if (completed == null) {
        Log.w("MatteExportBake", "Export timed out after 30 min; cancelling")
        withContext(Dispatchers.Main.immediate) { engine.cancelExport() }
        throw IllegalStateException("Export timed out")
    }
}

/**
 * Selected-clip route: bake [clip], then run the normal single-item
 * export on the baked file with the caller's already-built [config]
 * (trim/speed/effects in the config apply to the baked file exactly
 * as they would have to the original — the bake preserves duration
 * and timestamps). The caller has already set the exporting state.
 */
@androidx.media3.common.util.UnstableApi
fun EditorViewModel.startMatteBakedSelectedExport(
    clip: MediaClip,
    config: ExportEngine.ExportConfig
) {
    val engine = exportEngine ?: run {
        _export.update { it.copy(isExporting = false, error = "Export engine is not ready.", outputUri = null) }
        return
    }
    val ctx = context ?: run {
        _export.update {
            it.copy(isExporting = false, error = "Export is unavailable without an application context.", outputUri = null)
        }
        return
    }
    val run = Any()
    matteExportRun = run
    matteExportJob = viewModelScope.launch {
        var bakedFile: File? = null
        try {
            val baked = MatteExportCoordinator(ctx).bakeAll(listOf(clip)) { fraction ->
                if (matteExportRun === run) {
                    _export.update {
                        it.copy(progress = fraction * BAKE_PROGRESS_WEIGHT, stage = ExportProgressStage.PREPARING)
                    }
                }
            }
            bakedFile = baked[clip.id]
            val previousEngineState = engine.exportState.value
            withContext(Dispatchers.Main.immediate) {
                coroutineContext.ensureActive()
                if (matteExportRun !== run) throw CancellationException("Matte export superseded")
                engine.startExport(Uri.fromFile(bakedFile).toString(), config)
            }
            awaitMatteEngineTerminal(engine, previousEngineState)
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (matteExportRun === run) engine.cancelExport()
            }
            throw cancelled
        } catch (e: Exception) {
            Log.e("MatteExportBake", "Selected-clip matte export failed", e)
            if (matteExportRun === run) {
                _export.update { it.copy(isExporting = false, error = matteBakeErrorMessage(e)) }
            }
        } finally {
            try { bakedFile?.delete() } catch (_: Exception) {}
            if (matteExportRun === run) {
                matteExportRun = null
                matteExportJob = null
            }
        }
    }
}

/**
 * Whole-project route: bake [bakeClips], substitute their URIs in
 * [clips], then run the normal project export. The caller has
 * already set the exporting state.
 */
@androidx.media3.common.util.UnstableApi
fun EditorViewModel.startMatteBakedProjectExport(
    clips: List<MediaClip>,
    bakeClips: List<MediaClip>,
    config: ExportEngine.ExportConfig,
    outputFileName: String = "apex_studio_project_${System.currentTimeMillis()}.mp4"
) {
    val engine = exportEngine ?: run {
        _export.update { it.copy(isExporting = false, error = "Export engine is not ready.", outputUri = null) }
        return
    }
    val ctx = context ?: run {
        _export.update {
            it.copy(isExporting = false, error = "Export is unavailable without an application context.", outputUri = null)
        }
        return
    }
    val run = Any()
    matteExportRun = run
    matteExportJob = viewModelScope.launch {
        var bakedFiles: Map<String, File> = emptyMap()
        try {
            bakedFiles = MatteExportCoordinator(ctx).bakeAll(bakeClips) { fraction ->
                if (matteExportRun === run) {
                    _export.update {
                        it.copy(progress = fraction * BAKE_PROGRESS_WEIGHT, stage = ExportProgressStage.PREPARING)
                    }
                }
            }
            val substituted = clips.map { clip ->
                bakedFiles[clip.id]?.let { clip.copy(uri = Uri.fromFile(it).toString()) } ?: clip
            }
            val previousEngineState = engine.exportState.value
            withContext(Dispatchers.Main.immediate) {
                coroutineContext.ensureActive()
                if (matteExportRun !== run) throw CancellationException("Matte export superseded")
                engine.startProjectExport(substituted, config, outputFileName)
            }
            awaitMatteEngineTerminal(engine, previousEngineState)
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (matteExportRun === run) engine.cancelExport()
            }
            throw cancelled
        } catch (e: Exception) {
            Log.e("MatteExportBake", "Project matte export failed", e)
            if (matteExportRun === run) {
                _export.update { it.copy(isExporting = false, error = matteBakeErrorMessage(e)) }
            }
        } finally {
            bakedFiles.values.forEach { try { it.delete() } catch (_: Exception) {} }
            if (matteExportRun === run) {
                matteExportRun = null
                matteExportJob = null
            }
        }
    }
}

/** Bake progress occupies the first slice of the bar; the engine render then reports its own progress. */
private const val BAKE_PROGRESS_WEIGHT = 0.25f
