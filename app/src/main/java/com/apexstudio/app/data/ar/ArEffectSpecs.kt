package com.apexstudio.app.data.ar

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * AI/AR 644 effects pack (Prince, 17 Dec 2026).
 *
 * Bundled in the APK: this slim manifest (render spec per effect) and a
 * 128px WebP preview thumbnail per effect, so the panel shows a real
 * preview image for every card instantly. NOT bundled: the 644 full
 * 512px theme PNGs (37 MB) — they live in one stored (uncompressed
 * entries) zip on Prince's Drive backend and each effect's theme is
 * downloaded on its own with an HTTP Range request when its card is
 * tapped (see [AiArThemeDownloader]), then cached on device.
 */
enum class ArAnchor { FACE, EYES, MOUTH, SCREEN }
enum class ArBlend { NORMAL, ADD, SCREEN, MULTIPLY }
enum class ArLayer { FRONT, BEHIND, SCREEN }
enum class MotionControl {
    NONE, BLINK, HEAD_TILT, SMILE, MOUTH_OPEN, EYEBROW, SHAKE, NOD, HAND_WAVE
}

data class ArEffectSpec(
    val id: String,
    val name: String,
    val category: String,
    val categoryLabel: String,
    val pack: String,
    val intensity: Float,
    val anchor: ArAnchor,
    val mesh: Boolean,
    val motion: MotionControl,
    val sensitivity: Float,
    val trigger: String,
    val layer: ArLayer,
    val blend: ArBlend,
    val glow: Float,
    val tags: List<String>,
    val accent: Int,
    /** Byte range of this effect's full theme PNG inside the Drive zip. */
    val themeOffset: Long,
    val themeLength: Long,
    val themeSha256: String
)

object AiArEffectsRegistry {
    const val ASSET = "ar_effects/ai_ar_effects_manifest.json"
    const val SCHEMA = "ar_effect_v1"
    const val EXPECTED_COUNT = 644

    // Drive backend pack (Prince's own Drive, anyone-with-link reader).
    // Stored zip: each theme PNG is one uncompressed entry, so a Range
    // request fetches exactly one effect's theme (~58 KB), never 37 MB.
    const val THEMES_PACK_URL =
        "https://drive.usercontent.google.com/download?id=1nR539uJJxDkWRHqnTKALSB8YOwfFaflq&export=download&confirm=t"
    const val THEMES_PACK_SIZE_BYTES = 37092411L
    const val THEMES_PACK_SHA256 =
        "f5e05512434a395ceb8e246936adde53f5618becc50eb8359ec07ee175116261"

    @Volatile
    private var cached: List<ArEffectSpec>? = null

    /** Pure parse — testable without Android. */
    fun parse(root: JSONObject): List<ArEffectSpec> {
        require(root.optString("schema") == SCHEMA) { "unsupported AR effect schema" }
        require(root.optInt("version", 0) == 1) { "unsupported AR effect version" }
        val arr = root.optJSONArray("items") ?: JSONArray()
        val items = (0 until arr.length())
            .mapNotNull { i -> arr.optJSONObject(i)?.let { item(it) } }
        val declared = root.optInt("count", items.size)
        require(items.size == declared) {
            "AR manifest corrupt: $declared declared, ${items.size} parsed"
        }
        return items
    }

    private fun item(o: JSONObject): ArEffectSpec? {
        val id = o.optString("id", ""); if (id.isBlank()) return null
        val face = o.optJSONObject("face") ?: JSONObject()
        val motion = o.optJSONObject("motion") ?: JSONObject()
        val render = o.optJSONObject("render") ?: JSONObject()
        val theme = o.optJSONObject("theme") ?: JSONObject()
        val rgb = o.optJSONArray("accent")
        val accent = if (rgb != null && rgb.length() >= 3)
            (0xFF shl 24) or (rgb.optInt(0) shl 16) or (rgb.optInt(1) shl 8) or rgb.optInt(2)
        else 0xFFFF2D55.toInt()
        return ArEffectSpec(
            id = id,
            name = o.optString("name", id),
            category = o.optString("category", ""),
            categoryLabel = o.optString("categoryLabel", ""),
            pack = o.optString("pack", "All Packs"),
            intensity = o.optDouble("intensity", .8).toFloat().coerceIn(0f, 1f),
            anchor = enum(face.optString("anchor", "FACE"), ArAnchor.FACE),
            mesh = face.optBoolean("mesh", true),
            motion = enum(motion.optString("control", "NONE"), MotionControl.NONE),
            sensitivity = motion.optDouble("sensitivity", .5).toFloat().coerceIn(0f, 1f),
            trigger = motion.optString("trigger", "ALWAYS"),
            layer = enum(render.optString("layer", "FRONT"), ArLayer.FRONT),
            blend = enum(render.optString("blend", "NORMAL"), ArBlend.NORMAL),
            glow = o.optDouble("glow", .6).toFloat().coerceIn(0f, 1f),
            tags = (0 until (o.optJSONArray("tags")?.length() ?: 0))
                .mapNotNull { o.optJSONArray("tags")?.optString(it) },
            accent = accent,
            themeOffset = theme.optLong("offset", -1L),
            themeLength = theme.optLong("length", 0L),
            themeSha256 = theme.optString("sha256", "")
        )
    }

    private inline fun <reified E : Enum<E>> enum(v: String, fallback: E): E =
        runCatching { java.lang.Enum.valueOf(E::class.java, v) }.getOrDefault(fallback)

    fun load(ctx: Context, asset: String = ASSET): List<ArEffectSpec> =
        parse(JSONObject(ctx.assets.open(asset).bufferedReader().readText()))

    /** Cached load; parse once per process. Call off the main thread first time. */
    fun loadCached(ctx: Context): List<ArEffectSpec> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching { load(ctx.applicationContext) }
                .getOrDefault(emptyList()).also { cached = it }
        }
    }

    fun byId(ctx: Context, id: String?): ArEffectSpec? =
        id?.let { wanted -> loadCached(ctx).firstOrNull { it.id == wanted } }

    /** True for ids that belong to this pack (not the 14 built-in AR presets). */
    fun isPackEffectId(id: String?): Boolean =
        id != null && PACK_ID_REGEX.matches(id)

    private val PACK_ID_REGEX = Regex(
        "ar_(glasses|natural|big_eyes|motion_control|face_eyes|beauty_glow|" +
            "festival|masks_morph|hair_makeup|depth_3d|distortion_fun|ar_overlay)_\\d{3}"
    )

    fun categories(items: List<ArEffectSpec>): List<String> =
        items.map { it.categoryLabel }.distinct()

    fun search(
        items: List<ArEffectSpec>,
        query: String,
        categoryLabel: String? = null
    ): List<ArEffectSpec> {
        val q = query.trim().lowercase()
        return items.filter { e ->
            (categoryLabel == null || e.categoryLabel == categoryLabel) &&
                (q.isBlank() || e.name.lowercase().contains(q) ||
                    e.id.lowercase().contains(q) ||
                    e.categoryLabel.lowercase().contains(q) ||
                    e.tags.any { it.lowercase().contains(q) } ||
                    e.motion.name.lowercase().contains(q))
        }
    }

    /** Bundled 128px preview thumbnail asset for a card. */
    fun thumbAsset(e: ArEffectSpec) = "ar_effects/thumbs/${e.id}.webp"
}
