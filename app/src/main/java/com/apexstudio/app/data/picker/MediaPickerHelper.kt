package com.apexstudio.app.data.picker

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.OpenableColumns
import android.provider.MediaStore
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.apexstudio.app.data.crashlog.CrashMarker
import com.apexstudio.app.domain.model.ClipType
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.ProjectAspectRatio
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume

data class MediaMetadata(
    val uri: String,
    val name: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Int,
    val type: ClipType,
    val rotationDegrees: Int = 0,
    /** Monotonic timestamp when the picker returned this selection; transient import metadata only. */
    val selectionResultElapsedRealtimeMs: Long? = null
) {
    /** Display geometry for visual media; the player probe can correct video metadata later. */
    val sourceDisplayAspectRatio: Float?
        get() = if (type == ClipType.VIDEO || type == ClipType.IMAGE) {
            ProjectAspectRatio.fromDimensions(width, height, rotationDegrees)
        } else null

    /** Video-only alias retained for callers whose behavior is explicitly video-specific. */
    val sourceVideoAspectRatio: Float?
        get() = if (type == ClipType.VIDEO) sourceDisplayAspectRatio else null
}

/** Keep existing video-first project behavior; use the first still when no video was selected. */
internal fun projectAspectRatioFromMedia(media: List<MediaMetadata>): Float? =
    media.firstOrNull { it.type == ClipType.VIDEO }?.sourceVideoAspectRatio
        ?: media.firstOrNull { it.type == ClipType.IMAGE }?.sourceDisplayAspectRatio

internal fun photoRotationDegreesFromExif(orientation: Int): Int = when (orientation) {
    ExifInterface.ORIENTATION_ROTATE_90, ExifInterface.ORIENTATION_TRANSPOSE -> 90
    ExifInterface.ORIENTATION_ROTATE_180 -> 180
    ExifInterface.ORIENTATION_ROTATE_270, ExifInterface.ORIENTATION_TRANSVERSE -> 270
    else -> 0
}

data class MediaImportProgress(
    val running: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val elapsedMs: Long = 0L,
    /** Plain failure note (e.g. cloud video unavailable); empty = none. */
    val message: String = ""
) {
    val text: String
        get() = if (running) "Importing media ($completed of $total)…" else ""

    companion object {
        val IDLE = MediaImportProgress()
    }
}

/**
 * Keep selected provider media project-owned before the editor turns content URIs
 * into playback URIs.
 *
 * - When [originalQuality] is `true` (HD toggle ON), the original file is copied
 *   byte-for-byte with no downscaling or re-encoding (subject to the existing
 *   size cap fallback in [persistPickedMediaToAppStorage]).
 * - When [originalQuality] is `false` (HD toggle OFF), high-resolution media
 *   whose longest edge exceeds [STANDARD_IMPORT_MAX_LONG_EDGE_PX] (1920px) is
 *   optimized to 1080p-class dimensions before storing; media already within
 *   1920px keeps its original bytes unchanged.
 */
internal suspend fun persistPickedMediaMetadata(
    context: Context,
    metadata: MediaMetadata,
    originalQuality: Boolean = true
): MediaMetadata {
    if (!originalQuality) {
        if (metadata.type == ClipType.IMAGE) {
            persistStandardQualityImage(context, metadata)?.let { return it }
        } else if (metadata.type == ClipType.VIDEO) {
            persistStandardQualityVideo(context, metadata)?.let { return it }
        }
    }
    val durableUri = persistPickedMediaToAppStorage(context, metadata.uri, metadata.name)
    return if (durableUri == metadata.uri) metadata else metadata.copy(uri = durableUri)
}

/**
 * Downscale still images larger than [STANDARD_IMPORT_MAX_LONG_EDGE_PX] (when HD is OFF).
 * Returns null if the image is already within budget or optimization fails (caller falls
 * back to verbatim copy).
 */
private suspend fun persistStandardQualityImage(
    context: Context,
    metadata: MediaMetadata
): MediaMetadata? = withContext(Dispatchers.IO) {
    val rotated = metadata.rotationDegrees % 180 != 0
    val displayW = if (rotated) metadata.height else metadata.width
    val displayH = if (rotated) metadata.width else metadata.height
    val target = computeStandardImportSize(displayW, displayH)
    if (!target.needsDownscale) return@withContext null

    var decoded: Bitmap? = null
    var oriented: Bitmap? = null
    var scaled: Bitmap? = null
    try {
        val parsed = Uri.parse(metadata.uri)
        val rawMax = maxOf(metadata.width, metadata.height)
        var sampleSize = 1
        while (rawMax / (sampleSize * 2) >= STANDARD_IMPORT_MAX_LONG_EDGE_PX) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        decoded = context.contentResolver.openInputStream(parsed)?.use { input ->
            BitmapFactory.decodeStream(input, null, opts)
        } ?: return@withContext null

        val normRot = ((metadata.rotationDegrees % 360) + 360) % 360
        oriented = if (normRot != 0) {
            val matrix = Matrix().apply { postRotate(normRot.toFloat()) }
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        } else {
            decoded
        }
        val finalTarget = computeStandardImportSize(oriented.width, oriented.height)
        scaled = if (finalTarget.needsDownscale) {
            Bitmap.createScaledBitmap(oriented, finalTarget.width, finalTarget.height, true)
        } else {
            oriented
        }

        val dir = File(context.filesDir, "project_media").apply { mkdirs() }
        val baseName = metadata.name.substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .takeLast(56)
            .ifBlank { "photo" }
        val dest = File(dir, "${UUID.randomUUID()}_${baseName}_std.jpg")
        dest.outputStream().use { out ->
            check(scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)) {
                "JPEG compress returned false"
            }
        }
        if (dest.length() <= 0L) {
            dest.delete()
            return@withContext null
        }
        metadata.copy(
            uri = Uri.fromFile(dest).toString(),
            width = scaled.width,
            height = scaled.height,
            rotationDegrees = 0
        )
    } catch (e: Exception) {
        Log.w("MediaPickerHelper", "Standard image resize failed for ${metadata.uri}: ${e.message}")
        null
    } finally {
        if (scaled != null && scaled !== oriented && scaled !== decoded) scaled.recycle()
        if (oriented != null && oriented !== decoded) oriented.recycle()
        decoded?.recycle()
    }
}

/**
 * Transcode videos larger than [STANDARD_IMPORT_MAX_LONG_EDGE_PX] down to 1080p-class
 * dimensions using Media3 Transformer (when HD is OFF). Returns null if the video is
 * already within budget or transcoding fails (caller falls back to verbatim copy).
 */
@androidx.annotation.OptIn(UnstableApi::class)
private suspend fun persistStandardQualityVideo(
    context: Context,
    metadata: MediaMetadata
): MediaMetadata? {
    val rotated = metadata.rotationDegrees % 180 != 0
    val displayW = if (rotated) metadata.height else metadata.width
    val displayH = if (rotated) metadata.width else metadata.height
    val target = computeStandardImportSize(displayW, displayH)
    if (!target.needsDownscale) return@withContext null

    val dir = File(context.filesDir, "project_media").apply { mkdirs() }
    val baseName = metadata.name.substringBeforeLast('.')
        .replace(Regex("[^A-Za-z0-9._-]"), "_")
        .takeLast(56)
        .ifBlank { "video" }
    val dest = File(dir, "${UUID.randomUUID()}_${baseName}_std.mp4")

    val ok = try {
        val mainHandler = Handler(Looper.getMainLooper())
        suspendCancellableCoroutine<Boolean> { cont ->
            var transformer: Transformer? = null
            cont.invokeOnCancellation {
                mainHandler.post {
                    try {
                        transformer?.cancel()
                    } catch (_: Exception) { }
                    dest.delete()
                }
            }
            mainHandler.post {
                if (!cont.isActive) {
                    dest.delete()
                    return@post
                }
                try {
                    val listener = object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(dest.exists() && dest.length() > 0L)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException
                        ) {
                            Log.w(
                                "MediaPickerHelper",
                                "Standard video transcode failed for ${metadata.uri}: ${exportException.message}"
                            )
                            dest.delete()
                            if (cont.isActive) cont.resume(false)
                        }
                    }
                    val presentation: Effect = Presentation.createForWidthAndHeight(
                        target.width,
                        target.height,
                        Presentation.LAYOUT_SCALE_TO_FIT
                    )
                    val edited = EditedMediaItem.Builder(MediaItem.fromUri(Uri.parse(metadata.uri)))
                        .setEffects(Effects(emptyList(), listOf(presentation)))
                        .build()
                    val t = Transformer.Builder(context)
                        .addListener(listener)
                        .build()
                    transformer = t
                    t.start(edited, dest.absolutePath)
                } catch (e: Exception) {
                    Log.w("MediaPickerHelper", "Standard video transcode start failed: ${e.message}")
                    dest.delete()
                    if (cont.isActive) cont.resume(false)
                }
            }
        }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        dest.delete()
        throw cancelled
    }

    if (!ok) {
        dest.delete()
        return null
    }
    return metadata.copy(
        uri = Uri.fromFile(dest).toString(),
        width = target.width,
        height = target.height,
        rotationDegrees = 0
    )
}

/** Runs metadata extraction in input order while allowing at most two jobs at once. */
internal suspend fun <T> extractMetadataBatch(
    uris: List<Uri>,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    nowMs: () -> Long = { SystemClock.elapsedRealtime() },
    onCompleted: (completed: Int, elapsedMs: Long) -> Unit = { _, _ -> },
    extractor: suspend (Uri) -> T?
): List<T> = coroutineScope {
    if (uris.isEmpty()) return@coroutineScope emptyList()
    val startedAt = nowMs()
    val permits = Semaphore(2)
    val completed = java.util.concurrent.atomic.AtomicInteger(0)
    uris.map { uri ->
        async(dispatcher) {
            permits.withPermit { extractor(uri) }.also {
                onCompleted(completed.incrementAndGet(), nowMs() - startedAt)
            }
        }
    }.awaitAll().mapNotNull { it }
}

/**
 * One picker result: the extracted media plus a monotonic generation.
 * Delivered as a single atomic [kotlinx.coroutines.flow.StateFlow]
 * value — see the note on `pickedMediaBatch` in [MediaPickerHelper]
 * for the double-delivery bug this prevents.
 */
data class PickedMediaBatch(
    val media: List<MediaMetadata> = emptyList(),
    val generation: Long = 0L
)

/**
 * True exactly once per pick: a non-empty batch whose generation the
 * collector has not handled yet. Collectors record the generation
 * before handling, so a StateFlow replay after recomposition (or any
 * duplicate delivery of the same batch) adds nothing a second time.
 */
internal fun shouldHandlePickedBatch(batch: PickedMediaBatch, lastHandledGeneration: Long): Boolean =
    batch.media.isNotEmpty() && batch.generation != lastHandledGeneration

class MediaPickerHelper(private val context: Context) {

    companion object {
        /** Default timeline length for a still-image clip (CapCut-style). */
        const val DEFAULT_IMAGE_DURATION_MS = 3000L

        /**
         * Map a MIME type to a [ClipType]. Still images become
         * [ClipType.IMAGE] so the editor can offer the photo-editing
         * tools; everything unknown stays VIDEO (previous behaviour).
         */
        fun classifyClipType(mimeType: String): ClipType = when {
            mimeType.startsWith("video/") -> ClipType.VIDEO
            mimeType.startsWith("audio/") -> ClipType.AUDIO
            mimeType.startsWith("image/") -> ClipType.IMAGE
            else -> ClipType.VIDEO
        }
    }

    // ONE atomic batch per successful pick. The payload and its
    // generation travel in a single StateFlow value so a collector can
    // never observe them as two separate updates: the old pair of
    // flows (pickedMedia + pickGeneration, emitted back to back) fed a
    // combine() in the editor, which emits on EACH source update — one
    // pick was delivered twice and added two identical overlay clips
    // (Prince, 11 Dec 2026: one add, V2 + V3 layers). The generation
    // still makes a re-pick of the same file a fresh value (StateFlow
    // conflates equal payloads) and lets collectors drop a replayed
    // batch after recomposition via [shouldHandlePickedBatch].
    private val _pickedMediaBatch = MutableStateFlow(PickedMediaBatch())
    val pickedMediaBatch: StateFlow<PickedMediaBatch> = _pickedMediaBatch

    private val _importProgress = MutableStateFlow(MediaImportProgress.IDLE)
    val importProgress: StateFlow<MediaImportProgress> = _importProgress
    private var importJob: Job? = null

    lateinit var pickMultipleMedia: ActivityResultLauncher<PickVisualMediaRequest>
    lateinit var pickSingleVisualMedia: ActivityResultLauncher<PickVisualMediaRequest>
    lateinit var pickSingleMedia: ActivityResultLauncher<String>
    // Phase E: dedicated audio launcher. Used when the user taps
    // "+ Add → Audio" on the A1 lane. The contract is AudioOnly so
    // the picker UI hides video / image sources. The result goes
    // through the same picked-media batch flow as video clips — the VM's
    // onMediaPicked tags the clip as ClipType.AUDIO because the
    // extractMetadata() helper already detects audio/ MIME.
    lateinit var pickAudioMedia: ActivityResultLauncher<String>

    @Composable
    fun registerLaunchers(onCancelled: () -> Unit = {}) {
        val ownerScope = rememberCoroutineScope()
        pickMultipleMedia = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickMultipleVisualMedia()
        ) { uris ->
            if (uris.isNullOrEmpty()) {
                onCancelled()
            } else {
                launchImport(ownerScope, uris, SystemClock.elapsedRealtime()) {
                    it.type == ClipType.VIDEO || it.type == ClipType.IMAGE
                }
            }
        }
        pickSingleVisualMedia = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            if (uri == null) {
                onCancelled()
            } else {
                launchImport(ownerScope, listOf(uri), SystemClock.elapsedRealtime()) {
                    it.type == ClipType.VIDEO
                }
            }
        }
        pickSingleMedia = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetContent()
        ) { uri ->
            if (uri == null) {
                onCancelled()
            } else {
                launchImport(ownerScope, listOf(uri), SystemClock.elapsedRealtime()) { true }
            }
        }
        // Phase E: audio-only picker. Reuses the same picked-media batch flow
        // so the existing collect callback in EditorScreen needs no
        // changes — it just sees a list with ClipType.AUDIO metadata.
        pickAudioMedia = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.GetMultipleContents()
        ) { uris ->
            if (uris.isNullOrEmpty()) {
                onCancelled()
            } else {
                launchImport(ownerScope, uris, SystemClock.elapsedRealtime()) { it.type == ClipType.AUDIO }
            }
        }
    }

    /**
     * Import URIs returned by the in-app CapCut-style picker in exact tap order.
     * Reuses the same extraction, persistence, progress, and atomic batch flow
     * as the legacy launchers.
     */
    fun importSelectedUris(
        ownerScope: CoroutineScope,
        uris: List<Uri>,
        originalQuality: Boolean = true,
        filter: PickerMediaFilter = PickerMediaFilter.ALL
    ) {
        if (uris.isEmpty()) return
        launchImport(
            ownerScope = ownerScope,
            uris = uris,
            selectionResultElapsedRealtimeMs = SystemClock.elapsedRealtime(),
            originalQuality = originalQuality
        ) { meta -> filter.allows(meta.type) }
    }

    /**
     * Extract metadata for [uris] in exact order without emitting into [pickedMediaBatch].
     * Used by callers that receive the list synchronously via callback (e.g. [TemplateApplyScreen]).
     */
    suspend fun resolveSelectedMedia(
        uris: List<Uri>,
        originalQuality: Boolean = true,
        filter: PickerMediaFilter = PickerMediaFilter.ALL
    ): List<MediaMetadata> = withContext(Dispatchers.IO) {
        val now = SystemClock.elapsedRealtime()
        extractMetadataBatch(
            uris = uris,
            extractor = { uri ->
                extractMetadata(uri)
                    ?.takeIf { filter.allows(it.type) }
                    ?.let { persistPickedMediaMetadata(context, it, originalQuality = originalQuality) }
                    ?.copy(selectionResultElapsedRealtimeMs = now)
            }
        )
    }

    /** Cancels the active import; no partially extracted batch is emitted. */
    fun cancelImport() {
        importJob?.cancel()
        importJob = null
        _importProgress.value = MediaImportProgress.IDLE
    }

    private fun launchImport(
        ownerScope: CoroutineScope,
        uris: List<Uri>,
        selectionResultElapsedRealtimeMs: Long,
        originalQuality: Boolean = true,
        include: (MediaMetadata) -> Boolean
    ) {
        importJob?.cancel()
        importJob = ownerScope.launch(Dispatchers.IO) {
            val startedAt = SystemClock.elapsedRealtime()
            _importProgress.value = MediaImportProgress(running = true, total = uris.size)
            try {
                val extracted = extractMetadataBatch(
                    uris = uris,
                    onCompleted = { completed, elapsed ->
                        _importProgress.value = MediaImportProgress(true, completed, uris.size, elapsed)
                    },
                    extractor = { uri ->
                        extractMetadata(uri)
                            ?.takeIf(include)
                            ?.let { persistPickedMediaMetadata(context, it, originalQuality = originalQuality) }
                    }
                )
                if (extracted.isEmpty()) {
                    // e.g. Google Photos cloud item "unavailable":
                    // say so plainly instead of silently doing nothing.
                    _importProgress.value = MediaImportProgress(
                        message = "That video could not be opened — it may still be in the cloud. " +
                            "Download it in Google Photos first, then pick it again."
                    )
                    return@launch
                }
                _pickedMediaBatch.value = PickedMediaBatch(
                    media = extracted.map {
                        it.copy(selectionResultElapsedRealtimeMs = selectionResultElapsedRealtimeMs)
                    },
                    generation = _pickedMediaBatch.value.generation + 1
                )
            } finally {
                // Never leave a stuck "importing" state behind.
                if (_importProgress.value.running) {
                    _importProgress.value = MediaImportProgress(
                        elapsedMs = SystemClock.elapsedRealtime() - startedAt
                    )
                }
            }
        }
    }

    private fun extractMetadata(uri: Uri): MediaMetadata? {
        return try {
            CrashMarker.mark(context, "MediaPickerHelper.extractMetadata: $uri")
            // Generic document/photo providers often expose only the
            // OpenableColumns contract, not MediaStore's video columns. Do
            // not send still images through either MediaStore's duration
            // query or MediaMetadataRetriever (which cannot read JPEG/PNG).
            val mimeType = context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() }
                ?: run {
                    val ext = android.webkit.MimeTypeMap.getFileExtensionFromUrl(uri.toString())
                        .ifBlank { uri.lastPathSegment?.substringAfterLast('.', "").orEmpty() }
                        .lowercase()
                    if (ext.isNotBlank()) {
                        android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                    } else null
                }.orEmpty()
            if (mimeType.startsWith("image/")) {
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, options)
                }
                val image = MediaMetadata(
                    uri = uri.toString(),
                    name = getFileName(uri),
                    durationMs = DEFAULT_IMAGE_DURATION_MS,
                    width = options.outWidth.coerceAtLeast(0),
                    height = options.outHeight.coerceAtLeast(0),
                    fps = 30,
                    type = ClipType.IMAGE,
                    rotationDegrees = readImageRotationDegrees(uri)
                )
                CrashMarker.clear(context)
                return image
            }
            // Prefer MediaStore (pure Java, no native codec path). MediaMetadataRetriever
            // (stagefright) is a known native-crash source on some devices/videos and its
            // crash bypasses try/catch, killing the whole process at "confirm" time.
            val fromStore = queryMediaStore(uri)
            if (fromStore != null) {
                CrashMarker.clear(context)
                return fromStore
            }
            // Fallback only when MediaStore has no data (rare). Still wrapped.
            val retriever = android.media.MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val fps = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toFloatOrNull()?.toInt() ?: 30
            val name = getFileName(uri)
            retriever.release()
            val type = classifyClipType(mimeType)
            CrashMarker.clear(context)
            // Still images carry no duration — give photo clips a
            // CapCut-style default still length so they occupy timeline.
            val safeDuration = if (type == ClipType.IMAGE && durationMs <= 0L) DEFAULT_IMAGE_DURATION_MS else durationMs
            MediaMetadata(uri = uri.toString(), name = name, durationMs = safeDuration, width = width, height = height, fps = fps, type = type, rotationDegrees = rotation)
        } catch (e: Exception) {
            CrashMarker.clear(context)
            null
        }
    }

    private fun readImageRotationDegrees(uri: Uri): Int = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val orientation = ExifInterface(input).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
            photoRotationDegreesFromExif(orientation)
        } ?: 0
    } catch (_: Exception) {
        0
    }

    private fun queryMediaStore(uri: Uri): MediaMetadata? {
        return try {
            val baseProjection = arrayOf(
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.MIME_TYPE,
                MediaStore.MediaColumns.DURATION,
                MediaStore.MediaColumns.WIDTH,
                MediaStore.MediaColumns.HEIGHT
            )
            val isVideo = context.contentResolver.getType(uri)?.startsWith("video/") == true
            val proj = if (isVideo) baseProjection + MediaStore.Video.VideoColumns.ORIENTATION else baseProjection
            context.contentResolver.query(uri, proj, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)) ?: "media"
                    val mime = c.getString(c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)) ?: ""
                    val dur = c.getLong(c.getColumnIndexOrThrow(MediaStore.MediaColumns.DURATION))
                    val w = c.getInt(c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH))
                    val h = c.getInt(c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT))
                    val orientationColumn = c.getColumnIndex(MediaStore.Video.VideoColumns.ORIENTATION)
                    val rotation = if (orientationColumn >= 0) c.getInt(orientationColumn) else 0
                    val type = classifyClipType(mime)
                    val safeDur = if (type == ClipType.IMAGE && dur <= 0L) DEFAULT_IMAGE_DURATION_MS else dur
                    MediaMetadata(uri = uri.toString(), name = name, durationMs = safeDur, width = w, height = h, fps = 30, type = type, rotationDegrees = rotation)
                } else {
                    null
                }
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun getFileName(uri: Uri): String {
        try {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex >= 0) {
                        cursor.getString(nameIndex)?.takeIf { it.isNotBlank() }?.let { return it }
                    }
                }
            }
        } catch (_: Exception) {
            // Some providers omit even the optional display-name column.
        }
        return uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: "media_${UUID.randomUUID()}"
    }

    fun toMediaClip(metadata: MediaMetadata, trackIndex: Int = 0): MediaClip {
        return MediaClip(
            id = UUID.randomUUID().toString(),
            name = metadata.name,
            uri = metadata.uri,
            durationMs = metadata.durationMs,
            trimStartMs = 0L,
            trimEndMs = metadata.durationMs,
            thumbnail = null,
            trackIndex = trackIndex,
            type = metadata.type
        )
    }
}

/**
 * Persist a picked media URI into app-private storage and return the
 * copy's `file://` URI. Picked `content://` URIs carry only a
 * grant-scoped read permission: once the process dies (or the grant
 * lapses), a saved project that still references the original URI can
 * no longer open its media — the overlay preview shows a black box
 * and thumbnails never load. A project-owned copy can never expire.
 *
 * Returns the ORIGINAL uri on any failure (copy is best-effort — a
 * failed copy must never block adding the clip). Files already inside
 * app storage are returned as-is.
 *
 * CLEANUP: copies live in `filesDir/project_media/`. They are reclaimed
 * by [deletePersistedMediaForUris] (project deletion) and
 * [cleanupStalePersistedMedia] (unreferenced files, run on project
 * load) — without those, copies accumulated forever with no cleanup
 * path. A `file://` / absolute-path source is NEVER copied: it
 * carries no expiring grant, so copying would only duplicate a
 * potentially huge file on disk.
 */
const val MAX_PERSIST_COPY_BYTES = 500L * 1024L * 1024L

suspend fun persistPickedMediaToAppStorage(context: Context, uri: String, name: String): String =
    withContext(Dispatchers.IO) {
        try {
            val parsed = Uri.parse(uri)
            // file:// and absolute-path sources never expire (no
            // grant) — return as-is instead of duplicating them,
            // regardless of size.
            if (parsed.scheme == "file") return@withContext uri
            if (uri.startsWith("/")) return@withContext uri
            // Only content:// URIs need a project-owned copy.
            if (parsed.scheme != "content") return@withContext uri
            // Max-size guard: refuse to duplicate a very large
            // source (a multi-GB video would double its disk cost).
            val declaredSize = try {
                context.contentResolver.openFileDescriptor(parsed, "r")?.use { it.statSize } ?: -1L
            } catch (_: Exception) {
                -1L
            }
            if (declaredSize > MAX_PERSIST_COPY_BYTES) {
                Log.w(
                    "MediaPickerHelper",
                    "persist skipped: source is ${declaredSize / (1024L * 1024L)}MB, " +
                        "over the ${MAX_PERSIST_COPY_BYTES / (1024L * 1024L)}MB copy cap — keeping original URI"
                )
                return@withContext uri
            }
            val dir = File(context.filesDir, "project_media")
            if (!dir.exists()) dir.mkdirs()
            val safeName = name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                .takeLast(64).ifBlank { "media" }
            val dest = File(dir, "${UUID.randomUUID()}_$safeName")
            // Stream-copy with a running byte cap (statSize can be
            // -1 or lie for some providers): abort + delete the
            // partial file instead of duplicating a huge source.
            var copied = 0L
            var aborted = false
            context.contentResolver.openInputStream(parsed)?.use { input ->
                dest.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        copied += n
                        if (copied > MAX_PERSIST_COPY_BYTES) {
                            aborted = true
                            break
                        }
                        output.write(buf, 0, n)
                    }
                }
            } ?: return@withContext uri
            if (aborted || dest.length() <= 0L) {
                dest.delete()
                if (aborted) {
                    Log.w(
                        "MediaPickerHelper",
                        "persist aborted: source exceeded the " +
                            "${MAX_PERSIST_COPY_BYTES / (1024L * 1024L)}MB copy cap — keeping original URI"
                    )
                }
                return@withContext uri
            }
            Uri.fromFile(dest).toString()
        } catch (e: Exception) {
            Log.w("MediaPickerHelper", "persistPickedMedia failed for $uri: ${e.message}")
            uri
        }
    }

/**
 * Delete the `project_media` copies referenced by [uris]. Call when
 * their project is deleted so its copies do not accumulate forever.
 * Only `file://` URIs under `filesDir/project_media/` are touched;
 * anything else is ignored. Best-effort, never throws. Call off the
 * main thread.
 */
fun deletePersistedMediaForUris(context: Context, uris: Collection<String>) {
    try {
        val dirPrefix = File(context.filesDir, "project_media").absolutePath
        for (uri in uris) {
            try {
                val parsed = Uri.parse(uri)
                if (parsed.scheme != "file") continue
                val path = parsed.path ?: continue
                if (!path.startsWith(dirPrefix)) continue
                val f = File(path)
                if (f.exists() && !f.delete()) {
                    Log.w("MediaPickerHelper", "Could not delete persisted copy: $path")
                }
            } catch (e: Exception) {
                Log.w("MediaPickerHelper", "deletePersistedMedia failed for $uri: ${e.message}")
            }
        }
    } catch (e: Exception) {
        Log.w("MediaPickerHelper", "deletePersistedMediaForUris failed: ${e.message}")
    }
}

/**
 * Delete every file in `filesDir/project_media/` that is NOT
 * referenced by [activeUris] (the clip/audio URIs of all saved
 * projects). Reclaims orphaned copies left by deleted projects,
 * failed persists, or pre-cleanup builds. Best-effort, never throws.
 * Call off the main thread (e.g. on project load).
 */
fun cleanupStalePersistedMedia(context: Context, activeUris: Collection<String>) {
    try {
        val dir = File(context.filesDir, "project_media")
        val files = dir.listFiles() ?: return
        // Compare by absolute path: active URIs may be file:// or
        // plain paths.
        val activePaths = activeUris.mapNotNull { uri ->
            try {
                val parsed = Uri.parse(uri)
                when (parsed.scheme) {
                    "file" -> parsed.path
                    null, "" -> uri
                    else -> null
                }
            } catch (_: Exception) {
                null
            }
        }.toSet()
        var reclaimed = 0L
        for (f in files) {
            if (f.absolutePath !in activePaths) {
                val size = f.length()
                if (f.delete()) reclaimed += size
            }
        }
        if (reclaimed > 0L) {
            Log.d("MediaPickerHelper", "cleanupStalePersistedMedia reclaimed ${reclaimed / 1024L}KB")
        }
    } catch (e: Exception) {
        Log.w("MediaPickerHelper", "cleanupStalePersistedMedia failed: ${e.message}")
    }
}
