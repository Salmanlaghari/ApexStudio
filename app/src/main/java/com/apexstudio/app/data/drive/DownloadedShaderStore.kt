package com.apexstudio.app.data.drive

import com.apexstudio.app.data.effect.DownloadedWorkspaceFilters
import com.apexstudio.app.data.fx.DownloadedEffectRepository
import com.apexstudio.app.data.fx.DownloadedFxEffect
import com.apexstudio.app.domain.model.WorkspaceFilterPresetAdditions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * Verified, downloaded GLSL shader entries (one .frag file per filter or effect).
 * Only [DriveStudioRepository] registers entries after size + SHA-256 + source checks.
 */
object DownloadedShaderStore {
    data class Entry(
        val id: String,
        val itemId: String,
        val name: String,
        val kind: DriveStudioRepository.Kind,
        val category: String,
        val description: String,
        val source: String,
        val sizeBytes: Long,
        val sha256: String,
        val isAnimated: Boolean,
        val file: File,
    )

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun all(): List<Entry> = _entries.value

    fun find(id: String?): Entry? {
        val target = id ?: return null
        return _entries.value.firstOrNull { it.id == target }
    }

    /** Replaces the catalog and syncs both workspace registries used by the existing UI. */
    fun replaceAll(entries: List<Entry>) {
        val distinct = entries.distinctBy { it.id }
        _entries.value = distinct
        val filters = distinct.filter { it.kind == DriveStudioRepository.Kind.FILTER }.map { entry ->
            DownloadedWorkspaceFilters.Entry(
                id = entry.id,
                label = entry.name,
                description = entry.description,
                swatchArgb = 0xFF8C91A0.toInt(),
                sizeBytes = entry.sizeBytes,
                sha256 = entry.sha256,
                parameters = WorkspaceFilterPresetAdditions.Parameters(
                    1f, 1f, 1f, 0f, 0f, 0f, 1f, 1f, 1f,
                ),
                shaderSource = entry.source,
                isAnimated = entry.isAnimated,
                category = entry.category,
            )
        }
        DownloadedWorkspaceFilters.replaceAll(filters)
        val effects = distinct.filter { it.kind == DriveStudioRepository.Kind.EFFECT }.map { entry ->
            DownloadedEffectRepository.DriveEffectSource(
                effect = DownloadedFxEffect(
                    id = entry.id,
                    label = entry.name,
                    category = entry.category,
                    family = "GLSL",
                    a = 0f,
                    b = 0f,
                    c = 0f,
                    tintR = 1f,
                    tintG = 1f,
                    tintB = 1f,
                    isAnimated = entry.isAnimated,
                    defaultSpeed = 1f,
                    shaderSource = entry.source,
                ),
                file = entry.file,
                sizeBytes = entry.sizeBytes,
                sha256 = entry.sha256,
            )
        }
        DownloadedEffectRepository.replaceDriveEffects(effects)
    }

    fun resetForTesting() {
        _entries.value = emptyList()
        DownloadedWorkspaceFilters.resetForTesting()
        DownloadedEffectRepository.resetForTesting()
    }
}
