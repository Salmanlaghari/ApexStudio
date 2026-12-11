package com.apexstudio.app.data.amimport

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Parser for the plaintext XML scene format used by `.xml` project
 * files and by the `scene.xml` inside `.alight` packages.
 *
 * The format is a documented, community-described interchange format:
 * a `<scene>` root (canvas size, fps, total time in ms, background
 * colour), `<media>` declarations, `<bookmark>` markers and layers
 * (`<shape>`, `<text>`, `<audio>`, `<embedScene>`) in document order
 * (first layer = bottom of the stack). Layer times are milliseconds;
 * keyframe times inside a property are normalised 0..1 across that
 * layer's own window. Colours are `#AARRGGBB` (alpha first).
 * Coordinates are scene pixels with the layer location at its centre;
 * a shape's `size` property holds half-extents, so the displayed
 * width is `2 * size.x * scale.x`.
 *
 * Security: the input is untrusted. DOCTYPE declarations are refused
 * outright (which also kills external entities / XXE and entity
 * expansion), XInclude is off, and element / layer / keyframe counts
 * are capped. Callers additionally cap the input byte size before
 * parsing. This object does no IO and is safe to call off the main
 * thread (which is where callers must call it).
 */
object AmSceneParser {

    const val MAX_XML_BYTES = 16 * 1024 * 1024
    private const val MAX_ELEMENTS = 200_000
    private const val MAX_LAYERS = 5_000
    private const val MAX_KEYFRAMES_PER_PROPERTY = 2_000
    private const val MAX_EMBED_DEPTH = 4
    private const val MAX_TEXT_CHARS = 20_000

    /** Longest timeline accepted: 12 hours in ms. Anything beyond is
     *  clamped, so crafted times cannot overflow timeline math. */
    const val MAX_TIME_MS = 12L * 60 * 60 * 1000

    class AmParseException(message: String) : Exception(message)

    /** One keyframe: [t] is normalised 0..1 across the layer window. */
    data class AmKf(val t: Double, val values: List<Float>, val easing: String?)

    /**
     * An animatable property: either a static [staticValue] or a list
     * of [keyframes]. [valueAt] samples it at a normalised time,
     * applying the segment-start keyframe's easing (the easing stored
     * on a keyframe describes the segment that starts at it).
     */
    data class AmAnimProp(
        val staticValue: List<Float>? = null,
        val keyframes: List<AmKf> = emptyList()
    ) {
        val isAnimated: Boolean get() = keyframes.size > 1 ||
            (keyframes.size == 1 && staticValue == null)

        fun valueAt(tNorm: Double, default: List<Float>): List<Float> {
            staticValue?.let { return it }
            if (keyframes.isEmpty()) return default
            // Keyframes are sorted once at parse time; binary-search
            // the segment instead of re-sorting on every sample.
            if (tNorm <= keyframes.first().t) return keyframes.first().values
            if (tNorm >= keyframes.last().t) return keyframes.last().values
            var lo = 0
            var hi = keyframes.size - 1
            while (hi - lo > 1) {
                val mid = (lo + hi) / 2
                if (keyframes[mid].t <= tNorm) lo = mid else hi = mid
            }
            val a = keyframes[lo]
            val b = keyframes[hi]
            val span = (b.t - a.t).takeIf { it > 0.0 } ?: return b.values
            val frac = AmEasing.evaluate(a.easing, (tNorm - a.t) / span)
            val n = maxOf(a.values.size, b.values.size)
            return List(n) { idx ->
                val av = a.values.getOrElse(idx) { 0f }
                val bv = b.values.getOrElse(idx) { 0f }
                (av + (bv - av) * frac).toFloat()
            }
        }

        /**
         * Easing of the segment containing [tNorm] (declared on the
         * last keyframe at or before it), or null when this property
         * is not animating across that point.
         */
        fun easingForSegment(tNorm: Double): String? {
            if (keyframes.size < 2) return null
            if (tNorm < keyframes.first().t || tNorm >= keyframes.last().t) return null
            return keyframes.lastOrNull { it.t <= tNorm + 1e-9 }?.easing
        }

        /** Easing declared on the keyframe exactly at [tNorm], if any. */
        fun easingAt(tNorm: Double): String? =
            keyframes.firstOrNull { kotlin.math.abs(it.t - tNorm) < 1e-6 }?.easing
    }

    data class AmTransform(
        val location: AmAnimProp = AmAnimProp(),
        val scale: AmAnimProp = AmAnimProp(),
        val rotation: AmAnimProp = AmAnimProp(),
        val opacity: AmAnimProp = AmAnimProp(),
        val hasPivot: Boolean = false
    ) {
        val isAnimated: Boolean
            get() = location.isAnimated || scale.isAnimated ||
                rotation.isAnimated || opacity.isAnimated
    }

    data class AmEffect(
        /** Short effect name with any package prefix stripped. */
        val name: String,
        val properties: Map<String, AmAnimProp> = emptyMap(),
        val stringProperties: Map<String, String> = emptyMap()
    )

    data class AmMedia(
        val uri: String,
        val filename: String?,
        val type: String?,
        val durationMs: Long?,
        val width: Int?,
        val height: Int?
    )

    enum class AmLayerKind { SHAPE, TEXT, AUDIO, EMBED, UNKNOWN }

    data class AmLayer(
        val kind: AmLayerKind,
        val id: String?,
        val label: String?,
        val startMs: Long,
        val endMs: Long,
        val hidden: Boolean = false,
        val blending: String? = null,
        val parentId: String? = null,
        val fillType: String? = null,
        val shapeKind: String? = null,
        val fillImage: String? = null,
        val fillVideo: String? = null,
        val src: String? = null,
        val inTimeMs: Long? = null,
        val outTimeMs: Long? = null,
        val speed: Float = 1f,
        val speedClamped: Boolean = false,
        val transform: AmTransform = AmTransform(),
        val fillColorArgb: Long? = null,
        val gradientStartArgb: Long? = null,
        val gradientEndArgb: Long? = null,
        val size: AmAnimProp = AmAnimProp(),
        val cornerRadiusPx: Float? = null,
        val gain: Float? = null,
        val text: String? = null,
        val textSizePx: Float? = null,
        val font: String? = null,
        val textAlign: String? = null,
        val hasBorder: Boolean = false,
        val hasShadow: Boolean = false,
        val effects: List<AmEffect> = emptyList(),
        val childScene: AmScene? = null,
        val unknownTag: String? = null
    ) {
        val displayName: String
            get() = label?.takeIf { it.isNotBlank() }
                ?: text?.lineSequence()?.firstOrNull()?.take(40)?.takeIf { it.isNotBlank() }
                ?: when (kind) {
                    AmLayerKind.SHAPE -> "Shape"
                    AmLayerKind.TEXT -> "Text"
                    AmLayerKind.AUDIO -> "Audio"
                    AmLayerKind.EMBED -> "Group"
                    AmLayerKind.UNKNOWN -> unknownTag ?: "Layer"
                }
    }

    data class AmScene(
        val title: String?,
        val width: Int,
        val height: Int,
        val fps: Int,
        val totalTimeMs: Long,
        val bgColorArgb: Long?,
        val bookmarksMs: List<Long> = emptyList(),
        val media: List<AmMedia> = emptyList(),
        val layers: List<AmLayer> = emptyList()
    )

    /** Parse [bytes] (already size-capped by the caller). Throws [AmParseException] with a plain-language reason. */
    fun parse(bytes: ByteArray): AmScene {
        if (bytes.size > MAX_XML_BYTES) {
            throw AmParseException("This project file is too large to open safely.")
        }
        val factory = DocumentBuilderFactory.newInstance()
        factory.isNamespaceAware = false
        factory.isXIncludeAware = false
        factory.isExpandEntityReferences = false
        // Refuse DOCTYPE entirely: legitimate scene files never carry
        // one, and this removes external entities (XXE) and entity
        // expansion ("billion laughs") in one move.
        val doctypeDisallowed = runCatching {
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }.isSuccess
        if (!doctypeDisallowed) {
            // Fail closed: every external-entity channel must be
            // disabled, otherwise do not parse at all.
            val hardened = listOf(
                "http://xml.org/sax/features/external-general-entities",
                "http://xml.org/sax/features/external-parameter-entities",
                "http://apache.org/xml/features/nonvalidating/load-external-dtd"
            ).all { feature ->
                runCatching { factory.setFeature(feature, false) }.isSuccess
            }
            if (!hardened) {
                throw AmParseException(
                    "This file could not be opened safely on this device."
                )
            }
        }
        val doc = try {
            factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            throw AmParseException(
                "This file could not be read as a project. It may be damaged, " +
                    "or it is not a project file of this kind."
            )
        }
        val root = doc.documentElement
            ?: throw AmParseException("This file is empty.")
        if (root.tagName != "scene") {
            throw AmParseException(
                "This does not look like a project file of this kind " +
                    "(no scene found inside)."
            )
        }
        if (doc.getElementsByTagName("*").length > MAX_ELEMENTS) {
            throw AmParseException("This project has too many pieces to open safely.")
        }
        val counter = intArrayOf(0)
        return parseScene(root, depth = 0, layerCounter = counter)
    }

    private fun parseScene(el: Element, depth: Int, layerCounter: IntArray): AmScene {
        val width = el.attrInt("width")?.takeIf { it in 16..16384 } ?: 1080
        val height = el.attrInt("height")?.takeIf { it in 16..16384 } ?: 1920
        val media = mutableListOf<AmMedia>()
        val bookmarks = mutableListOf<Long>()
        val layers = mutableListOf<AmLayer>()
        for (child in el.childElements()) {
            when (child.tagName) {
                "media" -> {
                    if (child.hasAttribute("startTime")) {
                        layers += parseLayer(child, depth, layerCounter)
                    } else {
                        parseMedia(child)?.let { media += it }
                    }
                }
                "bookmark" -> child.attrLong("t")?.let {
                    if (it >= 0) bookmarks += it.coerceAtMost(MAX_TIME_MS)
                }
                "shape", "text", "audio", "embedScene" ->
                    layers += parseLayer(child, depth, layerCounter)
                else -> {
                    // Unknown scene-level element: keep it as an
                    // unknown layer so the import report can name it
                    // instead of silently dropping it.
                    if (child.hasAttribute("startTime") || child.hasAttribute("label")) {
                        layers += parseLayer(child, depth, layerCounter)
                    }
                }
            }
        }
        val maxLayerEnd = layers.maxOfOrNull { it.endMs } ?: 0L
        val total = (el.attrLong("totalTime")?.takeIf { it > 0 } ?: maxLayerEnd)
            .coerceAtMost(MAX_TIME_MS)
        return AmScene(
            title = el.getAttribute("title").takeIf { it.isNotBlank() },
            width = width,
            height = height,
            fps = (el.attrInt("fps") ?: 30).coerceIn(1, 120),
            totalTimeMs = total.coerceAtLeast(maxLayerEnd).coerceAtLeast(1L),
            bgColorArgb = parseColor(el.getAttribute("bgcolor")),
            bookmarksMs = bookmarks.sorted(),
            media = media,
            layers = layers
        )
    }

    private fun parseMedia(el: Element): AmMedia? {
        val uri = el.getAttribute("uri").takeIf { it.isNotBlank() } ?: return null
        // Media durations in this format are microseconds.
        val durationUs = el.attrLong("duration")
        return AmMedia(
            uri = uri,
            filename = el.getAttribute("filename").takeIf { it.isNotBlank() }
                ?: el.getAttribute("title").takeIf { it.isNotBlank() },
            type = el.getAttribute("type").takeIf { it.isNotBlank() },
            durationMs = durationUs?.let {
                if (it > 0) (it / 1000L).coerceAtMost(MAX_TIME_MS) else null
            },
            width = el.attrInt("width")?.takeIf { it > 0 },
            height = el.attrInt("height")?.takeIf { it > 0 }
        )
    }

    private fun parseLayer(el: Element, depth: Int, layerCounter: IntArray): AmLayer {
        if (++layerCounter[0] > MAX_LAYERS) {
            throw AmParseException("This project has too many layers to open safely.")
        }
        val kind = when (el.tagName) {
            "shape", "media" -> AmLayerKind.SHAPE
            "text" -> AmLayerKind.TEXT
            "audio" -> AmLayerKind.AUDIO
            "embedScene" -> AmLayerKind.EMBED
            else -> AmLayerKind.UNKNOWN
        }
        val start = (el.attrLong("startTime") ?: 0L).coerceIn(0L, MAX_TIME_MS - 1)
        var end = (el.attrLong("endTime") ?: start).coerceIn(0L, MAX_TIME_MS)
        if (end <= start) end = start + 1L

        var transform = AmTransform()
        var fillColor: Long? = null
        var gradientStart: Long? = null
        var gradientEnd: Long? = null
        var size = AmAnimProp()
        var cornerRadius: Float? = null
        var gain: Float? = null
        var content: String? = null
        var hasBorder = false
        var hasShadow = false
        val effects = mutableListOf<AmEffect>()
        var childScene: AmScene? = null
        var propertyText: String? = null

        for (child in el.childElements()) {
            when (child.tagName) {
                "transform" -> transform = parseTransform(child)
                "fillColor" -> fillColor = parseColor(child.getAttribute("value"))
                "gradient" -> {
                    gradientStart = parseColor(child.getAttribute("startColor"))
                    gradientEnd = parseColor(child.getAttribute("endColor"))
                }
                "content" -> content = child.textContent?.take(MAX_TEXT_CHARS)
                "gain" -> gain = child.attrFloat("value")
                "border", "stroke" -> hasBorder = true
                "shadow" -> hasShadow = true
                "effect" -> parseEffect(child)?.let { effects += it }
                "scene" -> {
                    if (depth < MAX_EMBED_DEPTH) {
                        childScene = parseScene(child, depth + 1, layerCounter)
                    }
                }
                "property" -> {
                    when (child.getAttribute("name")) {
                        "size" -> size = parseAnimProp(child)
                        "cornerRadius" -> cornerRadius =
                            parseAnimProp(child).valueAt(0.0, listOf(0f)).firstOrNull()
                        "text" -> propertyText =
                            child.getAttribute("value").takeIf { it.isNotBlank() }
                                ?.take(MAX_TEXT_CHARS)
                    }
                }
            }
        }

        val shapeKind = el.getAttribute("s").takeIf { it.isNotBlank() }
        val isTextShape = kind == AmLayerKind.SHAPE && shapeKind == ".text"
        return AmLayer(
            kind = if (isTextShape) AmLayerKind.TEXT else kind,
            id = el.getAttribute("id").takeIf { it.isNotBlank() },
            label = el.getAttribute("label").takeIf { it.isNotBlank() },
            startMs = start,
            endMs = end,
            hidden = el.getAttribute("hidden").equals("true", ignoreCase = true),
            blending = el.getAttribute("blending").takeIf { it.isNotBlank() },
            parentId = el.getAttribute("parent").takeIf { it.isNotBlank() },
            fillType = el.getAttribute("fillType").takeIf { it.isNotBlank() },
            shapeKind = shapeKind,
            fillImage = el.getAttribute("fillImage").takeIf { it.isNotBlank() },
            fillVideo = el.getAttribute("fillVideo").takeIf { it.isNotBlank() },
            src = el.getAttribute("src").takeIf { it.isNotBlank() }
                ?: el.getAttribute("uri").takeIf { it.isNotBlank() && kind == AmLayerKind.SHAPE },
            inTimeMs = el.attrLong("inTime")?.coerceIn(0L, MAX_TIME_MS),
            outTimeMs = el.attrLong("outTime")?.coerceIn(0L, MAX_TIME_MS),
            speed = (el.attrFloat("speed") ?: 1f).let {
                // Match the playback sanitizer's range exactly, so
                // trim windows sized here play at the same rate.
                if (it.isFinite() && it > 0f) it.coerceIn(0.1f, 10f) else 1f
            },
            speedClamped = (el.attrFloat("speed") ?: 1f).let {
                it.isFinite() && it > 0f && (it < 0.1f || it > 10f)
            },
            transform = transform,
            fillColorArgb = fillColor,
            gradientStartArgb = gradientStart,
            gradientEndArgb = gradientEnd,
            size = size,
            cornerRadiusPx = cornerRadius,
            gain = gain,
            text = content ?: propertyText,
            textSizePx = el.attrFloat("size"),
            font = el.getAttribute("font").takeIf { it.isNotBlank() },
            textAlign = el.getAttribute("align").takeIf { it.isNotBlank() },
            hasBorder = hasBorder,
            hasShadow = hasShadow,
            effects = effects,
            childScene = childScene,
            unknownTag = if (kind == AmLayerKind.UNKNOWN) el.tagName else null
        )
    }

    private fun parseTransform(el: Element): AmTransform {
        var location = AmAnimProp()
        var scale = AmAnimProp()
        var rotation = AmAnimProp()
        var opacity = AmAnimProp()
        var hasPivot = false
        for (child in el.childElements()) {
            when (child.tagName) {
                "location" -> location = parseAnimProp(child)
                "scale" -> scale = parseAnimProp(child)
                "rotation" -> rotation = parseAnimProp(child)
                "opacity" -> opacity = parseAnimProp(child)
                "pivot" -> {
                    val v = parseAnimProp(child).valueAt(0.0, listOf(0f, 0f))
                    if (v.any { kotlin.math.abs(it) > 0.5f }) hasPivot = true
                }
            }
        }
        return AmTransform(location, scale, rotation, opacity, hasPivot)
    }

    private fun parseEffect(el: Element): AmEffect? {
        val rawId = el.getAttribute("id").takeIf { it.isNotBlank() } ?: return null
        val name = rawId.substringAfterLast('.').ifBlank { rawId }
        val props = mutableMapOf<String, AmAnimProp>()
        val stringProps = mutableMapOf<String, String>()
        for (child in el.childElements()) {
            if (child.tagName != "property") continue
            val propName = child.getAttribute("name").takeIf { it.isNotBlank() } ?: continue
            val rawValue = child.getAttribute("value")
            val numeric = parseAnimProp(child)
            if (numeric.staticValue != null || numeric.keyframes.isNotEmpty()) {
                props[propName] = numeric
            } else if (rawValue.isNotBlank()) {
                stringProps[propName] = rawValue
            }
        }
        return AmEffect(name = name, properties = props, stringProperties = stringProps)
    }

    /**
     * A property element is static (`value="1,2"`) or animated
     * (child `<kf t="0" v="1,2" e="..."/>` list).
     */
    private fun parseAnimProp(el: Element): AmAnimProp {
        val kfs = mutableListOf<AmKf>()
        for (child in el.childElements()) {
            if (child.tagName != "kf") continue
            if (kfs.size >= MAX_KEYFRAMES_PER_PROPERTY) {
                throw AmParseException("This project has too many keyframes to open safely.")
            }
            val t = child.getAttribute("t").toDoubleOrNull() ?: continue
            val values = parseFloatList(child.getAttribute("v")) ?: continue
            kfs += AmKf(
                t = t.coerceIn(0.0, 1.0),
                values = values,
                easing = child.getAttribute("e").takeIf { it.isNotBlank() }
            )
        }
        if (kfs.isNotEmpty()) return AmAnimProp(keyframes = kfs.sortedBy { it.t })
        val static = parseFloatList(el.getAttribute("value"))
        return AmAnimProp(staticValue = static)
    }

    private fun parseFloatList(raw: String?): List<Float>? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(',').map { it.trim().toFloatOrNull() }
        if (parts.any { it == null || !it.isFinite() }) return null
        return parts.filterNotNull()
    }

    /** `#AARRGGBB` (alpha first) or `#RRGGBB` to an ARGB long. */
    fun parseColor(raw: String?): Long? {
        val hex = raw?.trim()?.removePrefix("#") ?: return null
        val value = hex.toLongOrNull(16) ?: return null
        return when (hex.length) {
            8 -> value and 0xFFFFFFFFL
            6 -> 0xFF000000L or (value and 0xFFFFFFL)
            else -> null
        }
    }

    private fun Element.childElements(): List<Element> {
        val out = mutableListOf<Element>()
        val nodes = childNodes
        for (i in 0 until nodes.length) {
            (nodes.item(i) as? Element)?.let { out += it }
        }
        return out
    }

    private fun Element.attrLong(name: String): Long? =
        getAttribute(name).takeIf { it.isNotBlank() }?.toDoubleOrNull()
            ?.takeIf { it.isFinite() }?.toLong()

    private fun Element.attrInt(name: String): Int? =
        getAttribute(name).takeIf { it.isNotBlank() }?.toDoubleOrNull()
            ?.takeIf { it.isFinite() }?.toInt()

    private fun Element.attrFloat(name: String): Float? =
        getAttribute(name).takeIf { it.isNotBlank() }?.toFloatOrNull()
            ?.takeIf { it.isFinite() }
}

/**
 * Easing evaluation for the scene format. Supported exactly:
 * linear, cubic-bezier control points, and the named ease in / out /
 * in-out / hold curves. Anything else (elastic, cyclic, random, …)
 * falls back to linear sampling here and is reported as approximated
 * by the importer — never silently treated as exact.
 */
object AmEasing {

    /** True when [raw] is an easing we can reproduce exactly. */
    fun isSupported(raw: String?): Boolean {
        if (raw.isNullOrBlank()) return true
        val body = raw.trim().removePrefix("local ").trim()
        val head = body.substringBefore(' ').lowercase()
        return head in setOf(
            "linear", "cubicbezier", "easein", "easeout", "easeinout",
            "hold", "step"
        )
    }

    fun evaluate(raw: String?, fraction: Double): Double {
        val t = fraction.coerceIn(0.0, 1.0)
        if (raw.isNullOrBlank()) return t
        val body = raw.trim().removePrefix("local ").trim()
        val parts = body.split(Regex("\\s+"))
        return when (parts.firstOrNull()?.lowercase()) {
            null, "linear" -> t
            "hold", "step" -> 0.0
            "easein" -> t * t
            "easeout" -> 1.0 - (1.0 - t) * (1.0 - t)
            "easeinout" -> if (t < 0.5) 2.0 * t * t else 1.0 - 2.0 * (1.0 - t) * (1.0 - t)
            "cubicbezier" -> {
                val nums = parts.drop(1).mapNotNull { it.toDoubleOrNull() }
                if (nums.size >= 4) cubicBezierY(
                        t,
                        nums[0].coerceIn(0.0, 1.0), nums[1].coerceIn(-2.0, 2.0),
                        nums[2].coerceIn(0.0, 1.0), nums[3].coerceIn(-2.0, 2.0)
                    ) else t
            }
            else -> t
        }
    }

    /** Cubic-bezier control points from [raw], or null. */
    fun bezierPoints(raw: String?): DoubleArray? {
        if (raw.isNullOrBlank()) return null
        val body = raw.trim().removePrefix("local ").trim()
        val parts = body.split(Regex("\\s+"))
        if (!parts.firstOrNull().equals("cubicBezier", ignoreCase = true)) return null
        val nums = parts.drop(1).mapNotNull { it.toDoubleOrNull() }
        if (nums.size < 4 || nums.any { !it.isFinite() }) return null
        // Clamp to a sane finite range: x must stay monotonic for
        // the solver, and unbounded values would overflow to
        // Infinity when stored as Float keyframe controls.
        return doubleArrayOf(
            nums[0].coerceIn(0.0, 1.0), nums[1].coerceIn(-2.0, 2.0),
            nums[2].coerceIn(0.0, 1.0), nums[3].coerceIn(-2.0, 2.0)
        )
    }

    private fun cubicBezierY(x: Double, x1: Double, y1: Double, x2: Double, y2: Double): Double {
        if (x <= 0.0) return 0.0
        if (x >= 1.0) return 1.0
        var lo = 0.0
        var hi = 1.0
        var t = x
        repeat(32) {
            val cx = cubic(t, x1, x2)
            if (kotlin.math.abs(cx - x) < 1e-7) return cubic(t, y1, y2)
            if (cx < x) lo = t else hi = t
            t = (lo + hi) / 2.0
        }
        return cubic(t, y1, y2)
    }

    private fun cubic(t: Double, p1: Double, p2: Double): Double {
        val u = 1.0 - t
        return 3.0 * u * u * t * p1 + 3.0 * u * t * t * p2 + t * t * t
    }
}
