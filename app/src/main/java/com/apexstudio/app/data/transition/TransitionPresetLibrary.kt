package com.apexstudio.app.data.transition

import android.content.Context
import com.apexstudio.app.data.gl.GlTransitionInfo
import com.apexstudio.app.data.gl.GlTransitionManifest

/**
 * Registry backing the unified transition engine.
 *
 * Built-ins are static and every one has a packed shader branch plus a CPU
 * replica. GL Pro entries are registered once from
 * `assets/gl_transitions/manifest.json`; every id there is a real shader and
 * is rendered by the same packed effect the export uses.
 */
object TransitionPresetLibrary {
    @Volatile
    private var glPro: List<TransitionPreset> = emptyList()

    @Volatile
    private var registered = false

    fun builtins(): List<TransitionPreset> = com.apexstudio.app.data.transition.TransitionEngine.builtins()

    fun glProPresets(): List<TransitionPreset> = glPro

    fun allPresets(): List<TransitionPreset> = builtins() + glPro

    fun byIdOrNull(id: String?): TransitionPreset? {
        if (id.isNullOrBlank()) return null
        val key = id.trim().lowercase()
        return allPresets().firstOrNull { it.id.equals(key, ignoreCase = true) }
            ?: builtins().firstOrNull { preset ->
                preset.aliases.any { it.equals(key, ignoreCase = true) }
            }
    }

    fun registerGlPro(infos: List<GlTransitionInfo>) {
        if (infos.isEmpty()) return
        val existing = glPro.mapNotNull { it.shaderId }.toSet()
        val additions = infos.filter { it.id !in existing }.map { info ->
            TransitionPreset(
                id = "glpro_${info.id}",
                name = info.name,
                category = TransitionEngineCategory.GL_PRO,
                description = "GL Pro shader by ${info.author.ifBlank { "unknown" }}. " +
                    "Rendered by the same packed shader used by project export.",
                renderer = TransitionRenderer.GL_PRO,
                shaderId = info.id,
                defaultDurationMs = 700L,
                // Shader-native uniforms are documented by the manifest, but
                // the junction-level strength/direction controls are wired
                // for the builtin packed shader; GL Pro keeps its shader
                // defaults so preview and export stay identical.
                supportsIntensity = false,
                supportsDirection = false
            )
        }
        if (additions.isNotEmpty()) {
            glPro = (glPro + additions).sortedBy { it.name.lowercase() }
        }
        registered = true
    }

    /** Ensures the GL Pro catalogue is loaded from assets. Safe to call repeatedly. */
    fun ensureRegistered(context: Context) {
        if (registered && glPro.isNotEmpty()) return
        registerGlPro(GlTransitionManifest.load(context.applicationContext))
    }

    fun resetForTests() {
        glPro = emptyList()
        registered = false
    }
}