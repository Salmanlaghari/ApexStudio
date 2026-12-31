package com.apexstudio.app.data.audio

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import java.io.File

/**
 * Reads the duration of a user-selected local audio file (path or URI).
 * Returns null when the source cannot be read or reports no positive duration.
 */
object AudioDurationProbe {

    fun probe(context: Context, pathOrUri: String): Long? {
        val source = pathOrUri.trim()
        if (source.isEmpty()) return null
        val retriever = MediaMetadataRetriever()
        return try {
            when {
                source.startsWith("file:///android_asset/") -> {
                    val assetPath = source.removePrefix("file:///android_asset/")
                    context.assets.openFd(assetPath).use { afd ->
                        retriever.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    }
                }
                source.startsWith("content://") || source.startsWith("android.resource://") ->
                    retriever.setDataSource(context, Uri.parse(source))
                source.startsWith("file://") -> {
                    val localPath = Uri.parse(source).path
                    if (!localPath.isNullOrBlank() && File(localPath).exists()) {
                        retriever.setDataSource(localPath)
                    } else {
                        retriever.setDataSource(context, Uri.parse(source))
                    }
                }
                source.startsWith("/") -> retriever.setDataSource(source)
                else -> retriever.setDataSource(context, Uri.parse(source))
            }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0L }
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }
}
