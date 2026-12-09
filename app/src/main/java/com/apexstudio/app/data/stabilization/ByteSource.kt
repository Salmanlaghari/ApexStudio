package com.apexstudio.app.data.stabilization

import android.os.ParcelFileDescriptor
import java.io.Closeable
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Random-access byte source for MP4 metadata parsing.
 *
 * The MP4 box scanner and the GPMF parser only ever need small,
 * positioned reads (box headers, the `moov` tables, individual metadata
 * samples), so a whole video file is never loaded into memory. The
 * interface is Android-free apart from the file-backed implementation,
 * which keeps the parsers fully JVM-unit-testable through
 * [InMemoryByteSource].
 */
interface ByteSource {
    val size: Long

    /**
     * Reads exactly [length] bytes starting at [offset].
     * Implementations throw on out-of-range or IO failure; parsers map
     * any throw to "no usable gyro data" and never propagate it.
     */
    fun read(offset: Long, length: Int): ByteArray
}

/** [ByteSource] over an in-memory array — the test implementation. */
class InMemoryByteSource(private val data: ByteArray) : ByteSource {
    override val size: Long get() = data.size.toLong()

    override fun read(offset: Long, length: Int): ByteArray {
        require(offset >= 0L && length >= 0 && offset + length <= data.size) {
            "Read out of range: offset=$offset length=$length size=${data.size}"
        }
        return data.copyOfRange(offset.toInt(), (offset + length).toInt())
    }
}

/**
 * [ByteSource] over a [ParcelFileDescriptor] obtained from
 * `ContentResolver.openFileDescriptor(uri, "r")` (the MediaAnalyzer
 * pattern). Uses positioned [FileChannel] reads; owns the descriptor
 * and must be closed by the caller.
 */
class FileChannelByteSource(pfd: ParcelFileDescriptor) : ByteSource, Closeable {
    private val channel: FileChannel = FileInputStream(pfd.fileDescriptor).channel

    override val size: Long get() = channel.size()

    override fun read(offset: Long, length: Int): ByteArray {
        val out = ByteArray(length)
        val buffer = ByteBuffer.wrap(out)
        var position = offset
        while (buffer.hasRemaining()) {
            val read = channel.read(buffer, position)
            check(read >= 0) { "Unexpected EOF at $position" }
            position += read
        }
        return out
    }

    override fun close() {
        channel.close()
    }
}
