package com.apexstudio.app.data.megapack

import android.content.Context
import android.util.Log
import kotlinx.serialization.json.Json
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
        val file = try {
            json.decodeFromString(ApexPresetFile.serializer(), text)
        } catch (e: Exception) {
            return DecodeResult.Error("Not a valid .apexpreset file")
        }
        if (file.format != ApexPresetFile.FORMAT) return DecodeResult.Error("Not an ApexStudio preset file")
        if (file.version > 1) return DecodeResult.Error("Preset file version ${file.version} is newer than this app supports")
        if (file.presets.isEmpty()) return DecodeResult.Error("The file contains no presets")
        val valid = file.presets.filter { p ->
            p.id.isNotBlank() && p.name.isNotBlank() && (
                p.hasTransformKeyframes || p.grade != null || p.fxId != null ||
                    p.transitionId != null || p.textStyleId != null || p.framePresetId != null
                )
        }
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
        val known = (MegaPack.presets.map { it.id } + current.map { it.id }).toSet()
        val fresh = incoming.filter { it.id !in known }
        if (fresh.isEmpty()) return 0
        file.parentFile?.mkdirs()
        file.writeText(MegaPresetIO.encode(current + fresh))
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
