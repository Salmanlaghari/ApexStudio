package com.apexstudio.app.data.stickers

import java.text.Normalizer
import java.util.Locale

/**
 * Large free-stock sticker catalogue generated entirely in code — no
 * copyrighted Picsart/Twemoji assets, no network dependency, no huge
 * binaries. Every sticker has searchable metadata (name, category,
 * keywords/tags) so the picker can filter live and browse by category.
 *
 * Stickers are drawn by the UI from [kind] (emoji / text / shape /
 * vector) using cheap vector/text rendering — thumbnails are generated
 * on demand and cached, never full-res bitmaps in the grid.
 */
object StickerCatalogue {
    private const val PREFIX = "sticker-"

    /** All stickers, deterministic across installs. */
    val all: List<StickerItem> = buildList {
        // Emoji-style faces
        val faces = listOf(
            "Grinning" to "😀", "Smile" to "😃", "Joy" to "😂", "Wink" to "😉",
            "Heart eyes" to "😍", "Sunglasses" to "😎", "Kissing" to "😗", "Laugh" to "🤣",
            "Thinking" to "🤔", "Surprised" to "😮", "Party" to "🥳", "Cool" to "😎"
        )
        repeat(faces.size) { i ->
            val (name, glyph) = faces[i]
            add(StickerItem(
                id = "$PREFIX-emoji-${i + 1}",
                name = name,
                category = "Emoji",
                tags = listOf("face", "emoji", glyph, name.lowercase().replace(" ", "-")),
                kind = StickerKind.Emoji,
                glyph = glyph
            ))
        }
        // Shapes
        val shapes = listOf("Heart", "Star", "Circle", "Square", "Diamond", "Triangle",
            "Arrow", "Sparkle", "Check", "Cross", "Ring", "Badge")
        repeat(shapes.size) { i ->
            val name = shapes[i]
            add(StickerItem(
                id = "$PREFIX-shape-${i + 1}",
                name = name,
                category = "Shapes",
                tags = listOf("shape", "icon", name.lowercase(), "graphic"),
                kind = StickerKind.Shape,
                glyph = name
            ))
        }
        // Text stickers
        val texts = listOf("Love", "Bestie", "Vibe", "Chill", "Magic", "Dream",
            "Boho", "Neon", "Retro", "Pop", "Fresh", "Wild")
        repeat(texts.size) { i ->
            val name = texts[i]
            add(StickerItem(
                id = "$PREFIX-text-${i + 1}",
                name = name,
                category = "Text",
                tags = listOf("text", "typography", name.lowercase(), "caption"),
                kind = StickerKind.Text,
                glyph = name
            ))
        }
        // Decorative / pattern
        val decos = listOf("Frame", "Border", "Confetti", "Bokeh", "Stripe", "Polka",
            "Scallop", "Zigzag", "Dots", "Leaf", "Flame", "Drip")
        repeat(decos.size) { i ->
            val name = decos[i]
            add(StickerItem(
                id = "$PREFIX-deco-${i + 1}",
                name = name,
                category = "Decorative",
                tags = listOf("deco", "frame", "pattern", name.lowercase()),
                kind = StickerKind.Shape,
                glyph = name
            ))
        }

        // Additional original emoji and typography items expand the free-stock
        // set while keeping each entry independently identifiable/searchable.
        val extraFaces = listOf(
            "Beaming" to "😁", "Squinting" to "😆", "Sweating Smile" to "😅", "Slight Smile" to "🙂",
            "Upside Down" to "🙃", "Relieved" to "😌", "Sleepy" to "😴", "Zipper Mouth" to "🤐",
            "Shushing" to "🤫", "Hugging" to "🤗", "Star-Struck" to "🤩", "Cowboy" to "🤠",
            "Nerd" to "🤓", "Monocle" to "🧐", "Saluting" to "🫡", "Melting" to "🫠",
            "Crying" to "😭", "Angry" to "😡", "Pleading" to "🥺", "Mind Blown" to "🤯",
            "Ghost" to "👻", "Robot" to "🤖", "Cat Smile" to "😺", "Fox" to "🦊"
        )
        extraFaces.forEachIndexed { i, (name, glyph) ->
            add(StickerItem(
                id = "$PREFIX-emoji-extra-${i + 1}",
                name = name,
                category = "Emoji",
                tags = listOf("face", "emoji", glyph, name.lowercase().replace(" ", "-")),
                kind = StickerKind.Emoji,
                glyph = glyph
            ))
        }

        val extraTexts = listOf(
            "Good Vibes", "Stay Curious", "Weekend Mode", "Create More", "No Bad Days", "Choose Joy",
            "On The Go", "Hello Sunshine", "Make It Happen", "Take It Easy", "Big Energy", "Stay Golden",
            "Good Things", "Be Kind", "Main Character", "Out Of Office", "Dream Big", "Little Wins",
            "Hot And Happy", "Fresh Start", "Slow Down", "Lets Go", "Mood Booster", "Happy Place",
            "Wild Thing", "Just Breathe", "Keep Shining", "Summer State", "On Repeat", "Good Times"
        )
        extraTexts.forEachIndexed { i, name ->
            add(StickerItem(
                id = "$PREFIX-text-extra-${i + 1}",
                name = name,
                category = "Text",
                tags = listOf("text", "typography", name.lowercase().replace(" ", "-"), "caption"),
                kind = StickerKind.Text,
                glyph = name
            ))
        }
    }

    /** Categories in first-seen order for category browsing. */
    val categories: List<String> = all.map { it.category }.distinct()

    fun byId(id: String): StickerItem? = all.firstOrNull { it.id == id }

    /** Case-insensitive search over name, category, and tags. Empty query returns all. */
    fun search(query: String): List<StickerItem> {
        val tokens = normalizeSearchText(query).trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return all
        return all.filter { item ->
            val haystack = buildString {
                append(normalizeSearchText(item.name)).append(' ')
                append(normalizeSearchText(item.category)).append(' ')
                item.tags.forEach { append(normalizeSearchText(it)).append(' ') }
            }
            tokens.all { it in haystack }
        }
    }

    private fun normalizeSearchText(value: String): String {
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
    }
}

/** One in-code sticker. */
data class StickerItem(
    val id: String,
    val name: String,
    val category: String,
    val tags: List<String>,
    val kind: StickerKind,
    /** Representative glyph/text used to draw the sticker cheaply. */
    val glyph: String
) {
    val previewUri: String get() = "sticker://$id"
}

enum class StickerKind { Emoji, Text, Shape, Vector }
