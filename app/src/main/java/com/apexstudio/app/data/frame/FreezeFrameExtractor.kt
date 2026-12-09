package com.apexstudio.app.data.frame

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * Decodes one video frame at an exact source timestamp.
 *
 * Kept behind an interface so the extractor's file behaviour can be unit
 * tested with a fake decoder (no codec involved).
 */
fun interface FreezeFrameDecoder {
    /** Returns the display-oriented frame at [sourceTimeMs], or null on failure. Caller owns the bitmap. */
    fun decode(sourceUri: String, sourceTimeMs: Long): Bitmap?
}

/**
 * [FreezeFrameDecoder] backed by [MediaMetadataRetriever].
 *
 * Uses OPTION_CLOSEST_SYNC (accurate seek) rather than the thumbnail
 * pipeline's fast keyframe seek: the freeze frame is a deliverable that
 * appears in the exported video, so it must be the frame at the requested
 * timestamp (worst case ±1 frame on variable-frame-rate sources), not the
 * nearest keyframe. Rotation metadata is baked into the pixels so the
 * preview and the export never have to re-handle orientation.
 */
class AndroidFreezeFrameDecoder(private val context: Context) : FreezeFrameDecoder {
    override fun decode(sourceUri: String, sourceTimeMs: Long): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val uri = Uri.parse(sourceUri)
            when (uri.scheme) {
                null, "" -> retriever.setDataSource(sourceUri)
                "file" -> retriever.setDataSource(uri.path ?: return null)
                else -> retriever.setDataSource(context, uri)
            }
            val frame = retriever.getFrameAtTime(
                sourceTimeMs * 1_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: return null
            val rotation = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION
            )?.toIntOrNull() ?: 0
            if (rotation == 0) {
                frame
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height, matrix, true)
                if (rotated !== frame) frame.recycle()
                rotated
            }
        } catch (e: Exception) {
            Log.w(TAG, "Freeze frame decode failed for time $sourceTimeMs", e)
            null
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private companion object {
        const val TAG = "FreezeFrameDecoder"
    }
}

/** Where freeze-frame files live for one project, and orphan collection. */
object FreezeFrameStorage {
    const val DIRECTORY_NAME = "freeze_frames"

    /**
     * App-private internal storage: filesDir/projects/<projectId>/freeze_frames.
     * Never cacheDir — a cache clear or low-storage eviction must not break
     * saved projects.
     */
    fun directory(filesDir: File, projectId: String): File =
        File(File(File(filesDir, "projects"), projectId), DIRECTORY_NAME)

    fun frameFile(directory: File, clipId: String): File = File(directory, "$clipId.jpg")

    /**
     * Deletes frame files in [directory] whose file name is not in
     * [referencedFileNames]. Returns the names of the deleted files.
     * Called on project save; callers include undo/redo snapshots in the
     * referenced set so a redo can still restore its frame.
     */
    fun collectOrphans(directory: File, referencedFileNames: Set<String>): List<String> {
        if (!directory.isDirectory) return emptyList()
        val deleted = mutableListOf<String>()
        directory.listFiles()?.forEach { file ->
            if (file.isFile && file.name !in referencedFileNames && file.delete()) {
                deleted += file.name
            }
        }
        return deleted
    }
}

/**
 * Extracts a freeze frame into project storage.
 *
 * The JPEG is written to a temporary file in the same directory and then
 * renamed over the final name, so a crash mid-write can never leave a
 * corrupt file referenced by the project.
 */
class FreezeFrameExtractor(
    private val directory: File,
    private val decoder: FreezeFrameDecoder
) {
    /** Extracts the frame at [sourceTimeMs] as `<clipId>.jpg`. Returns the file, or null on failure. */
    fun extract(sourceUri: String, sourceTimeMs: Long, clipId: String): File? {
        val bitmap = decoder.decode(sourceUri, sourceTimeMs) ?: return null
        return try {
            if (!directory.exists() && !directory.mkdirs()) return null
            val target = FreezeFrameStorage.frameFile(directory, clipId)
            val temp = File(directory, "$clipId.jpg.tmp")
            val written = FileOutputStream(temp).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
            }
            if (!written || !temp.exists()) {
                temp.delete()
                return null
            }
            if (target.exists() && !target.delete()) {
                temp.delete()
                return null
            }
            if (!temp.renameTo(target)) {
                temp.delete()
                return null
            }
            target
        } catch (e: Exception) {
            Log.w(TAG, "Freeze frame extraction failed", e)
            null
        } finally {
            bitmap.recycle()
        }
    }

    companion object {
        const val TAG = "FreezeFrameExtractor"

        fun forProject(context: Context, projectId: String): FreezeFrameExtractor =
            FreezeFrameExtractor(
                directory = FreezeFrameStorage.directory(context.filesDir, projectId),
                decoder = AndroidFreezeFrameDecoder(context.applicationContext)
            )
    }
}
