package com.apexstudio.app.data.stickers

import android.content.Context
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import java.io.File

object Sticker749Pack {

    // Single place to change Drive link/size/sha.
    const val PACK_ID = "apex-stickers-749"
    const val PACK_URL = "https://drive.usercontent.google.com/download?id=1JmkDH2hF-Atr3giiiaApO-aCBVOWeCQr&export=download&confirm=t"
    const val PACK_SIZE_BYTES = 26263977L
    const val PACK_SHA256 = "cc44aee3ab9d1d6d82090b5d69907f2ae98af6b91895ce947e97762d4d7a2ee1"
    const val EXPECTED_COUNT = 749
    const val PACK_VERSION = 2

    @Serializable
    data class Item(
        val id: String,
        val name: String,
        val category: String,
        val file: String,
        val tags: List<String> = emptyList(),
        val kind: String = "vector"
    )

    @Serializable
    private data class PackJson(
        val pack: String = "",
        val version: Int = 0,
        val size: Int = 0,
        val format: String = "",
        val count: Int = 0,
        val items: List<Item> = emptyList()
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun parsePackJson(text: String): List<Item> {
        val parsed = json.decodeFromString<PackJson>(text)
        return parsed.items
    }

    fun verify(dir: File, items: List<Item>): String? {
        if (items.size != EXPECTED_COUNT) {
            return "Expected $EXPECTED_COUNT stickers but found ${items.size}"
        }
        val seenIds = HashSet<String>(items.size)
        for (item in items) {
            if (!seenIds.add(item.id)) {
                return "Duplicate sticker id: ${item.id}"
            }
        }
        for (item in items) {
            if (isUnsafePath(item.file)) {
                return "Unsafe sticker file path for id ${item.id}: ${item.file}"
            }
        }
        for (item in items) {
            val file = File(dir, item.file)
            if (!file.exists()) {
                return "Missing sticker file for id ${item.id}: ${item.file}"
            }
            if (!file.isFile || file.length() == 0L) {
                return "Empty sticker file for id ${item.id}: ${item.file}"
            }
        }
        return null
    }

    private fun isUnsafePath(path: String): Boolean {
        if (path.isBlank()) return true
        if (path.contains('\\')) return true
        if (path.startsWith("/") || path.startsWith("\\")) return true
        if (File(path).isAbsolute) return true
        val segments = path.split('/', '\\')
        if (segments.any { it == ".." || it == "." }) return true
        if (segments.any { it.isBlank() }) return true
        return false
    }

    fun categories(items: List<Item>): List<String> {
        val result = LinkedHashSet<String>()
        for (item in items) {
            result.add(item.category)
        }
        return result.toList()
    }

    fun search(items: List<Item>, query: String): List<Item> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val haystack = lowercaseHaystack(item)
            tokens.all { token -> haystack.contains(token) }
        }
    }

    private fun lowercaseHaystack(item: Item): String {
        return buildString {
            append(item.name); append(' ')
            append(item.category); append(' ')
            append(item.kind); append(' ')
            append(item.tags.joinToString(" "))
        }.lowercase()
    }

    fun assetPath(item: Item): String =
        StickerAssetResolver.packUri(PACK_ID, item.file)

    fun remotePack(): PackManifestRepo.RemotePack =
        PackManifestRepo.RemotePack(
            id = PACK_ID,
            name = "749 Stickers",
            description = "749 sticker pack containing 740 vector stickers and 9 Premium AI stickers.",
            category = "stickers",
            version = PACK_VERSION,
            versionName = PACK_VERSION.toString(),
            sizeBytes = PACK_SIZE_BYTES,
            url = PACK_URL,
            sha256 = PACK_SHA256,
            entry = "pack.json",
            itemCount = EXPECTED_COUNT,
            payloadType = "sticker_png_pack_v1"
        )

    fun installedItems(context: Context): List<Item> {
        return try {
            // Disk I/O: callers invoke this off the main thread.
            val dir = PackManager.packDir(context, PACK_ID)
            val packFile = File(dir, "pack.json")
            if (!packFile.isFile || packFile.length() == 0L) {
                emptyList()
            } else {
                val items = parsePackJson(packFile.readText())
                if (verify(dir, items) != null) emptyList() else items
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun itemFile(context: Context, item: Item): File =
        File(PackManager.packDir(context, PACK_ID), item.file)

    suspend fun download(
        context: Context,
        onProgress: (done: Long, total: Long) -> Unit
    ): String? {
        return try {
            val pack = remotePack()
            var lastPct = -1
            val state = PackManager.downloadAndInstall(
                context,
                pack,
                PackManifestRepo.PackManifestFile(packs = listOf(pack))
            ) { done, total ->
                // Engine callbacks arrive per chunk; forward only whole-percent changes.
                val pct = if (total > 0) (done * 100 / total).toInt() else -1
                if (pct != lastPct) { lastPct = pct; onProgress(done, total) }
            }
            when (state) {
                is PackManager.PackState.Downloaded,
                is PackManager.PackState.UpdateAvailable -> {
                    val items = installedItems(context)
                    if (items.size == EXPECTED_COUNT) {
                        null
                    } else {
                        // Awaited synchronous cleanup: PackManager.delete() is
                        // fire-and-forget, and an immediate retry into the same
                        // directory could race its background deletion.
                        withContext(Dispatchers.IO) {
                            PackManager.packDir(context, PACK_ID).deleteRecursively()
                        }
                        "Downloaded pack failed verification: expected $EXPECTED_COUNT stickers but found ${items.size}"
                    }
                }
                is PackManager.PackState.Failed ->
                    state.reason.ifBlank { "Download failed" }
                is PackManager.PackState.Downloading ->
                    "Download did not complete"
                else ->
                    "Pack download did not complete: ${state::class.simpleName}"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message?.ifBlank { "Download failed" } ?: "Download failed"
        }
    }
}
