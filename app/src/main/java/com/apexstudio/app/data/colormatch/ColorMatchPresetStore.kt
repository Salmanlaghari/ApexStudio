package com.apexstudio.app.data.colormatch

import android.content.Context
import com.apexstudio.app.domain.model.ColorMatchProfile
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Local store for saved Colour Match presets and exported `.cube` LUTs.
 * Presets live in SharedPreferences as JSON; no network, no third-party
 * assets. Every entry carries its own LAB statistics, so re-applying it
 * later needs no reference image.
 */
object ColorMatchPresetStore {
    private const val PREFS = "apex_colour_match_presets"
    private const val KEY_LIST = "profiles"
    private const val LUT_DIR = "colour_match_luts"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val serializer = ListSerializer(ColorMatchProfile.serializer())

    fun load(context: Context): List<ColorMatchProfile> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching { json.decodeFromString(serializer, raw) }
            .getOrDefault(emptyList())
            .map { it.sanitized() }
    }

    /** Save (or replace by id) and return the new list. */
    fun save(context: Context, profile: ColorMatchProfile): List<ColorMatchProfile> {
        val safe = profile.sanitized()
        val current = load(context).filterNot { it.id == safe.id }
        val updated = (listOf(safe) + current).take(40)
        write(context, updated)
        return updated
    }

    fun delete(context: Context, id: String): List<ColorMatchProfile> {
        val updated = load(context).filterNot { it.id == id }
        write(context, updated)
        return updated
    }

    private fun write(context: Context, list: List<ColorMatchProfile>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, json.encodeToString(serializer, list))
            .apply()
    }

    /** Write a real 3D `.cube` file for this profile; returns the file or null on failure. */
    fun exportCube(
        context: Context,
        profile: ColorMatchProfile,
        intensity: Float,
        fileName: String
    ): File? = runCatching {
        val dir = File(context.filesDir, LUT_DIR).apply { mkdirs() }
        val safeName = fileName
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .ifBlank { "colour_match" }
        val file = File(dir, "$safeName.cube")
        file.writeText(ColorMatchMath.buildCube(profile, intensity))
        file
    }.getOrNull()
}
