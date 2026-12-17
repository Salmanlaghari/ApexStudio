package com.apexstudio.app.data.packs.download

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.CRC32
import java.util.zip.Inflater

/**
 * Bundled preview catalogs (Prince, 17 Dec 2026: "Dekhane mein Sab Aaye
 * blure type, download Karen Tu Useable look mein aajye").
 *
 * Every on-demand pack item is visible BEFORE download: assets/pack-previews
 * carries a catalog (id/name/category/file + zip entry location) and sprite
 * sheets of real thumbnails generated from the actual pack zips (whose
 * SHA-256 match the pinned pack hashes). Locked tiles show the thumbnail
 * blurred with a download badge; tapping downloads ONLY that item.
 *
 * Item-wise download: each pack is one zip on Drive, and Drive honours HTTP
 * Range (206 verified 17 Dec 2026). The catalog pins each entry's raw
 * DEFLATE stream offset/size/CRC inside that zip, so one item = one Range
 * GET + inflate + size/CRC verify. No whole-pack download is forced; the
 * full-pack "Download all" remains as a manual option and fallback.
 */
@Serializable
data class PreviewEntry(
    val file: String,
    val off: Long,
    val csize: Long,
    val size: Long,
    val crc: Long
)

@Serializable
data class PreviewItem(
    val id: String,
    val name: String,
    val category: String,
    val file: String,
    val kind: String = "",
    val tags: List<String> = emptyList(),
    val off: Long,
    val csize: Long,
    val size: Long,
    val crc: Long
) {
    fun entry(): PreviewEntry = PreviewEntry(file, off, csize, size, crc)
}

@Serializable
data class PreviewCatalog(
    val pack: String,
    val cell: Int,
    val cols: Int,
    val sheets: List<String>,
    val items: List<PreviewItem>
)

@Serializable
data class MegaFilterItem(
    val id: String,
    val name: String,
    val category: String,
    val file: String,
    val tags: List<String> = emptyList(),
    val off: Long,
    val csize: Long,
    val size: Long,
    val crc: Long
) {
    fun entry(): PreviewEntry = PreviewEntry(file, off, csize, size, crc)
}

@Serializable
data class MegaTemplateItem(
    val id: String,
    val name: String,
    val category: String,
    val apexpreset: String = "",
    val timeline: String = "",
    val luts: List<String> = emptyList(),
    val clips: Int = 0,
    val durationMs: Long = 0L,
    val entries: List<PreviewEntry> = emptyList()
)

@Serializable
data class MegaPreviewCatalog(
    val pack: String,
    val cell: Int,
    val cols: Int,
    val sheets: List<String>,
    val filters: List<MegaFilterItem>,
    val templates: List<MegaTemplateItem>
)

object PackPreviewCatalogs {
    private const val DIR = "pack-previews"
    private val json = Json { ignoreUnknownKeys = true }

    @Volatile private var stickersCache: PreviewCatalog? = null
    @Volatile private var textCache: PreviewCatalog? = null
    @Volatile private var megaCache: MegaPreviewCatalog? = null

    /** Disk IO — call off the main thread. Null on any failure, never throws. */
    fun stickers(context: Context): PreviewCatalog? =
        stickersCache ?: load(context, "stickers749.json") {
            json.decodeFromString(PreviewCatalog.serializer(), it)
        }.also { stickersCache = it }

    fun text(context: Context): PreviewCatalog? =
        textCache ?: load(context, "textpack.json") {
            json.decodeFromString(PreviewCatalog.serializer(), it)
        }.also { textCache = it }

    fun mega(context: Context): MegaPreviewCatalog? =
        megaCache ?: load(context, "mega.json") {
            json.decodeFromString(MegaPreviewCatalog.serializer(), it)
        }.also { megaCache = it }

    private fun <T> load(context: Context, name: String, parse: (String) -> T): T? = try {
        context.assets.open("$DIR/$name").bufferedReader().use { parse(it.readText()) }
    } catch (e: Exception) {
        Log.w("PackPreviewCatalogs", "Preview catalog $name unreadable", e)
        null
    }
}

object ZipItemDownloader {
    private const val TAG = "ZipItemDownloader"

    /** True when this single item file is already on disk at full size. Disk IO. */
    fun isEntryDownloaded(context: Context, packId: String, entry: PreviewEntry): Boolean = try {
        val dest = File(PackManager.packDir(context, packId), entry.file)
        dest.isFile && dest.length() == entry.size
    } catch (_: Exception) {
        false
    }

    /**
     * Download ONE zip entry via HTTP Range, verify size+CRC, write it into
     * the pack dir at its real path. Null on success, message on failure.
     */
    suspend fun downloadEntry(
        context: Context,
        packUrl: String,
        packId: String,
        entry: PreviewEntry,
        onProgress: (percent: Int) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        try {
            if (!isSafeRelativePath(entry.file)) return@withContext "Unsafe item path."
            if (entry.csize <= 0L || entry.size <= 0L || entry.off < 0L) {
                return@withContext "Item catalog entry is invalid."
            }
            val dest = File(PackManager.packDir(context, packId), entry.file)
            if (dest.isFile && dest.length() == entry.size) {
                onProgress(100)
                return@withContext null
            }
            val conn = (URL(packUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Range", "bytes=${entry.off}-${entry.off + entry.csize - 1}")
                setRequestProperty("User-Agent", "ApexStudio-PackItem/1.0")
            }
            try {
                if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    return@withContext "Item download not supported by server " +
                        "(${conn.responseCode}). Use Download all."
                }
                val compressed = ByteArray(entry.csize.toInt())
                var read = 0
                var lastPct = -1
                conn.inputStream.use { input ->
                    while (read < compressed.size) {
                        val n = input.read(compressed, read, compressed.size - read)
                        if (n < 0) break
                        read += n
                        val pct = (read * 100L / entry.csize).toInt().coerceIn(0, 100)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
                if (read.toLong() != entry.csize) {
                    return@withContext "Item download incomplete ($read/${entry.csize} bytes). Retry."
                }
                val data = inflateAndVerify(compressed, entry.size, entry.crc)
                    ?: return@withContext "Item failed verification. Retry download."
                dest.parentFile?.mkdirs()
                val part = File(dest.parentFile, dest.name + ".part")
                part.writeBytes(data)
                if (!part.renameTo(dest)) {
                    part.copyTo(dest, overwrite = true)
                    part.delete()
                }
                onProgress(100)
                null
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Item download failed: ${entry.file}", e)
            e.message?.ifBlank { "Download failed. Check your connection and retry." }
                ?: "Download failed. Check your connection and retry."
        }
    }

    /** Raw-DEFLATE inflate + exact size/CRC check. Null on any mismatch. Pure. */
    internal fun inflateAndVerify(compressed: ByteArray, expectedSize: Long, expectedCrc: Long): ByteArray? {
        if (expectedSize <= 0L || expectedSize > 64L * 1024 * 1024) return null
        val inflater = Inflater(true)
        return try {
            inflater.setInput(compressed)
            val out = ByteArray(expectedSize.toInt())
            var done = 0
            while (done < out.size) {
                val n = inflater.inflate(out, done, out.size - done)
                if (n <= 0) break
                done += n
            }
            if (done.toLong() != expectedSize) return null
            // No trailing garbage beyond the pinned entry.
            if (!inflater.finished() && inflater.inflate(ByteArray(1)) > 0) return null
            val crc = CRC32().apply { update(out) }.value
            if (crc != expectedCrc) null else out
        } catch (_: Exception) {
            null
        } finally {
            inflater.end()
        }
    }

    internal fun isSafeRelativePath(path: String): Boolean {
        if (path.isBlank() || path.startsWith("/") || path.contains('\\')) return false
        return path.split('/').none { it.isBlank() || it == "." || it == ".." }
    }
}
