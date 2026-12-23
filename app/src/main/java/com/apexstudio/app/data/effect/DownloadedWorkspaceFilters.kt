package com.apexstudio.app.data.effect

import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Downloaded, hash-verified color-grade recipes for the Filters workspace.
 *
 * The recipe is numeric-only data: it selects the same shared workspace
 * GLSL grade branch that the built-in filters use, so the live preview and
 * the export render the exact same look. No downloaded shader code is
 * accepted.
 */
object DownloadedWorkspaceFilters {
    data class Entry(
        val id: String,
        val label: String,
        val description: String,
        val swatchArgb: Int,
        val sizeBytes: Long,
        val sha256: String,
        val parameters: WorkspaceFilterPresetAdditions.Parameters,
        /** Downloaded GLSL fragment shader source; null for legacy numeric recipes. */
        val shaderSource: String? = null,
        val isAnimated: Boolean = false,
        val category: String = "New",
    )

    /** Largest accepted grade recipe file. */
    const val MAX_ENTRY_BYTES = 128 * 1024L

    private val _filters = MutableStateFlow<List<Entry>>(emptyList())
    val filters: StateFlow<List<Entry>> = _filters.asStateFlow()

    fun find(id: String?): Entry? {
        val target = id ?: return null
        return _filters.value.firstOrNull { it.id == target }
    }

    fun replaceAll(entries: List<Entry>) {
        _filters.value = entries.distinctBy { it.id }
    }

    fun resetForTesting() {
        _filters.value = emptyList()
    }
}
