package com.apexstudio.app.data.tts

import android.media.MediaMetadataRetriever
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Probes the duration of a rendered audio file. Null = unprobeable. */
fun interface WavDurationProber {
    fun probe(file: File): Long?
}

/**
 * Primary probe: MediaMetadataRetriever. Fallback: parse the WAV
 * fmt/data chunks and divide data bytes by the fmt byte rate, which
 * tolerates the extra chunks (LIST/fact) some engines insert.
 */
class MediaMetadataDurationProber : WavDurationProber {
    override fun probe(file: File): Long? {
        if (!file.exists() || file.length() <= 0L) return null
        val fromRetriever = try {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.absolutePath)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
            } finally {
                retriever.release()
            }
        } catch (e: Exception) {
            null
        }
        if (fromRetriever != null && fromRetriever > 0L) return fromRetriever
        return probeWavHeader(file)
    }

    companion object {
        /** Pure WAV-header duration probe; also used directly by tests. */
        fun probeWavHeader(file: File): Long? {
            if (!file.exists() || file.length() < 44L) return null
            return try {
                RandomAccessFile(file, "r").use { raf ->
                    val header = ByteArray(44)
                    raf.readFully(header)
                    val riff = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
                    if (String(header, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                        String(header, 8, 4, Charsets.US_ASCII) != "WAVE"
                    ) return null
                    var byteRate = 0
                    var dataBytes = -1L
                    // Walk chunks starting after the RIFF header (offset 12).
                    var offset = 12L
                    val fileLen = raf.length()
                    val chunkHeader = ByteArray(8)
                    while (offset + 8 <= fileLen && (byteRate <= 0 || dataBytes < 0L)) {
                        raf.seek(offset)
                        raf.readFully(chunkHeader)
                        val id = String(chunkHeader, 0, 4, Charsets.US_ASCII)
                        val size = ByteBuffer.wrap(chunkHeader, 4, 4)
                            .order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                        when (id) {
                            "fmt " -> {
                                val fmt = ByteArray(16)
                                raf.seek(offset + 8)
                                raf.readFully(fmt)
                                byteRate = ByteBuffer.wrap(fmt, 8, 4)
                                    .order(ByteOrder.LITTLE_ENDIAN).int
                            }
                            "data" -> dataBytes = size
                        }
                        // Chunks are word-aligned.
                        offset += 8 + size + (size % 2)
                    }
                    if (byteRate <= 0 || dataBytes <= 0L) null
                    else (dataBytes * 1000L) / byteRate
                }
            } catch (e: Exception) {
                null
            }
        }
    }
}
