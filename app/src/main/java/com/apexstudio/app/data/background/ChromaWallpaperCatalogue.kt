package com.apexstudio.app.data.background

import kotlin.math.roundToInt

/**
 * Procedurally generated free-stock chroma wallpaper catalogue.
 *
 * All entries are generated in code (deterministic gradients/patterns/
 * colours) — no copyrighted downloads, no huge binary assets, no network
 * dependency. Each entry has a stable id, a human name and a category so
 * the picker can render a lazy grid of cheap thumbnails.
 *
 * Honest labelling consistent with the rest of the editor: these are
 * software-generated chroma wallpaper backgrounds, not "AI" or licensed
 * stock photography.
 */
object ChromaWallpaperCatalogue {
    private const val PREFIX = "chroma-wallpaper-"

    /** All wallpaper entries, deterministic across installs. */
    val all: List<ChromaWallpaper> = buildList {
        // Gradient families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-gradient-${i + 1}",
                    name = "Gradient ${hue.roundToInt()}°",
                    category = "Gradients",
                    kind = ChromaKind.Gradient,
                    color1 = hsl(hue, 0.6f, 0.55f),
                    color2 = hsl((hue + 60f) % 360f, 0.55f, 0.65f)
                )
            )
        }
        // Solid colour families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-solid-${i + 1}",
                    name = "Solid ${hue.roundToInt()}°",
                    category = "Colours",
                    kind = ChromaKind.Solid,
                    color1 = hsl(hue, 0.45f, 0.5f),
                    color2 = hsl(hue, 0.45f, 0.5f)
                )
            )
        }
        // Duotone families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-duotone-${i + 1}",
                    name = "Duotone ${hue.roundToInt()}°",
                    category = "Duotones",
                    kind = ChromaKind.Duotone,
                    color1 = hsl(hue, 0.7f, 0.4f),
                    color2 = hsl((hue + 180f) % 360f, 0.6f, 0.7f)
                )
            )
        }
        // Pastel families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-pastel-${i + 1}",
                    name = "Pastel ${hue.roundToInt()}°",
                    category = "Pastels",
                    kind = ChromaKind.Pastel,
                    color1 = hsl(hue, 0.3f, 0.85f),
                    color2 = hsl((hue + 90f) % 360f, 0.25f, 0.9f)
                )
            )
        }
        // Deep/moody families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-deep-${i + 1}",
                    name = "Deep ${hue.roundToInt()}°",
                    category = "Moody",
                    kind = ChromaKind.Gradient,
                    color1 = hsl(hue, 0.8f, 0.2f),
                    color2 = hsl((hue + 45f) % 360f, 0.7f, 0.35f)
                )
            )
        }
        // Bright/vivid families
        repeat(12) { i ->
            val hue = (i * 30f).coerceIn(0f, 359f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-vivid-${i + 1}",
                    name = "Vivid ${hue.roundToInt()}°",
                    category = "Vivid",
                    kind = ChromaKind.Gradient,
                    color1 = hsl(hue, 0.9f, 0.5f),
                    color2 = hsl((hue + 120f) % 360f, 0.85f, 0.6f)
                )
            )
        }
        // Neutral families
        repeat(12) { i ->
            val lum = 0.15f + (i * 0.06f).coerceIn(0f, 0.7f)
            add(
                ChromaWallpaper(
                    id = "$PREFIX-neutral-${i + 1}",
                    name = "Neutral ${(lum * 100).roundToInt()}",
                    category = "Neutrals",
                    kind = ChromaKind.Solid,
                    color1 = hsl(0f, 0f, lum),
                    color2 = hsl(0f, 0f, lum)
                )
            )
        }
        // Chroma key friendly (green/blue screen) families
        repeat(16) { i ->
            add(
                ChromaWallpaper(
                    id = "$PREFIX-key-${i + 1}",
                    name = "Chroma Key ${if (i % 2 == 0) "Green" else "Blue"}",
                    category = "Chroma Key",
                    kind = ChromaKind.Solid,
                    color1 = if (i % 2 == 0) hsl(120f, 0.85f, 0.45f) else hsl(205f, 0.85f, 0.45f),
                    color2 = if (i % 2 == 0) hsl(120f, 0.85f, 0.45f) else hsl(205f, 0.85f, 0.45f)
                )
            )
        }
    }

    /** Categories in first-seen order for the category browse tab. */
    val categories: List<String> = all.map { it.category }.distinct()

    /** Lookup by stable id. */
    fun byId(id: String): ChromaWallpaper? = all.firstOrNull { it.id == id }

    private fun hsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - Math.abs(2f * l - 1f).toFloat()) * s
        val x = c * (1f - Math.abs(((h / 60f) % 2f) - 1f).toFloat())
        val m = l - c / 2f
        val (r, g, b) = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val toByte = { v: Float -> ((v + m) * 255f).coerceIn(0f, 255f).toInt() }
        return (0xFF000000.toInt()) or (toByte(r) shl 16) or (toByte(g) shl 8) or toByte(b)
    }
}

/** One procedurally generated chroma wallpaper. */
data class ChromaWallpaper(
    val id: String,
    val name: String,
    val category: String,
    val kind: ChromaKind,
    /** Primary ARGB colour (also used for the cheap grid thumbnail). */
    val color1: Int,
    /** Secondary ARGB colour (for gradients/duotones). */
    val color2: Int
) {
    /** Preview/thumbnail URI — generated deterministically, no asset file. */
    val previewUri: String get() = "chroma-wallpaper://$id"
}

/** Wallpaper generation kind — drives how the thumbnail is drawn cheaply. */
enum class ChromaKind {
    Solid, Gradient, Duotone, Pastel
}
