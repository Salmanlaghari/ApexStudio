package com.apexstudio.app.data.cache

import android.content.Context
import java.io.File

/**
 * Result of a cache trim/clean operation.
 *
 * [afterBytes] is the total size of the managed cache directories after the
 * operation. [evictedFiles] is the number of files removed.
 */
data class CacheTrimResult(
    val beforeBytes: Long,
    val afterBytes: Long,
    val evictedFiles: Int,
    val limitBytes: Long,
) {
    val changed: Boolean get() = evictedFiles > 0
}

/**
 * Eviction policy for app cache directories only.
 *
 * Deliberately never touches:
 * - exported videos / project files (app-specific files or external export folders),
 * - downloaded packs (user-installed content, deleted only via PackManager),
 * - the bundled models shipped in assets.
 *
 * Within the managed directories the oldest files (by lastModified) are
 * removed first, so active/cold caches are dropped in a predictable order.
 * Directories are left in place; only files are evicted.
 */
class CacheBudgetManager(
    private val root: File,
    private val managedDirectories: List<String> = DEFAULT_MANAGED_DIRECTORIES,
) {
    private fun managedDirs(): List<File> =
        managedDirectories.map { File(root, it) }.filter { it.isDirectory }

    fun usageBytes(): Long = managedDirs().sumOf { directorySize(it) }

    /**
     * Evict oldest files until [limitBytes] is met (or every managed file is
     * gone). Returns immediately when the cache is already within budget.
     */
    fun enforceLimit(limitBytes: Long): CacheTrimResult {
        val before = usageBytes()
        if (limitBytes <= 0L) {
            return CacheTrimResult(before, before, 0, limitBytes)
        }
        if (before <= limitBytes) {
            return CacheTrimResult(before, before, 0, limitBytes)
        }
        val files = managedDirs()
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile }.toList() }
            .sortedBy { it.lastModified() }
        var current = before
        var evicted = 0
        for (file in files) {
            if (current <= limitBytes) break
            val size = file.length()
            if (file.delete()) {
                current -= size.coerceAtMost(current)
                evicted++
            }
        }
        return CacheTrimResult(
            beforeBytes = before,
            afterBytes = current,
            evictedFiles = evicted,
            limitBytes = limitBytes
        )
    }

    /** Remove every managed cache file. Returns before/after sizes. */
    fun clean(): CacheTrimResult {
        val before = usageBytes()
        var evicted = 0
        managedDirs().forEach { dir ->
            dir.walkTopDown().filter { it.isFile }.forEach { file ->
                if (file.delete()) evicted++
            }
        }
        return CacheTrimResult(
            beforeBytes = before,
            afterBytes = usageBytes(),
            evictedFiles = evicted,
            limitBytes = 0L
        )
    }

    private fun directorySize(directory: File): Long {
        if (!directory.isDirectory) return 0L
        var total = 0L
        directory.walkTopDown().forEach { if (it.isFile) total += it.length() }
        return total
    }

    companion object {
        /** Comfortable cache ceiling for a normal device. */
        const val DEFAULT_CACHE_LIMIT_BYTES = 512L * 1024L * 1024L

        /**
         * Low-end ceiling for 4 GB-class phones: small enough to leave room
         * for the decoder/GL working set, large enough to keep thumbnails
         * and transition segments useful for a normal editing session.
         */
        const val LOW_END_CACHE_LIMIT_BYTES = 128L * 1024L * 1024L

        val DEFAULT_MANAGED_DIRECTORIES = listOf(
            "timeline_thumbs",
            "transition-segments",
            "template_packages",
            "online-stickers",
            "jamendo_meta",
            "sfx",
        )
    }
}

/** Android glue for [CacheBudgetManager] rooted at the app cache directory. */
object PerformanceCacheManager {
    fun manager(context: Context): CacheBudgetManager =
        CacheBudgetManager(context.cacheDir, CacheBudgetManager.DEFAULT_MANAGED_DIRECTORIES)

    fun usageBytes(context: Context): Long = manager(context).usageBytes()

    /** Enforce the small low-end cache ceiling and evict whatever is over it. */
    fun enforceLowEndLimit(context: Context): CacheTrimResult =
        manager(context).enforceLimit(CacheBudgetManager.LOW_END_CACHE_LIMIT_BYTES)

    /** Remove all managed cache files. Returns the remaining size (0). */
    fun clean(context: Context): CacheTrimResult = manager(context).clean()
}