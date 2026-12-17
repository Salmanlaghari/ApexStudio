package com.apexstudio.app.data.packs.download

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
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
    val crc: Long,
    val method: Int = 8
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
    val crc: Long,
    val method: Int = 8,
    val sha256: String = ""
) {
    fun entry(): PreviewEntry = PreviewEntry(file, off, csize, size, crc, method)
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

    // Cache for manifest item catalogs (lutvol01.json, wallpapersvol01.json)
    // Guarded by synchronized on this object; disk IO, never throws.
    private val manifestCatalogCache = mutableMapOf<String, PreviewCatalog?>()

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

    /**
     * Returns the manifest item catalog for the given packId if it is one of
     * the packs that bundle an item-wise catalog in assets/pack-previews/.
     * Currently supports:
     * - "lut-filters-vol-01" -> "lutvol01.json" (30 .cube filters, DEFLATE)
     * - "apexstudio-wallpapers-vol-01" -> "wallpapersvol01.json" (10 JPG wallpapers, STORED)
     * Returns null for unknown packIds. Cached per packId; disk IO; never throws.
     */
    fun manifestItemCatalog(context: Context, packId: String): PreviewCatalog? {
        val assetName = when (packId) {
            "lut-filters-vol-01" -> "lutvol01.json"
            "apexstudio-wallpapers-vol-01" -> "wallpapersvol01.json"
            else -> return null
        }
        return synchronized(this) {
            manifestCatalogCache.getOrPut(packId) {
                load(context, assetName) {
                    json.decodeFromString(PreviewCatalog.serializer(), it)
                }
            }
        }
    }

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
     *
     * Supports two compression methods:
     * - method == 0 (STORED): downloaded bytes ARE the file bytes. Verify exact size + CRC32, no inflate.
     * - method == 8 (DEFLATE): raw DEFLATE inflate + size/CRC verify (existing behavior).
     * Other methods return an error string.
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
            if (entry.method != 0 && entry.method != 8) {
                return@withContext "Unsupported compression method ${entry.method} for ${entry.file}."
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
                val data = when (entry.method) {
                    0 -> storedAndVerify(compressed, entry.size, entry.crc)
                    8 -> inflateAndVerify(compressed, entry.size, entry.crc)
                    else -> null // Already checked above, but exhaustive when
                } ?: return@withContext "Item failed verification. Retry download."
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

    /**
     * STORED (method 0) verification: the downloaded bytes ARE the file bytes.
     * Verify exact size matches expectedSize and CRC32 matches expectedCrc.
     * Returns the byte array on success, null on any mismatch.
     * Pure function — no I/O, suitable for unit tests.
     */
    internal fun storedAndVerify(data: ByteArray, expectedSize: Long, expectedCrc: Long): ByteArray? {
        if (expectedSize <= 0L || expectedSize > 64L * 1024 * 1024) return null
        if (data.size.toLong() != expectedSize) return null
        val crc = CRC32().apply { update(data) }.value
        if (crc != expectedCrc) return null
        return data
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

/**
 * Manifest item-wise downloads: per-item download + SHA-256 verification +
 * optional partial manifest rewrite (for lut-filters-vol-01).
 */
object ManifestItemDownloads {
    /**
     * Returns the set of item IDs from the catalog that are already downloaded
     * on disk (full size present). Disk IO; call off main thread.
     */
    fun downloadedItemIds(context: Context, packId: String, catalog: PreviewCatalog): Set<String> {
        return catalog.items.filter { item ->
            ZipItemDownloader.isEntryDownloaded(context, packId, item.entry())
        }.map { it.id }.toSet()
    }

    /**
     * Downloads a single manifest item, verifies SHA-256 of the written file,
     * and for lut-filters-vol-01 rewrites a partial manifest.json listing all
     * downloaded items from the catalog.
     *
     * Returns null on success, error message string on failure. Never throws
     * except CancellationException rethrow.
     */
    suspend fun downloadItem(
        context: Context,
        pack: PackManifestRepo.RemotePack,
        catalog: PreviewCatalog,
        item: PreviewItem,
        onProgress: (Int) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        try {
            if (item.sha256.isBlank()) {
                return@withContext "Item catalog is missing its checksum."
            }
            // Download the raw entry (handles both STORED and DEFLATE)
            val downloadError = ZipItemDownloader.downloadEntry(
                context = context,
                packUrl = pack.url,
                packId = pack.id,
                entry = item.entry(),
                onProgress = onProgress
            )
            if (downloadError != null) return@withContext downloadError

            // Verify SHA-256 of the written file against catalog
            if (item.sha256.isBlank()) {
                return@withContext "Item catalog is missing its checksum."
            }
            val dest = File(PackManager.packDir(context, pack.id), item.file)
            val actualHash = sha256Streaming(dest, item.size)
            if (actualHash.lowercase() != item.sha256.lowercase()) {
                dest.delete()
                return@withContext "Checksum mismatch for ${item.file}. Retry download."
            }

            // For lut-filters-vol-01: rewrite partial manifest.json listing only
            // catalog items whose file exists at full size on disk.
            if (pack.id == "lut-filters-vol-01") {
                val manifestFile = File(PackManager.packDir(context, pack.id), "manifest.json")
                val partialManifest = buildPartialLutManifest(context, pack.id, catalog)
                if (partialManifest == null) {
                    return@withContext "Failed to build partial manifest."
                }
                // Atomic write: .part then rename
                val partFile = File(manifestFile.parentFile, manifestFile.name + ".part")
                partFile.writeBytes(partialManifest.toString(2).toByteArray(StandardCharsets.UTF_8))
                if (!partFile.renameTo(manifestFile)) {
                    partFile.copyTo(manifestFile, overwrite = true)
                    partFile.delete()
                }
                // Notify DownloadedLutFilterRepository to refresh its registry
                com.apexstudio.app.data.filter.DownloadedLutFilterRepository.refreshInstalled(context)
            }
            // For wallpapers: no manifest write; consumer verifies per-file SHA
            // against the bundled catalog at use time.

            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ManifestItemDownloads", "downloadItem failed for ${item.file}", e)
            e.message?.ifBlank { "Download failed. Check your connection and retry." }
                ?: "Download failed. Check your connection and retry."
        }
    }

    /**
     * Builds a partial manifest.json for lut-filters-vol-01 containing only
     * items from the catalog that are fully present on disk.
     * Returns JSONObject on success, null on failure.
     */
    private fun buildPartialLutManifest(
        context: Context,
        packId: String,
        catalog: PreviewCatalog
    ): JSONObject? {
        val root = PackManager.packDir(context, packId)
        return try {
            val filtersArray = JSONArray()
            for (item in catalog.items) {
                val file = File(root, item.file)
                if (file.isFile && file.length() == item.size) {
                    val obj = JSONObject()
                    obj.put("id", item.id)
                    obj.put("name", item.name)
                    obj.put("category", item.category)
                    obj.put("file", item.file)
                    obj.put("sizeBytes", item.size)
                    obj.put("sha256", item.sha256.lowercase())
                    filtersArray.put(obj)
                }
            }
            val manifest = JSONObject()
            manifest.put("schemaVersion", 1)
            manifest.put("attribution",
                "Original procedural LUTs generated for ApexStudio; no third-party LUT files were used.")
            manifest.put("filters", filtersArray)
            manifest
        } catch (e: Exception) {
            Log.w("ManifestItemDownloads", "buildPartialLutManifest failed", e)
            null
        }
    }

    /**
     * Streaming SHA-256 computation for a file. Does not load entire file into memory.
     * Returns lowercase hex string.
     */
    private fun sha256Streaming(file: File, expectedSize: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        var totalRead = 0L
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                totalRead += n
                if (totalRead > expectedSize) {
                    // Oversize guard — should not happen since we verified size on download
                    return ""
                }
                digest.update(buffer, 0, n)
            }
        }
        if (totalRead != expectedSize) return ""
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
