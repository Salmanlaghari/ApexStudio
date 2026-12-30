package com.apexstudio.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.apexstudio.app.ui.ApexRoot
import com.apexstudio.app.ui.theme.ApexTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestHighestRefreshRate()
        enableEdgeToEdge()
        setContent {
            ApexTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = Color.Transparent
                ) {
                    val showStudio = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
if (showStudio.value) { com.apexstudio.app.studio.ui.ApexStudioPrototypeScreen() } else { ApexRoot() }
androidx.compose.material3.Button(onClick = { showStudio.value = !showStudio.value }, modifier = Modifier.align(androidx.compose.ui.Alignment.BottomEnd)) { androidx.compose.material3.Text(if (showStudio.value) "Editor" else "Studio") }
}
                }
            }
        }
    }

    /**
     * Ask the display for its highest refresh-rate mode (up to 120Hz) at the
     * current resolution so editor scrolling, dragging and sheet animations
     * run at the panel's real refresh rate instead of the default 60Hz. Safe
     * no-op when the device exposes only one mode or the call is rejected.
     */
    private fun requestHighestRefreshRate() {
        try {
            val display: android.view.Display? =
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) display
                else @Suppress("DEPRECATION") windowManager.defaultDisplay
            val modes = display?.supportedModes ?: return
            val current = display.mode ?: return
            val sameResolution = modes.filter {
                it.physicalWidth == current.physicalWidth &&
                    it.physicalHeight == current.physicalHeight
            }
            val candidates = sameResolution.ifEmpty { modes.toList() }
            val upTo120 = candidates.filter { it.refreshRate <= 120.5f }
            val best = (upTo120.ifEmpty { candidates }).maxByOrNull { it.refreshRate } ?: return
            if (best.modeId != current.modeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = best.modeId
                }
            }
        } catch (_: Exception) {
            // Keep the system default mode; never crash over a display hint.
        }
    }
}
