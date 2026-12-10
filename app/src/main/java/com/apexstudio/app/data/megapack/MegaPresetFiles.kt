package com.apexstudio.app.data.megapack

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File

/**
 * `.apexpreset` file IO + on-device store for imported presets
 * (Beyond-Nova Phase 2 — the "open files" surpass move: presets are
 * shareable files, no account, no server, no paywall).
 *
 * Decoding is deliberately strict about identity (format tag, version,
 * non-blank id/name, at least one real payload per preset) and lenient
 * about everything else (unknown fields ignored), so a malformed or
 * foreign file fails gracefully with a readable reason instead of a
 * crash or a half-imported catalogue.
 */
object MegaPresetIO {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true; encodeDefaults = true }

    fun encode(presets: List<MegaPreset>): String =
        json.encodeToString(ApexPresetFile.serializer(), ApexPresetFile(presets = presets))

    sealed class DecodeResult {
        data class Ok(val presets: List<MegaPreset>) : DecodeResult()
        data class Error(val reason: String) : DecodeResult()
    }

    fun decode(text: String): DecodeResult {
        // The envelope fields must be PRESENT, not merely defaulted:
        // ApexPresetFile's defaults would otherwise let a foreign file
        // with no format/version slip past the strict identity check.
        val root = try {
            json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return DecodeResult.Error("Not a valid .apexpreset file")
        val format = (root["format"] as? JsonPrimitive)?.content
        if (format != ApexPresetFile.FORMAT) return DecodeResult.Error("Not an ApexStudio preset file")
        val version = (root["version"] as? JsonPrimitive)?.content?.toIntOrNull()
            ?: return DecodeResult.Error("Preset file has no version")
        if (version < 1) return DecodeResult.Error("Invalid preset file version $version")
        if (version > 1) return DecodeResult.Error("Preset file version $version is newer than this app supports")
        val file = try {
            json.decodeFromString(ApexPresetFile.serializer(), text)
        } catch (e: Exception) {
            return DecodeResult.Error("Not a valid .apexpreset file")
        }
        if (file.presets.isEmpty()) return DecodeResult.Error("The file contains no presets")
        val valid = file.presets.filter { p ->
            p.id.isNotBlank() && p.name.isNotBlank() && (
                p.hasTransformKeyframes || p.grade != null ||
                    !p.fxId.isNullOrBlank() || !p.filterAnimationId.isNullOrBlank() ||
                    !p.transitionId.isNullOrBlank() || !p.textStyleId.isNullOrBlank() ||
                    !p.framePresetId.isNullOrBlank()
                )
        }.distinctBy { it.id }
        if (valid.isEmpty()) return DecodeResult.Error("No usable presets in the file")
        return DecodeResult.Ok(valid.map { it.copy(isUserImported = true) })
    }
}

/**
 * Persists user-imported presets in app-private storage
 * (`filesDir/megapack/user_presets.json`). Imported presets merge into
 * the browser catalogue after the shipped pack; on an id clash the
 * shipped preset wins (imports can extend, never silently replace).
 */
class UserPresetRepository(context: Context) {

    private val file = File(File(context.filesDir, "megapack"), "user_presets.json")

    fun load(): List<MegaPreset> {
        if (!file.exists()) return emptyList()
        return when (val r = MegaPresetIO.decode(runCatching { file.readText() }.getOrDefault(""))) {
            is MegaPresetIO.DecodeResult.Ok -> r.presets
            is MegaPresetIO.DecodeResult.Error -> {
                Log.w(TAG, "Stored user presets unreadable: ${r.reason}")
                emptyList()
            }
        }
    }

    /** Adds [incoming], skipping ids that already exist (user or shipped). Returns how many were added. */
    fun add(incoming: List<MegaPreset>): Int {
        val current = load()
        val known = (MegaPack.presets.map { it.id } + current.map { it.id }).toMutableSet()
        // known.add() returns false for ids already present, so duplicate
        // ids inside one incoming file are deduped as well.
        val fresh = incoming.filter { known.add(it.id) }
        if (fresh.isEmpty()) return 0
        file.parentFile?.mkdirs()
        // Write to a temp file and rename over the store: a crash mid-write
        // must never leave a truncated user_presets.json behind.
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(MegaPresetIO.encode(current + fresh))
        if (!tmp.renameTo(file)) {
            file.writeText(tmp.readText())
            tmp.delete()
        }
        return fresh.size
    }

    companion object {
        private const val TAG = "UserPresetRepository"

        /** Shipped catalogue followed by user imports (imports never shadow shipped ids). */
        fun merged(user: List<MegaPreset>): List<MegaPreset> {
            val shippedIds = MegaPack.presets.mapTo(HashSet()) { it.id }
            return MegaPack.presets + user.filter { it.id !in shippedIds }
        }
    }
}
