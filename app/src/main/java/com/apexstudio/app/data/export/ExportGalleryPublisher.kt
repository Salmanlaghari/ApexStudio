package com.apexstudio.app.data.export

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/**
 * Publishes a finished export into the shared Gallery through MediaStore.
 *
 * - Android 10+ (scoped storage): inserts into MediaStore.Video (or Audio for
 *   audio-only exports) with IS_PENDING=1 while the bytes are copied, then
 *   clears IS_PENDING=0 so the item becomes visible to Gallery immediately.
 * - Android 9 and older: copies the file to the public Movies/ApexStudio (or
 *   Music/ApexStudio) directory and asks MediaScannerConnection to index it.
 */
object ExportGalleryPublisher {

    private val autoPublished = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    /** Publish once per finished export; returns null when this output was already published. */
    fun publishCompletedOutputOnce(context: Context, output: String): Result<String>? {
        if (!autoPublished.add(output)) return null
        val result = publishExportToGallery(context, output)
        if (result.isFailure) autoPublished.remove(output)
        return result
    }

    /** Copy a completed export into the Gallery and return a short user-facing path. */
    fun publishExportToGallery(context: Context, output: String): Result<String> = runCatching {
        val file = validatedExportFile(context, output)
        val isAudio = file.extension.equals("m4a", ignoreCase = true) ||
            file.extension.equals("mp3", ignoreCase = true)
        val mime = if (isAudio) "audio/mp4" else "video/mp4"
        val album = if (isAudio) Environment.DIRECTORY_MUSIC else Environment.DIRECTORY_MOVIES
        val displayName = file.name

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            publishScoped(context, file, displayName, mime, album)
        } else {
            publishLegacy(context, file, displayName, mime, album)
        }
        "Saved to Gallery (${album}/ApexStudio)"
    }

    private fun validatedExportFile(context: Context, output: String): File {
        val uri = Uri.parse(output)
        require(uri.scheme == "file" || uri.scheme == null) { "Only finished local exports can be saved." }
        val path = uri.path ?: throw IllegalArgumentException("Export path is missing.")
        val file = File(path).canonicalFile
        val root = File(context.getExternalFilesDir(null), "ApexStudio_Exports").canonicalFile
        require(file.parentFile == root) { "Export is outside the ApexStudio export folder." }
        require(file.isFile && file.length() > 0L) { "Export file is missing or empty." }
        return file
    }

    private fun publishScoped(
        context: Context,
        source: File,
        displayName: String,
        mime: String,
        album: String
    ) {
        val resolver = context.contentResolver
        val collection = if (mime.startsWith("audio/")) {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$album/ApexStudio")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val itemUri = resolver.insert(collection, values)
            ?: throw IllegalStateException("Could not create Gallery entry.")
        try {
            resolver.openOutputStream(itemUri)?.use { out ->
                source.inputStream().use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("Could not open Gallery output stream.")
            val done = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(itemUri, done, null, null)
        } catch (failure: Exception) {
            runCatching { resolver.delete(itemUri, null, null) }
            throw failure
        }
        // Fallback: some OEM galleries only refresh after a media scan.
        runCatching {
            MediaScannerConnection.scanFile(context, arrayOf(source.absolutePath), arrayOf(mime), null)
        }
    }

    private fun publishLegacy(
        context: Context,
        source: File,
        displayName: String,
        mime: String,
        album: String
    ) {
        @Suppress("DEPRECATION")
        val publicDir = Environment.getExternalStoragePublicDirectory(album)
        val targetDir = File(publicDir, "ApexStudio")
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            throw IllegalStateException("Could not create ${album}/ApexStudio folder.")
        }
        var target = File(targetDir, displayName)
        if (target.exists()) {
            val stem = displayName.substringBeforeLast('.', displayName)
            val ext = displayName.substringAfterLast('.', "")
            target = File(targetDir, "${stem}_${System.currentTimeMillis()}" + if (ext.isEmpty()) "" else ".$ext")
        }
        source.inputStream().use { input ->
            target.outputStream().use { out -> input.copyTo(out) }
        }
        MediaScannerConnection.scanFile(context, arrayOf(target.absolutePath), arrayOf(mime), null)
    }
}
