package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.TextOverlay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

object TextEditorVisibility {

    fun isInWindow(overlay: TextOverlay, timeMs: Long): Boolean {
        return overlay.isActiveAt(timeMs)
    }

    fun shouldRenderInEditor(
        overlay: TextOverlay,
        timeMs: Long,
        isSelected: Boolean,
        isEditing: Boolean
    ): Boolean {
        return isInWindow(overlay, timeMs) || isSelected || isEditing
    }

    fun editorAlphaFloor(
        animAlpha: Float,
        isSelected: Boolean,
        isEditing: Boolean
    ): Float {
        val coerced = animAlpha.coerceIn(0f, 1f)
        return when {
            isEditing -> max(coerced, 0.9f).coerceIn(0f, 1f)
            isSelected -> max(coerced, 0.45f).coerceIn(0f, 1f)
            else -> coerced
        }
    }

    fun editorBlurFrac(
        blurFrac: Float,
        isSelected: Boolean,
        isEditing: Boolean
    ): Float {
        val coerced = blurFrac.coerceAtLeast(0f)
        return when {
            isEditing -> 0f
            isSelected -> min(coerced, 0.008f)
            else -> coerced
        }
    }

    fun fittedDurations(
        windowMs: Long,
        introMs: Long,
        outroMs: Long,
        hasIntro: Boolean,
        hasOutro: Boolean
    ): Pair<Long, Long> {
        val effectiveIntro = if (hasIntro) introMs.coerceAtLeast(0L) else 0L
        val effectiveOutro = if (hasOutro) outroMs.coerceAtLeast(0L) else 0L

        if (windowMs <= 0L || windowMs == Long.MAX_VALUE) {
            return effectiveIntro to effectiveOutro
        }
        val sum = effectiveIntro + effectiveOutro
        if (sum <= 0L) return effectiveIntro to effectiveOutro

        val limit = windowMs * 7L / 10L
        if (sum <= limit) return effectiveIntro to effectiveOutro

        val scale = limit.toDouble() / sum.toDouble()
        var fittedIntro = (effectiveIntro.toDouble() * scale).roundToLong()
        var fittedOutro = (effectiveOutro.toDouble() * scale).roundToLong()

        if (hasIntro && hasOutro) {
            // Both present is the common case; preserve proportionality above.
        } else if (!hasIntro) {
            fittedIntro = 0L
        } else if (!hasOutro) {
            fittedOutro = 0L
        }

        if (windowMs < 500L) {
            val cap = max(windowMs / 3L, 50L)
            if (hasIntro) {
                fittedIntro = fittedIntro.coerceAtLeast(50L).coerceAtMost(cap)
            }
            if (hasOutro) {
                fittedOutro = fittedOutro.coerceAtLeast(50L).coerceAtMost(cap)
            }
        } else {
            if (hasIntro) fittedIntro = fittedIntro.coerceAtLeast(200L)
            if (hasOutro) fittedOutro = fittedOutro.coerceAtLeast(150L)
            // Floors must not push the pair back over the limit:
            // trim the outro first, then the intro (50ms absolute
            // floor), so intro+outro always fits the window.
            if (fittedIntro + fittedOutro > limit) {
                val excess = fittedIntro + fittedOutro - limit
                val outroCut = minOf(excess, (fittedOutro - 50L).coerceAtLeast(0L))
                fittedOutro -= outroCut
                val remaining = excess - outroCut
                if (remaining > 0L) {
                    fittedIntro = (fittedIntro - remaining).coerceAtLeast(50L)
                }
            }
        }

        return fittedIntro to fittedOutro
    }

    fun accumulateRawAnchor(
        rawX: Float,
        rawY: Float,
        deltaX: Float,
        deltaY: Float
    ): Pair<Float, Float> {
        return (rawX + deltaX).coerceIn(0.02f, 0.98f) to
            (rawY + deltaY).coerceIn(0.02f, 0.98f)
    }

    fun dragEscape(
        rawX: Float,
        rawY: Float,
        deltaX: Float,
        deltaY: Float
    ): Pair<Float, Float> = accumulateRawAnchor(rawX, rawY, deltaX, deltaY)
}
