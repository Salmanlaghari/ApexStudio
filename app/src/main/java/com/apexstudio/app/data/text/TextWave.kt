package com.apexstudio.app.data.text

import kotlin.math.PI
import kotlin.math.sin

// Text Wave (snake letters) shared math: preview
// (AnimatedTextOverlayView) and export (TextSpriteRenderer)
// both call textWaveOffsetY so the wave bakes as previewed.
// Amplitude is px at a 1080px-tall reference frame; callers
// scale by frameHeight/1080.

data class TextWaveSettings(
    val amplitudePx: Float = 14f,
    val frequency: Float = 1.2f,
    val phase: Float = 0f,
    val speed: Float = 1f
)

fun textWaveOffsetY(
    index: Int,
    timeMs: Long,
    settings: TextWaveSettings
): Float {
    val amplitude = settings.amplitudePx.takeIf { it.isFinite() }?.coerceIn(0f, 60f) ?: 0f
    val frequency = settings.frequency.takeIf { it.isFinite() }?.coerceIn(0f, 4f) ?: 0f
    val timeSeconds = timeMs / 1000f
    val angle =
        2.0 * PI * (frequency.toDouble() * index.toDouble() / 8.0) +
            (settings.phase.takeIf { it.isFinite() }?.coerceIn(-6.3f, 6.3f) ?: 0f).toDouble() +
            timeSeconds.toDouble() *
            (settings.speed.takeIf { it.isFinite() }?.coerceIn(0f, 4f) ?: 0f).toDouble() * 2.0 * PI * 0.5
    return (amplitude.toDouble() * sin(angle)).toFloat()
}

/**
 * Per-character wave only for plain ASCII single-line text.
 * Anything else (Urdu/Arabic/Hebrew shaping, emoji surrogate
 * pairs, combining marks, newlines) renders static in BOTH
 * preview and export, so the two never disagree.
 */
fun waveAppliesTo(text: String): Boolean =
    text.isNotEmpty() && text.all { it.code in 0x20..0x7E }
