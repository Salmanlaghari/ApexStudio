package com.apexstudio.app.data.text

import java.util.Locale

/**
 * Premium text helpers (Prince, 15 Dec 2026: text premium advanced,
 * real features). Curve/arch text and case transform — the two
 * CapCut/Nova-style text tools ApexStudio did not have. Same math
 * in Compose preview and sprite export.
 */
object TextPremiumMath {

    /** Case ids persisted on TextOverlay.textCase. */
    const val CASE_NONE = "NONE"
    const val CASE_UPPER = "UPPER"
    const val CASE_LOWER = "LOWER"
    const val CASE_TITLE = "TITLE"

    fun displayText(text: String, textCase: String): String = when (textCase.uppercase(Locale.ROOT)) {
        CASE_UPPER -> text.uppercase(Locale.ROOT)
        CASE_LOWER -> text.lowercase(Locale.ROOT)
        CASE_TITLE -> text.split(' ').joinToString(" ") { word ->
            word.lowercase(Locale.ROOT).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(Locale.ROOT) else it.toString()
            }
        }
        else -> text
    }

    /**
     * Vertical offset (px, positive = down) for character [index]
     * of [count] on a curved baseline. Parabola: centre characters
     * move most, edges stay. curveAmount -1..1; positive arches
     * the centre UP (offset negative), negative sags it down.
     * Amplitude = |curveAmount| * fontPx.
     */
    fun curveOffsetY(index: Int, count: Int, curveAmount: Float, fontPx: Float): Float {
        if (count <= 1 || curveAmount == 0f || fontPx <= 0f) return 0f
        val t = index.toFloat() / (count - 1).toFloat()
        val centred = 2f * t - 1f
        val parabola = 1f - centred * centred
        return -curveAmount.coerceIn(-1f, 1f) * parabola * fontPx
    }
}
