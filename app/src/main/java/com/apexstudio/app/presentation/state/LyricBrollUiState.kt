package com.apexstudio.app.presentation.state

import com.apexstudio.app.data.stock.StockItem

/** Ephemeral per-line state for the Lyric-aware B-Roll suggestions panel. */
data class LyricBrollLineUi(
    val index: Int,
    val text: String,
    val startMs: Long,
    val endMs: Long,
    val moodLabel: String? = null,
    val detectedKeywords: List<String> = emptyList(),
    val query: String = "",
    val results: List<StockItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val appliedClipId: String? = null,
    val appliedTitle: String? = null,
    val appliedAttribution: String? = null
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(1L)
}
