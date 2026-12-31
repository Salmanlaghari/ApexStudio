package com.apexstudio.app.studio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.apexstudio.app.studio.state.StudioTab
import com.apexstudio.app.studio.state.StudioViewModel
import com.apexstudio.app.studio.theme.ApexStudioTheme
import com.apexstudio.app.studio.theme.StudioColors

/**
 * Self-contained host composable for the 3-screen ApexStudio interactive editor
 * (Video Editor, Export, and Photo Edit) sharing [StudioTopBar].
 */
@Composable
fun ApexStudioPrototypeScreen(
    modifier: Modifier = Modifier,
    vm: StudioViewModel = viewModel(),
) {
    ApexStudioTheme {
        val state by vm.state.collectAsStateWithLifecycle()

        BackHandler(enabled = state.activeTab != StudioTab.VIDEO_EDITOR) {
            vm.selectTab(StudioTab.VIDEO_EDITOR)
        }

        Column(
            modifier = modifier
                .fillMaxSize()
                .background(StudioColors.Background)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            StudioTopBar(
                activeTab = state.activeTab,
                onTabSelected = vm::selectTab,
                onExportClick = { vm.selectTab(StudioTab.EXPORT) },
            )

            Crossfade(
                targetState = state.activeTab,
                animationSpec = tween(durationMillis = 180),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize(),
                label = "studio_tab_transition",
            ) { tab ->
                when (tab) {
                    StudioTab.VIDEO_EDITOR -> VideoEditorScreen(
                        state = state,
                        vm = vm,
                        modifier = Modifier.fillMaxSize(),
                    )
                    StudioTab.EXPORT -> ExportScreen(
                        state = state,
                        vm = vm,
                        onBack = { vm.selectTab(StudioTab.VIDEO_EDITOR) },
                        modifier = Modifier.fillMaxSize(),
                    )
                    StudioTab.PHOTO_EDIT -> PhotoEditScreen(
                        state = state,
                        vm = vm,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
    }
}
