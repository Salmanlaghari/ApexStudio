package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Real-state snapshot for the premium chrome.
 *
 * Every field comes from the live EditorState / EditorViewModel / transition-
 * preview flags in EditorScreenContent. Nothing here is a design-only fake
 * value: the status chips reflect the actual compositor state so "Preview =
 * Export" and "No black frames" are claims the app can back up.
 */
internal data class PremiumChromeState(
    val timecode: String,
    val resolutionLabel: String,
    val resolutionOptions: List<String>,
    val saved: Boolean,
    val viewMode: PremiumViewMode,
    val activeDockTool: PremiumDockTool,
    val isPlaying: Boolean,
    val canUndo: Boolean,
    val canRedo: Boolean,
    val transitionCount: Int,
    val transitionPreviewEligible: Boolean,
    val transitionPreviewReady: Boolean,
    val transitionPreviewFailed: Boolean,
    val hasKeyframeAtPlayhead: Boolean = false,
)

/** Every lambda is a real EditorScreenContent action; no placeholder callbacks. */
internal data class PremiumChromeActions(
    val onBack: () -> Unit,
    val onExport: () -> Unit,
    val onSelectResolution: (String) -> Unit,
    /** Optional: tapping the header resolution pill can open the export settings sheet. */
    val onResolutionClick: (() -> Unit)? = null,
    val onViewMode: (PremiumViewMode) -> Unit,
    val onTogglePlay: () -> Unit,
    val onStepFrame: (Boolean) -> Unit,
    val onUndo: () -> Unit,
    val onRedo: () -> Unit,
    val onFullscreen: () -> Unit,
    val onKeyframe: () -> Unit,
    val onDockAction: (PremiumDockAction) -> Unit,
)

/* ------------------------- Pure routing policy ------------------------- */

internal enum class PremiumDockAction {
    MEDIA, AUDIO, AUDIO_MIX, TEXT, CAPTIONS, OVERLAY, STICKERS, FX, AUTO_TEMPLATE, FILTERS, MAGIC, COLOUR, ADJUST, TRANSITION, BACKGROUND, MORE
}

internal fun premiumDockAction(tool: PremiumDockTool): PremiumDockAction = when (tool) {
    PremiumDockTool.MEDIA -> PremiumDockAction.MEDIA
    PremiumDockTool.AUDIO -> PremiumDockAction.AUDIO
    PremiumDockTool.AUDIO_MIX -> PremiumDockAction.AUDIO_MIX
    PremiumDockTool.TEXT -> PremiumDockAction.TEXT
    PremiumDockTool.CAPTIONS -> PremiumDockAction.CAPTIONS
    PremiumDockTool.OVERLAY -> PremiumDockAction.OVERLAY
    PremiumDockTool.STICKERS -> PremiumDockAction.STICKERS
    PremiumDockTool.FX -> PremiumDockAction.FX
    PremiumDockTool.AUTO_TEMPLATE -> PremiumDockAction.AUTO_TEMPLATE
    PremiumDockTool.FILTERS -> PremiumDockAction.FILTERS
    PremiumDockTool.MAGIC -> PremiumDockAction.MAGIC
    PremiumDockTool.COLOUR -> PremiumDockAction.COLOUR
    PremiumDockTool.ADJUST -> PremiumDockAction.ADJUST
    PremiumDockTool.TRANSITION -> PremiumDockAction.TRANSITION
    PremiumDockTool.BACKGROUND -> PremiumDockAction.BACKGROUND
    PremiumDockTool.MORE -> PremiumDockAction.MORE
}

internal enum class PremiumViewIntent { FIT, COVER, COMPARE, FULLSCREEN }

internal fun premiumViewIntent(mode: PremiumViewMode): PremiumViewIntent = when (mode) {
    PremiumViewMode.FIT -> PremiumViewIntent.FIT
    PremiumViewMode.COVER -> PremiumViewIntent.COVER
    PremiumViewMode.COMPARE -> PremiumViewIntent.COMPARE
    PremiumViewMode.FULLSCREEN -> PremiumViewIntent.FULLSCREEN
}

internal enum class PremiumTransitionStatus {
    NONE, PARITY, PREVIEW_LIMITED, PREVIEW_FALLBACK
}

/** Honest status: only claim parity/no-black when the real compositor is ready. */
internal fun premiumTransitionStatus(
    transitionCount: Int,
    previewEligible: Boolean,
    previewReady: Boolean,
    previewFailed: Boolean,
): PremiumTransitionStatus = when {
    transitionCount <= 0 -> PremiumTransitionStatus.NONE
    previewFailed -> PremiumTransitionStatus.PREVIEW_FALLBACK
    previewEligible && previewReady -> PremiumTransitionStatus.PARITY
    previewEligible -> PremiumTransitionStatus.PREVIEW_LIMITED
    else -> PremiumTransitionStatus.PREVIEW_FALLBACK
}

internal fun premiumTransitionStatusLabel(status: PremiumTransitionStatus): String? = when (status) {
    PremiumTransitionStatus.NONE -> null
    PremiumTransitionStatus.PARITY -> "Preview = Export · No black frames"
    PremiumTransitionStatus.PREVIEW_LIMITED -> "Transition preview preparing…"
    PremiumTransitionStatus.PREVIEW_FALLBACK -> "Preview fallback · transition still exports"
}

/* --------------------------- Chrome composables --------------------------- */

@Composable
internal fun PremiumHeaderChrome(
    state: PremiumChromeState,
    actions: PremiumChromeActions,
    modifier: Modifier = Modifier,
) {
    PremiumEditorHeader(
        viewMode = state.viewMode,
        onViewModeChange = actions.onViewMode,
        resolutionLabel = state.resolutionLabel,
        resolutionOptions = state.resolutionOptions,
        onSelectResolution = actions.onSelectResolution,
        onResolutionClick = actions.onResolutionClick,
        onBack = actions.onBack,
        onExport = actions.onExport,
        saved = state.saved,
        modifier = modifier
    )
}

@Composable
internal fun PremiumTransportChrome(
    state: PremiumChromeState,
    actions: PremiumChromeActions,
    modifier: Modifier = Modifier,
) {
    PremiumTransport(
        timecode = state.timecode,
        isPlaying = state.isPlaying,
        canUndo = state.canUndo,
        canRedo = state.canRedo,
        onPlay = actions.onTogglePlay,
        onPreviousFrame = { actions.onStepFrame(false) },
        onNextFrame = { actions.onStepFrame(true) },
        onUndo = actions.onUndo,
        onRedo = actions.onRedo,
        onFullscreen = actions.onFullscreen,
        onKeyframe = actions.onKeyframe,
        hasKeyframeAtPlayhead = state.hasKeyframeAtPlayhead,
        modifier = modifier
    )
}

@Composable
internal fun PremiumDockChrome(
    state: PremiumChromeState,
    actions: PremiumChromeActions,
    modifier: Modifier = Modifier,
) {
    PremiumDock(
        selected = state.activeDockTool,
        onSelect = { tool -> actions.onDockAction(premiumDockAction(tool)) },
        modifier = modifier
    )
}

/** Status chips driven by real transition-preview flags, not by the mockup. */
@Composable
internal fun PremiumStatusChrome(
    state: PremiumChromeState,
    modifier: Modifier = Modifier,
) {
    val label = premiumTransitionStatusLabel(
        premiumTransitionStatus(
            state.transitionCount,
            state.transitionPreviewEligible,
            state.transitionPreviewReady,
            state.transitionPreviewFailed,
        )
    ) ?: return
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            Modifier
                .border(1.dp, PremiumTokens.Emerald.copy(alpha = 0.45f), CircleShape)
                .background(PremiumTokens.Emerald.copy(alpha = 0.10f), CircleShape)
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(label, color = PremiumTokens.Emerald, fontSize = 9.sp)
        }
        if (state.transitionCount > 0) {
            Spacer(Modifier.width(2.dp))
            Box(
                Modifier
                    .border(1.dp, PremiumTokens.HairlineStrong, CircleShape)
                    .padding(horizontal = 9.dp, vertical = 5.dp)
            ) {
                Text("${state.transitionCount} transition(s)", color = PremiumTokens.TextSecondary, fontSize = 9.sp)
            }
        }
    }
}
