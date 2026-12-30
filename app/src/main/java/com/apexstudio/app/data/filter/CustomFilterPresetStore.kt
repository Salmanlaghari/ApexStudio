package com.apexstudio.app.data.filter

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists named custom filter presets (filter id + intensity) in
 * SharedPreferences, same pattern as CustomEffectPresetStore. Pure
 * encode/decode functions are testable on the JVM without Android.
 */
object CustomFilterPresetStore {
    private const val PREFS = "filters_custom_presets_v1"
    private const val KEY = "custom_presets"

    fun encode(presets: List<CustomFilterPreset>): String {
        val arr = JSONArray()
        presets.filter { it.isValid() }.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id)
            obj.put("name", preset.name)
            obj.put("filterId", preset.filterId)
            obj.put("intensity", preset.intensity.toDouble())
            obj.put("createdAtMs", preset.createdAtMs)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<CustomFilterPreset> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val filterId = obj.optString("filterId")
            if (FilterEngine.byId(filterId, emptyList()) != null || filterId.isNotBlank()) {
                // Allow any non-blank id; validity is checked by the caller's manifest.
            }
            CustomFilterPreset(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = obj.optString("name"),
                filterId = filterId,
                intensity = obj.optDouble("intensity", 0.85).toFloat().coerceIn(0f, 1f),
                createdAtMs = obj.optLong("createdAtMs", 0L)
            ).takeIf { it.isValid() }
        }
    }.getOrDefault(emptyList())

    fun load(context: Context): List<CustomFilterPreset> = runCatching {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
        decode(raw)
    }.getOrDefault(emptyList())

    fun save(context: Context, presets: List<CustomFilterPreset>) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, encode(presets))
                .apply()
        }
    }

    fun add(
        presets: List<CustomFilterPreset>,
        name: String,
        filterId: String,
        intensity: Float
    ): List<CustomFilterPreset>? {
        val clean = name.trim()
        if (clean.isEmpty() || filterId.isBlank()) return null
        val preset = CustomFilterPreset(
            id = UUID.randomUUID().toString(),
            name = clean,
            filterId = filterId,
            intensity = intensity.coerceIn(0f, 1f),
            createdAtMs = System.currentTimeMillis()
        )
        return presets + preset
    }

    fun rename(presets: List<CustomFilterPreset>, id: String, newName: String): List<CustomFilterPreset> {
        val clean = newName.trim()
        if (clean.isEmpty()) return presets
        return presets.map { if (it.id == id) it.copy(name = clean) else it }
    }

    fun remove(presets: List<CustomFilterPreset>, id: String): List<CustomFilterPreset> =
        presets.filterNot { it.id == id }
}

data class CustomFilterPreset(
    val id: String,
    val name: String,
    val filterId: String,
    val intensity: Float,
    val createdAtMs: Long = 0L
) {
    fun isValid(): Boolean = name.isNotBlank() && filterId.isNotBlank()
}
