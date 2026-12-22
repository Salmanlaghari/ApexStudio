package com.apexstudio.app.data.template

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * A single downloadable template package.
 *
 * A template is no longer bundled in the APK. Instead it lives as a
 * downloadable package on Drive: a JSON recipe ([TemplatePackage.recipe])
 * plus a preview image ([TemplatePackage.previewPath]) and the package
 * itself ([TemplatePackage.packagePath]). Paths are relative to the
 * configurable catalog base URL ([TemplateCatalogRepository.catalogUrl]);
 * the app resolves them at download time so only the manifest base URL
 * needs wiring (Drive upload + test-APK link handled outside Kilo).
 *
 * The app downloads the recipe, verifies its [sha256], then applies it as a
 * real editable timeline. Every field is intentional and verified at load
 * time; a malformed package is rejected outright rather than rendering a
 * blank/letterboxed frame.
 */
@Serializable
data class TemplatePackage(
    /** Stable template id, unique across the whole catalog. */
    val id: String,
    /** User-visible template name. */
    val name: String,
    /** One of the 23 gallery categories. */
    val category: String,
    /** Template duration in ms (sum of its slot durations). */
    val durationMs: Long,
    /** Number of media slots (also the number of clip slots on apply). */
    val slotCount: Int,
    /** Aspect ratio, e.g. "9:16" (portrait) or "16:9". */
    val aspectRatio: String = "9:16",
    /** Relative path of the recipe package JSON, resolved against the catalog base URL. */
    val packagePath: String,
    /** SHA-256 of the recipe package bytes, for integrity verification. */
    val packageSha256: String,
    /** Relative path of the card/preview image, resolved against the catalog base URL. */
    val previewPath: String,
    /** SHA-256 of the preview image bytes, for integrity verification. */
    val previewImageSha256: String,
    /** Type-matched royalty-free music track reference. */
    val musicTrack: TemplateMusicReference,
    /** The full edited-timeline recipe (slots, transitions, effects, filters,
     * animation keyframes, text overlays/style/animation, frame/overlay style). */
    val recipe: TemplateRecipe,
    /** Human-readable size in bytes of the package, for the size guard. */
    val sizeBytes: Long = 0L
) {
    val totalDurationMs: Long get() = recipe.totalDurationMs

    /** Full download URL of the recipe package (catalog base URL + relative path). */
    fun packageUrl(baseUrl: String): String = resolve(baseUrl, packagePath)
    /** Full download URL of the preview image (catalog base URL + relative path). */
    fun previewImageUrl(baseUrl: String): String = resolve(baseUrl, previewPath)
}

private fun resolve(baseUrl: String, relativePath: String): String {
    val base = baseUrl.trimEnd { it == '/' }
    val path = relativePath.trimStart { it == '/' }
    return "$base/$path"
}

/** Type-matched royalty-free music reference stored inside a package. */
@Serializable
data class TemplateMusicReference(
    val id: String,
    val title: String,
    val source: String = "royalty",
    val bpm: Int,
    val durationMs: Long
)

/**
 * The full edited-timeline recipe inside one template package.
 *
 * This is what gets applied to the editor timeline: real clips, real
 * transitions, real clip effects/filters, real keyframe animation, real
 * text overlays inside the frame, and a real music lane.
 */
@Serializable
data class TemplateRecipe(
    val aspectRatio: String = "9:16",
    val beatMs: Long = 500L,
    val slots: List<TemplateSlot> = emptyList(),
    val themeBackground: TemplateThemeBackground,
    val textStyle: TemplateTextStyle,
    val musicTrack: TemplateMusicReference
) {
    val totalDurationMs: Long get() = slots.sumOf { it.durationMs }
}

/** One timeline slot in a template package. */
@Serializable
data class TemplateSlot(
    val index: Int,
    val durationMs: Long,
    val transition: String,
    val transitionDurationMs: Long = 500L,
    val effect: String,
    val effectIntensity: Float = 0.3f,
    val speed: Float = 1f,
    val filter: String,
    val filterIntensity: Float = 0.8f
)

@Serializable
data class TemplateThemeBackground(
    val mode: String = "GRADIENT",
    val name: String = "",
    val fallbackStartArgb: Long,
    val fallbackEndArgb: Long,
    val inset: Float = 0.06f
)

@Serializable
data class TemplateTextStyle(
    val fontFamily: String = "sans",
    val titleColorArgb: Long = 0xFFFFFFFFL,
    val subtitleColorArgb: Long = 0xFFFFFFFFL,
    val titleAnimation: String = "FADE_IN",
    val subtitleAnimation: String = "SLIDE_UP",
    val titleSizeScale: Float = 1.28f,
    val subtitleSizeScale: Float = 0.72f,
    val sampleTitle: String,
    val sampleSubtitle: String,
    val textAlign: String = "CENTER",
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val titleX: Float = 0.5f,
    val titleY: Float = 0.10f,
    val subtitleX: Float = 0.5f,
    val subtitleY: Float = 0.92f
)

/** Top-level catalog manifest: a list of downloadable template packages. */
@Serializable
data class TemplateCatalogManifest(
    val version: Int = 1,
    val count: Int = 0,
    val updatedAt: String = "",
    val packages: List<TemplatePackage> = emptyList()
)

/** Load result for a downloaded package: either valid or an explicit reason. */
data class TemplatePackageLoadResult(
    val packageId: String,
    val valid: Boolean = false,
    val reason: String = ""
)

/** Where a preview image came from, for cache-keying and cache-guard logging. */
@SerialName("previewSource")
enum class PreviewSource {
    DRIVE, CACHE, MISSING
}
