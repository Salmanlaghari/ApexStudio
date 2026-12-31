package com.apexstudio.app.data.text

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/**
 * A user-saved text animation preset: a base preset plus the user's edited
 * duration / intensity / direction under a name. Persisted in the app's
 * private files dir, listed alongside the built-ins, applicable to any text
 * layer, and deletable. Starters are not part of this store (built-ins come
 * from [TextAnimPresetRegistry.presets]).
 */
@Serializable
data class UserTextAnimPreset(
    val id: String,
    val name: String,
    val basePresetId: String,
    val durationMs: Long = 800L,
    val intensity: Float = 1f,
    val direction: String? = null,
    val createdAtMs: Long = System.currentTimeMillis()
)

/**
 * On-device store for user text animation presets. App-private JSON with
 * atomic temp-file + rename writes, dedupe by name, and validation on load.
 * Constructed with a [File] so it can be exercised without an Android
 * [Context]; use [companion.forContext] from UI.
 */
class UserTextAnimPresetStore internal constructor(private val storageDir: File) {

    private val file = File(storageDir, "user_text_anim_presets.json")

    fun load(): List<UserTextAnimPreset> = read() ?: emptyList()

    /**
     * Null when the store file exists but cannot be read or decoded
     * (corrupt/unreadable JSON). Callers treat null as "cannot
     * determine current contents" and MUST NOT write over it.
     */
    private fun read(): List<UserTextAnimPreset>? {
        if (!file.exists()) return emptyList()
        val text = runCatching { file.readText() }
            .onFailure { e -> android.util.Log.e("UserTextAnimPresetStore", "Failed to read presets", e) }
            .getOrNull() ?: return null
        if (text.isBlank()) return emptyList()
        return decode(text)
    }

    /**
     * Persists [preset]. Returns the new full list, or null when the
     * current store is corrupt/unreadable (so we never silently overwrite
     * and destroy existing presets) or the preset fails validation.
     */
    fun save(preset: UserTextAnimPreset): List<UserTextAnimPreset>? {
        val clean = validated(preset) ?: return null
        val stored = read() ?: return null
        val current = stored.filterNot { it.id == clean.id || it.name.equals(clean.name, ignoreCase = true) }
        val next = current + clean
        write(next)
        return next
    }

    fun delete(id: String): List<UserTextAnimPreset>? {
        val stored = read() ?: return null
        if (stored.none { it.id == id }) return stored
        val next = stored.filterNot { it.id == id }
        write(next)
        return next
    }

    /**
     * Renames [id] to [newName]. Returns the new full list, or null when
     * the store is corrupt/unreadable, the id is unknown, or the name is
     * blank/duplicate.
     */
    fun rename(id: String, newName: String): List<UserTextAnimPreset>? {
        val name = newName.trim()
        if (name.isEmpty()) return null
        val stored = read() ?: return null
        if (stored.none { it.id == id }) return null
        if (stored.any { it.id != id && it.name.equals(name, ignoreCase = true) }) return null
        val next = stored.map { if (it.id == id) it.copy(name = name) else it }
        write(next)
        return next
    }

    private fun write(presets: List<UserTextAnimPreset>) {
        storageDir.mkdirs()
        val tmp = File(storageDir, file.name + ".tmp")
        tmp.writeText(encode(presets))
        if (!tmp.renameTo(file)) {
            java.nio.file.Files.move(tmp.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

        fun encode(presets: List<UserTextAnimPreset>): String =
            json.encodeToString(kotlinx.serialization.builtins.ListSerializer(UserTextAnimPreset.serializer()), presets)

        /**
         * Decodes [text] into presets.
         *
         * Returns null when [text] is not decodable JSON (corrupt store) —
         * callers must treat that as "unknown" and refuse to overwrite.
         * A blank string is treated as empty (no presets) only because
         * [write] never produces a blank file; if the file is blank on
         * disk it is still decoded as empty rather than null so a fresh
         * install is not mistaken for corruption.
         */
        fun decode(text: String): List<UserTextAnimPreset>? {
            if (text.isBlank()) return emptyList()
            return try {
                json.decodeFromString(
                    kotlinx.serialization.builtins.ListSerializer(UserTextAnimPreset.serializer()),
                    text
                ).mapNotNull { validated(it) }.distinctBy { it.id }
            } catch (e: Exception) {
                android.util.Log.e("UserTextAnimPresetStore", "Failed to decode presets", e)
                null
            }
        }

        fun validated(preset: UserTextAnimPreset): UserTextAnimPreset? {
            if (preset.id.isBlank() || preset.name.isBlank()) return null
            return preset.copy(
                name = preset.name.trim().take(48),
                durationMs = preset.durationMs.coerceIn(MIN_DURATION_MS, MAX_DURATION_MS),
                intensity = preset.intensity.coerceIn(0f, 1f)
            )
        }

        fun forContext(context: Context): UserTextAnimPresetStore =
            UserTextAnimPresetStore(File(context.filesDir, "text_anim_presets"))
    }
}
