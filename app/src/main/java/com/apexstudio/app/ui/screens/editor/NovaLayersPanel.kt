package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.layer.NovaElement
import com.apexstudio.app.data.layer.NovaShape
import com.apexstudio.app.data.layer.NovaTitleTemplate
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.addAdjustmentLayer
import com.apexstudio.app.presentation.viewmodel.addNovaElement
import com.apexstudio.app.presentation.viewmodel.addNovaShape
import com.apexstudio.app.presentation.viewmodel.addNovaTitleTemplate
import com.apexstudio.app.presentation.viewmodel.applyNovaCamera
import com.apexstudio.app.presentation.viewmodel.closeNovaLayers
import com.apexstudio.app.presentation.viewmodel.openTextHub
import com.apexstudio.app.data.layer.Model3dKind
import com.apexstudio.app.presentation.viewmodel.addModel3dLayer
import com.apexstudio.app.presentation.viewmodel.applyBonesChain
import com.apexstudio.app.presentation.viewmodel.copySelectedLayer
import com.apexstudio.app.presentation.viewmodel.duplicateClip
import com.apexstudio.app.presentation.viewmodel.lockSelectedLayer
import com.apexstudio.app.presentation.viewmodel.pasteLayer
import com.apexstudio.app.presentation.viewmodel.pasteLayerStyle
import com.apexstudio.app.presentation.viewmodel.saveLayerAsTemplate
import com.apexstudio.app.presentation.viewmodel.selectAllLayers
import com.apexstudio.app.presentation.viewmodel.soloSelectedLayer
import com.apexstudio.app.presentation.viewmodel.unlockAllLayers
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

private val NOVA_COLORS = listOf(
    0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFF5252.toInt(), 0xFFFFD54F.toInt(),
    0xFF69F0AE.toInt(), 0xFF40C4FF.toInt(), 0xFFB388FF.toInt(), 0xFFFF4FD8.toInt()
)

/**
 * Nova-style layer sheet (Prince, 13 Dec): Shape / Element / Templates
 * plus the side-rail entries Text / Draw / Adjustment / Null. Every
 * entry adds a real timeline layer at the playhead; preview stays
 * visible above the partial sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovaLayersOverlay(state: com.apexstudio.app.presentation.state.EditorState, vm: EditorViewModel) {
    if (!state.novaLayersOpen) return
    var color by remember { mutableStateOf(NOVA_COLORS[5]) }
    var modelProgress by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = { vm.closeNovaLayers() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Layers — shape, solid, light, null", style = MaterialTheme.typography.titleLarge)
            Text("Har layer timeline par playhead se shuru hoti hai (4 second). Tap karke edit karo — move, size, opacity, keyframe sab chalta hai.",
                style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { vm.closeNovaLayers(); vm.openTextHub() }) { Text("Text") }
                TextButton(onClick = { vm.closeNovaLayers(); vm.addAdjustmentLayer() }) { Text("Adjustment") }
                TextButton(onClick = { vm.addNovaElement(NovaElement.NULL_LAYER, color) }) { Text("Null") }
            }
            Text("Rang chuno", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NOVA_COLORS) { c ->
                    OutlinedButton(onClick = { color = c }, modifier = Modifier.testTag("nova_color_$c")) {
                        Text(if (c == color) "✓" else "■")
                    }
                }
            }
            Text("Shape", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NovaShape.entries) { shape ->
                    OutlinedButton(onClick = { vm.addNovaShape(shape, color) },
                        modifier = Modifier.testTag("nova_shape_${shape.name}")) { Text(shape.label) }
                }
            }
            Text("Element", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(NovaElement.entries) { element ->
                    OutlinedButton(onClick = { vm.addNovaElement(element, color) },
                        modifier = Modifier.testTag("nova_element_${element.name}")) { Text(element.label) }
                }
            }
            Text("Camera harkat (main video par)", style = MaterialTheme.typography.titleMedium)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("zoom-in" to "Zoom in", "zoom-out" to "Zoom out", "pan-left" to "Pan left", "pan-right" to "Pan right")) { (kind, label) ->
                    OutlinedButton(onClick = { vm.applyNovaCamera(kind) },
                        modifier = Modifier.testTag("nova_camera_$kind")) { Text(label) }
                }
            }
            Text("Title templates", style = MaterialTheme.typography.titleMedium)
            NovaTitleTemplate.entries.forEach { template ->
                OutlinedButton(onClick = { vm.addNovaTitleTemplate(template) },
                    modifier = Modifier.fillMaxWidth().testTag("nova_title_${template.name}")) {
                    Column {
                        Text(template.label)
                        Text(template.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Text("3D model — ghoomta hua, phone par render", style = MaterialTheme.typography.titleMedium)
            Text("Cube/Pyramid/Diamond/Prism 4 second ghoomta hai, timeline layer ban jata hai.",
                style = MaterialTheme.typography.bodySmall)
            modelProgress?.let { p -> LinearProgressIndicator(progress = { p }, Modifier.fillMaxWidth()) }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Model3dKind.entries) { kind ->
                    OutlinedButton(
                        enabled = modelProgress == null,
                        onClick = {
                            scope.launch {
                                modelProgress = 0f
                                runCatching { vm.addModel3dLayer(kind, color) { modelProgress = it } }
                                modelProgress = null
                            }
                        },
                        modifier = Modifier.testTag("nova_3d_${kind.name}")
                    ) { Text("3D ${kind.label}") }
                }
            }
            Text("Bones — joint chain bend/sway", style = MaterialTheme.typography.titleMedium)
            Text("Selected video par 5 joints ki chain lagti hai, tip zyada hilta hai — preview aur export ek jaisa warp.",
                style = MaterialTheme.typography.bodySmall)
            Button(onClick = { vm.applyBonesChain(5) }, modifier = Modifier.fillMaxWidth()) {
                Text("Bones lagao")
            }
            Text("Layer menu — selected layer par", style = MaterialTheme.typography.titleMedium)
            Text("Select all / Duplicate / Copy / Paste / Paste style / Solo / Lock / Save as template — sab asal kaam karte hain. Replace media ke liye layer select karke toolbar se Replace use karo.",
                style = MaterialTheme.typography.bodySmall)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(
                    "Select all" to { vm.selectAllLayers() },
                    "Duplicate" to { state.selectedClipId?.let { vm.duplicateClip(it) } },
                    "Copy layer" to { vm.copySelectedLayer() },
                    "Paste layer" to { vm.pasteLayer() },
                    "Paste style" to { vm.pasteLayerStyle() },
                    "Solo" to { vm.soloSelectedLayer() },
                    "Lock" to { vm.lockSelectedLayer() },
                    "Unlock/show all" to { vm.unlockAllLayers() },
                    "Save as template" to { vm.saveLayerAsTemplate() }
                )) { (label, action) ->
                    OutlinedButton(onClick = action) { Text(label) }
                }
            }
        }
    }
}
