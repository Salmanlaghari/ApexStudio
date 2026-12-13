package com.apexstudio.app.data.layer

enum class EditorLayoutKind(
    val id: String,
    val label: String,
    val description: String
) {
    APEX_PRO(
        id = "APEX_PRO",
        label = "Apex Pro",
        description = "Sab tools, headline pehle"
    ),
    APEX_CUT(
        id = "APEX_CUT",
        label = "Apex Cut",
        description = "Simple bar — Text, Stickers, Filters pehle"
    ),
    APEX_MOTION(
        id = "APEX_MOTION",
        label = "Apex Motion",
        description = "Layer tools pehle — Layers, AE Scripts, 3D/Bones"
    ),
    APEX_TIMELINE(
        id = "APEX_TIMELINE",
        label = "Apex Timeline",
        description = "Timeline kaam pehle — Split tools, Canvas, Transition"
    );

    companion object {
        fun fromId(layoutId: String?): EditorLayoutKind? =
            entries.firstOrNull { it.id == layoutId }
    }
}

object EditorLayoutMath {

    fun priorityLabels(layoutId: String): List<String> = when (layoutId) {
        EditorLayoutKind.APEX_PRO.id -> listOf(
            "Mega Pack",
            "Layers",
            "AE Scripts",
            "Upscale",
            "Colorize/Depth",
            "Colour & CC",
            "Free Stock",
            "Mask",
            "Draw",
            "Canvas",
            "Transition",
            "Stickers",
            "Filters",
            "Captions",
            "Banners",
            "Music",
            "SFX"
        )

        EditorLayoutKind.APEX_CUT.id -> listOf(
            "Stickers",
            "Filters",
            "Captions",
            "Banners",
            "Music",
            "SFX",
            "Canvas",
            "Transition",
            "Mega Pack",
            "Layers",
            "Colour & CC",
            "Mask",
            "Draw",
            "Free Stock",
            "Upscale",
            "Colorize/Depth",
            "AE Scripts"
        )

        EditorLayoutKind.APEX_MOTION.id -> listOf(
            "Layers",
            "AE Scripts",
            "3D / Bones",
            "Colorize/Depth",
            "Mask",
            "Draw",
            "Upscale",
            "Colour & CC",
            "Mega Pack",
            "Free Stock",
            "Canvas",
            "Transition",
            "Stickers",
            "Filters",
            "Captions",
            "Banners",
            "Music",
            "SFX"
        )

        EditorLayoutKind.APEX_TIMELINE.id -> listOf(
            "Canvas",
            "Transition",
            "Layers",
            "Mask",
            "Draw",
            "Colour & CC",
            "Captions",
            "Music",
            "SFX",
            "Stickers",
            "Filters",
            "Banners",
            "Mega Pack",
            "Free Stock",
            "Upscale",
            "Colorize/Depth",
            "AE Scripts"
        )

        else -> emptyList()
    }

    fun <T> orderByPriority(
        items: List<T>,
        layoutId: String,
        label: (T) -> String
    ): List<T> {
        val priorities = priorityLabels(layoutId)
        if (priorities.isEmpty() || items.isEmpty()) return items.toList()

        val priorityIndexByLabel = HashMap<String, Int>(priorities.size)
        priorities.forEachIndexed { index, priority ->
            priorityIndexByLabel.putIfAbsent(priority.trim().lowercase(), index)
        }

        val indexed = items.withIndex().toList()
        val prioritized = indexed
            .filter { priorityIndexByLabel.containsKey(label(it.value).trim().lowercase()) }
            .sortedWith(
                compareBy<IndexedValue<T>> { entry ->
                    priorityIndexByLabel.getValue(label(entry.value).trim().lowercase())
                }.thenBy { it.index }
            )
        val rest = indexed.filter {
            !priorityIndexByLabel.containsKey(label(it.value).trim().lowercase())
        }

        return (prioritized + rest).map { it.value }
    }
}
