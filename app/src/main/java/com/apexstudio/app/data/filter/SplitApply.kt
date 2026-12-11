package com.apexstudio.app.data.filter

import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.UnstableApi
import com.apexstudio.app.domain.model.VideoAdjustments

/**
 * Half-apply (Prince, 11 Dec 2026): a filter/colour look applies to
 * one side of the frame only — Left / Right / Top / Bottom — and the
 * other side stays original. Every grade stage (LUT, colour matrix,
 * adjustments shader) mixes its own output with its input through
 * this same mask, so the untouched side passes through every stage
 * unchanged and preview == export by construction.
 *
 * Mode: 0 = Full frame, 1 = Left, 2 = Right, 3 = Top, 4 = Bottom.
 * Position 0.1..0.9 is where the split line sits; feather 0..0.25
 * softens the edge. UV space is GL (origin bottom-left), so Top is
 * high v. Top/Bottom are named for what the user sees.
 */
data class SplitApply(
    val mode: Int = 0,
    val position: Float = 0.5f,
    val feather: Float = 0.05f
) {
    val isFull: Boolean get() = mode == 0

    fun sanitized(): SplitApply = SplitApply(
        mode = mode.coerceIn(0, 4),
        position = position.takeIf { it.isFinite() }?.coerceIn(0.1f, 0.9f) ?: 0.5f,
        feather = feather.takeIf { it.isFinite() }?.coerceIn(0f, 0.25f) ?: 0.05f
    )

    companion object {
        val FULL = SplitApply()

        /** GLSL: uniforms + mask function. 1 = apply look, 0 = original. */
        const val GLSL = """
            uniform float uSplitMode;
            uniform float uSplitPosition;
            uniform float uSplitFeather;
            float splitMask(vec2 uv) {
                if (uSplitMode < 0.5) return 1.0;
                float f = max(uSplitFeather, 0.001);
                if (uSplitMode < 1.5) {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 2.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.x);
                } else if (uSplitMode < 3.5) {
                    return smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                } else {
                    return 1.0 - smoothstep(uSplitPosition - f, uSplitPosition + f, uv.y);
                }
            }
        """
    }
}

fun VideoAdjustments.splitApply(): SplitApply =
    SplitApply(splitMode, splitPosition, splitFeather).sanitized()

@UnstableApi
fun GlProgram.setSplitUniforms(split: SplitApply) {
    val s = split.sanitized()
    runCatching {
        setFloatUniform("uSplitMode", s.mode.toFloat())
        setFloatUniform("uSplitPosition", s.position)
        setFloatUniform("uSplitFeather", s.feather)
    }
}
