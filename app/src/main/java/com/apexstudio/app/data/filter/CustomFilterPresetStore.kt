package com.apexstudio.app.data.filter

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists named custom filter presets (filter id + intensity) in
 * SharedPreferences, same pattern as the effects custom preset store.
 * Pure encode/decode functions are testable on the JVM without Android.
 */
object CustomFilterPresetStore {
    private const val PREFS = "filters_custom_presets_v1"
    private const val KEY = "custom_presets"
    private const val TAG = "CustomFilterPresetStore"
    private val lock = Any()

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
            val id = obj.optString("id").trim()
            // A preset without a stable id cannot be renamed or removed safely.
            if (id.isBlank()) return@mapNotNull null
            val filterId = obj.optString("filterId").trim()
            val rawIntensity = obj.optDouble("intensity", 0.85).toFloat()
            val intensity = if (rawIntensity.isFinite()) rawIntensity.coerceIn(0f, 1f) else 0.85f
            CustomFilterPreset(
                id = id,
                name = obj.optString("name").trim(),
                filterId = filterId,
                intensity = intensity,
                createdAtMs = obj.optLong("createdAtMs", 0L)
            ).takeIf { it.isValid() }
        }
    }.getOrDefault(emptyList())

    fun load(context: Context): List<CustomFilterPreset> = synchronized(lock) {
        runCatching {
            val raw = context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null)
            decode(raw)
        }.onFailure { error ->
            Log.w(TAG, "Could not load custom filter presets", error)
        }.getOrDefault(emptyList())
    }

    /** Returns true when the write was submitted; failures are logged, never silent. */
    fun save(context: Context, presets: List<CustomFilterPreset>): Boolean = synchronized(lock) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, encode(presets))
                .commit()
        }.onFailure { error ->
            Log.w(TAG, "Could not save custom filter presets", error)
        }.getOrDefault(false)
    }

    fun add(
        presets: List<CustomFilterPreset>,
        name: String,
        filterId: String,
        intensity: Float
    ): List<CustomFilterPreset>? {
        val clean = name.trim()
        if (clean.isEmpty() || filterId.isBlank()) return null
        val safeIntensity = if (intensity.isFinite()) intensity.coerceIn(0f, 1f) else 0.85f
        val preset = CustomFilterPreset(
            id = UUID.randomUUID().toString(),
            name = clean,
            filterId = filterId.trim(),
            intensity = safeIntensity,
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
    fun isValid(): Boolean = id.isNotBlank() && name.isNotBlank() && filterId.isNotBlank()
}
