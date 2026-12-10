package com.apexstudio.app.data.text

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Speech / thought bubble text templates (round-2 device feedback,
 * Prince 10 Dec 2026: "template, fonts, styles, effects, animation,
 * bubbles, presets").
 *
 * Every shape is original geometry computed here — no licensed
 * artwork, no downloaded assets. The catalogue is shapes x colour
 * themes; applying one sets [com.apexstudio.app.domain.model.TextOverlay.bubbleShape]
 * / bubbleColorArgb / bubbleOutlineArgb on the text overlay, so the
 * bubble is a normal text-lane item whose words stay editable.
 *
 * Preview + export parity: both renderers draw the SAME primitive
 * list from [primitives] — the Compose preview
 * (AnimatedTextOverlayView) and the export sprite renderer
 * (TextSpriteRenderer) only differ in the canvas API they feed the
 * primitives to.
 */
object TextBubble {

    enum class Shape(val id: String, val label: String) {
        ROUND("round", "Round"),
        RECT("rect", "Box"),
        OVAL("oval", "Oval"),
        CLOUD("cloud", "Cloud"),
        THOUGHT("thought", "Thought"),
        BURST("burst", "Burst"),
        TAG("tag", "Tag"),
        PILL("pill", "Pill");

        companion object {
            fun fromId(id: String?): Shape? = entries.firstOrNull { it.id == id }
        }
    }

    /** Where the bubble tail points. NONE hides the tail. */
    enum class Tail(val id: String, val label: String) {
        BOTTOM_LEFT("bottom_left", "Bottom left"),
        BOTTOM_RIGHT("bottom_right", "Bottom right"),
        TOP_LEFT("top_left", "Top left"),
        TOP_RIGHT("top_right", "Top right"),
        NONE("none", "No tail");

        companion object {
            fun fromId(id: String?): Tail =
                entries.firstOrNull { it.id == id } ?: BOTTOM_LEFT
        }
    }

    data class Theme(
        val id: String,
        val label: String,
        val fillArgb: Long,
        val textArgb: Long,
        val outlineArgb: Long
    )

    val themes: List<Theme> = listOf(
        Theme("classic", "Classic", 0xFFFFFFFFL, 0xFF14181FL, 0xFF14181FL),
        Theme("ink", "Ink", 0xFF14181FL, 0xFFFFFFFFL, 0xFFFFFFFFL),
        Theme("sunny", "Sunny", 0xFFFFD93DL, 0xFF3A2A00L, 0xFF3A2A00L),
        Theme("berry", "Berry", 0xFFFF4D7EL, 0xFFFFFFFFL, 0xFF7A1030L),
        Theme("sky", "Sky", 0xFF4DC3FFL, 0xFF06283DL, 0xFF06283DL),
        Theme("mint", "Mint", 0xFF3DDC97L, 0xFF06301FL, 0xFF06301FL)
    )

    data class BubbleTemplate(
        val shape: Shape,
        val theme: Theme
    ) {
        val id: String get() = "bubble_${shape.id}_${theme.id}"
        val label: String get() = "${shape.label} · ${theme.label}"
    }

    /** Full catalogue: every shape in every theme (8 x 6 = 48). */
    val catalogue: List<BubbleTemplate> =
        Shape.entries.flatMap { shape -> themes.map { theme -> BubbleTemplate(shape, theme) } }

    fun template(shapeId: String?, themeId: String?): BubbleTemplate? {
        val shape = Shape.fromId(shapeId) ?: return null
        val theme = themes.firstOrNull { it.id == themeId } ?: return null
        return BubbleTemplate(shape, theme)
    }

    // ---- Shared geometry -------------------------------------------------

    /** One filled+outlined primitive in absolute canvas pixels. */
    sealed interface Primitive {
        data class RoundRect(
            val left: Float, val top: Float, val right: Float, val bottom: Float,
            val radius: Float
        ) : Primitive

        data class Ellipse(
            val left: Float, val top: Float, val right: Float, val bottom: Float
        ) : Primitive

        data class Circle(val cx: Float, val cy: Float, val radius: Float) : Primitive

        /** Closed polygon, points as x,y pairs in order. */
        data class Polygon(val points: List<Pair<Float, Float>>) : Primitive
    }

    /**
     * Primitives for [shape] inside the text block rect
     * (left, top, right, bottom), expanded by [padX]/[padY] so the
     * bubble wraps the words with breathing room. The tail (when the
     * shape has one and [tail] is not NONE) extends past the rect on
     * the tail side by roughly one line height.
     */
    fun primitives(
        shape: Shape,
        tail: Tail,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        padX: Float,
        padY: Float
    ): List<Primitive> {
        val l = left - padX
        val t = top - padY
        val r = right + padX
        val b = bottom + padY
        val w = (r - l).coerceAtLeast(1f)
        val h = (b - t).coerceAtLeast(1f)
        val tailLen = h * 0.42f
        val out = mutableListOf<Primitive>()
        when (shape) {
            Shape.ROUND -> {
                out += tailPolygon(tail, l, t, r, b, tailLen)
                out += Primitive.RoundRect(l, t, r, b, minOf(w, h) * 0.32f)
            }
            Shape.RECT -> {
                out += tailPolygon(tail, l, t, r, b, tailLen)
                out += Primitive.RoundRect(l, t, r, b, minOf(w, h) * 0.10f)
            }
            Shape.PILL -> {
                out += tailPolygon(tail, l, t, r, b, tailLen * 0.8f)
                out += Primitive.RoundRect(l, t, r, b, h / 2f)
            }
            Shape.OVAL -> {
                out += tailPolygon(tail, l, t, r, b, tailLen)
                out += Primitive.Ellipse(l, t, r, b)
            }
            Shape.CLOUD -> {
                // Scalloped cloud: a ring of overlapping circles over
                // the body ellipse. Deterministic bump placement.
                out += Primitive.Ellipse(l, t, r, b)
                val bumps = 9
                val cx = (l + r) / 2f
                val cy = (t + b) / 2f
                for (i in 0 until bumps) {
                    val angle = (i.toFloat() / bumps) * (2f * PI.toFloat())
                    val bx = cx + cos(angle) * w * 0.40f
                    val by = cy + sin(angle) * h * 0.40f
                    out += Primitive.Circle(bx, by, minOf(w, h) * 0.20f)
                }
                // A cloud is a speech shape: pointed tail, not the
                // trailing thought dots (those belong to THOUGHT).
                out += tailPolygon(tail, l, t, r, b, tailLen)
            }
            Shape.THOUGHT -> {
                out += Primitive.Ellipse(l, t, r, b)
                out += thoughtDots(tail, l, t, r, b, tailLen)
            }
            Shape.BURST -> {
                // Comic burst: alternating outer/inner star polygon.
                val cx = (l + r) / 2f
                val cy = (t + b) / 2f
                val spikes = 12
                val points = mutableListOf<Pair<Float, Float>>()
                for (i in 0 until spikes * 2) {
                    val angle = (i.toFloat() / (spikes * 2)) * (2f * PI.toFloat())
                    val outer = i % 2 == 0
                    val rx = w * if (outer) 0.56f else 0.46f
                    val ry = h * if (outer) 0.62f else 0.48f
                    points += (cx + cos(angle) * rx) to (cy + sin(angle) * ry)
                }
                out += Primitive.Polygon(points)
            }
            Shape.TAG -> {
                // Price-tag / pointed banner: rectangle with a point
                // on the tail side.
                val point = when (tail) {
                    Tail.TOP_LEFT, Tail.TOP_RIGHT ->
                        listOf(l to t, (l + r) / 2f to t - tailLen, r to t, r to b, l to b)
                    Tail.NONE ->
                        listOf(l to t, r to t, r to b, l to b)
                    else ->
                        listOf(l to t, r to t, r to b, (l + r) / 2f to b + tailLen, l to b)
                }
                out += Primitive.Polygon(point)
            }
        }
        return out
    }

    private fun tailPolygon(
        tail: Tail,
        l: Float, t: Float, r: Float, b: Float,
        tailLen: Float
    ): List<Primitive> {
        val w = r - l
        val base = w * 0.16f
        val points = when (tail) {
            Tail.BOTTOM_LEFT -> listOf(
                (l + w * 0.22f) to (b - 1f),
                (l + w * 0.22f + base) to (b - 1f),
                (l + w * 0.10f) to (b + tailLen)
            )
            Tail.BOTTOM_RIGHT -> listOf(
                (r - w * 0.22f - base) to (b - 1f),
                (r - w * 0.22f) to (b - 1f),
                (r - w * 0.10f) to (b + tailLen)
            )
            Tail.TOP_LEFT -> listOf(
                (l + w * 0.22f) to (t + 1f),
                (l + w * 0.22f + base) to (t + 1f),
                (l + w * 0.10f) to (t - tailLen)
            )
            Tail.TOP_RIGHT -> listOf(
                (r - w * 0.22f - base) to (t + 1f),
                (r - w * 0.22f) to (t + 1f),
                (r - w * 0.10f) to (t - tailLen)
            )
            Tail.NONE -> return emptyList()
        }
        return listOf(Primitive.Polygon(points))
    }

    /** Shrinking thought dots trailing toward the tail corner. */
    private fun thoughtDots(
        tail: Tail,
        l: Float, t: Float, r: Float, b: Float,
        tailLen: Float
    ): List<Primitive> {
        if (tail == Tail.NONE) return emptyList()
        val h = b - t
        val startX = if (tail == Tail.BOTTOM_LEFT || tail == Tail.TOP_LEFT) l + (r - l) * 0.18f
            else r - (r - l) * 0.18f
        val dirX = if (tail == Tail.BOTTOM_LEFT || tail == Tail.TOP_LEFT) -1f else 1f
        val startY = if (tail == Tail.TOP_LEFT || tail == Tail.TOP_RIGHT) t else b
        val dirY = if (tail == Tail.TOP_LEFT || tail == Tail.TOP_RIGHT) -1f else 1f
        return listOf(
            Primitive.Circle(
                startX + dirX * tailLen * 0.35f,
                startY + dirY * tailLen * 0.55f,
                h * 0.13f
            ),
            Primitive.Circle(
                startX + dirX * tailLen * 0.75f,
                startY + dirY * tailLen * 1.05f,
                h * 0.08f
            )
        )
    }

    /**
     * Word-wrap [text] so every line measures at most [maxWidth]
     * under [measure]. Explicit newlines are honoured; a single word
     * longer than the line is kept whole (the renderers shrink-to-fit
     * as a backstop). Used by the export sprite renderer; the Compose
     * preview wraps with the same max-width fraction.
     */
    fun wrapLines(text: String, maxWidth: Float, measure: (String) -> Float): List<String> {
        if (text.isEmpty()) return listOf("")
        val lines = mutableListOf<String>()
        for (paragraph in text.split("\n")) {
            val words = paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (words.isEmpty()) {
                lines += ""
                continue
            }
            var current = words.first()
            for (word in words.drop(1)) {
                val candidate = "$current $word"
                if (measure(candidate) <= maxWidth) {
                    current = candidate
                } else {
                    lines += current
                    current = word
                }
            }
            lines += current
        }
        return lines
    }

    /** Bubble text wraps to this fraction of the frame width. */
    const val MAX_BUBBLE_WIDTH_FRACTION = 0.62f
}
