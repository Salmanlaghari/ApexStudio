package com.apexstudio.app.data.effects

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Prince's 1632-effect library pack (17 Dec 2026): original GLSL
 * effects, 23 categories, brand-free names. The manifest (catalog +
 * inline shaders, 3.6 MB) ships in assets; the 1632 theme PNGs live
 * on Prince's Drive backend as one stored zip and download one
 * effect at a time via HTTP Range — never the whole 30 MB pack.
 *
 * Every shader was compile+render verified by the pack author on a
 * real GLES driver (compile_report/render_report in the pack); here
 * each ES 3.00 shader is transpiled to ES 1.00 for the Media3
 * GLES2 chain (see [PackEffectShader]) so preview and export run
 * the same program. Honest limits: `uTexture2` binds the same input
 * frame (no second clip in the global FX slot) and `uAudio` is 0
 * (no audio analyser in the GL chain) — effects still render from
 * their params/progress, they are not placeholders.
 */
data class PackEffectParam(
    val name: String,
    val default: Float,
    val min: Float,
    val max: Float
) {
    fun clamp(v: Float) = v.coerceIn(min, max)
}

data class PackEffectSpec(
    val id: String,
    val name: String,
    val category: String,
    val engine: String,
    val variant: String,
    val intensity: Float,
    val accentArgb: Int,
    val params: List<PackEffectParam>,
    val tags: List<String>,
    val glsl: String,
    val themeOffset: Long,
    val themeLength: Long,
    val themeSha256: String
) {
    fun paramDefault(name: String): Float =
        params.firstOrNull { it.name == name }?.let { it.clamp(it.default) } ?: 0f
}

data class PackEffectCategory(val label: String, val count: Int)

object PackEffectsRegistry {
    const val ASSET = "effects/effects_manifest.json"
    const val SCHEMA = "apex_effect_v1"
    const val EXPECTED_COUNT = 1632

    // Drive backend pack (Prince's own Drive, anyone-with-link reader).
    const val THEMES_PACK_URL =
        "https://drive.usercontent.google.com/download?id=1bPbgTyEQ11LBBE4w6pwuPGkYiOs-cFqw&export=download&confirm=t"
    const val THEMES_PACK_SIZE_BYTES = 30317883L
    const val THEMES_PACK_SHA256 =
        "11812760b0ca9a1fccb77dcd2f7d0fb4db5c3faa1ae306a7da62b6319aad358e"

    @Volatile
    private var cached: List<PackEffectSpec>? = null

    fun isPackEffectId(id: String?): Boolean =
        id != null && id.startsWith("fx_") && id.length > 3

    /** Pure parse — testable without Android. */
    fun parse(root: JSONObject): List<PackEffectSpec> {
        require(root.optString("schema") == SCHEMA) { "unsupported effects schema" }
        require(root.optInt("version", 0) == 1) { "unsupported effects version" }
        val arr = root.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i ->
            arr.optJSONObject(i)?.let { item(it) }
        }
    }

    private fun item(o: JSONObject): PackEffectSpec? {
        val id = o.optString("id", "")
        val glsl = o.optString("glsl", "")
        if (id.isBlank() || glsl.isBlank()) return null
        val params = (0 until (o.optJSONArray("params")?.length() ?: 0))
            .mapNotNull { i ->
                o.optJSONArray("params")?.optJSONObject(i)?.let { p ->
                    PackEffectParam(
                        name = p.optString("name", ""),
                        default = p.optDouble("default", 0.0).toFloat(),
                        min = p.optDouble("min", 0.0).toFloat(),
                        max = p.optDouble("max", 1.0).toFloat()
                    )
                }
            }
        val rgb = o.optJSONArray("accent")
        val accent = if (rgb != null && rgb.length() >= 3) {
            (0xFF shl 24) or (rgb.optInt(0) shl 16) or
                (rgb.optInt(1) shl 8) or rgb.optInt(2)
        } else {
            0xFF49E0C0.toInt()
        }
        return PackEffectSpec(
            id = id,
            name = o.optString("name", id),
            category = o.optString(
                "categoryLabel", o.optString("category", "")
            ),
            engine = o.optString("engine", ""),
            variant = o.optString("variant", ""),
            intensity = o.optDouble("intensity", 0.8).toFloat().coerceIn(0f, 1f),
            accentArgb = accent,
            params = params,
            tags = (0 until (o.optJSONArray("tags")?.length() ?: 0))
                .mapNotNull { o.optJSONArray("tags")?.optString(it) },
            glsl = glsl,
            themeOffset = o.optLong("themeOffset", -1L),
            themeLength = o.optLong("themeLength", 0L),
            themeSha256 = o.optString("themeSha256", "")
        )
    }

    /** Load once and cache; call off the main thread first time. */
    fun load(context: Context): List<PackEffectSpec> {
        cached?.let { return it }
        synchronized(this) {
            cached?.let { return it }
            val parsed = parse(
                JSONObject(
                    context.applicationContext.assets.open(ASSET)
                        .bufferedReader().readText()
                )
            )
            cached = parsed
            return parsed
        }
    }

    fun byId(context: Context, id: String?): PackEffectSpec? {
        if (!isPackEffectId(id)) return null
        return load(context).firstOrNull { it.id == id }
    }

    fun categories(items: List<PackEffectSpec>): List<PackEffectCategory> =
        items.groupingBy { it.category }.eachCount()
            .entries.map { PackEffectCategory(it.key, it.value) }

    fun search(
        items: List<PackEffectSpec>,
        query: String,
        category: String? = null,
        favourites: Set<String> = emptySet(),
        onlyFavourites: Boolean = false
    ): List<PackEffectSpec> {
        val q = query.trim().lowercase()
        return items.filter { e ->
            (category == null || e.category == category) &&
                (!onlyFavourites || e.id in favourites) &&
                (q.isBlank() || e.name.lowercase().contains(q) ||
                    e.id.lowercase().contains(q) ||
                    e.engine.lowercase().contains(q) ||
                    e.variant.lowercase().contains(q) ||
                    e.category.lowercase().contains(q) ||
                    e.tags.any { it.contains(q) })
        }
    }
}

/**
 * GLSL ES 3.00 → ES 1.00 transpile for the Media3 GLES2 chain.
 * The pack shaders use a fixed shape (vTexCoord in, fragColor out,
 * texture() sampling), so the transform is exact, not heuristic.
 */
object PackEffectShader {
    fun toGles2(glslEs3: String): String {
        var out = glslEs3.lineSequence()
            .filterNot { it.trim().startsWith("#version") }
            .joinToString("\n")
        out = out.replace(
            Regex("""\bin\s+vec2\s+vTexCoord\s*;"""),
            "varying vec2 vTextureCoord;"
        )
        out = out.replace(Regex("""\bvTexCoord\b"""), "vTextureCoord")
        out = out.replace(Regex("""\bout\s+vec4\s+fragColor\s*;"""), "")
        out = out.replace(Regex("""\bfragColor\b"""), "gl_FragColor")
        out = out.replace(Regex("""\btexture\s*\("""), "texture2D(")
        return out
    }

    /** Looping 0..1 progress over 4s, scaled by the FX speed slider. */
    fun progressFor(presentationTimeUs: Long, speed: Float): Float {
        val seconds = (presentationTimeUs.coerceAtLeast(0L) / 1_000_000f) *
            speed.coerceIn(0.1f, 4f)
        val cycle = seconds / 4f
        return cycle - kotlin.math.floor(cycle)
    }
}

/**
 * On-demand per-effect theme download: Range request for exactly
 * one effect's PNG (~18 KB) from the Drive pack zip, SHA-256
 * verified and cached. A 200 (Range ignored) is refused so the
 * whole pack never downloads by accident.
 */
object PackEffectThemeDownloader {

    fun cacheDir(context: Context): File =
        File(context.filesDir, "effects1632/themes").apply { mkdirs() }

    fun cachedFile(context: Context, spec: PackEffectSpec): File =
        File(cacheDir(context), "${spec.id}.png")

    fun isCached(context: Context, spec: PackEffectSpec): Boolean {
        val f = cachedFile(context, spec)
        return f.isFile && spec.themeLength > 0 && f.length() == spec.themeLength
    }

    fun cachedIds(context: Context): Set<String> =
        cacheDir(context).listFiles()
            ?.filter { it.isFile && it.length() > 0 }
            ?.map { it.nameWithoutExtension }
            ?.toSet()
            ?: emptySet()

    sealed interface Result {
        data class Ready(val file: File) : Result
        data class Failed(val message: String) : Result
    }

    suspend fun download(
        context: Context,
        spec: PackEffectSpec,
        onProgress: (Float) -> Unit
    ): Result = withContext(Dispatchers.IO) {
        val target = cachedFile(context, spec)
        if (isCached(context, spec)) {
            onProgress(1f)
            return@withContext Result.Ready(target)
        }
        if (spec.themeOffset < 0 || spec.themeLength <= 0) {
            return@withContext Result.Failed(
                "Ye effect abhi tayyar nahi. Dobara try karein."
            )
        }
        val tmp = File(target.parentFile, "${spec.id}.part")
        try {
            val conn = (URL(PackEffectsRegistry.THEMES_PACK_URL)
                .openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty(
                    "Range",
                    "bytes=${spec.themeOffset}-" +
                        "${spec.themeOffset + spec.themeLength - 1}"
                )
            }
            try {
                val rangeTotal = conn.getHeaderField("Content-Range")
                    ?.substringAfter('/', "")?.toLongOrNull()
                if (rangeTotal != null &&
                    rangeTotal != PackEffectsRegistry.THEMES_PACK_SIZE_BYTES
                ) {
                    return@withContext Result.Failed(
                        "Effect pack purana ho gaya hai. " +
                            "App update karke dobara try karein."
                    )
                }
                if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) {
                    return@withContext Result.Failed(
                        "Download nahi ho saka. Internet check karke dobara tap karein."
                    )
                }
                val digest = MessageDigest.getInstance("SHA-256")
                var done = 0L
                conn.inputStream.use { input ->
                    tmp.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            digest.update(buffer, 0, read)
                            done += read
                            onProgress(
                                (done.toFloat() / spec.themeLength)
                                    .coerceIn(0f, 1f)
                            )
                        }
                    }
                }
                val sha = digest.digest()
                    .joinToString("") { "%02x".format(it) }
                if (done != spec.themeLength || sha != spec.themeSha256) {
                    tmp.delete()
                    return@withContext Result.Failed(
                        "Download adhoora reh gaya. Dobara tap karein."
                    )
                }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                onProgress(1f)
                Result.Ready(target)
            } finally {
                conn.disconnect()
            }
        } catch (e: CancellationException) {
            tmp.delete()
            throw e
        } catch (e: Exception) {
            tmp.delete()
            Result.Failed(
                "Download nahi ho saka. Internet check karke dobara tap karein."
            )
        }
    }
}
