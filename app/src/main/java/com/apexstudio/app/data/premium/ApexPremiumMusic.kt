package com.apexstudio.app.data.premium

import android.content.Context
import com.apexstudio.app.data.audio.FreeRoyaltyMusic
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Real, network-free music for exactly 10s / 15s / 30s projects.
 *
 * The old catalog used 16–20s synthesized WAVs behind 4–8s timelines and
 * (worse) let long timelines run past the end of the audio. That produced a
 * silent tail and made the composition clock look stalled.
 *
 * Here the base royalty WAV (FreeRoyaltyMusic.getTrackFile) is looped at the
 * PCM level into a NEW WAV whose duration is EXACTLY [targetMs]. A short
 * equal-power crossfade at every loop join removes the click. No binary asset
 * is shipped: the file is generated on device from real PCM, in a .kt file.
 */
object ApexPremiumMusic {

    private const val SAMPLE_RATE = 44_100
    private const val CHANNELS = 2
    private const val BITS = 16
    private const val BYTES_PER_FRAME = CHANNELS * BITS / 8
    private const val HEADER_BYTES = 44
    /** 12 ms equal-power crossfade at each loop join. */
    private const val CROSSFADE_FRAMES = (SAMPLE_RATE * 0.012).toInt()

    /**
     * Returns a WAV file whose playable duration is exactly [targetMs].
     * The result is cached by (track id, targetMs) so repeated taps on the
     * same template never regenerate audio on the main thread.
     */
    fun ensureExactWav(context: Context, trackId: String, targetMs: Long): File {
        require(targetMs > 0L) { "Target duration must be positive" }
        val track = FreeRoyaltyMusic.CATALOG.firstOrNull { it.id == trackId }
            ?: error("Unknown royalty track $trackId")
        val dir = File(context.filesDir, "template-music").apply { mkdirs() }
        val out = File(dir, "apex_premium_${trackId}_${targetMs}ms.wav")
        if (out.isFile && out.length() == expectedFileBytes(targetMs)) return out
        val pcm = runCatching {
            readPcm(FreeRoyaltyMusic.getTrackFile(context, track))
        }.getOrElse {
            // Stale/corrupt base cache (Prince RIFF/WAVE bug): drop
            // it and regenerate once instead of failing prepare.
            File(context.cacheDir, "royalty_${trackId}.wav").delete()
            // Kilo #563: second failure surfaces as one clear
            // prepare error; Home catches it into its dialog.
            runCatching {
                readPcm(FreeRoyaltyMusic.getTrackFile(context, track))
            }.getOrElse { error("Template music tayyar nahi ho saki, dobara try karo") }
        }
        val targetFrames = (targetMs * SAMPLE_RATE / 1000L).toInt()
        val looped = loopWithCrossfade(pcm, targetFrames)
        val tmp = File(dir, out.name + "." + java.util.UUID.randomUUID() + ".tmp")
        writeWav(tmp, looped, targetFrames)
        if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
        check(out.length() == expectedFileBytes(targetMs)) { "Exact WAV size mismatch" }
        return out
    }

    fun expectedFileBytes(targetMs: Long): Long {
        val frames = targetMs * SAMPLE_RATE / 1000L
        return HEADER_BYTES + frames * BYTES_PER_FRAME
    }

    /** Reads standard 16-bit PCM after the 44-byte RIFF/WAVE header. */
    private fun readPcm(file: File): ShortArray {
        require(file.isFile && file.length() > HEADER_BYTES) { "Base WAV is missing" }
        val bytes = ByteArray((file.length() - HEADER_BYTES).toInt())
        FileInputStream(file).use { fis ->
            val header = ByteArray(HEADER_BYTES)
            require(fis.read(header) == HEADER_BYTES) { "Truncated WAV header" }
            require(String(header, 0, 4, Charsets.US_ASCII) == "RIFF" &&
                String(header, 8, 12, Charsets.US_ASCII) == "WAVE") { "Not a RIFF/WAVE file" }
            var read = 0
            while (read < bytes.size) {
                val n = fis.read(bytes, read, bytes.size - read)
                if (n <= 0) break
                read += n
            }
            require(read == bytes.size) { "Truncated PCM data" }
        }
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = ShortArray(bytes.size / 2)
        buf.asShortBuffer().get(out)
        return out
    }

    /**
     * Repeats [pcm] until exactly [targetFrames] frames exist. At each join,
     * the last [CROSSFADE_FRAMES] frames of the previous copy are blended with
     * the first frames of the next copy using an equal-power curve so the loop
     * stays musically continuous (no pop, no sudden silence).
     */
    internal fun loopWithCrossfade(pcm: ShortArray, targetFrames: Int): ShortArray {
        require(pcm.isNotEmpty() && pcm.size % CHANNELS == 0) { "Bad PCM alignment" }
        val baseFrames = pcm.size / CHANNELS
        require(baseFrames > CROSSFADE_FRAMES * 2) { "Base WAV too short to loop" }
        val out = ShortArray(targetFrames * CHANNELS)
        val first = minOf(baseFrames, targetFrames)
        for (f in 0 until first) {
            for (c in 0 until CHANNELS) out[f * CHANNELS + c] = pcm[f * CHANNELS + c]
        }
        var written = first
        while (written < targetFrames) {
            // Overlap-add: blend the head of the new copy INTO the tail that is
            // already written, so no silence or transient appears at the join.
            val overlap = minOf(CROSSFADE_FRAMES, written, targetFrames - written)
            if (overlap > 0) {
                for (f in 0 until overlap) {
                    val t = f.toFloat() / overlap
                    val a = kotlin.math.cos(t * Math.PI.toFloat() / 2f)
                    val b = kotlin.math.sin(t * Math.PI.toFloat() / 2f)
                    for (c in 0 until CHANNELS) {
                        val idx = (written - overlap + f) * CHANNELS + c
                        val prev = out[idx].toInt()
                        val src = pcm[f * CHANNELS + c].toInt()
                        out[idx] = (prev * a + src * b).toInt().coerceIn(-32768, 32767).toShort()
                    }
                }
            }
            val append = minOf(baseFrames - overlap, targetFrames - written)
            for (f in 0 until append) {
                for (c in 0 until CHANNELS) {
                    val srcFrame = (overlap + f).coerceAtMost(baseFrames - 1)
                    out[(written + f) * CHANNELS + c] = pcm[srcFrame * CHANNELS + c]
                }
            }
            written += append
        }
        return out
    }

    private fun writeWav(out: File, pcm: ShortArray, frames: Int) {
        val dataBytes = frames * BYTES_PER_FRAME
        FileOutputStream(out).use { fos ->
            val h = ByteBuffer.allocate(HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            h.put("RIFF".toByteArray(Charsets.US_ASCII))
            h.putInt(36 + dataBytes)
            h.put("WAVE".toByteArray(Charsets.US_ASCII))
            h.put("fmt ".toByteArray(Charsets.US_ASCII))
            h.putInt(16)
            h.putShort(1) // PCM
            h.putShort(CHANNELS.toShort())
            h.putInt(SAMPLE_RATE)
            h.putInt(SAMPLE_RATE * BYTES_PER_FRAME)
            h.putShort(BYTES_PER_FRAME.toShort())
            h.putShort(BITS.toShort())
            h.put("data".toByteArray(Charsets.US_ASCII))
            h.putInt(dataBytes)
            fos.write(h.array())
            val body = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            body.asShortBuffer().put(pcm)
            fos.write(body.array())
            fos.flush()
        }
        require(out.length() == HEADER_BYTES + dataBytes.toLong()) { "WAV size mismatch" }
    }
}
