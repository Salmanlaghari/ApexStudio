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
                    // Non-finite channels (some generators emit `nan`)
                    // are kept as NaN here and neighbour-filled after
                    // parsing, so gradients stay smooth instead of
                    // identity/grey patches that band visibly.
                    // Generators emit lowercase `nan`/`inf`, which
                    // Float.parseFloat rejects — map them explicitly
                    // or whole entries (and the LUT) are dropped.
                    fun channel(token: String): Float? = when (token.lowercase()) {
                        "nan", "+nan", "-nan" -> Float.NaN
                        "inf", "+inf", "infinity", "+infinity" -> Float.POSITIVE_INFINITY
                        "-inf", "-infinity" -> Float.NEGATIVE_INFINITY
                        else -> token.toFloatOrNull()
                    }
                    val r = channel(parts[0])
                    val g = channel(parts[1])
                    val b = channel(parts[2])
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
        val lut = fillNonFinite(data.toFloatArray(), size)
        return if (looksRedBlueTransposed(lut, size)) {
            Log.w(TAG, "LUT appears written blue-fastest; transposing R/B axes")
            transposeRedBlue(lut, size)
        } else lut
    }

    /**
     * Fill NaN/inf channels from neighbouring entries (iterative
     * average), falling back to the identity coordinate only if a
     * whole channel is non-finite. Smooth fill preserves gradients;
     * flat identity patches caused visible banding.
     */
    internal fun fillNonFinite(lut: FloatArray, size: Int): FloatArray {
        if (lut.all { it.isFinite() }) return lut
        val out = lut.copyOf()
        fun idx(r: Int, g: Int, b: Int, c: Int) = (b * size * size + g * size + r) * 3 + c
        repeat(size * 2) {
            var remaining = false
            val prev = out.copyOf()
            for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
                for (c in 0..2) {
                    if (prev[idx(r, g, b, c)].isFinite()) continue
                    var sum = 0f
                    var count = 0
                    val neighbours = listOf(
                        Triple(r - 1, g, b), Triple(r + 1, g, b),
                        Triple(r, g - 1, b), Triple(r, g + 1, b),
                        Triple(r, g, b - 1), Triple(r, g, b + 1)
                    )
                    for ((nr, ng, nb) in neighbours) {
                        if (nr in 0 until size && ng in 0 until size && nb in 0 until size) {
                            val v = prev[idx(nr, ng, nb, c)]
                            if (v.isFinite()) { sum += v; count++ }
                        }
                    }
                    if (count > 0) out[idx(r, g, b, c)] = sum / count else remaining = true
                }
            }
            if (!remaining) return out
        }
        // Whole-channel non-finite: identity coordinate per entry.
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            val identity = floatArrayOf(
                r.toFloat() / (size - 1), g.toFloat() / (size - 1), b.toFloat() / (size - 1)
            )
            for (c in 0..2) {
                if (!out[idx(r, g, b, c)].isFinite()) out[idx(r, g, b, c)] = identity[c]
            }
        }
        return out
    }

    /**
     * Some generators write entries blue-fastest instead of the .cube
     * standard red-fastest. Read as standard, skin turns blue and sky
     * turns orange (Prince's Laghari pack, 14 Dec 2026). Detect that
     * exact signature — warm skin sample mapped blue-dominant AND blue
     * sky sample mapped red-dominant, with the transposed reading
     * restoring both — so correct LUTs (incl. B&W and stylised looks
     * that fail either half) are never touched.
     */
    internal fun looksRedBlueTransposed(lut: FloatArray, size: Int): Boolean {
        if (size < 4) return false
        val skin = sample(lut, size, 0.85f, 0.62f, 0.45f)
        val sky = sample(lut, size, 0.30f, 0.60f, 0.90f)
        if (!(skin[2] > skin[0] + 0.15f && sky[0] > sky[2] + 0.15f)) return false
        val transposed = transposeRedBlue(lut, size)
        val skinT = sample(transposed, size, 0.85f, 0.62f, 0.45f)
        val skyT = sample(transposed, size, 0.30f, 0.60f, 0.90f)
        return skinT[0] > skinT[2] && skyT[2] > skyT[0]
    }

    /** Swap the R and B input axes (entry order), values unchanged. */
    internal fun transposeRedBlue(lut: FloatArray, size: Int): FloatArray {
        val out = FloatArray(lut.size)
        for (b in 0 until size) for (g in 0 until size) for (r in 0 until size) {
            val src = (r * size * size + g * size + b) * 3
            val dst = (b * size * size + g * size + r) * 3
            out[dst] = lut[src]
            out[dst + 1] = lut[src + 1]
            out[dst + 2] = lut[src + 2]
        }
        return out
    }

    /** Trilinear sample, standard red-fastest entry order. */
    internal fun sample(lut: FloatArray, size: Int, r: Float, g: Float, b: Float): FloatArray {
        fun axis(v: Float): Triple<Int, Int, Float> {
            val x = v.coerceIn(0f, 1f) * (size - 1)
            val lo = x.toInt().coerceIn(0, size - 1)
            return Triple(lo, minOf(lo + 1, size - 1), x - lo)
        }
        val (r0, r1, rt) = axis(r)
        val (g0, g1, gt) = axis(g)
        val (b0, b1, bt) = axis(b)
        val out = FloatArray(3)
        for ((ri, rf) in listOf(r0 to 1f - rt, r1 to rt))
            for ((gi, gf) in listOf(g0 to 1f - gt, g1 to gt))
                for ((bi, bf) in listOf(b0 to 1f - bt, b1 to bt)) {
                    val w = rf * gf * bf
                    val base = (bi * size * size + gi * size + ri) * 3
                    for (c in 0..2) out[c] += w * lut[base + c]
                }
        return out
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
