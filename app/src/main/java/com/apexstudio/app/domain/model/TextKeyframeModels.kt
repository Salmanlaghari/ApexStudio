package com.apexstudio.app.domain.model

import kotlinx.serialization.Serializable
import java.util.UUID

/**
 * Clip-local keyframe for a [TextOverlay] covering transform, opacity,
 * and font/style properties. [timeMs] is relative to the overlay's own
 * start (0 = first frame of the overlay).
 */
@Serializable
data class TextKeyframe(
    val id: String = UUID.randomUUID().toString(),
    val timeMs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.35f,
    val sizeScale: Float = 1f,
    val rotationDeg: Float = 0f,
    val opacity: Float = 1f,
    val fontFamily: String = "sans",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val colorArgb: Long = 0xFFFFFFFFL,
    val curve: KeyframeCurve = KeyframeCurve.LINEAR,
    val bezierCp1X: Float? = null,
    val bezierCp1Y: Float? = null,
    val bezierCp2X: Float? = null,
    val bezierCp2Y: Float? = null
)

/** Evaluated text state at a clip-local timestamp, shared by preview and export. */
data class EvaluatedTextFrame(
    val x: Float,
    val y: Float,
    val sizeScale: Float,
    val rotationDeg: Float,
    val opacity: Float,
    val fontFamily: String,
    val isBold: Boolean,
    val isItalic: Boolean,
    val colorArgb: Long
)

/**
 * Single source of truth evaluator and mutator for clip-local [TextKeyframe] tracks.
 * Preview ([AnimatedTextOverlayView]) and export ([TextSpriteRenderer] / [TextAnimEngine])
 * call [evaluate] so both render identically.
 */
object TextKeyframeEvaluator {

    fun baseFrame(overlay: TextOverlay): EvaluatedTextFrame = EvaluatedTextFrame(
        x = overlay.x,
        y = overlay.y,
        sizeScale = overlay.sizeScale,
        rotationDeg = overlay.rotationDeg,
        opacity = overlay.opacity,
        fontFamily = overlay.fontFamily,
        isBold = overlay.isBold,
        isItalic = overlay.isItalic,
        colorArgb = overlay.colorArgb
    )

    fun evaluate(overlay: TextOverlay, clipLocalTimeMs: Long): EvaluatedTextFrame {
        val frames = overlay.textKeyframes
        if (frames.isEmpty()) return baseFrame(overlay)
        val sorted = if (isSorted(frames)) frames else frames.sortedBy { it.timeMs }
        val first = sorted.first()
        if (clipLocalTimeMs <= first.timeMs) return frameOf(first)
        val last = sorted.last()
        if (clipLocalTimeMs >= last.timeMs) return frameOf(last)

        var lo = 0
        var hi = sorted.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val t = sorted[mid].timeMs
            when {
                t < clipLocalTimeMs -> lo = mid + 1
                t > clipLocalTimeMs -> hi = mid - 1
                else -> return frameOf(sorted[mid])
            }
        }
        val a = sorted[hi.coerceAtLeast(0)]
        val b = sorted[lo.coerceAtMost(sorted.lastIndex)]
        val span = (b.timeMs - a.timeMs).coerceAtLeast(1L).toDouble()
        val rawT = ((clipLocalTimeMs - a.timeMs).toDouble() / span).coerceIn(0.0, 1.0)
        val eased = KeyframeCurveMath.evaluate(
            progress = rawT,
            curve = a.curve,
            bezierCp1X = a.bezierCp1X,
            bezierCp1Y = a.bezierCp1Y,
            bezierCp2X = a.bezierCp2X,
            bezierCp2Y = a.bezierCp2Y
        ).toFloat()
        if (a.curve == KeyframeCurve.HOLD) return frameOf(a)

        return EvaluatedTextFrame(
            x = lerp(a.x, b.x, eased),
            y = lerp(a.y, b.y, eased),
            sizeScale = lerp(a.sizeScale, b.sizeScale, eased).coerceAtLeast(0.1f),
            rotationDeg = lerp(a.rotationDeg, b.rotationDeg, eased),
            opacity = lerp(a.opacity, b.opacity, eased).coerceIn(0f, 1f),
            // Discrete font/style properties hold the previous keyframe value until the next keyframe.
            fontFamily = a.fontFamily,
            isBold = a.isBold,
            isItalic = a.isItalic,
            colorArgb = lerpArgb(a.colorArgb, b.colorArgb, eased)
        )
    }

    fun addOrUpdate(
        overlay: TextOverlay,
        clipLocalTimeMs: Long,
        toleranceMs: Long = 16L,
        transform: (TextKeyframe) -> TextKeyframe = { it }
    ): TextOverlay {
        val safeTime = clipLocalTimeMs.coerceAtLeast(0L)
        val existingIdx = overlay.textKeyframes.indexOfFirst { kotlin.math.abs(it.timeMs - safeTime) <= toleranceMs }
        val updated = if (existingIdx >= 0) {
            overlay.textKeyframes.toMutableList().also { list ->
                list[existingIdx] = transform(list[existingIdx].copy(timeMs = safeTime))
            }
        } else {
            val eval = evaluate(overlay, safeTime)
            val created = TextKeyframe(
                timeMs = safeTime,
                x = eval.x,
                y = eval.y,
                sizeScale = eval.sizeScale,
                rotationDeg = eval.rotationDeg,
                opacity = eval.opacity,
                fontFamily = eval.fontFamily,
                isBold = eval.isBold,
                isItalic = eval.isItalic,
                colorArgb = eval.colorArgb
            )
            overlay.textKeyframes + transform(created)
        }
        return overlay.copy(textKeyframes = updated.sortedBy { it.timeMs })
    }

    fun move(overlay: TextOverlay, keyframeId: String, newTimeMs: Long): TextOverlay {
        val safeTime = newTimeMs.coerceAtLeast(0L)
        if (overlay.textKeyframes.none { it.id == keyframeId }) return overlay
        return overlay.copy(
            textKeyframes = overlay.textKeyframes.map { kf ->
                if (kf.id == keyframeId) kf.copy(timeMs = safeTime) else kf
            }.sortedBy { it.timeMs }
        )
    }

    fun delete(overlay: TextOverlay, keyframeId: String): TextOverlay {
        val next = overlay.textKeyframes.filterNot { it.id == keyframeId }
        return if (next.size == overlay.textKeyframes.size) overlay else overlay.copy(textKeyframes = next)
    }

    /**
     * Applies a base property edit to [overlay]; when [TextOverlay.autoKeyframeEnabled]
     * is true (or [forceKeyframe] is true), also inserts/updates a clip-local keyframe
     * at [clipLocalTimeMs].
     */
    fun applyWithAutoKeyframe(
        overlay: TextOverlay,
        clipLocalTimeMs: Long,
        forceKeyframe: Boolean = false,
        editOverlay: (TextOverlay) -> TextOverlay
    ): TextOverlay {
        val edited = editOverlay(overlay)
        if (!overlay.autoKeyframeEnabled && !forceKeyframe) return edited
        return addOrUpdate(edited, clipLocalTimeMs) { kf ->
            kf.copy(
                x = edited.x,
                y = edited.y,
                sizeScale = edited.sizeScale,
                rotationDeg = edited.rotationDeg,
                opacity = edited.opacity,
                fontFamily = edited.fontFamily,
                isBold = edited.isBold,
                isItalic = edited.isItalic,
                colorArgb = edited.colorArgb
            )
        }
    }

    fun deepClone(frames: List<TextKeyframe>): List<TextKeyframe> =
        frames.map { it.copy(id = UUID.randomUUID().toString()) }

    private fun frameOf(kf: TextKeyframe): EvaluatedTextFrame = EvaluatedTextFrame(
        x = kf.x,
        y = kf.y,
        sizeScale = kf.sizeScale,
        rotationDeg = kf.rotationDeg,
        opacity = kf.opacity,
        fontFamily = kf.fontFamily,
        isBold = kf.isBold,
        isItalic = kf.isItalic,
        colorArgb = kf.colorArgb
    )

    private fun isSorted(list: List<TextKeyframe>): Boolean {
        for (i in 1 until list.size) {
            if (list[i].timeMs < list[i - 1].timeMs) return false
        }
        return true
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun lerpArgb(a: Long, b: Long, t: Float): Long {
        val clamped = t.coerceIn(0f, 1f)
        val aA = (a ushr 24) and 0xFFL
        val aR = (a ushr 16) and 0xFFL
        val aG = (a ushr 8) and 0xFFL
        val aB = a and 0xFFL
        val bA = (b ushr 24) and 0xFFL
        val bR = (b ushr 16) and 0xFFL
        val bG = (b ushr 8) and 0xFFL
        val bB = b and 0xFFL
        val oA = (aA + (bA - aA) * clamped).toLong().coerceIn(0L, 255L)
        val oR = (aR + (bR - aR) * clamped).toLong().coerceIn(0L, 255L)
        val oG = (aG + (bG - aG) * clamped).toLong().coerceIn(0L, 255L)
        val oB = (aB + (bB - aB) * clamped).toLong().coerceIn(0L, 255L)
        return (oA shl 24) or (oR shl 16) or (oG shl 8) or oB
    }
}
