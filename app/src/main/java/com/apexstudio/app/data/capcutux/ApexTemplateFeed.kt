package com.apexstudio.app.data.capcutux

import kotlin.math.abs

/**
 * Pure-Kotlin marketplace feed logic for the CapCut-style Templates screen.
 *
 * Completely decoupled from any specific catalog implementation so it can wrap
 * either built-in offline starter templates or external catalogs via
 * [fromSources]. Usage counts, creators, badges, and palette thumbnails are
 * deterministic local display data (zero network, 100% free, no paywall).
 */
data class TemplateFeedSourceItem(
    val id: String,
    val title: String,
    val category: String,
    val durationSec: Int = 15,
    val aspectLabel: String = "9:16",
    val startColorArgb: Long? = null,
    val endColorArgb: Long? = null,
    val accentColorArgb: Long? = null,
    val tags: List<String> = emptyList(),
    val isNew: Boolean = false
)

data class TemplateFeedCard(
    val id: String,
    val title: String,
    val category: String,
    val creatorName: String,
    val usageCount: Long,
    val usageLabel: String,
    val badgeLabel: String,
    val isNew: Boolean,
    val startColorArgb: Long,
    val endColorArgb: Long,
    val accentColorArgb: Long,
    val durationSec: Int,
    val aspectLabel: String,
    val tags: List<String>,
    val orderIndex: Int
)

enum class TemplateFeedSort(val label: String) {
    POPULAR("Popular"),
    NEWEST("Newest"),
    AZ("A–Z")
}

object ApexTemplateFeed {

    val categoryChips: List<String> = listOf(
        "For you",
        "Trending",
        "Velocity",
        "Lyrics",
        "Cinematic",
        "Birthday",
        "Travel",
        "Neon",
        "Retro",
        "Minimal"
    )

    private val creatorHandles: List<String> = listOf(
        "@apex.cuts",
        "@rizwan.edits",
        "@studio.noir",
        "@zara.motion",
        "@hamza.vfx",
        "@luna.frames",
        "@kiran.reels",
        "@ali.cine",
        "@mira.beats",
        "@omar.loop"
    )

    private val badgeOptions: List<String> = listOf(
        "Free",
        "Trending",
        "AI UHD",
        "No watermark"
    )

    private data class PaletteTriple(val start: Long, val end: Long, val accent: Long)

    private val palettes: List<PaletteTriple> = listOf(
        PaletteTriple(0xFF0A192FL, 0xFF00B8D4L, 0xFF7DFFFFL),
        PaletteTriple(0xFF1A0826L, 0xFF7C4DFFL, 0xFFFF4081L),
        PaletteTriple(0xFF2B0A16L, 0xFFE91E63L, 0xFFFFD54FL),
        PaletteTriple(0xFF081C15L, 0xFF10B981L, 0xFFA7FFEBL),
        PaletteTriple(0xFF241406L, 0xFFF59E0BL, 0xFFFFF3C4L),
        PaletteTriple(0xFF0F172AL, 0xFF3B82F6L, 0xFF38BDF8L),
        PaletteTriple(0xFF1F0A0AL, 0xFFEF4444L, 0xFFFF8A80L),
        PaletteTriple(0xFF141328L, 0xFF8B5CF6L, 0xFF00E5FFL)
    )

    /** Formats raw usage counts into compact CapCut-style labels (e.g. 133.6K). */
    fun formatUsageCount(count: Long): String {
        val safe = count.coerceAtLeast(0L)
        return when {
            safe >= 1_000_000L -> {
                val tenths = (safe + 50_000L) / 100_000L
                val whole = tenths / 10L
                val frac = tenths % 10L
                if (frac == 0L) "${whole}M" else "$whole.${frac}M"
            }
            safe >= 1_000L -> {
                val tenths = (safe + 50L) / 100L
                val whole = tenths / 10L
                val frac = tenths % 10L
                if (frac == 0L) "${whole}K" else "$whole.${frac}K"
            }
            else -> safe.toString()
        }
    }

    /** Deterministic non-negative hash stable across JVM runs. */
    private fun stableHash(input: String): Int {
        var h = 1125899907L.toInt()
        for (ch in input) {
            h = 31 * h + ch.code
        }
        return if (h == Int.MIN_VALUE) 0 else abs(h)
    }

    /** Converts any list of source items into deterministic display cards. */
    fun fromSources(items: List<TemplateFeedSourceItem>): List<TemplateFeedCard> =
        items.mapIndexed { idx, item ->
            val h = stableHash(item.id + ":" + item.title)
            val palette = palettes[h % palettes.size]
            val creator = creatorHandles[(h ushr 3) % creatorHandles.size]
            val usageCount = 2_400L + (h % 480_000L)
            val badge = if (item.isNew) "New" else badgeOptions[(h ushr 5) % badgeOptions.size]
            TemplateFeedCard(
                id = item.id,
                title = item.title,
                category = item.category,
                creatorName = creator,
                usageCount = usageCount,
                usageLabel = formatUsageCount(usageCount),
                badgeLabel = badge,
                isNew = item.isNew || (h % 7 == 0),
                startColorArgb = item.startColorArgb?.or(0xFF000000L) ?: palette.start,
                endColorArgb = item.endColorArgb?.or(0xFF000000L) ?: palette.end,
                accentColorArgb = item.accentColorArgb?.or(0xFF000000L) ?: palette.accent,
                durationSec = item.durationSec.coerceIn(3, 180),
                aspectLabel = item.aspectLabel.ifBlank { "9:16" },
                tags = item.tags,
                orderIndex = idx
            )
        }

    /** Filters and sorts feed cards deterministically by chip, search query, and sort mode. */
    fun filter(
        cards: List<TemplateFeedCard>,
        chip: String = "For you",
        query: String = "",
        sort: TemplateFeedSort = TemplateFeedSort.POPULAR
    ): List<TemplateFeedCard> {
        val normChip = chip.trim()
        val normQuery = query.trim().lowercase()

        val filtered = cards.filter { card ->
            val matchesChip = when {
                normChip.isEmpty() || normChip.equals("For you", ignoreCase = true) -> true
                normChip.equals("Trending", ignoreCase = true) ->
                    card.badgeLabel.equals("Trending", ignoreCase = true) ||
                        card.usageCount >= 200_000L ||
                        card.category.equals("Trending", ignoreCase = true)
                else -> card.category.equals(normChip, ignoreCase = true) ||
                    card.tags.any { it.equals(normChip, ignoreCase = true) }
            }
            val matchesQuery = normQuery.isEmpty() ||
                card.title.lowercase().contains(normQuery) ||
                card.category.lowercase().contains(normQuery) ||
                card.creatorName.lowercase().contains(normQuery) ||
                card.tags.any { it.lowercase().contains(normQuery) }
            matchesChip && matchesQuery
        }

        return when (sort) {
            TemplateFeedSort.POPULAR ->
                filtered.sortedWith(compareByDescending<TemplateFeedCard> { it.usageCount }.thenBy { it.id })
            TemplateFeedSort.NEWEST ->
                filtered.sortedWith(
                    compareByDescending<TemplateFeedCard> { it.isNew }
                        .thenByDescending { it.orderIndex }
                        .thenBy { it.id }
                )
            TemplateFeedSort.AZ ->
                filtered.sortedWith(compareBy<TemplateFeedCard> { it.title.lowercase() }.thenBy { it.id })
        }
    }

    /** Offline starter templates so the feed works immediately with zero setup. */
    fun defaultStarterCards(): List<TemplateFeedCard> = fromSources(
        listOf(
            TemplateFeedSourceItem("tpl_vel_01", "Beat Drop Velocity", "Velocity", 12, "9:16", 0xFF071A2FL, 0xFF00B8D4L, 0xFF7DFFFFL, listOf("beat", "ramp", "reels"), true),
            TemplateFeedSourceItem("tpl_cin_01", "Midnight Cinema", "Cinematic", 18, "16:9", 0xFF10141EL, 0xFF334155L, 0xFFFFDF73L, listOf("gold", "film", "trailer")),
            TemplateFeedSourceItem("tpl_lyr_01", "Glow Lyric Flow", "Lyrics", 16, "9:16", 0xFF1A0826L, 0xFF7C4DFFL, 0xFF00E5FFL, listOf("music", "song", "captions"), true),
            TemplateFeedSourceItem("tpl_bday_01", "Golden Birthday", "Birthday", 15, "9:16", 0xFF2C1606L, 0xFFF59E0BL, 0xFFFFF3C4L, listOf("party", "gold", "celebrate")),
            TemplateFeedSourceItem("tpl_trv_01", "Coastal Postcard", "Travel", 20, "9:16", 0xFF042F2EL, 0xFF0EA5E9L, 0xFFA7FFEBL, listOf("vlog", "summer", "beach")),
            TemplateFeedSourceItem("tpl_neon_01", "Tokyo Neon Drift", "Neon", 11, "9:16", 0xFF160424L, 0xFFFF007FL, 0xFF00E5FFL, listOf("night", "car", "cyber"), true),
            TemplateFeedSourceItem("tpl_ret_01", "VHS Tape Memories", "Retro", 14, "4:3", 0xFF221426L, 0xFFEC4899L, 0xFFFCD34DL, listOf("80s", "grain", "nostalgia")),
            TemplateFeedSourceItem("tpl_min_01", "Clean Studio Title", "Minimal", 10, "9:16", 0xFF0F172AL, 0xFF475569L, 0xFFF8FAFCL, listOf("clean", "modern", "intro")),
            TemplateFeedSourceItem("tpl_vel_02", "Flash Cut Flashback", "Velocity", 9, "9:16", 0xFF1F0A0AL, 0xFFEF4444L, 0xFFFFD54FL, listOf("fast", "trend", "tiktok")),
            TemplateFeedSourceItem("tpl_cin_02", "Desert Sunset Reel", "Cinematic", 22, "16:9", 0xFF291208L, 0xFFEA580CL, 0xFFFFE082L, listOf("warm", "travel", "epic")),
            TemplateFeedSourceItem("tpl_lyr_02", "Typewriter Story", "Lyrics", 14, "9:16", 0xFF0D1117L, 0xFF1E293BL, 0xFF38BDF8L, listOf("poem", "quote", "mood")),
            TemplateFeedSourceItem("tpl_neon_02", "Pulse Club Strobe", "Neon", 13, "9:16", 0xFF061B16L, 0xFF10B981L, 0xFF00E5FFL, listOf("dj", "party", "bass"))
        )
    )
}
