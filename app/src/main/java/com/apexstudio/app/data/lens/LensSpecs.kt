package com.apexstudio.app.data.lens

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LensParam(val name: String, val default: Float, val min: Float, val max: Float)

data class LensSpec(
    val id: String, val name: String, val engine: String, val variant: String,
    val category: String, val tabs: List<String>, val badge: String,
    val star: Boolean, val counter: String?, val intensity: Float,
    val accent: Int, val params: List<LensParam>, val blend: String,
    val anchor: String, val motion: String, val trigger: String,
    val tags: List<String>, val glsl: String,
    val themeOffset: Long, val themeLength: Long, val themeSha256: String
)

object LensRegistry {
    const val ASSET = "lens/lens_manifest.json"
    const val SCHEMA = "apex_lens_v1"
    const val THEMES_PACK_URL =
        "https://drive.usercontent.google.com/download?id=1_fVNTb7Khm7eHMON25oF9lPnxi_XjdJ3&export=download&confirm=t"
    const val THEMES_PACK_SIZE_BYTES = 21321250L
    val TABS = listOf(
        "New", "Trending", "Appearance", "AI", "Spotlight",
        "Face cover", "Friends", "Lens+", "Games", "Top 2026"
    )

    private var cached: List<LensSpec>? = null

    fun isLensId(id: String?): Boolean =
        id != null && id.startsWith("lens_") && id.removePrefix("lens_").all { it.isDigit() }

    fun parse(root: JSONObject): List<LensSpec> {
        require(root.optString("schema") == SCHEMA) { "unsupported lens schema" }
        val arr = root.optJSONArray("items") ?: JSONArray()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { item(it) } }
    }

    private fun strings(o: JSONObject, key: String): List<String> =
        (0 until (o.optJSONArray(key)?.length() ?: 0)).mapNotNull {
            o.optJSONArray(key)?.optString(it)?.takeIf { s -> s.isNotBlank() }
        }

    private fun item(o: JSONObject): LensSpec? {
        val id = o.optString("id", ""); if (!isLensId(id)) return null
        val glsl = o.optString("glsl", ""); if (glsl.isBlank()) return null
        val rgb = o.optJSONArray("accent")
        val accent = if (rgb != null && rgb.length() >= 3) {
            (0xFF shl 24) or (rgb.optInt(0) shl 16) or (rgb.optInt(1) shl 8) or rgb.optInt(2)
        } else 0xFF49E0C0.toInt()
        val theme = o.optJSONObject("theme") ?: JSONObject()
        val face = o.optJSONObject("face") ?: JSONObject()
        val render = o.optJSONObject("render") ?: JSONObject()
        val params = (0 until (o.optJSONArray("params")?.length() ?: 0)).mapNotNull { i ->
            o.optJSONArray("params")?.optJSONObject(i)?.let { p ->
                LensParam(
                    p.optString("name", ""),
                    p.optDouble("default", 0.0).toFloat(),
                    p.optDouble("min", 0.0).toFloat(),
                    p.optDouble("max", 1.0).toFloat()
                )
            }
        }.filter { it.name.isNotBlank() }
        return LensSpec(
            id = id,
            name = o.optString("name", id),
            engine = o.optString("engine", ""),
            variant = o.optString("variant", ""),
            category = o.optString("category", ""),
            tabs = strings(o, "tabs"),
            badge = o.optString("badge", "none"),
            star = o.optBoolean("star", false),
            counter = o.optString("counter", "").takeIf { it.isNotBlank() && it != "null" },
            intensity = o.optDouble("intensity", 0.8).toFloat().coerceIn(0.05f, 1f),
            accent = accent,
            params = params,
            blend = render.optString("blend", "NORMAL"),
            anchor = face.optString("anchor", "SCREEN"),
            motion = face.optString("motion", "NONE"),
            trigger = face.optString("trigger", ""),
            tags = strings(o, "tags"),
            glsl = glsl,
            themeOffset = theme.optLong("offset", -1L),
            themeLength = theme.optLong("length", 0L),
            themeSha256 = theme.optString("sha256", "")
        )
    }

    @Synchronized
    fun loadCached(ctx: Context): List<LensSpec> {
        cached?.let { return it }
        val loaded = runCatching {
            ctx.assets.open(ASSET).bufferedReader().use { parse(JSONObject(it.readText())) }
        }.getOrDefault(emptyList())
        if (loaded.isNotEmpty()) cached = loaded
        return loaded
    }

    fun byId(ctx: Context, id: String?): LensSpec? =
        if (!isLensId(id)) null else loadCached(ctx).firstOrNull { it.id == id }

    fun search(items: List<LensSpec>, query: String, tab: String?): List<LensSpec> {
        val q = query.trim().lowercase()
        return items.filter { spec ->
            (tab == null || tab in spec.tabs) &&
                (q.isEmpty() || spec.name.lowercase().contains(q) ||
                    spec.engine.lowercase().contains(q) ||
                    spec.category.lowercase().contains(q) ||
                    spec.tags.any { it.contains(q) })
        }
    }

    fun thumbAsset(spec: LensSpec) = "lens/thumbs/${spec.id}.webp"
}
