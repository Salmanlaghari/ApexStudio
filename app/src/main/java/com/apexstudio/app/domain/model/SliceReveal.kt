package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class SliceDirection(val label: String) {
    DROP("Drop down"),
    RISE("Rise up"),
    STAND("Stand (fade)")
}

@Serializable
data class SliceRevealSettings(
    val enabled: Boolean = false,
    val columns: Int = 9,
    val direction: SliceDirection = SliceDirection.DROP,
    val durationMs: Long = 1200,
    val backgroundArgb: Int = 0xFF000000.toInt()
) {
    fun sanitized(): SliceRevealSettings = copy(
        columns = columns.coerceIn(3, 15),
        durationMs = durationMs.coerceIn(300L, 4000L)
    )
}

object SliceRevealMath {

    fun columnReveal(settings: SliceRevealSettings, columnIndex: Int, localMs: Long): Float {
        if (!settings.enabled) return 1f
        val sanitized = settings.sanitized()
        val duration = sanitized.durationMs.toFloat()
        if (duration <= 0f) return 1f
        if (localMs <= 0L) return 0f
        if (localMs >= sanitized.durationMs) return 1f

        val progress = localMs.toFloat()

        if (sanitized.direction == SliceDirection.STAND) {
            return smoothstep(0f, duration, progress)
        }

        val columns = sanitized.columns
        val index = columnIndex.coerceIn(0, (columns - 1).coerceAtLeast(0))
        val staggerFactor = if (columns <= 1) {
            0f
        } else {
            index.toFloat() / (columns - 1).toFloat()
        }
        val start = duration * 0.55f * staggerFactor
        val columnDuration = duration * 0.45f
        return smoothstep(start, start + columnDuration, progress)
    }

    fun isActive(settings: SliceRevealSettings, localMs: Long): Boolean =
        settings.enabled && localMs >= 0L && localMs < settings.durationMs

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        if (edge1 <= edge0) return if (x >= edge1) 1f else 0f
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }
}
