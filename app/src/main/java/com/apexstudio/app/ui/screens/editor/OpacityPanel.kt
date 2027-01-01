package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.commitClipOpacityLive
import com.apexstudio.app.presentation.viewmodel.setClipOpacityLive
import com.apexstudio.app.presentation.viewmodel.clipOpacityAtPlayhead

@Composable
fun OpacityPanel(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit,
    onOpacityChange: (Float) -> Unit
) {
    val clipId = state.selectedClipId
    val opacity = clipId?.let { vm.clipOpacityAtPlayhead(it) } ?: 1f
    var localOpacity by remember { mutableStateOf(opacity) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            .height(200.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(16.dp))
    ) {
        Text(
            text = "Opacity",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Slider(
            value = localOpacity,
            onValueChange = {
                localOpacity = it
                onOpacityChange(it)
            },
            onValueChangeFinished = { vm.commitClipOpacityLive(clipId ?: "") },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun OpacityPanelOverlay(
    state: EditorState,
    vm: EditorViewModel,
    onClose: () -> Unit
) {
    if (!state.opacityPanelOpen) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x88000000))
            .clickable { onClose() },
        contentAlignment = Alignment.BottomCenter
    ) {
        Box(modifier = Modifier.fillMaxWidth().clickable(enabled = false) {}) {
            val clipId = state.selectedClipId
            if (clipId != null) {
                OpacityPanel(
                    state = state,
                    vm = vm,
                    onClose = onClose,
                    onOpacityChange = { opacity ->
                        vm.setClipOpacityLive(clipId, opacity)
                    }
                )
            }
        }
    }
}
