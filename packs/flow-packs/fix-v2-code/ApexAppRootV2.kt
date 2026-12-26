package com.apex.editor.ui.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview

val LocalApexV2Forced = staticCompositionLocalOf { true }

enum class ApexRouteV2 { HOME, PICKER, EDITOR, EXPORT }

@Composable
fun ApexAppRootV2(initialRoute: ApexRouteV2 = ApexRouteV2.HOME) {
var currentRoute by remember { mutableStateOf(initialRoute) }
// Force Obsidian Indigo Glass V2 at the absolute root;
// prevents any fallback to default light/white MaterialTheme.
ApexThemeV2 {
CompositionLocalProvider(LocalApexV2Forced provides true, LocalContentColor provides ApexColorsV2.TextPrimary) {
Surface(modifier = Modifier.fillMaxSize(), color = ApexColorsV2.BgBlackBottom, contentColor = ApexColorsV2.TextPrimary) {
Box(modifier = Modifier.fillMaxSize().background(ApexColorsV2.ScreenBackgroundBrush)) {
when (currentRoute) {
ApexRouteV2.HOME -> HomeScreenV2(onNewProjectClick = { currentRoute = ApexRouteV2.PICKER }, onProjectClick = { currentRoute = ApexRouteV2.EDITOR })
ApexRouteV2.PICKER -> MediaPickerScreenV2(onBackClick = { currentRoute = ApexRouteV2.HOME }, onAddSelected = { currentRoute = ApexRouteV2.EDITOR })
ApexRouteV2.EDITOR -> EditorScreenV2(onBackClick = { currentRoute = ApexRouteV2.HOME }, onExportClick = { currentRoute = ApexRouteV2.EXPORT })
ApexRouteV2.EXPORT -> ExportSettingsScreenV2(onBackClick = { currentRoute = ApexRouteV2.EDITOR }, onStartExport = { _, _, _ -> currentRoute = ApexRouteV2.EDITOR })
}
}
}
}
}
}

@Preview(showBackground = true, backgroundColor = 0xFF04050A, widthDp = 390, heightDp = 844)
@Composable
private fun ApexAppRootV2Preview() {
ApexAppRootV2(initialRoute = ApexRouteV2.HOME)
}
