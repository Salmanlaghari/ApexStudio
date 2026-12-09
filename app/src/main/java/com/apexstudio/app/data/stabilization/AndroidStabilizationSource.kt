package com.apexstudio.app.data.stabilization

import android.content.Context
import com.apexstudio.app.data.media.MediaUriResolver

/**
 * Opens a [ByteSource] for a clip URI: resolves the playable URI and
 * opens a read-only file descriptor (the MediaAnalyzer pattern). The
 * caller owns closing the returned source. Returns null on any failure
 * — the cache maps that to NO_GYRO/FAILED, never a crash.
 */
object AndroidStabilizationSource {
    fun open(context: Context, uriString: String): ByteSource? {
        return try {
            val playable = MediaUriResolver.resolvePlayableUri(context, uriString)
            val pfd = context.contentResolver.openFileDescriptor(playable, "r") ?: return null
            FileChannelByteSource(pfd)
        } catch (e: Exception) {
            null
        }
    }
}
