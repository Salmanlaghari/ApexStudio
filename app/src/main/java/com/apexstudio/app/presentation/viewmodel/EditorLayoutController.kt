package com.apexstudio.app.presentation.viewmodel

import android.content.Context
import kotlinx.coroutines.flow.update

fun EditorViewModel.openAdvancedSettings() = _state.update { it.copy(advancedSettingsOpen = true) }
fun EditorViewModel.closeAdvancedSettings() = _state.update { it.copy(advancedSettingsOpen = false) }
fun EditorViewModel.openLayoutPicker() = _state.update { it.copy(layoutPickerOpen = true) }
fun EditorViewModel.closeLayoutPicker() = _state.update { it.copy(layoutPickerOpen = false) }

/** Layout choice persists across sessions and reorders the tool bar. */
fun EditorViewModel.setEditorLayout(layoutId: String) {
    context?.getSharedPreferences("editor_layout", Context.MODE_PRIVATE)
        ?.edit()?.putString("layout", layoutId)?.apply()
    _state.update { it.copy(editorLayout = layoutId, layoutPickerOpen = false) }
}

fun EditorViewModel.restoreEditorLayout() {
    val saved = context?.getSharedPreferences("editor_layout", Context.MODE_PRIVATE)
        ?.getString("layout", null) ?: return
    _state.update { it.copy(editorLayout = saved) }
}
