package com.apexstudio.app.ui.screens.editor.premium

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.apexstudio.app.ui.theme.ApexTheme
import com.apexstudio.app.ui.theme.ApexThemeOption

/** UI-only state for the premium shell. Real project data plugs in through [PremiumEditorState]. */
data class PremiumEditorState(
    val timecode: String = "00:00:12:500",
    val viewMode: PremiumViewMode = PremiumViewMode.FIT,
    val dockTool: PremiumDockTool = PremiumDockTool.MEDIA,
    val dissolveProgress: Float = 0.5f,
    val playheadFraction: Float = 0.44f,
    val saved: Boolean = true
)

/**
 * Premium Edition editor shell — the exact compact layout from the reviewed
 * mockup: single-line header with the view-mode box beside Export, floating
 * preview, transport, multi-track timeline, transition inspector and dock.
 *
 * This is the *design implementation*, not a replacement for EditorScreen.kt.
 * See docs/PREMIUM_UI_CODE.md for the three call-site edits that bind it to
 * the real EditorViewModel / player / timeline state.
 */
@Composable
fun PremiumEditorScreen(
    state: PremiumEditorState = PremiumEditorState(),
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onExport: () -> Unit = {},
    onPlay: () -> Unit = {},
    onViewModeChange: (PremiumViewMode) -> Unit = {},
    onDockToolChange: (PremiumDockTool) -> Unit = {}
) {
    var internalViewMode by remember { mutableStateOf(state.viewMode) }
    var internalDockTool by remember { mutableStateOf(state.dockTool) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PremiumTokens.Space)
            .background(PremiumTokens.AuroraGlow)
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = PremiumTokens.ScreenMargin)
        ) {
            Spacer(Modifier.height(50.dp)) // status bar inset; host uses WindowInsets instead

            PremiumEditorHeader(
                viewMode = internalViewMode,
                onViewModeChange = { internalViewMode = it; onViewModeChange(it) },
                onBack = onBack,
                onExport = onExport,
                saved = state.saved
            )

            Spacer(Modifier.height(PremiumTokens.SectionGap))
            PremiumPreviewArea(progress = state.dissolveProgress)

            Spacer(Modifier.height(PremiumTokens.SectionGap))
            PremiumTransport(timecode = state.timecode, onPlay = onPlay)

            Spacer(Modifier.height(14.dp))
            PremiumTimeline(
                modifier = Modifier.weight(1f, fill = false),
                playheadFraction = state.playheadFraction
            )

            Spacer(Modifier.height(PremiumTokens.SectionGap))
            PremiumDock(
                selected = internalDockTool,
                onSelect = { internalDockTool = it; onDockToolChange(it) }
            )
            Spacer(Modifier.height(22.dp)) // gesture bar
        }
    }
}

/** Studio preview: open this file in Android Studio → Split/Design to see the layout. */
@Preview(showBackground = true, widthDp = 411, heightDp = 891)
@Composable
private fun PremiumEditorScreenPreview() {
    ApexTheme(option = ApexThemeOption.NEON) {
        PremiumEditorScreen()
    }
}
