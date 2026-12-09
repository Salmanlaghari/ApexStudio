package com.apexstudio.app.data.stabilization

import kotlin.math.PI

/** One gyro reading: angular velocity in rad/s at [timeUs] (source media time). */
data class GyroSample(
    val timeUs: Long,
    val xRadPerSec: Float,
    val yRadPerSec: Float,
    val zRadPerSec: Float
)

/**
 * Seam for gyro metadata formats. A parser returns the track's gyro
 * samples in ascending time order, or null when the source has no
 * usable gyro data. Parsers never throw. [isActive] is polled between
 * samples so a cancelled analysis stops promptly.
 */
interface GyroTrackParser {
    fun parse(source: ByteSource, isActive: () -> Boolean = { true }): List<GyroSample>?
}

/**
 * GoPro GPMF parser — the first (and currently only) supported gyro
 * format.
 *
 * Locates the MP4 `gpmd` track with [Mp4BoxScanner], then decodes each
 * sample's GPMF KLV stream: elements are `key(4) + type(1) + size(1) +
 * repeat(2, BE) + payload(size × repeat, padded to 4 bytes)`. The
 * parser recurses into `DEVC`/`STRM` containers and reads, from the
 * first stream that has both:
 * - `GYRO`: signed 16-bit triples (x, y, z), raw LSB values;
 * - `SCAL`: divisor converting LSB to physical units (int16/int32/float);
 * - `SIUN`: unit string — "rad " means values are already rad/s,
 *   anything else (incl. the GPMF default "deg ") is treated as deg/s
 *   and converted.
 *
 * Multiple gyro triples inside one MP4 sample are spread evenly over
 * that sample's duration (from `stts`). Any malformation discards the
 * affected sample; if no sample yields gyro data the result is null.
 */
class GpmfGyroTrackParser : GyroTrackParser {

    override fun parse(source: ByteSource, isActive: () -> Boolean): List<GyroSample>? {
        val table = Mp4BoxScanner.findTrackTable(source, "gpmd") ?: return null
        val out = ArrayList<GyroSample>()
        for (index in 0 until table.sampleCount) {
            if (!isActive()) return null
            val size = table.sampleSizes[index]
            if (size <= 0) continue
            val offset = table.sampleOffsets[index]
            if (offset < 0 || offset + size > source.size) continue
            val bytes = try {
                source.read(offset, size)
            } catch (e: Exception) {
                continue
            }
            val readings = parseSample(bytes) ?: continue
            val startUs = table.sampleTimesUs[index]
            val durationUs = table.sampleDurationUs(index)
            for (i in readings.indices) {
                val t = if (readings.size <= 1 || durationUs <= 0L) startUs
                else startUs + durationUs * i / readings.size
                out.add(GyroSample(t, readings[i].first, readings[i].second, readings[i].third))
            }
        }
        if (out.size < 2) return null
        out.sortBy { it.timeUs }
        return out
    }

    /** Parses one GPMF sample payload into scaled rad/s triples, or null. */
    internal fun parseSample(bytes: ByteArray): List<Triple<Float, Float, Float>>? {
        return findGyroStream(bytes, 0, bytes.size)
    }

    private class StreamData(
        val gyroRaw: ShortArray,
        val scale: Float,
        val unitIsRad: Boolean
    )

    /**
     * Walks one KLV container level. DEVC recurses; the first STRM that
     * contains a valid GYRO+SCAL pair wins; other elements are skipped.
     */
    private fun findGyroStream(bytes: ByteArray, start: Int, end: Int): List<Triple<Float, Float, Float>>? {
        var pos = start
        while (pos + 8 <= end) {
            val key = Mp4BoxScanner.ascii(bytes, pos, 4)
            val type = bytes[pos + 4].toInt()
            val elemSize = bytes[pos + 5].toInt() and 0xFF
            val repeat = ((bytes[pos + 6].toInt() and 0xFF) shl 8) or (bytes[pos + 7].toInt() and 0xFF)
            // Container elements (type 0: DEVC/STRM) carry their total
            // payload byte length in the repeat field, per the GPMF spec.
            val payloadSize = if (type == 0) repeat else elemSize * repeat
            val payloadStart = pos + 8
            if (payloadStart + payloadSize > end) return null
            when (key) {
                "DEVC" -> findGyroStream(bytes, payloadStart, payloadStart + payloadSize)?.let { return it }
                "STRM" -> parseStream(bytes, payloadStart, payloadStart + payloadSize)
                    ?.let { return toReadings(it) }
            }
            val padded = (payloadSize + 3) and 3.inv()
            if (padded <= 0 && payloadSize > 0) return null
            pos = payloadStart + padded
        }
        return null
    }

    private fun parseStream(bytes: ByteArray, start: Int, end: Int): StreamData? {
        var pos = start
        var gyro: ShortArray? = null
        var scale: Float? = null
        var unitIsRad = false
        while (pos + 8 <= end) {
            val key = Mp4BoxScanner.ascii(bytes, pos, 4)
            val type = bytes[pos + 4].toInt().toChar()
            val elemSize = bytes[pos + 5].toInt() and 0xFF
            val repeat = ((bytes[pos + 6].toInt() and 0xFF) shl 8) or (bytes[pos + 7].toInt() and 0xFF)
            val payloadSize = elemSize * repeat
            val payloadStart = pos + 8
            if (payloadStart + payloadSize > end) break
            when (key) {
                "GYRO" -> if (type == 's' && elemSize == 2 && repeat >= 3) {
                    val values = ShortArray(repeat)
                    for (i in 0 until repeat) {
                        val o = payloadStart + i * 2
                        values[i] = (((bytes[o].toInt() and 0xFF) shl 8) or
                            (bytes[o + 1].toInt() and 0xFF)).toShort()
                    }
                    gyro = values
                }
                "SCAL" -> scale = readScalar(bytes, payloadStart, type, elemSize)
                "SIUN" -> {
                    val unit = Mp4BoxScanner.ascii(bytes, payloadStart, minOf(payloadSize, 4))
                    unitIsRad = unit.startsWith("rad")
                }
            }
            val padded = (payloadSize + 3) and 3.inv()
            if (padded <= 0 && payloadSize > 0) break
            pos = payloadStart + padded
        }
        val g = gyro ?: return null
        val s = scale ?: return null
        if (s == 0f || !s.isFinite()) return null
        return StreamData(g, s, unitIsRad)
    }

    private fun readScalar(bytes: ByteArray, offset: Int, type: Char, elemSize: Int): Float? {
        return when (type) {
            's' -> if (elemSize == 2) {
                (((bytes[offset].toInt() and 0xFF) shl 8) or
                    (bytes[offset + 1].toInt() and 0xFF)).toShort().toFloat()
            } else null
            'l' -> if (elemSize == 4) Mp4BoxScanner.u32(bytes, offset).let {
                // SCAL is signed int32 in GPMF; reinterpret the unsigned read.
                (if (it >= 0x8000_0000L) it - 0x1_0000_0000L else it).toFloat()
            } else null
            'f' -> if (elemSize == 4) {
                Float.fromBits(Mp4BoxScanner.u32(bytes, offset).toInt())
            } else null
            else -> null
        }
    }

    private fun toReadings(stream: StreamData): List<Triple<Float, Float, Float>>? {
        val raw = stream.gyroRaw
        if (raw.size < 3) return null
        val factor = (if (stream.unitIsRad) 1.0 else PI / 180.0).toFloat() / stream.scale
        val out = ArrayList<Triple<Float, Float, Float>>(raw.size / 3)
        var i = 0
        while (i + 2 <= raw.lastIndex) {
            val x = raw[i] * factor
            val y = raw[i + 1] * factor
            val z = raw[i + 2] * factor
            if (x.isFinite() && y.isFinite() && z.isFinite()) out.add(Triple(x, y, z))
            i += 3
        }
        return out.ifEmpty { null }
    }
}
