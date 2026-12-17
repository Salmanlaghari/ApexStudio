package com.apexstudio.app.data.filter

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.security.MessageDigest

/** Loads verified LUT entries from installed, on-demand filter packs. */
object DownloadedLutFilterRepository {
    const val PAYLOAD_TYPE = "cube_lut_v1"
    const val MEGA_PAYLOAD_TYPE = "mega_cube_v1"
    const val ASSET_PREFIX = "downloaded-lut://"
    private const val TAG = "DownloadedLutFilters"
    private const val MAX_CUBE_BYTES = 1024L * 1024L
    private val SAFE_ID = Regex("[a-z0-9][a-z0-9_-]{0,63}")
    private val SAFE_HASH = Regex("[0-9a-f]{64}")
    private val SAFE_CATEGORY = Regex("[a-zA-Z0-9 &_-]{1,40}")

    /**
     * LUT Vol. 01 also downloads item-wise (Prince, 17 Dec 2026): its partial
     * manifest.json is written by ManifestItemDownloads only after each cube's
     * SHA-256 matched the bundled item catalog, so — like Mega — it registers
     * without an installed-registry entry. Every cube is still re-verified
     * against that hash before it can register or render.
     */
    private const val LUT_FILTERS_VOL_01_ID = "lut-filters-vol-01"

    /** Refreshes the global registry from installed packs present in the current trusted catalog. */
    suspend fun refreshInstalled(
        context: Context,
        catalog: PackManifestRepo.PackManifestFile? = null
    ): Int = withContext(Dispatchers.IO) {
        val fetched = catalog ?: PackManifestRepo.fetchManifest(context)
        // Built-in official Mega Pack is not in the remote catalog; always
        // consider it so its filters survive restarts and catalog refreshes.
        val manifest = if (fetched.packs.any { it.id == com.apexstudio.app.data.packs.OfficialMegaPack.PACK_ID }) fetched
            else fetched.copy(packs = fetched.packs + com.apexstudio.app.data.packs.OfficialMegaPack.remotePack())
        val installedIds = PackManager.installedPackIds(context)
        val presets = manifest.packs
            .filter {
                SAFE_ID.matches(it.id) && it.category == "filters" &&
                    (it.payloadType == PAYLOAD_TYPE || it.payloadType == MEGA_PAYLOAD_TYPE) &&
                    // Mega Pack also registers item-wise downloads: a partial
                    // pack.json (only downloaded filters) is enough, because
                    // every cube is verified against the embedded hash table
                    // below before it can register or render.
                    (it.id in installedIds ||
                        (it.payloadType == MEGA_PAYLOAD_TYPE &&
                            File(PackManager.packDir(context, it.id), "pack.json").isFile) ||
                        (it.id == LUT_FILTERS_VOL_01_ID &&
                            File(PackManager.packDir(context, it.id), "manifest.json").isFile))
            }
            .flatMap { pack -> loadPackPresets(context, pack) }
        FilterManifest.replaceDownloadedPresets(presets)
        presets.size
    }

    /** Resolve and reverify the installed asset each time it enters a render pipeline. */
    fun loadVerifiedLut(context: Context, preset: FilterPreset): FloatArray? {
        return try {
            val (packId, relativePath) = parseAssetUri(preset.asset) ?: return null
            val root = safePackRoot(context, packId) ?: return null
            // Mega item-wise downloads are not in the installed registry;
            // the embedded-hash check below is their verification anchor.
            if (!PackManager.isDownloaded(context, packId) &&
                packId != com.apexstudio.app.data.packs.OfficialMegaPack.PACK_ID &&
                packId != LUT_FILTERS_VOL_01_ID
            ) return null
            val file = resolveUnder(root, relativePath) ?: return null
            val expectedSize = preset.assetSizeBytes ?: return null
            val expectedHash = preset.assetSha256?.lowercase() ?: return null
            if (expectedSize !in 1L..MAX_CUBE_BYTES || file.length() != expectedSize) return null
            if (!SAFE_HASH.matches(expectedHash)) return null
            // Stream the hash verification (fixed-size buffer, byte-count
            // cap enforced while streaming) instead of readBytes() loading
            // the whole file into memory. (PR #231 fix-forward, Kilo
            // CRITICAL 2.) Any mismatch/oversize fails gracefully as null.
            if (sha256Streaming(file, expectedSize) != expectedHash) return null
            parseCube(file)
        } catch (e: Exception) {
            Log.w(TAG, "Downloaded LUT failed verification: ${preset.id}", e)
            null
        }
    }

    private fun loadPackPresets(context: Context, pack: PackManifestRepo.RemotePack): List<FilterPreset> {
        val root = safePackRoot(context, pack.id) ?: return emptyList()
        val entry = resolveUnder(root, pack.entry) ?: return emptyList()
        if (!entry.isFile || entry.length() > 512 * 1024) return emptyList()
        return try {
            val document = JSONObject(entry.readText(Charsets.UTF_8))
            val isMega = pack.payloadType == MEGA_PAYLOAD_TYPE
            if (!isMega) {
                if (document.optInt("schemaVersion") != 1) return emptyList()
                val attribution = document.optString("attribution")
                if (attribution.isBlank() || attribution.length > 300) return emptyList()
            }
            val items = document.optJSONArray("filters") ?: return emptyList()
            // Mega Pack and LUT Vol. 01 may be partial (item-wise downloads):
            // a manifest listing only the downloaded cubes is enough, because
            // each listed cube still must match its SHA-256 below before it
            // can register. Reject empty manifests and lists longer than the
            // catalog declares; other packs keep the exact-count check.
            val mayBePartial = isMega || pack.id == LUT_FILTERS_VOL_01_ID
            if (mayBePartial && items.length() == 0) return emptyList()
            if (pack.itemCount > 0 && items.length() > pack.itemCount) return emptyList()
            if (!mayBePartial && pack.itemCount > 0 && items.length() != pack.itemCount) return emptyList()
            val seen = mutableSetOf<String>()
            buildList {
                for (index in 0 until items.length()) {
                    val item = items.optJSONObject(index) ?: continue
                    val sourceId = item.optString("id")
                    val name = item.optString("name")
                    val category = item.optString("category")
                    val relativePath = item.optString("file")
                    // Mega pack: whole-zip SHA was verified at download; per-file
                    // size/hash are computed here and re-verified on every render.
                    val fileForMeta = resolveUnder(root, relativePath)
                    val size = if (isMega) (fileForMeta?.length() ?: -1L) else item.optLong("sizeBytes", -1L)
                    val hash = if (isMega) {
                        // Expected hash comes from the hash table embedded in
                        // the APK (assets/packs/mega_filter_hashes.json), NOT
                        // from the downloaded file itself; the existing check
                        // below then verifies the file against it.
                        megaExpectedHashes(context)[sourceId] ?: ""
                    } else item.optString("sha256").lowercase()
                    if (!SAFE_ID.matches(sourceId) || !seen.add(sourceId)) continue
                    if (name.isBlank() || name.length > 60 || !SAFE_CATEGORY.matches(category)) continue
                    if (size !in 1L..MAX_CUBE_BYTES || !SAFE_HASH.matches(hash)) continue
                    val file = resolveUnder(root, relativePath) ?: continue
                    if (!file.isFile || file.length() != size) continue
                    // Streaming verification, same as loadVerifiedLut: no
                    // whole-file readBytes() into memory. (Kilo CRITICAL 2.)
                    if (sha256Streaming(file, size) != hash || parseCube(file) == null) continue
                    add(
                        FilterPreset(
                            id = "dl_${pack.id}_$sourceId",
                            name = name,
                            category = category,
                            asset = "$ASSET_PREFIX${pack.id}/$relativePath",
                            assetSha256 = hash,
                            assetSizeBytes = size
                        )
                    )
                }
            }.also { Log.i(TAG, "Verified ${it.size}/${items.length()} LUTs from ${pack.id}") }
        } catch (e: Exception) {
            Log.w(TAG, "Invalid LUT pack entry: ${pack.id}/${pack.entry}", e)
            emptyList()
        }
    }

    @Volatile private var megaHashesCache: Map<String, String>? = null

    /** Embedded expected SHA-256 per Mega Pack filter id (anti-tamper anchor). */
    private fun megaExpectedHashes(context: Context): Map<String, String> {
        megaHashesCache?.let { return it }
        val parsed = try {
            val text = context.assets.open("packs/mega_filter_hashes.json")
                .bufferedReader().readText()
            val obj = JSONObject(text)
            buildMap { obj.keys().forEach { key -> put(key, obj.optString(key).lowercase()) } }
        } catch (e: Exception) {
            Log.w(TAG, "Mega hash table unreadable", e)
            emptyMap()
        }
        megaHashesCache = parsed
        return parsed
    }

    private fun parseAssetUri(uri: String): Pair<String, String>? {
        if (!uri.startsWith(ASSET_PREFIX)) return null
        val rest = uri.removePrefix(ASSET_PREFIX)
        val slash = rest.indexOf('/')
        if (slash <= 0 || slash == rest.lastIndex) return null
        val packId = rest.substring(0, slash)
        val path = rest.substring(slash + 1)
        if (!SAFE_ID.matches(packId)) return null
        return packId to path
    }

    private fun resolveUnder(root: File, relativePath: String): File? {
        if (relativePath.isBlank() || relativePath.length > 240 || relativePath.startsWith('/') || '\\' in relativePath) return null
        if (relativePath.split('/').any { it.isBlank() || it == "." || it == ".." }) return null
        val canonicalRoot = root.canonicalFile
        val file = File(canonicalRoot, relativePath).canonicalFile
        return file.takeIf { it.path.startsWith(canonicalRoot.path + File.separator) }
    }

    private fun safePackRoot(context: Context, packId: String): File? {
        if (!SAFE_ID.matches(packId)) return null
        val packsRoot = PackManager.packsRoot(context).canonicalFile
        val packRoot = File(packsRoot, packId).canonicalFile
        return packRoot.takeIf { it.parentFile == packsRoot && it.isDirectory }
    }

    /** Parse a `.cube` file by streaming it through the parser; the raw bytes are never fully resident. */
    private fun parseCube(file: File): FloatArray? {
        if (!file.isFile || file.length() !in 1L..MAX_CUBE_BYTES) return null
        val values = try {
            file.inputStream().use { stream -> parseCube(stream) }
        } catch (_: Exception) {
            null
        } ?: return null
        val size = (2..33).firstOrNull { it * it * it * 3 == values.size } ?: return null
        if (values.any { !it.isFinite() || it !in 0f..1f }) return null
        return values
    }

    private fun parseCube(stream: InputStream): FloatArray? = try {
        CubeLutParser.parse(BufferedReader(InputStreamReader(stream, Charsets.UTF_8)))
    } catch (_: Exception) {
        null
    }

    /**
     * SHA-256 of [file] computed by streaming in [STREAM_BUFFER_BYTES]
     * chunks. Returns null — a graceful verification failure, never a
     * crash — when the streamed byte count does not equal [expectedSize]
     * or exceeds [MAX_CUBE_BYTES] (the size cap is enforced *during* the
     * read, so an oversized file is rejected without being fully read).
     * This replaces the previous whole-file `readBytes()` hashing, which
     * held the entire LUT in memory. (PR #231 fix-forward, Kilo CRITICAL 2.)
     */
    private fun sha256Streaming(file: File, expectedSize: Long): String? {
        if (expectedSize !in 1L..MAX_CUBE_BYTES) return null
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        var oversized = false
        try {
            file.inputStream().use { stream ->
                val buffer = ByteArray(STREAM_BUFFER_BYTES)
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_CUBE_BYTES || total > expectedSize) {
                        oversized = true
                        break
                    }
                    digest.update(buffer, 0, read)
                }
            }
        } catch (_: Exception) {
            return null
        }
        if (oversized || total != expectedSize) return null
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private const val STREAM_BUFFER_BYTES = 8 * 1024

    /** The sane size cap enforced while streaming; exposed so tests can pin the rejection boundary. */
    @VisibleForTesting
    const val MAX_CUBE_BYTES_FOR_TESTING: Long = MAX_CUBE_BYTES

    @VisibleForTesting
    fun sha256StreamingForTesting(file: File, expectedSize: Long): String? =
        sha256Streaming(file, expectedSize)
}
