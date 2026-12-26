package com.apexstudio.app.ui.screens.templates

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.apexstudio.app.data.picker.MediaMetadata
import com.apexstudio.app.data.picker.MediaPickerHelper
import com.apexstudio.app.data.picker.MediaPickerRequest
import com.apexstudio.app.data.picker.PickerMediaFilter
import com.apexstudio.app.data.picker.PickerMediaTab
import com.apexstudio.app.ui.screens.picker.CapCutMediaPickerScreen
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import kotlinx.coroutines.launch

/**
 * Template Apply screen: routes directly through the shared CapCut-style
 * media picker so every entry point uses the exact same picker page.
 * Returns selected media in tap order via [onNext].
 */
@Composable
fun TemplateApplyScreen(
    templateId: String,
    slotCount: Int,
    slotDurationsMs: List<Long>,
    onBack: () -> Unit,
    onNext: (List<MediaMetadata>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val mediaPicker = remember { MediaPickerHelper(context) }
    var resolving by remember { mutableStateOf(false) }

    val maxItems = slotCount.coerceIn(1, 15).coerceAtLeast(slotDurationsMs.size.coerceAtMost(15)).coerceAtLeast(1)

    Box(modifier = modifier.fillMaxSize()) {
        CapCutMediaPickerScreen(
            request = MediaPickerRequest(
                filter = PickerMediaFilter.ALL,
                initialTab = PickerMediaTab.VIDEOS,
                maxSelection = maxItems,
                confirmLabel = "Next"
            ),
            onDismiss = onBack,
            onConfirm = { uris, originalQuality ->
                if (resolving) return@CapCutMediaPickerScreen
                resolving = true
                scope.launch {
                    try {
                        val resolved = mediaPicker.resolveSelectedMedia(
                            uris = uris,
                            originalQuality = originalQuality,
                            filter = PickerMediaFilter.ALL
                        )
                        if (resolved.isNotEmpty()) {
                            onNext(resolved)
                        }
                    } finally {
                        resolving = false
                    }
                }
            },
            onStockFilePicked = { file, _, _ ->
                if (resolving) return@CapCutMediaPickerScreen
                resolving = true
                scope.launch {
                    try {
                        val resolved = mediaPicker.resolveSelectedMedia(
                            uris = listOf(Uri.fromFile(file)),
                            originalQuality = true,
                            filter = PickerMediaFilter.ALL
                        )
                        if (resolved.isNotEmpty()) {
                            onNext(resolved)
                        }
                    } finally {
                        resolving = false
                    }
                }
            }
        )
        if (resolving) {
            CircularProgressIndicator(
                modifier = Modifier.align(Alignment.Center),
                color = ApexPalette.Accent
            )
        }
    }
}
