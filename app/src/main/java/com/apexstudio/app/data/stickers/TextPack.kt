// app/src/main/java/com/apexstudio/app/data/stickers/TextPack.kt
package com.apexstudio.app.data.stickers

import android.content.Context
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

object TextPack {
    // Single place to change the Drive link / size / sha for the text pack.
    const val PACK_ID = "apex-text-pack"
    const val PACK_URL = "https://drive.usercontent.google.com/download?id=1hv3sF5HdgPmmznwysbO-SaDVFn3ehelH&export=download&confirm=t"
    const val PACK_SIZE_BYTES = 51151258L
    const val PACK_SHA256 = "46b0f18ce31ad96531fae57349b0e17a5f91580b12ccaa7b5c044cedb245a4b4"
    const val EXPECTED_COUNT = 1878
    const val PACK_VERSION = 1

    @Serializable
    data class Item(
        val id: String,
        val name: String,
        val category: String,
        val file: String,
        val tags: List<String> = emptyList(),
        val kind: String = "badges"
    )

    @Serializable
    private data class PackJson(
        val pack: String? = null,
        val version: Int? = null,
        val size: Long? = null,
        val format: String? = null,
        val count: Int? = null,
        val items: List<Item> = emptyList()
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun parsePackJson(text: String): List<Item> {
        return json.decodeFromString(PackJson.serializer(), text).items
    }

    fun verify(dir: File, items: List<Item>): String? {
        val seen = HashSet<String>()
        val seenFiles = HashSet<String>()
        for (item in items) {
            if (item.id.isBlank() || item.name.isBlank() || item.category.isBlank()) {
                return "Blank id/name/category for item ${item.id}"
            }
            if (!seen.add(item.id)) return "Duplicate item id: ${item.id}"
            if (!seenFiles.add(item.file)) return "Duplicate item file: ${item.file}"
        }
        for (item in items) {
            if (isUnsafePath(item.file)) return "Unsafe path for item ${item.id}: ${item.file}"
        }
        if (items.size != EXPECTED_COUNT) return "Expected $EXPECTED_COUNT items but found ${items.size}"
        val base = try { dir.canonicalFile } catch (e: Exception) { dir }
        for (item in items) {
            val file = File(dir, item.file)
            val canonical = try { file.canonicalFile } catch (e: Exception) { file }
            if (!canonical.path.startsWith(base.path + File.separator) && canonical != base) {
                return "Unsafe path for item ${item.id}: ${item.file}"
            }
            if (!file.isFile) return "Missing file for item ${item.id}: ${item.file}"
            if (file.length() == 0L) return "Empty file for item ${item.id}: ${item.file}"
        }
        return null
    }

    private fun isUnsafePath(path: String): Boolean {
        if (path.isBlank()) return true
        if (path.startsWith("/") || path.startsWith("\\")) return true
        if (path.contains('\\')) return true
        if (path.contains(':')) return true
        val segments = path.split('/')
        if (segments.any { it.isBlank() || it == "." || it == ".." }) return true
        return false
    }

    fun categories(items: List<Item>): List<String> {
        val result = mutableListOf<String>()
        for (item in items) {
            if (item.category !in result) result.add(item.category)
        }
        return result
    }

    fun search(items: List<Item>, query: String): List<Item> {
        val tokens = query.lowercase().trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val haystack = (item.name + " " + item.category + " " + item.kind + " " + item.tags.joinToString(" ")).lowercase()
            tokens.all { it in haystack }
        }
    }

    fun assetPath(item: Item): String = StickerAssetResolver.packUri(PACK_ID, item.file)

    fun remotePack(): PackManifestRepo.RemotePack = PackManifestRepo.RemotePack(
        id = PACK_ID,
        name = "Text Pack",
        description = "1878 text graphics: 960 Text Badges, 864 3D Fonts, 54 3D Stickers.",
        category = "stickers",
        version = PACK_VERSION,
        versionName = PACK_VERSION.toString(),
        sizeBytes = PACK_SIZE_BYTES,
        url = PACK_URL,
        sha256 = PACK_SHA256,
        minAppVersion = "1.0.0",
        entry = "pack.json",
        itemCount = EXPECTED_COUNT,
        payloadType = "text_png_pack_v1",
        entrySha256 = "",
        status = "available"
    )

    fun installedItems(context: Context): List<Item> {
        return try {
            val dir = PackManager.packDir(context, PACK_ID)
            val packFile = File(dir, "pack.json")
            if (!packFile.isFile || packFile.length() == 0L) return emptyList()
            val items = parsePackJson(packFile.readText())
            if (verify(dir, items) != null) return emptyList()
            items
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun itemFile(context: Context, item: Item): File {
        return File(PackManager.packDir(context, PACK_ID), item.file)
    }

    suspend fun download(context: Context, onProgress: (Int) -> Unit = {}): String? {
        var lastPercent = -1
        fun report(downloaded: Long, total: Long) {
            if (total <= 0L) return
            val percent = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
            if (percent != lastPercent) {
                lastPercent = percent
                onProgress(percent)
            }
        }
        return try {
            val pack = remotePack()
            val state = PackManager.downloadAndInstall(context, pack, PackManifestRepo.PackManifestFile(packs = listOf(pack))) { downloaded, total ->
                report(downloaded, total)
            }
            when (state) {
                is PackManager.PackState.Failed -> state.reason.ifBlank { "Download failed" }
                is PackManager.PackState.Downloaded, is PackManager.PackState.UpdateAvailable -> {
                    if (lastPercent != 100) {
                        lastPercent = 100
                        onProgress(100)
                    }
                    val items = withContext(Dispatchers.IO) { installedItems(context) }
                    if (items.size != EXPECTED_COUNT) {
                        withContext(Dispatchers.IO) {
                            try { PackManager.packDir(context, PACK_ID).deleteRecursively() } catch (e: Exception) { }
                        }
                        "Installed pack failed verification (${items.size}/$EXPECTED_COUNT items)"
                    } else {
                        null
                    }
                }
                else -> "Download failed"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message?.ifBlank { "Download failed" } ?: "Download failed"
        }
    }
}
