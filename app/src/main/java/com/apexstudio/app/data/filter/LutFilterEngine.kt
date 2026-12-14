package com.apexstudio.app.data.filter

import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader

/**
 * Parses a .cube 3D LUT file into a flat float[] of size size*size*size*3
 * (R, G, B triples, ordered with B changing slowest, then G, then R).
 */
object CubeLutParser {
    private const val TAG = "CubeLutParser"

    // Hoisted: compiling this per data line meant ~4,900 Pattern compiles
    // per 17^3 LUT (x110 presets in the thumbnail gallery) — pure allocation
    // churn that OOM'd the unit-test JVM (Pattern.java in the stack trace).
    private val WHITESPACE = Regex("\\s+")

    fun parse(reader: BufferedReader): FloatArray? {
        var size = 0
        val data = ArrayList<Float>(3 * 17 * 17 * 17)
        reader.useLines { lines ->
            for (line in lines) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("TITLE") || trimmed.startsWith("DOMAIN")) continue
                if (trimmed.startsWith("LUT_3D_SIZE")) {
                    size = trimmed.substringAfter("LUT_3D_SIZE").trim().toIntOrNull() ?: 0
                    continue
                }
                val parts = trimmed.split(WHITESPACE)
                if (parts.size >= 3) {
                    val r = parts[0].toFloatOrNull()?.let { if (it.isFinite()) it else 0.5f }
                    val g = parts[1].toFloatOrNull()?.let { if (it.isFinite()) it else 0.5f }
                    val b = parts[2].toFloatOrNull()?.let { if (it.isFinite()) it else 0.5f }
                    if (r != null && g != null && b != null) {
                        data.add(r)
                        data.add(g)
                        data.add(b)
                    }
                }
            }
        }
        if (size == 0 || data.size != size * size * size * 3) {
            Log.w(TAG, "Invalid .cube: size=$size, entries=${data.size / 3}")
            return null
        }
        return data.toFloatArray()
    }
}

/** Loads bundled and on-demand LUT files for preview, thumbnails, and export. */
class LutFilterEngine(private val context: Context) {

    private companion object {
        const val CUSTOM_ASSET_PREFIX = "custom/"
        const val CUSTOM_STORAGE_DIR = "custom_luts"
        val CUSTOM_FILE_NAME = Regex("""lut_[A-Za-z0-9_-]+\.cube""", RegexOption.IGNORE_CASE)
    }

    private val bundledManifest: FilterManifest by lazy { loadManifest() }
    val manifest: FilterManifest
        get() = FilterManifest.withDownloadedPresets(bundledManifest)

    /** Read and parse a LUT. Downloaded data is verified on every load and never matrix-fallbacked. */
    fun loadLut(preset: FilterPreset): FloatArray? {
        if (preset.asset.startsWith(DownloadedLutFilterRepository.ASSET_PREFIX)) {
            return DownloadedLutFilterRepository.loadVerifiedLut(context, preset)
        }
        if (preset.asset.startsWith(CUSTOM_ASSET_PREFIX)) {
            return loadCustomLut(preset.asset)
        }
        return try {
            context.assets.open(preset.asset).use { input ->
                BufferedReader(InputStreamReader(input)).use { reader -> CubeLutParser.parse(reader) }
            }
        } catch (e: Exception) {
            val matrix = FilterColorMatrix.getRawMatrix(preset.id)
            LutBitmapCache.generateLutFromMatrix(matrix, 16)
        }
    }

    /** Imported LUTs live in app-private storage; this check is cheap enough for export preflight. */
    fun isCustomLutAvailable(preset: FilterPreset): Boolean =
        !preset.asset.startsWith(CUSTOM_ASSET_PREFIX) || customLutFile(preset.asset) != null

    private fun loadCustomLut(assetPath: String): FloatArray? {
        val file = customLutFile(assetPath) ?: return null
        return try {
            file.bufferedReader().use(CubeLutParser::parse)
        } catch (error: Exception) {
            Log.w("LutFilterEngine", "Failed to read imported LUT ${assetPath.removePrefix(CUSTOM_ASSET_PREFIX)}", error)
            null
        }
    }

    private fun customLutFile(assetPath: String): File? {
        if (!assetPath.startsWith(CUSTOM_ASSET_PREFIX)) return null
        val fileName = assetPath.removePrefix(CUSTOM_ASSET_PREFIX)
        if (!CUSTOM_FILE_NAME.matches(fileName)) return null
        return try {
            val root = File(context.filesDir, CUSTOM_STORAGE_DIR).canonicalFile
            val file = File(root, fileName).canonicalFile
            file.takeIf { it.parentFile == root && it.isFile }
        } catch (_: Exception) {
            null
        }
    }

    private fun loadManifest(): FilterManifest {
        val text = context.assets.open("luts/filter_manifest.json").use { input ->
            BufferedReader(InputStreamReader(input)).readText()
        }
        val json = JSONObject(text)
        val catArr = json.getJSONArray("categories")
        val filterArr = json.getJSONArray("filters")
        val filters = ArrayList<FilterPreset>(filterArr.length())
        for (i in 0 until filterArr.length()) {
            val o = filterArr.getJSONObject(i)
            filters.add(
                FilterPreset(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    category = o.getString("category"),
                    asset = o.getString("asset")
                )
            )
        }
        val categories = ArrayList<FilterCategory>(catArr.length())
        for (i in 0 until catArr.length()) {
            val o = catArr.getJSONObject(i)
            val ids = o.getJSONArray("filters")
            val catName = o.getString("name")
            val inCat = ArrayList<FilterPreset>(ids.length())
            for (j in 0 until ids.length()) {
                val fid = ids.getString(j)
                inCat.add(filters.first { it.id == fid })
            }
            categories.add(FilterCategory(id = o.getString("id"), name = catName, filters = inCat))
        }
        return FilterManifest(categories = categories, filters = filters)
    }
}
