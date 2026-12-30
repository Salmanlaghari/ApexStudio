package com.apexstudio.app.data.filter

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists user-starred Favourite filters and Recently Used filter IDs in
 * app-private SharedPreferences so the Filter Studio panel keeps them across
 * sessions.
 *
 * Pure helper methods ([toggleFavourite], [recordRecent], [resolvePresetsForTab])
 * are kept side-effect-free for deterministic JVM unit testing.
 */
object FilterUsageStore {
    const val TAB_ALL = "All"
    const val TAB_FAVOURITES = "__favourites__"
    const val TAB_RECENT = "__recent__"
    const val MAX_RECENTS = 20

    private const val PREFS_NAME = "apex_filter_usage"
    private const val KEY_FAVOURITES = "favourites_csv"
    private const val KEY_RECENTS = "recents_csv"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadFavourites(context: Context): Set<String> =
        decodeSet(prefs(context).getString(KEY_FAVOURITES, null))

    fun loadRecents(context: Context): List<String> =
        decodeList(prefs(context).getString(KEY_RECENTS, null)).take(MAX_RECENTS)

    fun saveFavourites(context: Context, ids: Set<String>) {
        prefs(context).edit().putString(KEY_FAVOURITES, encodeList(ids.toList())).apply()
    }

    fun saveRecents(context: Context, ids: List<String>) {
        prefs(context).edit().putString(KEY_RECENTS, encodeList(ids.take(MAX_RECENTS))).apply()
    }

    /** Toggle [filterId] in [current]; ignores blank IDs. */
    fun toggleFavourite(current: Set<String>, filterId: String): Set<String> {
        val id = filterId.trim()
        if (id.isEmpty()) return current
        return if (id in current) current - id else current + id
    }

    /** Prepend [filterId] to [current], deduplicating and capping at [MAX_RECENTS]. */
    fun recordRecent(current: List<String>, filterId: String, maxItems: Int = MAX_RECENTS): List<String> {
        val id = filterId.trim()
        if (id.isEmpty() || maxItems <= 0) return current.take(maxItems.coerceAtLeast(0))
        return (listOf(id) + current.filterNot { it == id }).take(maxItems)
    }

    /**
     * Resolve presets for the active tab, preserving [recentIds] order on the
     * Recent tab and showing all manifest filters when [activeCategory] is [TAB_ALL].
     */
    fun resolvePresetsForTab(
        manifest: FilterManifest,
        activeCategory: String,
        favouriteIds: Set<String>,
        recentIds: List<String>,
    ): List<FilterPreset> {
        return when (activeCategory) {
            TAB_ALL -> manifest.filters
            TAB_FAVOURITES -> manifest.filters.filter { it.id in favouriteIds }
            TAB_RECENT -> {
                val byId = manifest.filters.associateBy { it.id }
                recentIds.mapNotNull { byId[it] }
            }
            else -> manifest.categoryById(activeCategory)?.filters ?: manifest.filters
        }
    }

    internal fun encodeList(ids: List<String>): String =
        ids.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(",")

    internal fun decodeList(raw: String?): List<String> =
        raw.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()

    internal fun decodeSet(raw: String?): Set<String> = decodeList(raw).toSet()
}
