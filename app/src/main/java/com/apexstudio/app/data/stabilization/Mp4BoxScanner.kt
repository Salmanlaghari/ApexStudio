package com.apexstudio.app.data.stabilization

/**
 * Address table for one MP4 track's samples: everything needed to read
 * each sample's bytes and presentation time without decoding media.
 */
data class Mp4SampleTable(
    val timescale: Long,
    /** Per-sample presentation timestamp in microseconds, ascending. */
    val sampleTimesUs: LongArray,
    val sampleSizes: IntArray,
    val sampleOffsets: LongArray
) {
    val sampleCount: Int get() = sampleTimesUs.size

    /**
     * Duration of sample [index] in microseconds: the gap to the next
     * sample. The final sample has no successor, so it inherits the
     * previous sample's duration (metadata tracks are near-constant
     * cadence); a single-sample table yields 0.
     */
    fun sampleDurationUs(index: Int): Long = when {
        index + 1 < sampleTimesUs.size -> sampleTimesUs[index + 1] - sampleTimesUs[index]
        sampleTimesUs.size >= 2 -> sampleTimesUs[sampleTimesUs.lastIndex] - sampleTimesUs[sampleTimesUs.lastIndex - 1]
        else -> 0L
    }
}

/**
 * Pure-Kotlin MP4 box scanner that locates a metadata track by its
 * sample-entry type (e.g. `gpmd` for GoPro GPMF) and builds its sample
 * address table from `stts`/`stsc`/`stsz`/`stco`|`co64`.
 *
 * The scanner is deliberately conservative: it only walks headers and
 * the (small) sample-table boxes, enforces size/depth/count caps
 * before allocating, and returns null on ANY structural problem. It
 * never throws — malformed files simply have no gyro track.
 */
object Mp4BoxScanner {

    private const val MAX_DEPTH = 32
    private const val MAX_TRACKS = 64
    private const val MAX_SAMPLES = 2_000_000
    private const val MAX_SAMPLE_SIZE = 1_048_576
    private const val MAX_TABLE_BYTES = 64 * 1024 * 1024

    private val CONTAINER_BOXES = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf")

    fun findTrackTable(source: ByteSource, entryType: String = "gpmd"): Mp4SampleTable? {
        return try {
            val size = source.size
            if (size < 8) return null
            val moov = findChild(source, 0L, size, "moov", 0) ?: return null
            var cursor = moov.contentStart
            var tracks = 0
            while (cursor < moov.contentEnd && tracks < MAX_TRACKS) {
                val box = readBoxHeader(source, cursor, moov.contentEnd) ?: break
                if (box.type == "trak") {
                    tracks++
                    scanTrack(source, box, entryType)?.let { return it }
                }
                if (box.end <= cursor) break
                cursor = box.end
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private data class Box(val type: String, val start: Long, val contentStart: Long, val end: Long) {
        val contentEnd: Long get() = end
        val contentSize: Long get() = end - contentStart
    }

    private fun readBoxHeader(source: ByteSource, offset: Long, limit: Long): Box? {
        if (offset + 8 > limit || offset + 8 > source.size) return null
        val header = source.read(offset, 8)
        val size32 = u32(header, 0)
        val type = ascii(header, 4, 4)
        return when {
            size32 == 1L -> {
                if (offset + 16 > limit) return null
                val size64 = u64(source.read(offset + 8, 8), 0)
                if (size64 < 16 || offset + size64 > limit) return null
                Box(type, offset, offset + 16, offset + size64)
            }
            size32 == 0L -> {
                // Box extends to the end of its parent (top-level only in practice).
                Box(type, offset, offset + 8, limit)
            }
            size32 < 8L -> null
            else -> {
                if (offset + size32 > limit) return null
                Box(type, offset, offset + 8, offset + size32)
            }
        }
    }

    private fun findChild(source: ByteSource, start: Long, end: Long, type: String, depth: Int): Box? {
        if (depth > MAX_DEPTH) return null
        var cursor = start
        while (cursor < end) {
            val box = readBoxHeader(source, cursor, end) ?: return null
            if (box.type == type) return box
            if (box.end <= cursor) return null
            cursor = box.end
        }
        return null
    }

    /** Descends into a container box and returns the named direct child. */
    private fun childOf(source: ByteSource, parent: Box, type: String): Box? =
        findChild(source, parent.contentStart, parent.contentEnd, type, 0)

    private fun scanTrack(source: ByteSource, trak: Box, entryType: String): Mp4SampleTable? {
        val mdia = childOf(source, trak, "mdia") ?: return null
        val minf = childOf(source, mdia, "minf") ?: return null
        val stbl = childOf(source, minf, "stbl") ?: return null

        val mdhd = childOf(source, mdia, "mdhd") ?: return null
        val timescale = readTimescale(source, mdhd) ?: return null
        if (timescale <= 0) return null

        val stsd = childOf(source, stbl, "stsd") ?: return null
        if (readFirstSampleEntryType(source, stsd) != entryType) return null

        val stts = childOf(source, stbl, "stts") ?: return null
        val stsc = childOf(source, stbl, "stsc") ?: return null
        val stsz = childOf(source, stbl, "stsz") ?: return null
        val chunkOffsets = readChunkOffsets(source, stbl) ?: return null

        val durations = readTimeToSample(source, stts) ?: return null
        val sizes = readSampleSizes(source, stsz) ?: return null
        if (durations.size != sizes.size) return null
        val samplesPerChunk = readSamplesPerChunk(source, stsc, chunkOffsets.size) ?: return null

        val timesUs = LongArray(sizes.size)
        var t = 0L
        for (i in durations.indices) {
            timesUs[i] = t * 1_000_000L / timescale
            t += durations[i]
        }
        val offsets = LongArray(sizes.size)
        var sampleIndex = 0
        for (chunk in chunkOffsets.indices) {
            var offset = chunkOffsets[chunk]
            val count = samplesPerChunk[chunk]
            for (j in 0 until count) {
                if (sampleIndex >= sizes.size) return null
                offsets[sampleIndex] = offset
                offset += sizes[sampleIndex]
                sampleIndex++
            }
        }
        if (sampleIndex != sizes.size) return null
        return Mp4SampleTable(timescale, timesUs, sizes, offsets)
    }

    private fun readTimescale(source: ByteSource, mdhd: Box): Long? {
        if (mdhd.contentSize < 12) return null
        val bytes = source.read(mdhd.contentStart, minOf(mdhd.contentSize, 32).toInt())
        val version = bytes[0].toInt()
        return if (version == 1) {
            if (bytes.size < 32) null else u32(bytes, 20)
        } else {
            u32(bytes, 12)
        }
    }

    private fun readFirstSampleEntryType(source: ByteSource, stsd: Box): String? {
        // stsd: version/flags (4) + entry_count (4) + first entry (size 4 + type 4 + ...)
        if (stsd.contentSize < 16) return null
        val bytes = source.read(stsd.contentStart, 16)
        if (u32(bytes, 4) < 1) return null
        return ascii(bytes, 12, 4)
    }

    /** Expands stts (count, delta) pairs into a per-sample duration list. */
    private fun readTimeToSample(source: ByteSource, stts: Box): LongArray? {
        if (stts.contentSize < 8 || stts.contentSize > MAX_TABLE_BYTES) return null
        val bytes = source.read(stts.contentStart, stts.contentSize.toInt())
        val entryCount = u32(bytes, 4)
        if (entryCount > 1_000_000 || stts.contentSize < 8 + entryCount * 8) return null
        var total = 0L
        for (i in 0 until entryCount) {
            total += u32(bytes, (8 + i * 8).toInt())
            if (total > MAX_SAMPLES) return null
        }
        val out = LongArray(total.toInt())
        var index = 0
        for (i in 0 until entryCount) {
            val base = (8 + i * 8).toInt()
            val count = u32(bytes, base).toInt()
            val delta = u32(bytes, base + 4)
            for (j in 0 until count) out[index++] = delta
        }
        return out
    }

    private fun readSampleSizes(source: ByteSource, stsz: Box): IntArray? {
        if (stsz.contentSize < 12 || stsz.contentSize > MAX_TABLE_BYTES) return null
        val bytes = source.read(stsz.contentStart, stsz.contentSize.toInt())
        val constantSize = u32(bytes, 4)
        val count = u32(bytes, 8)
        if (count > MAX_SAMPLES) return null
        if (constantSize > 0) {
            if (constantSize > MAX_SAMPLE_SIZE) return null
            return IntArray(count.toInt()) { constantSize.toInt() }
        }
        if (stsz.contentSize < 12 + count * 4) return null
        val out = IntArray(count.toInt())
        for (i in out.indices) {
            val size = u32(bytes, 12 + i * 4)
            if (size > MAX_SAMPLE_SIZE) return null
            out[i] = size.toInt()
        }
        return out
    }

    private fun readChunkOffsets(source: ByteSource, stbl: Box): LongArray? {
        val stco = childOf(source, stbl, "stco")
        val co64 = childOf(source, stbl, "co64")
        val box = stco ?: co64 ?: return null
        val wide = stco == null
        val entrySize = if (wide) 8 else 4
        if (box.contentSize < 8 || box.contentSize > MAX_TABLE_BYTES) return null
        val bytes = source.read(box.contentStart, box.contentSize.toInt())
        val count = u32(bytes, 4)
        if (count > 1_000_000 || box.contentSize < 8 + count * entrySize) return null
        val out = LongArray(count.toInt())
        for (i in out.indices) {
            out[i] = if (wide) u64(bytes, 8 + i * 8) else u32(bytes, 8 + i * 4)
            if (out[i] < 0 || out[i] >= source.size) return null
        }
        return out
    }

    /** Expands stsc into a per-chunk sample count list. */
    private fun readSamplesPerChunk(source: ByteSource, stsc: Box, chunkCount: Int): IntArray? {
        if (stsc.contentSize < 8 || stsc.contentSize > MAX_TABLE_BYTES) return null
        val bytes = source.read(stsc.contentStart, stsc.contentSize.toInt())
        val entryCount = u32(bytes, 4)
        if (entryCount < 1 || entryCount > 1_000_000 || stsc.contentSize < 8 + entryCount * 12) return null
        val out = IntArray(chunkCount)
        for (e in 0 until entryCount) {
            val base = (8 + e * 12).toInt()
            val firstChunk = u32(bytes, base).toInt() // 1-based
            val perChunk = u32(bytes, base + 4).toInt()
            val nextFirst = if (e + 1 < entryCount) u32(bytes, base + 12).toInt() else chunkCount + 1
            if (firstChunk < 1 || perChunk < 0) return null
            for (chunk in firstChunk until minOf(nextFirst, chunkCount + 1)) {
                out[chunk - 1] = perChunk
            }
        }
        return out
    }

    internal fun u32(bytes: ByteArray, offset: Int): Long {
        return ((bytes[offset].toLong() and 0xFF) shl 24) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 8) or
            (bytes[offset + 3].toLong() and 0xFF)
    }

    internal fun u64(bytes: ByteArray, offset: Int): Long {
        var value = 0L
        for (i in 0 until 8) value = (value shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return value
    }

    internal fun ascii(bytes: ByteArray, offset: Int, length: Int): String {
        val chars = CharArray(length)
        for (i in 0 until length) chars[i] = (bytes[offset + i].toInt() and 0xFF).toChar()
        return String(chars)
    }
}
