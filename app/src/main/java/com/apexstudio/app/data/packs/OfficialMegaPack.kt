package com.apexstudio.app.data.packs

import android.content.Context
import android.util.Log
import com.apexstudio.app.data.filter.DownloadedLutFilterRepository
import com.apexstudio.app.data.megapack.MegaPreset
import com.apexstudio.app.data.megapack.MegaPresetIO
import com.apexstudio.app.data.megapack.UserPresetRepository
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PackManifestRepo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

object OfficialMegaPack {
    const val PACK_ID = "apex-mega-pack"
    const val PACK_URL = "https://drive.usercontent.google.com/download?id=1JI16tN1FCCy2DNm2daF5uUIrF9sxe9Km&export=download&confirm=t"
    const val PACK_SIZE_BYTES = 20771394L
    const val PACK_SHA256 = "8009bc37ee1978c2994ddd4848addc127ce4e048a9c5a6558c1a440b168ae440"
    const val FILTER_COUNT = 592
    const val TEMPLATE_COUNT = 125
    const val PAYLOAD_TYPE = "mega_cube_v1"
    const val FIRST_TEMPLATE_ID = "tpl_0001_beat_sync_01"

    fun remotePack(): PackManifestRepo.RemotePack = PackManifestRepo.RemotePack(
        id = PACK_ID,
        name = "Mega Pack",
        description = "592 filters and 125 templates.",
        category = "filters",
        version = 1,
        versionName = "1.0.0",
        sizeBytes = PACK_SIZE_BYTES,
        url = PACK_URL,
        sha256 = PACK_SHA256,
        minAppVersion = "1.0.0",
        entry = "pack.json",
        itemCount = FILTER_COUNT,
        payloadType = PAYLOAD_TYPE,
        entrySha256 = "",
        status = "available"
    )

    fun isInstalled(context: Context): Boolean {
        return try {
            PackManager.isDownloaded(context, PACK_ID) &&
                File(PackManager.packDir(context, PACK_ID), "pack.json").isFile
        } catch (_: Exception) {
            false
        }
    }

    suspend fun download(context: Context, onProgress: (Int) -> Unit): String? {
        val pack = remotePack()
        val catalog = PackManifestRepo.PackManifestFile(packs = listOf(pack))
        var lastPercent = -1
        return try {
            val state = PackManager.downloadAndInstall(
                context = context,
                pack = pack,
                catalog = catalog,
                onProgress = { downloaded, total ->
                    val percent = if (total > 0L) {
                        ((downloaded * 100L) / total)
                            .coerceIn(0L, 100L)
                            .toInt()
                    } else {
                        0
                    }
                    if (percent != lastPercent) {
                        lastPercent = percent
                        onProgress(percent)
                    }
                }
            )
            when (state) {
                is PackManager.PackState.Downloaded, is PackManager.PackState.UpdateAvailable -> {
                    if (lastPercent != 100) {
                        lastPercent = 100
                        onProgress(100)
                    }
                    // Full catalog (null) so other downloaded LUT packs stay
                    // registered; refreshInstalled injects this pack itself.
                    DownloadedLutFilterRepository.refreshInstalled(context, null)
                    val registered = com.apexstudio.app.data.filter.FilterManifest
                        .downloadedPresets().count { it.id.startsWith("dl_${PACK_ID}_") }
                    val templates = try {
                        withContext(Dispatchers.IO) { installTemplates(context) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w("OfficialMegaPack", "Template install failed", e)
                        0
                    }
                    if (registered == FILTER_COUNT && templates == TEMPLATE_COUNT) {
                        null
                    } else {
                        // Partial/corrupt install: clean up so the UI offers
                        // a real retry instead of a broken "installed" pack.
                        withContext(Dispatchers.IO) {
                            PackManager.packDir(context, PACK_ID).deleteRecursively()
                        }
                        DownloadedLutFilterRepository.refreshInstalled(context, null)
                        "Pack verification failed ($registered/$FILTER_COUNT filters, " +
                            "$templates/$TEMPLATE_COUNT templates). Please retry download."
                    }
                }
                is PackManager.PackState.Failed -> state.reason.ifBlank { "Download failed." }
                else -> "Download failed."
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("OfficialMegaPack", "Download failed", e)
            "Download failed. Check your connection and retry."
        }
    }

    fun installTemplates(context: Context): Int {
        val packDir = PackManager.packDir(context, PACK_ID)
        val manifestFile = File(packDir, "pack.json")
        if (!manifestFile.isFile) return 0

        val templates: JSONArray = try {
            val root = JSONObject(manifestFile.readText())
            root.optJSONArray("templates")
                ?: root.optJSONArray("template")
                ?: return 0
        } catch (_: Exception) {
            return 0
        }

        val packCanonical = packDir.canonicalFile
        val collected = mutableListOf<MegaPreset>()
        val distinctIds = linkedSetOf<String>()

        for (i in 0 until templates.length()) {
            val pathText = extractTemplatePath(templates.opt(i)) ?: continue
            if (pathText.startsWith("/") || pathText.contains("\\") ||
                pathText.split('/').any { it.isBlank() || it == "." || it == ".." }
            ) continue
            val candidate = File(packDir, pathText).canonicalFile
            if (!candidate.path.startsWith(packCanonical.path + File.separator) &&
                candidate.path != packCanonical.path
            ) {
                continue
            }
            if (!candidate.isFile) continue

            val text = try {
                candidate.readText()
            } catch (_: Exception) {
                continue
            }
            val presets = when (val result = MegaPresetIO.decode(text)) {
                is MegaPresetIO.DecodeResult.Ok -> result.presets
                is MegaPresetIO.DecodeResult.Error -> continue
                else -> continue
            }
            for (preset in presets) {
                distinctIds.add(preset.id)
                collected.add(
                    preset.copy(
                        name = sanitizeDisplay(preset.name),
                        group = sanitizeDisplay(preset.group),
                        description = sanitizeDisplay(preset.description)
                    )
                )
            }
        }

        if (collected.isEmpty()) return 0
        return try {
            UserPresetRepository(context).add(collected)
            // Verify they are actually in the library now (added or already present).
            val stored = UserPresetRepository(context).load().map { it.id }.toSet()
            distinctIds.count { it in stored }
        } catch (e: Exception) {
            Log.w("OfficialMegaPack", "Saving templates failed", e)
            0
        }
    }

    suspend fun registerIfInstalled(context: Context): Int =
        withContext(Dispatchers.IO) {
            try {
                if (!isInstalled(context)) {
                    0
                } else {
                    // Retry template installation too (idempotent add).
                    runCatching { installTemplates(context) }
                        .onFailure { Log.w("OfficialMegaPack", "Template retry failed", it) }
                    DownloadedLutFilterRepository.refreshInstalled(context, null)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OfficialMegaPack", "Register failed", e)
                0
            }
        }

    fun sanitizeDisplay(text: String): String {
        var result = text
        result = Regex("Lakha", RegexOption.IGNORE_CASE).replace(result, "Laghari")
        result = Regex("CapCut", RegexOption.IGNORE_CASE).replace(result, "")
        result = Regex("Snapchat", RegexOption.IGNORE_CASE).replace(result, "")
        result = Regex("TikTok", RegexOption.IGNORE_CASE).replace(result, "")
        result = Regex("\\s{2,}").replace(result, " ")
        result = Regex("\\s+([,.;:!?])").replace(result, "$1")
        return result.trim()
    }

    private fun extractTemplatePath(entry: Any?): String? {
        return when (entry) {
            is String -> entry.ifBlank { null }
            is JSONObject -> {
                val keys = listOf("apexpreset", "path", "file", "presetPath", "relativePath")
                keys.firstNotNullOfOrNull { key ->
                    entry.optString(key).ifBlank { null }
                }
            }
            else -> null
        }
    }
}
