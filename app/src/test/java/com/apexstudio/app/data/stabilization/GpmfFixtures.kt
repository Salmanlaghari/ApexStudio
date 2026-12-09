package com.apexstudio.app.data.stabilization

import java.io.ByteArrayOutputStream

/**
 * Builders for synthetic GPMF / MP4 fixtures, shared by the parser
 * tests. Everything is constructed byte-by-byte in-test — no binary
 * assets — so the fixtures double as executable format documentation.
 */
object GpmfFixtures {

    /** One KLV element: key + type + size + repeat + payload padded to 4 bytes. */
    fun klv(key: String, type: Char, elemSize: Int, payload: ByteArray): ByteArray {
        val repeat = if (elemSize == 0) payload.size else payload.size / elemSize
        val out = ByteArrayOutputStream()
        out.write(key.toByteArray(Charsets.US_ASCII))
        out.write(type.code)
        out.write(elemSize)
        out.write((repeat shr 8) and 0xFF)
        out.write(repeat and 0xFF)
        out.write(payload)
        val padded = (payload.size + 3) and 3.inv()
        repeat(padded - payload.size) { out.write(0) }
        return out.toByteArray()
    }

    fun shortsBE(values: ShortArray): ByteArray {
        val out = ByteArrayOutputStream()
        for (v in values) {
            out.write((v.toInt() shr 8) and 0xFF)
            out.write(v.toInt() and 0xFF)
        }
        return out.toByteArray()
    }

    fun intBE(value: Int): ByteArray = byteArrayOf(
        ((value shr 24) and 0xFF).toByte(), ((value shr 16) and 0xFF).toByte(),
        ((value shr 8) and 0xFF).toByte(), (value and 0xFF).toByte()
    )

    /**
     * A GPMF sample payload: DEVC { STRM { SIUN, SCAL, GYRO } }.
     * [gyroTriples] are raw int16 LSB triples; [scale] is the SCAL
     * divisor; [unit] is the SIUN unit string ("deg " or "rad ").
     */
    fun gpmfSample(gyroTriples: ShortArray, scale: Int = 100, unit: String = "deg "): ByteArray {
        val siun = klv("SIUN", 'c', 1, unit.toByteArray(Charsets.US_ASCII))
        val scal = klv("SCAL", 'l', 4, intBE(scale))
        val gyro = klv("GYRO", 's', 2, shortsBE(gyroTriples))
        val strm = klv("STRM", 0.toChar(), 0, siun + scal + gyro)
        return klv("DEVC", 0.toChar(), 0, strm)
    }

    fun box(type: String, payload: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(intBE(payload.size + 8))
        out.write(type.toByteArray(Charsets.US_ASCII))
        out.write(payload)
        return out.toByteArray()
    }

    fun fullBox(type: String, payload: ByteArray): ByteArray =
        box(type, byteArrayOf(0, 0, 0, 0) + payload)

    /**
     * Minimal MP4: ftyp, mdat([samples]), moov with one track whose
     * sample-entry type is [entryType]. All samples are in one chunk;
     * [timescale]/[delta] give per-sample timing via stts.
     */
    fun mp4WithMetadataTrack(
        samples: List<ByteArray>,
        entryType: String = "gpmd",
        timescale: Int = 1000,
        delta: Int = 500,
        useCo64: Boolean = false
    ): ByteArray {
        val ftyp = box("ftyp", "isom".toByteArray() + intBE(0) + "isom".toByteArray())
        val mdatPayload = samples.fold(ByteArray(0)) { acc, s -> acc + s }
        val mdat = box("mdat", mdatPayload)
        val firstSampleOffset = (ftyp.size + 8).toLong()

        val mdhd = fullBox("mdhd", intBE(0) + intBE(0) + intBE(timescale) + intBE(delta * samples.size))
        val stsdEntry = intBE(36) + entryType.toByteArray() + ByteArray(28)
        val stsd = fullBox("stsd", intBE(1) + stsdEntry)
        val stts = fullBox("stts", intBE(1) + intBE(samples.size) + intBE(delta))
        val stsc = fullBox("stsc", intBE(1) + intBE(1) + intBE(samples.size) + intBE(0))
        var stszPayload = intBE(0) + intBE(samples.size)
        for (s in samples) stszPayload += intBE(s.size)
        val stsz = fullBox("stsz", stszPayload)
        val offsets = if (useCo64) {
            // co64 entry: one 8-byte offset.
            val payload = intBE(1) + intBE((firstSampleOffset shr 32).toInt()) +
                intBE(firstSampleOffset.toInt())
            fullBox("co64", payload)
        } else {
            fullBox("stco", intBE(1) + intBE(firstSampleOffset.toInt()))
        }
        val stbl = box("stbl", stsd + stts + stsc + stsz + offsets)
        val minf = box("minf", stbl)
        val mdia = box("mdia", mdhd + minf)
        val trak = box("trak", mdia)
        val moov = box("moov", trak)
        return ftyp + mdat + moov
    }
}
