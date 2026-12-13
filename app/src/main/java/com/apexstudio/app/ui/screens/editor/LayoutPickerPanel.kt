package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.apexstudio.app.data.layer.EditorLayoutKind
import com.apexstudio.app.data.layer.EditorLayoutMath
import com.apexstudio.app.presentation.state.EditorState
import com.apexstudio.app.presentation.viewmodel.EditorViewModel
import com.apexstudio.app.presentation.viewmodel.closeLayoutPicker
import com.apexstudio.app.presentation.viewmodel.restoreEditorLayout
import com.apexstudio.app.presentation.viewmodel.setEditorLayout
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

/** Reorders More-tools for the chosen layout; stable for the rest. */
internal fun orderToolsForLayout(items: List<CtxToolItem>, layoutId: String): List<CtxToolItem> =
    EditorLayoutMath.orderByPriority(items, layoutId) { it.label }

/**
 * Layout picker (Prince, 13 Dec): Apex Pro / Apex Cut / Apex Motion /
 * Apex Timeline — own names, real toolbar reordering, persisted.
 * Node graph is not shipped (not real yet, no fake button).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutPickerOverlay(state: EditorState, vm: EditorViewModel) {
    LaunchedEffect(Unit) { vm.restoreEditorLayout() }
    if (!state.layoutPickerOpen) return
    ModalBottomSheet(
        onDismissRequest = { vm.closeLayoutPicker() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = false),
        containerColor = ApexPalette.BgSurface
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Editor layout chuno", style = MaterialTheme.typography.titleLarge)
            Text("Layout badalne se tool bar ki tartib asal mein badal jati hai, choice yaad rehti hai, preview hamesha dikhta hai.",
                style = MaterialTheme.typography.bodySmall)
            EditorLayoutKind.entries.forEach { layout ->
                val selected = state.editorLayout == layout.id
                OutlinedButton(
                    onClick = { vm.setEditorLayout(layout.id) },
                    modifier = Modifier.fillMaxWidth().testTag("layout_${layout.id}")
                ) {
                    Column {
                        Text(if (selected) "✓ ${layout.label}" else layout.label)
                        Text(layout.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
