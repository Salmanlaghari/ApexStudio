package com.apexstudio.app.data.text

import com.apexstudio.app.domain.model.*
import kotlin.math.abs

data class ResolvedOverlay(
    val id: String,
    val kind: OverlayKind,
    val zIndex: Int,
    val alpha: Float,
    val anchorXFrac: Float,
    val anchorYFrac: Float,
    val scale: Float,
    val scaleY: Float,
    val rotationDeg: Float,
    val hasMask: Boolean,
)

data class OverlayGizmo(
    val id: String,
    val centerXFrac: Float,
    val centerYFrac: Float,
    val rotationDeg: Float,
    val handles: List<String>,
) {
    companion object {
        val ALL_HANDLES = listOf("close", "rotate", "edit", "expand")
    }
}

object OverlayCompositor {

    fun resolvedOverlays(
        texts: List<TextOverlay>,
        stickers: List<StickerOverlay>,
        timeMs: Long,
        safeArea: SafeAreaSpec = SafeAreaSpec(),
    ): List<ResolvedOverlay> {
        val out = ArrayList<ResolvedOverlay>(texts.size + stickers.size)
        var z = 0
        for (t in texts) {
            if (!t.isActiveAt(timeMs)) continue
            val state = TextAnimationEngine.resolve(t, timeMs)
            val tx = t.x + state.dxFrac
            val ty = t.y + state.dyFrac
            out += ResolvedOverlay(
                id = t.id,
                kind = if (t.captionStyleId != null) OverlayKind.CAPTION else OverlayKind.TEXT,
                zIndex = z++,
                alpha = state.alpha,
                anchorXFrac = safeArea.clampX(tx),
                anchorYFrac = safeArea.clampY(ty),
                scale = state.scaleX,
                scaleY = state.scaleY,
                rotationDeg = state.rotationDeg + t.rotationDeg,
                hasMask = t.mask != null,
            )
        }
        for (s in stickers) {
            if (!s.isActiveAt(timeMs)) continue
            val tr = s.effectiveTransformAt(timeMs)
            out += ResolvedOverlay(
                id = s.id,
                kind = OverlayKind.STICKER,
                zIndex = z++,
                alpha = (tr.opacity * s.opacity).coerceIn(0f, 1f),
                anchorXFrac = safeArea.clampX(s.x + tr.translateX),
                anchorYFrac = safeArea.clampY(s.y + tr.translateY),
                scale = tr.scale * s.sizeScale,
                scaleY = tr.scale * s.sizeScale,
                rotationDeg = tr.rotationDeg + s.rotationDeg,
                hasMask = false,
            )
        }
        return out
    }

    fun gizmoOf(overlay: TextOverlay, timeMs: Long): OverlayGizmo {
        val state = TextAnimationEngine.resolve(overlay, timeMs)
        val cx = overlay.x + state.dxFrac
        val cy = overlay.y + state.dyFrac
        val rot = state.rotationDeg + overlay.rotationDeg
        return OverlayGizmo(
            id = overlay.id,
            centerXFrac = cx,
            centerYFrac = cy,
            rotationDeg = rot,
            handles = OverlayGizmo.ALL_HANDLES,
        )
    }

    fun nextZ(texts: List<TextOverlay>, stickers: List<StickerOverlay>): Int =
        texts.size + stickers.size

    fun duplicateText(overlay: TextOverlay, newId: String): TextOverlay =
        overlay.copy(
            id = newId,
            x = SafeAreaSpec().clampX(overlay.x + 0.03f),
            y = SafeAreaSpec().clampY(overlay.y + 0.03f),
        )
}
