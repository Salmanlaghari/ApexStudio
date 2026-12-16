package com.apexstudio.app.data.export

import androidx.media3.common.OverlaySettings
import androidx.media3.common.VideoCompositorSettings
import androidx.media3.common.util.Size
import androidx.media3.effect.StaticOverlaySettings

internal class ProjectTransitionCompositorSettings(
    private val plan: ProjectTransitionTimeline.Plan,
    outputWidth: Int,
    outputHeight: Int
) : VideoCompositorSettings {
    private val outputWidth = outputWidth.coerceIn(0, Int.MAX_VALUE / 2)
    private val outputHeight = outputHeight.coerceAtLeast(0)

    override fun getOutputSize(inputSizes: List<Size>): Size =
        Size(this.outputWidth * 2, outputHeight)

    override fun getOverlaySettings(inputId: Int, presentationTimeUs: Long): OverlaySettings {
        if (inputId !in plan.entries.indices || presentationTimeUs < 0L) return hiddenSettings()
        return settingsFor(roleAt(plan, inputId, presentationTimeUs / 1_000L))
    }

    private fun settingsFor(role: ProjectTransitionCompositorRole): StaticOverlaySettings {
        val placement = overlayPlacementFor(role)
        return StaticOverlaySettings.Builder()
            .setAlphaScale(placement.alphaScale)
            // Scale must be (1, 1): Media3's OverlayMatrixProvider already
            // multiplies by (inputSize / backgroundSize), and every input
            // is pinned to outputWidth x outputHeight while the packed
            // background is 2*outputWidth wide — so the aspect term alone
            // (0.5 horizontally) makes each quad fill exactly one packed
            // half. The old 0.5 scale applied that halving TWICE: each
            // clip occupied only the middle quarter of its half, the rest
            // of the packed texture stayed clear-black, and the transition
            // shader sampled black for most of the frame (Prince,
            // 16 Dec 2026: preview went fully black at every junction).
            .setScale(placement.scaleX, placement.scaleY)
            .setOverlayFrameAnchor(0f, 0f)
            .setBackgroundFrameAnchor(placement.backgroundAnchorX, 0f)
            .build()
    }

    private fun hiddenSettings(): StaticOverlaySettings =
        settingsFor(ProjectTransitionCompositorRole.HIDDEN)
}

internal enum class ProjectTransitionCompositorRole {
    LEFT,
    RIGHT,
    HIDDEN
}

internal fun roleAt(
    plan: ProjectTransitionTimeline.Plan,
    inputId: Int,
    projectTimeMs: Long
): ProjectTransitionCompositorRole {
    if (inputId !in plan.entries.indices || projectTimeMs < 0L) {
        return ProjectTransitionCompositorRole.HIDDEN
    }
    val entry = plan.entries[inputId]
    val transition = plan.transitionAt(projectTimeMs)
    return when {
        transition != null && entry == transition.from -> ProjectTransitionCompositorRole.LEFT
        transition != null && entry == transition.to -> ProjectTransitionCompositorRole.RIGHT
        transition == null && plan.entryAt(projectTimeMs) == entry -> ProjectTransitionCompositorRole.LEFT
        else -> ProjectTransitionCompositorRole.HIDDEN
    }
}

/** Pure placement values behind [ProjectTransitionCompositorSettings]. */
internal data class TransitionOverlayPlacement(
    val scaleX: Float,
    val scaleY: Float,
    val backgroundAnchorX: Float,
    val alphaScale: Float
)

internal fun overlayPlacementFor(
    role: ProjectTransitionCompositorRole
): TransitionOverlayPlacement = TransitionOverlayPlacement(
    // (1, 1): see the double-halving note in settingsFor.
    scaleX = 1f,
    scaleY = 1f,
    backgroundAnchorX = if (role == ProjectTransitionCompositorRole.RIGHT) 0.5f else -0.5f,
    alphaScale = if (role == ProjectTransitionCompositorRole.HIDDEN) 0f else 1f
)
