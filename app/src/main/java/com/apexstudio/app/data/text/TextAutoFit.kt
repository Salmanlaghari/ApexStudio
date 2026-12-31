package com.apexstudio.app.data.text

/**
 * Plain-text frame auto-fit shared by the Compose preview
 * ([com.apexstudio.app.ui.screens.editor.AnimatedTextOverlayView]) and the
 * sprite renderer ([TextSpriteRenderer] — preview bitmap + export).
 *
 * Rules (Prince, 29 Dec 2026):
 *  - Words wrap ONLY at spaces or explicit newlines. A word is never split
 *    mid-word.
 *  - When a single word is wider than the text frame, the font shrinks so the
 *    whole word fits instead of breaking.
 *  - When the wrapped block is wider or taller than the frame, the font shrinks
 *    until the whole block fits inside the frame.
 *
 * Pure Kotlin (no Android/Compose types) so every rule is unit-testable.
 * Widths are measured once at [fit]'s base font size; every candidate size is
 * the base width scaled linearly by the font ratio.
 */
object TextAutoFit {

    /** Safe text frame width as a fraction of the video frame width. */
    const val MAX_WIDTH_FRACTION = 0.96f

    /** Safe text frame height as a fraction of the video frame height. */
    const val MAX_HEIGHT_FRACTION = 0.94f

    /** Smallest auto-fit ratio: keeps the font visible for absurdly long text. */
    const val MIN_SCALE = 0.02f

    /** Auto-fit outcome: fitted font size in px and the wrapped lines. */
    data class Result(
        val fontPx: Float,
        val lines: List<String>,
        /** Wrapped text: lines re-joined with newlines; render without soft wrap. */
        val wrappedText: String
    )

    /**
     * Fit [text] inside ([maxWidthPx] x [maxHeightPx]).
     *
     * @param baseFontPx requested font size in px (before auto-fit).
     * @param lineHeightFactor line box height per font px (e.g. 1.12 for the
     *   renderer's 1.12 line height at lineHeightScale 1).
     * @param spaceWidth width of one space at [baseFontPx] (scales linearly).
     * @param measure width of one word at [baseFontPx].
     */
    fun fit(
        text: String,
        baseFontPx: Float,
        maxWidthPx: Float,
        maxHeightPx: Float,
        lineHeightFactor: Float,
        spaceWidth: Float,
        measure: (String) -> Float
    ): Result {
        val safeBase = if (baseFontPx.isFinite() && baseFontPx > 0f) baseFontPx else 1f
        if (text.isEmpty() || maxWidthPx <= 0f || !maxWidthPx.isFinite()) {
            val lines = text.split("\n")
            return Result(safeBase, lines, text)
        }
        // 1% safety margin: layout engines round the measured line width up
        // to whole pixels, and a word must never tip over the frame edge.
        val usableWidth = maxWidthPx * 0.99f
        val paragraphs = text.split("\n").map { paragraph ->
            paragraph.split(Regex("\\s+")).filter { it.isNotEmpty() }
        }
        val space = if (spaceWidth.isFinite()) spaceWidth.coerceAtLeast(0f) else 0f
        val wordWidths = paragraphs.map { words ->
            words.map { word -> measure(word).let { if (it.isFinite()) it.coerceAtLeast(0f) else 0f } }
        }
        val widestWord = wordWidths.flatten().maxOrNull() ?: 0f
        // Width cap: the widest single word must fit whole on its own line.
        val widthCap = if (widestWord > 0f) (usableWidth / widestWord).coerceAtMost(1f) else 1f

        fun wrapAt(scale: Float): List<String> {
            // Capacity in base-font units: a line at `scale` holds at most
            // maxWidthPx / scale base-font px.
            val capacity = usableWidth / scale.coerceAtLeast(1e-6f)
            val out = mutableListOf<String>()
            paragraphs.forEachIndexed { pIdx, words ->
                if (words.isEmpty()) {
                    out += ""
                    return@forEachIndexed
                }
                val builder = StringBuilder(words[0])
                var currentWidth = wordWidths[pIdx][0]
                for (i in 1 until words.size) {
                    val candidateWidth = currentWidth + space + wordWidths[pIdx][i]
                    if (candidateWidth <= capacity) {
                        builder.append(' ').append(words[i])
                        currentWidth = candidateWidth
                    } else {
                        out += builder.toString()
                        builder.setLength(0)
                        builder.append(words[i])
                        currentWidth = wordWidths[pIdx][i]
                    }
                }
                out += builder.toString()
            }
            return out
        }

        fun blockHeight(scale: Float, lineCount: Int): Float =
            lineCount * safeBase * scale * lineHeightFactor

        var chosen = widthCap
        if (maxHeightPx > 0f && maxHeightPx.isFinite() && lineHeightFactor > 0f) {
            val linesAtCap = wrapAt(widthCap)
            if (blockHeight(widthCap, linesAtCap.size) > maxHeightPx) {
                // Height grows with the font size (fewer lines, taller glyphs).
                // Binary search the largest feasible scale.
                var lo = 0f
                var hi = widthCap
                repeat(28) {
                    val mid = (lo + hi) / 2f
                    if (blockHeight(mid, wrapAt(mid).size) <= maxHeightPx) lo = mid else hi = mid
                }
                chosen = lo
            }
        }
        chosen = chosen.coerceAtLeast(MIN_SCALE)
        val lines = wrapAt(chosen)
        return Result(
            fontPx = safeBase * chosen,
            lines = lines,
            wrappedText = lines.joinToString("\n")
        )
    }
}
