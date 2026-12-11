package com.apexstudio.app.ui.screens.editor

import android.content.Context
import android.util.Log
import org.json.JSONArray

/**
 * Persisted favourites + recently-used effects for the Effects
 * browser. Same SharedPreferences + JSON pattern as the FX search
 * history; ids are sanitised against the real catalog on every
 * load/save so a removed preset can never resurface as a dead tile.
 */
internal object EffectsDiscoveryStore {
    private const val PREFERENCES_NAME = "effects_discovery_v1"
    private const val KEY_FAVOURITES = "favourite_fx_ids"
    private const val KEY_RECENT = "recent_fx_ids"

    fun loadFavourites(context: Context): List<String> =
        EffectsSheetCatalog.sanitizeEffectIds(load(context, KEY_FAVOURITES), limit = Int.MAX_VALUE)

    fun saveFavourites(context: Context, ids: List<String>) =
        save(context, KEY_FAVOURITES, EffectsSheetCatalog.sanitizeEffectIds(ids, limit = Int.MAX_VALUE))

    fun loadRecent(context: Context): List<String> =
        EffectsSheetCatalog.sanitizeEffectIds(load(context, KEY_RECENT))

    fun saveRecent(context: Context, ids: List<String>) =
        save(context, KEY_RECENT, EffectsSheetCatalog.sanitizeEffectIds(ids))

    private fun load(context: Context, key: String): List<String> = runCatching {
        val raw = context.applicationContext
            .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .getString(key, null) ?: return emptyList()
        val values = JSONArray(raw)
        (0 until values.length()).mapNotNull { index ->
            values.optString(index).takeIf(String::isNotBlank)
        }
    }.getOrDefault(emptyList())

    private fun save(context: Context, key: String, ids: List<String>) {
        runCatching {
            val json = JSONArray().apply { ids.forEach(::put) }.toString()
            context.applicationContext
                .getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(key, json)
                .apply()
        }.onFailure { error ->
            // Favourites/recents are a convenience, never block the
            // edit — but a failed write must not be silent.
            Log.w("EffectsDiscoveryStore", "Could not save $key", error)
        }
    }
}
