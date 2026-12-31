package com.apexstudio.app.data.effects

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Persists named custom effect presets (effect id + clamped parameters) in
 * SharedPreferences, same pattern as EffectsDiscoveryStore (#672). Pure
 * encode/decode functions are testable on the JVM without Android.
 */
object CustomEffectPresetStore {
    private const val PREFS = "effects_custom_presets_v1"
    private const val KEY = "custom_presets"

    fun encode(presets: List<CustomEffectPreset>): String {
        val arr = JSONArray()
        presets.filter { it.isValid() }.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id)
            obj.put("name", preset.name)
            obj.put("effectId", preset.effectId)
            obj.put("createdAtMs", preset.createdAtMs)
            val params = JSONObject()
            preset.parameters.forEach { (k, v) -> params.put(k, v.toDouble()) }
            obj.put("parameters", params)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<CustomEffectPreset> = runCatching {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = JSONArray(raw)
        (0 until arr.length()).mapNotNull { i ->
            val obj = arr.optJSONObject(i) ?: return@mapNotNull null
            val effectId = obj.optString("effectId")
            val def = EffectsEngine.byId(effectId) ?: return@mapNotNull null
            val paramsObj = obj.optJSONObject("parameters") ?: JSONObject()
            val values = def.parameters.associate { p ->
                p.key to p.clamp(paramsObj.optDouble(p.key, p.default.toDouble()).toFloat())
            }
            CustomEffectPreset(
                id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                name = obj.optString("name"),
                effectId = effectId,
                parameters = values,
                createdAtMs = obj.optLong("createdAtMs", 0L)
            ).takeIf { it.isValid() }
        }
    }.getOrDefault(emptyList())

    fun load(context: Context): List<CustomEffectPreset> = runCatching {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null)
        decode(raw)
    }.getOrDefault(emptyList())

    fun save(context: Context, presets: List<CustomEffectPreset>) {
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, encode(presets))
                .apply()
        }
    }

    fun add(
        presets: List<CustomEffectPreset>,
        name: String,
        effectId: String,
        parameters: Map<String, Float>
    ): List<CustomEffectPreset>? {
        val def = EffectsEngine.byId(effectId) ?: return null
        val clean = name.trim()
        if (clean.isEmpty()) return null
        val preset = CustomEffectPreset(
            id = UUID.randomUUID().toString(),
            name = clean,
            effectId = effectId,
            parameters = EffectsEngine.normalizedParameters(def, parameters),
            createdAtMs = System.currentTimeMillis()
        )
        return presets + preset
    }

    fun rename(presets: List<CustomEffectPreset>, id: String, newName: String): List<CustomEffectPreset> {
        val clean = newName.trim()
        if (clean.isEmpty()) return presets
        return presets.map { if (it.id == id) it.copy(name = clean) else it }
    }

    fun remove(presets: List<CustomEffectPreset>, id: String): List<CustomEffectPreset> =
        presets.filterNot { it.id == id }
}
