package com.apexstudio.app.presentation.viewmodel

import android.net.Uri
import android.util.Log
import androidx.lifecycle.viewModelScope
import com.apexstudio.app.data.export.ExportEngine
import com.apexstudio.app.data.export.ExportProgressStage
import com.apexstudio.app.data.video.HdVideoMode
import com.apexstudio.app.data.video.HdVideoPlanner
import com.apexstudio.app.data.video.VideoUpscaleEngine
import com.apexstudio.app.domain.model.MediaClip
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * "HD Video" export orchestration (export-sheet toggle). Mirrors the matte bake in
 * MatteExportBake.kt: when the selected source is inside the ESPCN envelope it is first
 * rendered by [VideoUpscaleEngine] to a temp file, then the caller's already-built
 * [ExportEngine.ExportConfig] — carrying the colour-lift effect id and a resolution
 * capped at 1080p — runs on that file exactly as it would on the original (the engine
 * preserves duration and timestamps, so trim/speed/effects in the config still apply).
 * Sources outside the envelope skip the bake and export with the colour lift only; the
 * reason is published in `hdVideoNote` before the export starts. The caller has already
 * set the exporting state. Run-token guarded like the photo/matte exports.
 */
@androidx.media3.common.util.UnstableApi
fun EditorViewModel.startHdVideoExport(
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
    hdVideoExportRun = run
    hdVideoExportJob = viewModelScope.launch {
        var upscaledFile: File? = null
        try {
            val plan = HdVideoPlanner.planFor(HdVideoPlanner.probe(ctx, clip.uri))
            if (hdVideoExportRun === run) _hdVideoNote.value = plan.note
            val inputUri = when (plan.mode) {
                HdVideoMode.COLOR_ONLY -> clip.uri
                HdVideoMode.UPSCALE_AND_COLOR -> {
                    val dir = File(ctx.cacheDir, "hd_video").apply { mkdirs() }
                    // The upscale engine refuses to overwrite, so the target must not exist yet.
                    val target = File(dir, "hd_${UUID.randomUUID()}.mp4")
                    val rendered = VideoUpscaleEngine.process(
                        context = ctx,
                        sourceUri = clip.uri,
                        outputFile = target,
                        onProgress = { progress ->
                            if (hdVideoExportRun === run) {
                                _export.update {
                                    it.copy(
                                        isExporting = true,
                                        progress = progress * HD_BAKE_PROGRESS_WEIGHT,
                                        stage = ExportProgressStage.PREPARING
                                    )
                                }
                            }
                        },
                        allowPublish = { hdVideoExportRun === run }
                    )
                    upscaledFile = rendered
                    Uri.fromFile(rendered).toString()
                }
            }
            val previousEngineState = engine.exportState.value
            withContext(Dispatchers.Main.immediate) {
                coroutineContext.ensureActive()
                if (hdVideoExportRun !== run) throw CancellationException("HD Video export superseded")
                engine.startExport(inputUri, config)
            }
            awaitHdEngineTerminal(engine, previousEngineState)
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.Main.immediate) {
                if (hdVideoExportRun === run) engine.cancelExport()
            }
            throw cancelled
        } catch (failure: Exception) {
            Log.e("HdVideoExport", "HD Video export failed", failure)
            if (hdVideoExportRun === run) {
                _export.update {
                    it.copy(isExporting = false, error = videoUpscaleFailureMessage(failure), outputUri = null)
                }
            }
        } finally {
            try { upscaledFile?.delete() } catch (_: Exception) { }
            if (hdVideoExportRun === run) {
                hdVideoExportRun = null
                hdVideoExportJob = null
            }
        }
    }
}

/** Same terminal-state wait as the matte/photo bakes: ignore the state predating this start; 30-min cap. */
private suspend fun awaitHdEngineTerminal(
    engine: ExportEngine,
    previous: ExportEngine.ExportProgressState
) {
    val completed = withTimeoutOrNull(30L * 60L * 1000L) {
        engine.exportState.first { current -> current !== previous && !current.isExporting }
        true
    }
    if (completed == null) {
        Log.w("HdVideoExport", "Export timed out after 30 min; cancelling")
        withContext(Dispatchers.Main.immediate) { engine.cancelExport() }
        throw IllegalStateException("Export timed out")
    }
}

/** The on-device upscale occupies the first slice of the bar; the engine render then reports its own progress. */
private const val HD_BAKE_PROGRESS_WEIGHT = 0.4f
