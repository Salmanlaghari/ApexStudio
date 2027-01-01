package com.apexstudio.app.data.preview

/**
 * Preview-quality choices and stored-value mapping.
 *
 * The Settings screen used to offer "Auto / High / Balanced". Low-End
 * Performance Mode offers "Auto / 720P / 540P" instead. Both spellings
 * describe the same two tiers, so older values stay valid and a mode
 * switch never loses the user's choice.
 */
object PreviewQualityOptions {

    val LEGACY = listOf("Auto", "High", "Balanced")
    val LOW_END = listOf("Auto", "720P", "540P")
    private val ALL = LEGACY + LOW_END

    fun options(lowEndMode: Boolean): List<String> = if (lowEndMode) LOW_END else LEGACY

    /** Map a stored value onto the currently offered choices; unknown -> Auto. */
    fun canonical(stored: String?, lowEndMode: Boolean): String {
        val value = stored ?: return "Auto"
        return when {
            lowEndMode && value in setOf("High", "720P") -> "720P"
            lowEndMode && value in setOf("Balanced", "540P") -> "540P"
            !lowEndMode && value == "720P" -> "High"
            !lowEndMode && value == "540P" -> "Balanced"
            value in ALL -> value
            else -> "Auto"
        }
    }
}