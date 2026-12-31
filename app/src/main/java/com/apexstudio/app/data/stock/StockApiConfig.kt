package com.apexstudio.app.data.stock

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/**
 * Honest stock-source status so the UI distinguishes live API results from
 * missing optional API keys or offline/network errors without faking items.
 */
enum class StockSourceStatus {
    LIVE,
    NO_API_KEY,
    OFFLINE_ERROR,
}

/**
 * Optional user-configured stock API settings and download safety guards.
 *
 * No API keys are hardcoded or bundled. Free CC/PD sources (Wikimedia Commons
 * and Openverse) work with zero key; users who want higher-quota providers such
 * as Pexels may supply their own key in app-private storage.
 */
object StockApiConfig {
    private const val PREFS_NAME = "apex_stock_config"
    private const val KEY_PEXELS_API_KEY = "pexels_api_key"

    /** Safety cap for a single streamed stock download (250 MiB). */
    const val MAX_STOCK_DOWNLOAD_BYTES: Long = 250L * 1024L * 1024L

    /** Default total cache cap before oldest downloads are evicted (500 MiB). */
    const val DEFAULT_CACHE_LIMIT_BYTES: Long = 500L * 1024L * 1024L

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadPexelsApiKey(context: Context): String? =
        sanitizeApiKey(prefs(context).getString(KEY_PEXELS_API_KEY, null))

    fun savePexelsApiKey(context: Context, rawKey: String?) {
        val clean = sanitizeApiKey(rawKey)
        val editor = prefs(context).edit()
        if (clean == null) editor.remove(KEY_PEXELS_API_KEY)
        else editor.putString(KEY_PEXELS_API_KEY, clean)
        editor.apply()
    }

    fun hasPexelsApiKey(context: Context): Boolean = loadPexelsApiKey(context) != null

    /** Trim whitespace/newlines and reject blank or suspiciously short values. */
    fun sanitizeApiKey(raw: String?): String? {
        val cleaned = raw?.trim()?.filterNot { it == '\r' || it == '\n' } ?: return null
        return cleaned.takeIf { it.length >= 8 }
    }

    /** True when [bytes] is within the allowed single-file download cap. */
    fun isWithinDownloadLimit(bytes: Long, limitBytes: Long = MAX_STOCK_DOWNLOAD_BYTES): Boolean =
        bytes <= 0L || bytes <= limitBytes

    /**
     * Evict the oldest cached files in [cacheDir] until total size is at or
     * below [maxTotalBytes], never deleting [keepFile].
     *
     * Returns the number of files deleted.
     */
    fun pruneCacheDir(
        cacheDir: File,
        maxTotalBytes: Long = DEFAULT_CACHE_LIMIT_BYTES,
        keepFile: File? = null,
    ): Int {
        if (!cacheDir.isDirectory || maxTotalBytes < 0L) return 0
        val files = cacheDir.listFiles()?.filter { it.isFile } ?: return 0
        var total = files.sumOf { it.length() }
        if (total <= maxTotalBytes) return 0
        val keepPath = keepFile?.absolutePath
        var deleted = 0
        val candidates = files
            .filter { keepPath == null || it.absolutePath != keepPath }
            .sortedBy { it.lastModified() }
        for (file in candidates) {
            if (total <= maxTotalBytes) break
            val size = file.length()
            if (file.delete()) {
                total -= size
                deleted += 1
            }
        }
        return deleted
    }
}
