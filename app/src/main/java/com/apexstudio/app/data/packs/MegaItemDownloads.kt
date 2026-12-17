package com.apexstudio.app.data.packs

import android.content.Context
import android.util.Log
import com.apexstudio.app.data.filter.DownloadedLutFilterRepository
import com.apexstudio.app.data.packs.download.MegaFilterItem
import com.apexstudio.app.data.packs.download.MegaPreviewCatalog
import com.apexstudio.app.data.packs.download.MegaTemplateItem
import com.apexstudio.app.data.packs.download.PackManager
import com.apexstudio.app.data.packs.download.PreviewEntry
import com.apexstudio.app.data.packs.download.ZipItemDownloader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Item-wise Mega Pack downloads (Prince, 17 Dec 2026): tap one blurred
 * filter/template, only that item downloads (circle progress), then it is
 * usable — the full 20 MB pack is a manual "Download all" option, never
 * forced.
 *
 * A partial pack.json in the pack dir lists just the downloaded items.
 * DownloadedLutFilterRepository verifies every Mega cube against the
 * SHA-256 table embedded in the APK before registering/rendering it, so a
 * partial manifest can never inject an unverified LUT. Templates install
 * through the same OfficialMegaPack.installTemplates path as the full pack.
 */
object MegaItemDownloads {
    private const val TAG = "MegaItemDownloads"
    private val manifestLock = Any()

    suspend fun downloadFilter(
        context: Context,
        filter: MegaFilterItem,
        onProgress: (percent: Int) -> Unit = {}
    ): String? {
        val error = ZipItemDownloader.downloadEntry(
            context, OfficialMegaPack.PACK_URL, OfficialMegaPack.PACK_ID,
            filter.entry(), onProgress
        )
        if (error != null) return error
        withContext(Dispatchers.IO) {
            updatePartialManifest(context, listOf(filter), null)
        }
        DownloadedLutFilterRepository.refreshInstalled(context, null)
        return null
    }

    suspend fun downloadTemplate(
        context: Context,
        catalog: MegaPreviewCatalog,
        template: MegaTemplateItem,
        onProgress: (percent: Int) -> Unit = {}
    ): String? {
        val lutFilters = template.luts.mapNotNull { id ->
            catalog.filters.firstOrNull { it.id == id }
        }
        val entries: List<PreviewEntry> = template.entries + lutFilters.map { it.entry() }
        if (entries.isEmpty()) return "Template catalog entry is invalid."
        val totalBytes = entries.sumOf { it.csize }.coerceAtLeast(1L)
        var doneBytes = 0L
        for (entry in entries) {
            val base = doneBytes
            val error = ZipItemDownloader.downloadEntry(
                context, OfficialMegaPack.PACK_URL, OfficialMegaPack.PACK_ID, entry
            ) { pct ->
                val overall = ((base + entry.csize * pct / 100) * 100 / totalBytes)
                    .toInt().coerceIn(0, 100)
                onProgress(overall)
            }
            if (error != null) return error
            doneBytes += entry.csize
        }
        onProgress(100)
        withContext(Dispatchers.IO) {
            updatePartialManifest(context, lutFilters, template)
            runCatching { OfficialMegaPack.installTemplates(context) }
                .onFailure { Log.w(TAG, "Template install failed", it) }
        }
        DownloadedLutFilterRepository.refreshInstalled(context, null)
        return null
    }

    /** Filter ids present in the (partial or full) pack manifest. Disk IO. */
    fun downloadedFilterIds(context: Context): Set<String> =
        manifestIds(context, "filters")

    fun downloadedTemplateIds(context: Context): Set<String> =
        manifestIds(context, "templates")

    private fun manifestIds(context: Context, key: String): Set<String> = try {
        val file = File(PackManager.packDir(context, OfficialMegaPack.PACK_ID), "pack.json")
        if (!file.isFile) emptySet()
        else {
            val array = JSONObject(file.readText()).optJSONArray(key) ?: JSONArray()
            buildSet {
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.optString("id")?.takeIf { it.isNotBlank() }
                        ?.let { add(it) }
                }
            }
        }
    } catch (_: Exception) {
        emptySet()
    }

    /**
     * Merge downloaded items into packDir/pack.json. Never shrinks a full
     * installed pack manifest. Atomic write.
     */
    private fun updatePartialManifest(
        context: Context,
        addFilters: List<MegaFilterItem>,
        addTemplate: MegaTemplateItem?
    ) {
        synchronized(manifestLock) {
            try {
                if (OfficialMegaPack.isInstalled(context)) return
                val dir = PackManager.packDir(context, OfficialMegaPack.PACK_ID)
                dir.mkdirs()
                val file = File(dir, "pack.json")
                val root = if (file.isFile) {
                    runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
                } else JSONObject()
                val filters = root.optJSONArray("filters") ?: JSONArray()
                val seenFilters = buildSet {
                    for (i in 0 until filters.length()) {
                        filters.optJSONObject(i)?.optString("id")?.let { add(it) }
                    }
                }.toMutableSet()
                for (filter in addFilters) {
                    if (seenFilters.add(filter.id)) {
                        filters.put(
                            JSONObject()
                                .put("id", filter.id)
                                .put("name", filter.name)
                                .put("category", filter.category)
                                .put("file", filter.file)
                        )
                    }
                }
                root.put("filters", filters)
                val templates = root.optJSONArray("templates") ?: JSONArray()
                if (addTemplate != null) {
                    val seen = buildSet {
                        for (i in 0 until templates.length()) {
                            templates.optJSONObject(i)?.optString("id")?.let { add(it) }
                        }
                    }
                    if (addTemplate.id !in seen) {
                        templates.put(
                            JSONObject()
                                .put("id", addTemplate.id)
                                .put("name", addTemplate.name)
                                .put("category", addTemplate.category)
                                .put("apexpreset", addTemplate.apexpreset)
                                .put("timeline", addTemplate.timeline)
                                .put("luts", JSONArray(addTemplate.luts))
                        )
                    }
                }
                root.put("templates", templates)
                val part = File(dir, "pack.json.part")
                part.writeText(root.toString())
                if (!part.renameTo(file)) {
                    part.copyTo(file, overwrite = true)
                    part.delete()
                }
            } catch (e: Exception) {
                Log.w(TAG, "Partial manifest update failed", e)
            }
        }
    }
}
